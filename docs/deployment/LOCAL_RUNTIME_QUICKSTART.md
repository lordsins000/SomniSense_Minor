# SOMNISENSE ADVANCED — Local Runtime Quickstart (Windows 11)

> **Non-Clinical Research Prototype:** SOMNISENSE ADVANCED is a research workstation for retrospective SpO2 and nocturnal acoustic signal quality assessment (`SQE v1.0.1`), causal multimodal fusion (`P6B_Hardened6B_DualPath_PlattCal_v1`), clinician review/reporting, and abstention-aware event analysis. It is **not** clinically validated and **not** intended for clinical diagnosis, screening, or treatment.

---

## 1. Recommended Startup Procedure (Persistent Local UAT)

Open Windows PowerShell 5.1+ in **`C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`**:

```powershell
# Preferred Project Lead command:
# - Persistent PostgreSQL 19 (somnisense-uat-pg19, volume somnisense_uat_pgdata, port 127.0.0.1:5440, V1-V25, 29/29 FORCE RLS)
# - Persistent storage (data\uat_runtime\app_storage\) bound to the UAT DB via .somnisense-storage-owner.json
# - Simulator DISABLED (SOMNISENSE_SIMULATOR_ENABLED=false; port 8091 not started)
# - Full P6B 28-file SHA-256 + calibrator commitment verification (bypass prohibited)
# - Restrictive Windows ACLs on secret files (current user + SYSTEM only)
.\scripts\runtime\start-local.ps1
```

| Command | Purpose |
|---|---|
| `.\scripts\runtime\start-local.ps1` *(default: `-Mode uat -AuthMode local-dev`)* | Start persistent personal UAT environment (data survives stop/restart). |
| `.\scripts\runtime\start-local.ps1 -Mode local` | Start isolated opt-in persistent local environment (`somnisense-local-pg19`, volume `somnisense_local_pgdata`, port `127.0.0.1:5442`, `data\local_runtime\app_storage\`). |
| `.\scripts\runtime\start-local.ps1 -Mode smoke` | Start isolated disposable smoke-test environment (`somnisense-smoke-pg19-*`, dynamic port, isolated `data\smoke_runtime\r\<8hex>\`). |
| `.\scripts\runtime\start-local.ps1 -Mode uat -AuthMode oidc` | Start persistent UAT with **Keycloak `26.8.2` OIDC BFF** (after dot-sourcing `infra\keycloak\bootstrap-oidc-test.ps1`). |
| `.\scripts\runtime\start-local.ps1 -EnableSimulator` | Opt-in simulator `:8091` (requires `simulator_service\.venv`; **not** needed for Release 1 recorded-study workflows). |
| `.\scripts\runtime\status-local.ps1` *(or `-Mode smoke`, `-Json`)* | Inspect live health, DB lifecycle, `FORCE RLS`, secret ACL status, GPU state, simulator state, and owned PIDs. |
| `.\scripts\runtime\stop-local.ps1` *(or `-Mode smoke`)* | **Safe shutdown:** gracefully stops `frontend → backend → (optional simulator) → inference`; **aborts DB stop/cleanup and preserves secrets/state if any owned process fails to exit.** Persistent UAT DB volume and `app_storage` are **always preserved**. |
| `.\scripts\runtime\check-storage-integrity.ps1` | Read-only DB-to-blob orphan & SHA-256 integrity auditor for `uat` and `smoke` modes (zero deletions; does not yet support `local` mode). |
| `.\scripts\runtime\reset-uat.ps1 -ConfirmReset YES_DELETE_PERSISTENT_UAT_DATA` | Deliberate reset of **only** the persistent UAT container, volume, `app_storage`, and UAT DB credentials (refuses while UAT is running). |

---

## 2. Two Clearly Separated Local Modes

| Mode | PostgreSQL 19 Container & Volume | Storage Root (`C:` approved) | Ordinary `stop-local.ps1` Behavior |
|---|---|---|---|
| **`uat` (Default, Preferred)** | `somnisense-uat-pg19` / `somnisense_uat_pgdata` (`127.0.0.1:5440`, configurable via `-UatDbPort`) | `data\uat_runtime\app_storage\` | Stops container (`docker stop`); **preserves DB volume, uploaded files, prediction artifacts, and DB credentials**. |
| **`local` (Opt-in Persistent)** | `somnisense-local-pg19` / `somnisense_local_pgdata` (`127.0.0.1:5442`, configurable via `-LocalDbPort`) | `data\local_runtime\app_storage\` | Stops container (`docker stop`); **preserves DB volume, uploaded files, prediction artifacts, and DB credentials**. |
| **`smoke` (Disposable)** | `somnisense-smoke-pg19-<runId>` / ephemeral (`127.0.0.1:<dynamic>`) | `data\smoke_runtime\r\<8hex>\` | Removes **only** the verified owned disposable container and smoke storage dir (never on `-ForceEmergency`); preserves logs. |

**Protected Resources Never Touched:**
- `127.0.0.1:5434` (`somnisense-advanced-postgres`, frozen `V12`)
- `127.0.0.1:5435` (`somnisense-stage5-live-postgres`, isolated `V13`)
- `127.0.0.1:8088` (`SOMNISENSE Basic` containers/DBs)
- `F:` drive, UNC/network paths, reparse points/junctions, and original `I:` datasets/models

---

## 3. Approved `C:` Paths, Secrets & Bundle Integrity

- **Approved roots:** `<project-root>\data\` strictly (git-ignored via `.gitignore:26:/data/`; legacy `C:\SOMNISENSE_ADVANCED_DATA\` removed from `$approvedRoots`). Custom `-RuntimeRoot` or `-BundlesRoot` overrides outside `<project-root>\data\`, on non-`C:` drives, containing `..`, UNC paths, or reparse points/junctions are rejected.
- **Model bundle location:** `data\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` (`28` files: `1` manifest + `27` artifacts; `bundle_sha256` `8c4b0169...`, `calibrator_sha256` `30c8c8a2...`). **`-SkipBundleHashes` is prohibited** and fails immediately with `[MODEL_INTEGRITY_BYPASS_FORBIDDEN]`.
- **Transient secret files:** Both `uat-db-credentials.json` and per-run `secrets-<runId>.json` are created with inheritance disabled and `FullControl` granted strictly to the current Windows user SID and `SYSTEM` (`S-1-5-18`). Ephemeral per-run secrets are deleted **only** after all owned processes confirm exit.

---

## 4. Authentication Modes (Strictly Separated)

- **`-AuthMode local-dev` (default):** Runs `--spring.profiles.active=local` with `SOMNISENSE_OIDC_ENABLED=false`. Provides local loopback role-minting (`/dev-auth/token`) **solely** for synthetic testing. Do **not** confuse with Keycloak OIDC SSO or production authentication.
- **`-AuthMode oidc` (Keycloak `26.8.2` OIDC BFF):** Dot-source `.\infra\keycloak\bootstrap-oidc-test.ps1` first (see [`../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md)), then launch `.\scripts\runtime\start-local.ps1 -Mode uat -AuthMode oidc`.

