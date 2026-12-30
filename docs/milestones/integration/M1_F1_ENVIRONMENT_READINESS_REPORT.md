# SOMNISENSE ADVANCED — M1-F1 Environment & Service Readiness Audit Report

- **Final Readiness Verdict:** **`READY WITH CONDITIONS`**
- **Audit Date:** `2026-12-08`
- **Audit Nature:** Strictly read-only inspection across Git baseline, host runtimes, service configurations, listening ports, Docker/PostgreSQL setup, Python services, cryptographic runtime bundle integrity, storage/RAM/GPU resources, and fail-closed safety defaults. Zero services were started, stopped, migrated, rebuilt, or modified during this audit.

---

## 1. Executive Summary

All core software toolchains, source configurations, database migration scripts, Python virtual environments (`3.12.16` with CUDA-enabled PyTorch `2.11.0+cu128`), and the frozen model bundle (`P6B_Hardened6B_DualPath_PlattCal_v1`) are present and verified intact on disk (`C:` and `I:` drives). Both recorded SHA-256 commitments (`8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` bundle and `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` calibrator package) matched independently without loading `.pt` model weights, and fail-closed safety (`SOMNISENSE_INFERENCE_ENABLED=false`, `SOMNISENSE_SIMULATOR_ENABLED=false`) is preserved.

**Verdict is `READY WITH CONDITIONS` (not unconditionally `READY` yet) due to five concrete operational conditions:**
1. **Docker Engine & PostgreSQL Offline:** Docker Desktop Engine (`npipe:////./pipe/dockerDesktopLinuxEngine`) is not running, so `somnisense-advanced-postgres` container state, volume `somnisense_advanced_pgdata`, and initialized schema state could not be inspected live and are currently **`NOT RUNNING / UNVERIFIED`**.
2. **Port `8080` Collision Risk:** `0.0.0.0:8080` is occupied by `httpd.exe` (`PID 7264`). Spring Boot defaults to `spring.profiles.default: prod` (`SERVER_PORT:8080` without importing `.env`); live startup **must** explicitly activate `--spring.profiles.active=local` (`application-local.yml` imports `.env` and binds `127.0.0.1:8081`, which is free).
3. **Tight Current Free RAM (`5.59 GB` of `23.64 GB`):** Concurrent startup of Docker Desktop/WSL2 + PostgreSQL + Spring Boot JVM + Vite + CUDA FastAPI inference requires closing background IDE/language-server headroom cleanly and enforcing the single-worker inference constraint.
4. **Global Python (`3.15.2`) vs Service Venv (`3.12.16`) & Shared `simulator_service` Environment:** Default PATH `python` is `3.15.2` (outside `>=3.12,<3.13`), while `inference_service/.venv` provides Python `3.12.16`. `simulator_service` has no `.venv` or `uv.lock` of its own and intentionally reuses `inference_service/.venv` with `PYTHONPATH` set to `simulator_service;simulator` (matching `M1C5HardeningIntegrationTest.java`).
5. **Internal Service Tokens Intentionally Unset in `.env`:** `.env` configures DB/storage/port `8081` only; `SOMNISENSE_INTERNAL_SERVICE_TOKEN` and `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` (`>= 16` chars each) must be injected cleanly via transient process environment variables when enabling Simulator or Inference stages.

---

## 2. Git and Workspace Baseline

