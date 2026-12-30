# SOMNISENSE ADVANCED — Final Project Handoff & Stabilisation Plan

**Document status:** Reconciled handoff baseline (`A0` complete; **`PASS WITH CONDITIONS`**)  
**Prepared / Reconciled:** `2026-12-12`  
**Project classification:** `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`  
**Primary purpose:** Consolidate verified project state, frozen boundaries, repository-backed evidence, known conditions, team handoff responsibilities, and next academic-delivery steps.

---

## 1. Executive status

SOMNISENSE ADVANCED has completed milestones **M1–M5** and **M6**, with the consolidated M6 closeout rated **`PASS WITH CONDITIONS`** in [M6_FINAL_ACCEPTANCE_REPORT.md](../milestones/integration/M6_FINAL_ACCEPTANCE_REPORT.md). This establishes a verified single-host local academic research prototype baseline subject to explicitly documented conditions and deferred work. It does **not** mean the system is production-ready, multi-instance-ready, clinically validated, or approved for clinical care.

The active direction is **stabilisation, controlled demonstration (`A1`), academic documentation (`A2`), team knowledge transfer (`A3`), and viva preparation (`A4`)**—not another architecture redesign or model-retraining cycle.

### Current milestone disposition

| Area | Canonical Verdict | Scope & Interpretation |
|---|---|---|
| **M1** — Frozen AI baseline, gateway, simulator & UI integration | **`PASS WITH CONDITIONS`** (`FAIL` for prod/clinical) | Preserve `P6B_Hardened6B_DualPath_PlattCal_v1` and `SQE v1.0.1`; qualified for controlled local single-host academic research only (`CONTRACT_B_STREAMING` blocked; synthetic fixtures yield `0` predicted events). |
| **M2 (`M2-A`..`M2-D`)** — Python env reproducibility, portability, docs & governance UI | **`PASS`** | Independent `uv` `3.12.16` environments, portable path resolution, runbooks, loopback validation, distinct tokens, and `/research` + `/settings` UI (`M2-G1` audit preceded `M2-A`..`M2-D`). |
| **M3-A** — Identity, tenant & account lifecycle (`V10`) | **`PASS`** | Additive `tenants`, `users`, `platform_roles`, `tenant_memberships`, `tenant_patient_links`, `patient_user_links`, lifecycle states, and legacy backfill (`M3_A_IDENTITY_TENANT_LIFECYCLE_IMPLEMENTATION_REPORT.md`). |
| **M3-B** — OIDC authentication & BFF (`V11`) | **`PASS`** | Spring Security dual-chain (`@Order(1)` Bearer + `@Order(2)` PKCE `S256` OIDC BFF + SPA CSRF), Spring Session JDBC, back-channel logout, and optional `Keycloak 26.8.2` (`oidc-test` `:8180`). |
| **M3-C** — PostgreSQL RLS, Spring integration & canonical V12 cutover (`V12`) | **`PASS`** | `21` tables under `FORCE ROW LEVEL SECURITY` on canonical `:5434`, transaction-local 6-GUC `TenantContextJpaTransactionManager`; off-device backup beyond `DiskNumber 0` deferred. |
| **M4** — Admin governance & audit oversight | **`PASS`** *(post `M4-Q1`–`M4-Q5`)* | Filterable `LIKE`-escaped audit logs, atomic OIDC user provisioning, tenant-scoped reviewer oversight, `/admin` & `/settings` split (initial quality gate `PASS WITH CONDITIONS` resolved by `M4-Q1`–`M4-Q5`). |
| **M5 (`Stages 1–5F`)** — Patient registry/portal, consent, durable queue & GPU lease (`V13`) | **`PASS WITH CONDITIONS`** / closed | `23` `FORCE RLS` tables (`patient_consent_events`, `inference_resource_leases`), `SKIP LOCKED` queue & `primary_cuda_gpu` leasing verified on Testcontainers and isolated `:5435` (`V13`); canonical `:5434` V13 cutover remains gated. |
| **M6-A** — Storage durability & dry-run reconciliation | **`PASS WITH CONDITIONS`** | Atomic temp-to-canonical move + dry-run orphan qualification (`AtomicFilesystemPromotionTest`, `ArtifactReconciliationDryRunQualificationTest`); **zero automated/live artifact deletion is authorised.** |
| **M6-B** — Simulator resilience | **`PASS`** | Bounded volatile `32`-slot (`8` per actor) LRU playback registry; single-instance limitation remains. |
| **M6-C** — Health, correlation & metrics observability | **`PASS WITH CONDITIONS`** | DB-aware `/actuator/health/readiness` (`readinessState,db`, `show-details: never`), `X-Request-ID`, `/actuator/metrics/somnisense.*`, Python `/internal/v1/{liveness,readiness,metrics}`; minor idle per-tenant snapshot-map retention note remains. |
| **M6-D** — Multi-instance readiness | **`DEFERRED`** | No two-instance CI or remote staging infrastructure exists. Do not run two backend JVMs on the development workstation. |
| **M6-E** — Load, stress & endurance mini-soak | **`PARTIAL`** (`W1`–`W4` + mini-soak **`PASS`**; `60`-min soak **`DEFERRED`**) | Ephemeral `:5436` `W1`–`W4` and bounded `181.76 s` (`159`-cycle) cyclic mini-soak passed with `0` errors; continuous `60`-minute soak deferred. |
| **M6-F** — Final verification & acceptance | **`PASS WITH CONDITIONS`** | Three M6-A/C regressions fixed + `/actuator/metrics/**` security test added (`M4AdminGovernanceIntegrationTest` `2/2`; `13/13` session run `task-12847`), docs synchronized (`84/84` links valid in checked M6-F scope), integrity checks verified; canonical `:5434` V13 cutover & pre-V12 harness items remain gated. |

