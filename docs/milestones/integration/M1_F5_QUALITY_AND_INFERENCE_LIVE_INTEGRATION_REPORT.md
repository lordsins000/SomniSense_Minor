# SOMNISENSE ADVANCED — M1-F5 Live Signal Quality Assessment & AI Inference Integration Report

- **Final Readiness Verdict for F6:** **`PASS`**
- **Execution Date:** `2026-12-08`
- **Scope:** Controlled live full-stack qualification integrating the frozen internal Python FastAPI inference service (`127.0.0.1:8090`, `SOMNISENSE_INFERENCE_WORKERS=1`, `torch 2.11.0+cu128` on `cuda`), Spring Boot gateway (`127.0.0.1:8081`, `--spring.profiles.active=local`, `-Xmx512m`, transient `SOMNISENSE_INFERENCE_ENABLED=true`, `SOMNISENSE_SIMULATOR_ENABLED=false`), PostgreSQL 19 (`127.0.0.1:5434`, `somnisense_advanced`), and React 19 + Vite (`127.0.0.1:5173`) on the finalized M1-F3 synthetic session `ADV_SIM_9101` (`0be985d6-3b9f-42d8-85af-8a509cb8aac7`). Port `8091` (simulator service) was kept disabled and closed throughout.

---

## 1. Executive Summary

All static preflight gates, frozen runtime bundle integrity checks (`P6B_Hardened6B_DualPath_PlattCal_v1`, `27` artifacts, `allow_pickle=false`), resource capacity checks (`5.33 GB` free RAM, `7,172 MiB` free RTX 5050 VRAM), live full-stack Signal Quality Assessment (`/signal-quality`), explicit researcher-initiated AI inference (`/inference-runs`), Event Analysis 1 Hz timeline slicing (`/event-analysis`), negative/security boundary verification, and all three regression suites (`pytest` `17/17`, Maven `22/22`, Vitest `15/15` files / `79/79` tests + `typecheck`/`lint`/`vite build`) passed with zero source edits to frozen models or application code.

On `ADV_SIM_9101` (`0be985d6-3b9f-42d8-85af-8a509cb8aac7`, `90 s`, `4,000 Hz` mono WAV + 1 Hz SpO2 CSV with deliberate `t=45` missing sample), explicit Quality Check (`qcId: 860a0496-57f0-4087-a3c5-61c0af16bf84`, `R6_Composite_Hardened6B`) computed `phase6b_qc_24_v1` metrics (`validAudioPct: 100`, `validSpo2Pct: 98.8889`, `clippedMaskedPct: 0`), and explicit P6B AI Inference (`runId: 08e5f8b3-9130-4367-9e90-498da9dc3702`, folds `[0, 1, 2, 3]` `paired_4fold_calibrated_prob_mean`) reached terminal **`COMPLETED`** in `1.077 s` (`outputNpzSha256: 4614750a54b2b8704eae62fd1eb94f84aa2859c7117d6d4ec01b05513af1e6c9`, `4,504` B `.npz` verified on disk). Timeline slicing preserved `t=45` SpO2 as `null` while the Dual-Path audio branch sustained valid non-abstained causal output (`t45Prob: 0.011197`, `abstainPct: 0`, `eventRatePerValidHour: 0`). Two earlier E2E harness attempts (`4edaba3c`, `900453ab`) where the test script stopped `:8090` prematurely before polling completion remain visibly recorded in `prediction_runs` as `FAILED` (`INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT`), clearly separate from the authoritative completed run `08e5f8b3-9130-4367-9e90-498da9dc3702`.

---

## 2. Resource and Environment Readiness

