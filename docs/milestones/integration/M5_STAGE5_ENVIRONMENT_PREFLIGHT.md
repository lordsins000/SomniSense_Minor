# SOMNISENSE ADVANCED — M5 Stage 5 Environment Preflight Report

**Milestone:** M5 Stage 5 — Live System Integration (Environment Preflight)  
**Date:** 2026-12-11  
**Mode:** Strictly Read-Only Inspection & Planning (No DB mutations, no V13 cutover, no service restarts, no secret exposure)  
**Overall Preflight Verdict:** **BLOCKED FOR LIVE CANONICAL INTEGRATION (Pre-Cutover V12 Schema & Headroom Conditions)**

> **Non-Clinical Research Prototype Disclaimer:** SOMNISENSE ADVANCED is strictly a non-clinical research prototype and is not cleared for clinical diagnosis, screening, or medical treatment.

---

## 1. Executive Assessment Summary

| # | Area | Verdict | Key Finding / Gate |
|---|---|---|---|
| 1 | Frontend, Spring Boot, Inference & Simulator Configurations | **PASS** | All four application configurations, relative `/api/v1` proxy, Python 3.12.16 venvs, `uv.lock` manifests, and M1 bundle (`P6B_Hardened6B_DualPath_PlattCal_v1`, 28 files) are verified. |
| 2 | Keycloak Availability & OIDC Configuration | **PASS WITH CONDITIONS** | `somnisense-keycloak` (`26.8.2`) and `somnisense-keycloak-postgres` (`18-alpine`) exist on Docker volumes in `Exited` state; loopback `:8180` is free and bootstrap/admin scripts exist. Requires `. .\infra\keycloak\bootstrap-oidc-test.ps1` when testing OIDC mode. |
| 3 | PostgreSQL Connection & Current Flyway State | **BLOCKED** | Canonical `somnisense-advanced-postgres` (`127.0.0.1:5434`) is healthy at **Flyway V12 (`12\|12`)**, while current Stage 3A–3C backend JPA entities require **V13**. Running with `SPRING_FLYWAY_ENABLED=false` will fail Hibernate `ddl-auto: validate`; running with default `flyway.enabled=true` would unintentionally auto-migrate `:5434` because `.env` contains `SOMNISENSE_MIGRATOR_PASSWORD`. |
| 4 | Environment Variables, Secrets & Fail-Closed Flags | **PASS WITH CONDITIONS** | `.env` persists only DB, port (`8081`), and `I:` storage/bundle paths; internal tokens and enablement flags remain absent at rest. Runtime must explicitly enforce `SPRING_FLYWAY_ENABLED=false` alongside transient tokens/flags. |
| 5 | Service Ports, Dependencies & Startup Order | **PASS WITH CONDITIONS** | Target ports `5173`, `8081`, `8090`, `8091`, and `8180` are free; `5434` is bound by canonical PG19. Host `0.0.0.0:8080` (`PID 7532`) and `127.0.0.1:8088` (unrelated sibling Compose container) are occupied, making `--spring.profiles.active=local` (`:8081`) mandatory. |
| 6 | Docker / Compose Readiness & Operational Runbooks | **PASS WITH CONDITIONS** | `docker-compose.yml`, `LOCAL_OPERATIONS_RUNBOOK.md`, and `KEYCLOAK_LOCAL_OIDC_RUNBOOK.md` are verified, except: (a) unrelated sibling stack `SomniSense_Team` is running 5 containers (~762 MiB), and (b) `LOCAL_OPERATIONS_RUNBOOK.md` Tier 4 omits `SPRING_FLYWAY_ENABLED=false`. |
| 7 | Single-Worker GPU & Single-Backend-JVM Constraints | **PASS WITH WARNING** | RTX 5050 VRAM is healthy (`7,172 MiB` free / `8,151 MiB` total), `--workers 1` and `Semaphore(1)` + `primary_cuda_gpu` lease constraints are intact, and backend uses `-Xmx512m`. However, only **`4.14 GiB` of `23.64 GiB` physical RAM** is currently available. |
| 8 | Existing Integration / E2E Test Infrastructure | **PASS WITH GAP** | Backend Testcontainers suite (22 classes), Python pytest (`inference_service` + `simulator_service`), and Vitest + `axe-core` (18 files / 95 tests) are healthy. Cached Chromium (`chromium-1255`) exists, but neither NPM `playwright` nor Python `playwright` is installed in workspace environments. |

