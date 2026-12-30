# SOMNISENSE ADVANCED — M1-F3 Live React Frontend & Spring Boot Gateway Integration Report

- **Final Readiness Verdict for F4:** **`PASS WITH CONDITIONS`**
- **Execution Date:** `2026-12-08`
- **Scope:** Controlled live full-stack integration connecting the React 19 + Vite dev server (`127.0.0.1:5173`), Spring Boot backend/gateway (`127.0.0.1:8081`, `--spring.profiles.active=local`), and PostgreSQL 19 (`127.0.0.1:5434`, `somnisense_advanced`) with `SOMNISENSE_INFERENCE_ENABLED=false` and `SOMNISENSE_SIMULATOR_ENABLED=false`. Ports `8090` (inference service) and `8091` (simulator service) were kept stopped and unreachable.

---

## 1. Executive Summary

Live headless Chromium CDP end-to-end execution drove the real React 19 UI against the live Spring Boot gateway and PostgreSQL database cleanly through the Vite same-origin proxy (`127.0.0.1:5173 -> 127.0.0.1:8081`). Overview rendering, on-demand gateway health inspection (`/actuator/health` -> `200 UP`), unauthenticated `/recordings` route blocking (`Authentication Required` + `401` on direct `/api/v1/sessions`), role-based access control (`ml_operator` UI `ROLE_RESTRICTED` + `403` gateway rejection), `researcher_analyst` (`researcher.f3`) local-dev sign-in, synthetic session creation (`ADV_SIM_9101`), in-flight upload cancellation, synthetic WAV + 1 Hz SpO2 CSV ingestion (`201`), idempotent replay (`200`), recording finalization (`200`, `finalized_at` locked), PostgreSQL persistence, and sign-out cache/storage clearing (`localStorage.length === 0`, `sessionStorage.length === 0`, `0` console/page errors) all passed.

One authentic configuration defect was discovered during post-upload storage verification: `backend/src/main/resources/application-local.yml` imports `.env` using `optional:file:.env[.properties]`, where Java `.properties` escape rules stripped single backslashes in `SOMNISENSE_STORAGE_ROOT=I:\SOMNISENSE_ADVANCED_DATA\app_storage` (`\S` -> `S`, `\a` -> `a`), causing Spring Boot to write the new session's blobs to `I:\SOMNISENSE_ADVANCED_DATAapp_storage` instead of `I:\SOMNISENSE_ADVANCED_DATA\app_storage`. Respecting the M1-F3 constraint not to edit `.env` or `application*.yml`, the two validated asset files for session `0be985d6-3b9f-42d8-85af-8a509cb8aac7` were relocated into canonical `I:\SOMNISENSE_ADVANCED_DATA\app_storage\sessions\0be985d6-3b9f-42d8-85af-8a509cb8aac7\streams\`, the empty accidental directory `I:\SOMNISENSE_ADVANCED_DATAapp_storage` was removed, and gateway verification was re-executed with explicit OS environment override `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage`, confirming `"checksumVerified": true` across **all 4 sessions** (`0be985d6-...` plus the 3 untouched pre-existing sessions). Fixing `.env` / `.env.example` to forward slashes (`I:/SOMNISENSE_ADVANCED_DATA/app_storage`) or supplying the OS environment override is required as an M1-F4 entry condition.

---

## 2. Pre-Integration Host & Baseline Check

- **Host Memory:** `FreeRAM_GB: 3.2`, `TotalRAM_GB: 23.64`
- **Container & Port Baseline:**
  - `somnisense-advanced-postgres` (`postgres:19.0-alpine3.23`): `Up (healthy)`, bound to `127.0.0.1:5434` (`PID 31880`).
  - `0.0.0.0:8080` (`httpd.exe`, `PID 7264`): preserved untouched.
  - Five co-located `SOMNISENSE Basic` containers (`somnisense-frontend-1` on `127.0.0.1:8088`, `somnisense-backend-1`, `somnisense-postgres-1`, `somnisense-ai-service-1`, `somnisense-simulator-worker-1`): preserved running and untouched.
  - Ports `5173`, `8081`, `8090`, and `8091`: verified free before launch (`8090` and `8091` remained closed throughout M1-F3).

---

## 3. Running Service Startup Details

- **Spring Boot Gateway (`127.0.0.1:8081`):**
  - Launched compiled JAR `backend\target\somnisense-advanced-backend-0.1.0-SNAPSHOT.jar` with `-Xmx512m --spring.profiles.active=local`, `SOMNISENSE_INFERENCE_ENABLED=false`, and `SOMNISENSE_SIMULATOR_ENABLED=false`.
  - Flyway validated 9 migrations (`v9` up to date, `0` changes), Hibernate `ddl-auto=validate` succeeded, Tomcat initialized on `127.0.0.1:8081`, startup completed in `5.718 s`.
  - Readiness probe observed on first cold startup returned transient `503 OUT_OF_SERVICE` on the initial readiness poll before transitioning to `200 {"groups":["liveness","readiness"],"status":"UP"}` on the live E2E run (`task-6235`).
