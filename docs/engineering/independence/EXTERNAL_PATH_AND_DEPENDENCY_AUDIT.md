# External Path and Dependency Audit

**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Inventory Data:** [`path_dependency_inventory.json`](./path_dependency_inventory.json)  
**Scanner Verification:** Cleaned regex requiring non-identifier prefix before drive letters (eliminating prior `URI:/`, `found:\n`, and `file:///` false positives).

---

## 1. Pre-Remediation Scan Summary

| Scope | Hits | Files | Notes |
|---|---|---|---|
| **Non-documentation source, scripts, configs, tests** | `22` | `11` | Breakdown in Section 2 |
| **Historical documentation (`docs/`, `AUDIT_REPORT.md`, `_project_spec/`, `README.md`, `AGENTS.md`, `.gitignore`)** | `801` | `172` | Historical provenance preserved intact (not rewritten) |
| **Recursive symlinks / NTFS junctions / reparse points** | `0` | `0` | Excluding vendor caches (`.git`, `node_modules`, `.venv`, `venv`, `target`) |

---

## 2. Classification of All 22 Non-Documentation Hits

| Path & Line(s) | Pre-Remediation Match | Classification | Remediation Applied |
|---|---|---|---|
| `inference_service/scripts/build_runtime_bundle.py:3,4,34,35,36` | `I:\SOMNISENSE_ADVANCED_DATA\{experiment_outputs,manifests,runtime_bundles}` | **Active build-tool dependency** | **FIXED:** Refactored to `somnisense_advanced.paths` (`data/research_artifacts/...` -> `data/runtime_bundles/`) + `argparse` + `--dry-run`. Verified reproducing exact `bundle_sha256`. |
| `scripts/runtime/RuntimeCommon.psm1:299` | `"C:\SOMNISENSE_ADVANCED_DATA"` in `$approvedRoots` | **Optional legacy allowed root** | **FIXED:** Removed from `$approvedRoots`; strictly enforces `<repo>\data` containment (verified `LEGACY_C_EXT_ROOT_REJECTED=True`). |
| `tests/runtime/RuntimeScripts.Tests.ps1:60,61` | `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles` (+ stale `-SkipArtifactHashes`) | **Optional test path** | **FIXED:** Updated to verify `<repo>\data\runtime_bundles` with full SHA-256 + calibrator commitment verification. |
| `.env.example:29,30` | Commented `# SOMNISENSE_STORAGE_ROOT=I:/...` | **Comment example** | **UPDATED:** Replaced with project-root-relative `./data/...` examples (`SOMNISENSE_DATASETS_ROOT`, `SOMNISENSE_RESEARCH_ARTIFACTS_ROOT`, `SOMNISENSE_STORAGE_ROOT`, `SOMNISENSE_RUNTIME_BUNDLES_ROOT`). |
| `backend/src/test/.../SecurityConfigFailClosedTest.java:153,154` | `I:\...`, `F:\...` | **Negative security test assertion** | Retained intentionally (verifies rejection). |
| `inference_service/tests/test_security_and_bundle.py:164,165,238,239` | `I:\...`, `F:\...`, `SOMNISENSE_ADVANCED_DATA` | **Negative security test assertion** | Retained intentionally (verifies rejection). |
| `frontend/src/test/governanceWorkflow.test.tsx:171` | `SOMNISENSE_ADVANCED_DATA` | **Negative UI leak assertion** | Retained intentionally. |
| `simulator_service/tests/test_simulator_api.py:525` | `SOMNISENSE_ADVANCED_DATA` | **Negative default-path assertion** | Retained intentionally. |
| `tests/runtime/RuntimeScripts.Tests.ps1:21,26` | `F:\bad_runtime`, `F:\bad_bundles` | **Negative path test assertion** | Retained intentionally. |
| `r7_cycle1_status.json:4`, `r7_cycle2_status.json:4` | `SOMNISENSE_ADVANCED_R7_WT` | **Historical root evidence JSON** | Preserved untouched as historical artifacts. |

*Additional audit notes (outside regex hit count):*
- `src/somnisense_advanced/data/readers/apsaa.py:3` docstring updated from `I:\SOMNISENSE_ADVANCED_DATA\APSAA.zip` to `<SOMNISENSE_DATASETS_ROOT>/APSAA.zip`.
- `.github/modernize/.runtime/agent-hooks/telemetrySender.path:1` contains a VS Code Java extension path (`c:\Users\LORD\.vscode\...`); IDE metadata only, unrelated to SomniSense runtime.
- `docker-compose.yml` and `simulator/**` had **0** external path hits.

---

## 3. Post-Remediation Verification

`scripts\runtime\check-project-independence.ps1` passed **6/6** checks:
- `active_code_external_paths`: **0** active `I:/F:/external-data` references
- `no_reparse_points`: **0** symlinks/junctions
- `local_p6b_bundle`: `P6B_Hardened6B_DualPath_PlattCal_v1 v1.0.0` (`27` artifacts, SHA-256 & calibrator verified)
- `python_paths_contained`: all `5` roots resolve inside canonical project root
- `no_private_maps_in_data`: **0** `*PRIVATE*` files under `data/`
- `no_pickle_artifacts`: **0** `.pkl`/`.pickle`/`.joblib`/`.dill` files in provisioned data dirs
