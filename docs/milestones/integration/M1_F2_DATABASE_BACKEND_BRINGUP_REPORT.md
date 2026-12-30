# SOMNISENSE ADVANCED — M1-F2 Database & Core Backend Bring-Up Report

- **Final Readiness Verdict for F3:** **`PASS WITH CONDITIONS`**
- **Execution Date:** `2026-12-08`
- **Scope:** Controlled live bring-up of PostgreSQL (`127.0.0.1:5434`) via Docker Desktop and Spring Boot (`127.0.0.1:8081`, `local` profile) with `SOMNISENSE_INFERENCE_ENABLED=false` and `SOMNISENSE_SIMULATOR_ENABLED=false`. Inference service (`:8090`), simulator service (`:8091`), and React/Vite frontend (`:5173`) were **not** started.

---

## 1. Executive Summary

PostgreSQL (`somnisense-advanced-postgres`, `postgres:19.0-alpine3.23`) and its pre-existing named volume (`somnisense_advanced_pgdata`) were preserved intact, verified healthy on `127.0.0.1:5434`, and backed up (`pg_dump -Fc`, `37,186` bytes, `77` TOC entries) **before** launching Spring Boot. Maven built and passed all `22/22` tests (`0` failures, `0` errors, `0` skipped) and packaged the Spring Boot JAR. Spring Boot booted cleanly under `--spring.profiles.active=local` on `127.0.0.1:8081` (leaving Apache `httpd.exe` on `0.0.0.0:8080` untouched), applied the pending Flyway migrations `V5`–`V9` (`v4 -> v9`), passed Hibernate `ddl-auto=validate`, passed `/actuator/health` (`UP`, PostgreSQL `isValid()`), verified local-dev JWT issuance/RBAC/401/403 controls, and enforced fail-closed `501 INFERENCE_SERVICE_M1B_PENDING` responses before shutting down cleanly.

---

## 2. Docker Engine Verification

- **Docker Engine:** Started cleanly via `docker desktop start` (kept alive in a background daemon session so Windows job-object teardown would not stop `Docker Desktop.exe`).
- **Versions Verified:**
  - `docker --version`: `Docker version 29.9.3, build 5457199`
  - `docker compose version`: `Docker Compose version v5.7.1`
  - `docker info`: `Server=29.9.3`, `Containers=6`, `Running=6`
- **Disk Usage (`docker system df`):**
  - Images: `6` total (`5` active, `1.803 GB`)
  - Containers: `6` total (`6` active, `372.7 kB`)
  - Local Volumes: `8` total (`2` active, `432.3 MB`)
  - Build Cache: `69` entries (`3.59 GB`)

---

## 3. Container and Volume Preservation

Inspected existing containers and volumes **before** running any database lifecycle operations:
- **Target Container (`somnisense-advanced-postgres`):** Pre-existing (`CREATED: 3 days ago`), image `postgres:19.0-alpine3.23`, state `running` (`Up ... (healthy)` via `restart: unless-stopped`), port `127.0.0.1:5434->5432/tcp`.
- **Target Volume (`somnisense_advanced_pgdata`):** Pre-existing (`CreatedAt=2026-12-04T13:33:33Z`, `Driver=local`), mounted at `/var/lib/postgresql` alongside read-only `./infra/postgres/init` -> `/docker-entrypoint-initdb.d`.
- **Unrelated Co-Located Containers (`SOMNISENSE Basic`):** Five separate containers (`somnisense-frontend-1` on `127.0.0.1:8088`, `somnisense-backend-1`, `somnisense-postgres-1`, `somnisense-ai-service-1`, `somnisense-simulator-worker-1` using `somnisense_postgres_data`) were detected and left completely untouched.
- Zero destructive commands (`down -v`, `volume prune`, `system prune`, container/volume/DB deletion) were executed.

---

## 4. PostgreSQL Startup and Health

- **`docker compose ps`:** `somnisense-advanced-postgres` `Up (healthy)` (`127.0.0.1:5434->5432/tcp`).
- **Host Port Listener:** Verified `127.0.0.1:5434` listening cleanly (`PID 31880`, `com.docker.backend`), with `0.0.0.0:8080` (`httpd.exe` `PID 7264`) untouched.
- **Engine & Size:** `PostgreSQL 19.0 on x86_64-pc-linux-musl, compiled by gcc (Alpine 15.2.0) 15.2.0, 64-bit`; database `somnisense_advanced` size `8479 kB`.
- **Roles Verified (`pg_roles`, passwords excluded):**
  - `somnisense_pg_admin` (`rolsuper=t`, `rolcreatedb=t`, `rolcreaterole=t`, `rolcanlogin=t`)
  - `somnisense_migrator` (`rolsuper=f`, `rolinherit=f`, `rolcreatedb=f`, `rolcreaterole=f`, `rolcanlogin=t`)
  - `somnisense_app` (`rolsuper=f`, `rolinherit=f`, `rolcreatedb=f`, `rolcreaterole=f`, `rolcanlogin=t`)

