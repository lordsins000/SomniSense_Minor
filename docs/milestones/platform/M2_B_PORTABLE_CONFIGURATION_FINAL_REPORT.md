# SOMNISENSE ADVANCED — M2-B Portable Storage, Runtime Bundle & Configuration Report

- **Final Acceptance Verdict:** **`PASS`**
- **Milestone:** `M2-B` (Portable Storage, Runtime Bundle & Configuration Remediation)
- **Primary Role:** Principal AI Architect
- **Execution Date:** `2026-12-08`
- **Scope:** Remove hardcoded `I:\SOMNISENSE_ADVANCED_DATA` assumptions across Java and Python configs, standardize `SOMNISENSE_STORAGE_ROOT` and `SOMNISENSE_RUNTIME_BUNDLES_ROOT`, provide `.env.example` portable templates + bundle provisioning documentation, and verify fail-closed portability across all test suites without modifying research data, models, bundles, `SOMNISENSE Basic`, M2-A lockfiles, frontend UI, or Flyway `V1`–`V9`.

---

## 1. Files Modified & Created

### Application Configuration & Code
- [application.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml) — added `somnisense.inference.runtime-bundles-root: ${SOMNISENSE_RUNTIME_BUNDLES_ROOT:/var/lib/somnisense/runtime_bundles}` alongside `${SOMNISENSE_STORAGE_ROOT:/var/lib/somnisense/app_storage}`.
- [application-local.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml) — replaced `I:\SOMNISENSE_ADVANCED_DATA\app_storage` with `${SOMNISENSE_STORAGE_ROOT:./data/app_storage}` and added `somnisense.inference.runtime-bundles-root: ${SOMNISENSE_RUNTIME_BUNDLES_ROOT:./data/runtime_bundles}`.
- [AppProperties.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/config/AppProperties.java) — added `runtimeBundlesRoot` to `InferenceProperties` with backward-compatible 5-arg and 9-arg constructors plus `effectiveRuntimeBundlesRoot()`.
- [LocalFilesystemBlobStorageAdapter.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/storage/LocalFilesystemBlobStorageAdapter.java) — added fail-closed blank-root rejection (`SOMNISENSE_STORAGE_ROOT must not be blank`) before `Path.of(...).toAbsolutePath().normalize()` and `toRealPath()`.
- [inference_service/somnisense_inference/config.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/config.py) — replaced hardcoded `I:\...` defaults with `Path("data/app_storage")` and `Path("data/runtime_bundles")`; `_coerce_path` now strips whitespace, expands `~`, and rejects blank strings.
- [simulator_service/somnisense_sim_service/config.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/config.py) — replaced hardcoded `I:\...` default with `Path("data/app_storage")` and updated `_coerce_path` identically.
- [.env.example](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/.env.example) — updated with portable `./data/*` defaults, Windows forward-slash comments, `SOMNISENSE_RUNTIME_BUNDLES_ROOT`, `SOMNISENSE_ACTIVE_BUNDLE_ID`, and fail-closed `false` flags (zero real credentials).
- `.env` *(git-ignored local file)* — preserved all existing passwords and `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage` untouched; appended `SOMNISENSE_RUNTIME_BUNDLES_ROOT=I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles`.

### Verification Tests & Documentation
- [SecurityConfigFailClosedTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/SecurityConfigFailClosedTest.java) — added `storageAdapterRejectsBlankRootAndResolvesPortableForwardSlashTempDir` (`@TempDir`).
- [test_security_and_bundle.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/tests/test_security_and_bundle.py) — added `test_portable_storage_and_runtime_bundles_defaults_and_blank_rejection`.
- [test_simulator_api.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/tests/test_simulator_api.py) — added `test_portable_storage_root_defaults_and_blank_rejection`.
- [RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md) *(created)* — directory layout, SHA-256 checksums, non-overwriting provisioning, and offline verification instructions.
- [M2_B_PORTABLE_CONFIGURATION_FINAL_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M2_B_PORTABLE_CONFIGURATION_FINAL_REPORT.md) *(this report)*.

---

## 2. Configuration Design & Cross-Service CWD Parity