- **Vite Dev Server (`127.0.0.1:5173`):**
  - Launched `npm run dev -- --host 127.0.0.1 --port 5173` inside [frontend/](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend); Vite v8.4.1 ready in `1193 ms`.
  - All browser gateway traffic traversed [vite.config.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/vite.config.ts) proxy rules (`/api`, `/dev-auth`, `/actuator/health` -> `http://127.0.0.1:8081`).

---

## 4. Overview Page & Gateway Health Integration

- Verified live Chromium navigation to `http://127.0.0.1:5173/`:
  - Rendered `Overview`, non-clinical research banner (`NON-CLINICAL RESEARCH PROTOTYPE ONLY — NOT FOR DIAGNOSTIC OR SCREENING USE`), and `Canonical Service Topology` (`Strict Browser Isolation`).
  - Clicked `Check Gateway Health`: `GET http://127.0.0.1:5173/actuator/health` returned `200`, UI displayed `Spring Boot Gateway Health: UP`.
  - Verified `localStorage.length === 0`, `sessionStorage.length === 0`, `0` console errors, `0` uncaught exceptions.

---

## 5. Authentication & Authorization Verification

| Check | Actor / Route / Endpoint | Observed Result |
|---|---|---|
| Unauthenticated UI route | `/recordings` | Rendered `Authentication Required` guard; no session data fetched |
| Unauthenticated gateway API | `GET /api/v1/sessions` | HTTP `401` |
| Unprivileged role UI (`ml_operator`) | `operator.f3` -> `/recordings` | Rendered `Role Access Restricted` (`ROLE_RESTRICTED`) |
| Unprivileged role gateway API | `GET /api/v1/sessions` (`ml_operator`) | HTTP `403` |
| Researcher sign-in | `LocalDevAuthDialog` (`researcher.f3`, `researcher_analyst`) | `POST /dev-auth/token` -> `200`; header showed `In-Memory Session Active` |
| Storage isolation (authenticated) | `localStorage` & `sessionStorage` | Both length `0` (token held exclusively in memory) |
| Sign-out hygiene | Click `Sign Out` -> `/recordings` | Reverted to `Authentication Required`; `localStorage` & `sessionStorage` length `0` |

*Zero JWT tokens, bearer headers, or passwords were printed or persisted to disk.*

---

## 6. Same-Origin Proxy & Network Traffic Summary

- Inspected all `21` API/gateway requests captured by headless Chromium (`Network.responseReceived` in `f3_e2e_result.json`):
  - Every request used `http://127.0.0.1:5173/...` same-origin URLs (`GET /actuator/health` `200`, `POST /dev-auth/token` `200`, `GET /api/v1/sessions` `200`, `POST /api/v1/sessions` `201`, `PUT .../streams/RAW_AUDIO_WAV` `201`, `PUT .../streams/SPO2_1HZ_CSV` `201`, idempotent replay `PUT .../streams/SPO2_1HZ_CSV` `200`, `POST .../finalize` `200`).
  - Zero browser calls targeted `127.0.0.1:8081` directly (`Strict Browser Isolation` intact), and zero calls hit `:8090` or `:8091`.

---

## 7. Session Creation, Synthetic Asset Upload, Cancellation & Finalization

Deterministic synthetic fixtures (generated in scratch and deleted after verification) were uploaded through `#file-input-RAW_AUDIO_WAV` and `#file-input-SPO2_1HZ_CSV` via real UI interaction:

- **Created Session:**
  - `patient_pseudonym`: `ADV_SIM_9101`
  - `patient_id`: `0655057c-48ae-4049-8564-e6168b1d3a87`
  - `session_id`: `0be985d6-3b9f-42d8-85af-8a509cb8aac7`
  - `cohort_origin`: `SYNTHETIC_SIM`, `sync_contract`: `CONTRACT_A_RETROSPECTIVE`, `duration_seconds`: `90`, `owner_subject`: `researcher.f3`
- **Upload Cancellation Check:**
  - Triggered `Upload RAW_AUDIO_WAV` while holding the request momentarily via CDP `Fetch`, verified `Cancel Upload` button appeared, clicked `Cancel Upload`, and confirmed client-side `AbortController` reset the card cleanly back to non-pending upload state.
