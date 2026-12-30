# SOMNISENSE ADVANCED — Database Backup & Restoration Runbook

This runbook defines safe PostgreSQL operational procedures for **SOMNISENSE ADVANCED**.

> **CRITICAL WARNING:** **Never execute `docker compose down -v` as an ordinary shutdown procedure.** The `-v` flag deletes the named Docker volume `somnisense_advanced_pgdata` along with all persisted sessions, quality assessments, prediction runs, and append-only audit logs.

---

## 1. Container & Schema Identification

| Property | Canonical Database (`V12` Frozen / Protected) | Isolated M5 Stage 5 Database (`V13` / Protected) | Persistent Local UAT (`V1`–`V25`, Recommended) | Disposable Smoke (`V1`–`V25`) |
|---|---|---|---|---|
| **Container Name** | `somnisense-advanced-postgres` ([docker-compose.yml](../../docker-compose.yml)) | `somnisense-stage5-live-postgres` ([M5 Stage 5 Isolated DB Report](../milestones/integration/M5_STAGE5_ISOLATED_DATABASE_REPORT.md)) | `somnisense-uat-pg19` | `somnisense-smoke-pg19-<runId>` |
| **Docker Image & Engine** | `postgres:19.0-alpine3.23` (`PostgreSQL 19.0`) | `postgres:19.0-alpine3.23` (`PostgreSQL 19.0`) | `postgres:19.0-alpine3.23` (`PostgreSQL 19.0`) | `postgres:19.0-alpine3.23` (`PostgreSQL 19.0`) |
| **Host Bind** | `127.0.0.1:5434` (`SOMNISENSE_DB_PORT=5434`) | `127.0.0.1:5435` (`SOMNISENSE_DB_PORT=5435`) | `127.0.0.1:5440` (configurable `-UatDbPort`) | `127.0.0.1:<dynamic-port>` |
| **Database Name** | `somnisense_advanced` (`SOMNISENSE_DB_NAME`) | `somnisense_advanced` (`SOMNISENSE_DB_NAME`) | `somnisense_uat_db` | `somnisense_smoke_<runId>` |
| **Named Persistent Volume** | `somnisense_advanced_pgdata` | `somnisense_stage5_live_v13_pgdata` | `somnisense_uat_pgdata` *(preserved on `stop-local.ps1`)* | Ephemeral *(removed on clean `stop-local.ps1 -Mode smoke`)* |
| **Coupled Blob Storage** | External legacy `app_storage` | External legacy `app_storage` | `data\uat_runtime\app_storage\` *(one recoverable unit with `somnisense_uat_pgdata`)* | `data\smoke_runtime\runs\<runId>\app_storage\` |
| **Applied Flyway Schema** | **`V1`–`V12` (`12\|12`)** (`21` `FORCE RLS` tables) | **`V1`–`V13` (`13\|13`)** (`23` `FORCE RLS` tables) | **`V1`–`V25` (`25\|25`)** (`29/29` `FORCE RLS` tables, `103` policies) | **`V1`–`V25` (`25\|25`)** (`29/29` `FORCE RLS` tables, `103` policies) |
| **DDL Reference** | Legacy | Legacy | [`../architecture/database/SOMNISENSE_SCHEMA_V1_V25.sql`](../architecture/database/SOMNISENSE_SCHEMA_V1_V25.sql) | [`../architecture/database/SOMNISENSE_SCHEMA_V1_V25.sql`](../architecture/database/SOMNISENSE_SCHEMA_V1_V25.sql) |

### Persistent Local UAT Backup, Verification & Reset (`C:` Workspace)

Treat `somnisense_uat_pgdata` and `data\uat_runtime\app_storage\` as **one recoverable unit**:

```powershell
# 1. Verify DB-to-blob consistency and detect missing/corrupted/orphan files (read-only)
.\scripts\runtime\check-storage-integrity.ps1 -Mode uat

# 2. Stop app writers first; run pg_dump while somnisense-uat-pg19 is running with zero active writers
docker exec somnisense-uat-pg19 pg_dump -U somnisense_pg_admin -d somnisense_uat_db -Fc -f /tmp/uat_backup.dump
$ts = Get-Date -Format "yyyyMMdd_HHmmss"
New-Item -ItemType Directory -Force -Path "data\uat_runtime\backups\$ts" | Out-Null
docker cp somnisense-uat-pg19:/tmp/uat_backup.dump "data\uat_runtime\backups\$ts\somnisense_uat_db.dump"
docker exec somnisense-uat-pg19 rm -f /tmp/uat_backup.dump
Copy-Item -LiteralPath "data\uat_runtime\app_storage" -Destination "data\uat_runtime\backups\$ts\app_storage" -Recurse

