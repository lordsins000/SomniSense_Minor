# Project Directory Independence Report

**Date:** `2026-12-30`  
**Canonical Project Root:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Git Branch / HEAD (read-only, untouched):** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`  
**Final Verdict:** **`C_DRIVE_INDEPENDENT_WITH_RESEARCH_DATA_LIMITATIONS`**

---

## 1. Executive Outcome

The SOMNISENSE ADVANCED **application, P6B runtime bundle, bundle-builder dry run, offline unit/contract suites, local datasets subset (`UCDDB_PILOT` + `OSASUD_PROCESSED_NPZ`), and research manifests/checkpoints** are now self-contained under the canonical `C:` project root with **zero active `I:\` or external-drive runtime dependencies**.

The verdict is classified as **`C_DRIVE_INDEPENDENT_WITH_RESEARCH_DATA_LIMITATIONS`** (rather than full train-from-scratch independence) strictly because:
1. Full raw training archives remain on `I:\` (`ScienceDB_19070.zip` `39.60 GB` exceeds safe `C:` headroom once extracted; `APSAA.zip` `3.93 GB` lacks an explicit license string inside its archive `README.txt`; `dataset_OSAS.pickle` `3.28 GB` is excluded under the zero-pickle policy).
2. Top-level PyTorch training/evaluation CLI scripts and neural training loops (`CausalCNN1D`/`CausalTCN`/`CausalGRU`/`CausalAudioMelCNN1D`) are absent from the repository source tree (only reusable library modules and fusion fit helpers exist).

---

## 2. Deliverables Index (`docs/engineering/independence/`)

| # | Document / Manifest | Purpose |
|---|---|---|
| 1 | [`PROJECT_DIRECTORY_INDEPENDENCE_REPORT.md`](./PROJECT_DIRECTORY_INDEPENDENCE_REPORT.md) | Executive summary, verdict, and index |
| 2 | [`EXTERNAL_PATH_AND_DEPENDENCY_AUDIT.md`](./EXTERNAL_PATH_AND_DEPENDENCY_AUDIT.md) | Full 22 non-doc + 801 doc path scan, false-positive cleanup, remediation status |
| 3 | [`ML_TRAINING_AND_VALIDATION_INVENTORY.md`](./ML_TRAINING_AND_VALIDATION_INVENTORY.md) | Honest ML pipeline completeness audit & `uv.lock` alignment |
| 4 | [`DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md`](./DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md) | Localized vs. excluded cohorts, licenses, and private pseudonym map exclusions |
| 5 | [`P6B_LOCAL_ASSET_VERIFICATION.md`](./P6B_LOCAL_ASSET_VERIFICATION.md) | V6 digest verification, `weights_only=True` safe-load (`13/13`), zero-pickle proof |
| 6 | [`LOCAL_BOOTSTRAP_AND_REPRODUCIBILITY_GUIDE.md`](./LOCAL_BOOTSTRAP_AND_REPRODUCIBILITY_GUIDE.md) | Prerequisites, offline bootstrap, test commands |
| 7 | [`PERSISTENT_LOCAL_RUNTIME_GUIDE.md`](./PERSISTENT_LOCAL_RUNTIME_GUIDE.md) | Isolated `-Mode local` (`:5442`) vs `uat` (`:5440`) vs `smoke`, backup/restore |
| 8 | [`I_TO_C_ASSET_TRANSFER_LOG.md`](./I_TO_C_ASSET_TRANSFER_LOG.md) | `120` copied files (`188,365,449` bytes, `100%` SHA-256 verified), `3` excluded |
| 9 | [`GITHUB_ARTIFACT_PROVISIONING_GUIDE.md`](./GITHUB_ARTIFACT_PROVISIONING_GUIDE.md) | Future `lordsins000/SomniSense_Minor` classification & release-asset plan |
| 10 | [`FINAL_INDEPENDENT_VERIFICATION_REPORT.md`](./FINAL_INDEPENDENT_VERIFICATION_REPORT.md) | Test evidence, smoke runtime output, independent review verdict & fixes |
| — | [`path_dependency_inventory.json`](./path_dependency_inventory.json) | Machine-readable pre-remediation path scan |
| — | [`project_asset_manifest.json`](./project_asset_manifest.json) | Machine-readable localized asset summary |
| — | [`data/datasets/DATASET_MANIFEST.json`](../../../data/datasets/DATASET_MANIFEST.json) | Localized/excluded dataset provenance manifest |
| — | [`data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/ASSET_MANIFEST_SHA256.json`](../../../data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/ASSET_MANIFEST_SHA256.json) | Per-file SHA-256 + `weights_only=True` manifest for all 28 P6B files |

---

## 3. Code & Operational Changes Applied

All 12 pre-existing modified files were backed up with SHA-256 manifest in `_preservation_backup/independence_pre_edit_20261230_081619/` before any edits.

- **New:** `src/somnisense_advanced/paths.py` (centralized project-root-relative paths; rejects `F:`, drive-relative dataset inputs, UNC, and `..`).
- **Modified:** `inference_service/scripts/build_runtime_bundle.py` (removed hardcoded `I:\` defaults, wired `somnisense_advanced.paths`, added `argparse` + `--dry-run` + `bundle_id` validation).
- **Modified:** `src/somnisense_advanced/data/readers/apsaa.py` (docstring line 3 only), `.env.example`, `tests/runtime/RuntimeScripts.Tests.ps1` (uses `<repo>\data\runtime_bundles` with full hash verification).
- **Modified:** `scripts/runtime/{RuntimeCommon.psm1,start-local.ps1,stop-local.ps1,status-local.ps1}` (removed legacy `C:\SOMNISENSE_ADVANCED_DATA`, added isolated opt-in `-Mode local` on `127.0.0.1:5442` / `somnisense-local-pg19` / `somnisense_local_pgdata` / `data\local_runtime\app_storage`, symmetric port guards, `stop-local.ps1` mode-mismatch guard, `local_runtime` smoke-cleanup guard).
- **New Scripts:** `scripts/bootstrap/{check-prerequisites.ps1,setup-project.ps1,verify-dependencies.ps1}`, `scripts/runtime/check-project-independence.ps1`.
- **Minimally Updated Docs:** `README.md`, `docs/README.md`, `docs/deployment/LOCAL_RUNTIME_QUICKSTART.md`, `docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md`.
- **Preserved Untouched:** `V1`–`V25`, P6B/SQE weights & calibration, `I:\` originals, protected containers (`:5434`, `:5435`, `:8088`, `somnisense-uat-pg19`, `somnisense-stage5-live-postgres`, `somnisense-keycloak*`), and Git state (`staged=0`, zero commits/pushes).
