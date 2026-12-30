# SOMNISENSE ADVANCED — Final Independent Findings Closure Report

**Date:** 2026-12-26  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch / HEAD:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`  
**Scope:** Bounded remediation and verification closing findings from `Codex Final Independent Verification Report` (2026-12-26). Non-clinical research prototype only; synthetic data only.

---

## 1. Findings and Dispositions

| Finding | Disposition | Evidence Summary |
|---|---|---|
| Python CSV parser (`quality_audit.py`) did not reject empty/numeric header names, invalid extra columns, underscore floats, malformed quotes, or SpO₂ outside `[0, 100]` | **CLOSED** | `read_spo2_csv_series` now enforces `csv.reader(fh, strict=True)`, non-empty headers, non-numeric `header[0]`, finite non-underscore float parsing on timestamps/SpO₂/all extra columns (`c >= 2`), missing-token allowlist `{"", "nan", "-", "na", "null", "none"}`, UTF-8 BOM stripping (`utf-8-sig`), and SpO₂ `[0, 100]` rejection (`400 INVALID_CSV_FORMAT`). `build_1hz_causal_spo2_grid` still masks `< 50.0` to `NaN` strictly for model input. |
| Backend finalization (`StreamValidator.java`) did not independently reject SpO₂ `< 0` or `> 100`, and header checks did not unquote cells | **CLOSED** | `validatePhysCsv1Hz` now unquotes header cells (`unquoteCsvCell`) before empty-header and numeric-header checks, and rejects `v < 0.0 || v > 100.0` on SpO₂ (`c == 1`) when `strictFinalizationMode == true`. Stored-only `HR_1HZ_CSV` remains exempt (`strictFinalizationMode == false`). Original uploaded bytes remain untouched. |
| Backend inspector (`RecordingInspectorService.java`) checked numeric header before stripping quotes (`"0","spo2_pct"`) | **CLOSED** | `inspectCsv` now unquotes `cols[0]` before calling `looksNumeric(...)`, aligning with `fileInspector.ts` and `StreamValidator.java`. |
| Frontend inspector (`fileInspector.ts`) contract alignment | **VERIFIED — NO CHANGE NEEDED** | `splitCsvRow` already strips quotes, checks empty/numeric headers, rejects extra non-numeric columns for `SPO2_1HZ_CSV`, enforces `MISSING_TOKENS` (excluding `"n/a"`), relative seconds `<= 172,799 s`, and SpO₂ `[0, 100]`. |
| Disposable smoke storage (`data\smoke_runtime\r\<8hex>`) was never removed on normal shutdown | **CLOSED** | Added `Remove-DisposableSmokeStorage` to `scripts/runtime/RuntimeCommon.psm1` and invoked it from `scripts/runtime/stop-local.ps1` only after clean process exit and confirmed disposable container removal (never in `uat` mode, on failed shutdown, with `-ForceEmergency`, or when `container.dbName` is missing). Also fixed PowerShell 5.1 `$ErrorActionPreference = "Stop"` treating `docker inspect` stderr on already-removed containers as a terminating error. |
| Stale Python stress test (`test_inference_and_stress_matrix.py`) assumed SpO₂ `105.0` was accepted by CSV parser | **CLOSED** | Updated Scenario 11 (`spo2_extreme`) to test `40.0` and `0.0` (accepted by `[0, 100]` CSV contract, masked `< 50.0` in model grid) and added explicit fail-closed assertion that `105.0` returns `400 INVALID_CSV_FORMAT`. |
| `V15`–`V25` migrations are untracked; verify `V1`–`V25` provenance read-only | **AUDITED — PARTIAL PROVENANCE GAP RECORDED** | `V1`–`V14` match Git HEAD (LF-normalized), committed `docs/quality_assurance/` SHA-256 records, and the pre-UAT session snapshot. `V15`–`V25` are untracked, absent from `_preservation_backup/P1.0A_20261223_214405`, and lack individual SHA-256 hashes in repository `docs/`; they match only the session-local pre-UAT snapshot (`pre_uat_migrations_sha256.txt`). See Section 6. |
| Post-patch live GPU smoke verification and cleanup proof | **VERIFIED — PASS** | Run `smoke-20261226-143220-ee7f6d` executed end-to-end on RTX 5050 CUDA (`COMPLETED`), stopped gracefully, removed disposable container and owned `data\smoke_runtime\r\de888966`, and left persistent UAT untouched. See Sections 4–5. |
| Discrepancy between Codex's cited Git counts (`6` modified / `414` untracked) and current workspace | **DOCUMENTED** | Current verified repo state is `0` staged, `112` modified tracked, `328` untracked (after adding this report). See Section 7. |

HR and annotation files remain stored-only modalities and are not wired as P6B model inputs.

---

## 2. Exact Source Changes

| File | Status | Change |
|---|---|---|
| [`backend/src/main/java/com/somnisense/advanced/service/StreamValidator.java`](../../../backend/src/main/java/com/somnisense/advanced/service/StreamValidator.java) | Modified tracked | Unquoted header cells via `unquoteCsvCell` for empty-header and `looksNumeric` checks; added `strictFinalizationMode && c == 1 && (v < 0.0 \|\| v > 100.0)` rejection for `SPO2_1HZ_CSV`. |
| [`backend/src/main/java/com/somnisense/advanced/service/RecordingInspectorService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/RecordingInspectorService.java) | Modified tracked | Unquoted `cols[0]` before `looksNumeric(...)`. |
| [`inference_service/somnisense_inference/quality_audit.py`](../../../inference_service/somnisense_inference/quality_audit.py) | Modified tracked | Added `_looks_numeric_header` and `_parse_finite_csv_float`; enabled `csv.reader(..., strict=True)`; enforced non-empty headers, non-numeric `header[0]`, SpO₂ `[0, 100]`, extra-column (`c >= 2`) finite numeric/missing-token validation, and underscore float rejection. |
| [`scripts/runtime/RuntimeCommon.psm1`](../../../scripts/runtime/RuntimeCommon.psm1) | Modified tracked | Added and exported `Remove-DisposableSmokeStorage` with C: approved-root containment, `uat_runtime`/`app_storage` refusal, direct-child `r\<8hex>` check (`^[0-9a-f]{8}$`), idempotent absence handling, explicit non-following BFS reparse-point scan across the full subtree, mandatory `.somnisense-storage-owner.json` validation (`mode=disposable-smoke`, `dbName`, `containerName`), and post-delete existence verification. |
| [`scripts/runtime/stop-local.ps1`](../../../scripts/runtime/stop-local.ps1) | Modified tracked | Tracked `$smokeContainerRemovedCleanly`; invoked `Remove-DisposableSmokeStorage` only on clean normal `smoke` shutdown with confirmed container removal and non-empty `dbName`; preserved storage with warnings on failed stop, `-ForceEmergency`, or missing ownership metadata; wrapped `docker inspect` with `$ErrorActionPreference = "Continue"` so already-removed containers do not abort PowerShell 5.1. |
| [`backend/src/test/java/com/somnisense/advanced/CsvAndReadinessReconciliationTest.java`](../../../backend/src/test/java/com/somnisense/advanced/CsvAndReadinessReconciliationTest.java) | Untracked (extended) | Added tests for SpO₂ boundaries (`0`, `100`), `< 0` and `> 100` rejection in inspector and `StreamValidator`, empty header `""`, quoted numeric header `"0"`, invalid extra column, all 6 missing tokens + BOM + quoted numerics, and stored-only HR (`145` bpm) unaffected. |
| [`inference_service/tests/test_api_and_quality_audit.py`](../../../inference_service/tests/test_api_and_quality_audit.py) | Modified tracked | Added `test_spo2_csv_contract_and_boundaries` covering BOM, quoted cells, `[0, 100]` acceptance + `< 50` model-grid masking, missing tokens, extra columns, 18 rejection cases (including `-0.1`, `100.1`, empty/blank/numeric/quoted-numeric headers, invalid/inf extra column, `9_7`, `n/a`, tab/semicolon, column mismatch, unclosed quote, neg/dup/`>172799` timestamps, header-only), and `/internal/v1/quality-audit` HTTP `400 INVALID_CSV_FORMAT` checks. |
| [`inference_service/tests/test_inference_and_stress_matrix.py`](../../../inference_service/tests/test_inference_and_stress_matrix.py) | Modified tracked | Updated Scenario 11 `spo2_extreme` to use `40.0` and `0.0` (masked `< 50%`) and added fail-closed `400 INVALID_CSV_FORMAT` assertion for `105.0`. |
| [`docs/engineering/verification/FINAL_INDEPENDENT_FINDINGS_CLOSURE_REPORT.md`](FINAL_INDEPENDENT_FINDINGS_CLOSURE_REPORT.md) | New | This closure report. |
| [`docs/README.md`](../../README.md) | Modified tracked | Indexed this report and updated the active verification report count (`15` → `16`). |

