# SOMNISENSE ADVANCED — M5 Stage 5A Infrastructure Bring-Up Report

**Date:** 2026-12-11  
**Milestone:** M5 — Stage 5A (Controlled Infrastructure Bring-Up)  
**Target Topology:** Isolated PostgreSQL 19 (`127.0.0.1:5435`) + Inference (`127.0.0.1:8090`) + Simulator (`127.0.0.1:8091`) + Spring Boot (`127.0.0.1:8081`) + Vite (`127.0.0.1:5173`)  
**Verdict:** **PASS** — All five tiers started in dependency order, passed health and fail-closed security checks, bound strictly to `127.0.0.1`, left canonical PostgreSQL `:5434` untouched (`12|12`), and remain live with healthy memory/VRAM headroom.

---

## 1. Boundary & Constraint Compliance

| Requirement | Observed Status | Evidence |
| :--- | :--- | :--- |
| Isolated PostgreSQL `:5435` used | PASS | Spring Boot logged `Database JDBC URL [jdbc:postgresql://127.0.0.1:5435/somnisense_advanced]`; `somnisense_app` holds 2 active pool connections in `:5435` |
| Canonical PostgreSQL `:5434` untouched | PASS | `somnisense-advanced-postgres` untouched at Flyway `12|12` before and after bring-up |
| `SPRING_FLYWAY_ENABLED=false` | PASS | No Flyway execution in backend startup logs; isolated DB `:5435` remains `13|13` |
| Distinct transient internal tokens | PASS | Parent script generated two distinct 48-char random hex tokens (`SOMNISENSE_INTERNAL_SERVICE_TOKEN` and `SOMNISENSE_SIMULATOR_SERVICE_TOKEN`) strictly in memory; cleared before Vite launch; never printed or persisted |
| Downstream health before Spring flags | PASS | Inference (`:8090`) and Simulator (`:8091`) verified HTTP `200 UP` (and HTTP `401` unauthenticated) prior to setting `SOMNISENSE_INFERENCE_ENABLED=true` and `SOMNISENSE_SIMULATOR_ENABLED=true` |
| Single inference worker (`--workers 1`) | PASS | Process table confirms single Uvicorn server process (`PID 7088`, `--host 127.0.0.1 --port 8090 --workers 1`, parent venv shim `PID 7420`) |
| Single backend JVM (`-Xmx512m`) | PASS | Single JVM (`PID 41028`, `SomnisenseAdvancedApplication`, `local` profile, `285.2 MB` working set) |
| Keycloak kept stopped | PASS | `SOMNISENSE_OIDC_ENABLED=false`; `docker ps` confirms no Keycloak container running |
| Unrelated containers untouched | PASS | Sibling `SomniSense_Team` containers (`somnisense-frontend-1`, `somnisense-backend-1`, `somnisense-postgres-1`, `somnisense-ai-service-1`, `somnisense-simulator-worker-1`) remained `Up 6 hours (healthy)` |
| No source/migration/model/Git changes | PASS | Zero edits to application source, `V1–V13` migrations, frozen M1 runtime bundle, or `.env` |

---

## 2. Tier-by-Tier Bring-Up Verification

### Tier 1 — Isolated PostgreSQL 19 (`127.0.0.1:5435`)

- **Container:** `somnisense-stage5-live-postgres` (`Up 13 minutes (healthy)`, `127.0.0.1:5435->5432/tcp`, host owning PID `31404`).
- **Flyway verification:**
  - `127.0.0.1:5435`: `SELECT COUNT(*), MAX(installed_rank) FROM public.flyway_schema_history WHERE success = true;` -> `13|13`.
  - Canonical `127.0.0.1:5434` (`somnisense-advanced-postgres`): same query -> `12|12`.

### Tier 2 — FastAPI Inference Service (`127.0.0.1:8090`)