- **Memory & GPU Pre-Check:** `FreeRAM_GB: 5.33` / `TotalRAM_GB: 23.64`; `NVIDIA GeForce RTX 5050 Laptop GPU`: `8,151 MiB` total, `7,172 MiB` free, `739 MiB` used (desktop process `PID 22792` only, zero Python/PyTorch compute jobs).
- **Docker / Container Memory:** `somnisense-advanced-postgres`: `36.75 MiB` (`Up (healthy)`, `127.0.0.1:5434`, `PID 31880`); `vmmemWSL`: `1,656.2 MB`; all 5 `SOMNISENSE Basic` containers untouched.
- **Worker & JVM Constraints:** Enforced `SOMNISENSE_INFERENCE_WORKERS=1` (`1` Uvicorn worker only) and `-Xmx512m` on Spring Boot (`127.0.0.1:8081`). Python interpreter verified as `Python 3.12.16` at `inference_service/.venv/Scripts/python.exe`.

---

## 3. Verified Inference Contract

Inspected `InferenceOrchestrationService.java`, `FastApiInferenceClient.java`, `AppProperties.java`, `InferenceClientConfig.java`, `SessionController.java`, `main.py`, `schemas.py`, `bundle.py`, `quality_audit.py`, `inference_engine.py`, `audio_safety.py`, `audio_quality_phase6b.py`, and `causal_temporal.py`:

| Contract Question | Verified Specification |
|---|---|
| 1. Quality endpoint | Gateway `POST /api/v1/sessions/{sessionId}/quality-check` -> FastAPI `POST /internal/v1/quality-audit` |
| 2. Inference endpoint | Gateway `POST /api/v1/sessions/{sessionId}/runs` (`202`), poll `GET .../runs/{runId}`, `GET .../events`, `GET .../timeline` -> FastAPI `POST /internal/v1/infer` & `/internal/v1/timeline-slice` |
| 3. Required lifecycle state | Non-purged, non-`FAILED`/`ARCHIVED`, finalized (`finalizedAt != null`) |
| 4. Required stream assets | At least one verified asset (`RAW_AUDIO_WAV` PCM16 `1..2` ch `4,000..48,000` Hz and/or valid `SPO2_1HZ_CSV`), SHA-256 matched |
| 5. Duration bounds | `(0, 172_800]` s (`48 h`); FastAPI `n_target_1hz >= 1` (`<= 172_800`). No hard `120 s` minimum reject gate exists |
| 6. Minimum audio samples | `>= 1` frame (`.>= 2` samples under affine sync; identity `4,000` samples/s) |
| 7. Minimum SpO2 samples | `>= 1` CSV row; for `t > 1,800 s`, paired long-audio `spo2_density >= 0.01` |
| 8. Coverage bounds | `overlap_s > 0.0`; if `t > 1,800 s`, `coverage_ratio >= 0.05` |
| 9. Sync contract | Strictly `CONTRACT_A_RETROSPECTIVE` (`slope` in `[0.1, 10.0]`, `|intercept| <= 172_800`) |
| 10. Quality eligibility | Persistent `signal_quality_assessments` row required in DB before `POST .../runs` (`QUALITY_ASSESSMENT_REQUIRED` otherwise) |
| 11. Model availability | `model_versions` active DB row + verified `runtime_bundles` manifest with `runtime_inference_enabled: true` |
| 12. Resource estimate | `90 s` @ `4 kHz`: `est_audio_mem_bytes ~ 270.4 MiB` (`<< 6,144 MiB` lease ceiling); `~1.1 s` 4-fold execution |
| 13. `90 s` recording eligibility | **Eligible** (`test_inference_and_stress_matrix.py:208` also exercises 90 s). `CausalCNN1D` (`RF=121 s`) uses left-only causal padding (`F.pad(x, (pad, 0))`) with `0.0 s` future lookahead |

---

## 4. Synthetic Recording Eligibility (`ADV_SIM_9101`)

Session `0be985d6-3b9f-42d8-85af-8a509cb8aac7` (`ADV_SIM_9101`, `SYNTHETIC_SIM`, `CONTRACT_A_RETROSPECTIVE`, finalized `2026-12-08T07:49:36+05:30`, `duration_seconds: 90`, mono `4,000 Hz` PCM16 WAV `720,044` B + `90`-row SpO2 CSV `899` B with deliberate missing value at `t=45`) satisfied every gateway and FastAPI prerequisite without modification or gate relaxation.

---

## 5. Runtime Bundle Integrity