---

## 2. System purpose and non-clinical boundary

SOMNISENSE ADVANCED is a retrospective (`CONTRACT_A_RETROSPECTIVE`), non-clinical multimodal sleep-related respiratory event detection research prototype fusing **4,000 Hz PCM16 respiratory audio** and **1 Hz SpO₂** via causal quality gating (`SQE v1.0.1`), bounded quality-aware dual-path neural fusion, non-interpolated null SpO₂ preservation, and train-only calibrated probabilities (`CALIBRATED_TRAIN_ONLY`). Outputs report **Predicted Event Rate (`/valid hr`)** excluding abstained windows—never clinical PSG AHI or diagnostic normal-sleep determinations.

It must never be represented as a clinical diagnostic device, medical screening service, treatment tool, or real-time monitor (`CONTRACT_B_STREAMING` is intentionally disabled). Do not claim universal or absolute audio-to-PSG synchronisation across `SCIENCEDB_19070` (cross-modal timeline remains excluded), and note Phase 6B's APSAA cohort limitation (`4/31` subjects meeting `<=10/hr` false-alarm targets at `MAXF1`). Any future hardware or prospective/real-time work belongs to a separately chartered track (`Track B`).

---

## 3. Architecture and local service topology

The system operates as a five-tier loopback (`127.0.0.1`) stack during local development. Host hardware baseline: Windows 11, Intel Core i7-14650HX, **`24 GB` installed (`23.64 GiB` OS-usable)** physical RAM, NVIDIA GeForce RTX 5050 Laptop GPU (`8,151 MiB` VRAM). Keep **`>= 4–5 GiB`** free host RAM before starting GPU/JVM workloads.