---

## 5. Database Backup Details

Created and verified **before** Spring Boot startup (without printing any DB credentials):
- **Method:** `docker exec` running `pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc` inside the container, copied via `docker cp` (removing an initial `0`-byte PowerShell `Set-Content` attempt cleanly).
- **Backup File Path:** `I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_pre_m1_f2_20261208_073227.dump`
- **Verified Size & Integrity:** `37,186` bytes (`LastWriteTime: 2026-12-08 07:32:27`), `Format: CUSTOM` (gzip compressed, `pg_dump 19.0`), verified readable via `pg_restore --list` (`77` TOC entries).

---

## 6. Existing Data and Schema Inventory

Pre-migration row counts (patient identifiers and raw payloads excluded):

| Table | Pre-M1-F2 Count | Notes |
|---|---|---|
| `patients` | `1` | Pre-existing synthetic test record |
| `recording_sessions` | `3` | All `lifecycle_status = STREAM_VALIDATED`, `sync_contract = CONTRACT_A_RETROSPECTIVE` (`ingested_at` `2026-12-04`) |
| `stream_assets` | `3` | Three `RAW_AUDIO_WAV` entries (`8,044` bytes each) linked 1-to-1 to the 3 sessions |
| `model_versions` | `1` (pre) -> `2` (post-V6) | Seeded `PENDING` placeholder pre-V6; `P6B_Hardened6B_DualPath_PlattCal_v1` registered cleanly by V6 |
| `signal_quality_assessments` | `0` | Empty |
| `prediction_runs` | `0` | Empty |
| `predicted_event_intervals` | `0` | Empty |
| `session_reviewer_assignments` | `0` | Empty |
| `audit_logs` | `24` (pre) -> `31` (post) | Appended `+7` entries strictly from M1-F2 auth, 401/403, model list, session list, and fail-closed `501` checks |

---

## 7. Flyway V1–V9 Status

- **Pre-Startup State (`flyway_schema_history`):** Only `V1` through `V4` were previously applied (`success = t`, created `2026-12-04`). `V5` through `V9` were verified against repository scripts in `backend/src/main/resources/db/migration/` as safe non-destructive schema/index/trigger/seed upgrades compatible with all existing rows.
- **Post-Startup State:** Flyway validated all `9` migrations (`00:00.022s`) and applied `V5`–`V9` sequentially (`v4 -> v9` in `00:00.060s`, `success = t` across ranks `1..9`):
  - `V5__active_run_unique_index.sql`
  - `V6__register_qualified_p6b_model.sql`
  - `V7__recording_session_finalization.sql`
  - `V8__prediction_run_quality_reference.sql`
  - `V9__harden_prediction_run_lineage_immutability.sql`
- **Schema Validation:** Hibernate ORM `7.4.15.Final` completed entity validation (`spring.jpa.hibernate.ddl-auto=validate`) cleanly with zero errors. (Non-blocking Flyway info note: Flyway warned that PostgreSQL `19.0` is newer than its latest verified version `18`.)

---

## 8. Maven Build and Test Results

Executed `.\mvnw.cmd test package` inside [`backend/`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend):
- **Total Duration:** `01:22 min` (`BUILD SUCCESS`)
- **Aggregate Results:** **`Tests run: 22, Failures: 0, Errors: 0, Skipped: 0`**
  - `M1AApplicationIntegrationTest`: `4` passed (`15.01 s`)
  - `M1B2InferenceIntegrationTest`: `2` passed (`4.615 s`)
  - `M1C3SimulatorIntegrationTest`: `3` passed (`6.810 s`)
  - `M1C4EndToEndWorkflowIntegrationTest`: `3` passed (`39.46 s`)
  - `M1C5HardeningIntegrationTest`: `2` passed (`8.859 s`)
  - `M1C5UnitHardeningTest`: `3` passed (`0.078 s`)
  - `SecurityConfigFailClosedTest`: `5` passed (`0.468 s`)
- **Compiler / Build Warnings:** One javac deprecation warning note on `M1AApplicationIntegrationTest.java` and one benign notice skipping non-existent `src\test\resources`. `pom.xml` was unmodified.
- **Repackaged JAR:** `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED\backend\target\somnisense-advanced-backend-0.1.0-SNAPSHOT.jar`

---

## 9. Spring Boot Startup