Verified before model loading against `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` and PostgreSQL `model_versions`:
- `bundle_id`: `P6B_Hardened6B_DualPath_PlattCal_v1`, `bundle_version`: `1.0.0`, `qualification_status`: `M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE`, `active_for_research`: `true`, `runtime_inference_enabled`: `true`.
- `artifact_count`: `27`, `manifest_verified`: `true`, `MODEL_PATHS_EXIST`: `true`.
- `bundle_sha256`: `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` (exact match across manifest, `/internal/v1/health`, and DB `model_versions`).
- `calibrator_sha256`: `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` (exact match across fold commitment and DB `model_versions`).
- `allow_pickle=False` and `weights_only=True` verified across `inference_engine.py`, `causal_temporal.py`, `multimodal_fusion_phase6a.py`, `main.py`, and `/internal/v1/health`.

---

## 6. Internal Inference Service Startup (`127.0.0.1:8090`)

- Launched single-worker Uvicorn (`PID 36600`): `inference_service\.venv\Scripts\python.exe -m uvicorn somnisense_inference.main:app --host 127.0.0.1 --port 8090 --workers 1` with ephemeral in-memory `SOMNISENSE_INTERNAL_SERVICE_TOKEN` (>= 16 chars), `PYTHONPATH=inference_service;src`, and `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage`.
- `GET /internal/v1/health` (valid `X-Internal-Service-Token`): HTTP `200`, `status: "UP"`, `torch_version: "2.11.0+cu128"`, `torch_device: "cuda"`, `allow_pickle: false`, `inference_enabled: true`, `manifest_verified: true`.
- Unauthenticated / wrong-token health requests returned `401 INVALID_INTERNAL_TOKEN`; `/openapi.json` returned `404`. Port `8091` remained closed (`port8091Closed: true`).

---

## 7. Spring Boot Integration (`127.0.0.1:8081`)

- Launched `backend\target\somnisense-advanced-backend-0.1.0-SNAPSHOT.jar` with `-Xmx512m --spring.profiles.active=local`, `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage`, `SOMNISENSE_INFERENCE_ENABLED=true`, `SOMNISENSE_SIMULATOR_ENABLED=false`, and transient `SOMNISENSE_INTERNAL_SERVICE_TOKEN` (no simulator token injected).
- Flyway validated 9 migrations (`v9`), Hibernate `ddl-auto=validate` passed, `/actuator/health` returned `200 UP`, `/api/v1/models` exposed `P6B_Hardened6B_DualPath_PlattCal_v1` active, and `/simulator/playbacks` failed closed with `501 SIMULATOR_SERVICE_DISABLED`.

---

## 8. Quality Assessment Live Results (`/signal-quality`)

- Opened `/signal-quality?sessionId=0be985d6-3b9f-42d8-85af-8a509cb8aac7` (`researcher.f3`): `postQualityChecksBeforeClick: 0`.
- Triggered `Run Signal Quality Check` (`R6_Composite_Hardened6B`) -> `POST /api/v1/sessions/0be985d6-.../quality-check` returned `201`:
  - `qcId`: `860a0496-57f0-4087-a3c5-61c0af16bf84`
  - `qcSchemaVersion`: `phase6b_qc_24_v1` (`24` quantile entries verified in `featureQuantiles`)
  - `validAudioPct`: `100`, `validSpo2Pct`: `98.8889` (`89/90` s, excluding `t=45` without interpolation), `clippedMaskedPct`: `0`
  - Confirmed zero auto-inference triggered post-QC (`postRunsAfterQc: 0`).

---

## 9. Explicit Inference Execution (`/inference-runs`)

- Opened `/inference-runs` (`postRunsBeforeConfirm: 0`), verified active model registry & QC prerequisite checklist, clicked `Review & Initiate AI Inference` -> `Confirm & Enqueue Inference Run` -> `POST .../runs` returned `202 Accepted` (`runId: 08e5f8b3-9130-4367-9e90-498da9dc3702`).
- `inference_f5.log` confirmed `POST /internal/v1/infer` executed cleanly (`200 OK`) across `folds_executed: [0, 1, 2, 3]`, `aggregation_policy: "paired_4fold_calibrated_prob_mean"`, `n_seconds: 90`.
- UI polled `GET .../runs` and rendered terminal `COMPLETED` at `03:07:56.114539Z` (`1.077 s` wall time).