| Component | Verified Technology / Role | Local Loopback Endpoint & Flags |
|---|---|---|
| **Frontend SPA** (`frontend/`) | React `19.3.1`, TypeScript `6.0.3`, Vite `8.4.1`, Tailwind CSS `4.3.5`, TanStack Query `5.108.6`, React Router `7.18.7` (`11` nav items / `12` routes; `bff-oidc` in `dist/` and `local-dev` in Vite dev) | `http://127.0.0.1:5173` (Vite proxy `/api`, `/dev-auth`, `/actuator/health` -> `:8081`; never starts with backend internal tokens) |
| **Backend Gateway** (`backend/`) | Java `25`, Spring Boot `4.2.0`; OIDC BFF / local JWT auth, RBAC, 6-GUC `FORCE RLS` (`TenantContextJpaTransactionManager`), `SKIP LOCKED` queue, `primary_cuda_gpu` lease, SHA-256 atomic storage | `http://127.0.0.1:8081` (`--spring.profiles.active=local`, `-Xmx512m`; `8080` conflicts with host `httpd.exe`; `SPRING_FLYWAY_ENABLED=false` mandatory at runtime) |
| **Inference Service** (`inference_service/`) | Python `3.12.16` (`uv 0.13.9`), FastAPI `0.165.1`, PyTorch `2.11.0+cu128` (`CUDA`); `SQE v1.0.1` + frozen P6B ensemble (`weights_only=true`, `allow_pickle=false`), `_CUDA_EXECUTION_LOCK`, `GpuFencingTracker`, `6,144 MiB` audio budget | `http://127.0.0.1:8090` (**strictly `--workers 1`**; transient `SOMNISENSE_INTERNAL_SERVICE_TOKEN` >= 16 chars) |
| **Simulator Service** (`simulator_service/`) | Python `3.12.16`, FastAPI `0.165.2`, ML-free `somnisense-sim`; deterministic `CONTRACT_A_RETROSPECTIVE` windowed inspection, volatile `32`-slot (`8` per actor) LRU registry | `http://127.0.0.1:8091` (`somnisense_sim_service.main:create_app --factory --no-access-log`; distinct transient `SOMNISENSE_SIMULATOR_SERVICE_TOKEN`) |
| **PostgreSQL 19 (Canonical `V12`)** | Docker `postgres:19.0-alpine3.23` (`somnisense-advanced-postgres`); **`V1`–`V12` (`12\|12`)**, `21` `FORCE RLS` tables | `127.0.0.1:5434` (frozen at `V12`; incompatible with M5/M6 runtime until authorized V13 cutover) |
| **PostgreSQL 19 (Isolated M5 `V13`)** | Docker `postgres:19.0-alpine3.23` (`somnisense-stage5-live-postgres`); **`V1`–`V13` (`13\|13`)**, `23` `FORCE RLS` tables | `127.0.0.1:5435` (**target DB via `SOMNISENSE_DB_PORT=5435` + `SPRING_FLYWAY_ENABLED=false` for M5/M6 local integration & demos**) |
| **Keycloak (Optional `oidc-test`)** | `Keycloak 26.8.2` + dedicated `postgres:18` `keycloak_db` (`--cache=local`) | `http://127.0.0.1:8180` (do **not** co-run with live CUDA `:8090` unless `>= 4–5 GiB` RAM headroom remains) |

Browser traffic communicates strictly through relative paths (`/api/v1/*`, dev `/dev-auth/*`) proxied via `:5173` to `:8081`—never directly to PostgreSQL, `:8090`, or `:8091`. Maintain fail-closed rest defaults (`SOMNISENSE_INFERENCE_ENABLED=false`, `SOMNISENSE_SIMULATOR_ENABLED=false`) in `.env` and provision distinct ephemeral tokens per parent PowerShell session per [LOCAL_OPERATIONS_RUNBOOK.md](./LOCAL_OPERATIONS_RUNBOOK.md).

### Storage & workspace locations

