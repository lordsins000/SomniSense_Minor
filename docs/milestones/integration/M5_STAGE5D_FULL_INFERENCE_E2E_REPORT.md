# SOMNISENSE ADVANCED — M5 Stage 5D Full AI Inference End-to-End Integration Report

**Date:** 2026-12-12  
**Milestone:** M5 — Stage 5D (Full AI Inference End-to-End Integration)  
**Target Stack:** Isolated PostgreSQL 19 V13 (`127.0.0.1:5435`), FastAPI Inference (`127.0.0.1:8090`, `--workers 1`, CUDA RTX 5050), FastAPI Simulator (`127.0.0.1:8091`), Spring Boot (`127.0.0.1:8081`, `local`, `-Xmx512m`), React + Vite (`127.0.0.1:5173`), live daemon `task-12104`  
**Overall Verdict:** **PASS WITH OBSERVED CONDITIONS**

---

## 1. End-to-End Workflow Matrix

| Workflow Stage | Step(s) | Status | Key Live Evidence |
| :--- | :---: | :--- | :--- |
| Environment Health, Isolation & Resources | 1 | **PASS** | `task-12104` `RUNNING`; `:5173/actuator/health/readiness` `200 UP`; `:5435` Flyway `13\|13`; canonical `:5434` untouched (`12\|12`); 1 Uvicorn worker (`PID 27004`), 1 JVM (`PID 27848`) |
| Test Recording & Provenance Selection | 2–3 | **PASS** | Valid synthetic multimodal recordings (`ADV_SIM_1490` 45s, `ADV_SIM_1491` 40s, `ADV_SIM_1492` 35s noise/NaN, `ADV_SIM_1493` 20s, `ADV_SIM_1495` 60s) honestly labeled `SYNTHETIC_SIM` / `SYNTHETIC_FIXTURE`, `CONTRACT_A_RETROSPECTIVE` |
| Asset Registration, SHA-256 & Finalization | 4 | **PASS** | `RAW_AUDIO_WAV` (`4,000 Hz` PCM16, `360,044 B`) & `SPO2_1HZ_CSV` uploaded via Vite proxy; client/server SHA-256 parity confirmed; `POST /finalize` `200`; decoupled `:8091` simulator playback verified |
| Signal Quality Control (QC) | 4 | **PASS** | `POST /runs` pre-QC rejected (`409 QUALITY_ASSESSMENT_REQUIRED`, `RUN_ENQUEUE_NO_QC:DENY`); `POST /quality-check` (`R6_Composite_Hardened6B`) `201`, `validAudioPct=100.0`, `validSpo2Pct=100.0` |
| Durable Queue, Claims, Fencing & Attempts | 5–6 | **PASS** | Initial `202 QUEUED`, worker claim (`RUN_LEASE_CLAIMED`), `attempt_count=1`, `fencing_generation=1`, transitions `INFERRING -> COMPLETED`, concurrent submission serialized sequentially |
| Singleton GPU Lease & Serialization | 7 | **PASS** | `primary_cuda_gpu` acquired/released monotonically across `gen 1 -> 2 -> 3 -> 4` with strictly disjoint timestamps; released clean (`owner_id IS NULL`, `lease_token IS NULL`) |
| Frozen M1 Model & Manifest Checksums | 8–9 | **PASS** | `P6B_Hardened6B_DualPath_PlattCal_v1` (`v1.0.0`), `bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, `calibrator_sha256=30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`, 27 artifacts verified, paired 4 folds `[0,1,2,3]` executed on CUDA |
| Persistence, Abstention & Artifact SHA-256 | 10 | **PASS** | Canonical `.npz` promoted (`attempts/` empty), disk SHA-256 matches `outputNpzSha256`, `ABSTAINED_FULL` (`100.0%`) verified on noise/NaN session; note `predicted_event_intervals` held `0` rows on these synthetic fixtures (calibrated max prob `0.328–0.391 < t_enter 0.45`) |
| Frontend Retrieval & UI Tests | 11 | **PASS** | Vitest `eventAnalysisWorkflow.test.tsx` + `qualityAndInferenceWorkflow.test.tsx` (**2 files / 16 tests passed**); isolated Chromium CDP loaded `/signal-quality`, `/inference-runs`, and `/event-analysis` (`0` JS errors, `0` HTTP 5xx, PNG screenshots captured) |
| Audit Trail, Tenant Isolation & RBAC | 12 | **PASS** | Tenant B researcher `403`, unassigned reviewer `403`, assigned reviewer read `200` / mutate `403`, `ml_operator` `403`, `patient` `403`; full lifecycle audit events confirmed |
| Resource Telemetry | 13 | **PASS** | Cold Run A `6.325s` DB (`6.73s` wall); warm runs `0.185s–0.683s` GPU lease hold; host free RAM stayed `3,722–4,603 MB`; GPU VRAM `739 -> 836 MiB` (`7,074 MiB` free) |
| Fail-Closed Integrity on Tamper/Failure | 14 | **PASS** | Post-QC source WAV corruption rejected at enqueue (`500 STORAGE_CHECKSUM_MISMATCH`, `0` output `.npz` files created); post-persistence `.npz` corruption rejected on timeline read (`500 STORAGE_CHECKSUM_MISMATCH`) |

---

## 2. Live Execution Evidence

### 2.1 Primary End-to-End Inference Run (`Run A`: `570e8789-d96e-4ad9-bc1b-4391634f3c8c`)

- **Session:** `aa7666d1-e424-41ce-af05-48581b2ff0c4` (`ADV_SIM_1490`, `SYNTHETIC_SIM`, `CONTRACT_A_RETROSPECTIVE`, `durationSeconds=45.0`).
- **Stream Assets & Provenance:**
  - `RAW_AUDIO_WAV`: `4,000 Hz` PCM16, `360,044 B`, client/server SHA-256 matched.
  - `SPO2_1HZ_CSV`: 1 Hz series matching `ADV_SIM_1490` window, client/server SHA-256 matched.
  - `POST /api/v1/sessions/{sidA}/finalize` returned `200`, `provenance: "SYNTHETIC_FIXTURE"`.
  - Decoupled `:8091` playback lifecycle (`POST /simulator/playbacks` -> `play` -> `window` -> `DELETE`) verified without triggering QC or inference.
- **Pre-QC Guard & QC Run:**
  - `POST /runs` before QC -> `409 CONFLICT` (`errorCode: "QUALITY_ASSESSMENT_REQUIRED"`).
  - `POST /quality-check` (`qcRuleProfile: "R6_Composite_Hardened6B"`) -> `201 CREATED`, `qcId: 13465283-38ea-4615-a83d-da691a0ee6ec`, `validAudioPct: 100.0`, `validSpo2Pct: 100.0`.
- **Execution & Model Fidelity (`P6B_Hardened6B_DualPath_PlattCal_v1`):**
  - `POST /runs` -> `202 ACCEPTED`, initial `jobStatus: "QUEUED"`.
  - FastAPI `:8090` (`stage5a_inference_err.log`) logged: `event="infer_complete"`, `gpu_fencing_generation=1`, `aggregation_policy="paired_4fold_calibrated_prob_mean"`, `folds_executed=[0,1,2,3]`, `n_seconds=45`, `n_events=0`, `abstained_full=false`.
  - Spring persisted `jobStatus: "COMPLETED"`, `bundleSha256: "8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358"`, `calibratorSha256: "30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34"`, `outputNpzSha256: "7f8724a761cf2465bb3b1c4832868163ee3450d15a47433a1cc3131f764387c7"`, `abstainPct: 0.0`, `audioActivePct: 100.0`, `spo2ActivePct: 100.0`, `meanGatePhys: 0.925723`, `meanGateAudio: 1.937729`, `maxGateAudioObserved: 1.938121`.
  - Physical disk check under `I:\SOMNISENSE_ADVANCED_DATA\app_storage\sessions\aa7666d1-e424-41ce-af05-48581b2ff0c4\runs\`: canonical `570e8789-d96e-4ad9-bc1b-4391634f3c8c.npz` exists with exact SHA-256 parity and empty `attempts/` staging directory.
  - `GET /runs/{runIdA}/events` -> `200` (`0` intervals, since synthetic fixture calibrated probs `0.2778–0.3909` stayed below `t_enter=0.45`).
  - `GET /runs/{runIdA}/timeline?startS=0&endS=30&downsampleFactor=1` -> `200`, `nPoints=30`, `outputNpzSha256` matched.

### 2.2 Durable Queue, GPU Serialization & Disjoint Lease Timestamps

- **PostgreSQL `prediction_runs` verification on `:5435`:**
  - `570e8789-d96e-4ad9-bc1b-4391634f3c8c`: `COMPLETED | attempt=1/1 | fencing_gen=1 | output_npz_sha256_len=64`
  - `aa387244-bfd7-4d06-ad8d-f108fd14b5a8`: `COMPLETED | attempt=1/1 | fencing_gen=1 | output_npz_sha256_len=64` *(submitted concurrently with Run Abs)*
  - `28651dea-e51e-46cb-834d-6163abd2c3a3`: `ABSTAINED_FULL | attempt=1/1 | fencing_gen=1 | output_npz_sha256_len=64` *(clipped white noise + all-NaN SpO2 -> `validSpo2Pct=0.0`, `abstainPct=100.0`)*
  - *(Note: `worker_lease_token` and `fencing_generation` remain populated on terminal rows as part of immutable terminal lineage.)*
- **Singleton `inference_resource_leases` final state:** `primary_cuda_gpu | owner_cleared=t | token_cleared=t | fencing_generation=4` (after subsequent 60s desaturation probe `c839ff3d-2d16-4821-b87a-bdb7974fc61c`, `COMPLETED`, `maxProb=0.328029`).
- **Audit-verified strictly disjoint GPU lease intervals (`public.audit_logs`):**
  - `gen:1`: `GPU_LEASE_ACQUIRED 09:08:14.518570Z` -> `GPU_LEASE_RELEASED 09:08:20.707239Z` (`6.189s` cold CUDA load + inference)
  - `gen:2`: `GPU_LEASE_ACQUIRED 09:08:24.257864Z` -> `GPU_LEASE_RELEASED 09:08:24.917514Z` (`0.660s` warm CUDA)
  - `gen:3`: `GPU_LEASE_ACQUIRED 09:08:24.994717Z` -> `GPU_LEASE_RELEASED 09:08:25.677294Z` (`0.683s` warm CUDA)
  - `gen:4`: `GPU_LEASE_ACQUIRED 09:09:37.671648Z` -> `GPU_LEASE_RELEASED 09:09:37.856846Z` (`0.185s` warm CUDA)

### 2.3 Fail-Closed Integrity, Isolation & Audit Checks

- **Post-QC Source Tamper (`sidTamp: adc5b012-558e-4917-9076-77798593e8ea`):** Corrupting one byte of stored WAV before `POST /runs` -> `500 INTERNAL_SERVER_ERROR` (`errorCode: "STORAGE_CHECKSUM_MISMATCH"`), audit logged `RUN_ENQUEUE_CHECKSUM_FAIL:ERROR`, zero `.npz` files written in `runs/`.
- **Post-Persistence `.npz` Tamper (`Run B: aa387244-bfd7-4d06-ad8d-f108fd14b5a8`):** Corrupting one byte of promoted `.npz` -> `GET /runs/{runIdB}/timeline` -> `500 INTERNAL_SERVER_ERROR` (`errorCode: "STORAGE_CHECKSUM_MISMATCH"`), audit logged `RUN_TIMELINE_CHECKSUM_FAIL:ERROR`.
- **RBAC & Cross-Tenant Enforcement on `Run A`:** Tenant B researcher (`403`), unassigned `clinician_reviewer` (`403`), `ml_operator` (`403`), and `patient` (`403`) all blocked; after `system_admin` temporary reviewer assignment (`200`), reviewer read `/runs/{runIdA}` (`200`) and `/timeline` (`200`) while `POST /runs` remained `403`.

---

## 3. Frontend Retrieval & Regression Evidence

- **Vitest Regression (`frontend/`):** `src/test/eventAnalysisWorkflow.test.tsx` (6/6) + `src/test/qualityAndInferenceWorkflow.test.tsx` (10/10) -> **2 files / 16 tests passed** (`46.36s`).
- **Live Isolated Chromium CDP via `http://127.0.0.1:5173/` (`stage5d.researcher`):**
  - **Signal Quality (`/signal-quality`):** Selected `ADV_SIM_1490`, verified `Feature Quantiles` and QC display (`UI_SIGNAL_QUALITY_VERIFIED=true`).
  - **Inference Runs (`/inference-runs`):** Selected `ADV_SIM_1490`, verified all 5 eligibility cards `Met`, `P6B_Hardened6B_DualPath_PlattCal_v1`, `COMPLETED 570e8789...`, and output SHA-256 (`stage5d_inference_runs.png`).
  - **Event Analysis (`/event-analysis`):** Selected `ADV_SIM_1490` and run `570e8789...`, verified `SYNTHETIC FIXTURE — NON-CLINICAL TEST DATA`, `0.00 / valid hr (Not polysomnographic AHI)`, `100.0% aud · 100.0% SpO2`, `Audio gate mean 1.938`, and live plotted **Calibrated Event Probability [0-1] & Abstention** SVG timeline (`stage5d_event_analysis.png`).
  - **Browser Telemetry:** `BROWSER_ERRORS=[]`, `HTTP_5XX=[]` (excluding intentional `Run B` tampered `.npz` check).

