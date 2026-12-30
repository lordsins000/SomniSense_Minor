# SOMNISENSE ADVANCED — M5 Stage 5E: Resilience & Failure Testing Report

**Date:** 2026-12-12  
**Milestone:** M5 Stage 5E — Resilience & Failure Testing  
**Environment:** Isolated PostgreSQL 19 (`127.0.0.1:5435`, Flyway `13|13`), Spring Boot (`127.0.0.1:8081`, profile `local`, `-Xmx512m`), FastAPI Inference (`127.0.0.1:8090`, `--workers 1`, RTX 5050 CUDA), FastAPI Simulator (`127.0.0.1:8091`), React/Vite Proxy (`127.0.0.1:5173`)  
**Previous Stage:** [M5_STAGE5D_FULL_INFERENCE_E2E_REPORT.md](M5_STAGE5D_FULL_INFERENCE_E2E_REPORT.md) (`PASS WITH OBSERVED CONDITIONS`)  
**Verdict:** **PASS WITH OBSERVED CONDITIONS**

---

## 1. Executive Summary

All 12 failure, interruption, fencing, corruption, recovery, and post-recovery authorization scenarios were exercised against the isolated Stage 5 stack (`127.0.0.1:5435`) and isolated PostgreSQL 19 Testcontainers (`M5Stage3BDurableQueueIntegrationTest` + `M5Stage3CGpuLeaseIntegrationTest`, `9/9` passed, `0` failures, `0` skipped), without modifying source code, V1–V13 migrations, frozen M1 artifacts, SOMNISENSE Basic, or canonical PostgreSQL (`127.0.0.1:5434`).

- **Queue durability, fencing, and GPU serialization held under live stress:** Unclaimed `QUEUED` jobs survived API JVM termination and completed automatically after startup recovery; stale worker and GPU lease mutations were blocked by V13 RLS/triggers; 3 simultaneous cross-tenant runs serialized cleanly (`fencing_generation` `5 -> 6 -> 7`) with zero overlapping CUDA calls; ambiguous mid-inference disconnections retained the DB GPU lease (`gen 8`) until 60s expiry while bounded backoff (`2s -> 4s -> 8s -> 15s`) kept queued runs waiting without consuming `attempt_count`.
- **Integrity, fail-closed guarantees, and recovery held:** Source WAV tampering and output `.npz` tampering failed closed (`500 STORAGE_CHECKSUM_MISMATCH`); crashed mid-inference attempts published zero partial canonical artifacts; DB outage recovery restored HikariCP connectivity automatically; post-recovery RBAC, tenant isolation, and linked patient summary endpoints enforced least privilege cleanly.
- **Three operational observations documented below (non-blocking for Stage 5E):**
  1. `/actuator/health/readiness` returned `200` during the isolated `:5435` DB outage because Spring Boot's default `readiness` health group includes only `readinessState` (`ApplicationAvailability`), whereas `/actuator/health` returned `503` (`DOWN`).
  2. Orphaned unpromoted `.npz` staging files written by `:8090` into `attempts/` before a Spring JVM crash are ignored on read and never promoted to canonical storage, but no automated background sweeper currently deletes stale failed attempt directories.
  3. Because the default Stage 5E test runs use synthetic `SYNTHETIC_FIXTURE` streams under `local` profile without modifying source or timeout settings (`240s`), Scenario 5's mid-inference HTTP read timeout (`250 ms` timeout vs `750 ms` inference stub) was verified via the existing Spring + PostgreSQL 19 Testcontainers harness (`M5Stage3CGpuLeaseIntegrationTest`), while live `application.yml` (`request-timeout-seconds: 240`) and live `:8090` mid-inference kill (`92a72d32...`) verified the live lease-retention and bounded-backoff code paths.

---

## 2. Phase 1 Precheck & Environment Baseline