# 3. Deliberate reset (ONLY when intentionally discarding all persistent UAT records & uploads)
.\scripts\runtime\reset-uat.ps1 -ConfirmReset YES_DELETE_PERSISTENT_UAT_DATA
```

> **Single-Disk & Off-Device Backup Limitation (Workstation):** Local backups under the C:/I: storage policy (`I:\SOMNISENSE_ADVANCED_DATA\backups\`) reside on workstation-local `DiskNumber 0` (`M3-C` approved temporary local exception; never use excluded volumes). True off-device external or network disaster-recovery storage remains deferred and must be satisfied before production use.

Confirm container status without touching unrelated **SOMNISENSE Basic** containers (`somnisense-*-1`):

```powershell
docker ps --filter "name=somnisense-" --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"
```

---

## 2. Explicit Source Target Selection & Logical Backup (`pg_dump -Fc`)

Never mix canonical `V12` (`:5434`) and isolated `V13` (`:5435`) backups. Select `$targetProfile` explicitly (`canonical_v12` or `isolated_m5_v13`) so every dump encodes its exact source container and schema version in the filename. Always take a timestamped logical backup before schema migrations, state-mutating integration runs, or upgrades, and never print `.env` secrets to terminal transcripts:

```powershell
# Explicit source selection: choose "canonical_v12" (:5434) OR "isolated_m5_v13" (:5435)
$targetProfile = "canonical_v12"

$targetMap = @{
    canonical_v12   = @{ Container = "somnisense-advanced-postgres";   Tag = "v12_5434"; ExpectedCount = 12; ExpectedMaxRank = 12; ExpectedVersion = "12"; ExpectedForceRls = 21 }
    isolated_m5_v13 = @{ Container = "somnisense-stage5-live-postgres"; Tag = "v13_5435"; ExpectedCount = 13; ExpectedMaxRank = 13; ExpectedVersion = "13"; ExpectedForceRls = 23 }
}
if (-not $targetMap.ContainsKey($targetProfile)) { throw "Invalid targetProfile: $targetProfile" }
$srcContainer = $targetMap[$targetProfile].Container
$srcTag       = $targetMap[$targetProfile].Tag

$envLines = Get-Content .env | Where-Object { $_ -match "^(POSTGRES_ADMIN_USER|SOMNISENSE_DB_NAME)=" }
$pgUser = ($envLines | Where-Object { $_ -match "^POSTGRES_ADMIN_USER=" } | ForEach-Object { $_.Split("=", 2)[1] })
$pgDb = ($envLines | Where-Object { $_ -match "^SOMNISENSE_DB_NAME=" } | ForEach-Object { $_.Split("=", 2)[1] })

# Fail-closed pre-backup schema verification against selected V12/V13 profile
$exp = $targetMap[$targetProfile]
$fwRow = docker exec $srcContainer psql -U $pgUser -d $pgDb -Atc "SELECT COUNT(*) FILTER (WHERE success = true), COALESCE(MAX(installed_rank) FILTER (WHERE success = true), 0), COALESCE((SELECT version FROM public.flyway_schema_history WHERE success = true AND version IS NOT NULL ORDER BY installed_rank DESC LIMIT 1), '') FROM public.flyway_schema_history;"
$fwParts = $fwRow.Split("|")
$actualSuccessCount = [int]$fwParts[0]
$actualMaxRank      = [int]$fwParts[1]
$actualMaxVersion   = $fwParts[2]
$actualForceRls     = [int](docker exec $srcContainer psql -U $pgUser -d $pgDb -Atc "SELECT count(*) FILTER (WHERE relrowsecurity AND relforcerowsecurity) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 'public' AND c.relkind = 'r' AND c.relname <> 'flyway_schema_history';")
if ($actualSuccessCount -ne $exp.ExpectedCount -or
    $actualMaxRank -ne $exp.ExpectedMaxRank -or
    $actualMaxVersion -ne $exp.ExpectedVersion -or
    $actualForceRls -ne $exp.ExpectedForceRls) {
    throw "ABORTED: Source profile mismatch on $srcContainer (count=$actualSuccessCount/$($exp.ExpectedCount), maxRank=$actualMaxRank/$($exp.ExpectedMaxRank), version=$actualMaxVersion/$($exp.ExpectedVersion), FORCE_RLS=$actualForceRls/$($exp.ExpectedForceRls))"
}