- **Command & Profile:** `java -Xmx512m -jar backend\target\somnisense-advanced-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=local` (started from repo root so [`application-local.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml) imported `.env` cleanly), with `SOMNISENSE_INFERENCE_ENABLED=false`, `SOMNISENSE_SIMULATOR_ENABLED=false`, and zero internal service tokens set.
- **Startup Evidence:**
  - Active profile confirmed: `The following 1 profile is active: "local"`
  - Tomcat `11.0.27` bound cleanly to **`127.0.0.1:8081`** (`PID 30060`, `349.2 MB` working set), startup completed in **`5.761 seconds`**, zero stderr lines (`spring_f2_err.log` = `0` bytes).
  - Process was stopped cleanly at the end of F2 verification (`127.0.0.1:8081` is free again).

---

## 10. Backend Health Results

- **Application Health (Public):** `GET http://127.0.0.1:8081/actuator/health` -> HTTP `200`, `{"groups":["liveness","readiness"],"status":"UP"}`.
- **Application + Database Health (Authorized `system_admin`):** `GET http://127.0.0.1:8081/actuator/health` -> HTTP `200`, `status: "UP"`, `db`: `{"status":"UP","details":{"database":"PostgreSQL","validationQuery":"isValid()"}}`, `diskSpace`: `UP`, `livenessState`: `UP`, `readinessState`: `UP`, `ping`: `UP`, `ssl`: `UP`.
- **Scope Distinction:** Spring Boot Application (`UP`) and PostgreSQL DB (`UP`) passed live verification; internal inference (`:8090`), simulator (`:8091`), and frontend (`:5173`) were **not** running and are not claimed operational here.

---

## 11. Authentication Verification

All tokens remained strictly ephemeral inside script variables (`0` token strings persisted or logged):
- Unauthenticated `GET /api/v1/models` -> HTTP **`401`**
- Invalid Bearer token `GET /api/v1/models` -> HTTP **`401`**
- `POST /dev-auth/token` (`subject: m1f2.admin`, `roles: ["system_admin","researcher_analyst"]`) -> HTTP **`200`** (`tokenType=Bearer`, `expiresInSeconds=900`, `tokenLength=237`)
- `POST /dev-auth/token` with unsupported role (`superuser`) -> HTTP **`400`** (`INVALID_DEV_ROLE`)
- Authenticated `GET /api/v1/models` -> HTTP **`200`** returning `P6B_Hardened6B_DualPath_PlattCal_v1` (`activeForResearch: true`, verified `bundleSha256` & `calibratorSha256`) and `P6B_Hardened6B_DualPath_PlattCal_PENDING` (`activeForResearch: false`)
- Authenticated `GET /api/v1/sessions` (`system_admin` / `researcher_analyst`) -> HTTP **`200`** (`count=3`)
- Role restrictions:
  - `GET /api/v1/sessions` with `ml_operator` token -> HTTP **`403`**
  - `GET /api/v1/audit-logs` with `researcher_analyst` token -> HTTP **`403`**
- **Frontend Proxy Compatibility:** [`frontend/vite.config.ts`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/vite.config.ts#L8-L36) proxies `/api`, `/dev-auth`, and `/actuator/health` directly to `http://127.0.0.1:8081`, matching the verified gateway address cleanly.

---

## 12. Disabled-Feature-Flag Verification

Verified against the live running Spring Boot instance with `SOMNISENSE_INFERENCE_ENABLED=false`, `SOMNISENSE_SIMULATOR_ENABLED=false`, and no internal service tokens configured:
- `POST /api/v1/sessions/6e058521-1a26-4dfa-8810-52b33bad0493/quality-check` -> HTTP **`501`** (`INFERENCE_SERVICE_M1B_PENDING`: `"FastAPI quality/inference service is disabled."`)
- `POST /api/v1/sessions/6e058521-1a26-4dfa-8810-52b33bad0493/runs` -> HTTP **`501`** (`INFERENCE_SERVICE_M1B_PENDING`: `"FastAPI runtime inference execution is disabled."`)
- `POST /api/v1/sessions/6e058521-1a26-4dfa-8810-52b33bad0493/simulator/playbacks` -> HTTP **`409`** (`SESSION_NOT_FINALIZED`: `"Recording session must be finalized before simulator playback."`) because [`SimulatorOrchestrationService.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/SimulatorOrchestrationService.java#L68-L70) rejects unfinalized sessions prior to [`FastApiSimulatorClient.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/client/FastApiSimulatorClient.java#L262-L266) checking `SOMNISENSE_SIMULATOR_ENABLED=false` (`501 SIMULATOR_SERVICE_DISABLED`). Neither inference nor simulator execution bypassed fail-closed checks.

---

## 13. Application Storage Reconciliation

Inspected `I:\SOMNISENSE_ADVANCED_DATA\app_storage\` without modifying any file:
- **`.staging\`:** Empty (`0` files).
- **`sessions\` (`3` files, `8,044` bytes each, SHA-256 `9f5b4c2a...`):** Exact **1-to-1 match** with all `3` `stream_assets` rows in PostgreSQL (`asset_id`s `ca0b27c4-...`, `4a7a3e40-...`, `868ba53b-...` across sessions `6e058521-...`, `85f4f56f-...`, `b5b711fe-...`).
- **Orphaned / Unverified Files:** **`0`** orphaned artifacts; **`0`** staging leaks.

---

## 14. Resource Usage

- **Host RAM After ContainerBring-Up + Post-Spring-Shutdown:** `TotalRAM_GB = 23.64 GB`, **`FreeRAM_GB = 2.35 GB`** (down from `5.59 GB` pre-Docker because Docker Desktop WSL2 `vmmemWSL` + 6 running containers hold `~2.5+ GB`, alongside host VS Code/LSP processes).
- **Spring Boot JVM Footprints (`-Xmx512m`):** `349.2 MB` working set while running on `127.0.0.1:8081`.
- **PostgreSQL Container (`somnisense-advanced-postgres`):** Healthy on `127.0.0.1:5434`; Apache `httpd.exe` on `0.0.0.0:8080` unaffected.

---

## 15. Errors and Limitations

1. Initial binary backup pipe using PowerShell `Set-Content -Encoding Byte` failed cleanly (`0`-byte dump removed immediately); replaced with in-container `pg_dump -Fc` + `docker cp`, producing the verified `37,186`-byte archive.
2. Initial pre-V7 SQL inspection query against `recording_sessions` failed cleanly with `column "finalized_at" does not exist` because V7 was still pending at that step; re-queried pre-V7 columns cleanly and confirmed `finalized_at` post-V7 migration.
3. Because the 3 pre-existing sessions are `STREAM_VALIDATED` (unfinalized), live `POST /simulator/playbacks` stops at `409 SESSION_NOT_FINALIZED` rather than reaching `501 SIMULATOR_SERVICE_DISABLED`; the disabled-flag `501` path is verified via `FastApiSimulatorClient.java` and F4 live bring-up will test a finalized recording.
4. `FreeRAM_GB` dropped to `2.35 GB` with Docker Desktop WSL2 active; unnecessary background processes should be trimmed before starting Vite + Python services in F3–F6.

---

## 16. Exact Commands and Evidence

- Docker startup & inspection: `docker desktop start` (daemon task), `docker --version`, `docker compose version`, `docker ps -a`, `docker volume ls --filter "name=somnisense"`, `docker inspect somnisense-advanced-postgres`, `docker volume inspect somnisense_advanced_pgdata`.
- Backup & verification: `pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc` inside `somnisense-advanced-postgres`, `docker cp`, `pg_restore --list`.
- Schema & storage checks: `psql` queries over `flyway_schema_history`, table counts, `stream_assets`, `model_versions`, `recording_sessions`, plus `Get-FileHash -Algorithm SHA256` on `I:\SOMNISENSE_ADVANCED_DATA\app_storage`.
- Build & startup: `.\mvnw.cmd test package` (`22` passed, `0` failed), `java -Xmx512m -jar backend\target\somnisense-advanced-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=local`, HTTP checks against `http://127.0.0.1:8081` (`scratch/verify_f2_backend.ps1`).

---

## 17. Preservation and Git Verification

- `git rev-parse --short HEAD` remains **`cbee2b0`** (branch `main`, zero new commits, zero pushes).
- `git status --short` confirms zero unintended edits outside `backend/target/` (gitignored/untracked build output) and this canonical report under `docs/milestones/integration/`.
- Zero changes to SOMNISENSE Basic (all 5 containers preserved running untouched), Phases 4A–6B, frozen models/bundle, M1-C1–C5, M1-D0–D5, `.env`, or `F:` drive.

---

## 18. Verdict & Readiness for F3

**Verdict: `PASS WITH CONDITIONS`** — Database (`127.0.0.1:5434`, `v9`), persistent data (`3/3` assets matched 1-to-1), Maven build (`22/22` tests passing), Spring Boot gateway (`127.0.0.1:8081` `local` profile), local-dev auth/RBAC, and fail-closed safety (`501`) are verified and ready for **M1-F3 (Frontend + Gateway Integration)**, subject to managing the tight `2.35 GB` free host RAM headroom before adding Vite dev and Python workers.