No changes were made to `frontend/src/lib/recordings/fileInspector.ts` (already compliant), so frontend regression suites were not re-run.

---

## 3. Regression-Test Commands and Results

| Suite | Command | Result |
|---|---|---|
| Backend offline Maven (targeted) | `Set-Location backend; .\mvnw.cmd -o "-DargLine=-javaagent:C:/Users/LORD/.m2/repository/org/mockito/mockito-core/5.24.0/mockito-core-5.24.0.jar" "-Dtest=CsvAndReadinessReconciliationTest,P2StudyUploadAndVersioningTest,P3AssetToInferenceBridgeTest,P2QdReadinessAndRecoveryUnitTest" test` | **PASS — 24/24** (`CsvAndReadinessReconciliationTest`: 2, `P2QdReadinessAndRecoveryUnitTest`: 3, `P2StudyUploadAndVersioningTest`: 13, `P3AssetToInferenceBridgeTest`: 6; `BUILD SUCCESS`, 15.552 s). Bytecode freshness verified (`StreamValidator.class` and `RecordingInspectorService.class` >= source timestamps). |
| Python `inference_service` (full pytest) | `inference_service\.venv\Scripts\python.exe -m pytest inference_service\tests -q` | **PASS — 34/34** (1 Starlette `httpx` deprecation warning, 36.81 s). *Note: initial run failed 1/34 (`test_15_scenario_stress_matrix_and_timeline_contract`) because that stale test expected `105.0` to be accepted; updated test to match the authoritative `[0, 100]` contract and re-ran cleanly.* |
| Smoke cleanup safety harness (scratch script) | `powershell.exe -NoProfile -ExecutionPolicy Bypass -File "<scratch>\test_smoke_cleanup.ps1"` | **PASS — 28/28** (`failed=0`). See Section 5. |

