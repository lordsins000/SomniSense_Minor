# Development Setup Guide

This guide is the current consolidated setup entry point for **`SomniSense_Minor`** (`SOMNISENSE ADVANCED`). It synthesizes the authoritative `C:`-independent setup (`V1`–`V25`, `./data/` relative roots) and points to detailed existing guides.

> **Non-Clinical Research Prototype:** SOMNISENSE ADVANCED Release 1 is strictly non-clinical academic research software (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`). Do not use real patient data in local testing without proper authorization, and never touch the frozen `SOMNISENSE Basic` installation.

---

## 1. Platform Verification Status

| Platform / Environment | Status | Evidence / Scope |
|---|---|---|
| **Windows 11 (x64) + Docker Desktop** | **Verified locally** | Primary development environment (`V1`–`V25`, `29 FORCE RLS`, persistent `local`/`uat`/`smoke` runtime scripts, CUDA/CPU inference with externally provisioned P6B bundle) |
| **Ubuntu Linux (GitHub Actions)** | **Verified historically (`P2-QF` only)** | Testcontainers `postgres:19.0-alpine3.23` verified the historical `V1`–`V14` / `23 FORCE RLS` baseline — **not** a full `V1`–`V25` run |
| **Linux / macOS local full-stack runtime** | **Unverified** | PowerShell bootstrap/runtime scripts target Windows 11; backend/frontend/Python toolchains are portable in principle, but full local end-to-end startup is not yet verified |

---

## 2. Toolchain Prerequisites

| Tool | Required Version / Constraint | Verified Windows 11 Baseline |
|---|---|---|
| **Java JDK** | Java `25` (`backend/pom.xml` `<java.version>25</java.version>`) | OpenJDK `25.0.5.1` (use included `backend\mvnw.cmd` / `backend/mvnw`) |
| **Python** | `>=3.12,<3.13` (`.python-version` = `3.12`) | `3.12.16` (managed in isolated `.venv`s, not global Python) |
| **`uv`** | Required for reproducible Python env sync | `0.13.9` |
| **Node.js & npm** | `node >= 22.12.0`, `npm >= 11.0.0` (`frontend/package.json`) | Node `v26.13.1`, npm `11.20.0` |
| **Docker Desktop** | Docker Engine + Compose v2 | Docker `29.10.2` (`postgres:19.0-alpine3.23` image) |
| **GPU / CUDA (optional)** | NVIDIA driver supporting CUDA `12.8` | `torch 2.11.0+cu128` on NVIDIA RTX-class GPU; CPU fallback supported |
| **Disk headroom** | `>= 5 GB` free recommended | — |

Run the live prerequisite check from the repository root:

```powershell
.\scripts\bootstrap\check-prerequisites.ps1
```

---

## 3. Clone & External Asset Provisioning (Required for Full Runtime)

The source repository alone does **not** contain all runtime assets (`/data/` is git-ignored). After cloning `https://github.com/lordsins000/SomniSense_Minor.git` (branch `phase1/p1-foundation-remediation`):

1. **Create project-local directories** (non-destructive):
   ```powershell
   .\scripts\bootstrap\setup-project.ps1
   ```
2. **Provision external assets under `<project-root>/data/`** (not committed to Git):
   - **Frozen P6B runtime bundle:** `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/` (28 files: `bundle_manifest.json` + 27 artifacts), distributed separately as a release asset.
   - **`ASSET_MANIFEST_SHA256.json`:** Placed alongside the P6B bundle for per-file SHA-256 and `weights_only=True` verification.
   - **`DATASET_MANIFEST.json` & pilot datasets:** `data/datasets/DATASET_MANIFEST.json` (e.g., `UCDDB` pilot `ODC-By v1.0`, `OSASUD` non-pickle NPZ `CC0`). Never place `*_PRIVATE.json` pseudonym maps, `ScienceDB_19070.zip`, `APSAA.zip`, or `dataset_OSAS.pickle` in the repo.
   - See [`docs/engineering/independence/GITHUB_ARTIFACT_PROVISIONING_GUIDE.md`](../independence/GITHUB_ARTIFACT_PROVISIONING_GUIDE.md) for the full classification matrix.
3. **Verify environment & independence:**
   ```powershell
   .\scripts\bootstrap\verify-dependencies.ps1
   .\scripts\runtime\check-project-independence.ps1
   ```
   > **Fresh-clone note:** `verify-dependencies.ps1` cannot pass on a fresh clone until the external P6B bundle, `ASSET_MANIFEST_SHA256.json`, and `DATASET_MANIFEST.json` assets are provisioned locally.

---

## 4. Component Setup

All runtime defaults use project-root-relative forward-slash paths (`./data/*`) configured via `.env.example` → git-ignored `.env` (keep `SPRING_FLYWAY_ENABLED=false` and `SOMNISENSE_INFERENCE_ENABLED=false` at rest; never commit `.env` or secrets):

### A. Backend (`backend/` — Java 25 / Spring Boot `4.2.0`)

```powershell
cd backend
.\mvnw.cmd test-compile
```
*(Run full Testcontainers suites via `.\mvnw.cmd test` with Docker Desktop running. On JDK 25, standalone Mockito unit tests may require `-DargLine=-javaagent:<m2-repo>/org/mockito/mockito-core/5.24.0/mockito-core-5.24.0.jar`.)*

### B. Frontend (`frontend/` — React `19` / TypeScript / Vite)

```powershell
cd frontend
npm ci
npm run typecheck
npm run lint
npm test
npm run build
```

### C. Inference Service (`inference_service/` + included `src/somnisense_advanced/`)

`src/somnisense_advanced/` is included in this repository—no separate workspace is required:

```powershell
cd inference_service
uv sync --frozen
```
*(Run offline with `uv sync --frozen --offline` when wheels are cached locally. Always start Uvicorn strictly single-worker `--workers 1` with an ephemeral shell `SOMNISENSE_INTERNAL_SERVICE_TOKEN`.)*

### D. Optional Playback Simulator (`simulator/`, `simulator_service/`)

The virtual simulator is **disabled by default and not required for Release 1** recorded-study workflows. Do not install or enable `simulator_service/.venv` unless specifically testing optional playback.

---

## 5. PostgreSQL 19 & Persistent Runtime Modes

Recommended Windows 11 startup scripts manage isolated Docker PostgreSQL 19 (`postgres:19.0-alpine3.23`) volumes, `V1`–`V25` migrations, `29/29 FORCE RLS`, restrictive secret ACLs, and storage ownership binding:

```powershell
# Default persistent UAT (port 127.0.0.1:5440, somnisense_uat_pgdata, data\uat_runtime\app_storage\)
.\scripts\runtime\start-local.ps1

# Isolated opt-in persistent local env (port 127.0.0.1:5442, somnisense_local_pgdata, data\local_runtime\app_storage\)
.\scripts\runtime\start-local.ps1 -Mode local

# Disposable smoke test (dynamic port, ephemeral volume)
.\scripts\runtime\start-local.ps1 -Mode smoke

# Inspect health & safe shutdown (preserves persistent DB volumes and app_storage)
.\scripts\runtime\status-local.ps1 -Mode local
.\scripts\runtime\stop-local.ps1 -Mode local
```

- **Auth modes:** Default `-AuthMode local-dev` provides synthetic loopback dev auth (`/dev-auth/token`) **only**—never confuse it with SSO/production. Use `-AuthMode oidc` after dot-sourcing `infra\keycloak\bootstrap-oidc-test.ps1` for Keycloak `26.8.2` OIDC BFF testing.
- **Protected ports/databases (never modify):** `:5434` (`V12` canonical), `:5435` (`V13` isolated), `:8088` (`SOMNISENSE Basic`).
- **Storage integrity script scope:** `scripts/runtime/check-storage-integrity.ps1` currently supports `uat` and `smoke` modes only (not `local`).

---

## 6. Authoritative Existing Guides

| Topic | Authoritative Guide |
|---|---|
| **C-drive bootstrap & offline sync** | [`docs/engineering/independence/LOCAL_BOOTSTRAP_AND_REPRODUCIBILITY_GUIDE.md`](../independence/LOCAL_BOOTSTRAP_AND_REPRODUCIBILITY_GUIDE.md) |
| **Persistent `local` / `uat` / `smoke` runtime** | [`docs/engineering/independence/PERSISTENT_LOCAL_RUNTIME_GUIDE.md`](../independence/PERSISTENT_LOCAL_RUNTIME_GUIDE.md) |
| **Windows 11 quickstart & error codes** | [`docs/deployment/LOCAL_RUNTIME_QUICKSTART.md`](../../deployment/LOCAL_RUNTIME_QUICKSTART.md) |
| **External model & dataset provisioning** | [`docs/engineering/independence/GITHUB_ARTIFACT_PROVISIONING_GUIDE.md`](../independence/GITHUB_ARTIFACT_PROVISIONING_GUIDE.md) |
| **Database schema (`V1`–`V25`, `FORCE RLS`)** | [`docs/architecture/DATABASE_SCHEMA_REFERENCE.md`](../../architecture/DATABASE_SCHEMA_REFERENCE.md) |
| **Keycloak OIDC BFF setup** | [`docs/engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../KEYCLOAK_LOCAL_OIDC_RUNBOOK.md) |
| **Backup & restore (DB + storage unit)** | [`docs/engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`](../DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md) |
| **Environment & fail-closed security config** | [`docs/engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`](../ENVIRONMENT_AND_SECURITY_CONFIGURATION.md) |
| **Historical toolchain notes** | [`docs/engineering/WINDOWS_11_DEVELOPER_SETUP.md`](../WINDOWS_11_DEVELOPER_SETUP.md) *(contains older `V13` / external-drive examples; prefer the `independence/` guides and `LOCAL_RUNTIME_QUICKSTART.md` above for current `V1`–`V25` setup)* |

---

## 7. Known Setup Limitations

- Full train-from-scratch model reproducibility is not established (missing top-level PyTorch training CLI runners/loops and unlocalized large raw cohorts).
- Historical `2026-12-28` T1 quality-check HTTP `500` root cause remains `INCONCLUSIVE` (sanitized diagnostics now exist in `GlobalExceptionHandler`).
- `scripts/runtime/check-storage-integrity.ps1` supports `uat` and `smoke` modes only (not `local`).
- Project Lead personal UAT remains mandatory before Release 1 approval.