- **Portable Profile Defaults:** Local defaults (`./data/app_storage`, `./data/runtime_bundles`) and `prod` defaults (`/var/lib/somnisense/app_storage`, `/var/lib/somnisense/runtime_bundles`) carry zero workstation drive assumptions.
- **Repository-Root Anchoring (Cross-Service Parity Fix):** Initial CWD testing proved that running `inference_service/` vs `simulator_service/` vs `backend/` with relative defaults resolved to `<service_dir>\data\app_storage` unless anchored. Both Python `config.py` modules (`_REPO_ROOT = Path(__file__).resolve().parents[2]`) and `AppProperties.resolvePortablePath(...)` (detecting `backend/` via `pom.xml` + `../inference_service`) now anchor relative paths to the repository root while passing absolute overrides (`I:/...`, `@TempDir`, `tmp_path`) through unchanged.
- **Cross-Service Env Alignment:** Spring Boot (`AppProperties`), `inference_service` (`ServiceSettings`), and `simulator_service` (`SimulatorServiceSettings`) all consume `SOMNISENSE_STORAGE_ROOT`, and both Spring Boot and `inference_service` consume `SOMNISENSE_RUNTIME_BUNDLES_ROOT`.
- **Fail-Closed Path Normalization:** Blank values fail immediately (`IllegalStateException` in Java; Pydantic `ValidationError` in Python), existing traversal/symlink/junction checks (`LocalFilesystemBlobStorageAdapter`, `resolve_contained_path`, `validate_safe_source_path`) remain intact, and missing runtime bundles degrade `/internal/v1/health` to `status="DEGRADED"` (`inference_enabled=false`).

---

## 3. Environment-Variable Inventory

| Variable | Template Default (`.env.example`) | Workstation `.env` State | Consumed By |
|---|---|---|---|
| `SOMNISENSE_STORAGE_ROOT` | `./data/app_storage` | `I:/SOMNISENSE_ADVANCED_DATA/app_storage` | Backend, Inference, Simulator |
| `SOMNISENSE_RUNTIME_BUNDLES_ROOT` | `./data/runtime_bundles` | `I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles` | Backend (`AppProperties`), Inference |
| `SOMNISENSE_ACTIVE_BUNDLE_ID` | `P6B_Hardened6B_DualPath_PlattCal_v1` | Unset (defaults in `ServiceSettings`) | Inference |
| `SOMNISENSE_INFERENCE_ENABLED` | `false` | Unset (fail-closed `false`) | Backend |
| `SOMNISENSE_SIMULATOR_ENABLED` | `false` | Unset (fail-closed `false`) | Backend |
| `SOMNISENSE_INTERNAL_SERVICE_TOKEN` | Commented placeholder | Unset (transient per-run) | Backend, Inference |
| `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` | Commented placeholder | Unset (transient per-run) | Backend, Simulator |

---

## 4. Storage & Bundle Portability Verification (Cross-Service CWD Parity)

- **Hardcoded Path Scan:** `Select-String` across `application.yml`, `application-local.yml`, `inference_service/somnisense_inference/config.py`, and `simulator_service/somnisense_sim_service/config.py` returned **zero** occurrences of `SOMNISENSE_ADVANCED_DATA` or `I:\`.
- **Observed Cross-Service Relative Default Parity (`ENV` Unset):**
  - `inference_service/` CWD: `storage = C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED\data\app_storage`, `bundles = C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED\data\runtime_bundles`
  - `simulator_service/` CWD: `storage = C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED\data\app_storage`
  - Repo root CWD: identical `...\SOMNISENSE_ADVANCED\data\app_storage` & `...\data\runtime_bundles`
  - Spring Boot (`backend/` CWD, verified in `SecurityConfigFailClosedTest`): `AppProperties.resolvePortablePath("./data/app_storage")` == `<repo_root>\data\app_storage`, `resolvedRuntimeBundlesRoot()` == `<repo_root>\data\runtime_bundles`
- **Explicit Absolute Env Override Parity:** Setting `SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage` and `SOMNISENSE_RUNTIME_BUNDLES_ROOT=I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles` resolved identically to `I:\SOMNISENSE_ADVANCED_DATA\app_storage` and `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles` across all services.
- **Isolated Temp Directory Tests:** Verified Java (`LocalFilesystemBlobStorageAdapter` with `@TempDir` + `../escape` rejection), `inference_service` (`tmp_path` + `monkeypatch.chdir`), and `simulator_service` (`tmp_path` + `monkeypatch.chdir`) independently of `I:`.
- **No Stray Workspace Artifacts:** Confirmed `STRAY_DATA_DIR_ROOT=False` and `STRAY_DATA_DIR_BACKEND=False`.

---

## 5. Bundle Provisioning & Integrity Verification

- Provisioning/verification documented in [RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md) preserving:
  - Bundle: `P6B_Hardened6B_DualPath_PlattCal_v1`
  - Bundle SHA-256: `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
  - Calibrator SHA-256: `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`