---

## 2. Detailed Preflight Findings & Evidence

### 2.1 Application Configurations (Area 1 — PASS)
- **Frontend (`frontend/`):**
  - [package.json](../../../frontend/package.json): Vite `8.4.1`, React `19.3.1`, TypeScript `6.0.3`, Vitest `5.1.2`, `axe-core` `4.14.1`. Host Node `v26.13.1`, npm `11.20.0`.
  - [vite.config.ts](../../../frontend/vite.config.ts): Binds `127.0.0.1:5173` (`strictPort: true`), proxies `/api`, `/oauth2`, `/login/oauth2`, `/logout`, `/dev-auth`, `/actuator/health` -> `DEV_API_PROXY_TARGET` (default `http://127.0.0.1:8081`).
  - [frontend/.env.example](../../../frontend/.env.example): `VITE_API_BASE_URL` empty (relative same-origin `/api/v1`). No `.env` file exists inside `frontend/`.
- **Spring Boot Gateway (`backend/`):**
  - Java `25.0.5.1` (Temurin), Spring Boot `4.2.0`.
  - [application.yml](../../../backend/src/main/resources/application.yml): Defaults to `prod` profile (`server.port: ${SERVER_PORT:8080}`, `ddl-auto: validate`, `flyway.enabled: true`, `session.store-type: jdbc`, `local-dev-auth-enabled: false`, `oidc.enabled: false`, `inference.enabled: false`, `simulator.enabled: false`).
  - [application-local.yml](../../../backend/src/main/resources/application-local.yml): Imports `optional:file:.env[.properties]` and `optional:file:../.env[.properties]`, binds `127.0.0.1:${SERVER_PORT:8081}`, enables `local-dev-auth-enabled: true` and Swagger/OpenAPI while preserving `oidc.enabled=false`, `inference.enabled=false`, and `simulator.enabled=false`.
- **FastAPI Inference Service (`inference_service/`):**
  - Independent `.venv` on Python `3.12.16`; `uv --directory inference_service lock --check` passed (`Resolved 91 packages`).
  - [inference_service/somnisense_inference/config.py](../../../inference_service/somnisense_inference/config.py): Defaults `host=127.0.0.1`, `port=8090`, `allow_non_loopback=False`, `allow_symlinks=False`, `active_bundle_id=P6B_Hardened6B_DualPath_PlattCal_v1`, requires `SOMNISENSE_INTERNAL_SERVICE_TOKEN >= 16` chars.
  - Verified runtime bundle directory `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` exists with `bundle_manifest.json` (`19,317` bytes) and `28` total files (`27` artifacts + manifest). Storage directory `I:\SOMNISENSE_ADVANCED_DATA\app_storage` exists.
- **FastAPI Simulator Service (`simulator_service/`):**
  - Independent `.venv` on Python `3.12.16`; `uv --directory simulator_service lock --check` passed (`Resolved 32 packages`).
  - [simulator_service/somnisense_sim_service/config.py](../../../simulator_service/somnisense_sim_service/config.py): Defaults `simulator_host=127.0.0.1`, `simulator_port=8091`, `simulator_allow_non_loopback=False`, `allow_symlinks=False`, requires `SOMNISENSE_SIMULATOR_SERVICE_TOKEN >= 16` chars.

### 2.2 Keycloak Availability & OIDC Configuration (Area 2 — PASS WITH CONDITIONS)
- Observed `docker ps -a`:
  - `somnisense-keycloak` (`quay.io/keycloak/keycloak:26.8.2@sha256:b12c63c23040beff917078db3d32acfefae21383dc96362cd4b47dd7a9e3ec43`): `Exited (143) 2 days ago`.
  - `somnisense-keycloak-postgres` (`postgres:18-alpine@sha256:4239b4eefbca93fc6c8acc998198c6fdccfdf74d1c05f4aebf882998bdc01411`): `Exited (0) 2 days ago`.