---

## 5. Persistent Storage & Backup Rule

The persistent UAT database (`somnisense_uat_pgdata`) and `data\uat_runtime\app_storage\` form **one recoverable unit** bound by `.somnisense-storage-owner.json`. Never delete or replace one without the other. See [`../engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`](../engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md) for backup, restore, and orphan-detection procedures.

---

## 6. Troubleshooting

| Error Category | Meaning | Resolution |
|---|---|---|
| `[INVALID_PATH]` | Non-`C:` drive, UNC path, `..`, outside approved roots, or reparse point/junction | Use project-local `C:` paths strictly under `<project-root>\data\` |
| `[MODEL_INTEGRITY_BYPASS_FORBIDDEN]` | `-SkipBundleHashes` passed | Remove `-SkipBundleHashes`; full SHA-256 verification is mandatory |
| `[MODEL_ARTIFACT_ERROR]` | Missing/tampered bundle file or `V6` digest mismatch | Restore verified 28-file bundle under `data\runtime_bundles\` |
| `[SECRET_ACL_ERROR]` | Secret file ACL exposed to an unexpected identity | Inspect ACL via `Get-Acl`; regenerate credentials via clean reset if compromised |
| `[STORAGE_OWNERSHIP_MISMATCH]` | `app_storage` directory belongs to a different DB/mode/volume | Do not mix smoke/UAT/legacy storage directories |
| `[STOP_ABORTED_PROCESS_ALIVE]` | An owned process did not exit gracefully or failed ownership check | **DB & secrets were intentionally preserved.** Inspect the reported PID; stop cleanly or pass `-ForceEmergency` (still preserves UAT data) |
| `[AUTH_CONFIG_ERROR]` | `-AuthMode oidc` invoked without active Keycloak `oidc-test` | Dot-source `infra\keycloak\bootstrap-oidc-test.ps1` first |
| `[PORT_CONFLICT]` | Port `5440`, `5442`, `8090`, `8081`, or `5173` occupied | Run `status-local.ps1` / `stop-local.ps1`; scripts never kill unknown processes |