- **Live Bundle Check:** `load_verified_bundle_manifest` against `I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles` returned `LIVE_BUNDLE_VERIFIED= True ARTIFACTS= 27 SHA256= 8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`.
- **Missing-Bundle Fail-Closed Check:** Against an empty temp directory, `/internal/v1/health` returned `200`, `status="DEGRADED"`, `inference_enabled=False`, `manifest_verified=False`.

---

## 6. Windows Path Compatibility

- Forward slashes (`I:/...` and `./data/...`) are standardized in `.env.example`, `.env`, and guides to prevent Spring Boot `optional:file:.env[.properties]` backslash-escape stripping while `Path.of(...)` (Java) and `pathlib.Path(...)` (Python) normalize separators natively on both Windows and POSIX.

---

## 7. Regression & Reproducibility Test Results

- **`uv lock --check` (M2-A intact):** Passed across root (`67` packages, `0.95 ms`), `inference_service` (`91` packages, `1 ms`), and `simulator_service` (`32` packages, `1 ms`).
- **Inference Service (`inference_service\.venv\Scripts\python.exe -m pytest -q`):** **`18 passed, 1 warning in 34.56s`** (`1` Starlette `httpx2` warning; zero failures/skips).
- **Simulator Service (`simulator_service\.venv\Scripts\python.exe -m pytest -q`):** **`5 passed, 1 warning in 1.66s`** (`1` Starlette `httpx2` warning; zero failures/skips).
- **Backend (`.\mvnw.cmd test`, Docker Testcontainers PG 19):** **`23 / 23` passed** across `7` test classes in `48.049 s` (`0` failures, `0` skipped).

---

## 8. Database & Data-Preservation Evidence

- PostgreSQL (`somnisense-advanced-postgres`): `sessions = 4`, `assets = 5`, `qc_rows = 3`, `runs = 3`, `events = 0` (unchanged).
- On-disk `I:\SOMNISENSE_ADVANCED_DATA\app_storage`: `APP_STORAGE_FILES=6`, `STAGING=0` (unchanged).

---

## 9. Rollback Procedure

1. Restore tracked config/test files via `git checkout -- .env.example backend/src/main/resources/application.yml backend/src/main/resources/application-local.yml backend/src/main/java/com/somnisense/advanced/config/AppProperties.java backend/src/main/java/com/somnisense/advanced/storage/LocalFilesystemBlobStorageAdapter.java backend/src/test/java/com/somnisense/advanced/SecurityConfigFailClosedTest.java inference_service/somnisense_inference/config.py inference_service/tests/test_security_and_bundle.py simulator_service/somnisense_sim_service/config.py simulator_service/tests/test_simulator_api.py`.
2. Remove the appended `SOMNISENSE_RUNTIME_BUNDLES_ROOT=...` line in `.env` if reverting prior `.env` contents.

---

## 10. Remaining Limitations

- `inference_service/scripts/build_runtime_bundle.py` preserves `I:\SOMNISENSE_ADVANCED_DATA\` CLI defaults (non-runtime tooling script, editable via function kwargs when building from research outputs on a new workstation).
- Root `README.md` multi-service handoff consolidation remains scheduled for its own documentation/handoff milestone (`M2-C` / `M2-D` out of scope here).

---

## 11. Final Acceptance Verdict

**Verdict: `PASS`** — Zero hardcoded `I:` drive dependencies remain in application runtime configs, `SOMNISENSE_STORAGE_ROOT` and `SOMNISENSE_RUNTIME_BUNDLES_ROOT` resolve consistently across Java and Python with fail-closed blank/missing-bundle handling, the 27-artifact P6B bundle and M2-A lockfiles pass intact, and all `46` updated backend/inference/simulator tests (`23` + `18` + `5`) pass with existing `I:` data and database rows preserved.