| Item | Observed State |
|---|---|
| Repository root | `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED` |
| Active branch | `main` |
| `HEAD` commit | `cbee2b024a48af35e1677abfe6045a4325720cdd` (`docs(research): record Phase 2 final commit report and handoff`) |
| Prior recent commits | `80ef44d` (Phase 2 baseline), `654d276` (Phase 1 baseline) |
| Tracked modified files (`M`) | `.gitignore`, `docs/planning/ANTIGRAVITY_EXECUTION_HANDOFF.md`, `docs/planning/PHASE_1_ROADMAP_AND_ACCEPTANCE_GATES.md`, `docs/research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md`, `pyproject.toml`, `uv.lock` |
| Untracked workspace additions (`??`) | `.env.example`, `.kilo/`, `.vscode/`, `backend/`, `docker-compose.yml`, `docs/` reports, `frontend/`, `inference_service/`, `infra/`, `simulator/`, `simulator_service/`, `src/`, `tests/` |
| `.env` git-ignored state | Ignored via [`.gitignore`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/.gitignore#L14) (`.env`, `.env.*`, `!.env.example`, `*credentials*`, `*secret*`, `*token*`) |
| Root workspace artifacts | Pre-existing `.env`, `.env.example`, `.gitignore`, `.python-version`, `docker-compose.yml`, `pyproject.toml`, `README.md`, `uv.lock`, `.venv/`, `%TEMP%/`, `.pytest_cache/` (zero stray milestone reports in root) |
| Target binary build check | `backend/target/` does not exist (Maven compilation/packaging needed when launching backend cleanly) |

No integration-specific application edits were introduced during M1-F1; M1-E report and frontend files remain preserved intact.

---

## 3. Software Environment and Versions

| Component | Installed / Configured Version | State | Compatibility & Risk Notes |
|---|---|---|---|
| Windows OS | `Microsoft Windows 11 Home Single Language`, `10.0.26300` (Build `26300`) | **Installed / Running** | Verified via `Win32_OperatingSystem` (host physical RAM `23.64 GB`). |
| Java Runtime & Compiler | OpenJDK `25.0.5.1+2` LTS (Eclipse Adoptium `jdk-25.0.5.10002-hotspot`), `javac 25.0.5.1` | **Installed** | Matches [`backend/pom.xml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/pom.xml#L21) `<java.version>25</java.version>`. |
| Maven Wrapper | Apache Maven `3.9.16` (`backend/mvnw.cmd`) | **Installed** | Configured for Spring Boot `4.2.0` (`springdoc 3.2.1`). Backend JAR not yet pre-built (`backend/target` absent). |
| Python (Global PATH) | Python `3.15.2` | **Installed** | **Risk:** Fails `>=3.12,<3.13` constraint in all three `pyproject.toml` files. Never use global `python` to launch services. |
| Python (`.venv` & `inference_service/.venv`) | Python `3.12.16` | **Installed** | Root `.venv` has `torch 2.11.0+cu128`, `numpy 2.5.5`, `scipy 1.18.1`, `scikit-learn 1.9.1`, `soundfile 0.14.0`, `catboost 1.2.10`. `inference_service/.venv` adds `fastapi 0.165.1`, `uvicorn 0.55.0`, `pydantic 2.14.4`, `pydantic-settings 2.16.4`, `httpx 0.29.0` and bridges root `.venv` via `somnisense_research_bridge.pth`. |
| `uv` & Lockfiles | `uv 0.13.9` | **Installed** | Root [`uv.lock`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/uv.lock) and [`inference_service/uv.lock`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/uv.lock) exist. `simulator_service` lacks its own `.venv` and `uv.lock`. |
| Node.js & npm | Node `v26.13.1`, npm `11.20.0` | **Installed** | Satisfies [`frontend/package.json`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/package.json#L8-L11) (`node >=22.12.0`, `npm >=11.0.0`). Production build & 79 Vitest tests passed in M1-E. |
| PostgreSQL CLI & Image | Host client `psql.exe` (`PostgreSQL 19`); Docker image configured `postgres:19.0-alpine3.23` | **Installed / Configured (Container Stopped)** | Matches [`docker-compose.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docker-compose.yml#L5). Live Postgres server offline because Docker Engine is stopped. |
| Docker & Compose | Docker `29.9.3` (build `5457199`), Docker Compose `v5.7.1` | **Installed (Daemon Stopped)** | `docker info` / `ps` failed to open `//./pipe/dockerDesktopLinuxEngine`. Desktop daemon must be started before DB startup. |
| NVIDIA Driver / GPU | Driver `621.24`, CUDA UMD `13.5`, `NVIDIA GeForce RTX 5050 Laptop GPU` (`8151 MiB` VRAM) | **Installed / Active** | `739 MiB / 8151 MiB` WDDM baseline usage (`0` running GPU compute processes). |

---

## 4. Verified Service Topology

| Service | State | Bind & Port | Health / Edge Endpoint | Auth Mechanism | Startup Dependencies | Storage / Data Path | Config Source |
|---|---|---|---|---|---|---|---|
| **React 19 + Vite SPA** (`frontend`) | Configured & Tested (`jsdom` + static preview) | `127.0.0.1:5173` (dev) / `127.0.0.1:4173` (preview) | Proxies `/api`, `/dev-auth`, `/actuator/health` -> `DEV_API_PROXY_TARGET` (default `http://127.0.0.1:8081`) | In-memory JWT only (`POST /dev-auth/token` in dev; `OIDC_NOT_CONFIGURED` in prod build) | Spring Boot Gateway (`127.0.0.1:8081`) | Static assets (`frontend/dist`) | [`frontend/vite.config.ts`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/vite.config.ts#L8-L37) |
| **Spring Boot Control Plane** (`backend`) | Configured & Tested (M1-C5 Testcontainers; no live daemon) | `127.0.0.1:8081` (`local` profile & `.env`); fallback `8080` (`prod` default) | `GET /actuator/health` (readiness/liveness probes enabled) | OAuth2 Resource Server JWT or `local-dev` HMAC JWT + RBAC + ownership guards; sends `X-Internal-Service-Token` downstream | PostgreSQL (`127.0.0.1:5434`); optional Simulator (`:8091`) & Inference (`:8090`) if flags enabled | `SOMNISENSE_STORAGE_ROOT` (`I:\SOMNISENSE_ADVANCED_DATA\app_storage`) | [`application.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml#L1-L88), [`application-local.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml#L1-L25) |
| **PostgreSQL 19 DB** (`postgres` service) | Configured (`docker-compose.yml`); **Daemon Stopped** | `127.0.0.1:5434` -> container `5432` | `pg_isready -U somnisense_pg_admin -d somnisense_advanced` (5s interval) | Role split via [`01_init_roles.sh`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/init/01_init_roles.sh#L1-L33) (`somnisense_migrator` + `somnisense_app`) | Docker Desktop Linux Engine + named volume `somnisense_advanced_pgdata` | Named Docker volume `somnisense_advanced_pgdata` (`/var/lib/postgresql`) | [`docker-compose.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docker-compose.yml#L4-L32), `.env` |
| **FastAPI Inference Service** (`inference_service`) | Configured & Tested (unit + M1-B2/C5 smoke; **Not Running**) | `127.0.0.1:8090` (`SOMNISENSE_HOST`, `SOMNISENSE_PORT`) | `GET /internal/v1/health` (auth required; verifies bundle manifest) | Fail-closed `X-Internal-Service-Token` (`SOMNISENSE_INTERNAL_SERVICE_TOKEN >= 16` chars, constant-time `hmac.compare_digest`); loopback default | Python `3.12.16` `.venv` + `SOMNISENSE_STORAGE_ROOT` + `SOMNISENSE_RUNTIME_BUNDLES_ROOT` | `I:\SOMNISENSE_ADVANCED_DATA\app_storage` & `runtime_bundles` (no symlinks) | [`config.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/config.py#L13-L50), [`main.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/main.py#L129-L181) |
| **FastAPI Simulator Service** (`simulator_service`) | Configured & Tested (unit + M1-C4/C5 tests; **Not Running**) | `127.0.0.1:8091` (`SOMNISENSE_SIMULATOR_HOST`, `SOMNISENSE_SIMULATOR_PORT`) | `GET /internal/v1/health` (auth required; returns slot counts) | Dedicated `X-Internal-Service-Token` (`SOMNISENSE_SIMULATOR_SERVICE_TOKEN >= 16` chars); `simulator_allow_non_loopback=false` | `inference_service/.venv` + `PYTHONPATH=simulator_service;simulator` + `SOMNISENSE_STORAGE_ROOT` | Read-only reads from `I:\SOMNISENSE_ADVANCED_DATA\app_storage` (no symlinks) | [`config.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/config.py#L13-L53), [`main.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/main.py#L81-L143) |

**HTTP Timeouts (Verified):**
- Spring Boot -> Inference: `5s` connect, `120s` read (`async.run-timeout-seconds: 300`, `core/max-pool-size: 2`, `queue-capacity: 8`). Note M1-C5 requires **1 Uvicorn worker** (`SOMNISENSE_INFERENCE_WORKERS=1`) unless explicitly requalified.
- Spring Boot -> Simulator: `5s` connect, `30s` read (`max_slots: 32`, `slot_ttl: 1800s`, `max_window_seconds: 10.0`).

---

## 5. Port and Process Availability

Host TCP listener scan (`Get-NetTCPConnection -State Listen`) and process inspection (`Win32_Process`):

| Port | Purpose | Current Host State | Listener / Owner |
|---|---|---|---|
| `5173` | Frontend Vite dev server | **FREE** | None |
| `4173` | Frontend Vite preview server | **FREE** | None |
| `5434` | Docker PostgreSQL host forward | **FREE** | None |
| `5432` | Default PostgreSQL port | **FREE** | None |
| **`8080`** | Spring Boot fallback default | **OCCUPIED (Conflict!)** | `0.0.0.0:8080` -> `httpd.exe` (`PID 7264`, worker `10336`) |
| `8081` | Spring Boot `local` / `.env` `SERVER_PORT` | **FREE** | None |
| `8090` | Internal FastAPI Inference | **FREE** | None |
| `8091` | Internal FastAPI Simulator | **FREE** | None |

Observed Java/Node background processes (`java.exe` `314.4 MB` / `250.1 MB` = VS Code RedHat Java & Spring Boot Language Servers; `node.exe` `255.6 MB` = local `C:\AI_Router_Lab\node_modules\omniroute\dist\server-ws.mjs` & `77.4 MB`/`55.2 MB` = GSD MCP) confirm **zero SOMNISENSE application services are currently running**.

---

## 6. Database Readiness

| Check | Status | Evidence |
|---|---|---|
| Docker Compose service & image | **Configured** | [`docker-compose.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docker-compose.yml#L4-L28): `postgres:19.0-alpine3.23`, container `somnisense-advanced-postgres`, port `127.0.0.1:5434:5432`. |
| Database & role isolation config | **Configured** | `.env` defines `SOMNISENSE_DB_NAME=somnisense_advanced`, `SOMNISENSE_DB_HOST=127.0.0.1`, `SOMNISENSE_DB_PORT=5434`, plus admin/migrator/app user & password keys. [`01_init_roles.sh`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/init/01_init_roles.sh#L1-L33) restricts schema ownership to `somnisense_migrator` and runtime DML privileges to `somnisense_app`. |
| Flyway migrations (`V1`–`V9`) | **Present & Ordered** | 9 contiguous SQL migrations in `backend/src/main/resources/db/migration/` (`V1__initial_core_schema.sql` through `V9__harden_prediction_run_lineage_immutability.sql`), with [`V6__register_qualified_p6b_model.sql`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V6__register_qualified_p6b_model.sql#L1-L23) registering `P6B_Hardened6B_DualPath_PlattCal_v1`. `spring.jpa.hibernate.ddl-auto=validate`. |
| Persistent Docker container & live DB state | **NOT RUNNING / UNVERIFIED** | Docker Engine pipe unavailable (`docker ps -a` / `docker volume ls` failed). Whether `somnisense_advanced_pgdata` already contains prior smoke data or unapplied migrations **cannot be verified** until Docker Desktop is started cleanly in F2. |

---

## 7. Python Service Readiness

- **Root Research Stack (`.venv`, Python `3.12.16`):** Matches [`pyproject.toml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/pyproject.toml#L6-L18) and `uv.lock`; includes `torch 2.11.0+cu128`, `numpy 2.5.5`, `scipy 1.18.1`, `scikit-learn 1.9.1`, `soundfile 0.14.0`, `catboost 1.2.10`.
- **`inference_service` (`inference_service/.venv`, Python `3.12.16`):** Matches [`inference_service/pyproject.toml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/pyproject.toml#L1-L21) and bridges `src/` + `.venv/Lib/site-packages` via [`somnisense_research_bridge.pth`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/.venv/Lib/site-packages/somnisense_research_bridge.pth). Exposes `/internal/v1/{health,quality-audit,infer,timeline-slice}` (OpenAPI/docs disabled in production). Requires `SOMNISENSE_INTERNAL_SERVICE_TOKEN` (`>= 16` chars) at startup (`validate_startup()`), **must run with 1 worker** per M1-C5.
- **`simulator_service` (`simulator/` + `simulator_service/`):** No standalone `simulator_service/.venv` or `uv.lock` exists; validated backend harnesses (`M1C5HardeningIntegrationTest.java:126-132`) launch it via `inference_service/.venv/Scripts/python.exe -m uvicorn somnisense_sim_service.main:create_app --factory` with `PYTHONPATH=simulator_service;simulator` and dedicated `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` (`>= 16` chars). Health, inspect, and playback routes all require `X-Internal-Service-Token` and reject symlinks (`allow_symlinks=False`).
- **Running state:** Neither Python service is currently running; both are **Installed & Configured (Not Running)**.

---

## 8. Model Bundle Integrity

Inspected `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\` read-only (no PyTorch weights loaded):

| Verification Item | Expected / Documented | Verified On-Disk Result | Status |
|---|---|---|---|
| Bundle directory & manifest | `P6B_Hardened6B_DualPath_PlattCal_v1/bundle_manifest.json` | Exists (`19,317` bytes) + `27` artifact files (`1.389 MB` total across `28` files) | **VERIFIED** |
| `verify_runtime_bundle` commitment check | `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` | `bundle_sha256='8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358'`, `manifest_verified=True`, `artifact_count=27`, `verification_error=None` | **EXACT MATCH** |
| Calibrator package SHA-256 (`fold_0..3` `calibrator_payload_sha256` commitment) | `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` | Computed `sha256(json([fold_0..3 payload_sha256]))` = `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` | **EXACT MATCH** |
| Qualification & DB model tag alignment | `M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE` / [`V6`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V6__register_qualified_p6b_model.sql#L11-L16) | Matches `P6B_Hardened6B_DualPath_PlattCal_v1` in `V6` byte-for-byte (`allow_pickle=false`, `weights_only=true`) | **VERIFIED** |

---

## 9. Storage and Resource Readiness

- **Disk Drives (`F:` untouched):**
  - `C:`: `99.65 GB` free (`201.01 GB` used)
  - `I:`: `178.16 GB` free (`73.84 GB` used)
- **`I:\SOMNISENSE_ADVANCED_DATA\` Layout:**
  - Expected directories intact: `app_storage`, `runtime_bundles`, `manifests`, `raw`, `interim`, `processed`, `feature_cache`, `spectrogram_cache`, `model_checkpoints`, `experiment_outputs`, plus cohort archives (`APSAA.zip`, `ScienceDB_19070.zip`, `dataset_OSAS.pickle`, `psg-ipa-1.0.0.zip`, `slpdb-1.0.0.zip`).
  - `app_storage\` already exists (`I:\SOMNISENSE_ADVANCED_DATA\app_storage`) with `.staging\` and `sessions\` containing **3 pre-existing files (`0.023 MB`)** dated `2026-12-04 21:16:57` (confirm against PostgreSQL state once Docker DB starts in F2 so orphaned files vs DB rows are accounted cleanly).
- **Docker Storage Usage:** Unavailable (`docker system df` failed while Docker Engine is stopped).
- **RAM & GPU Headroom Risk:**
  - Host physical RAM is **`23.64 GB` total / `5.59 GB` currently free** (`~18.05 GB` currently in use by VS Code/Java LSPs, OS, and background tools).
  - RTX 5050 Laptop GPU (`8151 MiB` VRAM) has `739 MiB` WDDM baseline allocation and `0` compute processes (~`7.4 GB` headroom).
  - **Consequence:** Launching Docker Desktop (WSL2 Linux VM) + PostgreSQL + Spring Boot JVM + Vite + Uvicorn (`~500 MB` cold Python/Torch footprint observed even on bundle check, rising significantly under audio resampling/inference) can easily exhaust `5.59 GB` free RAM and force swap thrashing unless unnecessary desktop processes/LSPs are minimized or JVM heap caps (`-Xmx`) are bounded during live integration, and strictly **1 Uvicorn inference worker** is maintained.

---

## 10. Inference Safety Configuration

- **Fail-Closed Defaults Verified:**
  - [`application.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml#L73-L86): `somnisense.inference.enabled=${SOMNISENSE_INFERENCE_ENABLED:false}` and `somnisense.simulator.enabled=${SOMNISENSE_SIMULATOR_ENABLED:false}`.
  - [`application-local.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml#L16-L19): preserves `:false` defaults.
  - `.env`: defines `SOMNISENSE_DB_*`, `POSTGRES_ADMIN_*`, `SOMNISENSE_MIGRATOR_*`, `SOMNISENSE_APP_*`, `SOMNISENSE_STORAGE_ROOT`, `SERVER_PORT` only — neither `SOMNISENSE_INFERENCE_ENABLED` nor `SOMNISENSE_SIMULATOR_ENABLED` nor internal service tokens exist in `.env`.
- **Bundle Metadata Distinction:** [bundle_manifest.json](file:///I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/bundle_manifest.json#L8) itself records `"runtime_inference_enabled": true` on `P6B_Hardened6B_DualPath_PlattCal_v1` (signifying the qualified M1-B2 bundle passed runtime checks), so starting `inference_service` on `:8090` makes internal `/internal/v1/health` report `inference_enabled: true`; however, **Spring Boot's public gateway refuses quality/inference orchestration fail-closed (`501`)** unless `SOMNISENSE_INFERENCE_ENABLED=true` and `SOMNISENSE_INTERNAL_SERVICE_TOKEN` are explicitly provided at Spring Boot startup.
- **Controlled Future Test Isolation (F5/F6):** Supply `SOMNISENSE_INFERENCE_ENABLED=true` and ephemeral random per-run `SOMNISENSE_INTERNAL_SERVICE_TOKEN` / `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` (`>= 16` chars) **strictly in the transient shell environment** launching Spring Boot (`--spring.profiles.active=local`), `inference_service`, and `simulator_service`, leaving `.env` and `application*.yml` fail-closed at `false`.

---

## 11. Integration Dependency Map

```mermaid
flowchart TD
    D["1. Docker Desktop Engine Running"] --> DB["2. PostgreSQL 19 Container (:5434 -> :5432, somnisense_advanced_pgdata)"]
    ST["3. Storage Root Intact (I:\\SOMNISENSE_ADVANCED_DATA\\app_storage)"] --> BE
    B["4. Verified Runtime Bundle (P6B_Hardened6B_DualPath_PlattCal_v1)"] --> INF
    DB -->|"Flyway V1..V9 & JPA validate"| BE["5. Spring Boot Gateway (127.0.0.1:8081, local profile)"]
    BE -->|"CORS/Proxy /api/v1 & /dev-auth"| FE["6. React/Vite Frontend (127.0.0.1:5173 or :4173)"]
    FE -->|"POST /dev-auth/token -> Bearer JWT"| AUTH["7. Session Auth & Recordings Intake (Upload/Finalize)"]
    ST --> INF["8. FastAPI Inference (:8090, 1 worker, shared token)"]
    ST --> SIM["9. FastAPI Simulator (:8091, shared sim token)"]
    AUTH -->|"Finalized Session + Simulator Enabled"| SIM_FLOW["10a. Virtual Simulator Playback (M1-D3)"]
    SIM --> SIM_FLOW
    AUTH -->|"Finalized Session + Inference Enabled"| QC_FLOW["10b. Causal Signal Quality Check & AI Inference Run (M1-D4)"]
    INF --> QC_FLOW
    QC_FLOW -->|"COMPLETED / ABSTAINED_FULL + Verified NPZ"| TL["11. Event Intervals & 1 Hz Synchronized Timeline (M1-D5)"]
```

- **Independent / Parallelizable Roots:** Docker/PostgreSQL (`127.0.0.1:5434`), `simulator_service` (`127.0.0.1:8091`), and `inference_service` (`127.0.0.1:8090`, after bundle/storage checks) can start independently in any order once `I:\SOMNISENSE_ADVANCED_DATA\` and transient tokens are prepared.
- **Strict Sequential Dependencies:** Spring Boot (`127.0.0.1:8081`) **depends on** PostgreSQL (`:5434`) at startup (`Flyway` + `hibernate.ddl-auto: validate`); Frontend (`:5173`) **depends on** Spring Boot (`:8081`) for `/dev-auth/token`, `/actuator/health`, and `/api/v1/*`; Simulator (`POST /simulator/playbacks`) **depends on** finalized recording + `SOMNISENSE_SIMULATOR_ENABLED=true` + `:8091`; Quality Check / Inference / `/timeline` **depend on** finalized recording + `SOMNISENSE_INFERENCE_ENABLED=true` + `:8090` (`SOMNISENSE_INFERENCE_ENABLED=false` yields controlled `501` while persisted `GET /quality`, `/runs`, `/events` remain readable from PostgreSQL).

---

## 12. Risks and Missing Prerequisites

| Severity | Finding / Prerequisite | Evidence / Impact | Mitigation Before F2–F6 |
|---|---|---|---|
| **HIGH** | **Docker Desktop Engine is not running** | `docker ps` / `docker volume ls` failed (`npipe:////./pipe/dockerDesktopLinuxEngine` absent). PostgreSQL 19 container & schema initialization state remain unverified. | Start Docker Desktop cleanly, run `docker compose up -d postgres` in F2, and inspect `flyway_schema_history` + existing `recording_sessions`/`stream_assets` rows vs the 3 files in `app_storage`. |
| **HIGH** | **Port `8080` is occupied by `httpd.exe` (`PID 7264`)** | Default Spring profile is `prod` (`SERVER_PORT:8080`, `.env` not imported). Starting Spring Boot without `--spring.profiles.active=local` will collide with `httpd.exe` or fail DB auth. | Always launch Spring Boot with `--spring.profiles.active=local` so `application-local.yml` imports `.env` and binds `127.0.0.1:8081`. |
| **MEDIUM** | **Low free host RAM (`5.59 GB` of `23.64 GB`)** | Starting Docker/WSL2 + Postgres + Spring JVM + Vite + PyTorch inference simultaneously risks RAM exhaustion / swapping. | Close unnecessary host apps/tabs before F2, bound JVM `-Xmx` if needed, run strictly **1 inference worker**, and phase service bring-up. |
| **MEDIUM** | **No `.env` internal service tokens & `simulator_service` lacks standalone `.venv`** | Intentional fail-closed posture leaves `SOMNISENSE_INTERNAL_SERVICE_TOKEN` and `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` unset; global `python` is `3.15.2`. | Launch `simulator_service` and `inference_service` exclusively via `inference_service/.venv/Scripts/python.exe` (`Python 3.12.16`) with transient `>= 16`-char loopback tokens per integration session. |
| **LOW** | **3 pre-existing files (`0.023 MB`) & `.staging/` in `app_storage`** | `I:\SOMNISENSE_ADVANCED_DATA\app_storage\sessions` holds 3 files from `2026-12-04`. | Reconcile against PostgreSQL `stream_assets` once DB is started in F2 so synthetic test artifacts remain traceable. |

---

## 13. Recommended F2–F7 Execution Sequence

1. **M1-F2 (Database & Core Backend Bring-Up):** Start Docker Desktop; bring up `somnisense-advanced-postgres` (`127.0.0.1:5434`); verify `somnisense_migrator`/`somnisense_app` roles and Flyway `V1`–`V9` state; build/start Spring Boot on `127.0.0.1:8081` with `--spring.profiles.active=local` and default `SOMNISENSE_INFERENCE_ENABLED=false` / `SOMNISENSE_SIMULATOR_ENABLED=false`; verify `/actuator/health`, `local-dev` token minting, and fail-closed `501` responses.
2. **M1-F3 (Frontend + Gateway Integration):** Start Vite dev (`127.0.0.1:5173`) against live `127.0.0.1:8081`; qualify Overview, Auth/RBAC, Recording creation, WAV/CSV uploads, SHA-256 checksums, finalization, and persistent `app_storage` integrity end-to-end.
3. **M1-F4 (Simulator Live Integration):** Supply ephemeral `SOMNISENSE_SIMULATOR_SERVICE_TOKEN`; start `simulator_service` (`127.0.0.1:8091`) via `inference_service/.venv` (`PYTHONPATH=simulator_service;simulator`); launch backend with `SOMNISENSE_SIMULATOR_ENABLED=true` (`SOMNISENSE_INFERENCE_ENABLED=false`) and qualify M1-D3 live playback, PCM16/SpO2 windowing, and cleanup.
4. **M1-F5 (Quality Audit Live Integration):** Supply ephemeral `SOMNISENSE_INTERNAL_SERVICE_TOKEN`; start 1-worker `inference_service` (`127.0.0.1:8090`); enable `SOMNISENSE_INFERENCE_ENABLED=true` in an isolated test run and verify `/internal/v1/health` bundle commitment + `/quality-check` Phase 6B audit persistence without launching full model inference first.
5. **M1-F6 (Controlled Inference, Events & Timeline Live Qualification):** Trigger explicit inference on a bounded finalized synthetic recording with **1 inference worker** and GPU/RAM monitoring; qualify `QUEUED -> COMPLETED` (and `ABSTAINED_FULL`), `.npz` SHA-256 verification, `/events`, and `/timeline` slicing across frontend UI and PostgreSQL audit logs.
6. **M1-F7 (Final Live Full-Stack Tear-Down & Certification):** Re-verify clean fail-closed shutdown, zero leaked tokens/credentials, and produce final M1-F live qualification report.

---

## 14. Exact Evidence and Commands

- **Git & Root Inspection:** `git branch --show-current` (`main`), `git rev-parse HEAD` (`cbee2b024a48af35e1677abfe6045a4325720cdd`), `git log -n 5 --oneline`, `git status --short`.
- **Toolchain Versions:** `java -version` (`25.0.5.1`), `javac -version` (`25.0.5.1`), `.\mvnw.cmd -version` (`Maven 3.9.16`), `node -v` (`v26.13.1`), `npm -v` (`11.20.0`), `python --version` (`3.15.2`), `.venv\Scripts\python.exe --version` (`3.12.16`), `uv --version` (`0.13.9`), `Get-Command psql` (`PostgreSQL 19`), `uv pip list` on `.venv` and `inference_service\.venv`.
- **Host Resources, Ports & Docker:** `Get-CimInstance Win32_OperatingSystem` (`TotalRAM_GB: 23.64`, `FreeRAM_GB: 5.59`, `BuildNumber: 26300`), `Get-PSDrive C, I` (`C:` `99.65 GB` free, `I:` `178.16 GB` free), `nvidia-smi` (`621.24`, CUDA `13.5`, RTX 5050 Laptop `739 MiB / 8151 MiB`), `Get-NetTCPConnection -State Listen` (`8080` `httpd.exe` PID `7264`), `Get-CimInstance Win32_Process`, `docker --version` (`29.9.3`), `docker compose version` (`v5.7.1`), `docker info` / `docker ps -a` (confirmed Docker Engine pipe offline).
- **Safe Configuration & Hash Verification:** Inspected `docker-compose.yml`, `.env.example`, `.gitignore`, key-names-only + boolean flags in `.env`, `backend/pom.xml`, `application.yml`, `application-local.yml`, `V1`–`V9` Flyway SQL headers, `infra/postgres/init/01_init_roles.sh`, `inference_service/` & `simulator_service/` configs/entrypoints, `bundle_manifest.json`, `Get-FileHash` on all 28 bundle files, `verify_runtime_bundle(Path(r'I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles'), 'P6B_Hardened6B_DualPath_PlattCal_v1')`, and fold calibrator commitment SHA-256 check.

---

## 15. Preservation Verification

- **Strict Read-Only Execution Confirmed:** Zero services (`docker compose`, PostgreSQL, Spring Boot, Uvicorn, Vite) were started or stopped; zero Flyway migrations were executed; zero environment variables or `.env` files were modified; zero PyTorch weights or inference/retraining scripts were loaded or executed; zero files or Docker volumes were created/deleted (apart from this required audit report); `F:` drive was never accessed; zero Git commits or pushes were made; and `SOMNISENSE_INFERENCE_ENABLED` / `SOMNISENSE_SIMULATOR_ENABLED` remain fail-closed at `false`.
