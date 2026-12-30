# SOMNISENSE ADVANCED — Consolidated Pre-UAT Implementation & Remediation Report

**Date:** 2026-12-26  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch / Base HEAD:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792`  
**Scope:** Consolidated Pre-UAT engineering, runtime hardening, runbook reconciliation, synthetic end-to-end verification, and independent review (no P8, no commits/pushes, no `V1`–`V25` schema edits, no `SOMNISENSE Basic` changes).

> [!IMPORTANT]
> **Classification Boundary**
> - **Pre-UAT Technical Readiness (Synthetic Personal Windows 11 UAT):** **READY / PASS** (with documented non-blocking conditions below).
> - **Real Research-Dataset Inference / UAT (`APSAA v2.0`, `ScienceDB 19070`):** **NOT PERFORMED / GATED** pending external license verification and alignment.
> - **Non-Clinical Research Qualification:** Carried forward from P6B/Release 1 technical verification only.
> - **Clinical Validation:** **NOT performed.**
> - **Regulatory Readiness / Approval:** **NOT established.**

---

## 1. Executive Summary & Final Decision

All 13 consolidated Pre-UAT findings from Codex's read-only audit (`UAT-01` through `AUTH-01`) have been addressed across the six local runtime scripts (`scripts/runtime/*`) and five reconciled runbooks (`docs/`). Every finding discovered during live execution (Windows HotSpot `CTRL_BREAK_EVENT` thread-dump behavior, `check-storage-integrity.ps1` column-name and PS 5.1 JSON-array unrolling bugs, and E2E enum mismatch) and during independent review (4 Medium Security / 4 Major Code Review findings) was patched and re-verified.

- **Synthetic Personal Windows 11 UAT Verdict:** **`GO FOR PERSONAL SYNTHETIC UAT (WITH CONDITIONS)`**
- **Real Research-Dataset UAT Verdict:** **`NO-GO / GATED`** (`APSAA.zip/README.txt` lacks an explicit data license string; `ScienceDB 19070` remains unaligned `0/50` and carries a `CC BY-NC-ND 4.0` vs paper `CC BY 4.0` mismatch).
- **Security Auditor (Iteration 2):** **`PASS`** (`0` Critical, `0` High, `0` Medium open; `1` accepted Low tradeoff `L-2`).
- **Independent Code Reviewer (Iteration 2):** **`APPROVE WITH NOTES`** (`0` Blockers, `0` Majors open; `4` non-blocking notes).

---

## 2. Consolidated Findings Register & Disposition

| ID | Severity | Disposition | Key Evidence / Implementation |
|---|---|---|---|
| `UAT-01` | High | **CLOSED (Synthetic)** | Live persistent UAT E2E (`10/10` passed) + restart persistence (`1/1` passed): patient `ADV_APSAA_9901` → session → WAV + 1 Hz SpO2 CSV upload → readiness/finalize → QC (`100%`/`100%`) → real RTX 5050 P6B GPU inference (`COMPLETED`) → provenance (`STUDY_ASSET_VERSIONS`) → Doctor draft/approve/release → patient released-only `%PDF-` (`2,763` B) → role/tenant boundary denials. |
| `OPS-01` | High | **CLOSED** | `RuntimeCommon.psm1` launches services in isolated hidden consoles (`CREATE_NEW_CONSOLE` + `SW_HIDE`) and sends `CTRL_C_EVENT` via a disposable helper targeting only the re-verified child PID. `stop-local.ps1` stops `frontend → backend → (optional simulator) → inference → *-launcher → DB`, aborting DB stop and secret cleanup on any failure (`STOP_ABORTED_PROCESS_ALIVE` verified live!). Final graceful stop exited `0` (`GRACEFUL` for `frontend`, `backend`, `inference`) on both `uat` and `smoke`. |
| `OPS-02` | High | **CLOSED** | Separated persistent `uat` (`somnisense-uat-pg19`, `somnisense_uat_pgdata`, `127.0.0.1:5440`, `data\uat_runtime\app_storage\`) and disposable `smoke` (`somnisense-smoke-pg19-<runId>`, dynamic port, `data\smoke_runtime\runs\<runId>\app_storage\`). Ordinary `stop-local.ps1 -Mode uat` runs `docker stop` only; `reset-uat.ps1` requires `-ConfirmReset YES_DELETE_PERSISTENT_UAT_DATA`, checks running container/ports/marker, and checks Docker exit codes. |
| `DATA-01` | High | **OPEN / GATED (External)** | Read-only inspection of `I:\SOMNISENSE_ADVANCED_DATA\APSAA.zip` confirmed only `README.txt` (ethics approval from Provincial Research Ethics Committee of Jaén, Spain + written consent for 32 subjects, Sep 2021–Apr 2022), **no explicit license string**. `DATASET_ACCESS_AND_PROVENANCE_REGISTER.md` updated to `LICENSE_UNVERIFIED_IN_ARCHIVE`. `ScienceDB 19070` remains blocked for supervised multimodal runs (`0/50` verified alignment; `CC BY-NC-ND 4.0` vs `CC BY 4.0` mismatch). Zero real research-dataset inference executed. |
| `DOC-01` | High | **CLOSED** | Removed `docker compose up -d postgres` (`:5434`) startup instructions from ordinary Keycloak UAT in `KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`, and explicitly added `-DbContainer "somnisense-uat-pg19" -DbName "somnisense_uat_db"` to the `Invoke-FirstSystemAdminBootstrap.ps1` command so it cannot silently default to protected `:5434`. |
| `GIT-01` | High | **CLOSED** | `git status --porcelain=v1` exits `0` cleanly under `LORD` without global `safe.directory` or ownership bypass. Preservation archives (`P1.0A_20261223_214405`, `_quarantine_P1.0C_20261223_220503`), `V1`–`V25` hashes (`25/25`, `0` mismatches), and original branch `p2/p2-final-closure-readiness` (`20f4fdb8`) are preserved. |
| `SEC-01` | Medium | **CLOSED** | `Write-ProtectedSecretFile` creates empty file first, applies protected DACL (`currentUser + S-1-5-18`), verifies both SIDs present (`Test-ProtectedSecretFileAcl`), and only then writes secret bytes. `Clear-SensitiveRuntimeEnv` clears OIDC client secret/vars and DB vars before every non-backend spawn (`Restore-CallerOidcEnv` in `finally`). All 4 secret/credential files in `data\uat_runtime\state\` passed ACL verification. |
| `SEC-02` | Medium | **CLOSED** | `start-local.ps1` defaults to `-AuthMode local-dev` (`SOMNISENSE_OIDC_ENABLED=false`, loopback role-minting banner explicitly labeled NOT Keycloak OIDC) and strictly separates `-AuthMode oidc` (Keycloak `26.8.2` BFF PKCE `S256`). |
| `PATH-01` | Medium | **CLOSED** | `Resolve-ApprovedLocalPath` enforces approved `C:` roots (`<repo>\data`, `C:\SOMNISENSE_ADVANCED_DATA`), rejects `F:`, non-`C:`, UNC, `..`, NTFS ADS `:`, and reparse points/symlinks/junctions (`6/6` negative tests rejected). |
| `DOC-02` | Medium | **CLOSED** | Reconciled `LOCAL_RUNTIME_QUICKSTART.md`, `LOCAL_OPERATIONS_RUNBOOK.md`, `KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`, `DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`, and `DATASET_ACCESS_AND_PROVENANCE_REGISTER.md` to current `SomniSense_Minor` paths, `V1`–`V25`, `29/29 FORCE RLS`, `:5440` UAT vs dynamic smoke, `256m` container cap, and `data/uat_runtime/app_storage`. |
| `MODEL-01` | Medium | **CLOSED** | `start-local.ps1 -SkipBundleHashes` hard-fails (`MODEL_INTEGRITY_BYPASS_FORBIDDEN`). `Test-ModelBundleIntegrity` enforces `byte_size`, SHA-256, duplicate/pickle rejection, recomputed canonical `bundle_sha256`, and required 4-fold `calibrator_sha256` matching `V6`. |
| `STORAGE-01` | High | **CLOSED** | Separate persistent vs disposable storage with `.somnisense-storage-owner.json` binding (corrupt marker fails closed). Read-only `check-storage-integrity.ps1` uses `json_agg` + `-v ON_ERROR_STOP=1`, validates DB `storage_uri` traversal/containment/reparse safety, checks `stream_assets`, `study_asset_versions`, `prediction_runs`, and `clinical_reports` (both clinician and patient PDFs), supports `-FailOnOrphans`, and passed live `10/10` matched (`0` unverified, `0` missing, `0` mismatch, `0` orphans). |
| `AUTH-01` | High | **CLOSED** | Ordinary UAT and Keycloak runbooks strictly target `somnisense-uat-pg19` (`:5440`) or disposable `-Mode smoke` (`V1`–`V25`); protected ports `5434`, `5435`, and `8088` are hard-blocked in `Test-ProtectedPort`. Protected Docker containers verified untouched. |

---

## 3. Files Modified in This Consolidated Pass

### Runtime Scripts (`scripts/runtime/`)
- [`scripts/runtime/RuntimeCommon.psm1`](../../../scripts/runtime/RuntimeCommon.psm1) — `Win32Proc.StartIsolated` (`CREATE_NEW_CONSOLE` + `SW_HIDE`), `Send-IsolatedCtrlBreak` (disposable helper, `CTRL_C_EVENT`, `8000ms` timeout, verified child PID only), `Resolve-ApprovedLocalPath` (ADS `:` check), `Write-ProtectedSecretFile` (ACL-before-write), `Test-ProtectedSecretFileAcl` (dual-SID check), `Test-StorageOwnershipMarker` (corrupt JSON fail-closed), `Test-ModelBundleIntegrity` (`byte_size`, duplicate/pickle rejection, canonical `bundle_sha256`, 4-fold `calibrator_sha256` fail-closed), `Test-OwnedProcessMatch` (exact basename match).
- [`scripts/runtime/start-local.ps1`](../../../scripts/runtime/start-local.ps1) — `-Mode uat | smoke`, `-AuthMode local-dev | oidc`, `-EnableSimulator` default `$false`, `-SkipBundleHashes` rejection, `Clear-SensitiveRuntimeEnv` (clears OIDC & DB vars before non-backend spawns; `Restore-CallerOidcEnv` in `finally`), `somnisense.runtime.mode=uat` reuse check, null-safe `git rev-parse`, `try/finally` around `SOMNISENSE_MIGRATOR_PASSWORD`, explicit `$rlsExit` check, isolated process-group launches.
- [`scripts/runtime/stop-local.ps1`](../../../scripts/runtime/stop-local.ps1) — Strict `$liveMode -ne "uat"` check, `$LASTEXITCODE` checks on every `docker stop` / `docker rm -f -v` prior to secret/state cleanup, abort-on-failure preserving DB/state/secrets.
- [`scripts/runtime/status-local.ps1`](../../../scripts/runtime/status-local.ps1) — Null-safe `$state.container` and `$summary.commit`, reports `mode`, `dbLifecycle`, `authMode`, `secretAclOk`, `FORCE RLS`, `simulator`, `storageRoot`, owned PIDs.
- [`scripts/runtime/check-storage-integrity.ps1`](../../../scripts/runtime/check-storage-integrity.ps1) — Fixed `pdf_sha256` + added `patient_pdf_storage_uri`/`patient_pdf_sha256`, `-v ON_ERROR_STOP=1`, PostgreSQL `json_agg` output with PS 5.1 array unrolling, safe `ErrorActionPreference` around stderr, URI traversal/containment/reparse checks, owner-marker validation, `dbRowCount`/`dbReferencedCount`/`unverifiedCount`, malformed SHA-256 fail-closed, `-FailOnOrphans`.
- [`scripts/runtime/reset-uat.ps1`](../../../scripts/runtime/reset-uat.ps1) — Checks running container and active ports (`5173/8081/8090/8091`), verifies `$LASTEXITCODE` after `docker rm -f` / `docker volume rm`, validates `Test-StorageOwnershipMarker` before deleting `app_storage`.

### Reconciled Documentation (`docs/`)
- [`docs/deployment/LOCAL_RUNTIME_QUICKSTART.md`](../../deployment/LOCAL_RUNTIME_QUICKSTART.md)
- [`docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md`](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md)
- [`docs/engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md)
- [`docs/engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`](../../engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md)
- [`docs/research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md`](../../research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md)
- [`docs/README.md`](../../README.md) (`engineering/verification/` count updated `12` → `13`).

*Zero Java (`backend/`), Python (`inference_service/`), React (`frontend/`), or Flyway (`V1`–`V25`) source files were modified in this pass.*

---

## 4. Dual Database & Storage Lifecycle Architecture

| Mode | Container | Volume | Bind Address | Storage Root | Ordinary `stop-local.ps1` |
|---|---|---|---|---|---|
| **`uat`** (default) | `somnisense-uat-pg19` | `somnisense_uat_pgdata` | `127.0.0.1:5440` | `data\uat_runtime\app_storage\` | `docker stop -t 15` only — **preserves volume, files, DB creds, logs** |
| **`smoke`** (disposable) | `somnisense-smoke-pg19-<runId>` | Ephemeral | `127.0.0.1:<dynamic>` | `data\smoke_runtime\runs\<runId>\app_storage\` | `docker rm -f -v` on verified owned container (preserves container on `-ForceEmergency`, preserves logs) |

- Both modes apply `V1`–`V25` (`25/25`) using `somnisense_migrator`, verify `29/29` `FORCE RLS` tables and `somnisense_app` `rolsuper=false:rolbypassrls=false`, and bind `.somnisense-storage-owner.json` (`mode`, `dbName`, `containerName`, `volumeName`).
- Protected Docker containers verified untouched at end of pass:
  - `somnisense-advanced-postgres` (`127.0.0.1:5434`, `Up ... (healthy)`, frozen `V12`)
  - `somnisense-stage5-live-postgres` (`127.0.0.1:5435`, `Exited (255) 13 days ago`, isolated `V13`)
  - `somnisense-frontend-1` (`127.0.0.1:8088`, `Up ... (healthy)`, `SOMNISENSE Basic`)
  - `somnisense-keycloak` / `somnisense-keycloak-postgres` (`Exited`, untouched)

---

## 5. Graceful Shutdown & Safe-Abort Evidence (`OPS-01`)

1. **Defect discovered & fixed:** Earlier `task-2979` called `FreeConsole()`/`GenerateConsoleCtrlEvent(CTRL_BREAK_EVENT)` in-process, crashing the caller (`-1073741510`). Switching to `CREATE_NEW_PROCESS_GROUP | CREATE_NO_WINDOW` in `task-3023` stopped the crash, but HotSpot JVM 25 treats `CTRL_BREAK_EVENT` as a thread dump (`backend.stdout.log` emitted `Full thread dump OpenJDK 64-Bit Server VM (25.0.5.1+2-LTS)`), causing `GRACEFUL_TIMEOUT`.
2. **Safe-abort verified live (`task-3023` → `task-3041`):** On `GRACEFUL_TIMEOUT`, `stop-local.ps1` threw `STOP_ABORTED_PROCESS_ALIVE`, leaving:
   - `STATE_PRESERVED_AFTER_ABORT=True`
   - `DB_AFTER_ABORT=somnisense-uat-pg19|Up 9 minutes`
   - `SECRETS_PRESERVED_AFTER_ABORT=4`
3. **Final fix verified live (`task-3041`, `task-3084`):** Launching each service with `CREATE_NEW_CONSOLE` + `SW_HIDE` and delivering `CTRL_C_EVENT` from a disposable helper targeting the re-verified child PID produced clean `GRACEFUL` exits with exit code `0`:
   - `uat` (`task-3084`, run `uat-20261226-121431-591f9d`): `frontend=GRACEFUL`, `backend=GRACEFUL`, `inference=GRACEFUL`, `inference-launcher=ALREADY_STOPPED`, `somnisense-uat-pg19` stopped (`Exited (0)`, volume `somnisense_uat_pgdata` preserved), `STOP_EXIT=0`.
   - `smoke` (`task-3041`, run `smoke-20261226-120810-dad062`, port `32769`): `frontend=GRACEFUL`, `backend=GRACEFUL`, `inference=GRACEFUL`, `inference-launcher=ALREADY_STOPPED`, disposable container removed cleanly, `smokeStop=0`.

---

## 6. Secret ACL & Model Bundle Integrity Evidence (`SEC-01`, `MODEL-01`, `PATH-01`)

- **Windows ACLs (`SEC-01`):** Real NTFS check on `data\uat_runtime\state\`:
  - `uat-db-credentials.json` (`185` B): `aclOk=True`
  - `secrets-uat-20261226-115722-a7d4cb.json` (`157` B, stale aborted run): `aclOk=True`
  - `secrets-uat-20261226-115951-dffc80.json` (`157` B, stale aborted run): `aclOk=True`
  - `secrets-uat-20261226-120144-1170e0.json` (`157` B, stale aborted run): `aclOk=True`
  - Live `Write-ProtectedSecretFile` ACL-before-write + dual-SID (`currentUser` + `S-1-5-18`) self-test: `SEC_01_ACL_AND_DUAL_SID_OK=True`.
- **Approved `C:` paths (`PATH-01`):** `6/6` rejected (`F:\evil`, `I:\SOMNISENSE_ADVANCED_DATA\x`, `\\server\share\x`, `C:\Windows\System32`, `<repo>\data\..\backend`, `<repo>\data\foo:bar`).
- **Model bundle (`MODEL-01`):**
  - Installed path: `data\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` (`28` files, `1,456,198` B; `bundle_manifest.json` SHA-256 `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5`).
  - `Test-ModelBundleIntegrity` (with `byte_size` check, duplicate/pickle rejection, recomputed canonical `bundle_sha256`, and 4-fold `calibrator_sha256` check): `MODEL_01_OK=True`, `ARTIFACTS=27`, `bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, `calibrator_sha256=30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`.
  - `-SkipBundleHashes` rejection: `SKIP_HASHES_REJECTED=True` (`MODEL_INTEGRITY_BYPASS_FORBIDDEN`).

---

## 7. Simulator-Disabled & Synthetic End-to-End Verification (`UAT-01`)

- **Simulator disabled by default:** `SOMNISENSE_SIMULATOR_ENABLED=false`; port `8091` not started; `simulator_service\.venv` not required. Calling `POST /api/v1/sessions/{id}/simulator/playbacks` on the v2-only session returned `400 NO_SENSOR_ASSETS` (non-blocking finding: simulator reads legacy `stream_assets`, while v2 uploads write `study_asset_versions`; `:8091` remains unstarted).
- **Full synthetic UAT E2E (`task-3023`, `PASSED=10 FAILED=0`):**
  1. UI loads at `http://127.0.0.1:5173/` (`title="Choose a portal — SOMNISENSE ADVANCED"`).
  2. Reused synthetic patient `ADV_APSAA_9901` (`c82114be`).
  3. Linked `uat_patient_01` (`4c481108`) & granted consent (`GRANTED`).
  4. Created study session `c53dc2ca` and assigned Doctor `uat_doctor_01`.
  5. Uploaded synthetic WAV (`4 kHz`, `40 s`) + `1 Hz` SpO2 CSV (`uploadedVersions=2`).
  6. Readiness `canSubmit=true`, finalize `200`, simulator `400 (NO_SENSOR_ASSETS)`.
  7. Causal QC `qcId=11fa2008` (`validAudio=100%`, `validSpo2=100%`).
  8. Real P6B RTX 5050 GPU inference: `run=09df7bb4`, `status=COMPLETED`, `model=P6B_Hardened6B_DualPath_PlattCal_v1`, `outputNpzSha256=5b37c2f65798...`, `assetSource=STUDY_ASSET_VERSIONS`, `gates=(1.038744, 1.994381)`.
  9. Doctor review workflow: submit → start review → draft (`aiReviewDisposition=REVIEWED_AGREED`) → approve → release (`reportId=c42aaa89`, `status=RELEASED`).
  10. Patient released-only access & RBAC boundaries: `patientReports=1`, `%PDF-(2763B)`, legacy summary `403`, patient→admin `403`, patient→clinical queue `403`, admin→clinical queue `403`, other staff→run `403`.
- **Restart persistence (`task-3041` & `task-3084`, both `PASSED=1 FAILED=0`):** After full stop and restart reusing `somnisense-uat-pg19`, `patient=200`, `run=COMPLETED`, `prov=STUDY_ASSET_VERSIONS`, `wf=RELEASED`, `pdf=%PDF-(2763B)`.
- **Storage integrity audit (final hardened `check-storage-integrity.ps1 -Mode uat -FailOnOrphans -Json`):** `ownerMarkerExists=true`, `dbRowCount=10`, `dbReferencedCount=10`, `diskFileCount=10`, `matchedCount=10`, `unverifiedCount=0`, `missingCount=0`, `mismatchCount=0`, `orphanCount=0`, `healthy=true`, `exit=0`. *(Note: an intermediate `task-3084` run caught a PS 5.1 JSON-array unrolling bug that failed closed with `healthy=false, exit=1`; fixed immediately and re-verified `10/10` matched.)*

---

## 8. Research Dataset Authorization Status (`DATA-01`)

- **`APSAA v2.0` (`I:\SOMNISENSE_ADVANCED_DATA\APSAA.zip`):** Read-only zip metadata check found only `README.txt`. Confirmed ethics approval (`Provincial Research Ethics Committee of Jaén, Spain`) and written informed consent from 32 participants (`Sep 2021–Apr 2022`). **No explicit data redistribution/software license string** is present inside `README.txt` → status updated to `LICENSE_UNVERIFIED_IN_ARCHIVE`. Requires Project Lead verification on Zenodo before real research-dataset UAT.
- **`ScienceDB 19070`:** Remains blocked for supervised multimodal runs (`0/50` verified sub-second alignment; `CC BY-NC-ND 4.0` vs paper `CC BY 4.0` mismatch).
- **No real research-dataset inference was performed.**

---

## 9. Independent Review Verdicts (2-Iteration Convergence)

| Reviewer | Iteration 1 | Key Fixes Applied | Iteration 2 Verdict |
|---|---|---|---|
| **Security Auditor** (`security-auditor`) | `PASS WITH CONDITIONS` (`0` C/H, `4` M, `6` L) | `M-1` OIDC/DB env clearing; `M-2` `byte_size` + canonical `bundle_sha256` + 4-fold calibrator fail-closed; `M-3` ACL-before-write + dual-SID check; `M-4` DB `storage_uri` traversal/containment/reparse checks; `L-1`, `L-3`, `L-4`, `L-5`, `L-6`, `I-1`, `I-2`. | **`PASS`** (`0` C/H/M open; `1` accepted Low tradeoff `L-2`: `docker run -e` for standalone loopback DB) |
| **Independent Code Reviewer** (`independent-code-reviewer`) | `REQUEST CHANGES` (`0` Blocker, `4` Major, `6` Minor) | Major 1 OIDC env leak; Major 2 verified child PID for `CTRL_C_EVENT`; Major 3 `$LASTEXITCODE` + strict `uat` label + reset guards; Major 4 explicit `-DbContainer somnisense-uat-pg19 -DbName somnisense_uat_db` in Keycloak runbook; Minor fixes across all 6 scripts & 5 runbooks. | **`APPROVE WITH NOTES`** (`0` Blocker/Major open; `4` non-blocking notes) |

---

## 10. Regression Verification Matrix (Freshly Run vs. Carried Forward)

| Suite / Check | Result | Executed When |
|---|---|---|
| `scripts/runtime/*` syntax parse (6 files) | **`6/6` `SYNTAX_OK`** | **Fresh (this pass)** |
| Runtime guard self-tests (`PATH-01`, `MODEL-01`, `SEC-01`, `OPS-01`, `STORAGE-01`, `-SkipBundleHashes`) | **`PASS` (all 6)** | **Fresh (this pass)** |
| Persistent UAT synthetic E2E (`pre_uat_synthetic_e2e.mjs full`) | **`10/10` passed** | **Fresh (this pass, `task-3023`)** |
| Persistent UAT restart persistence (`verify-restart`) | **`1/1` passed** | **Fresh (this pass, `task-3041` & `task-3084`)** |
| Storage integrity audit (`-FailOnOrphans`) | **`10/10` matched, `0` orphans** | **Fresh (this pass)** |
| Graceful shutdown (`uat` & `smoke`) + safe abort (`OPS-01`) | **`PASS` (exit `0` graceful; abort preserved DB/state/secrets)** | **Fresh (this pass)** |
| Disposable smoke mode (`start → status → stop`) | **`PASS` (`0/0/0`)** | **Fresh (this pass, `task-3041`)** |
| Backend offline unit suites (`25` suites) | `162/162` passed | *Carried forward from Release 1 (0 Java changes since)* |
| Testcontainers PostgreSQL 19 (`22` suites) | `91/91` passed | *Carried forward from Release 1 (0 Java/SQL changes since)* |
| Real-runtime `M1C4` & `M1C5` | `3/3` + `2/2` passed | *Carried forward from Release 1* |
| Keycloak `26.8.2` OIDC BFF Playwright E2E | `17/17` passed | *Carried forward from Release 1* |
| Frontend `typecheck` / `lint` / `Vitest` / `build` | `0` / `0` / `114/114` / `0` | *Carried forward from Release 1 (0 frontend changes since)* |
| Python `inference_service` `pytest` | `33` passed | *Carried forward from Release 1 (0 Python changes since)* |

---

## 11. Git, Migration & Preservation Baseline

- **Branch:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`
- **Original branch preserved:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792`
- **Git counts (before writing this report):** `STAGED=0`, `MOD=85`, `UNTRACKED=250` (`MIG_DIFF=0`; `JAVA_DIFF_NOW=3244` reflects intentionally uncommitted P1–P6+Release 1 Java changes relative to `HEAD`, zero Java changes in this pass).
- **Migrations (`V1`–`V25`):** `25/25` intact, `0` mismatches vs baseline SHA-256 `c190629e65f4638c3215f7387fb64d8c2f8aea97798263782950deea6ad01791`.
- **Preservation archives intact:** `P1.0A_20261223_214405` (`432` files), `_quarantine_P1.0C_20261223_220503` (`252` files).

---

## 12. Remaining Conditions & Known Non-Blocking Notes

1. **External (`DATA-01`):** Obtain explicit `APSAA v2.0` license terms from Zenodo before running real research-dataset inference or sharing outputs. `ScienceDB 19070` remains unaligned (`0/50`).
2. **Accepted Low Tradeoff (`L-2`):** `start-local.ps1` passes Postgres bootstrap passwords via `docker run -e` for standalone loopback containers; switch to mounted `*_FILE` secrets before any shared-host deployment.
3. **Code Reviewer Notes:** `Sort-Object -CaseSensitive` optional for mixed-case manifest paths in `RuntimeCommon.psm1`; first-run UAT mid-Flyway failure requires manual `reset-uat.ps1` before retrying; `prediction_run_asset_inputs` is already constrained via `ON DELETE RESTRICT` FKs; `Restore-CallerOidcEnv` guards audience restoration on `OIDC_ISSUER_URI`.
4. **Stale aborted-run secrets:** Three ACL-protected `secrets-uat-*.json` files remain in `data\uat_runtime\state\` from pre-fix aborted runs (all verified `aclOk=True`; safe to remove manually when idle).
5. **Single-host RAM headroom:** Keep Keycloak `oidc-test` separate from CUDA `:8090` if physical free RAM is under `~3.5 GiB` (observed `~0.8 GiB` free / `15.4 GiB` pagefile free).

---

## 13. Exact Personal Windows 11 UAT Commands

```powershell
# 1. Start persistent UAT (local-dev synthetic auth, simulator disabled, P6B GPU, V1-V25)
.\scripts\runtime\start-local.ps1

# 2. Check live status & secret ACLs
.\scripts\runtime\status-local.ps1

# 3. Verify DB-to-blob storage integrity (read-only)
.\scripts\runtime\check-storage-integrity.ps1 -Mode uat

# 4. Safe graceful stop (preserves DB volume, uploads, reports & credentials)
.\scripts\runtime\stop-local.ps1

# 5. Optional: Keycloak 26.8.2 OIDC BFF UAT (separate session if RAM is tight)
. .\infra\keycloak\bootstrap-oidc-test.ps1
.\scripts\runtime\start-local.ps1 -Mode uat -AuthMode oidc

# 6. Optional: Deliberate reset of persistent UAT ONLY (refuses while running)
.\scripts\runtime\reset-uat.ps1 -ConfirmReset YES_DELETE_PERSISTENT_UAT_DATA
```

---

## 14. Authority & Stop Boundary

No commits, pushes, merges, rebases, remote changes, deployments, `V1`–`V25` edits, `SOMNISENSE Basic` changes, or P8 activities were performed. Final UAT acceptance remains the sole authority of the Project Lead.