# Collision-safe filename and explicit refuse-overwrite guard
$ts = Get-Date -Format "yyyyMMdd_HHmmss_fff"
$uniq = [Guid]::NewGuid().ToString("N").Substring(0, 8)
$backupFile = "I:\SOMNISENSE_ADVANCED_DATA\backups\${pgDb}_${srcTag}_${ts}_${uniq}.dump"
if (Test-Path -LiteralPath $backupFile) {
    throw "ABORTED: Refusing to overwrite existing backup file $backupFile"
}

docker exec $srcContainer pg_dump -U $pgUser -d $pgDb -Fc -f "/tmp/backup_${srcTag}_${uniq}.dump"
docker cp "${srcContainer}:/tmp/backup_${srcTag}_${uniq}.dump" $backupFile
docker exec $srcContainer rm -f "/tmp/backup_${srcTag}_${uniq}.dump"
(Get-FileHash $backupFile -Algorithm SHA256).Hash.ToLower()
```

---

## 3. Verify Backup Integrity (`pg_restore --list`)

Inspect the custom-archive table of contents (`PGDMP` header and TOC entries including `flyway_schema_history`, triggers, and tables) inside `$srcContainer` matching the dump's `$srcTag`:

```powershell
if ($backupFile -notmatch "_${srcTag}_") { throw "Cross-target mismatch: $backupFile does not match $srcTag ($srcContainer)" }
docker cp $backupFile "${srcContainer}:/tmp/verify_${srcTag}.dump"
docker exec $srcContainer pg_restore --list "/tmp/verify_${srcTag}.dump"
docker exec $srcContainer rm -f "/tmp/verify_${srcTag}.dump"
```

---

## 4. Isolated Disposable Restoration Drill (Fail-Closed Against Cross-Target Confusion)

**Never restore over live `somnisense_advanced` directly**, **never drop or recreate `somnisense_advanced`**, and **never restore a `v12_5434` dump into `:5435` or a `v13_5435` dump into `:5434`**. Keep the destination container, schema tag, and disposable drill database name locked to the source profile:

```powershell
# Explicit destination selection MUST equal source profile
$destProfile = $targetProfile
if ($destProfile -ne $targetProfile -or $backupFile -notmatch "_$($targetMap[$destProfile].Tag)_") {
    throw "ABORTED: Cross-target restore prevented ($targetProfile -> $destProfile / $backupFile)"
}
$destContainer  = $targetMap[$destProfile].Container
$destTag        = $targetMap[$destProfile].Tag
$drillDb        = "somnisense_restore_drill_${destTag}"   # Disposable DB only; never somnisense_advanced
if ($drillDb -eq $pgDb) { throw "ABORTED: Refusing to target live database $pgDb" }