| Check | Result | Verified Evidence |
|---|---|---|
| Isolated DB (`127.0.0.1:5435`) | PASS | Container `somnisense-stage5-live-postgres` `running\|healthy`, Flyway `13\|13` |
| Canonical DB (`127.0.0.1:5434`) preservation | PASS | Container `somnisense-advanced-postgres` untouched before, during, and after (`12\|12`) |
| Frozen M1 bundle & 27 artifacts | PASS | `:8090/internal/v1/health`: `P6B_Hardened6B_DualPath_PlattCal_v1` `v1.0.0`, `bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, `artifact_count=27`, `manifest_verified=true` |
| Single JVM + single Uvicorn worker | PASS | Verified process layout: 1 backend JVM (`-Xmx512m`), 1 Uvicorn `--workers 1` process |
| Auth scope / data isolation | PASS | Synthetic `ADV_SIM_*` fixtures only; no clinical/real patient data modified |
| Unrelated workspaces/containers | PASS | Zero modifications to canonical `:5434`, `SomniSense_Team`, or `.env` |

**Pre-5E `:5435` Baseline State (from Stage 5D & Phase 1 Precheck):**
- 4 Stage 5D terminal rows in `public.prediction_runs` (`570e8789-d96e-4ad9-bc1b-4391634f3c8c`, `aa387244-bfd7-4d06-ad8d-f108fd14b5a8` [Stage 5D intentional tamper artifact], `28651dea-e51e-46cb-834d-6163abd2c3a3`, `c839ff3d-2d16-4821-b87a-bdb7974fc61c`).
- `public.inference_resource_leases`: `primary_cuda_gpu | owner_id=NULL | lease_token=NULL | fencing_generation=4` (Phase 1 baseline prior to Stage 5E generations `5–12`).
- Phase 1 host headroom prior to Stage 5E execution: `AvailPhysicalMB=5589.7` (`5.46 GiB`), RTX 5050 `836 MiB used / 7074 MiB free / 8151 MiB total`.

---

## 3. Targeted Testcontainers Verification (PG 19 Clean V1–V13)

Executed `./mvnw.cmd -f backend/pom.xml test -Dtest=M5Stage3BDurableQueueIntegrationTest,M5Stage3CGpuLeaseIntegrationTest -DfailIfNoTests=true` against ephemeral PostgreSQL 19 Testcontainers (`18.816 s`):

| Test Suite | Tests | Failures | Errors | Skipped | Verified Resilience Guarantees |
|---|---:|---:|---:|---:|---|
| `M5Stage3BDurableQueueIntegrationTest` | 3 | 0 | 0 | 0 | Competing worker skip-locked claim, tenant isolation, lease expiry/reclaim fencing bump, stale-worker rejection, startup orphan recovery, terminal-state protection |
| `M5Stage3CGpuLeaseIntegrationTest` | 6 | 0 | 0 | 0 | Singleton GPU lease contention, heartbeat renewal, ambiguous HTTP read timeout (`INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT`, DB GPU lease retained until expiry, non-overlapping recovery), connect timeout retry vs read timeout non-retry, `GPU_LEASE_BUSY` + `CUDA_INFERENCE_BUSY` backoff without `attempt_count` consumption |
| **Total** | **9** | **0** | **0** | **0** | **BUILD SUCCESS** |

---

## 4. Failure & Recovery Scenario Matrix (1–12)

| # | Scenario | Verdict | Target Run / Fixture | Observed Transitions, Integrity & Recovery Evidence |
|---|---|---|---|---|
| 1 | API restart while job is `QUEUED` | **PASS** | `93b1fffc-4316-4b8d-b0be-29ca5ca7d486` (`45s` fixture) | Enqueued while `171aa2ea...` held `INFERRING`; DB confirmed `QUEUED\|attempt=0\|worker_lease_token=NULL` before `:8081` kill. After JVM restart (`PID 8260`, `4.428 s`), `ApplicationReadyEvent` logged `untouchedQueued=1`, auto-claimed (`attempt=1, gen=1`), ran on `:8090` (`GPU_LEASE_ACQUIRED` -> `RELEASED` `gen:12`), and finished `COMPLETED` with matching `.npz` SHA-256 (`onDisk=True shaOk=True`). |
| 2 | Worker (`:8090`) interruption during inference | **PASS** | `92a72d32-d6ba-4801-8f9b-497bf81eab40` (7200s); recovery `ccd457e3-3fe2-44b3-9a77-3afc893b47d3` | Caught `INFERRING` -> stopped `:8090` Uvicorn mid-inference. `92a72d32...` moved fail-closed to `FAILED` (`INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT`, `attempt=1/1, gen=1`), published zero canonical `.npz` (`onDisk=False`), retained DB GPU lease `gen 8` until 60s expiry while queued `ccd457e3...` waited in `QUEUED` via backoff (`2s -> 4s -> 8s -> 15s`) without attempt consumption. After restarting `:8090` (`--workers 1`) and `gen 8` expiry, `ccd457e3...` ran cleanly to `COMPLETED` (`onDisk=True shaOk=True`). |
| 3 | Expired worker lease & fencing protection | **PASS** | Testcontainers + live `:5435` `somnisense_app` SQL | `M5Stage3BDurableQueueIntegrationTest` + `M5Stage3CGpuLeaseIntegrationTest` proved expired claim reclaim increments `fencing_generation` and blocks stale worker/GPU tokens. Live `:5435` `somnisense_app` `ROLLBACK` SQL test with forged `somnisense.gpu_lease_token` returned `UPDATE 0` on `inference_resource_leases`. |
| 4 | GPU lease contention & serialization | **PASS** | Cross-tenant 120s batch: `2fd6d505...` (T1), `42996220...` (T1), `58d8c1c8...` (T2) | All 3 returned `202 QUEUED`; live poll captured `4A=INFERRING 4B=QUEUED 4C=QUEUED`; audit trail confirmed disjoint `GPU_LEASE_ACQUIRED`/`RELEASED` intervals across monotonic generations `5 -> 6 -> 7` (`09:29:33.239`–`.455`, `.512`–`.693`, `.731`–`.922`); `:8090` logged 3 sequential `infer_complete` entries; `primary_cuda_gpu` returned to `owner_id=NULL, lease_token=NULL, fencing_generation=7`. |
| 5 | Inference timeout & bounded retry behavior | **PASS** | `M5Stage3CGpuLeaseIntegrationTest` + live `GPU_LEASE_BUSY` backoff | Embedded `HttpServer` (`250 ms` read timeout vs `750 ms` inference) proved non-retryable `FAILED:INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT:1`, DB GPU lease retention until expiry (`gen 5`), non-overlapping recovery (`recoverExpiredGpuLease()` returned `true`), and `GPU_LEASE_BUSY`/`CUDA_INFERENCE_BUSY` backoff without `attempt_count` loss (`COMPLETED:1` with `max_attempts=1`). Live stack confirmed `240s` Spring config and exact `2s -> 4s -> 8s -> 15s` exponential deferral logs. |
| 6 | Corrupted source asset rejection | **PASS** | `ADV_SIM_56...` (`f7816f0a-45dc-4dd2-b657-2d1b9d6c35e0`) | Flipped 1 byte in stored `*_RAW_AUDIO_WAV` post-QC -> `POST /runs` rejected `500 STORAGE_CHECKSUM_MISMATCH`, logged `RUN_ENQUEUE_CHECKSUM_FAIL:ERROR`, inserted `0` DB rows, invoked `0` `:8090` calls. |
| 7 | Corrupted output artifact rejection | **PASS** | `58d8c1c8-83ae-4d5f-ab87-b9a3e12d8260` | Flipped 1 byte in canonical `.npz` -> `GET /timeline` rejected `500 STORAGE_CHECKSUM_MISMATCH` and logged `RUN_TIMELINE_CHECKSUM_FAIL:ERROR`. Restored exact bytes -> SHA-256 verified and `GET /timeline` returned `200 OK`. |
| 8 | Database interruption & recovery | **PASS WITH FINDING** | `somnisense-stage5-live-postgres` stop/start (`sid8` session check) | During DB stop: `/actuator/health` returned `503` (`DOWN`), `GET /api/v1/sessions/{sid8}` failed closed (`500` HikariPool `Connection refused: 5435`), JVM stayed up, `:5434` stayed `12\|12`. After DB start: HikariCP recovered automatically, `/actuator/health` returned `200 UP`, `GET /api/v1/sessions/{sid8}` returned `200 OK`. *(Finding: `/actuator/health/readiness` returned `200` during DB outage because `db` is not in Spring's default `readiness` probe group.)* |
| 9 | Startup recovery of stale jobs | **PASS** | `171aa2ea-2885-41fd-8b37-3d6da0bf9cd2` (7200s) + `93b1fffc...` | Killed `:8081` while `171aa2ea...` was `INFERRING` (`attempt=1, gen=1`, active lease until `09:43:43.988Z`) and `93b1fffc...` was unclaimed `QUEUED`. Waited `64s` for lease expiry, restarted `:8081` (`PID 8260`): logged `STARTUP_EXPIRED_GPU_LEASE_RECOVERY` (`gen:11`) and `STARTUP_ORPHAN_RUN_RECOVERY` (`requeued:0:failed:1`), moved expired `171aa2ea...` to `FAILED (WORKER_LEASE_EXPIRED)` with `onDisk=False`, and completed `93b1fffc...` (`COMPLETED`). |
| 10 | Filesystem / DB consistency & orphan staging reconciliation | **PASS WITH FINDING** | All 12 `:5435` `prediction_runs` rows + `attempts/` | All 9 valid Stage 5D/5E artifact-producing runs (`8` `COMPLETED` + `1` `ABSTAINED_FULL`) match disk `.npz` SHA-256 `100%` (Stage 5D intentionally tampered `COMPLETED` `aa387244...` preserved from Stage 5D; `2` Stage 5E `FAILED` runs have `onDisk=False`). Synthetic orphan staging `.npz` under `58d8c1c8.../attempts/` did not affect `GET /timeline` or `GET /runs`. Crash of `171aa2ea...` left one `196,474`-byte unpromoted `.npz` in staging `attempts/` (never promoted to canonical `171aa2ea...npz`, verified and cleaned afterward -> `FINAL_ATTEMPTS_NPZ_COUNT=0`). |
| 11 | Terminal-state protection against stale workers | **PASS** | Testcontainers + live `:5435` `somnisense_app` SQL | `M5Stage3BDurableQueueIntegrationTest` proved stale worker updates/publications to terminal rows fail. Live `:5435` `somnisense_app` `ROLLBACK` SQL test passing the matching completed `worker_lease_token` and `fencing_generation=1` to update a `COMPLETED` row (`job_status='RUNNING'`) returned `UPDATE 0`. |
| 12 | Post-recovery authorization & tenant isolation | **PASS** | Fresh post-restart tokens across 6 roles/subjects | `researcher_analyst` (`200` run/timeline, `403` audit logs); `system_admin` (`200` `/api/v1/audit-logs?limit=20`); cross-tenant T2 researcher (`403` on T1 run); `ml_operator` (`403` on `POST /runs`); linked+consented patient `stage5c.patuser1` -> `ADV_APS_20285` (`200` `/api/v1/patient/summary` with non-clinical notice, `403` `/api/v1/sessions`); unlinked `stage5d.patient` (`403 PATIENT_PORTAL_LINK_REQUIRED` on `/patient/summary`, `403` on `/sessions` & `/runs`). |

---

## 5. Exact Stage 5E Audit Events Captured on `:5435`

Key lifecycle and security audit records verified directly in `public.audit_logs`:
- `RUN_ENQUEUE_CHECKSUM_FAIL:ERROR` (`session:f7816f0a-45dc-4dd2-b657-2d1b9d6c35e0`)
- `RUN_TIMELINE_CHECKSUM_FAIL:ERROR` (`run:58d8c1c8-83ae-4d5f-ab87-b9a3e12d8260`)
- `GPU_LEASE_ACQUIRED` (`gen:5–12`) / `GPU_LEASE_RELEASED` (`gen:5, 6, 7, 9, 10, 12`); `gen:8` was retained until 60s expiry after `:8090` mid-inference kill, and `gen:11` expired and cleared on startup recovery (`STARTUP_EXPIRED_GPU_LEASE_RECOVERY`)
- `STARTUP_EXPIRED_GPU_LEASE_RECOVERY` (`gpu:primary_cuda_gpu:gen:11`)
- `STARTUP_ORPHAN_RUN_RECOVERY` (`tenant:00000000-0000-4000-8000-000000000001:requeued:0:failed:1`)
- `RUN_LEASE_CLAIMED` & `RUN_COMPLETED` (`2fd6d505...`, `42996220...`, `58d8c1c8...`, `ccd457e3...`, `40dc0986...`, `93b1fffc...`)

---

## 6. Post-Test Health, Boundary Preservation & Unresolved Risks

- **Isolated DB (`127.0.0.1:5435`):** `13|13` Flyway migrations, `primary_cuda_gpu` cleared (`owner_id=NULL`, `lease_token=NULL`, `fencing_generation=12`).
- **Canonical DB (`127.0.0.1:5434`):** Untouched throughout Stage 5E (`12|12` Flyway migrations, zero writes).
- **Live Stack Brought Back Up Cleanly:** All 5 tiers restarted cleanly against `:5435` (`127.0.0.1:5173`, `8081`, `8090` `--workers 1`, `8091`), frozen M1 manifest verified (`27` artifacts).
- **Resource Telemetry (Post-Bring-Up):** `AvailPhysicalMB=6898.7` (`6.74 GiB`), GPU `NVIDIA GeForce RTX 5050 Laptop GPU` `739 MiB used / 7172 MiB free / 8151 MiB total` (`7%` util).
- **Remaining Operational Risks / Follow-Up Recommendations (No Code Edits in Stage 5E):**
  1. **Container readiness probe configuration:** In Kubernetes/container orchestration, point readiness probes to `/actuator/health` (or include `db` in `management.endpoint.health.group.readiness.include`) rather than relying solely on default `/actuator/health/readiness` if traffic should drain during PostgreSQL outages.
  2. **Orphaned staging `.npz` cleanup:** Failed mid-crash attempts leave `.npz` files under `sessions/{sessionId}/runs/{runId}/attempts/`. Although isolated from canonical serving, add either startup/periodic staging garbage collection for terminal failed runs or an operational disk-cleanup runbook prior to long-term production deployment.
  3. **Production OIDC mode + Stage 5D conditions:** Non-clinical prototype scope remains strictly in effect; Keycloak (`oidc`) failover and multi-node distributed locking remain outside the single-workstation M5 local-dev scope.