- **Launch command:** `inference_service\.venv\Scripts\python.exe -m uvicorn somnisense_inference.main:app --host 127.0.0.1 --port 8090 --workers 1` (WorkingDir: `inference_service/`).
- **PID / Memory:** Wrapper PID `7420` (`5.1 MB`) -> single Uvicorn worker PID `7088` (`643.2 MB`).
- **Fail-closed check:** `GET http://127.0.0.1:8090/internal/v1/health` without token -> HTTP `401` (`INVALID_INTERNAL_TOKEN`).
- **Authenticated health response (`X-Internal-Service-Token`):**

```json
{
  "status": "UP",
  "service": "somnisense-inference-service",
  "milestone_stage": "M1-B2",
  "python_version": "3.12.16",
  "torch_version": "2.11.0+cu128",
  "torch_device": "cuda",
  "allow_pickle": false,
  "inference_enabled": true,
  "research_disclaimer": "NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY",
  "runtime_bundle": {
    "bundle_id": "P6B_Hardened6B_DualPath_PlattCal_v1",
    "bundle_version": "1.0.0",
    "bundle_sha256": "8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358",
    "qualification_status": "M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE",
    "active_for_research": true,
    "runtime_inference_enabled": true,
    "artifact_count": 27,
    "manifest_verified": true,
    "verification_error": null
  }
}
```

### Tier 3 — FastAPI Simulator Service (`127.0.0.1:8091`)

- **Launch command:** `simulator_service\.venv\Scripts\python.exe -m somnisense_sim_service.main` (WorkingDir: `simulator_service/`).
- **PID / Memory:** Wrapper PID `28268` (`5.1 MB`) -> child Uvicorn server PID `36036` (`50.9 MB`).
- **Fail-closed check:** `GET http://127.0.0.1:8091/internal/v1/health` without token -> HTTP `401` (`INVALID_INTERNAL_TOKEN`).
- **Authenticated health response (`X-Internal-Service-Token`):**

```json
{
  "status": "UP",
  "service": "somnisense-simulator-service",
  "milestone_stage": "M1-C3",
  "contract_enforcement": "CONTRACT_A_RETROSPECTIVE",
  "active_playback_slots": 0,
  "max_playback_slots": 32,
  "volatile_registry_notice": "IN_MEMORY_VOLATILE_RESET_ON_RESTART",
  "research_disclaimer": "NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY"
}
```

### Tier 4 — Spring Boot Gateway (`127.0.0.1:8081`)

- **Provisioning gating:** Enabled (`SOMNISENSE_INFERENCE_ENABLED=true`, `SOMNISENSE_SIMULATOR_ENABLED=true`) only after Tier 2 and Tier 3 health probes succeeded.
- **Launch command:** `backend\mvnw.cmd -o spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.jvmArguments=-Xmx512m"` with `SOMNISENSE_DB_PORT=5435`, `SPRING_FLYWAY_ENABLED=false`, `SOMNISENSE_OIDC_ENABLED=false`.
- **PID / Memory:** JVM PID `41028` (`285.2 MB`).
- **Key startup log observations:**
  - `The following 1 profile is active: "local"`
  - `Found 18 JPA repository interfaces.`
  - `Tomcat started on port 8081 (http) with context path '/'`
  - `Database JDBC URL [jdbc:postgresql://127.0.0.1:5435/somnisense_advanced]`, `Database version: 19.0`
  - `Started SomnisenseAdvancedApplication in 4.75 seconds (process running for 4.987)`
- **Database activity (`127.0.0.1:5435`):** `somnisense_app | PostgreSQL JDBC Driver | 2`.
- **Health probes:**
  - `GET http://127.0.0.1:8081/actuator/health` -> HTTP `200`, `{"groups":["liveness","readiness"],"status":"UP"}`
  - `GET http://127.0.0.1:8081/actuator/health/readiness` -> HTTP `200`, `{"status":"UP"}`

### Tier 5 — React + Vite Dev Server (`127.0.0.1:5173`)