---

## 10. Prediction Result and Abstention Semantics

- **Terminal Status & Parameters:** `jobStatus: "COMPLETED"`, `calibrationStatus: "CALIBRATED_TRAIN_ONLY"`, `operatingRegime: "MAXF1"` (`hysteresisConfig: {smooth_s: 1, t_enter: 0.45, t_exit: 0.30, merge_gap_s: 5, min_dur_s: 10}`), `qcRuleProfile: "R6_Composite_Hardened6B"`, `applyQualitySafetyRules: true`, `hardQualityMaskedReasons: []`.
- **Modality Gate & `t=45` Semantics:**
  - `abstainPct: 0`, `audioActivePct: 100`, `spo2ActivePct: 98.8889`, `meanGatePhys: 1.030905`, `meanGateAudio: 1.938608`, `maxGateAudioObserved: 1.945415`, `eventRatePerValidHour: 0` (`0` candidate events persisted).
  - Live `/timeline?startS=0&endS=90&downsampleFactor=1` returned `nPoints: 90`; at `t=45`: `t45Spo2: null` (missing sample preserved), `t45Abstain: false`, `t45Prob: 0.011197` (Dual-Path fusion fell back cleanly onto valid audio branch).
  - Non-clinical framing (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`, `SYNTHETIC FIXTURE - NON-CLINICAL TEST DATA`) enforced across all responses and screens.

---

## 11. Database Persistence

Queried PostgreSQL (`somnisense_advanced`) post-run:
- **`signal_quality_assessments` (`3` rows):** Authorizing latest row `860a0496-57f0-4087-a3c5-61c0af16bf84` (plus prior harness runs `eb59e6bb-...`, `e8175e16-...`), all `valid_audio_pct=100`, `valid_spo2_pct=98.8889`, `clipped_masked_pct=0`.
- **`prediction_runs` (`3` rows):**
  - Authoritative M1-F5 completed run: `08e5f8b3-9130-4367-9e90-498da9dc3702` (`job_status=COMPLETED`, `quality_assessment_id=860a0496-...`, `model_version_id=362b2aba-...`, `output_npz_uri=sessions/0be985d6-.../runs/08e5f8b3-....npz`, `output_npz_sha256=4614750a...`).
  - Two earlier pre-fix harness runs (`4edaba3c-66a1-4171-a00d-db51920262ce`, `900453ab-ebc6-4f47-8f3e-57ef5a2ed5f6`): `FAILED` (`INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT`), from early E2E harness teardown timing prior to fixing `createdRunId` wait tracking.
- **`predicted_event_intervals`:** `0` rows (matching `event_rate_per_valid_hour=0`).
- **`audit_logs` (`30` action/outcome groups):** Includes `QUALITY_AUDIT_RUN=3`, `RUN_ENQUEUED=3`, `RUN_COMPLETED=1`, `RUN_FAILED=2`, `RUN_EVENTS_READ=1`, `RUN_TIMELINE_READ=1`, `MODEL_LIST=5`, `HTTP_POST DENY=23`, `QUALITY_AUDIT_UNFINALIZED=3`, `RUN_ENQUEUE_UNFINALIZED=3`.

---

## 12. Model and Calibration Provenance

`prediction_runs` links `model_version_id = 362b2aba-b566-433d-ab0b-dd23cf7dba4f` (`P6B_Hardened6B_DualPath_PlattCal_v1`, `bundle_sha256: 8c4b0169...`) and `calibrator_sha256: 30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` to `quality_assessment_id = 860a0496-57f0-4087-a3c5-61c0af16bf84` and `session_id = 0be985d6-3b9f-42d8-85af-8a509cb8aac7`.

---

## 13. Artifact Integrity

- **Disk `.npz` Verification:** `I:\SOMNISENSE_ADVANCED_DATA\app_storage\sessions\0be985d6-3b9f-42d8-85af-8a509cb8aac7\runs\08e5f8b3-9130-4367-9e90-498da9dc3702.npz` (`4,504` bytes), `Get-FileHash` SHA-256 = `4614750a54b2b8704eae62fd1eb94f84aa2859c7117d6d4ec01b05513af1e6c9` (1-to-1 match with `prediction_runs.output_npz_sha256`).
- **Pre-Existing Assets & `.staging`:** All 5 baseline/F3 stream assets intact with matching SHA-256 hashes; `STAGING_FILE_COUNT=0`.

---

## 14. Browser-to-Gateway Isolation

Verified via Chromium CDP `Network` & `Runtime` logs (`f5_e2e_result.json` `isolationCheck`):
- `browserCallsTo8090: 0`, `browserCallsTo8091: 0`, `browserCallsTo8081Direct: 0`.
- `localStorageLen: 0`, `sessionStorageLen: 0`, `leakedTokenSeen: false`, `consoleErrors: []`, `pageErrors: []`.
- Fail-closed defaults verified post-shutdown: `.env` (`ENV_PERSISTENT_FLAGS_COUNT=0`), `application.yml` & `application-local.yml` still default `SOMNISENSE_INFERENCE_ENABLED:false` and `SOMNISENSE_SIMULATOR_ENABLED:false`.

---

## 15. Security and Negative Tests

| Scenario | Target / Condition | HTTP | Code / Outcome |
|---|---|---|---|
| Missing / wrong internal token | `:8090/internal/v1/health` | `401` | `INVALID_INTERNAL_TOKEN` |
| Internal OpenAPI docs | `:8090/openapi.json` | `404` | `Not Found` |
| Unauthenticated QC / Run | `POST .../quality-check` & `/runs` | `401` | `Authentication required` |
| Unauthorized roles / non-owner | `ml_operator`, `clinician_reviewer`, `researcher.other` | `403` | `Access denied` |
| Invalid session UUID | `POST .../not-a-uuid/quality-check` | `400` | `MALFORMED_REQUEST` |
| Unfinalized session (`6e058521`) | `POST .../quality-check` & `/runs` (`live_res`) | `409` | `SESSION_NOT_FINALIZED` |
| Duplicate active run | `POST .../runs` while `08e5f8b3` in flight | `409` | `RUN_ALREADY_IN_PROGRESS` |
| Unknown / inactive model tag | `UNKNOWN_MODEL_XYZ` / `..._PENDING` | `400` / `501` | `UNKNOWN_MODEL_TAG` / `INFERENCE_SERVICE_M1B_PENDING` |
| Bad bundle hash / bad sync contract | Direct `:8090/internal/v1/infer` | `409` / `400` | `BUNDLE_SHA256_MISMATCH` / `UNAPPROVED_SYNC_CONTRACT` |
| Disabled simulator / stopped `:8090` | `POST .../simulator/playbacks` / `POST .../quality-check` | `501` / `504` | `SIMULATOR_SERVICE_DISABLED` / `INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT` |

---

## 16. Resource Consumption

- **GPU (`nvidia-smi`) During Active Run:** `RTX 5050 Laptop GPU`, `8,151 MiB` total, `7,074 MiB` free, `836 MiB` used (~`97 MiB` VRAM delta over `739 MiB` baseline for PyTorch + 4-fold P6B checkpoints), `6%` GPU utilization, `computeApps` single Python PID `36600`.

---

## 17. Exact Commands & HTTP Results

- E2E live runner: `node ...\scratch\run_f5_e2e.mjs` -> `EXIT=0` (`25 s`), generating `f5_e2e_result.json`, `inference_f5.log`, `backend_f5.log`, `vite_f5.log`, and screenshots (`f5_signal_quality.png`, `f5_inference_run.png`, `f5_event_analysis.png`).
- Key live HTTP sequence through `:5173`: `POST /dev-auth/token` (`200`) -> `GET /quality` (`200`) -> `POST /quality-check` (`201`) -> `GET /models` (`200`) -> `GET /runs` (`200`) -> `POST /runs` (`202`) -> `GET /runs` (`200`) -> `GET /runs/{runId}/events` (`200`) -> `GET /runs/{runId}/timeline` (`200`).

---

## 18. Test Suite Results (Strictly Separated by Scope)

- **Inference Service (`pytest`, unit + FastAPI `TestClient`):** `17/17` passed (`14.26 s` host; `32.07 s` QA re-run).
- **Backend (`.\mvnw.cmd test`, Testcontainers PG + unit + spawned FastAPI integration):** `22/22` passed (`0` failures, `0` errors, `0` skipped in `44.187 s`; 8 non-Docker unit tests also re-verified by QA in sandbox).
- **Frontend (`npm run typecheck; npm run lint; npm test; npm run build`, `jsdom`/mocked HTTP):** `15/15` Vitest files, `79/79` tests passed (`30.03 s` / `30.74 s`), `tsc -b --noEmit`, `eslint .`, `vite build` (`2437` modules) all exit `0`.
- **Actual Live Full-Stack Browser E2E:** `run_f5_e2e.mjs` (`EXIT=0`), `qcId: 860a0496-...` + `runId: 08e5f8b3-...` `COMPLETED`.

---

## 19. Independent Code Review

- **Verdict (`independent-code-reviewer`, read-only):** **`PASS`** (`0` blockers, `0` warnings; confirmed zero F5 source modifications, fail-closed defaults intact, explicit notes on `4edaba3c`/`900453ab` harness interruptions and E2E vs `M1C4EndToEndWorkflowIntegrationTest` coverage boundaries).

---

## 20. Security Auditor Verdict

- **Verdict (`security-auditor`, read-only):** **`PASS`** (zero token/secret leaks, browser storage/isolation verified, fail-closed configs preserved, internal FastAPI `allow_pickle=false`/`weights_only=True` and gateway RBAC verified).

---

## 21. QA Verification Verdict

- **Verdict (`qa-verification-engineer`, read-only):** **`PASS`** (with documented sandbox boundaries — re-ran `pytest` `17/17`, `frontend` checks `79/79`, non-Docker Maven `8/8`, inspected `I:\` structure & `bundle_manifest.json`; Docker `22/22` Maven, host ports, DB rows, and `.npz` SHA-256 verified directly on host).

---

## 22. Exact Changed Files

- **Code / Config / Model Files Modified:** **None** (`0` files modified in `.env`, `.env.example`, `frontend/`, `backend/`, `inference_service/`, `simulator/`, `simulator_service/`, `src/`, `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\`).
- **Report Added:** [M1_F5_QUALITY_AND_INFERENCE_LIVE_INTEGRATION_REPORT.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F5_QUALITY_AND_INFERENCE_LIVE_INTEGRATION_REPORT.md).

---

## 23. Git and Preservation Verification

- Zero commits, resets, pushes, or `git` history changes executed (`git status --short` unchanged from M1-F4 baseline).
- Preserved all 3 untouched `ADV_SIM_9001` sessions (`6e058521-...`, `85f4f56f-...`, `b5b711fe-...`), finalized `ADV_SIM_9101` (`0be985d6-...`), all 27 frozen bundle files, all 5 `SOMNISENSE Basic` Docker containers (`Up (healthy)`), and Apache `httpd.exe` (`0.0.0.0:8080`). `F:` was never touched.

---

## 24. Remaining Conditions and F6 Readiness

- **Post-Test Runtime State:** Inference (`:8090`), Spring Boot (`:8081`), Vite (`:5173`), and Chromium (`9237`) stopped cleanly (ports `8081`, `8090`, `8091`, `5173` closed); `somnisense-advanced-postgres` (`127.0.0.1:5434`) remains healthy with persisted quality audit `860a0496-...` and completed inference run `08e5f8b3-...`.
- **F6 Readiness:** **Ready for M1-F6.** Both Simulator (`M1-F4`) and Quality + P6B Inference (`M1-F5`) paths are verified live end-to-end with persisted causal results on `ADV_SIM_9101` ready for final event-analysis and end-to-end qualification checks.
