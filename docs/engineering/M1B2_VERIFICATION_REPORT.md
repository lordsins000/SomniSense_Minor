# SOMNISENSE ADVANCED — M1-B2 Verification and Runtime Qualification Report

**Date:** 4 December 2026  
**Milestone:** M1-B2 — Full AI Inference Completion, Scientific Parity, and Backend Integration  
**Overall Verdict:** **PASS WITH CONDITIONS** (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`)  
**Runtime Bundle Status:** **Activated for Research Use** (`M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE`; Spring Boot client integration remains fail-closed by default via `SOMNISENSE_INFERENCE_ENABLED=false` unless explicitly enabled)

---

## 1. Completed Implementation Components

### 1.1 FastAPI Inference Service (`inference_service/`)

- **Contract & Validation (`inference_service/somnisense_inference/schemas.py`):**
  - Added `@model_validator` rules enforcing non-blank SHA-256 checksums (`raw_audio_sha256` / `spo2_sha256`) whenever an asset URI is supplied.
  - Added `PredictedEventIntervalDto`, `HysteresisParamsDto`, `InferResponse` (including `abstain_pct`, `mean_gate_phys`, `mean_gate_audio`, `max_gate_audio_observed`, `event_rate_per_valid_hour`, and `hard_quality_masked_reasons`), `TimelineSliceRequest`, and `TimelineSliceResponse`.
  - Updated service metadata (`milestone_stage="M1-B2"`) and explicit sync-contract rejection (`CONTRACT_B_STREAMING` and `UNSYNCHRONIZED` rejected with structured errors).
- **Bundle Integrity & Governance (`inference_service/somnisense_inference/bundle.py`):**
  - Implemented `load_verified_bundle_manifest` enforcing duplicate `relative_path` rejection, disjoint `test_apsaa_pids` across folds, and `_require_verified_entry` so every referenced metadata/calibrator/weight JSON path exists in `verified_digests` with `must_exist=True` and `forbid_staging=True`.
- **Signal Quality Audit & Causal Alignment (`inference_service/somnisense_inference/quality_audit.py`):**
  - Enforced `MAX_RECORDING_SECONDS = 172_800` DoS/OOM ceiling and `forbid_staging=True` path containment.
  - Added shared `read_spo2_csv_series` and strictly causal `build_1hz_causal_spo2_grid` (`np.ceil` binning) and aligned `rule_masked_pct` denominator to valid 1 Hz audio seconds.
- **Trained-Model Inference Engine (`inference_service/somnisense_inference/inference_engine.py`):**
  - Implemented `run_runtime_inference` executing live PyTorch `P4B-02` (`1 Hz` SpO₂ model), live `extract_causal_audio_features`, `CausalAudioMelCNN1D`, `extract_causal_audio_quality_6b(..., include_mel_4hz=False)`, `R6_Composite_Hardened6B`, `DualPathBoundaryFusion`, and Platt probability calibration.
  - Enforced cohort routing: enrolled `APSAA` subjects route strictly to their held-out outer fold `k`, while external/synthetic cohorts execute `paired_4fold_calibrated_prob_mean` (calibrating each fold prior to averaging).
  - Wrote `.npz` artifacts atomically via `.staging/` (`allow_pickle=False`), setting `NaN` for `abstain_mask=True` seconds, and implemented thread-safe `_BundleCache.get_or_load` strictly from manifest-verified paths under `self._lock`.
  - Implemented `slice_inference_npz` mapping `NaN` / `abstain_mask` values cleanly to JSON `null`.
- **HTTP Endpoints & Logging (`inference_service/somnisense_inference/main.py`):**
  - Implemented `POST /internal/v1/infer`, `POST /internal/v1/timeline-slice`, dynamic `inference_enabled` status on `GET /internal/v1/health`, and structured validation error metadata logging (`n_errors`, schema `locs`, Pydantic `types` — zero sensitive field values).

### 1.2 Spring Boot Backend (`backend/`) & Database Migrations

- **Configuration & HTTP Client (`config/AppProperties.java`, `config/InferenceClientConfig.java`):**
  - Configured bounded `inferenceExecutor` and `RestClient` with bounded read timeout (`Math.min(requestTimeoutSeconds, runTimeoutSeconds)`).
  - Forced `HttpClient.Version.HTTP_1_1` on `java.net.http.HttpClient` to prevent HTTP/2 `h2c` upgrade negotiation failures against Uvicorn HTTP/1.1 (`h11`).
- **Persistence & Migrations (`domain/`, `repository/`, `db/migration/`):**
  - Updated `ModelVersionEntity`, `PredictionRunEntity`, `PredictedEventIntervalEntity`, `SignalQualityAssessmentEntity`, `ModelVersionRepository`, `PredictionRunRepository`, and added `@Lock(PESSIMISTIC_WRITE) findLockedBySessionId` on `RecordingSessionRepository`.
  - Added `V5__active_run_unique_index.sql` (partial unique index guarding concurrent active runs per session) and `V6__register_qualified_p6b_model.sql` (registering `P6B_Hardened6B_DualPath_PlattCal_v1` with its verified SHA-256 digests).
- **API, Orchestration & Guards (`web/`, `service/`):**
  - Extended `SessionController` with `/quality-check`, `/quality`, `/runs`, `/runs/{runId}`, `/runs/{runId}/events`, and `/runs/{runId}/timeline` (`@Valid` request validation, ownership & role enforcement via `SessionAccessGuard`).
  - Implemented `FastApiInferenceClient` (`null` body guard, safe `error_code` sanitization) and `InferenceOrchestrationService` (off-transaction SHA-256 verification, pessimistic lock + `DataIntegrityViolationException` -> `409 Conflict` duplicate-run guard, `runId`/`outputNpzUri` echo checks, `Double.isFinite` filtering on events, and `@EventListener(ApplicationReadyEvent.class)` startup orphan recovery marking stale non-terminal runs as `FAILED` / `ORPHANED_BY_RESTART`).
  - Kept `somnisense.inference.enabled: ${SOMNISENSE_INFERENCE_ENABLED:false}` in `application-local.yml` so M1-A baseline flows remain unaffected when inference is disabled.

---

## 2. Verification Gate Results (`B2-1` through `B2-5`)

| Gate | Scope & Method | Measured Result | Status |
| :--- | :--- | :--- | :--- |
| **B2-1: APSAA N=31 OOF Parity** | Live PyTorch `P4B-02` + live `extract_causal_audio_features` + `CausalAudioMelCNN1D` + `R6_Composite_Hardened6B` + fold-matched `DualPathBoundaryFusion` + Platt calibration across all 31 eligible APSAA subjects (`802,150` valid rows; reconciled to Phase 6B OOF domain) | `global_rec_max_diff = 6.557e-07` (`<= 1e-5` gate); `total_r6_mismatches = 0`; `total_abstain_mismatches = 0`; `per_patient_event_exact_mismatches_rec = 0`; uniform IoU>=0.3 Event F1 = `0.6552` (`7812` GT / `7335` pred / `4962` TP, `10.65` FA/hr; unmasked live F1 = `0.6547`, `10.695` FA/hr) | **PASS** |
| **B2-2: Causality & Sync Prefix Invariance** | Incremental prefix tests (`t_cut` vs full recording) on `quality-audit` and end-to-end multimodal `infer` across real bundle + synthetic fixtures | `causality_prefix_max_diff = 0.0` (`<= 1e-6`) on both unit and real-bundle end-to-end prefix checks; `CONTRACT_B_STREAMING` / `UNSYNCHRONIZED` explicitly rejected | **PASS** |
| **B2-3: Strategy B & Consensus Hysteresis** | Deterministic consensus operating points derived exclusively from 4-fold inner-CV training folds (`T_0..T_3`), zero outer held-out test leakage | Consensus regimes verified: `MAXF1` (`0.45/0.30`, F1 `0.6104`), `FA_LE_10` (`0.50/0.35`, F1 `0.5978`, FA/hr `8.9062`), `FA_LE_5` (`0.65/0.50`, F1 `0.4542`, FA/hr `3.578`), `FA_LE_5_CONSERVATIVE` (`0.70/0.55`, F1 `0.3853`, FA/hr `2.4028`) | **PASS** |
| **B2-4: Real 27-File Bundle & Stress Matrix** | Real `P6B_Hardened6B_DualPath_PlattCal_v1` bundle verification (`27` artifacts, `CUDA`) + 15-scenario synthetic/degradation stress matrix + DoS/tamper checks | `bundle_sha256` verified; `white_noise_r6_masked_pct = 100.0%`; `clip8_r6_masked_pct = 100.0%`; `dual_missing_abstain_pct = 100.0%`; all 4 hysteresis regimes executed (`MAXF1: 2`, `FA_LE_10: 1`, `FA_LE_5: 0`, `FA_LE_5_CONSERVATIVE: 0` events); all 15 stress scenarios passed | **PASS** |
| **B2-5: Spring Boot <-> FastAPI Integration & Live HTTP E2E** | Maven Testcontainers integration suite + full live multi-process E2E smoke test (`somnisense-advanced-backend-0.1.0-SNAPSHOT.jar` <-> live Uvicorn FastAPI on CUDA <-> ephemeral Postgres 19 Docker container) | `9/9` Maven tests passed; live E2E smoke exited `0`: health UP, session created, streams uploaded, `/quality-check` `201` (`100.0%`/`100.0%`), async `/runs` `202` -> `COMPLETED` (`abstainPct = 0.0`, atomic `.npz` SHA-256 recorded), `/events` `200`, `/timeline` `200` (`10` points), FastAPI logs show `200 OK` on `/internal/v1/{health,quality-audit,infer,timeline-slice}` | **PASS** |

---

## 3. Exact Test Counts and Outcomes

All test suites were re-executed after the final code edit (`InferenceClientConfig.java` HTTP/1.1 fix and `main.py` validation diagnostics):

1. **Root Research Regression Suite (`uv run --no-sync pytest -q`):**
   - **Result:** **64 passed**, 0 failed, 0 skipped in `10.87s`.
2. **FastAPI Inference Service Suite (`.\inference_service\.venv\Scripts\python.exe -m pytest inference_service/tests -v`):**
   - **Result:** **10 passed**, 0 failed, 0 skipped (1 Starlette `httpx2` deprecation warning) in `29.14s`.
   - Covers: token auth & bundle tampering (`3` tests), quality-audit Phase 6B parity / traversal / DoS / strict causality (`4` tests), APSAA OOF vs Strategy B routing / end-to-end prefix causality / 15-scenario stress matrix & timeline slice (`3` tests).
3. **Spring Boot Backend Suite (`.\mvnw.cmd test package` with Postgres 19 Testcontainers):**
   - **Result:** **Tests run: 9, Failures: 0, Errors: 0, Skipped: 0** (`BUILD SUCCESS` in `18.357s`).
   - Covers: `M1AApplicationIntegrationTest`, `M1B2InferenceIntegrationTest` (E2E mocked FastAPI, `ABSTAINED_FULL`, upstream failure handling, startup orphan recovery, BOLA protection, sync rejection, and 2-thread concurrent submission guard -> `409`), and `SecurityConfigFailClosedTest` (3 tests).
4. **Live Multi-Process Integration Smoke Test (`live_boot_fastapi_smoke.py`):**
   - **Result:** **Passed (`exit 0`)** against packaged `backend/target/somnisense-advanced-backend-0.1.0-SNAPSHOT.jar`, real Uvicorn FastAPI worker with CUDA `P6B_Hardened6B_DualPath_PlattCal_v1`, and ephemeral `postgres:19.0-alpine3.23` container. Leftover container from an earlier pre-fix failure (`somni-b2-smoke-64747`) was removed (`docker ps -a` verified clean; persistent `somnisense-advanced-postgres` on port `5434` remains `healthy`).

---

## 4. Real-Bundle Verification Results

Executed against the real on-disk bundle at `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1`:

- **Verified Bundle SHA-256:** `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
- **Verified Calibrator Package SHA-256:** `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`
- **Artifact Count:** `27` files, all manifest-digested with `allow_pickle=False` and `test_apsaa_pids` fold disjointness enforced.
- **Physical Stress Checks:**
  - `causality_prefix_max_diff`: `0.0`
  - `white_noise_r6_masked_pct`: `100.0%`
  - `clip8_r6_masked_pct`: `100.0%`
  - `dual_missing_abstain_pct`: `100.0%`
- **Regime Hysteresis Verification:** `MAXF1` -> `2` events, `FA_LE_10` -> `1` event, `FA_LE_5` -> `0` events, `FA_LE_5_CONSERVATIVE` -> `0` events.

---

## 5. Security and Independent Code Review Findings

- **Security Auditor (`58f4ea2e`):**
  - Initial pass returned `NEEDS_FIX` (4 Medium, 2 Low: calibrator SHA-256 mismatch ambiguity for enrolled APSAA subjects, metadata path digest verification gap against manifest `verified_digests`, non-atomic `.npz` write hazard, concurrent run race risk, CSV large-file OOM risk, missing `raw_audio_sha256`/`spo2_sha256` pairing check).
  - After targeted hardening across `schemas.py`, `bundle.py`, `quality_audit.py`, `inference_engine.py`, `V5__active_run_unique_index.sql`, and `InferenceOrchestrationService.java`, re-review returned **`SECURED`** (0 blocking findings; 2 informational notes).
- **Independent Code Reviewer (`214c3625`):**
  - Initial pass returned `FAIL` (3 Blockers, 5 Warnings: `.npz` staging/containment, `run_id`/`output_npz_uri` echo integrity, thread-safe `_BundleCache` locking, paired 4-fold calibration averaging order, fractional timestamp causality rounding via `np.ceil`, `rule_masked_pct` denominator alignment, `Double.isFinite` event guards, startup orphan recovery).
  - After remediation across both services, re-review returned **`PASS`** (0 remaining defects).
- **Post-Review Live Smoke Fix & Re-Verification:**
  - During final live multi-process smoke execution, Java 21 `HttpClient`'s default HTTP/2 `h2c` upgrade negotiation caused Uvicorn to reject the first POST body (`422` `locs=[["body"]]`, `Unsupported upgrade request`).
  - Added `.version(HttpClient.Version.HTTP_1_1)` in `InferenceClientConfig.java`, rebuilt the JAR cleanly, re-ran all 3 automated test suites (`64`, `10`, and `9` tests passing with 0 failures), and verified live multi-process E2E execution (`exit 0`).

---

## 6. Maven Build Result

- Command: `.\mvnw.cmd test package` (run inside `backend/`)
- Outcome: **`BUILD SUCCESS`** in `18.357s`
- Artifact Produced: `backend/target/somnisense-advanced-backend-0.1.0-SNAPSHOT.jar` (plus `.original`)
- Tests Executed: `Tests run: 9, Failures: 0, Errors: 0, Skipped: 0`

---

## 7. Remaining Blockers and Limitations

1. **Research Prototype Scope Only (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`):** Trained and calibrated on `APSAA v2.0` (`N=31` subjects). No prospective clinical trial or medical-device regulatory clearance exists; outputs must not be used for clinical diagnosis or treatment decisions.
2. **External Generalization Boundary:** Cross-cohort shifts (microphones, room acoustics, pulse oximeter sampling/artifacts, prevalence differences) are not yet clinically validated at scale for live runtime operation.
3. **Sync Contract Scope:** Only `CONTRACT_A_RETROSPECTIVE` affine offline alignment is implemented and permitted; `CONTRACT_B_STREAMING` and `UNSYNCHRONIZED` sessions remain intentionally blocked.
4. **Live Smoke Synthetic Signal Coverage:** While full `N=31` real APSAA OOF parity (`6.557e-07` max diff) and real 27-file bundle checks were verified directly in Python, the multi-process Spring Boot JAR <-> FastAPI smoke test exercised synthetic WAV/CSV fixtures end-to-end.
5. **Frontend / Simulator Workstreams:** UI pages and virtual simulator streaming UI integration are outside M1-B2 backend/FastAPI scope and belong to subsequent milestones.

---

## 8. Files Changed or Added Across M1-B2 & Finalization

- **FastAPI Service & Tests (`inference_service/`):**
  - `inference_service/somnisense_inference/{schemas,bundle,quality_audit,inference_engine,main}.py`
  - `inference_service/tests/{test_api_and_quality_audit,test_inference_and_stress_matrix}.py`
- **Spring Boot Backend & Tests (`backend/`):**
  - `backend/src/main/java/com/somnisense/advanced/config/{AppProperties,InferenceClientConfig}.java` *(modified in final resumed run to set `HttpClient.Version.HTTP_1_1`)*
  - `backend/src/main/java/com/somnisense/advanced/domain/{ModelVersionEntity,PredictionRunEntity,PredictedEventIntervalEntity,SignalQualityAssessmentEntity}.java`
  - `backend/src/main/java/com/somnisense/advanced/repository/{ModelVersionRepository,PredictionRunRepository,RecordingSessionRepository}.java`
  - `backend/src/main/java/com/somnisense/advanced/web/{ApiDtos,ApiExceptions,SessionController}.java`
  - `backend/src/main/java/com/somnisense/advanced/service/{InferenceProviderPort,FastApiInferenceClient,InferenceOrchestrationService}.java`
  - `backend/src/main/resources/{application.yml,application-local.yml}`
  - `backend/src/main/resources/db/migration/{V5__active_run_unique_index.sql,V6__register_qualified_p6b_model.sql}`
  - `backend/src/test/java/com/somnisense/advanced/{M1AApplicationIntegrationTest,SecurityConfigFailClosedTest,M1B2InferenceIntegrationTest}.java`
- **External Runtime Bundle Manifest (unchanged research weights/datasets):**
  - `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\bundle_manifest.json`
- **Verification Documentation:**
  - `docs/engineering/M1B2_VERIFICATION_REPORT.md` *(created in final resumed run)*

*(All frozen Phase 4A–6B research code in `src/somnisense_advanced/`, original datasets, `SOMNISENSE Basic`, and the Docker Postgres volume remain preserved; zero Git commits or pushes were performed.)*

---

## 9. Final Runtime Activation Decision

- **M1-B2 Milestone Decision:** **PASS WITH CONDITIONS**
- **Runtime Bundle Activation Decision:** The `P6B_Hardened6B_DualPath_PlattCal_v1` bundle is **activated (`active_for_research = true`, `runtime_inference_enabled = true`) as a qualified non-clinical research prototype** (`M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE`) in its external manifest and registered in `V6__register_qualified_p6b_model.sql`.
- **Safe Operational Default:** Spring Boot `application-local.yml` keeps `somnisense.inference.enabled` defaulted to `false` (`${SOMNISENSE_INFERENCE_ENABLED:false}`), preserving M1-A baseline behavior unless the operator explicitly enables live FastAPI inference with an internal service token and bundle root path.