No unrelated test suites were modified or expanded.

---

## 4. Post-Patch GPU Smoke Result

Executed strictly **after** all CSV, validator, and cleanup edits were applied, inside a single isolated `run_command` session (`start-local.ps1 -Mode smoke` → `final_closure_uat_e2e.mjs ... smoke` → `stop-local.ps1 -Mode smoke`):

- **Run ID:** `smoke-20261226-143220-ee7f6d`
- **Database:** Disposable PostgreSQL 19 container `somnisense-smoke-pg19-smoke-20261226-143220-ee7f6d` on `127.0.0.1:32776/somnisense_smoke_smoke_20261226_143220_ee7f6d` (`25/25 V1-V25`, `29/29 FORCE RLS`, `NOBYPASSRLS`)
- **Simulator:** `DISABLED`
- **Auth mode:** `local-dev` (loopback synthetic testing; NOT Keycloak OIDC)
- **Model bundle:** `P6B_Hardened6B_DualPath_PlattCal_v1 v1.0.0` (`27` manifest-listed artifacts + `bundle_manifest.json` = `28` files on disk; SHA-256 + calibrator verified)
- **Compute runtime:** `cuda (NVIDIA GeForce RTX 5050 Laptop GPU, torch 2.11.0+cu128)`
- **Storage root:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor\data\smoke_runtime\r\de888966`
- **Result:** `START_EXIT=0`, `[PASS] Smoke-mode P6B GPU inference COMPLETED with short storage root (MAX_PATH fixed!) — runId=75d9d853 model=P6B_Hardened6B_DualPath_PlattCal_v1`, `FINAL_SMOKE_SUMMARY: PASSED=1`, `E2E_EXIT=0`, `STOP_EXIT=0`
- **Graceful teardown:** `frontend` (PID `25376`: `GRACEFUL`), `backend` (PID `37016`: `GRACEFUL`), `inference` (PID `35696`: `GRACEFUL`), `inference-launcher` (PID `3480`: `ALREADY_STOPPED`)
- **Post-stop verification:** `SMOKE_DIR_EXISTS=False`, `SMOKE_CONTAINER=` (removed), ephemeral secrets cleaned, logs retained under `data\smoke_runtime\logs\smoke-20261226-143220-ee7f6d`.
- **Persistent UAT unchanged:** `UAT_CONTAINER=somnisense-uat-pg19|Exited (0) 34 minutes ago`, `UAT_STORAGE_FILES=54` (`53` assets + `.somnisense-storage-owner.json`).

---

## 5. Smoke Cleanup Safety Evidence

1. **Automated harness (`test_smoke_cleanup.ps1`, 28/28 PASS, `failed=0`):**
   - Normal owned cleanup removes exact `r\<8hex>` target only and preserves sibling directory.
   - Repeated cleanup is idempotent (`Removed=false`, `AlreadyAbsent=true`).
   - Rejects wrong `dbName` marker, wrong `containerName` marker, `persistent-uat` mode marker, and unowned directory without `.somnisense-storage-owner.json` (directories preserved in all cases).
   - Refuses `uat_runtime`/`app_storage`, uppercase/invalid leaf (`NOTHEX12`), 7-hex leaf (`1234567`), nested path (`r\a1b2c3d4\nested`), `smoke_runtime` root itself, and paths outside approved C: repo `data\` root.
   - Real NTFS junction (`mklink /J`) placed inside `r\cafebabe\evil_junction` pointing to external sentinel directory: rejected with `SMOKE_CLEANUP_REFUSED`, sentinel file survived intact, and smoke directory was preserved.
   - `stop-local.ps1` preserves smoke storage and `runtime-state.json` on failed shutdown (`STOP_ABORTED_PROCESS_ALIVE` / `OWNERSHIP_MISMATCH`).
   - `stop-local.ps1 -ForceEmergency` warns and preserves smoke storage.
   - `stop-local.ps1` warns and preserves smoke storage when `container.dbName` metadata is missing (caught and fixed a parameter-binding bug during testing).
   - `stop-local.ps1` normal smoke shutdown removes exact owned dir (caught and fixed PowerShell 5.1 `docker inspect` stderr terminating exception during testing); repeated `stop-local.ps1` prints `"nothing to stop"`.
2. **Live smoke run evidence:**
   - First smoke launch (`smoke-20261226-143056-33affe`, whose child services exited when its `run_command` job object ended) was cleaned cleanly by `stop-local.ps1 -Mode smoke`: removed container and `data\smoke_runtime\r\7d24a937` (`SMOKE_DIR_EXISTS=False`).
   - Full single-command smoke E2E (`smoke-20261226-143220-ee7f6d`) exited cleanly and removed both container and `data\smoke_runtime\r\de888966` (`SMOKE_DIR_EXISTS=False`).

Existing C: approved-root restrictions and Windows `MAX_PATH` short-root protections (`data\smoke_runtime\r\<8hex>`) remain intact.

---

## 6. `V1`–`V25` Individual Checksum Comparison and Provenance Status

Read-only comparison performed against:
- **Git HEAD (`0e41300b...`):** LF-normalized blob SHA-256 (`git cat-file -p HEAD:...`).
- **Repository Docs:** SHA-256 hashes recorded in `docs/quality_assurance/P2_QD_IMPLEMENTATION_AND_QUALIFICATION_REPORT.md` / `P2_QE_...` (covers `V1`–`V14`).
- **Preservation Archive (`_preservation_backup/P1.0A_20261223_214405`):** Contains **zero** references or copies of `V15`–`V25`.
- **Session Snapshot (`pre_uat_migrations_sha256.txt`):** Raw byte SHA-256 recorded in this conversation's scratch directory prior to persistent UAT (NOT an independent committed repository manifest).

Note: `V1`–`V14` are checked out with Windows CRLF on disk (`crlf=True`), so raw disk SHA-256 differs from LF blob SHA-256 while LF-normalized content matches Git HEAD and `docs/` **14/14**. `V15`–`V25` have LF line endings (`crlf=False`).

| Migration | Bytes | Raw Disk SHA-256 | Git HEAD (LF) | Repo Docs SHA | Session Pre-UAT | Provenance Status |
|---|---:|---|---|---|---|---|
| `V1__initial_core_schema.sql` | 7953 | `d8578d48c517640393ab5a576f52076cac9b1fa7db3b65602e10a4fec8f9d8a6` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V2__roles_and_seed_models.sql` | 1591 | `6607abb9b9aaa6ec8045d96f1eedf7e7d8d6a497c889cf25ee950a3b01480ae3` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V3__retention_and_timeline_constraints.sql` | 1314 | `77b632a24326a2e9ba955f529ff340352493ebf62f19c7c781830a916611773d` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V4__tighten_app_role_privileges.sql` | 354 | `3aa3411f5a881e384a718cb7448988d95fb9e2074acbfdc83edd560eeab1a8cf` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V5__active_run_unique_index.sql` | 393 | `f6bf3b2c06efc036545c66f007738ee817e85022274b910c097f826e03dc11b5` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V6__register_qualified_p6b_model.sql` | 902 | `66b3d422e2e9dc6067f3bbeaaa543b04f60b25c1588f4b3ee60f6a5771274678` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V7__recording_session_finalization.sql` | 2813 | `7c6ffd243728058b420026e16bc3bd9f6e23d1f35a697771548a00909f164847` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V8__prediction_run_quality_reference.sql` | 1935 | `bc1f70cd1322e8646dcdeff860f296eecdad069ca84e1a04307ae458f0ad6698` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V9__harden_prediction_run_lineage_immutability.sql` | 1426 | `6a52b4949ed2280df308f35c795e19f08fd489b3f5e18fe960ac7235a6cb86ef` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V10__identity_tenant_lifecycle_foundation.sql` | 8269 | `7368b2f52b2f0f0d0f51d57c3a732ab957327badf75612a3f1bbd46175d8069f` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V11__oidc_bff_session_and_authorized_client.sql` | 3450 | `41b43453d947e31d24f07b70b2c18cfc9cf8bb4e4b5463b4b1859e86855bc10e` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V12__rls_context_helpers_and_policies.sql` | 41762 | `058d6ee9f417d1804b10171c482dc0e3e01c2471d9224c73b8fd9036c996f60d` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V13__m5_patient_consent_durable_queue_and_gpu_leases.sql` | 39135 | `390df20806b354a6698a1a0ded2bba422aec1443fce4e3affc8e6b8b94809101` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V14__durable_retry_scheduling.sql` | 16624 | `adff5f503b00993481523c2a9dacb5ac6dbce39eea1b6c50e8f26a75dd2bca48` | MATCH_LF | MATCH_LF | MATCH_RAW | Established (Git + Docs) |
| `V15__p13_identity_rbac_patient_domain.sql` | 9501 | `f01eb1bb8aee2a4c2f27b70b1a952a2c734e4f56357b6430c45111e5d07a0c6b` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V16__p13_closeout_least_privilege_rls.sql` | 9069 | `2e7a8e6295e58de0cf4ad519a9929f104e1eba7773a7928925e8b6f4f1a84121` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V17__p2_study_metadata_versioning_and_upload.sql` | 16922 | `a4cf885d07d2302eb68380ec6ca0f70ce4fe26f8299617604b4810e1b91ab69f` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V18__p2_hardening_triggers_and_constraints.sql` | 6227 | `3d1216e205cf8e45acc1da434a5b84cee581e9f4afed51ba8b462d6a6a2e4060` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V19__p2_closeout_asset_immutability_hardening.sql` | 6285 | `c499dd56d8865d4a51c97666e1c772e4e3af4fb3a2274c187ee471ffcf37989a` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V20__p3_asset_to_inference_bridge_and_provenance.sql` | 12815 | `ac8c53a0d0c8c59c708397a84f651606df9addce16376705ae5d0abb58da8886` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V21__p4_clinical_workflow_reporting_and_notifications.sql` | 34480 | `24225612fca90a0f3e3ac1eb07bcd5315e27f297237eab97afd3ed219d28dc48` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V22__p4_hardening_patient_pdf_and_rls_guards.sql` | 20812 | `d8030faa9bd4c8dd21c9e5ea33abdf5f4fbbd2b89a1102a5f608ec3d7c493c57` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V23__p6_clinical_integrity_and_composite_fk_hardening.sql` | 13594 | `b32a77680d83b9208e7acb64ad99f6e564e159140f35ee6d1baed5a2235da8b2` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V24__p7_release_notification_linked_patient_subject.sql` | 3117 | `e8a6a036b84e02e7fb308627a245b10c2b3d2151305e6508bebe00e4f18265b4` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |
| `V25__p7_release_recipient_least_privilege_hardening.sql` | 5687 | `c2ad9bca09f31f5c6ae0850be06b5e7af003c43878ddf48737a74db5203df5d0` | UNTRACKED | NONE | MATCH_RAW | **Unestablished repo-level history** |

**Mismatches:** `0` against `pre_uat_migrations_sha256.txt`; `0` LF-normalized mismatches for `V1`–`V14` against Git HEAD and `docs/`.  
**Explicit provenance limit:** `V15`–`V25` have no independent committed Git object, archive copy, or `docs/` hash manifest predating the current session snapshot.

---

## 7. Git Preservation Status

- **Branch:** `phase1/p1-foundation-remediation`
- **HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`
- **Staged:** `0`
- **Modified tracked:** `112` (`backend`: `58`, `frontend`: `42`, `docs`: `4`, `inference_service`: `4`, `scripts`: `4`)
- **Untracked:** `328` (after adding this report; `327` prior: `docs`: `249`, `backend`: `46`, `frontend`: `21`, `_project_spec`: `2`, `scripts`: `2`, `.kilo`: `1`, `.vscode`: `1`, `AGENTS.md`: `1`, `AUDIT_REPORT.md`: `1`, `r7_cycle1_evidence.json`: `1`, `r7_cycle1_status.json`: `1`, `r7_cycle2_status.json`: `1`).
- **Count discrepancy note:** Codex cited `6` modified tracked / `414` untracked files; the current disk state observed in this workspace is `112` modified tracked / `328` untracked (reflecting cumulative uncommitted P1–P7/UX/closure work and `.git/info/exclude` / ignore rules).
- **Archives & model files intact:** `_preservation_backup\P1.0A_20261223_214405` (`432` files), `data\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` (`28` files), `_transfer_staging\P6B_Hardened6B_DualPath_PlattCal_v1` (`28` files).