docker cp $backupFile "${destContainer}:/tmp/restore_drill_${destTag}.dump"
docker exec $destContainer psql -U $pgUser -d postgres -c "DROP DATABASE IF EXISTS $drillDb;"
docker exec $destContainer psql -U $pgUser -d postgres -c "CREATE DATABASE $drillDb;"
docker exec $destContainer pg_restore -U $pgUser -d $drillDb --no-owner --no-privileges "/tmp/restore_drill_${destTag}.dump"
```

Verify Flyway migration rows (expected `$($targetMap[$destProfile].ExpectedCount)` rows, max rank `$($targetMap[$destProfile].ExpectedMaxRank)`, max version `$($targetMap[$destProfile].ExpectedVersion)`: `12` for `v12_5434`, `13` for `v13_5435`), `FORCE RLS` table count (`21` for `v12_5434`, `23` for `v13_5435`), and domain/governance counts inside `$drillDb`:

```powershell
docker exec $destContainer psql -U $pgUser -d $drillDb -c "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
docker exec $destContainer psql -U $pgUser -d $drillDb -c "SELECT count(*) FILTER (WHERE relrowsecurity AND relforcerowsecurity) AS force_rls_tables FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE n.nspname = 'public' AND c.relkind = 'r' AND c.relname <> 'flyway_schema_history';"
docker exec $destContainer psql -U $pgUser -d $drillDb -c "SELECT (SELECT count(*) FROM recording_sessions) AS sessions, (SELECT count(*) FROM patients) AS patients, (SELECT count(*) FROM users) AS users, (SELECT count(*) FROM tenants) AS tenants, (SELECT count(*) FROM prediction_runs) AS runs, (SELECT count(*) FROM audit_logs) AS audits;"
```

Clean up ONLY the disposable `$drillDb` and staging dump afterward:

```powershell
docker exec $destContainer psql -U $pgUser -d postgres -c "DROP DATABASE $drillDb;"
docker exec $destContainer rm -f "/tmp/restore_drill_${destTag}.dump"
```

---

## 5. Recovery Precautions & Storage Coordination

- **DB + Blob Coupling:** PostgreSQL `stream_assets.storage_uri`, `study_asset_versions.storage_uri`, `prediction_runs.output_npz_uri`, `clinical_reports.pdf_storage_uri`, and `clinical_reports.patient_pdf_storage_uri` reference immutable files under `SOMNISENSE_STORAGE_ROOT` verified by SHA-256. Any full disaster recovery must restore matching `app_storage` files alongside the PostgreSQL dump. *(Note: crash-interrupted runs may leave unpromoted `.npz` files under `sessions/{sessionId}/runs/{runId}/attempts/`, which canonical reads ignore cleanly.)*
- **Stop Writers Before Emergency Recovery:** Stop Vite (`:5173`), Spring Boot (`:8081`), Inference (`:8090`), and Simulator (`:8091`) cleanly before any emergency database recovery so no in-flight inference or stream ingestion writes conflict.
- **Immutability, RLS & Fencing Triggers (`V1`–`V25`):** Custom-format `pg_restore` replays immutable/fencing functions (`reject_audit_mutation`, finalized recording triggers, `enforce_prediction_run_lineage_immutability`, `V12` `FORCE RLS` across `users`, `tenants`, `tenant_memberships`, `spring_session`, `oidc_provider_sessions`, `oauth2_authorized_client`, clinical/session tables; `V13` `patient_user_links`, append-only `patient_consent_events`, `enforce_prediction_run_worker_fencing`, and `inference_resource_leases`; and `V17`–`V25` immutable `study_asset_versions`, clinical workflow/reporting tables, and `FORCE RLS` across all `29/29` public tables). Keep `--no-owner --no-privileges` strictly for isolated scratch verification; production cluster recovery must restore `somnisense_migrator` ownership and `somnisense_app` non-superuser/`NOBYPASSRLS` grants cleanly.

## 6. Canonical `:5434` `V13` Cutover Prerequisites (Blocked Pending Authorization)

Canonical `somnisense-advanced-postgres` (`:5434`) remains at **`V12`** (`12|12`) until an explicitly authorized `V13` cutover is performed:
1. Stop all application writers and verify ports `8081`, `8090`, `8091`, and `5173` are clear.
2. Take a fresh `pg_dump -Fc` pre-V13 backup of `:5434`, verify SHA-256 and `pg_restore --list`, copy to off-device storage (recommended beyond single `DiskNumber 0`), and run a disposable restore drill.
3. Verify zero pre-V13 `patient_user_links` reference `SYNTHETIC_SIM` or `^ADV_SIM_` pseudonyms (V13 enforces a hard pre-migration check).
4. Execute `V13` transiently under `somnisense_migrator` only, verify `13|13`, `23` `FORCE RLS` tables, `15` triggers, and `somnisense_app` non-superuser/`NOBYPASSRLS` flags.
5. Keep `SPRING_FLYWAY_ENABLED=false` for all normal Spring Boot application runs afterward.

## 7. Safe PostgreSQL Stop & Restart

```powershell
# Canonical V12 (:5434) — safe stop & restart (preserves somnisense_advanced_pgdata volume and SOMNISENSE Basic containers)
docker compose stop postgres
docker compose start postgres
docker inspect --format "{{.State.Health.Status}}" somnisense-advanced-postgres

# Isolated M5 V13 (:5435) — safe stop & restart (preserves somnisense_stage5_live_v13_pgdata)
docker stop somnisense-stage5-live-postgres
docker start somnisense-stage5-live-postgres
docker inspect --format "{{.State.Health.Status}}" somnisense-stage5-live-postgres
```
