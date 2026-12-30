# Local Bootstrap and Reproducibility Guide

**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Scope:** Reproducible local setup without external project drives (`I:\` not required for application startup, P6B inference, or local tests).

---

## 1. System Prerequisites

System-level runtimes remain installed on the Windows 11 host (verified via `scripts\bootstrap\check-prerequisites.ps1`):

| Prerequisite | Verified Local Version | Required |
|---|---|---|
| **Java JDK** | OpenJDK `25.0.5.1` (`2026-11-17` LTS) | Yes |
| **Maven Wrapper** | `backend\mvnw.cmd` | Yes |
| **Node.js / npm** | `v26.13.1` | Yes |
| **Python** | `3.12.16` (`inference_service\.venv\Scripts\python.exe`) | Yes (`>=3.12,<3.13`) |
| **`uv`** | `0.13.9` | Optional once `.venv` exists |
| **Docker Desktop** | Docker Engine `29.10.2` | Yes (for PostgreSQL 19 modes) |
| **PostgreSQL Image** | `postgres:19.0-alpine3.23` (`40ad7e457013`) | Yes |
| **PyTorch Compute** | `torch 2.11.0+cu128` (`NVIDIA GeForce RTX 5050 Laptop GPU`; CPU fallback supported) | Optional GPU (CPU supported) |
| **Disk Headroom** | `C:` `65.77 GB` free (`>= 5 GB` required) | Yes |

Run the live check anytime:

```powershell
.\scripts\bootstrap\check-prerequisites.ps1
```

---

## 2. Project-Root-Relative Directory Layout

All project-owned runtime and research data reside under `<project_root>/data/` (git-ignored):

| Environment Variable | Default Path (Relative to Project Root) | Purpose |
|---|---|---|
| `SOMNISENSE_PROJECT_ROOT` | Package location (`src/somnisense_advanced/paths.py`) | Canonical workspace root |
| `SOMNISENSE_DATASETS_ROOT` | `data/datasets` | Localized licensed pilot datasets & `DATASET_MANIFEST.json` |
| `SOMNISENSE_RUNTIME_BUNDLES_ROOT` | `data/runtime_bundles` | Verified frozen model bundles (`P6B_Hardened6B_DualPath_PlattCal_v1`) |
| `SOMNISENSE_STORAGE_ROOT` | `data/local_runtime/app_storage` | Application stream/artifact storage (`local` / `uat` / `smoke` separated) |
| `SOMNISENSE_RESEARCH_ARTIFACTS_ROOT` | `data/research_artifacts` | Project-owned `experiment_outputs/` & non-private `manifests/` |

External drive fallbacks (`I:\`, `F:\`) and UNC paths are prohibited by both `src/somnisense_advanced/paths.py` and `scripts/runtime/RuntimeCommon.psm1`.

---

## 3. Non-Destructive Bootstrap Steps

1. **Create standard local directories and inspect `.env` status:**
   ```powershell
   .\scripts\bootstrap\setup-project.ps1
   ```
   Pass `-RunOfflineSync` only if you want to run `uv sync --frozen --offline` inside `inference_service/`.

2. **Fresh-clone offline dependency commands:**
   ```powershell
   # Python inference service (includes editable somnisense-advanced)
   cd inference_service; uv sync --frozen --offline; cd ..

   # React + Vite frontend
   cd frontend; npm ci --offline; cd ..

   # Spring Boot backend
   cd backend; .\mvnw.cmd -o test-compile; cd ..
   ```

3. **Verify lockfiles, virtual environment, imports, and P6B SHA-256 integrity:**
   ```powershell
   .\scripts\bootstrap\verify-dependencies.ps1
   ```

4. **Verify C-drive directory independence:**
   ```powershell
   .\scripts\runtime\check-project-independence.ps1
   ```

---

## 4. Reproducing the Runtime Bundle Checksum Locally (Dry Run)

With `data/research_artifacts/experiment_outputs` and `data/research_artifacts/manifests` localized, you can verify bundle reproducibility without touching the existing verified P6B bundle:

```powershell
.\inference_service\.venv\Scripts\python.exe .\inference_service\scripts\build_runtime_bundle.py --dry-run
```

Verified result: `bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` (`27` artifacts).

---

## 5. Offline Test Suites

```powershell
# Python ML/data/reader tests (64 passed)
.\inference_service\.venv\Scripts\python.exe -m pytest -q tests\data

# Inference service contract & security tests (34 passed)
.\inference_service\.venv\Scripts\python.exe -m pytest -q inference_service\tests

# Backend fail-closed security test (JDK 25 Mockito agent required)
.\backend\mvnw.cmd -o -f backend\pom.xml test "-Dtest=SecurityConfigFailClosedTest" "-DargLine=-javaagent:C:/Users/LORD/.m2/repository/org/mockito/mockito-core/5.24.0/mockito-core-5.24.0.jar"
```

---

## 6. Known Limitations

- Full train-from-scratch cohorts (`ScienceDB_19070.zip`, `APSAA.zip`) and top-level PyTorch training CLI scripts are **not** present in this workspace (see [`ML_TRAINING_AND_VALIDATION_INVENTORY.md`](./ML_TRAINING_AND_VALIDATION_INVENTORY.md) and [`DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md`](./DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md)).
- `Pester 3.4.0` cannot read the console buffer inside non-interactive sandboxes; run `RuntimeCommon` assertions directly when testing headless.
