# SOMNISENSE ADVANCED — M1-F6 Complete Researcher Workflow & Event Analysis E2E Qualification Report

- **Final Qualification Verdict:** **`PASS`**
- **Execution Date:** `2026-12-08`
- **Qualification Scope:** Simultaneous live end-to-end verification across PostgreSQL 19 (`127.0.0.1:5434`), FastAPI Inference Service (`127.0.0.1:8090`, CUDA, `--workers 1`), FastAPI Simulator Service (`127.0.0.1:8091`, `workers=1`), Spring Boot REST Gateway (`127.0.0.1:8081`, `--spring.profiles.active=local`, `-Xmx512m`), and React 19 + Vite Frontend (`127.0.0.1:5173`) driven through real Chromium DevTools Protocol (CDP) browser automation on finalized synthetic recording **`ADV_SIM_9101`** (`0be985d6-3b9f-42d8-85af-8a509cb8aac7`), reusing persisted Signal Quality Assessment **`860a0496-57f0-4087-a3c5-61c0af16bf84`** and completed P6B Prediction Run **`08e5f8b3-9130-4367-9e90-498da9dc3702`**.

---

## 1. Executive Summary

All 7 researcher-facing screens (`Overview`, `Recordings`, `Recording Detail`, `Virtual Simulator`, `Signal Quality`, `AI Inference Runs`, and `Event Analysis`), cross-service security boundaries, fail-closed configurations, data-lineage guarantees, post-run resource/database reconciliations, and all four repository automated verification suites passed cleanly with zero source-code edits to Java, React, Python, Flyway migrations, or frozen Phase 4A–6B research models.

An initial live browser run caught three bugs solely inside the temporary E2E verification script (`run_f6_e2e.mjs`: mismatched `'Reset View'` vs rendered `'Reset'` button label, narrow `[aria-labelledby="timeline-viewer-heading"]` text selector, and viewport-clipped PNG captures). After fixing only that temporary harness script and re-running live 5-service E2E (`EXIT=0` in `30 s`) without altering application code or creating any new database/artifact rows, all boolean assertions (`zoomInteractionTriggeredNewSlice: true`, `hasSynchronizedDisclosure: true`, `hasSyntheticDisclosure: true`, `hasNonClinicalDisclosure: true`, `svgRendered: true`) and full-page screenshots (`f6_simulator.png`, `f6_signal_quality.png`, `f6_inference_runs.png`, `f6_event_analysis.png`) confirmed complete end-to-end fidelity.

---

## 2. Pre-Flight System, Docker, Port, and Resource Readiness

- **Host Compute & GPU Pre-Check:** `FreeRAM_GB: 5.91` / `TotalRAM_GB: 23.64`; `NVIDIA GeForce RTX 5050 Laptop GPU`: `8,151 MiB` total, `7,172 MiB` free, `739 MiB` used (desktop session `PID 22792` only).
- **PostgreSQL & Docker State:** `somnisense-advanced-postgres` running cleanly (`36.41 MiB`, `127.0.0.1:5434`, `Up (healthy)`). All five unrelated `SOMNISENSE Basic` containers (`somnisense-frontend-1`, `somnisense-backend-1`, `somnisense-postgres-1`, `somnisense-ai-service-1`, `somnisense-simulator-worker-1`) remained healthy and untouched throughout.
- **Unrelated Host Port Preservation:** Apache `httpd.exe` (`PID 7264`) on `0.0.0.0:8080` remained untouched. Ports `5173`, `8081`, `8090`, and `8091` were confirmed free (`CLOSED`) prior to M1-F6 bring-up.

---

## 3. Pre-F6 Database, Storage, and Artifact Lineage Reconciliation

