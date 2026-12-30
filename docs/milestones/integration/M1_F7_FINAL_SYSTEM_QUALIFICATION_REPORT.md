# SOMNISENSE ADVANCED — M1-F7 Final System Security, Resilience & Qualification Report

- **Final System Qualification Verdict (Controlled Local Academic Research Prototype):** **`PASS WITH CONDITIONS`**
- **Multi-Tenant / Shared-IdP Deployment Verdict:** **`FAIL`** *(Not Qualified — Design Spec Only controls unimplemented)*
- **Clinical Production Use Verdict:** **`FAIL`** *(Prohibited — Non-Clinical Research Prototype Only)*
- **Execution Date:** `2026-12-08`
- **Repository:** `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED`
- **Data & Runtime Storage:** `I:\SOMNISENSE_ADVANCED_DATA\` (canonical application storage: `I:/SOMNISENSE_ADVANCED_DATA/app_storage`)

---

## 1. Executive Summary

M1-F7 consolidated historical milestone evidence (M1-A through M1-F6) and directly verified host readiness, security boundaries, production-readiness gaps, controlled resilience/recovery, custom-format PostgreSQL backups and isolated restore recovery, full 4-suite automated regression (`122 / 122` tests passing cleanly), research integrity, and operational reproducibility without modifying any repository source code, database migrations, research models, frozen bundles, or stored session/inference artifacts.

On the provisioned local workstation (`127.0.0.1`, `--spring.profiles.active=local`), the integrated five-tier system (`React 19 + Vite :5173`, `Spring Boot Gateway :8081`, `FastAPI Inference :8090`, `FastAPI Simulator :8091`, and `PostgreSQL 19 :5434`) is **qualified for controlled local academic research prototype use under explicit conditions** (`PASS WITH CONDITIONS`). Conditions arise strictly from: (1) operational reproducibility gaps on a clean host without workstation-specific provisioning (`F7-H`: `torch==2.11.0+cu128` absent from `pyproject.toml`/`uv.lock`, root `README.md` still at Phase 1, hardcoded `I:\SOMNISENSE_ADVANCED_DATA` defaults, shared `simulator_service` runtime env, and undocumented bundle provisioning), (2) strict manual/transient enablement requirements (`SOMNISENSE_INFERENCE_ENABLED` and `SOMNISENSE_SIMULATOR_ENABLED` kept fail-closed `false` at rest), and (3) non-clinical synthetic/cohort limits (`ADV_SIM_9101` produced `0` predicted events and `0.00%` abstention, so live non-empty event/abstention UI selection was covered via integration/Vitest suites rather than live Postgres fixtures). The system is explicitly **unqualified (`FAIL`)** for multi-tenant production deployment or clinical diagnostic use.

---

## 2. M1-C through M1-F6 Acceptance Matrix

*(Prior foundational milestones M1-A, M1-B1, M1-B2, and Phase 6B are included for completeness; repeated test runs are not double-counted as independent integration runs.)*

| Milestone | Report / Evidence Artifact | Verdict | Test Coverage (Mocked / Unit vs Live) | Services Integrated | Resolved vs Open / Remaining Limitations |
|---|---|---|---|---|---|
| **Phase 6B (Research)** | [PHASE_6B_FINAL_RESEARCH_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/research/PHASE_6B_FINAL_RESEARCH_REPORT.md) | `PASS WITH CONDITIONS` | Python `pytest` + `N=31` APSAA OOF (`802,150` s) + 15-scenario stress matrix | Research pipeline only (`src/somnisense_advanced/`) | Zero-leakage Platt cal (`ECE 0.04386->0.02679`); R6 causal QC. **Open:** No multicenter clinical trial; `4/31` `<=10/hr` FA attainment at `MAXF1`. |
| **M1-A (Backend Core)** | No standalone `M1_A*` report; verified via [M1AApplicationIntegrationTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M1AApplicationIntegrationTest.java) & [SecurityConfigFailClosedTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/SecurityConfigFailClosedTest.java) | `PASS` | `4/4` Testcontainers + `MockMvc`; `5/5` unit/context-runner fail-closed checks | Spring Boot + Testcontainers PG 19 | **Resolved:** Role split, V4 `DELETE` revokes, BOLA, relative storage keys, fail-closed profile isolation. **Open:** Missing standalone Markdown report. |
| **M1-B1 / M1-B2 (Inference Service & Backend Link)** | [M1B_RUNTIME_BUNDLE_QUALIFICATION_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/M1B_RUNTIME_BUNDLE_QUALIFICATION_REPORT.md), [M1B2_VERIFICATION_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/M1B2_VERIFICATION_REPORT.md) | `PASS WITH CONDITIONS` | `64` root + `10` inference `pytest`, `9/9` Maven (mocked `:8090`), live JAR <-> Uvicorn CUDA + APSAA `N=31` parity (`max_diff=6.557e-07`) | `backend/` <-> `inference_service/` (`:8090`, CUDA) <-> PG | **Resolved:** 27-file bundle SHA-256 verification, `allow_pickle=false`, `weights_only=true`, atomic `.npz`, orphan recovery, HTTP/1.1 client fix. **Open:** Synthetic E2E fixture; `CONTRACT_B` blocked. |
| **M1-C1 .. M1-C5 (Simulator Core, Service & Hardening)** | No standalone `M1_C1..C5` Markdown reports; verified via [test_simulator_api.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/tests/test_simulator_api.py), [M1C3SimulatorIntegrationTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M1C3SimulatorIntegrationTest.java), [M1C4EndToEndWorkflowIntegrationTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M1C4EndToEndWorkflowIntegrationTest.java), [M1C5HardeningIntegrationTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M1C5HardeningIntegrationTest.java), [M1C5UnitHardeningTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M1C5UnitHardeningTest.java) | `PASS` | `4/4` `TestClient` + ML-free subprocess; `8` Testcontainers + real spawned `:8091` / `:8090` tests + `3` unit tests | `simulator/`, `simulator_service/` (`:8091`), `backend/`, `inference_service/` (`:8090`), PG 19 | **Resolved:** `StreamUploadAuthorizationFilter`, `InternalUrlValidator`, `V7`–`V9` triggers, `ABSTAINED_FULL` & partial-SpO2 E2E, null SpO2 non-interpolation. **Open:** No standalone M1-C Markdown reports; shared Python `.venv`. |
| **M1-D0 / M1-D1 (Frontend Shell)** | No standalone reports ([DOCUMENTATION_ORGANIZATION_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/project-management/DOCUMENTATION_ORGANIZATION_REPORT.md)) | Subsumed into `M1-D2..E` | `apiClient`, `uiPrimitives`, `appShellAndRouting`, `authAndQueryIntegration`, `accessibilityAndBoundaries` (`jsdom`, mocked `fetch`) | `frontend/` standalone | **Resolved:** `NonClinicalBanner`, in-memory token store, fail-closed OIDC/dev-auth split. |
| **M1-D2 .. M1-D5 (Frontend Features)** | [M1_D2](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_D2_RECORDING_MANAGEMENT_FINAL_REPORT.md), [M1_D3](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_D3_SIMULATOR_UI_FINAL_REPORT.md), [M1_D4](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_D4_QUALITY_AND_INFERENCE_UI_FINAL_REPORT.md), [M1_D5](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_D5_EVENT_ANALYSIS_TIMELINE_FINAL_REPORT.md) | `PASS WITH CONDITIONS` | `30` -> `39` -> `56` -> `72` Vitest tests (`jsdom`, mocked `fetch`/XHR only) | `frontend/` (`dist/` leak checks clean) | **Resolved:** Upload/finalization locks, `A->B->A` slot guard, `qcLock`/`enqueueLock`, dual sync gate (`SCIENCEDB_19070` blocked), `0` events & abstention UI. **Open:** Mocked HTTP only; `/research` & `/settings` `'planned'`. |
| **M1-E (Frontend Qualification)** | [M1_E_FRONTEND_QUALIFICATION_FINAL_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_E_FRONTEND_QUALIFICATION_FINAL_REPORT.md) | `PASS WITH CONDITIONS` | `79/79` Vitest (incl. `axe-core` WCAG 2.2 AA) + headless Chromium `vite preview` a11y contrast scan on public routes | `frontend/` standalone (`vite preview`) | **Resolved:** Vite 8 `codeSplitting.groups` (`max chunk 218.23 kB`), `ErrorBoundary`, ARIA fixes. **Open:** Authenticated live integration deferred to M1-F. |
| **M1-F1 (Environment Readiness)** | [M1_F1_ENVIRONMENT_READINESS_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F1_ENVIRONMENT_READINESS_REPORT.md) | `READY WITH CONDITIONS` | Read-only host, toolchain, & 28-file bundle SHA-256 audit | None live | Flagged offline PG, `:8080` `httpd.exe` conflict (`:8081` required), RAM headroom, global Python `3.15.2` vs `.venv` `3.12.16`, unset transient tokens. |
| **M1-F2 (DB & Backend Bring-Up)** | [M1_F2_DATABASE_BACKEND_BRINGUP_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F2_DATABASE_BACKEND_BRINGUP_REPORT.md) | `PASS WITH CONDITIONS` | `22/22` Maven + live Docker PG 19 (`:5434`) & Spring Boot (`:8081`, flags `false`) | `backend/` (`:8081`) <-> PG 19 (`:5434`) | Applied `V5`–`V9`; pre-F2 backup (`37,186` B); fail-closed `501`. **Open:** `3` unfinalized `ADV_SIM_9001` baseline sessions; tight RAM with WSL2. |
| **M1-F3 (Frontend & Gateway)** | [M1_F3_FRONTEND_GATEWAY_INTEGRATION_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F3_FRONTEND_GATEWAY_INTEGRATION_REPORT.md) | `PASS WITH CONDITIONS` | `79/79` mocked Vitest + live CDP Chromium (`21` proxied requests) | `frontend/` (`:5173`) <-> `backend/` (`:8081`) <-> PG 19 | Created & finalized `ADV_SIM_9101` (`0be985d6-...`). **Defect Resolved in F4:** `.env` single-backslash stripping in `SOMNISENSE_STORAGE_ROOT`. |
| **M1-F4 (Simulator Live Integration)** | [M1_F4_SIMULATOR_LIVE_INTEGRATION_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F4_SIMULATOR_LIVE_INTEGRATION_REPORT.md) | `PASS` | `79/79` Vitest + live CDP Chromium + 14-vector negative matrix | `frontend/` <-> `backend/` <-> `simulator_service/` (`:8091`) <-> PG 19 | Normalized `.env` forward slashes; verified full playback transport, `t=45` `spo2: null`, `80,000`-B PCM16 windows, volatile restart `404`. |
| **M1-F5 (Quality & Inference Live Integration)** | [M1_F5_QUALITY_AND_INFERENCE_LIVE_INTEGRATION_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F5_QUALITY_AND_INFERENCE_LIVE_INTEGRATION_REPORT.md) | `PASS` | `17/17` inference `pytest`, `22/22` Maven, `79/79` Vitest + live CDP Chromium + 10-row security matrix | `frontend/` <-> `backend/` <-> `inference_service/` (`:8090`, CUDA) <-> PG 19 | Executed live QC `860a0496-...` (`phase6b_qc_24_v1`) and P6B run `08e5f8b3-...` (`COMPLETED` `1.077 s`, `.npz` `4,504` B); `2` early failed harness runs preserved in DB. |
| **M1-F6 (Complete 5-Service E2E)** | [M1_F6_COMPLETE_RESEARCHER_WORKFLOW_E2E_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F6_COMPLETE_RESEARCHER_WORKFLOW_E2E_REPORT.md) | `PASS` | `122/122` tests across 4 suites + live 5-service CDP E2E across all 7 screens + cross-token `401` + 7 negative checks | All 5 tiers simultaneously (`:5173`, `:8081`, `:8090`, `:8091`, `:5434`) | All 7 screens verified cleanly with zero mutations to DB/artifacts; initial script assertion/screenshot bugs resolved in `run_f6_e2e.mjs` rerun (`EXIT=0`, `30 s`). |

---

## 3. Current Environment Baseline (Workstream F7-B)

- **Docker & Containers:** Docker Desktop started cleanly via background keepalive daemon (`task-6677`); all 6 containers healthy:
  - `somnisense-advanced-postgres`: `Up (healthy)`, `127.0.0.1:5434->5432/tcp`, `31.43 MiB / 11.5 GiB` (`0.00%` CPU).
  - Unrelated `SOMNISENSE Basic` stack preserved intact (`5/5` healthy): `somnisense-frontend-1` (`21.03 MiB`), `somnisense-backend-1` (`447.6 MiB`), `somnisense-postgres-1` (`54.02 MiB`), `somnisense-ai-service-1` (`135.4 MiB`), `somnisense-simulator-worker-1` (`52.28 MiB`).
- **PostgreSQL Engine & Migrations:** `PostgreSQL 19.0 on x86_64-pc-linux-musl, compiled by gcc (Alpine 15.2.0) 15.2.0, 64-bit`. Flyway `flyway_schema_history`: all `9` migrations (`1` through `9`) show `success = t`.
- **Host Resources & Ports:** Pre-F7 `FreeRAM_GB = 3.39 / 23.64` (recovered to `5.80 / 23.64` post-suite), `NVIDIA GeForce RTX 5050 Laptop GPU` (`8,151 MiB` total, `7,172 MiB` free, `739 MiB` used, `7%` util), `I:` free disk `178.16 GB`. Ports `5173`, `8081`, `8090`, `8091` confirmed closed at rest; zero orphaned Java/Vite/Uvicorn/Chromium processes.
- **Frozen Runtime Bundle & DB State:** `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\bundle_manifest.json` (`19,317` B, `bundle_version: 1.0.0`, `M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE`, `active_for_research: true`, `runtime_inference_enabled: true`) and `artifacts/` present and unchanged (`4` sessions, `5` stream assets, `3` QC rows, `3` prediction runs, `0` events, `2` model versions).

---

## 4. Full Service Architecture

1. **Browser Client (`http://127.0.0.1:5173`):** React 19 SPA + Vite dev proxy forwarding strictly `/api`, `/dev-auth`, and `/actuator/health` -> `http://127.0.0.1:8081` ([vite.config.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/vite.config.ts)). Production `npm run build` outputs static chunks (`max chunk 218.23 kB`, entry `48.11 kB`) with dev auth adapter code tree-shaken out.
2. **Spring Boot REST Gateway (`http://127.0.0.1:8081` under `local` profile):** Enforces authentication, RBAC, BOLA/ownership, stream upload authorization, SHA-256 verification, Flyway schema `V1`–`V9`, immutable audit logging, and fail-closed downstream dispatch (`FastApiInferenceClient` -> `:8090`, `FastApiSimulatorClient` -> `:8091`).
3. **FastAPI Inference Service (`http://127.0.0.1:8090`, `--workers 1`, CUDA):** Loads verified P6B bundle (`weights_only=True`, zero pickle), computes causal `phase6b_qc_24_v1` metrics, executes APSAA OOF or 4-fold calibrated ensemble inference, writes `.npz` (`allow_pickle=False`) atomically, and serves sliced `/internal/v1/timeline-slice`.
4. **FastAPI Simulator Service (`http://127.0.0.1:8091`, single worker, ML-free):** Manages volatile in-memory deterministic playback slots (`max_playback_slots: 32`) strictly for `CONTRACT_A_RETROSPECTIVE` finalized sessions without modifying storage or triggering inference.
5. **PostgreSQL 19 (`127.0.0.1:5434`):** Isolated container (`somnisense-advanced-postgres`) with role split (`somnisense_migrator` DDL vs `somnisense_app` DML) and database-level immutability triggers (`V1`, `V4`, `V7`, `V9`).

