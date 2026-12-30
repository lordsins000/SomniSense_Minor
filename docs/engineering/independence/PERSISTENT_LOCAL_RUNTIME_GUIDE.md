# Persistent Local Runtime Guide

**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Modes Supported:** `uat` (default persistent), `local` (opt-in isolated persistent), `smoke` (disposable)

---

## 1. Runtime Mode Separation

Every mode uses a distinct PostgreSQL 19 container, volume/lifecycle, loopback port, credentials file, storage root, and `.somnisense-storage-owner.json` ownership marker so datasets cannot cross-contaminate:

| Mode | Container | Volume / Lifecycle | Loopback Port | DB Name | Storage Root | Credentials File |
|---|---|---|---|---|---|---|
| **`local` (new opt-in)** | `somnisense-local-pg19` | `somnisense_local_pgdata` (**Persistent**) | `127.0.0.1:5442` (`-LocalDbPort`) | `somnisense_local_db` | `data\local_runtime\app_storage\` | `data\local_runtime\state\local-db-credentials.json` |
| **`uat` (default)** | `somnisense-uat-pg19` | `somnisense_uat_pgdata` (**Persistent**) | `127.0.0.1:5440` (`-UatDbPort`) | `somnisense_uat_db` | `data\uat_runtime\app_storage\` | `data\uat_runtime\state\uat-db-credentials.json` |
| **`smoke`** | `somnisense-smoke-pg19-<runId>` | Ephemeral (**Disposable**) | `127.0.0.1:<dynamic>` | `somnisense_smoke_<id>` | `data\smoke_runtime\r\<8hex>\` | Ephemeral `secrets-<runId>.json` |

### Why Docker Named Volume Instead of Raw NTFS Bind Mount?

PostgreSQL 19 (`postgres:19.0-alpine3.23`) enforces strict POSIX ownership (`70:70`) and directory mode `0700` inside `PGDATA`. On Docker Desktop for Windows, named Linux volumes reliably satisfy `initdb` permissions, whereas direct Windows NTFS bind mounts fail ownership/chmod checks. Application files (`app_storage`), credentials, logs, and runtime state live directly under `<project_root>/data/local_runtime/`.

### Protected Resources Never Touched

- `127.0.0.1:5434` (`somnisense-advanced-postgres`, frozen `V12`)
- `127.0.0.1:5435` (`somnisense-stage5-live-postgres`, frozen `V13`)
- `127.0.0.1:8088` (`SOMNISENSE Basic` containers/DBs)
- `somnisense-uat-pg19` / `somnisense_uat_pgdata` (isolated from `local` mode; `start-local.ps1 -Mode local` rejects port `5440`!)

---

## 2. Starting, Inspecting, and Stopping `local` Mode

```powershell
# Start isolated persistent local environment (simulator disabled, V1-V25, FORCE RLS verified)
.\scripts\runtime\start-local.ps1 -Mode local

# Inspect live health, DB state, FORCE RLS, secret ACL, GPU status, and owned PIDs
.\scripts\runtime\status-local.ps1 -Mode local

# Safe shutdown (stops processes gracefully, stops container ONLY — volume & app_storage PRESERVED)
.\scripts\runtime\stop-local.ps1 -Mode local
```

> **Authentication Warning:** Default `-AuthMode local-dev` uses loopback role-minting (`/dev-auth/token`) strictly for synthetic local testing. It is **not** Keycloak OIDC SSO or production authentication. Use `-AuthMode oidc` after dot-sourcing `infra\keycloak\bootstrap-oidc-test.ps1` for genuine OIDC BFF flows.

---

## 3. Backup and Restore Procedure (DB + Storage Unit)

Treat the `somnisense_local_pgdata` volume and `data\local_runtime\app_storage\` as **one atomic recoverable unit** bound by `.somnisense-storage-owner.json`. Never delete or restore one without the other.

### Backup (stop app first for consistency)

```powershell
.\scripts\runtime\stop-local.ps1 -Mode local
docker start somnisense-local-pg19
docker exec somnisense-local-pg19 pg_dump -U somnisense_pg_admin -Fc somnisense_local_db > .\data\local_runtime\backups\somnisense_local_db.dump
docker stop somnisense-local-pg19
Copy-Item -Recurse -Force .\data\local_runtime\app_storage .\data\local_runtime\backups\app_storage_backup
```

### Restore Caution & Reset Warnings

- Do **not** run `docker compose down -v` or delete `somnisense_local_pgdata` without an external backup.
- `reset-uat.ps1` applies **only** to `uat` mode (`somnisense-uat-pg19`), never `local` mode.
- Always retain `data\local_runtime\state\local-db-credentials.json` with restrictive ACLs (current user + `SYSTEM` only).
- Note on `status-local.ps1` / `stop-local.ps1`: ordinary `stop-local.ps1 -Mode local` preserves both `somnisense_local_pgdata` and `data\local_runtime\app_storage\`. If any owned process fails to exit gracefully, DB stop and secret cleanup abort automatically.