- **Asset Ingestion & Idempotent Replay:**
  - `RAW_AUDIO_WAV` (90 s, mono `4000` Hz PCM16 WAV): `720,044` bytes, SHA-256 `3d480938ca099814a97ae079beefcb8ce0034db9753a4ba47eaaafdbce09c9a1` (`PUT -> 201`).
  - `SPO2_1HZ_CSV` (`90` 1 Hz rows `0..89`, with deterministic missing value at `t=45`): `899` bytes, SHA-256 `3492b4c72c023fca31b709cda557db6381ad3c2b956bc31c50d4fd727e700089` (`PUT -> 201`).
  - Re-uploading `SPO2_1HZ_CSV` returned HTTP `200` and surfaced `Idempotent replay` without duplicating storage or assets.
- **Recording Finalization:**
  - Clicked `Finalize Recording` -> `Confirm Finalization` (`POST /api/v1/sessions/0be985d6-3b9f-42d8-85af-8a509cb8aac7/finalize` -> `200`), transitioning UI badge to `Finalized (Streams Locked)`, `STREAM_VALIDATED`, `finalized_at` populated (`2026-12-08`), and listing `ADV_SIM_9101` under `/recordings`.

---

## 8. `.env[.properties]` Windows Storage Root Finding & Reconciliation