- Loopback port `8180` is free.
- [infra/keycloak/bootstrap-oidc-test.ps1](../../../infra/keycloak/bootstrap-oidc-test.ps1) and [docs/engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md](../../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md) provide full realm `somnisense-research` + confidential PKCE `S256` BFF client automation and offline first-admin bootstrap ([Invoke-FirstSystemAdminBootstrap.ps1](../../../infra/postgres/admin/Invoke-FirstSystemAdminBootstrap.ps1)).
- **Condition:** In `local` profile, Spring Boot runs either in `local-dev` bearer mode (`SOMNISENSE_OIDC_ENABLED=false`) OR full BFF OIDC mode (`SOMNISENSE_OIDC_ENABLED=true`, requires starting `oidc-test` containers via `. .\infra\keycloak\bootstrap-oidc-test.ps1` and checking active user/admin bootstrap in PostgreSQL `users` / `platform_roles`).

### 2.3 PostgreSQL Connection & Flyway State (Area 3 — BLOCKED)
- Canonical container `somnisense-advanced-postgres` (`postgres:19.0-alpine3.23`) is **`Up 6 hours (healthy)`** at `127.0.0.1:5434->5432/tcp`.
- Canonical `public.flyway_schema_history` (`12|12`): Migrations `V1` through `V12` are all `success = t`. **`V13__m5_patient_consent_durable_queue_and_gpu_leases.sql` is NOT applied on `:5434`.**
- PostgreSQL role flags verified on `somnisense_advanced`:
  - `somnisense_app`: `rolsuper=f`, `rolbypassrls=f`, `rolcanlogin=t`.
  - `somnisense_migrator`: `rolsuper=f`, `rolbypassrls=f`, `rolcanlogin=t`.
  - `somnisense_pg_admin`: `rolsuper=t`, `rolbypassrls=t`.
