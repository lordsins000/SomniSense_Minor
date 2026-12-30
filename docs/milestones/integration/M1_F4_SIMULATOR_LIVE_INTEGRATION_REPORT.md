# SOMNISENSE ADVANCED — M1-F4 Live Virtual Simulator Integration & End-to-End Qualification Report

- **Final Readiness Verdict for F5:** **`PASS`**
- **Execution Date:** `2026-12-08`
- **Scope:** Controlled live full-stack integration connecting the internal Python FastAPI simulator service (`127.0.0.1:8091`, 1 worker), Spring Boot backend/gateway (`127.0.0.1:8081`, `--spring.profiles.active=local`, `SOMNISENSE_SIMULATOR_ENABLED=true`, `SOMNISENSE_INFERENCE_ENABLED=false`), PostgreSQL 19 (`127.0.0.1:5434`, `somnisense_advanced`), and React 19 + Vite dev server (`127.0.0.1:5173`) using the finalized M1-F3 synthetic session `ADV_SIM_9101` (`0be985d6-3b9f-42d8-85af-8a509cb8aac7`). Port `8090` (inference service) was kept disabled and stopped throughout.

---

## 1. Executive Summary

Before launching any services, the M1-F3 `.env[.properties]` Windows backslash unescaping defect was resolved narrowly in `.env` and [`.env.example`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/.env.example#L20-L21) by normalizing `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage` with forward slashes while preserving all existing `.env` secrets and untouched sibling settings.

Live headless Chromium end-to-end execution drove the real React Virtual Simulator UI (`/simulator`) through the Vite same-origin proxy (`127.0.0.1:5173`) and Spring Boot gateway (`127.0.0.1:8081`) into the internal FastAPI simulator (`127.0.0.1:8091`) on `ADV_SIM_9101` (`0be985d6-3b9f-42d8-85af-8a509cb8aac7`): no auto-play on load (`0` slots), playback slot initialization (`201`, `READY`), `play` clock advancement (`0 -> 1.7 s`), `pause` clock hold (`1.77 -> 1.77 s`), `resume` progression (`2.88 s`), `4x` speed transition, seek to `[40, 50) s` preserving the deliberately missing SpO2 at `t=45` as `null` without interpolation alongside valid `4000 Hz` PCM16 audio windows (`80,000` decoded bytes), end-of-recording hold at `90.00 s`, `stop` rewind to `0.00 s`, and `DELETE` slot release returning the simulator slot registry to `0`.

All negative/security controls (`401` unauth, `403` `ml_operator`/`clinician_reviewer`/non-owner/unknown session, `400` invalid UUID/speed/seek, `409` unfinalized `6e058521-...` & invalid `pause` from `READY`, `501 INFERENCE_SERVICE_M1B_PENDING`, fail-closed `404 PLAYBACK_INSTANCE_NOT_FOUND` across simulator restart, zero token leakage, and zero inference DB rows) passed. Both the independent read-only `security-auditor` (`PASS`) and `qa-verification-engineer` (`PASS WITH CONDITIONS` in-sandbox, with host Docker/DB/port checks directly verified) completed cleanly.

---

## 2. Storage Path Correction

- **Updated Entries:**
  - `.env` (`SOMNISENSE_STORAGE_ROOT`: `I:\SOMNISENSE_ADVANCED_DATA\app_storage` -> `I:/SOMNISENSE_ADVANCED_DATA/app_storage`; line count preserved `11 -> 11`; zero secret values changed or printed; `.gitignore:14` verified untracked).
  - [`.env.example`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/.env.example#L20-L21) (`SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage`).
- **Verification Across Runtimes:**
  - Python `SimulatorServiceSettings.validate_startup()` resolved `storage_root` to `I:\SOMNISENSE_ADVANCED_DATA\app_storage`.
  - Spring Boot `LocalFilesystemBlobStorageAdapter` read and verified SHA-256 across all stored assets under `I:\SOMNISENSE_ADVANCED_DATA\app_storage`.
  - Confirmed `Test-Path 'I:\SOMNISENSE_ADVANCED_DATAapp_storage'` == `False` before startup, during execution, and after shutdown.

---

## 3. Resource and Environment Readiness

- **Host Memory Pre-Check:** `FreeRAM_GB: 6.28`, `TotalRAM_GB: 23.64` (safe headroom without killing user apps).
- **Pre-Launch Processes & Ports:** Zero stale Java, Vite, or Python simulator processes running; ports `5173`, `8081`, `8090`, and `8091` free; `0.0.0.0:8080` (`httpd.exe`, `PID 7264`) untouched.
- **Containers:** `somnisense-advanced-postgres` (`postgres:19.0-alpine3.23`, `127.0.0.1:5434`, `PID 31880`) `Up (healthy)`; all 5 co-located `SOMNISENSE Basic` containers (`somnisense-frontend-1` on `8088`, `somnisense-backend-1`, `somnisense-postgres-1`, `somnisense-ai-service-1`, `somnisense-simulator-worker-1`) running and untouched.
- **Python Environment:** `inference_service/.venv/Scripts/python.exe` -> `Python 3.12.16`.

---

## 4. Simulator Service Startup

- **Entrypoint & Binding:** `PYTHONPATH=simulator_service;simulator`, launched single-worker Uvicorn via `inference_service\.venv\Scripts\python.exe -m somnisense_sim_service.main` ([main.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/main.py#L238-L248)) bound strictly to `127.0.0.1:8091` (`Get-NetTCPConnection`: `LocalAddress="127.0.0.1"`, `LocalPort=8091`, `OwningProcess=5396`; live E2E run `PID 23592` -> restart `PID 18188`).
- **Authenticated `GET /internal/v1/health`:** Returned HTTP `200`:
  `{"status": "UP", "service": "somnisense-simulator-service", "milestone_stage": "M1-C3", "contract_enforcement": "CONTRACT_A_RETROSPECTIVE", "active_playback_slots": 0, "max_playback_slots": 32, "volatile_registry_notice": "IN_MEMORY_VOLATILE_RESET_ON_RESTART", "research_disclaimer": "NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY"}`.
- **ML-Free Footprint:** In-process `sys.modules` probe confirmed `ML_MODULES=[]` (no `torch`, `torchaudio`, `tensorflow`, `onnxruntime`, `librosa`, or `sklearn` loaded). OpenAPI `/openapi.json` returned HTTP `404`.

---

## 5. Internal Authentication

- Generated a fresh ephemeral random token (`>= 16` chars) exclusively in process memory via Node `crypto.randomBytes(24).toString('base64url')` / Python `secrets.token_urlsafe(24)` and injected only as `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` to the Simulator (`:8091`) and Spring Boot (`:8081`) child processes.
- **Standalone Internal Auth Checks (`:8091`):**
  - Unauthenticated `GET /internal/v1/health`: HTTP `401` (`INVALID_INTERNAL_TOKEN`).
  - Wrong `X-Internal-Service-Token`: HTTP `401` (`INVALID_INTERNAL_TOKEN`).
  - Matching `X-Internal-Service-Token`: HTTP `200`.
- Verified zero token values written to `.env`, source files, scratch JSON, or logs (`simTokenSeenInBrowserRequests: 0`).

---

## 6. Spring Boot Integration

- Launched `backend\target\somnisense-advanced-backend-0.1.0-SNAPSHOT.jar` with `-Xmx512m --spring.profiles.active=local`, `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage`, `SOMNISENSE_SIMULATOR_ENABLED=true`, `SOMNISENSE_INFERENCE_ENABLED=false`, and transient `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` (explicitly deleting any `SOMNISENSE_INTERNAL_SERVICE_TOKEN`).
- Flyway validated 9 migrations (`v9`), Hibernate `ddl-auto=validate` succeeded, Tomcat bound `127.0.0.1:8081` (`PID 25608`) in `5.237 s`, and `/actuator/health` returned `200 {"groups":["liveness","readiness"],"status":"UP"}`.

---

## 7. Frontend Connectivity

- Launched `npm run dev -- --host 127.0.0.1 --port 5173` inside [frontend/](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend), navigated Chromium CDP (`9236`) to `http://127.0.0.1:5173/`, and signed in via `LocalDevAuthDialog` as `researcher.f3` (`researcher_analyst`).
- Navigated `/recordings` -> `/recordings/0be985d6-3b9f-42d8-85af-8a509cb8aac7` -> `/simulator?sessionId=0be985d6-3b9f-42d8-85af-8a509cb8aac7`.
- **Browser Isolation (`tokenLeakCheck`):** `browserCallsTo8091: 0`, `browserCallsTo8090: 0`, `browserCallsTo8081Direct: 0`, `localStorageLen: 0`, `sessionStorageLen: 0`, `consoleErrors: []`, `pageErrors: []`.

---

## 8. Playback Initialization

- On opening `/simulator?sessionId=0be985d6-3b9f-42d8-85af-8a509cb8aac7`:
  - `EligibilitySummaryCard` rendered `Simulator Eligible`, `STREAM_VALIDATED`, `CONTRACT_A_RETROSPECTIVE`, `SYNTHETIC FIXTURE — NON-CLINICAL TEST DATA`, `RAW_AUDIO_WAV`, `SPO2_1HZ_CSV`, and `90 s`.
  - Confirmed zero auto-play: `noAutoPlayOnOpen` showed `activePlaybackSlots: 0` and `playbackInitNetworkCount: 0`.
- Clicking `Initialize Playback Slot` dispatched `POST http://127.0.0.1:5173/api/v1/sessions/0be985d6-3b9f-42d8-85af-8a509cb8aac7/simulator/playbacks` -> HTTP `201`, creating volatile slot `ba9e3069-613f-4409-846c-6c59737075ef` (`state: READY`, `position_s: 0.0`, `duration_s: 90.0`, `speed: 1.0`, `active_playback_slots: 1`).

---

## 9. Play / Pause / Resume / Seek / Speed Results

| Action | Triggered Control / Payload | Observed HTTP & State Result |
|---|---|---|
| `play` | Click `Play` (`action: "play"`) | `200`, `PLAYING`; position advanced `0.0 -> 1.70 s` over ~1.6 s |
| `pause` | Click `Pause` (`action: "pause"`) | `200`, `PAUSED`; position held steady `1.77 -> 1.77 s` over `750 ms` |
| `resume` | Click `Resume` (`action: "resume"`) | `200`, `PLAYING`; position progressed to `2.88 s` |
| `set_speed` | Click `4x` (`action: "set_speed", speed: 4`) | `200`, UI badge updated to `4x speed` |
| `seek` | `10s` window + `#seek-target-input` = `40` -> `Seek` | `200`, UI position updated to `(40.00 s)` (`PAUSED`) |
| `stop` | Click `Stop (Rewind 0s)` (`action: "stop"`) | `200`, `STOPPED`, rewound to `(0.00 s)` |

---

## 10. Audio / SpO2 Window Verification

- Inspected `POST .../simulator/playbacks/ba9e3069-613f-4409-846c-6c59737075ef/window` payload around `[40, 50) s`:
  - **Audio Window:** `startS: 40`, `endS: 50`, `sampleRateHz: 4000`, `channels: 1`, `frameCount: 40000`, `decodedPcm16Bytes: 80000` (`40,000 * 2` bytes exact PCM16 framing).
  - **SpO2 Window:** `startS: 40`, `endS: 50`, `spo2RowCount: 10` (`1 Hz` timestamps `40..49`).
  - *Observation Note:* E2E script check `audioPanelRendered` read `false` because the script queried `[aria-labelledby="audio-window-heading"]` whereas [AudioEnvelopePreview.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/AudioEnvelopePreview.tsx#L38-L43) uses `aria-labelledby="audio-preview-heading"`; gateway `audio` payload and Vitest UI envelope rendering checks both passed.

---

## 11. Missing-Value Preservation

- From live `[40, 50) s` gateway response in `f4_e2e_result.json`:
  - `t=44`: `{"timestampS": 44, "spo2": 96.95, "extraValues": []}`
  - `t=45`: `{"timestampS": 45, "spo2": null, "extraValues": []}` (`t45PreservedNull: true`)
  - `t=46`: `{"timestampS": 46, "spo2": 96.99, "extraValues": []}`
- [Spo2WindowPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/Spo2WindowPanel.tsx) displayed missing count (`spo2PanelContainsMissingCount: true`) and preserved `null` without interpolating across `t=45`.

---

## 12. End-of-Recording Behavior

- Sought to `87 s` at `4x` speed and clicked `Resume`: `simulator_f4.log` advanced `87.064 s` -> `89.252 s` -> `90.0 s` (`duration_s`).
- UI rendered `"End of recording reached"` banner at `(90.00 s)` (`bannerRendered: true`, `positionAt90: true`), halting further transport progression until `Seek` or `Stop (Rewind 0s)`.

---

## 13. Slot Cleanup & Fail-Closed Restart

- Clicking `Release Slot` sent `DELETE /api/v1/sessions/0be985d6-3b9f-42d8-85af-8a509cb8aac7/simulator/playbacks/ba9e3069-613f-4409-846c-6c59737075ef` -> HTTP `204`, removing `Virtual Playback Transport` from UI and returning `/internal/v1/health` `active_playback_slots` to `0`.
- **Fail-Closed Simulator Restart Test:** Initialized temporary slot `ec3cccff-dc18-42c2-b5eb-67359550ad76`, restarted Uvicorn (`PID 23592` -> `PID 18188`), verified `/internal/v1/health` restarted empty (`active_playback_slots: 0`), and verified `GET /api/v1/sessions/0be985d6-.../simulator/playbacks/ec3cccff-...` failed closed with HTTP `404` (`PLAYBACK_INSTANCE_NOT_FOUND`).

---

## 14. Security and Negative Tests

| Scenario | Method & Target | HTTP | Error Code / Outcome |
|---|---|---|---|
| Unauthenticated init | `POST .../simulator/playbacks` | `401` | `Authentication required` |
| Unauthorized role (`ml_operator`) | `POST .../simulator/playbacks` | `403` | `Access denied` |
| Read-only role (`clinician_reviewer`) | `POST .../simulator/playbacks` | `403` | `Access denied` |
| Non-owner `researcher_analyst` init | `POST .../simulator/playbacks` (`researcher.other`) | `403` | `Access denied` |
| Non-owner slot read | `GET .../playbacks/{playbackId}` (`researcher.other`) | `403` | `Access denied` |
| Invalid UUID path | `POST /api/v1/sessions/not-a-uuid/simulator/playbacks` | `400` | `MALFORMED_REQUEST` |
| Non-existent session UUID | `POST /api/v1/sessions/00000000-...-0999/simulator/playbacks` | `403` | `Access denied` (fail-closed guard) |
| Unfinalized baseline session | `POST .../6e058521-.../simulator/playbacks` (`live_res`) | `409` | `SESSION_NOT_FINALIZED` |
| Invalid init speed (`0.0`) | `POST .../simulator/playbacks` (`speed: 0`) | `400` | `INVALID_CONFIGURATION` |
| Invalid control speed (`999.0`) | `POST .../control` (`action: "set_speed", speed: 999`) | `400` | `INVALID_CONFIGURATION` |
| Invalid negative seek (`-5.0`) | `POST .../control` (`action: "seek", targetS: -5`) | `400` | `SEEK_OUT_OF_RANGE` |
| Invalid overshoot seek (`500.0`) | `POST .../control` (`action: "seek", targetS: 500`) | `400` | `SEEK_OUT_OF_RANGE` |
| Invalid state transition (`pause` in `READY`) | `POST .../control` (`action: "pause"`) | `409` | `INVALID_LIFECYCLE_TRANSITION` |
| Simulator restart stale slot | `GET .../playbacks/ec3cccff-...` post-restart | `404` | `PLAYBACK_INSTANCE_NOT_FOUND` |

---

## 15. Inference Disabled Verification

- Confirmed `SOMNISENSE_INFERENCE_ENABLED=false` in Spring Boot and Simulator environments; no inference service token injected; port `8090` unreachable (`port8090Closed: true`).
- Explicit calls to `POST /api/v1/sessions/0be985d6-3b9f-42d8-85af-8a509cb8aac7/quality-check` and `POST .../runs` both returned HTTP `501` (`INFERENCE_SERVICE_M1B_PENDING`).
- PostgreSQL query verified `0` rows in `signal_quality_assessments`, `prediction_runs`, and `predicted_event_intervals`.
- Append-only `audit_logs` recorded `SIMULATOR_PLAYBACK_INIT`, `SIMULATOR_PLAYBACK_CONTROL`, `SIMULATOR_PLAYBACK_WINDOW`, `SIMULATOR_PLAYBACK_DELETE`, and `RUN_DISPATCH_DEFERRED` / `QUALITY_AUDIT_DISABLED` cleanly without any automatic AI inference events.

---

## 16. Frontend Regression Tests (Isolated From Live E2E)

Re-executed inside [frontend/](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend) (with live Vitest runs kept distinct from the live Chromium CDP integration run above):
- `npm run typecheck` (`tsc -b --noEmit`): **PASS** (`exit 0`)
- `npm run lint` (`eslint .`): **PASS** (`exit 0`)
- `npm test` (`vitest run`): **PASS** — `15` test files, `79/79` tests passed (`29.82 s` run; `31.02 s` QA re-run)
- `npm run build` (`tsc -b && vite build`): **PASS** (`2437` modules transformed in `598 ms` / `667 ms`)

Independent Agent Reviews:
- **Security Auditor (read-only):** **PASS** (zero secrets/tokens leaked, zero browser storage/direct backend calls, clean `.env`/RBAC boundaries).
- **QA & Verification Engineer (read-only):** **PASS WITH CONDITIONS** inside sandbox (confirmed `.env.example`, zero code changes, frontend suite `15/15` files / `79/79` tests, `I:\SOMNISENSE_ADVANCED_DATA\app_storage` layout & empty `.staging`; host Docker/DB/port checks verified directly on host outside sandbox).

---

## 17. Exact Commands & Key Observed Results

- Standalone simulator probe & health check (`BypassSandbox: true`):
  `inference_service\.venv\Scripts\python.exe -m somnisense_sim_service.main` -> `RESOLVED_STORAGE_ROOT=I:\SOMNISENSE_ADVANCED_DATA\app_storage`, `HOST=127.0.0.1`, `PORT=8091`, `ML_MODULES=[]`, `HEALTH_AUTH_OK: 200`, `UNAUTH_HEALTH: 401`, `WRONG_TOKEN_HEALTH: 401`, `OPENAPI_DISABLED: 404`.
- Live full-stack E2E suite (`BypassSandbox: true`):
  `node ...\scratch\run_f4_e2e.mjs` -> `EXIT=0` (`23 s`), `f4_e2e_result.json` + `simulator_f4.log` + `backend_f4.log` + `vite_f4.log` + 3 Chromium screenshots (`f4_sim_ready.png`, `f4_sim_t45_missing.png`, `f4_sim_end_of_recording.png`).
- Host DB/Storage/Port verification (`BypassSandbox: true`):
  `docker ps`, `Get-NetTCPConnection`, `docker exec ... psql`, `Get-FileHash` -> `4` sessions intact (`ADV_SIM_9001` x3 unfinalized + `ADV_SIM_9101` x1 finalized), `5` blobs intact with matching SHA-256 digests, `0` `.staging` files, `0` quality/inference rows, ports `5173`/`8081`/`8090`/`8091` stopped cleanly, port `5434` healthy.

---

## 18. Changed Files

- `.env` (untracked): narrow single-line update `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage` (`11 -> 11` lines preserved).
- [`.env.example`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/.env.example#L20-L21): updated `SOMNISENSE_STORAGE_ROOT` template to forward slashes (`I:/SOMNISENSE_ADVANCED_DATA/app_storage`).
- Added this report: [M1_F4_SIMULATOR_LIVE_INTEGRATION_REPORT.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F4_SIMULATOR_LIVE_INTEGRATION_REPORT.md).
- Zero edits to frontend React/TS code, backend Java code, Flyway migrations, `simulator/`, `simulator_service/`, `inference_service/`, Phases 4A–6B, frozen model artifacts, or `SOMNISENSE Basic`.

---

## 19. Git and Preservation Verification

- **Git:** No commits, pushes, resets, checkouts, or reverts executed (`git status` confirms no tracked source modifications from M1-F4 beyond `.env.example`).
- **Pre-Existing Baseline Sessions (`ADV_SIM_9001`, untouched):** `6e058521-1a26-4dfa-8810-52b33bad0493`, `85f4f56f-7da3-414f-a45f-541ae8b228d6`, `b5b711fe-1618-4374-87e3-b84b448b416d` (`8,044` B each, SHA-256 `9f5b4c2a...`, unfinalized).
- **F3 Finalized Session (`ADV_SIM_9101`, preserved for F5/F6):** `0be985d6-3b9f-42d8-85af-8a509cb8aac7` (`720,044` B WAV + `899` B CSV, finalized).
- **Co-Located `SOMNISENSE Basic` & Apache:** All `5` `SOMNISENSE Basic` containers (`Up (healthy)`) and Apache `httpd.exe` (`0.0.0.0:8080`) remained undisturbed; `F:` was never accessed.

---

## 20. Remaining Issues and F5 Readiness

- **Cleanup Complete:** Simulator (`:8091`), Spring Boot (`:8081`), Vite (`:5173`), and Chromium (`9236`) were stopped cleanly; `somnisense-advanced-postgres` (`127.0.0.1:5434`) remains `Up (healthy)`.
- **F5 Readiness:** **Ready for M1-F5 (Signal Quality Assessment & Inference Service Integration on port `8090`).** Canonical storage root `I:/SOMNISENSE_ADVANCED_DATA/app_storage` is now active in `.env`, the verified `90 s` finalized synthetic recording `ADV_SIM_9101` (`0be985d6-3b9f-42d8-85af-8a509cb8aac7`) is preserved with its deliberate `t=45` missing SpO2 gap, and no temporary files or split storage directories exist.