- **Root Cause Observed:**
  - [application-local.yml](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml#L1-L13) imports `.env` via `optional:file:.env[.properties]`.
  - `.env` (and [.env.example](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/.env.example#L21)) specifies `SOMNISENSE_STORAGE_ROOT=I:\SOMNISENSE_ADVANCED_DATA\app_storage` with single backslashes.
  - Because `java.util.Properties` interprets `\` as an escape prefix (`\S` -> `S`, `\a` -> `a`), Spring Boot evaluated `SOMNISENSE_STORAGE_ROOT` to `I:SOMNISENSE_ADVANCED_DATAapp_storage`, which [LocalFilesystemBlobStorageAdapter.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/storage/LocalFilesystemBlobStorageAdapter.java#L28-L35) resolved on `I:\` to `I:\SOMNISENSE_ADVANCED_DATAapp_storage`.
- **Reconciliation & Cross-Session Re-Verification (No `.env` or `application*.yml` Edits Made):**
  - Relocated `sessions\0be985d6-3b9f-42d8-85af-8a509cb8aac7` from `I:\SOMNISENSE_ADVANCED_DATAapp_storage` into canonical `I:\SOMNISENSE_ADVANCED_DATA\app_storage\sessions\0be985d6-3b9f-42d8-85af-8a509cb8aac7`, verified `0` leftover files, and removed `I:\SOMNISENSE_ADVANCED_DATAapp_storage`.
  - Re-queried all 4 persisted sessions through Spring Boot with explicit process env `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage`; every asset across all 4 sessions returned `"checksumVerified": true`.

---

## 9. PostgreSQL & `app_storage` Integrity Verification

- **`patients` (`2` rows):** `ADV_SIM_9001` (`f461beaa-8949-4318-8a2d-39004162910b`) and `ADV_SIM_9101` (`0655057c-48ae-4049-8564-e6168b1d3a87`), both `SYNTHETIC_SIM`.
- **`recording_sessions` (`4` rows):**
  - Preserved untouched pre-existing sessions (`ADV_SIM_9001`, owner `live_res`, `STREAM_VALIDATED`, `duration_seconds=10`, `finalized=false`): `6e058521-1a26-4dfa-8810-52b33bad0493`, `85f4f56f-7da3-414f-a45f-541ae8b228d6`, `b5b711fe-1618-4374-87e3-b84b448b416d`.
  - New F3 persisted session: `0be985d6-3b9f-42d8-85af-8a509cb8aac7` (`ADV_SIM_9101`, `researcher.f3`, `STREAM_VALIDATED`, `duration_seconds=90`, `finalized=true`).
- **`stream_assets` (`5` rows, all matched 1-to-1 on disk under `I:\SOMNISENSE_ADVANCED_DATA\app_storage`):**
  - `ca0b27c4-...` / `6e058521-...`: `8,044` B, `9f5b4c2a4d533a71ffba1c589a115f9d0e957d8187a1b0c93b4f2c882875a505` (untouched)
  - `4a7a3e40-...` / `85f4f56f-...`: `8,044` B, `9f5b4c2a4d533a71ffba1c589a115f9d0e957d8187a1b0c93b4f2c882875a505` (untouched)
  - `868ba53b-...` / `b5b711fe-...`: `8,044` B, `9f5b4c2a4d533a71ffba1c589a115f9d0e957d8187a1b0c93b4f2c882875a505` (untouched)
  - `f45fe2bc-7ee3-47db-b2db-d3c9ec91e142` / `0be985d6-...` (`RAW_AUDIO_WAV`): `720,044` B, `3d480938ca099814a97ae079beefcb8ce0034db9753a4ba47eaaafdbce09c9a1`
  - `db4868b0-fc06-47fe-8bb6-d0876b9e5570` / `0be985d6-...` (`SPO2_1HZ_CSV`): `899` B, `3492b4c72c023fca31b709cda557db6381ad3c2b956bc31c50d4fd727e700089`
- **`.staging` hygiene:** `0` leftover files (`STAGING_FILE_COUNT=0`). Temporary scratch source fixtures (`m1f3_synth_90s.wav`, `m1f3_spo2_90s.csv`) and Chrome profile directory were removed.
- **Append-only `audit_logs` (`13` action/outcome groups):** Includes `SESSION_CREATE=4`, `STREAM_INGEST=5`, `STREAM_INGEST_REPLAY=4`, `SESSION_FINALIZE=1`, `SESSION_LIST=3`, `SESSION_READ=12`, plus preserved `HTTP_GET DENY=8` / `HTTP_POST DENY=3`.

---

## 10. Static Checks, Automated Tests & Independent Agent Reviews

- **Frontend Checks (`frontend/`):**
  - `npm run typecheck` (`tsc -b --noEmit`): **PASS** (`exit 0`)
  - `npm run lint` (`eslint .`): **PASS** (`exit 0`)
  - `npm test` (`vitest run`): **PASS** — `15` test files, `79/79` tests passed (`32.90 s` run; `30.00 s` QA re-run)
  - `npm run build` (`tsc -b && vite build`): **PASS** (`2437` modules transformed in `673 ms` / `628 ms`)
- **Agent Reviews:**
  - **Principal AI Architect:** Diagnosed `.env[.properties]` Windows backslash unescaping root cause; recommended normalizing to forward slashes (`I:/SOMNISENSE_ADVANCED_DATA/app_storage`) without modifying `application-local.yml`.
  - **Security Auditor (read-only):** **PASS** (zero tokens/secrets in logs or artifacts, `localStorage`/`sessionStorage` empty across all states, `:5173` proxy isolation verified, `.env[.properties]` flagged as Medium operational watchpoint).
  - **QA & Verification Engineer (read-only):** **PASS WITH CONDITIONS** (independently re-ran `typecheck`, `lint`, `vitest`, `build`, confirmed `app_storage` directory layout & zero workspace test debris; noted `.env[.properties]` watchpoint and sandbox boundaries on Docker/host port checks, which were independently verified directly via host checks).

---

## 11. Code Changes & Baseline Preservation

- **Modified/Added Source Files:** **None** (`0` edits to frontend code, backend Java code, Flyway migrations, `.env`, `application*.yml`, Phases 4A–6B, frozen models/bundles, or `SOMNISENSE Basic`).
- **Artifacts Added:** This report [M1_F3_FRONTEND_GATEWAY_INTEGRATION_REPORT.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F3_FRONTEND_GATEWAY_INTEGRATION_REPORT.md) and transient verification logs/screenshots inside the conversation `scratch/` directory (`run_f3_e2e.mjs`, `f3_e2e_result.json`, `f3_overview.png`, `f3_session_finalized.png`, `backend_f3.log`, `vite_f3.log`).

---

## 12. Remaining Runtime State & Conditions for M1-F4

- **Processes Kept Running:**
  - `somnisense-advanced-postgres` (`127.0.0.1:5434`, `Up (healthy)`), Docker Desktop daemon, and the 5 untouched `SOMNISENSE Basic` containers (`httpd.exe` on `0.0.0.0:8080` untouched).
- **Processes Cleanly Stopped:**
  - Spring Boot (`127.0.0.1:8081`), Vite dev server (`127.0.0.1:5173`), and headless Chromium CDP (`9235`) were stopped cleanly after verification. Ports `5173`, `8081`, `8090`, and `8091` are free.
- **Persisted Synthetic Session Ready for M1-F4+:**
  - Session `0be985d6-3b9f-42d8-85af-8a509cb8aac7` (`ADV_SIM_9101`, `90 s`, `RAW_AUDIO_WAV` + `SPO2_1HZ_CSV`, finalized) remains persisted in PostgreSQL and `I:\SOMNISENSE_ADVANCED_DATA\app_storage` for Virtual Simulator (`M1-F4`) and Quality/Inference (`M1-F5`+) testing.
- **Conditions for M1-F4:**
  1. Normalize `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage` in `.env` and [`.env.example`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/.env.example#L21) (or pass `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage` explicitly in the process environment on every `--spring.profiles.active=local` launch) so Spring Boot's `.properties` loader never re-creates `I:\SOMNISENSE_ADVANCED_DATAapp_storage`.
  2. When testing Simulator (`:8091`) and Inference (`:8090`) in M1-F4+, verify `/actuator/health` startup readiness and keep `SOMNISENSE_STORAGE_ROOT` aligned across Java and Python services.