- **Blocker Details:**
  1. [PredictionRunEntity.java](../../../backend/src/main/java/com/somnisense/advanced/domain/PredictionRunEntity.java#L110-L120) and Stage 3A–3C entities/services map to `V13` schema objects (`patient_consent_events`, `gpu_resource_leases`, `prediction_runs.worker_lease_token`, etc.). Under [application.yml](../../../backend/src/main/resources/application.yml#L16) (`spring.jpa.hibernate.ddl-auto: validate`), launching Spring Boot against V12 `:5434` with `SPRING_FLYWAY_ENABLED=false` will fail schema validation at startup.
  2. Conversely, [application.yml](../../../backend/src/main/resources/application.yml#L17-L21) sets `spring.flyway.enabled: true` and `.env` currently defines `SOMNISENSE_MIGRATOR_PASSWORD`. Launching Spring Boot with `local` profile without explicitly setting `SPRING_FLYWAY_ENABLED=false` would auto-execute `V13` against canonical `:5434` silently without a pre-V13 backup/cutover drill.
- **Required Resolution (Choose One Prior to Stage 5 Bring-Up):**
  - **Path A (Authorized Canonical V13 Cutover):** Take and verify a fresh V12 custom-format backup on independent storage -> explicitly authorize and run V13 cutover as `somnisense_migrator` -> verify RLS/triggers/counts -> start runtime Spring Boot with `SPRING_FLYWAY_ENABLED=false`.
  - **Path B (Zero-Risk Isolated Live Integration DB):** Keep canonical `:5434` frozen at `V12` and spin up a dedicated disposable PostgreSQL 19 container/volume on an alternate loopback port (e.g. `:5435`) migrated cleanly through `V13`.

### 2.4 Environment Variables, Secrets & Fail-Closed Flags (Area 4 — PASS WITH CONDITIONS)
- Non-secret `.env` keys verified: `SOMNISENSE_DB_NAME=somnisense_advanced`, `SOMNISENSE_DB_HOST=127.0.0.1`, `SOMNISENSE_DB_PORT=5434`, `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage`, `SOMNISENSE_RUNTIME_BUNDLES_ROOT=I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles`, `SERVER_PORT=8081`.
- Secret key names present in `.env` (values inspected only for presence, never printed): `POSTGRES_ADMIN_USER/PASSWORD`, `SOMNISENSE_MIGRATOR_USER/PASSWORD`, `SOMNISENSE_APP_USER/PASSWORD`.
- Absent from `.env` (fail-closed): `SOMNISENSE_INFERENCE_ENABLED`, `SOMNISENSE_SIMULATOR_ENABLED`, `SOMNISENSE_INTERNAL_SERVICE_TOKEN`, `SOMNISENSE_SIMULATOR_SERVICE_TOKEN`, `SOMNISENSE_LOCAL_JWT_SECRET`, `SOMNISENSE_OIDC_*`, `KEYCLOAK_*`.
- Startup fail-closed checks verified in:
  - [SecurityConfig.java](../../../backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java#L294-L315) (forbids `local` + `prod` overlap; forbids `local-dev-auth` outside `local`; enforces HTTPS/OIDC on `prod`).
  - [OidcBffConfiguration.java](../../../backend/src/main/java/com/somnisense/advanced/security/OidcBffConfiguration.java#L75-L100) (requires non-blank issuer/clientId, client secret >= 16 chars, and audience when OIDC enabled).
  - [InternalUrlValidator.java](../../../backend/src/main/java/com/somnisense/advanced/config/InternalUrlValidator.java#L14-L84) & [SimulatorClientConfig.java](../../../backend/src/main/java/com/somnisense/advanced/config/SimulatorClientConfig.java#L16-L28) (requires distinct inference vs simulator tokens and valid internal URLs).
  - [LocalJwtService.java](../../../backend/src/main/java/com/somnisense/advanced/security/LocalJwtService.java#L35-L45) (uses ephemeral CSPRNG key in `local` mode when `SOMNISENSE_LOCAL_JWT_SECRET` is unset).

### 2.5 Service Ports, Dependencies & Startup Order (Area 5 — PASS WITH CONDITIONS)
- Listening sockets verified (`Get-NetTCPConnection -State Listen`):
  - `127.0.0.1:5434` -> `LISTEN` (`somnisense-advanced-postgres`).
  - `0.0.0.0:8080` -> `LISTEN` (host `PID 7532`, unrelated to SOMNISENSE ADVANCED; prevents running default `prod` port `8080`).
  - `127.0.0.1:8088` -> `LISTEN` (Docker sibling `somnisense-frontend-1`).
  - `5173`, `8081`, `8090`, `8091`, `8180` -> **Free / CLOSED**.

### 2.6 Docker / Compose Readiness & Operational Runbooks (Area 6 — PASS WITH CONDITIONS)
- [docker-compose.yml](../../../docker-compose.yml) separates default `postgres` (`:5434`) from `oidc-test` (`keycloak-postgres` capped at `256m`, `keycloak` capped at `1024m`).
- **Observed Resource Contention:** An unrelated Docker Compose project (`C:\Users\LORD\Downloads\Minor_Project\SomniSense_Team`, project `somnisense`) is currently running 5 containers (`somnisense-frontend-1`, `somnisense-backend-1`, `somnisense-postgres-1`, `somnisense-ai-service-1`, `somnisense-simulator-worker-1`) using `~762 MiB` RAM. Do **not** alter that project automatically; ask the user or stop only when authorized if RAM headroom is needed.
- **Runbook Delta:** [LOCAL_OPERATIONS_RUNBOOK.md](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md#L102-L110) Tier 4 starts `mvnw.cmd spring-boot:run` without `$env:SPRING_FLYWAY_ENABLED = "false"`; normal runtime sessions must explicitly set `$env:SPRING_FLYWAY_ENABLED = "false"` once V13 is applied.

### 2.7 Single-Worker GPU & Single-Backend-JVM Constraints (Area 7 — PASS WITH MEMORY WARNING)
- **GPU Observed (`nvidia-smi`):** `NVIDIA GeForce RTX 5050 Laptop GPU`, `8,151 MiB` total VRAM, **`7,172 MiB` free**, driver `621.24`.
- **Host RAM Observed:** **`23.64 GiB` total, `4.14 GiB` currently available.**
- **Guardrails Confirmed:**
  - Inference Uvicorn must launch strictly with `--workers 1` (single process owns `_CUDA_EXECUTION_LOCK` and `GpuFencingTracker`).
  - Backend uses `-Xmx512m` and [InferenceClientConfig.java](../../../backend/src/main/java/com/somnisense/advanced/config/InferenceClientConfig.java#L17-L26) bounds `inferenceExecutor` (`core=2, max=2, queue=8`) alongside `Semaphore(1)` and PostgreSQL `primary_cuda_gpu` singleton lease.
  - [bootstrap-oidc-test.ps1](../../../infra/keycloak/bootstrap-oidc-test.ps1#L32-L37) blocks launching Keycloak alongside active `:8090` GPU inference unless `-SkipGpuCheck` is explicitly supplied after confirming RAM headroom.
- **Warning:** With `4.14 GiB` free host RAM right now, running Keycloak (`~1 GiB`+) + Spring Boot (`~512 MiB` heap) + PyTorch CUDA inference (`:8090`) + Vite + Chromium concurrently risks memory pressure/paging unless unrelated containers/apps are closed or Keycloak OIDC and GPU CUDA flows are staged sequentially.

### 2.8 Existing Integration & E2E Test Infrastructure (Area 8 — PASS WITH GAP)
- **Java Integration Suites (`backend/src/test/java/com/somnisense/advanced/`):** 22 test classes present, covering Testcontainers PostgreSQL 19 (`V1–V13`), RLS pool-size-1 isolation, OIDC BFF security, M4 governance, M5 patient portal, durable queue, and GPU lease safety.
- **Python Test Suites:** 5 pytest files in `inference_service/tests/` and 2 files in `simulator_service/tests/` (`uv.lock` clean for both).
- **Frontend Test Suite:** 18 Vitest + Testing Library + `axe-core` files (95 tests passing against Vite/JSDOM).
- **Real-Browser Playwright Gap:** Chromium binaries exist at `%LOCALAPPDATA%\ms-playwright` (`chromium-1255`, `chromium_headless_shell-1255`), **but neither `playwright` / `@playwright/test` in `frontend/package.json` (`npx --prefix frontend playwright --version` attempted a download of `1.66.0`) nor Python `playwright` (`root_playwright=False`) is installed.**

---

## 3. Exact Missing Dependencies & Configuration Issues

1. **Schema Gap (BLOCKER):** Canonical PostgreSQL `:5434` is at `V12`, whereas the Stage 5 backend binary requires `V13`. Live integration cannot start against `:5434` until either authorized `V13` cutover completes or an isolated `V13` PostgreSQL instance is used.
2. **Runtime Flyway Flag:** [LOCAL_OPERATIONS_RUNBOOK.md](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md) Tier 4 must add `$env:SPRING_FLYWAY_ENABLED = "false"` for normal runtime starts when `.env` contains `SOMNISENSE_MIGRATOR_PASSWORD`.
3. **Low Free RAM (`4.14 GiB` available):** Sibling Docker stack `SomniSense_Team` (~762 MiB) plus host processes leave tight RAM headroom for simultaneous Keycloak + CUDA inference + JVM + Chromium.
4. **Playwright Runner Not Installed:** Only Chromium browser binaries are cached locally; automated Playwright tests would require either installing `playwright` or running interactive Chrome DevTools verification via the built-in browser tooling if authorized.

---

## 4. Recommended Startup Sequence (Post-V13 Readiness)

Run all steps from a **single parent PowerShell window** at the repository root (`C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED`):

1. **Database Readiness (Tier 1):**
   - Confirm `V13` target DB (authorized `:5434` V13 cutover OR isolated `:5435` PG19 test DB) is `healthy` and at Flyway `13|13`.
2. **Optional OIDC Identity Provider (if testing Keycloak BFF mode instead of `local-dev`):**
   - Verify free RAM headroom (> 4 GiB recommended); run `. .\infra\keycloak\bootstrap-oidc-test.ps1` (exported env vars stay in parent shell). Ensure offline `system_admin` and test accounts are active in `users`.
3. **Generate Transient Internal Service Tokens (in parent PowerShell, never printed or saved):**
   - Generate two distinct 48-hex tokens `$tokInf` and `$tokSim`.
4. **FastAPI Inference Service (`127.0.0.1:8090`, Tier 2):**
   - Clear simulator/enablement env vars, set `$env:SOMNISENSE_INTERNAL_SERVICE_TOKEN = $tokInf`, launch `inference_service\.venv\Scripts\python.exe -m uvicorn somnisense_inference.main:app --host 127.0.0.1 --port 8090 --workers 1` with `WorkingDirectory = inference_service/`. Verify `GET /internal/v1/health`.
5. **FastAPI Simulator Service (`127.0.0.1:8091`, Tier 3):**
   - Clear inference token/enablement env vars, set `$env:SOMNISENSE_SIMULATOR_SERVICE_TOKEN = $tokSim`, launch `simulator_service\.venv\Scripts\python.exe -m somnisense_sim_service.main` with `WorkingDirectory = simulator_service/`. Verify `GET /internal/v1/health`.
6. **Spring Boot Gateway (`127.0.0.1:8081`, Tier 4):**
   - Set `$env:SOMNISENSE_INTERNAL_SERVICE_TOKEN = $tokInf`, `$env:SOMNISENSE_SIMULATOR_SERVICE_TOKEN = $tokSim`, `$env:SOMNISENSE_INFERENCE_ENABLED = "true"`, `$env:SOMNISENSE_SIMULATOR_ENABLED = "true"`, **`$env:SPRING_FLYWAY_ENABLED = "false"`** (and OIDC vars if using Keycloak). Launch `backend\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local -Dspring-boot.run.jvmArguments=-Xmx512m` from `backend/`. Wait for `200 UP` on `http://127.0.0.1:8081/actuator/health/readiness`.
7. **React + Vite Dev Proxy (`127.0.0.1:5173`, Tier 5):**
   - Clear all transient tokens, enablement flags, and `SPRING_FLYWAY_ENABLED` from the parent shell, set `VITE_AUTH_MODE=bff-oidc` (only if OIDC enabled; omit for `local-dev`), launch `npm.cmd run dev` from `frontend/`. Verify `http://127.0.0.1:5173/actuator/health`.

---

## 5. Safe Execution Plan for M5 Stage 5 Live Integration

1. **Decision Gate — Database Target:** Obtain explicit project-lead authorization to either:
   - Execute the **V13 Canonical Cutover** (fresh pre-V13 custom-format backup on primary + secondary storage -> `pg_restore --list` + SHA-256 verification -> `somnisense_migrator` V13 migration -> V13 RLS/trigger verification), OR
   - Execute Stage 5 live integration against a **disposable isolated PostgreSQL 19 V13 instance** (preserving canonical `:5434` at `V12`).
2. **RAM Headroom Check:** Confirm free host RAM (optionally ask user before stopping unrelated `SomniSense_Team` Docker containers if running Keycloak + CUDA inference together).
3. **Full-Stack Live Bring-Up:** Follow Section 4 startup sequence with `SPRING_FLYWAY_ENABLED=false` and `--workers 1`.
4. **Live End-to-End Verification Matrix:**
   - **Admin Governance & Patient Registry (`/admin`, `/patients`):** Activate user, grant `patient` tenant role, register non-synthetic & `SYNTHETIC_SIM` patients, verify synthetic exclusion, link active patient user (`1:1`), record `PORTAL_SUMMARY_READ` consent, execute a durable queued QC -> CUDA inference run under Stage 3B/3C leasing, and inspect audit logs.
   - **Patient Portal (`/patient-portal`):** Authenticate as `patient` (both active consent -> sanitized session/run summary + drilldown -> consent withdrawal -> immediate withholding, and `ACCOUNT_SUSPENDED` / unlinked states), verifying zero raw waveforms, diagnostic labels, AHI metrics, QC internals, or storage paths in browser network/DOM.
   - **Tenant & Role Isolation:** Verify `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `patient`, and `system_admin` RBAC + cross-tenant `X-Tenant-ID` isolation against live PostgreSQL 19 RLS.
5. **Clean Teardown & Artifact Report:** Shut down tiers 5 -> 4 -> 3 -> 2 -> (optional `oidc-test`), verify clean ports and drained `prediction_runs` / `gpu_resource_leases`, verify `.env` untouched, and publish the Stage 5 live integration report.