- **Environment isolation:** All internal token variables (`SOMNISENSE_INTERNAL_SERVICE_TOKEN`, `SOMNISENSE_SIMULATOR_SERVICE_TOKEN`), enablement flags, `SOMNISENSE_DB_PORT`, and `SPRING_FLYWAY_ENABLED` were cleared from the parent environment before starting Vite.
- **Launch command:** `npm.cmd run dev` (WorkingDir: `frontend/`).
- **PID / Memory:** `node.exe` PID `9860` (`141.5 MB`), `VITE v8.4.1 ready in 233 ms`, `Local: http://127.0.0.1:5173/`.
- **Gateway proxy checks through `127.0.0.1:5173`:**
  - `GET http://127.0.0.1:5173/` -> HTTP `200` (599-byte Vite HTML shell).
  - `GET http://127.0.0.1:5173/actuator/health` -> HTTP `200`, `{"groups":["liveness","readiness"],"status":"UP"}`.
  - `GET http://127.0.0.1:5173/actuator/health/readiness` -> HTTP `200`, `{"status":"UP"}`.
  - `GET http://127.0.0.1:5173/api/v1/patients` (unauthenticated) -> HTTP `401` (fail-closed routing through Vite `/api` proxy to Spring Security).

---

## 3. Port Matrix & Resource Telemetry

### Listening Sockets (`Get-NetTCPConnection -State Listen`)

| Endpoint | Process | Owning PID | Working Set | Role |
| :--- | :--- | ---: | ---: | :--- |
| `127.0.0.1:5435` | `com.docker.backend.exe` | 31404 | 170.2 MB | Isolated PostgreSQL 19 V13 container (`somnisense-stage5-live-postgres`) |
| `127.0.0.1:8090` | `python.exe` | 7088 | 643.2 MB | FastAPI Inference (`--workers 1`, CUDA initialized, `P6B_Hardened6B_DualPath_PlattCal_v1`) |
| `127.0.0.1:8091` | `python.exe` | 36036 | 50.9 MB | FastAPI Simulator |
| `127.0.0.1:8081` | `java.exe` | 41028 | 285.2 MB | Spring Boot 4.2.0 (`local`, `-Xmx512m`, connected to `:5435`) |
| `127.0.0.1:5173` | `node.exe` | 9860 | 141.5 MB | Vite 8.4.1 dev server + `/api` & `/actuator/health` proxy |

### Host Memory & GPU Utilization

| Checkpoint | Total Physical RAM | Available Physical RAM | GPU (`nvidia-smi`) |
| :--- | ---: | ---: | :--- |
| Pre-bringup baseline | 24205.1 MB | 4173.9 MB | RTX 5050 Laptop GPU: `739 MiB / 8151 MiB` used (`7172 MiB` free), 7% util |
| After Tier 2 (Inference) | 24205.1 MB | 3933.6 MB | — |
| After Tier 3 (Simulator) | 24205.1 MB | 3901.0 MB | — |
| After Tier 4 (Spring Boot) | 24205.1 MB | 3299.1 MB | — |
| Post-bringup steady state (all 5 tiers) | 24205.1 MB | 3072.2 MB | RTX 5050 Laptop GPU: `739 MiB / 8151 MiB` used (`7172 MiB` free), 8% util |

---

## 4. Operational Notes & Stage 5B Readiness

1. **Live daemon supervision:** The four Stage 5A application services (`8090`, `8091`, `8081`, `5173`) remain live under the background orchestration task `task-11803` (`BRINGUP_STAGE5A_DAEMON=MONITORING`, child logs captured under the session scratch directory) alongside Docker container `somnisense-stage5-live-postgres` on `127.0.0.1:5435`.
2. **Windows startup note encountered during bring-up:** Launching `.cmd` wrappers directly via `Start-Process` avoids Windows `cmd.exe /c` quote-stripping issues on `-Dspring-boot.run.*` properties, and in Windows PowerShell 5.1 Spring Actuator's `application/vnd.spring-boot.actuator.v3+json` response payload is returned as `byte[]` by `Invoke-WebRequest` and must be UTF-8 decoded before `ConvertFrom-Json`.
3. **Ready for Stage 5B:** All 5 tiers are up, verified, isolated from canonical `:5434`, and within workstation RAM/VRAM margins (~3.0 GiB free host RAM, 7.0 GiB free VRAM).