---

## 4. Resource Telemetry Summary

| Checkpoint | Available Host RAM | GPU Memory (`used / free / total`) | GPU Util |
| :--- | ---: | :--- | ---: |
| Pre-Inference (steady 5 tiers) | `4,602.8 MB` | `739 MiB / 7,172 MiB / 8,151 MiB` | `8%` |
| During / Near Run A (CUDA init) | `4,212.2 MB` | `747 MiB / 7,164 MiB / 8,151 MiB` | `7%` |
| Post Run A (`6.325s` DB / `6.73s` wall) | `3,792.0 MB` | `836 MiB / 7,074 MiB / 8,151 MiB` | `7%` |
| Post Stage 5D Steady State | `3,787.7 MB` | `836 MiB / 7,074 MiB / 8,151 MiB` | `8%` |

---

## 5. Preserved Boundaries & Unresolved Conditions

1. **Databases & Baselines Untouched:** Canonical `:5434` remained `12|12` throughout; isolated `:5435` remained `13|13`; no Stage 5D Git staging, commits, or pushes and zero Stage 5D edits to application source, `V1–V13` migrations, `.env`, or frozen M1 artifacts (only this Stage 5D report was added alongside the pre-existing working tree); sibling `SomniSense_Team` containers untouched (`healthy`).
2. **Non-Zero `predicted_event_intervals` Note:** Calibrated `P6B` predictions on the generated pure-synthetic audio/SpO2 fixtures stayed below the `0.45` hysteresis entry threshold (`maxProb=0.3909`), resulting in `0` predicted event intervals (`0.00 / valid hr`). Persistence of non-zero interval rows in `predicted_event_intervals` was not newly populated on live `:5435` during this run (it remains covered by unit/Testcontainers suites).
3. **Preserved Prior-Stage Operational Conditions (Stage 5B/5C):** `chrome_devtools` MCP unavailability on host Chrome (mitigated via isolated Playwright Chromium CDP), absent `PATCH /admin/tenants/{id}/status` admin HTTP endpoint, `local-dev` cross-tenant multi-role authority refresh nuance ([IdentityLifecycleService.java#L529-L530](../../../backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java#L529-L530)), and unwaited natural 900s local JWT clock expiration remain as documented in Stages 5B–5C.

---

## 6. Independent & Security Review Sign-Off

- **Security Review (`security-auditor`):** **PASS WITH CONDITIONS** — Verified fail-closed source WAV and `.npz` tamper rejection (`STORAGE_CHECKSUM_MISMATCH`), `401 INVALID_INTERNAL_TOKEN`, path containment, `weights_only=True` / `allow_pickle=False`, monotonic GPU lease fencing (`gen 1..4`), tenant/RBAC denials, `--workers 1` / single JVM enforcement, and zero secret leaks (noting preserved Stage 5B/5C conditions, `0` live interval rows, and read-only sandbox inability to re-query Docker/disk directly).
- **Independent Review (`independent-code-reviewer`):** **PASS WITH CONDITIONS** — Independently recomputed `calibrator_sha256` from `bundle_manifest.json`, verified `P6B_Hardened6B_DualPath_PlattCal_v1` `bundle_sha256`, verified 4 `infer_complete` CUDA runs (`paired_4fold_calibrated_prob_mean`), storage promotion/cleanup, 16/16 mocked-fetch Vitest UI checks, live Chromium screenshots, and file mtime integrity.