---

## 5. Authentication and Authorization Assessment (Workstream F7-C)

- **Stateless Bearer JWT:** [SecurityConfig.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java#L73-L109) configures `SessionCreationPolicy.STATELESS` with `oauth2ResourceServer().jwt(...)`. *(If production later adopts cookie-based BFF sessions, CSRF must be re-enabled.)*
- **Local-Dev Boundary:** Default profile is `prod` with `local-dev-auth-enabled: false` ([application.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml#L4-L67)). `SecurityConfig` aborts startup (`IllegalStateException`) if `local-dev-auth-enabled=true` outside `local`, `LocalJwtService` (`@Profile("local")`) aborts if `local` and `prod` are co-active ([LocalJwtService.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/LocalJwtService.java#L27-L53)), and frontend [AuthProvider.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/auth/AuthProvider.tsx#L108-L117) restricts `createLocalDevAuthAdapter` to `import.meta.env.DEV` (failing closed to `OIDC_NOT_CONFIGURED` in production builds).
- **RBAC, Ownership & Upload Pre-Check:** `@EnableMethodSecurity` + `@PreAuthorize` across [SessionController.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/SessionController.java), [SimulatorController.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/SimulatorController.java), [RegistryAndAuditController.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java), [SessionAccessGuard.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/SessionAccessGuard.java), and pre-multipart [StreamUploadAuthorizationFilter.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/StreamUploadAuthorizationFilter.java) isolate read vs write ownership, prevent cross-session `runId` IDOR (`findByRunIdAndSession_SessionId`), and bind simulator slots to `actor_subject` via `hmac.compare_digest`. Frontend guards in [routes.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx) mirror role boundaries (`ProtectedRoute`, `RequireRole`).
- **Expiry & Cache Purge:** [tokenStore.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/auth/tokenStore.ts) stores tokens exclusively in closure memory, applies a `5,000 ms` expiry margin ([jwtClaims.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/auth/jwtClaims.ts)), and clears token + `queryClient.clear()` on `signOut`, expiry, or HTTP `401`.

---

## 6. Internal Service Security

- **Dedicated Tokens & Constant-Time Comparison:** Inference consumes `SOMNISENSE_INTERNAL_SERVICE_TOKEN`; Simulator consumes `SOMNISENSE_SIMULATOR_SERVICE_TOKEN`. Both Pydantic `ServiceSettings` reject unknown env fields (`extra="ignore"`), fail startup under `16` chars, and validate `X-Internal-Service-Token` with `hmac.compare_digest` ([inference_service/security.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/security.py), [simulator_service/security.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/security.py)). Java digest verification uses `MessageDigest.isEqual`.
- **Loopback & OpenAPI Hardening:** `simulator_service` validates loopback binding at startup unless overridden ([simulator_service/config.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/config.py)); [InternalUrlValidator.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/config/InternalUrlValidator.java) enforces HTTPS or loopback outside `local`. Both FastAPI apps hardcode `docs_url=None, redoc_url=None, openapi_url=None`; Springdoc is disabled (`false`) in `application.yml`.
- **Minor Hardening Observations (Non-Blocking Locally):**
  1. `inference_service/config.py` defaults `host="127.0.0.1"` without a `validate_startup()` non-loopback rejection check (unlike `simulator_service`).
  2. No startup check prevents misconfiguring identical strings for `SOMNISENSE_INTERNAL_SERVICE_TOKEN` and `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` if an operator sets both identically (when distinct, cross-token rejection `401 INVALID_INTERNAL_TOKEN` was confirmed live in M1-F6).
  3. [FastApiSimulatorClient.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiSimulatorClient.java) passes raw upstream `INVALID_INTERNAL_TOKEN` on `401` (`502 BAD_GATEWAY`), whereas `FastApiInferenceClient` masks it as `INFERENCE_AUTH_FAILED`.

---

## 7. Browser Boundary Verification

- **Source & Runtime Isolation:** Zero non-test `localStorage`, `sessionStorage`, or `document.cookie` calls exist in `frontend/src/`. [env.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/env.ts) permits relative API routes only; [errors.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/errors.ts) redacts internal hosts, ports, tokens, paths, and stack traces. Prior M1-F6 CDP network telemetry recorded `0` browser calls to `:8090`, `:8091`, `:5434`, or direct `:8081`.
- **Production Bundle Scan (`frontend/dist/`):** Read-only scan across `frontend/dist/assets/*.js`, `index.html`, and `*.css` confirmed **zero** occurrences of `:8090`, `:8091`, `:5434`, `:8081`, `:8080`, `jdbc:`, `X-Internal-Service-Token`, `internal-service-token`, `localJwtSecret`, `/dev-auth/token`, `createLocalDevAuthAdapter`, `127.0.0.1`, `somnisense_app`, `somnisense_migrator`, or `localStorage`. Only benign DOM element IDs (`dev-auth-validation-error`, `dev-auth-subject`), documentation prose (`PostgreSQL`), redaction regex (`localhost`), and third-party `react-router` (`sessionStorage`) references appear in `dist/`.

---

## 8. Data Integrity Assessment

- **Storage Containment & Traversal Defenses:** Java [LocalFilesystemBlobStorageAdapter.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/storage/LocalFilesystemBlobStorageAdapter.java) resolves `toRealPath()`, rejects `/`, `\`, `:`, `..`, `.`, and `.staging`, and rejects symlinks; Python [inference_service/security.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/security.py) and [integrity.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator/somnisense_sim/integrity.py) verify symlinks and Windows NTFS junctions (`_is_link_or_junction`), `S_ISREG`, and `relative_to(resolved_root)`. *(Minor nuance: Java checks `Files.isSymbolicLink` while Python checks both symlinks and NTFS junctions.)*
- **On-Disk Application Storage Reconciliation (`app_storage`):** All `6` stored objects matched 1-to-1 before and after every F7 run, with `STAGING_COUNT = 0`:
  - `0be985d6-...\streams\202591d9-..._RAW_AUDIO_WAV`: `720,044` B (`sha256=3d480938ca099814a97ae079beefcb8ce0034db9753a4ba47eaaafdbce09c9a1`)
  - `0be985d6-...\streams\10dc8914-..._SPO2_1HZ_CSV`: `899` B (`sha256=3492b4c72c023fca31b709cda557db6381ad3c2b956bc31c50d4fd727e700089`)
  - `0be985d6-...\runs\08e5f8b3-...npz`: `4,504` B (`sha256=4614750a54b2b8704eae62fd1eb94f84aa2859c7117d6d4ec01b05513af1e6c9`)
  - `3` pre-F2 unfinalized `ADV_SIM_9001` baseline WAVs (`8,044` B each, `sha256=9f5b4c2a4d533a71ffba1c589a115f9d0e957d8187a1b0c93b4f2c882875a505`).
- **Database Counts & Secret Protection:** `.gitignore` ignores `.env` (`!! .env`), logs, and keys; application logs never print secrets or credentials. Post-F7 DB counts: `recording_sessions = 4`, `stream_assets = 5`, `signal_quality_assessments = 3`, `prediction_runs = 3`, `predicted_event_intervals = 0`, `model_versions = 2`, `audit_logs = 304` (incremented cleanly from `261` purely by F7-D fail-closed/readiness/denial audit events; zero data rows altered).

---

## 9. Backup Verification (Workstream F7-E)

Both historical and fresh custom-format (`-Fc`) PostgreSQL backups exist cleanly under `I:\SOMNISENSE_ADVANCED_DATA\backups\`:

| Backup File | Size | Header / Format | `pg_restore --list` Result | SHA-256 |
|---|---:|---|---|---|
| `somnisense_advanced_pre_m1_f2_20261208_073227.dump` | `37,186` B | `PGDMP` (`CUSTOM`, `gzip`, PG `19.0`, `77` TOC entries) | Readable cleanly (`2026-12-08 02:02:27 UTC`) | Historical baseline preserved untouched |
| `somnisense_advanced_pre_m1_f7_20261208_133305.dump` *(created fresh pre-F7)* | `56,790` B | `PGDMP` (`CUSTOM`, `gzip`, PG `19.0`, `88` TOC entries) | Readable cleanly (`2026-12-08 08:03:05 UTC`, includes `V7`–`V9` trigger functions) | `f452ee468b33453159b196610305bd8567dd41fb68444c93809ed52f43286a67` |

---

## 10. Restore-Test Status

- **Isolated Disposable Restore Drill Verdict:** **`VERIFIED / PASSED`**
- With `178.16 GB` free on `I:` and container memory well within bounds, created disposable database `somnisense_f7_restore_drill` inside `somnisense-advanced-postgres`, restored `somnisense_advanced_pre_m1_f7_20261208_133305.dump` using `pg_restore --no-owner --no-privileges`, observed **`PG_RESTORE_EXIT=0`**, and verified identical Flyway `V1`–`V9` (`9/9` `success = t`) and table counts (`sessions=4, assets=5, qc_rows=3, runs=3, events=0, audit_logs=261, model_versions=2`). Dropped `somnisense_f7_restore_drill` cleanly afterward (`drill_db_count = 0`); `somnisense_advanced` was never dropped, overwritten, or paused.

---

## 11. Resilience and Recovery Results (Workstream F7-D)

Executed live via `run_f7_resilience.mjs` (`EXIT=0` in `48 s`), corroborated by `backend_f7.log`, `inference_f7.log`, and `simulator_f7.log`:

| Scenario Tested | Observed HTTP & ErrorCode / Recovery Outcome |
|---|---|
| Readiness & liveness probes (`:8081`) | `GET /actuator/health/readiness` -> `200 {"status":"UP"}`; `/liveness` -> `200 {"status":"UP"}` |
| Inference service unavailable (`:8090` stopped) | `GET .../runs/08e5f8b3-.../timeline` -> `504 INFERENCE_SERVICE_UNREACHABLE_OR_TIMEOUT` |
| Simulator service unavailable (`:8091` stopped) | `POST .../simulator/playbacks` -> `504 SIMULATOR_SERVICE_UNREACHABLE_OR_TIMEOUT` |
| Invalid internal token via gateway | `401 INVALID_INTERNAL_TOKEN` upstream -> Gateway returns `502 INFERENCE_AUTH_FAILED` (`:8090`) and `502 INVALID_INTERNAL_TOKEN` (`:8091`) |
| Upstream recovery (`:8090` & `:8091` valid tokens) | `/timeline` recovers -> `200 OK` (`90` points); `/simulator/playbacks` -> `201` -> `DELETE` `204` |
| Simulator restart slot volatility | Stop/restart `:8091` -> `active_playback_slots: 0`; prior slot `6e87390b-...` returns `404 PLAYBACK_INSTANCE_NOT_FOUND`; new slot recovers `201` -> `204` |
| Backend unavailable + restart (`:5434` PG preserved) | Vite proxy & browser fetch while `:8081` stopped -> `502`; after `:8081` restart, `Refresh List` bypasses `30 s` `staleTime` cache, triggers `401` on pre-restart JWT, purges token + QueryClient cache, and re-authentication reloads `ADV_SIM_9101` cleanly |
| HTTP timeouts, invalid responses & orphan restart recovery | Covered by existing automated unit/integration tests (`SecurityConfigFailClosedTest`, `M1B2InferenceIntegrationTest`, `M1C5HardeningIntegrationTest` — startup `ORPHANED_BY_RESTART` triggered cleanly in Maven run; live DB stop mid-flight safely avoided per F7 constraints) |

---

## 12. Feature-Flag and Fail-Closed Verification

- **Live Fail-Closed Execution Check (`run_f7_resilience.mjs`):** Booting `:8081` under `local` with `SOMNISENSE_INFERENCE_ENABLED` and `SOMNISENSE_SIMULATOR_ENABLED` unset (`false`) caused `POST .../simulator/playbacks` -> **`501 SIMULATOR_SERVICE_DISABLED`** and `GET .../timeline` -> **`501 INFERENCE_SERVICE_M1B_PENDING`**.
- **At-Rest Configuration & `.env` Audit:** [application.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml) (`local-dev-auth-enabled: false`, `inference.enabled: ${SOMNISENSE_INFERENCE_ENABLED:false}`, `simulator.enabled: ${SOMNISENSE_SIMULATOR_ENABLED:false}`) and [application-local.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml) (`${...:false}`) remain fail-closed. Masked inspection of `.env` keys confirmed only `SOMNISENSE_DB_*`, `POSTGRES_ADMIN_*`, `SOMNISENSE_MIGRATOR_*`, `SOMNISENSE_APP_*`, `SOMNISENSE_STORAGE_ROOT`, and `SERVER_PORT` — zero persistent enabled flags or tokens.

---

## 13. Frontend Regression Results

- **Commands (`frontend/`):** `npm run typecheck`, `npm run lint`, `npm test` (`vitest run`), `npm run build` (`tsc -b && vite build`).
- **Results:** **`79 / 79` tests passed** across `15 / 15` files (`0` failed, `0` skipped, `32.16 s`), `0` `tsc` errors, `0` ESLint errors/warnings, production build succeeded (`2,437` modules transformed in `721 ms`, max chunk `218.23 kB`).
- **Coverage Split (Explicit):** `32` unit & mocked `fetch`/XHR client tests across `5` files + `47` `jsdom` React Testing Library workflow/RBAC/`axe-core` tests with mocked HTTP across `10` files (zero live backend calls in Vitest; `3` benign `HTMLCanvasElement.getContext()` jsdom notices).

---

## 14. Backend Regression Results

- **Command (`backend/`):** `.\mvnw.cmd test` *(executed outside sandbox for Docker named-pipe access)*.
- **Results:** **`22 / 22` tests passed** across `7` test classes (`0` failed, `0` skipped, `45.652 s`):
  - **8** unit / context-runner / local HTTP-stub tests (`M1C5UnitHardeningTest` [3], `SecurityConfigFailClosedTest` [5]).
  - **6** Docker Testcontainers (`postgres:19.0-alpine3.23`, Flyway `V1`–`V9`) + `MockMvc` tests (`M1AApplicationIntegrationTest` [4], `M1B2InferenceIntegrationTest` [2, mocked `:8090`]).
  - **8** Testcontainers PG 19 + `MockMvc` + real spawned `uvicorn` Python `:8091` / `:8090` integration tests (`M1C3SimulatorIntegrationTest` [3], `M1C4EndToEndWorkflowIntegrationTest` [3], `M1C5HardeningIntegrationTest` [2]).
- **Warnings:** Expected Flyway PG `19.0` newer-than-`18` notice, JDK `25` Mockito/ByteBuddy dynamic agent + CDS boot-classpath notices, and expected `ORPHANED_BY_RESTART` / fail-closed `SecurityConfigFailClosedTest` test log warnings.

---

## 15. Inference-Service Regression Results

- **Command (`inference_service/`):** `.\.venv\Scripts\python.exe -m pytest`.
- **Results:** **`17 / 17` tests passed** across `4` test files (`0` failed, `0` skipped, `33.33 s`).
- **Coverage Split:** `4` pure unit tests (`test_security_and_bundle.py` [3], `test_chunked_resampling_exact_bitwise_parity` [1]) + `13` FastAPI `TestClient` API/quality/audio/resource-safety/stress tests against synthetic temp bundles/streams (`weights_only=True`). `1` `StarletteDeprecationWarning` (`httpx` vs `httpx2`).

---

## 16. Simulator-Service Regression Results

- **Command (`simulator_service/`):** `..\inference_service\.venv\Scripts\python.exe -m pytest`.
- **Results:** **`4 / 4` tests passed** across `test_simulator_api.py` (`0` failed, `0` skipped, `1.66 s`): `1` fail-closed startup unit test + `3` FastAPI `TestClient` + ML-free subprocess isolation tests. `1` `StarletteDeprecationWarning`.

---

## 17. Research Integrity Assessment (Workstream F7-G)

- **Provenance & Cohort Boundaries:** Enforced cleanly across [bundle_manifest.json](file:///I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/bundle_manifest.json), [bundle.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/bundle.py), [inference_engine.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/inference_engine.py), and [provenance.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator/somnisense_sim/provenance.py): `ADV_APSAA_0019` excluded; enrolled APSAA subjects route strictly to held-out outer fold OOF calibrators; external/synthetic subjects use paired 4-fold calibrated probability mean (`forbid_weight_averaging: true`, `forbid_cross_fold_calibrator_mixing: true`).
- **Synchronization Contract & ScienceDB Exclusion:** Only `CONTRACT_A_RETROSPECTIVE` is accepted across backend and Python services; frontend [timelineDomain.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/timeline/timelineDomain.ts) blocks `/timeline` for `SCIENCEDB_19070`. *(Caveat: backend creation/finalization/`infer` endpoints permit `SCIENCEDB_19070` metadata; cross-modal timeline blocking is enforced at the frontend timeline guard.)*
- **Non-Interpolation, Abstention & Non-Clinical Honesty:** Missing SpO2 stays `null`/`NaN` (`t=45` verified across simulator, inference, and timeline SVG without interpolation); abstained seconds are excluded from `event_rate_per_valid_hour` denominator and flagged as NOT negative/normal ([PredictionRunDetailPanel.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/inference/PredictionRunDetailPanel.tsx), [EventAnalysisPage.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/event-analysis/EventAnalysisPage.tsx)); `0` events explicitly states *"does not establish a clinically normal recording"* ([EventIntervalsTable.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/event-analysis/EventIntervalsTable.tsx)); [NonClinicalBanner.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/layout/NonClinicalBanner.tsx) and DTO `RESEARCH_DISCLAIMER` enforce non-clinical, non-AHI framing; [ProvenanceBadge.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/ProvenanceBadge.tsx) labels `SYNTHETIC_SIM` visibly.

---

## 18. Production-Readiness Gaps (Section 8)

Audited directly against [PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md) and migrations `V1`–`V9`:

| Control | Classification | Verified Detail |
|---|---|---|
| OIDC `issuer-uri` property (`prod`) | **Partially Implemented** | Default `${OIDC_ISSUER_URI:https://oidc-unconfigured.invalid}` in `application.yml`; uses default Spring `JwtDecoder` only. |
| Fail-closed `prod` check on placeholder `OIDC_ISSUER_URI` & `SOMNISENSE_OIDC_EXPECTED_AUDIENCE` | **Not Implemented** (`Design Spec Only`) | No `expected-audience` property or startup check in `AppProperties`/`SecurityConfig`. |
| OIDC `aud` & non-blank `sub` `DelegatingOAuth2TokenValidator<Jwt>` + RS256 JWK tests | **Not Implemented / Not Verified** (`Design Spec Only`) | `0` occurrences of `JwtClaimValidator` / `DelegatingOAuth2TokenValidator`; never tested against a live external IdP. |
| Frontend OIDC PKCE / BFF session login | **Not Implemented** | Production build uses `createOidcUnconfiguredAdapter` (`OIDC_NOT_CONFIGURED`). |
| DB Role Split (`somnisense_migrator` vs `somnisense_app`), `REVOKE DELETE` (`V4`), `V7`–`V9` triggers | **Implemented** | Active in `01_init_roles.sh` and Flyway `V1`–`V9`. |
| App-layer RBAC / BOLA (`@PreAuthorize`, `SessionAccessGuard`) | **Implemented** | Verified in backend controllers and integration tests. |
| JDBC `SET LOCAL somnisense.actor_subject` / `actor_roles` propagation | **Not Implemented** (`Design Spec Only`) | `0` occurrences of `set_config` in `backend/src/`. |
| PostgreSQL `ENABLE`/`FORCE ROW LEVEL SECURITY` & `CREATE POLICY` | **Not Implemented** (`Design Spec Only`) | `0` RLS / policy DDL statements in `V1`–`V9`. |
| `V10+` least-privilege DB `REVOKE` tightening (`model_versions`, `predicted_event_intervals`, etc.) | **Not Implemented** (`Design Spec Only`) | Deferred beyond M1. |

---

## 19. Remaining Limitations (Including F7-H Operational Reproducibility)

- **Clean-Host Reproducibility (`F7-H Verdict: NO — NOT REPRODUCIBLE FROM REPO DOCS & TEMPLATES ALONE`):**
  1. `torch` (`2.11.0+cu128`) is absent from all `pyproject.toml` and `uv.lock` files (`inference_service/somnisense_inference/main.py` imports it unconditionally; clean `uv sync` would fail without out-of-band `uv pip` install).
  2. Root `README.md` remains at Phase 1 and omits M1 backend/frontend/simulator/inference startup, `:8080` conflict -> `--spring.profiles.active=local` (`:8081`), `--workers 1`, transient internal tokens & `SOMNISENSE_*_ENABLED` variables, health checks, and teardown without `docker compose down -v`.
  3. Hardcoded workstation `I:\SOMNISENSE_ADVANCED_DATA\` paths across `.env.example`, `application-local.yml`, and Python `config.py`, plus `SOMNISENSE_RUNTIME_BUNDLES_ROOT` missing from `.env.example` and manual Windows-depth `.pth` bridge in `inference_service/README.md`.
  4. `simulator_service` lacks its own `README.md`, `.venv`, and `uv.lock` (depends on `inference_service/.venv` + `PYTHONPATH=simulator_service;simulator` and `--factory` / `python -m somnisense_sim_service.main` since there is no module-level `app`).
- **Functional / Research Limits:** Real prospective streaming (`CONTRACT_B_STREAMING`) intentionally blocked; non-empty live Postgres event rows / `ABSTAINED_FULL` runs not present in `ADV_SIM_9101`; no external multicenter clinical validation (`N=31` APSAA OOF only); `HR_1HZ_CSV` and `ANNOTATIONS_JSON` excluded from simulator window playback; `/research` and `/settings` frontend routes remain placeholder views (`'planned'`); PostgreSQL `19.0` produces Flyway compatibility warnings against `18`; local single-node filesystem storage + volatile in-memory simulator slots.

---

## 20. Exact Evidence and Commands

- **Host, Docker, Storage & DB Checks:** `docker ps`, `docker stats --no-stream`, `Get-FileHash -Algorithm SHA256`, `nvidia-smi`, `Get-NetTCPConnection`, `psql` queries (`flyway_schema_history`, table counts), `Select-String` across `frontend/dist/assets/*.js`, `db/migration/*.sql`, and `application*.yml`.
- **Backup & Restore:** `docker exec somnisense-advanced-postgres pg_dump -U ... -d somnisense_advanced -Fc`, `pg_restore --list` on both `pre_m1_f2` and `pre_m1_f7` dumps, `pg_restore --no-owner --no-privileges` into disposable `somnisense_f7_restore_drill` + verification + `DROP DATABASE`.
- **Resilience & Recovery Probe:** `node ...\scratch\run_f7_resilience.mjs` -> [f7_resilience_result.json](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/scratch/f7_resilience_result.json) (`EXIT=0`, `48 s`).
- **Automated Regression Suites:** `npm run typecheck; npm run lint; npm test; npm run build` (`frontend/`), `.\.venv\Scripts\python.exe -m pytest` (`inference_service/`), `..\inference_service\.venv\Scripts\python.exe -m pytest` (`simulator_service/`), `.\mvnw.cmd test` (`backend/`).

---

## 21. Changed Files

- **Repository Code / Config / Docs Modified:** **Report only** — `docs/milestones/integration/M1_F7_FINAL_SYSTEM_QUALIFICATION_REPORT.md` (created).
- *(Temporary verification harness and JSON/log outputs reside outside the repository under the Antigravity scratch directory; zero source, config, migration, model, or test files were altered.)*

---

## 22. Git and Preservation Verification

`git status --short` confirms exact preservation of the pre-existing workspace with zero unintended edits, zero new commits, zero remotes/pushes, `.env` strictly ignored (`!! .env`), and complete preservation of `SOMNISENSE Basic`, `F:` untouched, Phases 4A–6B, SQE v1.0.1, `P6B_Hardened6B_DualPath_PlattCal_v1`, Flyway `V1`–`V9`, `ADV_SIM_9001` baseline sessions, historical failed/completed `prediction_runs`, and M1-C/D baseline code.

---

## 23. Final Runtime State

- **Closed Application Ports:** `5173`, `8081`, `8090`, `8091` confirmed `CLOSED`; zero orphaned Java/Python/Vite/Chromium processes.
- **Preserved Docker Containers:** `somnisense-advanced-postgres` (`127.0.0.1:5434`) and all `5` `SOMNISENSE Basic` containers remain `Up (healthy)`.
- **Clean Database, Storage & Hardware:** `sessions=4`, `assets=5`, `qc_rows=3`, `runs=3`, `events=0`, `model_versions=2`, `audit_logs=304`, `drill_db_count=0`, `STAGING_COUNT=0`, all `6` `app_storage` blobs unchanged, `FreeRAM_GB=5.80 / 23.64`, `RTX 5050` `7,172 MiB` free (`739 MiB` used, `5 %`). Fail-closed defaults intact (`SOMNISENSE_INFERENCE_ENABLED:false`, `SOMNISENSE_SIMULATOR_ENABLED:false`, `local-dev-auth-enabled: false` in `prod`, `.env` free of tokens/enabled flags).

---

## 24. Final System Qualification Verdict

1. **Controlled Local Academic Research-Prototype Use (`127.0.0.1`, single-workstation `local` profile): `PASS WITH CONDITIONS`**
   - Qualified on this provisioned environment based on verified full-stack integration (`M1-F1..F6`), `122/122` passing tests across all `4` suites, fail-closed defaults, verified custom backups and clean isolated restore drill, live resilience/recovery probes, security isolation, and research-integrity safeguards — conditioned on keeping fail-closed defaults at rest, injecting ephemeral distinct tokens only per session, enforcing `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY` / cohort caveats, and tracking `F7-H` onboarding/packaging gaps before handoff to another machine.
2. **Multi-Tenant / Shared-IdP Deployment: `FAIL`** *(Blocked until `PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md` controls — OIDC `aud`/PKCE, JDBC `SET LOCAL` context, PostgreSQL RLS, `V10+` revokes, TLS/mTLS, shared object storage — are implemented and tested.)*
3. **Production Clinical Use: `FAIL`** *(Prohibited — non-clinical research prototype without prospective clinical validation, `CONTRACT_B_STREAMING`, or regulatory/clinical safety certification.)*

---

## 25. Recommended Post-M1 Activities

1. **Resolve Clean-Host Reproducibility (`F7-H`):** Declare `torch` index/constraints in `pyproject.toml`/`uv.lock`, update root `README.md` with complete M1 5-service startup/health/token/shutdown runbooks, add `SOMNISENSE_RUNTIME_BUNDLES_ROOT` and bundle-build instructions to `.env.example`, and isolate `simulator_service` dependencies + `README.md`.
2. **Low-Risk Security/Resilience Polish:** Add startup loopback host check to `inference_service/config.py`, enforce distinct `SOMNISENSE_INTERNAL_SERVICE_TOKEN != SOMNISENSE_SIMULATOR_SERVICE_TOKEN` at Spring Boot startup, and align `FastApiSimulatorClient` `401` masking (`SIMULATOR_AUTH_FAILED`) with `FastApiInferenceClient`.
3. **External Cohort Research Validation:** Execute controlled offline validation on new external cohort recordings containing genuine predicted events and abstention segments once ethically cleared data is available.
4. **Pre-Production Hardening (only if targeting multi-tenant hosting later):** Implement [PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md) with RS256 JWK and RLS adversarial test suites.
