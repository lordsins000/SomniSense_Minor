# GitHub Artifact Provisioning Guide

**Intended Future Personal Repository:** `lordsins000/SomniSense_Minor` *(HTTP 404 as of 2026-12-29; NOT yet created)*  
**Do NOT Push To:** `lordsins000/somnisense-advanced` (existing `origin`) or any organization/team repository.  
**Git Status Rule:** Zero Git write operations (`add`, `stage`, `commit`, `push`, `remote` changes) were executed in this programme.

---

## 1. Classification Matrix for Future Repository Provisioning

| Asset Category | Local Path | Commit to Git? | Provisioning Method |
|---|---|---|---|
| **Application Source Code** | `backend/`, `frontend/`, `src/`, `inference_service/`, `simulator/`, `simulator_service/` | **Yes** | Standard Git commits |
| **Database Migrations** | `backend/src/main/resources/db/migration/V1`–`V25` | **Yes** *(append-only)* | Standard Git commits |
| **Scripts & Bootstrap** | `scripts/bootstrap/`, `scripts/runtime/` | **Yes** | Standard Git commits |
| **Dependency Lockfiles** | `uv.lock`, `inference_service/uv.lock`, `simulator_service/uv.lock`, `frontend/package-lock.json`, `backend/pom.xml` | **Yes** | Standard Git commits |
| **Documentation & Manifests** | `docs/engineering/independence/`, `README.md`, `AGENTS.md`, `.env.example` | **Yes** *(verify no secrets)* | Standard Git commits |
| **Frozen P6B Runtime Bundle** (`1.46 MB`, 28 files) | `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/` | **No** (`data/` git-ignored) | GitHub Release asset archive + `ASSET_MANIFEST_SHA256.json` checksum verification |
| **Localized Research Artifacts** (`~122 MB`) | `data/research_artifacts/` (`experiment_outputs/` + non-private `manifests/`) | **No** (`data/` git-ignored) | Separate versioned release/object store archive (optional for runtime) |
| **Localized Pilot Datasets** (`~63.5 MB`) | `data/datasets/ucddb_pilot/` (`ODC-By v1.0`), `data/datasets/osasud_processed/` (`CC0`) | **No** (`data/` git-ignored) | Provision externally with license attribution & `DATASET_MANIFEST.json` verification |
| **Private Pseudonym Maps** (`3` files) | `I:\SOMNISENSE_ADVANCED_DATA\manifests\*_PRIVATE.json` | **NEVER** | Excluded even from local `data/`; strictly private offline storage |
| **Large / Restricted Datasets** | `ScienceDB_19070.zip` (`39.60 GB`), `APSAA.zip` (`3.93 GB`, license unverified), `dataset_OSAS.pickle` (`3.28 GB`, pickle) | **NEVER** | Download directly from upstream under original dataset terms |
| **Runtime Databases, Storage, Secrets & Logs** | `data/local_runtime/`, `data/uat_runtime/`, `data/smoke_runtime/`, `.env`, `*.json` creds | **NEVER** | Local-only runtime state (`data/` & `.env` git-ignored) |
| **Preservation Backups & Staging** | `_preservation_backup/`, `_transfer_staging/` | **NEVER** | Local recovery backups only |
| **Virtual Environments / Build Outputs** | `.venv/`, `node_modules/`, `target/` | **NEVER** | Rebuilt offline via `setup-project.ps1` / lockfiles |

---

## 2. Recommended Provisioning Sequence (When Project Lead Authorizes)

1. Confirm personal GitHub repo `lordsins000/SomniSense_Minor` exists and is private/configured as desired.
2. Verify `.gitignore` excludes `data/`, `.env`, `_preservation_backup/`, `_transfer_staging/`, `node_modules/`, `.venv/`, and `target/`.
3. Publish the verified `P6B_Hardened6B_DualPath_PlattCal_v1` bundle (`1,456,198` bytes, `bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`) as a **GitHub Release asset** alongside `ASSET_MANIFEST_SHA256.json`.
4. After cloning on a new machine, extract the bundle into `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/` and verify with:
   ```powershell
   .\scripts\bootstrap\verify-dependencies.ps1
   .\scripts\runtime\check-project-independence.ps1
   ```
5. Never commit `*_PRIVATE.json`, `.env`, credentials, raw patient/dataset files, or pickle archives.