Before starting live E2E services, PostgreSQL `somnisense_advanced` and canonical disk storage (`I:\SOMNISENSE_ADVANCED_DATA\app_storage\`) matched 1-to-1:

| Entity / Artifact | Pre-F6 Observed State |
|---|---|
| `recording_sessions` | `4` rows (`3` unfinalized `ADV_SIM_9001` baseline rows untouched + `1` finalized `ADV_SIM_9101` `0be985d6-3b9f-42d8-85af-8a509cb8aac7`, `SYNTHETIC_SIM`, `CONTRACT_A_RETROSPECTIVE`, `READY`) |
| `stream_assets` on `0be985d6-...` | `2` verified assets (`RAW_AUDIO_WAV` `720,044` B `3d480938ca0998...`; `SPO2_1HZ_CSV` `899` B `3492b4c72c023f...`, `90` rows `t=0..89`, missing sample at `t=45`) |
| `signal_quality_assessments` | `3` rows ending with authorizing QC `860a0496-57f0-4087-a3c5-61c0af16bf84` (`phase6b_qc_24_v1`) |
| `prediction_runs` | `3` rows (`4edaba3c` & `900453ab` historical F5 `FAILED` runs + authoritative `08e5f8b3-9130-4367-9e90-498da9dc3702` `COMPLETED`) |
| `predicted_event_intervals` | `0` rows |
| `model_versions` active bundle | `P6B_Hardened6B_DualPath_PlattCal_v1` (`8c4b01697e951537...`, calibrator `30c8c8a2d3e16862...`) |
| Persisted `.npz` artifact | `4,504` B at canonical `app_storage` path, SHA-256 `4614750a54b2b8704eae62fd1eb94f84aa2859c7117d6d4ec01b05513af1e6c9` |

---

## 4. Simultaneous 5-Service Topology & Fail-Closed Configuration

During live E2E execution (`run_f6_e2e.mjs`), all five tiers ran concurrently within strict host budgets and isolated ephemeral credentials:

1. **PostgreSQL 19 (`127.0.0.1:5434`):** Existing healthy container (`somnisense-advanced-postgres`).
2. **FastAPI Simulator (`127.0.0.1:8091`):** Single worker (`somnisense_sim_service.main`), `GET /internal/v1/health` -> `200 OK` (`milestone_stage: M1-C3`, `contract_enforcement: CONTRACT_A_RETROSPECTIVE`, `active_playback_slots: 0`, `max_playback_slots: 32`), ephemeral 24-byte `SIM_TOKEN`.
3. **FastAPI Inference (`127.0.0.1:8090`):** Single Uvicorn worker (`--workers 1`, `SOMNISENSE_INFERENCE_WORKERS=1`, `torch 2.11.0+cu128` on `cuda`), `GET /internal/v1/health` -> `200 OK` (`allow_pickle: false`, `manifest_verified: true`, `artifact_count: 27`, `bundle_id: P6B_Hardened6B_DualPath_PlattCal_v1`, `bundle_sha256: 8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`), distinct ephemeral 24-byte `INF_TOKEN`.
4. **Spring Boot REST Gateway (`127.0.0.1:8081`):** `--spring.profiles.active=local`, `-Xmx512m`, transient child-process env `SOMNISENSE_INFERENCE_ENABLED=true`, `SOMNISENSE_SIMULATOR_ENABLED=true`; `GET /actuator/health` -> `200 UP` (`liveness`, `readiness`).
5. **React 19 + Vite (`127.0.0.1:5173`):** Proxying `/api`, `/dev-auth`, and `/actuator/health` exclusively to `127.0.0.1:8081`.

- **Active Runtime GPU Measurement (all 5 services up):** `NVIDIA GeForce RTX 5050 Laptop GPU, 8151 MiB, 7172 MiB, 739 MiB, 7 %`.
- **Fail-Closed Defaults Verified in Repo & `.env`:** [application.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml) keeps `spring.profiles.default: prod`, `local-dev-auth-enabled: false`, `somnisense.inference.enabled: ${SOMNISENSE_INFERENCE_ENABLED:false}`, `somnisense.simulator.enabled: ${SOMNISENSE_SIMULATOR_ENABLED:false}`, `springdoc` disabled (`false`). [application-local.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml) retains `${SOMNISENSE_INFERENCE_ENABLED:false}` and `${SOMNISENSE_SIMULATOR_ENABLED:false}`. `.env` contains zero `SOMNISENSE_*ENABLED` flags or internal service tokens.

---

## 5. Complete Researcher Workflow Walkthrough (7 Screens)

Authenticated interactively in Chromium CDP as `researcher.f3` (`researcher_analyst`) via proxied `POST http://127.0.0.1:5173/dev-auth/token` and walked sequentially across all seven views with zero `consoleErrors` and zero `pageErrors`:

1. **`Overview` (`/`)**: Gateway health badge `200 UP`; session navigation ready.
2. **`Recordings` (`/recordings`)**: Session list rendered (`ADV_SIM_9101` owned by `researcher.f3`).
3. **`Recording Detail` (`/recordings/0be985d6-3b9f-42d8-85af-8a509cb8aac7`)**: `Finalized (Streams Locked)`, `Checksum Verified`, cross-links to Simulator, Signal Quality, Inference Runs, and Event Analysis.
4. **`Virtual Simulator` (`/simulator`)**: Deterministic transport, bounded signal windows, `t=45` gap preservation, clean teardown.
5. **`Signal Quality` (`/signal-quality`)**: Retrieved persisted QC `860a0496-57f0-4087-a3c5-61c0af16bf84` without re-triggering (`postQualityChecksCount: 0`).
6. **`AI Inference Runs` (`/inference-runs`)**: Retrieved persisted completed run `08e5f8b3-9130-4367-9e90-498da9dc3702` without re-triggering (`postRunsCount: 0`).
7. **`Event Analysis` (`/event-analysis`)**: Synchronized 1 Hz SVG timeline, interactive zoom/reset, and honest 0-event inspection.

---

## 6. Virtual Simulator & Missing-Sample (`t=45`) Window Verification

- **No Auto-Playback on Navigation:** `active_playback_slots: 0` immediately upon opening `/simulator`.
- **Full Transport Lifecycle via Gateway:** `Initialize Playback Slot` (`201`) -> `Play` (`PLAYING`) -> `Pause` (`PAUSED`) -> `Resume` (`PLAYING`) -> `4x` speed (`4x speed`) -> `Pause` -> `10s` window -> `Seek 40` -> `Refresh Window` (`00:40.0 (40.00 s)`) -> `Seek 87` -> `Resume` -> `End of recording reached (90.00 s)` -> `Stop (Rewind 0s)` (`STOPPED`, `0.00 s`) -> `Release Slot` (`DELETE`, `204`, `slotsAfterRelease: 0`).
- **Missing SpO2 at `t=45` & Audio Preview:** In the `[40.00, 50.00) s` window (`f6_simulator.png`), `PCM16 Acoustic Amplitude Envelope Preview` rendered `40,000` frames (`160,000 / 40,000`, `4000 Hz · 1ch · 16-bit`, `Peak 3.7% FS RMS 2.0% FS`), and `Physiological SpO2 & Synchronized CSV Window` displayed `89 valid · 1 missing total` (`9 / 1` in window), broken dashed amber gap line at `45.00 s`, and amber pill `Missing (null)` (`spo2T45: { timestampS: 45, spo2: null, extraValues: [] }`).
- **Zero Side Effects:** `noAutoInferenceTriggered: true`.

---

## 7. Signal Quality Assessment Retrieval & Provenance

- Rendered persisted immutable QC **`860a0496-57f0-4087-a3c5-61c0af16bf84`** (`12/8/2026, 8:37:53 AM`, `phase6b_qc_24_v1`, `CONTRACT_A_RETROSPECTIVE`, `R6 Composite Hardened 6B`) alongside both historical QC rows (`3 record(s)`).
- Displayed summary metrics (`100.00%` Aligned & Finite Audio Coverage, `98.89%` Valid SpO2 Coverage, `0.00%` Rail-Clipped Masked Timeline) and all `24 feature(s)` of `qc6b_*` quantiles (`p0`, `p50`, `p95`, `p99`, `p100`) cleanly (`f6_signal_quality.png`).
- Verified zero new `POST .../quality-check` calls (`postQualityChecksCount: 0`).

---

## 8. Inference Run Retrieval, Calibration & Gate Provenance

- Rendered `Registered Runtime Models` (`1 active / 2 total`: `P6B_Hardened6B_DualPath_PlattCal_v1` `Active for Research`, placeholder `PENDING` `Inactive`) and `3 run(s)` (`COMPLETED 08e5f8b3-...` plus both historical `FAILED` runs).
- Verified every rendered metric and SHA-256 lineage value in `f6_e2e_result.json` & `f6_inference_runs.png`:
  - `Predicted Event Rate (/valid hr)`: `0.00 / valid hr` (*"Non-abstained denominator only; NOT polysomnographic AHI."*)
  - `Abstained Timeline`: `0.00%`
  - `Effective Audio Coverage`: `100.00%` (`R6_Composite_Hardened6B (Enabled)`)
  - `Valid SpO2 Coverage`: `98.89%`
  - `Mean Gate Phys (0–2 logit scale)`: `1.0309`; `Mean Gate Audio (0–2 logit scale)`: `1.9386`; `Max Gate Audio Observed`: `1.9454`
  - `Bundle SHA-256`: `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
  - `Calibrator SHA-256`: `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` (`CALIBRATED_TRAIN_ONLY`)
  - `Output NPZ SHA-256`: `4614750a54b2b8704eae62fd1eb94f84aa2859c7117d6d4ec01b05513af1e6c9`
  - `Authorizing QC Reference`: `860a0496-57f0-4087-a3c5-61c0af16bf84`
  - `Hysteresis Config Used`: `t_enter=0.45, t_exit=0.3, smooth=1s, gap=5s, min_dur=10s` (`MAXF1 · CONTRACT_A_RETROSPECTIVE`)
- Verified zero new `POST .../runs` calls (`postRunsCount: 0`).

---

## 9. Event Analysis & Synchronized Timeline Visualization

On `/event-analysis` (`f6_e2e_result.json` & `f6_event_analysis.png`):
- **Honest Zero-Event State:** `eventsCount: 0`, rendering `"Zero Predicted Event Intervals — No evaluated segments crossed hysteresis thresholds (MAXF1). Note: zero predicted event intervals does not establish a clinically normal recording, and clinical interpretation remains out of scope."` (`Selected Event Candidate Detail`: `"No Event Interval Selected"`).
- **Synchronized 4-Track SVG Timeline (`svgRendered: true`):**
  - Header badges: `Sync Verified (CONTRACT_A_RETROSPECTIVE)` (`hasSynchronizedDisclosure: true`) and `1 Hz Native Resolution`.
  - Track 1 (`Event Candidates (0 shown in window)`), Track 2 (`Calibrated Event Probability [0-1] & Abstention`), Track 3 (`Physiological SpO2 (%) — Missing/Null Gaps Preserved (Never Interpolated)` visibly broken at `45s` grey band, `Valid SpO2 pts: 89 Valid Score pts: 90 Abstained pts: 0`), Track 4 (`Model Audio-Branch Activity & Bounded Gate Weights (0-2.0 Logit Scale · Not Raw Audio Waveform)`).
  - Unexposed modality disclosures cleanly shown: `Audio Waveform / Envelope: Not in /timeline`, `Heart Rate (HR_1HZ_CSV): Unavailable`, `Reference Annotations: Unavailable`.
- **Slice Interaction (`Zoom In` -> `Reset`):**
  - Initial load: `GET .../timeline?startS=0&endS=90&downsampleFactor=1` (`200 OK`, `nPoints: 90`).
  - After clicking `Zoom In`: `GET .../timeline?startS=22&endS=68&downsampleFactor=1` (`200 OK`, `nPoints: 46`, `zoomInteractionTriggeredNewSlice: true`, confirmed in `inference_f6.log`).
  - After clicking `Reset`: restored `Window [0 s, 90 s)` from client cache cleanly.
- **Exact `t=45` Multimodal Telemetry in `[0, 90)`:**
  - `t45Spo2: null`
  - `t45PhysEff: false` (`t45GatePhys: 0`)
  - `t45AudioEff: true` (`t45GateAudio: 1.945415`)
  - `t45Prob: 0.011197`, `t45Abstain: false`

---

## 10. Browser Isolation & Gateway Boundary Enforcement

Verified directly from browser storage and all `47` intercepted network requests (`networkSummary` in `f6_e2e_result.json`):
- `localStorageLen: 0`, `sessionStorageLen: 0` (in-memory JWT token store only; cleared cleanly on `Sign Out`).
- `leakedTokenSeen: false`.
- `browserCallsTo8090: 0`, `browserCallsTo8091: 0`, `browserCallsTo8081Direct: 0`. Every browser API request resolved exclusively through relative `http://127.0.0.1:5173/...` paths proxied by Vite (`vite.config.ts`) to `127.0.0.1:8081`.
- `consoleErrors: []`, `pageErrors: []`.

---

## 11. Cross-Service Token Isolation

- `simRejectsInfToken`: Sending `INF_TOKEN` directly to `http://127.0.0.1:8091/internal/v1/health` returned HTTP **`401`** (`INVALID_INTERNAL_TOKEN`).
- `infRejectsSimToken`: Sending `SIM_TOKEN` directly to `http://127.0.0.1:8090/internal/v1/health` returned HTTP **`401`** (`INVALID_INTERNAL_TOKEN`).

---

## 12. Negative RBAC, State-Guard & Service-Failure Matrix

| Test Vector | Endpoint / Action | HTTP Status | Observed Error Code / Response |
|---|---|---|---|
| Unauthenticated timeline | `GET .../runs/08e5f8b3-.../timeline` (no Bearer) | `401` | `Authentication required` |
| Unauthorized role (`ml_operator`) | `GET .../runs/08e5f8b3-.../timeline` | `403` | `Access denied` |
| Unassigned reviewer (`clinician_reviewer`) | `GET .../runs/08e5f8b3-.../timeline` | `403` | `Access denied` |
| Non-owner researcher (`researcher.other`) | `GET .../runs/08e5f8b3-.../events` | `403` | `Access denied` |
| Unfinalized session playback (`6e058521-...`) | `POST .../simulator/playbacks` | `409` | `SESSION_NOT_FINALIZED` |
| Simulator restart volatility | Stop/restart `:8091` -> `active_playback_slots: 0`; access prior slot `5fd204b4-...` | `404` | `PLAYBACK_INSTANCE_NOT_FOUND` |
| Inference service down (`:8090` stopped) | `GET .../runs/08e5f8b3-.../timeline` | `504` | `INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT` |

---

## 13. Scientific Honesty, Abstention & Non-Clinical Disclosures

- Both `f6_simulator.png` and `f6_event_analysis.png` render the global banner `NON-CLINICAL RESEARCH PROTOTYPE ONLY — NOT FOR DIAGNOSTIC OR SCREENING USE` (`Endpoint metrics use Predicted Event Rate (/valid hr)`), `SYNTHETIC FIXTURE — NON-CLINICAL TEST DATA`, `SYNTHETIC_SIM`, `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`, and footer research-prototype disclaimers (`hasSyntheticDisclosure: true`, `hasNonClinicalDisclosure: true`).
- Calibration metadata faithfully reflects `CALIBRATED_TRAIN_ONLY`, and rate labels explicitly warn *"Non-abstained denominator only; NOT polysomnographic AHI."*
- Zero-event UI honesty explicitly cautions that 0 events do not establish a normal recording (`EventIntervalsTable.tsx`).
- Full `ABSTAINED_FULL` / partial-abstention UI rendering paths remain covered by deterministic Vitest workflow suites (`qualityAndInferenceWorkflow.test.tsx`, `eventAnalysisWorkflow.test.tsx`) rather than injecting synthetic abstention rows into live PostgreSQL.

---

## 14. Automated Test Suites & Build Verification

Executed cleanly after all repository source files reached their final state (`0` failures, `0` skipped):

| Component / Suite | Command & Environment | Coverage Type & Breakdown | Result | Duration |
|---|---|---|---|---|
| **Frontend (`frontend/`)** | `npm run typecheck`, `npm run lint`, `npm test`, `npm run build` (sandboxed) | `tsc -b --noEmit`, ESLint, **9** unit/UI-primitive tests + **70** jsdom mocked-API (`fetch` stub) tests (`axe-core` WCAG 2.2 AA included), Vite production bundle (`2,437` modules) | **`79 / 79` passed** (`15/15` files); build green | `30.11 s` Vitest (`647 ms` build) |
| **Inference Service (`inference_service/`)** | `.\.venv\Scripts\python.exe -m pytest` (sandboxed) | FastAPI `TestClient` + bundle/audio/stress unit tests across 4 files | **`17 / 17` passed** (`1` Starlette `httpx` deprecation warning) | `29.39 s` |
| **Simulator Service (`simulator_service/`)** | `..\inference_service\.venv\Scripts\python.exe -m pytest` (sandboxed) | FastAPI `TestClient` + fail-closed startup tests (`test_simulator_api.py`) | **`4 / 4` passed** (`1` Starlette `httpx` deprecation warning) | `1.62 s` |
| **Backend (`backend/`)** | `.\mvnw.cmd test` (ran outside sandbox for Docker named-pipe access) | **14** Testcontainers (`postgres:19.0-alpine3.23`, Flyway V1–V9) `@SpringBootTest` + `MockMvc` tests (`M1AApplicationIntegrationTest` [4], `M1B2InferenceIntegrationTest` [2], `M1C3SimulatorIntegrationTest` [3], `M1C4EndToEndWorkflowIntegrationTest` [3], `M1C5HardeningIntegrationTest` [2]) + **8** unit/context tests (`M1C5UnitHardeningTest` [3], `SecurityConfigFailClosedTest` [5]) | **`22 / 22` passed** (`7` test classes) | `42.863 s` |

---

## 15. Post-Test Database, Storage & Shutdown Reconciliation

Verified immediately after the final live 5-service E2E run and all 4 test suites:
- **PostgreSQL Row Counts (`somnisense_advanced`):** `recording_sessions = 4`, `stream_assets = 5`, `signal_quality_assessments = 3`, `prediction_runs = 3`, `predicted_event_intervals = 0` — zero unintended session, asset, QC, run, or event mutations across M1-F6.
- **Canonical Storage (`app_storage`):** All `6` persisted files (`5` streams + `4,504` B `.npz` `4614750a54b2b8704eae62fd1eb94f84aa2859c7117d6d4ec01b05513af1e6c9`) remain intact with `STAGING_FILE_COUNT = 0`.
- **Process & Container Hygiene:** Ports `5173`, `8081`, `8090`, and `8091` are `CLOSED`. `somnisense-advanced-postgres` (`127.0.0.1:5434`) and all five `SOMNISENSE Basic` containers remain `Up (healthy)`. Temporary `chrome-f6-profile` removed. `FreeRAM_GB = 6.19` / `23.64`; GPU `7,172 MiB` free / `739 MiB` used (`5 %`).

---

## 16. Preservation & Unchanged Boundaries Audit

`git status --short` confirms zero edits to any Java (`backend/src`), React (`frontend/src`), Python (`inference_service/`, `simulator_service/`), Flyway (`V1–V9`), Phase 4A–6B research (`src/`, `docs/research/`), SQE v1.0.1, or P6B bundle artifact during M1-F6. Fail-closed gateway defaults (`SOMNISENSE_INFERENCE_ENABLED:false`, `SOMNISENSE_SIMULATOR_ENABLED:false`, `local-dev-auth-enabled: false` in `prod`) and `.env` cleanliness remain intact.

---

## 17. Independent Multi-Agent Review Summary

Four independent read-only specialist reviews inspected the M1-F6 evidence:
- **`security-auditor`:** **`PASS`** — confirmed fail-closed defaults, `.env` secret hygiene, zero browser token storage (`localStorage`/`sessionStorage`), strict `:5173` proxy isolation, cross-token `401` rejection, and RBAC/state negative enforcement (`401`/`403`/`409`/`404`/`504`).
- **`research-scientist`:** **`PASS WITH CONDITIONS`** on initial probe artifacts — verified P6B lineage, `t=45` null SpO2 non-interpolation with audio gate compensation (`gateAudio: 1.945415`, `gatePhys: 0`), honest `0`-event non-normal framing, and Contract A disclosures; flagged E2E script string mismatches and top-fold screenshots.
- **`independent-code-reviewer`:** **`PASS WITH CONDITIONS`** on initial probe artifacts — confirmed codebase/timestamp integrity and fail-closed defaults; isolated all three `false` booleans in the first `f6_e2e_result.json` to `run_f6_e2e.mjs` (`'Reset View'` vs `'Reset'`, `[aria-labelledby="timeline-viewer-heading"]` scope, swallowed `catch {}`).
- **`qa-verification-engineer`:** **`PASS WITH CONDITIONS`** on initial probe artifacts — independently audited all 4 test suite counts/categories (`79/79` Vitest, `22/22` Maven Testcontainers/unit, `17/17` Inference pytest, `4/4` Simulator pytest) and E2E matrix; requested fixing the temporary E2E script's `Zoom In -> Reset` check, disclosure scope, and full-page PNG captures.

**Resolution Applied:** Only the scratch harness script `run_f6_e2e.mjs` was updated (`'Reset'`, full-page `document.body.innerText` checks, strict `Zoom In -> [22, 68) -> Reset -> [0 s, 90 s)` verification, and `captureBeyondViewport: true` screenshots) and re-executed (`EXIT=0` in `30 s`). Visual inspection of all four full-page PNGs plus the updated `f6_e2e_result.json` satisfied every condition raised by the specialist reviewers without altering any repository file or database row, elevating the final M1-F6 verdict to **`PASS`**.

---

## 18. Residual Limitations & Next-Milestone Readiness

- Because `ADV_SIM_9101` is a `90 s` synthetic fixture yielding `0` predicted event intervals and `0.00%` abstention, selecting/inspecting a non-empty event row and `Jump to Event` 1 Hz zoom or rendering live `ABSTAINED_FULL` rows was not triggered on PostgreSQL fixture data; both UI flows remain verified through deterministic Vitest suites (`eventAnalysisWorkflow.test.tsx`, `qualityAndInferenceWorkflow.test.tsx`).
- Repository, database, storage, and host environment are clean, fail-closed, and ready for any subsequent clinical/external cohort validation or packaging milestones.