- **Source & Docs Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED`
- **Large Datasets & Runtime Artifacts:** `I:\SOMNISENSE_ADVANCED_DATA\`
- **Frozen Runtime Bundle:** `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1`
- **Canonical Application Storage:** `I:\SOMNISENSE_ADVANCED_DATA\app_storage` *(portable relative `./data/*` defaults exist in `.env.example`; always use forward slashes `/` in `.env`)*
- **Storage Split Rule:** Keep source, docs, Git metadata, configs, and `.venv` environments on `C:`; keep large research data/artifacts on `I:`; never use `F:`.

---

## 4. Frozen components and invariants

### 4.1 Repository-Verified Frozen Boundaries
1. **SOMNISENSE Basic remains permanently frozen.** Do not modify, retrain, or stop its 5 separate Docker containers.
2. **M1 model baseline remains frozen:** `P6B_Hardened6B_DualPath_PlattCal_v1` (`27` artifacts, `weights_only=true`, `allow_pickle=false`).
3. **SQE remains frozen:** `SQE v1.0.1` (`phase6b_qc_24_v1`).
4. **Flyway migrations `V1`–`V13` are immutable.** Future schema evolution must be strictly additive (`V14+`).
5. **Canonical `:5434` remains frozen at `V12` (`12|12`), while isolated `:5435` holds `V13` (`13|13`).** No canonical `V13` cutover without explicit authorization, a verified pre-V13 `pg_dump -Fc` backup, and transient `somnisense_migrator` execution. Always set `SPRING_FLYWAY_ENABLED=false` during normal runtime launches.
6. **No schema changes, retraining, model replacement, or SQE edits** in stabilisation/handoff tracks (`A0`–`A4`).
7. **No automated artifact cleanup.** M6-A orphan reconciliation is qualified for **dry-run only**; live deletion or quarantine is not authorised by M6-A's dry-run qualification or this handoff.
8. **No workstation multi-JVM execution and no `--workers > 1` on `:8090`.** Preserve single-JVM + serialized CUDA + single-worker invariants.

### 4.2 Operator & Workstation Governance Rules
9. Preserve uncommitted and untracked working-tree work (`git log -1` sits at Phase 2 `cbee2b0`; zero configured remotes observed via `git remote -v`). Never stage, commit, push, reset, clean, or stash without explicit authorization.
10. Any future Git remote/push, if authorised by the project lead, must target the project lead's designated personal GitHub destination (never an unapproved team/organisation repo).
11. Never stop unrelated `SomniSense_Team` Docker containers or modify/attach to the user's personal Chrome profile.

---

## 5. Verified evidence snapshot

### 5.1 M6-E Workloads (`task-12768`, Ephemeral PG19 `:5436` + Scratch `I:` Storage)
Ran sequentially against disposable `--rm` PG19 (`:5436`, `V1`–`V13`) and temporary scratch storage on `I:` (both torn down cleanly afterward; `CLEANUP_PORT_*=CLOSED`, `FINAL_AVAIL_GIB=6.90`, `:5434` and `:5435` untouched):

| Workload | Verified Evidence (`task-12768`, `4m 09s`, Exit `0`) |
|---|---|
| **`W1` — Baseline Health, Correlation, Metrics RBAC & 60s CUDA Run** | `/actuator/health{,/liveness,/readiness}` + `/internal/v1/readiness` returned `200`; custom `X-Request-ID` echoed; `/actuator/metrics` returned `200` for `system_admin` vs `403` for `researcher_analyst`; synthetic 60s WAV + 60s SpO₂ pipeline reached `COMPLETED` in `1.271 s` with `outputNpzSha256` present (`max_concurrency=1`). |
| **`W2` — Concurrent Queue Burst (`6` Runs)** | `6/6` concurrent `POST /api/v1/sessions/{id}/runs` accepted (`202`) and finished `COMPLETED` in `2.19 s` wall time (`somnisense.inference.duration` `COUNT=7.0`, `TOTAL_TIME=1.763 s`, `MAX=0.836 s`; `somnisense.gpu.lease.outcomes` `COUNT=8.0`). |
| **`W3` — Simulator `32`-Slot Pool & Bounded Eviction** | `4` researcher actors filled `32/32` slots (`8` each); `5.0 s` window read succeeded (`200`, `71.93 ms`); `33rd` slot returned `201` via bounded LRU eviction keeping `32/32` active; cleanup deleted `32` + confirmed `1` evicted (`404`), returning active slots to `0/32`. |
| **`W4` — Malformed Input Guard** | Non-WAV bytes and non-numeric SpO₂ CSV rejected with HTTP `400 INVALID_STREAM_FORMAT`. |
| **`W5` — Bounded Cyclic Mini-Soak** | **`159` continuous full pipeline cycles in `181.76 s`, `0` errors**; available RAM remained `5.27–5.37 GiB`; GPU VRAM held steady at `836 MiB` used / `7,074 MiB` free (`7–9%` util). |

A continuous **60-minute endurance soak** remains **`DEFERRED`**. Do not run unscheduled long soaks on the development workstation outside a dedicated maintenance/CI window.

### 5.2 Final Verification, Integrity & Scope Boundaries

- **Frozen M1 runtime bundle:** **`27/27` artifacts verified, `0` mismatches** (`bundle_sha256` `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`; `bundle_manifest.json` SHA-256 `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5`).
- **Flyway `V1`–`V13` checksums:** unchanged (`V12=C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0`, `V13=27B8939EBEB13483553EB55171C9569BF3AAA49CD01BA9E0ECC1EECEEBA28B40`).
- **Backend targeted post-review run (M6-F session run `task-12847`, after all final M6-F code & test edits):** **`13/13` passed**, `0` failures/errors/skipped (`ActuatorHealthConfigurationTest` `3/3`, `M4AdminGovernanceIntegrationTest` `2/2` including `/actuator/metrics/**` Bearer RBAC & `ACCOUNT_SUSPENDED` enforcement, `OperationalMetricsTest` `1/1`, `RequestCorrelationTest` `1/1`, `SecurityConfigFailClosedTest` `6/6`). *(Note: `M6_FINAL_ACCEPTANCE_REPORT.md` §1 & §4.2 document the component results; `task-12847`, `task-12585`, and `task-12591` identify the underlying M6-F session executions.)*
- **Backend full Maven suite (`task-12795`, after production `SecurityConfig`/`AccountLifecycleFilter` fixes, prior to adding the extra test in `M4AdminGovernanceIntegrationTest`):** `92` tests across `28` classes — `77` passed, `6` failures, `9` errors, `0` skipped (`21/28` unit & M3-C+/M4/M5/M6 classes `67/67`; all `15` failures/errors match M3-C's accepted legacy pre-V12 unbound-JDBC/JPA test-harness classification).
- **Backend standalone 21-class subset (`task-12816`):** `66/67` passed, `1` intermittent Windows NTFS sharing-violation error in `AtomicFilesystemPromotionTest.concurrentReadersSeeOnlyWholeOldOrNewCanonicalPayload` (`3/3` passed in `task-12795`).
- **Inference service (M6-F session run `task-12585`, documented in `M6_FINAL_ACCEPTANCE_REPORT.md` §4.2, executed prior to backend/doc-only M6-F edits; `inference_service/` unmodified):** `25 passed, 1 warning` in `46.48 s`; `uv lock --check` `Resolved 91 packages`; root `uv lock --check` `Resolved 67 packages`. *(Root research `tests/`, `207` tests cited in `README.md`, was not re-run during M6-F.)*
- **Simulator service (M6-F session run `task-12585`, documented in `M6_FINAL_ACCEPTANCE_REPORT.md` §4.2, unmodified):** `12 passed, 1 warning` in `1.85 s`; `uv lock --check` `Resolved 32 packages`.
- **Frontend (M6-F session run `task-12591`, documented in `M6_FINAL_ACCEPTANCE_REPORT.md` §4.2, unmodified during M6-F):** `tsc -b --noEmit`, `eslint .`, and `vitest run` **`18 test files / 95 tests passed`** in `32.88 s`. *(Note: production `npm run build` was verified in M4/M5 and was **not** separately re-executed in M6-F.)*
- **Documentation integrity:** `5` existing root/engineering docs synchronized in M6-F (`84/84` relative links verified across `26` files in `M6_FINAL_ACCEPTANCE_REPORT.md` / session `task-12847`), followed by `A0` handoff reconciliation and link verification (`33/33` handoff links and `26/26` reconciliation-report links valid) in [A0_RECONCILIATION_REPORT.md](../milestones/integration/A0_RECONCILIATION_REPORT.md).

**Evidence interpretation rule:** Always cite each test run with its exact scope and timestamp boundary. Never collapse `13/13` (`task-12847`), `77/92` (`task-12795`), `66/67` (`task-12816`), or pre-M6-F Python/Frontend checks into an unqualified "all tests passed".

---

## 6. Open conditions and deferred work

These items are documented limitations and pre-production/cutover gates—not authorization to execute them now:

1. **Canonical `:5434` V13 cutover:** `:5434` remains on `V12`. Cutover requires explicit approval, verified `pg_dump -Fc` pre-V13 backup, and transient `somnisense_migrator` execution.
2. **Continuous 60-minute endurance soak (`M6-E`):** `DEFERRED`; bounded `181.76 s` (`159`-cycle) mini-soak passed.
3. **Multi-instance deployment (`M6-D`):** `DEFERRED` until shared artifact storage, distributed queue/telemetry coordination, shared simulator state, externalized OIDC client registration/JWT signing keys, and multi-instance CI exist.
4. **Live orphan `attempts/*.npz` cleanup (`M6-A`):** Dry-run qualified only; scheduled/live deletion remains deferred.
5. **Governance tenant-status endpoint:** `PATCH /api/v1/admin/tenants/{tenantId}/status` remains an identified gap.
6. **Live OIDC BFF cluster failover:** Non-`local-dev` Keycloak cluster failover E2E remains unverified live (`M3BOidcBffSecurityIntegrationTest` covers BFF logic in Testcontainers).
7. **Off-device PostgreSQL DR backup:** Local `I:` backups reside on `DiskNumber 0`; external physical backup media remains deferred.
8. **Idle telemetry retention:** `OperationalMetrics` retains one in-process snapshot per observed tenant without eviction (identifier-free; low-priority cardinality/freshness note).
9. **Legacy pre-V12 backend test harnesses:** `7` pre-V12 integration classes (`15` failures/errors) still use unbound JDBC/JPA incompatible with V12 `FORCE RLS`; never fix by weakening RLS.
10. **Local-dev & Actuator minor conditions:** `/actuator/info` is listed in `application.yml:60` and exempted in `AccountLifecycleFilter` yet fail-closed denied at `SecurityConfig` (`anyRequest().denyAll()`); in `local` profile only, `SOMNISENSE_SESSION` (and `CookieCsrfTokenRepository`) set `secure: false`, and active `somnisense-local-dev` tokens retain JWT `@PreAuthorize` roles up to their `900s` expiry when `X-Tenant-ID` is omitted or targets a tenant where the user holds non-empty DB roles, unless the account is suspended or pending activation (`PostgreSQL` RLS still receives DB-projected roles; `prod`/OIDC paths ignore JWT role claims).

---

## 7. Team handoff model

Assign team-member names internally without inventing ownership claims:

| Workstream | Primary responsibility | Handoff inputs / expected outputs |
|---|---|---|
| AI/ML & research | Frozen P6B model, `SQE v1.0.1`, Platt calibration, feature parity, explainability | Model card/technical note, inference & bundle contracts, APSAA/ScienceDB limitations. No retraining in stabilisation track. |
| Backend | Auth/RBAC, patient registry, consent, `SKIP LOCKED` queue, GPU lease/fencing, API gateway, audit | API contracts, role/tenant matrix, state transitions, error mapping, `:5435` + `SPRING_FLYWAY_ENABLED=false` launch & test steps. |
| Database | PostgreSQL roles, `FORCE RLS`, `V1`–`V13` history, backup/restore, data integrity | `V12` canonical (`:5434`) vs `V13` isolated (`:5435`) map, checksum register, [DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md](./DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md). No cutover without approval. |
| Frontend | Staff/admin/patient routes (`/patients`, `/patient-portal`, `/admin`, `/settings`), API integration, disclaimers | Route/RBAC matrix, UI walkthrough, CSRF/in-memory token boundaries, `npm` checks. |
| Simulator / integration / QA | Retrospective playback, multi-service startup, E2E demos & regression evidence | Simulator `32`-slot/`8`-per-actor contract, E2E demo procedure, exact test-run scoping & known constraints. |

Every workstream handoff must state: (a) what is implemented, (b) exact interfaces/contracts, (c) how to run it, (d) exact verification evidence, (e) what is not implemented/deferred, and (f) frozen baseline prohibitions.

---

## 8. Next execution plan

### Track A — Finish and present SOMNISENSE ADVANCED

**A0. Evidence reconciliation (`COMPLETE` — documentation-only)**
- Reconciled this handoff against [M6_FINAL_ACCEPTANCE_REPORT.md](../milestones/integration/M6_FINAL_ACCEPTANCE_REPORT.md), [README.md](../../README.md), [DEVELOPER_HANDOFF_GUIDE.md](./DEVELOPER_HANDOFF_GUIDE.md), setup/runbook/security/production specs, M1–M5 reports, and repository build manifests (`A0` findings recorded in [A0_RECONCILIATION_REPORT.md](../milestones/integration/A0_RECONCILIATION_REPORT.md)).

**A1. Controlled end-to-end demonstration (Immediate Next Step)**
- Prepare one repeatable local demonstration using the isolated Stage 5 V13 stack (`127.0.0.1:5435`, `SPRING_FLYWAY_ENABLED=false`, `--spring.profiles.active=local` `:8081`, `:8090 --workers 1`, `:8091`, `:5173`) without altering canonical `:5434` (`V12`).
- Walk through authentication/role separation (`/settings` vs `/admin` vs `/patients` vs `/patient-portal`), consent grant/withdrawal, synthetic `ADV_SIM_*` upload/finalization, causal SQE, frozen M1 CUDA inference, stored timeline retrieval, retrospective simulator playback, audit logs, and health/metrics endpoints (`200` `system_admin` vs `403` `researcher_analyst`).
- Use synthetic or approved de-identified fixtures only; never print internal tokens or DB passwords; record exact environment, commands, observed outputs, and non-clinical caveats.

**A2. Academic report and evidence pack**
Recommended structure:
1. Abstract and keywords
2. Problem statement, motivation and objectives
3. Literature review and research gap
4. Dataset provenance, access conditions, cohort and audit protocol
5. Signal modalities, temporal alignment and missingness limitations
6. Preprocessing, feature engineering and model methodology
7. Evaluation protocol, metrics, calibration and explainability
8. System architecture and component contracts
9. Implementation: frontend, backend, database, inference and simulator
10. Security, privacy, consent, RLS and operational safeguards
11. Testing, milestone evidence and reproducibility
12. Results and discussion
13. Limitations, threats to validity and non-clinical boundary
14. Conclusion and future work
15. References and appendices (test matrix, API contracts, data dictionary, setup/runbook)

**A3. Team knowledge transfer**
- Run a structured walkthrough per workstream using Section 7; track open questions as documentation issues rather than ad-hoc scope changes.
- Verify every teammate can start `:5435` + the 4 app services safely (`SPRING_FLYWAY_ENABLED=false`), explain the request/GPU/RLS flow, and identify prohibited changes.

**A4. Presentation and viva preparation**
- Build the slide deck covering problem, research design, dataset limits (`SCIENCEDB_19070`, `ADV_SIM_*`), fusion/calibration, explainability, five-tier architecture, security/RLS/consent, queue/GPU serialization, honest test evidence, and future work.

### Track B — MCA major-project discovery (separate project track)
Treat the major project as a separately chartered new development track—not a reason to alter the frozen Advanced baseline. Prospective areas (physical sensors, live respiratory audio/SpO₂/HR acquisition, edge computing, real-time constraints, multimodal AI) require an independent charter, requirements, risk register, hardware budget, dataset/consent plan, architecture, and validation protocol before implementation.

---

## 9. Immediate next action

With **A0 (`Evidence Reconciliation`) completed** and documented in [A0_RECONCILIATION_REPORT.md](../milestones/integration/A0_RECONCILIATION_REPORT.md), the next concrete action is **A1: prepare and rehearse the controlled single-host end-to-end demonstration** against isolated PostgreSQL `:5435` (`V13`, `SPRING_FLYWAY_ENABLED=false`) using the procedures in [LOCAL_OPERATIONS_RUNBOOK.md](./LOCAL_OPERATIONS_RUNBOOK.md), without modifying canonical `:5434` (`V12`), frozen M1 artifacts, or existing `V1`–`V13` migrations.

---

## 10. Authoritative project references

Use the repository documents below as canonical sources; if this consolidated handoff conflicts with any specification, immutable migration, or approved milestone report, stop and reconcile before acting:

- [README.md](../../README.md)
- [DEVELOPER_HANDOFF_GUIDE.md](./DEVELOPER_HANDOFF_GUIDE.md)
- [WINDOWS_11_DEVELOPER_SETUP.md](./WINDOWS_11_DEVELOPER_SETUP.md)
- [LOCAL_OPERATIONS_RUNBOOK.md](./LOCAL_OPERATIONS_RUNBOOK.md)
- [KEYCLOAK_LOCAL_OIDC_RUNBOOK.md](./KEYCLOAK_LOCAL_OIDC_RUNBOOK.md)
- [ENVIRONMENT_AND_SECURITY_CONFIGURATION.md](./ENVIRONMENT_AND_SECURITY_CONFIGURATION.md)
- [DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md](./DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md)
- [RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md](./RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md)
- [PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md](./PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md)
- [M6_A_STORAGE_DURABILITY_SPECIFICATION.md](./M6_A_STORAGE_DURABILITY_SPECIFICATION.md)
- [M1_F7_FINAL_SYSTEM_QUALIFICATION_REPORT.md](../milestones/integration/M1_F7_FINAL_SYSTEM_QUALIFICATION_REPORT.md)
- [M2_A_PYTHON_ENVIRONMENT_REPRODUCIBILITY_REPORT.md](../milestones/platform/M2_A_PYTHON_ENVIRONMENT_REPRODUCIBILITY_REPORT.md) · [M2_B_PORTABLE_CONFIGURATION_FINAL_REPORT.md](../milestones/platform/M2_B_PORTABLE_CONFIGURATION_FINAL_REPORT.md) · [M2_C_DEVELOPER_DOCUMENTATION_FINAL_REPORT.md](../milestones/platform/M2_C_DEVELOPER_DOCUMENTATION_FINAL_REPORT.md) · [M2_D_SECURITY_AND_GOVERNANCE_UI_FINAL_REPORT.md](../milestones/platform/M2_D_SECURITY_AND_GOVERNANCE_UI_FINAL_REPORT.md)
- [M3_A_IDENTITY_TENANT_LIFECYCLE_IMPLEMENTATION_REPORT.md](../milestones/platform/M3_A_IDENTITY_TENANT_LIFECYCLE_IMPLEMENTATION_REPORT.md) · [M3_B_OIDC_BFF_IMPLEMENTATION_REPORT.md](../milestones/platform/M3_B_OIDC_BFF_IMPLEMENTATION_REPORT.md) · [M3_C_CANONICAL_V12_CUTOVER_REPORT.md](../milestones/platform/M3_C_CANONICAL_V12_CUTOVER_REPORT.md)
- [M4_ADMIN_GOVERNANCE_IMPLEMENTATION_REPORT.md](../milestones/platform/M4_ADMIN_GOVERNANCE_IMPLEMENTATION_REPORT.md) · [M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md](../milestones/integration/M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md) · [M6_FINAL_ACCEPTANCE_REPORT.md](../milestones/integration/M6_FINAL_ACCEPTANCE_REPORT.md)
- [A0_RECONCILIATION_REPORT.md](../milestones/integration/A0_RECONCILIATION_REPORT.md)
- Frozen research archive: [PHASE_6B_FINAL_RESEARCH_REPORT.md](../research/PHASE_6B_FINAL_RESEARCH_REPORT.md)