---

## 8. Remaining Limitations and Severity

| Limitation | Severity | Notes |
|---|---|---|
| `V15`–`V25` migrations are untracked with no committed/archived hash baseline predating this session | **Medium** | All 25 apply cleanly and match this session's pre-UAT snapshot; durable provenance requires a future Project Lead-authorized commit or archival manifest. |
| Working tree holds `112` modified tracked and `328` untracked files across P1–P7/UX/closure | **Medium** | Operational risk of accidental drift until formally committed under Project Lead governance. |
| Post-patch smoke E2E used `local-dev` loopback role-minting, not Keycloak OIDC BFF | **Low** | Keycloak OIDC BFF E2E (`17` checks) was validated prior to this bounded CSV/cleanup pass and not re-run here. |
| Frontend Vitest/Playwright suite was not re-run | **Low** | `fileInspector.ts` required zero changes; backend and Python parsers were aligned to the existing frontend contract. |
| `smoke` run logs remain on disk under `data\smoke_runtime\logs\` | **Info** | Intentional for post-mortem inspection; only per-run `data\smoke_runtime\r\<8hex>` blob storage is deleted. |
| Non-clinical research prototype only | **Governance** | No clinical validation or regulatory clearance has been performed or claimed. |

---

## 9. Recommendation on Controlled Synthetic Personal UAT

**YES — conditionally appropriate for controlled, synthetic-only personal Windows 11 UAT** (`start-local.ps1 -Mode uat`), with the following explicit boundaries:
1. All three CSV validation layers (`fileInspector.ts`, `RecordingInspectorService.java`/`StreamValidator.java`, and Python `quality_audit.py`) now enforce one consistent SpO₂ `[0, 100]` / structural contract without mutating uploaded files.
2. Disposable `smoke` cleanup is now verified safe both in unit/junction/failure tests (`28/28`) and live post-patch execution (`de888966` removed, persistent UAT untouched).
3. Post-patch RTX 5050 CUDA P6B inference passed end-to-end (`COMPLETED`, `runId=75d9d853`).
4. **Conditions:** Use synthetic data only; keep `local-dev` auth strictly on loopback for personal testing (use Keycloak OIDC BFF for auth acceptance); do not claim clinical validity or regulatory readiness; treat `V15`–`V25` repository-level provenance as unresolved until formally committed/archived by the Project Lead.

Project Lead retains final acceptance authority.

---

## 10. Explicit Governance Confirmations

- **No Git operations executed:** Zero `reset`, `clean`, `stash`, `force-checkout`, `stage`, `commit`, `push`, `merge`, `rebase`, or Git config changes.
- **No migration modifications:** `V1`–`V25` files were read-only inspected and hashed; zero bytes modified.
- **No `SOMNISENSE Basic` changes:** Workspace remained strictly isolated to `SomniSense_Minor`.
- **No P6B weight or manifest modifications:** Runtime bundle and staging copy remained untouched (`28` files each, SHA-256 + calibrator verified).
- **No P8, deployment, GitHub operations, or simulator development.**
- **No persistent UAT data changes:** `somnisense-uat-pg19` remained `Exited (0)` and `data\uat_runtime\app_storage` remained at `54` files (`53` assets + ownership marker).
- **Synthetic data only.**
