# SOMNISENSE ADVANCED — M3-C Canonical V12 Cutover Preflight Report

- **Gate:** `M3-C — Canonical V12 Cutover Preflight & Local Backup Closeout` (**NO MIGRATION AUTHORIZATION**)
- **Date:** `2026-12-10`
- **Source Readiness Report:** [`M3_C_PRE_CUTOVER_READINESS_REPORT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_PRE_CUTOVER_READINESS_REPORT.md)
- **Strict Stop Compliance:** Flyway was **not** executed, `V12` was **not** applied, canonical `somnisense_advanced` (`127.0.0.1:5434`) remains at **Flyway `V11`** (`0` RLS tables), no application services were started/restarted, no application source/frozen files were modified, and no Git commits/pushes were run.
- **Preflight Verdict:** **`PREFLIGHT PASS WITH CONDITIONS (TEMPORARY SINGLE-NVME EXCEPTION)`** *(All DB, role, `V12` SHA-256, `V11` isolated restore-drill, and dual-partition `I:`/`F:` backup checks pass under the project-lead-approved temporary local-storage exception; independent physical disaster-recovery storage remains **DEFERRED / NOT SATISFIED**, and normal Spring Boot runtime must enforce `$env:SPRING_FLYWAY_ENABLED="false"` with blanked child `SOMNISENSE_MIGRATOR_PASSWORD`).*

---

## 1. Full `flyway_schema_history` Verification & `rank=11` / `version=9` Resolution

Queried live `somnisense-advanced-postgres` (`somnisense_advanced`) ordered by `installed_rank`:

| `installed_rank` | `version` | `description` | `type` | `script` | `checksum` | `installed_by` | `success` |
|---:|---|---|---|---|---:|---|---|
| 1 | `1` | `initial core schema` | `SQL` | `V1__initial_core_schema.sql` | `-1124165246` | `somnisense_migrator` | `true` |
| 2 | `2` | `roles and seed models` | `SQL` | `V2__roles_and_seed_models.sql` | `-731442091` | `somnisense_migrator` | `true` |
| 3 | `3` | `retention and timeline constraints` | `SQL` | `V3__retention_and_timeline_constraints.sql` | `-1630563801` | `somnisense_migrator` | `true` |
| 4 | `4` | `tighten app role privileges` | `SQL` | `V4__tighten_app_role_privileges.sql` | `720961346` | `somnisense_migrator` | `true` |
| 5 | `5` | `active run unique index` | `SQL` | `V5__active_run_unique_index.sql` | `1247567945` | `somnisense_migrator` | `true` |
| 6 | `6` | `register qualified p6b model` | `SQL` | `V6__register_qualified_p6b_model.sql` | `-1012441674` | `somnisense_migrator` | `true` |
| 7 | `7` | `recording session finalization` | `SQL` | `V7__recording_session_finalization.sql` | `-1046713075` | `somnisense_migrator` | `true` |
| 8 | `8` | `prediction run quality reference` | `SQL` | `V8__prediction_run_quality_reference.sql` | `1792989447` | `somnisense_migrator` | `true` |
| 9 | `9` | `harden prediction run lineage immutability` | `SQL` | `V9__harden_prediction_run_lineage_immutability.sql` | `1122426373` | `somnisense_migrator` | `true` |
| 10 | `10` | `identity tenant lifecycle foundation` | `SQL` | `V10__identity_tenant_lifecycle_foundation.sql` | `1562719537` | `somnisense_migrator` | `true` |
| 11 | `11` | `oidc bff session and authorized client` | `SQL` | `V11__oidc_bff_session_and_authorized_client.sql` | `-1873138272` | `somnisense_migrator` | `true` |

- **`rank=11` / `version=9` Discrepancy Resolved:** `flyway_schema_history.version` is a `VARCHAR` column; lexicographical string comparison evaluates `'9' > '11'` (`'9' > '1'`), causing `MAX(version)` to return `'9'`. Ordering by `installed_rank` (`1`–`11`) proves all **`V1`–`V11` migrations succeeded** and **`V12` is absent**.

---

## 2. Live PostgreSQL Role Flags & `V12` SHA-256

- **`somnisense_app`:** `rolsuper=false`, `rolinherit=false`, `rolcreaterole=false`, `rolcreatedb=false`, `rolcanlogin=true`, `rolbypassrls=false` (**PASS**).
- **`somnisense_migrator`:** `rolsuper=false`, `rolinherit=false`, `rolcreaterole=false`, `rolcreatedb=false`, `rolcanlogin=true`, `rolbypassrls=false` (**PASS**).
- **Canonical DB State:** `pg_tables WHERE schemaname='public' AND rowsecurity` = **`0`**; baseline counts `patients=2 | recording_sessions=4 | prediction_runs=3 | audit_logs=385 | users=2 | tenants=1`.
- **`V12` SHA-256:** [`V12__rls_context_helpers_and_policies.sql`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql) = `C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0` (**EXACT MATCH**).

---

## 3. Credential Reference Audit & Safe Separation Design (No Secrets Printed)

| File | References Found | Operational Role & Constraint |
|---|---|---|
| [`docker-compose.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docker-compose.yml) (`:10–13, :24`) | `POSTGRES_USER`, `POSTGRES_PASSWORD`, `SOMNISENSE_MIGRATOR_USER`, `SOMNISENSE_MIGRATOR_PASSWORD` | **Required by Docker Compose** (`:?` fail-closed interpolation) for `postgres` container init/healthcheck; must **not** be blindly deleted from `.env` while Compose reads `.env`. |
| [`infra/postgres/init/01_init_roles.sh`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/init/01_init_roles.sh) (`:7–8`) | `SOMNISENSE_MIGRATOR_USER`, `SOMNISENSE_MIGRATOR_PASSWORD` | Runs once during initial empty PG volume bootstrap. |
| [`infra/postgres/admin/Invoke-FirstSystemAdminBootstrap.ps1`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/admin/Invoke-FirstSystemAdminBootstrap.ps1) (`:28, :54`) | `$env:SOMNISENSE_MIGRATOR_USER`, `$env:SOMNISENSE_MIGRATOR_PASSWORD` | Consumes transient operator shell credentials for offline first-admin bootstrap. |
| [`backend/src/main/resources/application.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml) (`:17–21`) | `spring.flyway.user: ${SOMNISENSE_MIGRATOR_USER:somnisense_migrator}`, `spring.flyway.password: ${SOMNISENSE_MIGRATOR_PASSWORD:}` | Defaults `spring.flyway.enabled: true` (`:18`) without a `${SPRING_FLYWAY_ENABLED:...}` placeholder. |
| [`backend/src/main/resources/application-local.yml`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml) (`:3–5`) | `optional:file:.env[.properties]`, `optional:file:../.env[.properties]` | Imports `.env` keys as a Java `.properties` source into Spring `Environment`. |
| `.env` (local untracked) | `POSTGRES_ADMIN_PASSWORD` (`len=32`), `SOMNISENSE_MIGRATOR_PASSWORD` (`len=32`), `SOMNISENSE_APP_PASSWORD` (`len=32`) | Kept for `docker-compose.yml`; lacks `SPRING_FLYWAY_ENABLED=false` (and `.properties` import does not relaxed-bind `SPRING_FLYWAY_ENABLED` over hardcoded `enabled: true`). |

### Safe Credential Separation & Runtime Flyway Disablement
1. **Preserve Docker Compose compatibility:** Keep `POSTGRES_ADMIN_PASSWORD` and `SOMNISENSE_MIGRATOR_PASSWORD` available to `docker-compose.yml` (either in `.env` or via a dedicated `docker compose --env-file .env.docker` if split later).
2. **Keep normal Spring Boot runtime Flyway disabled:** Because `application.yml:18` has `enabled: true` without a placeholder, ordinary Spring Boot launches **must** pass `-Dspring.flyway.enabled=false` (or OS env `$env:SPRING_FLYWAY_ENABLED = "false"`, which `SystemEnvironmentPropertySource` binds at higher precedence than `application.yml`), **and** clear `$env:SOMNISENSE_MIGRATOR_PASSWORD = ""` in the Spring Boot child process environment so the runtime JVM never receives the migrator password from `.env[.properties]`.
3. **Migration-window-only Flyway:** Supply `SOMNISENSE_MIGRATOR_PASSWORD` and `SPRING_FLYWAY_ENABLED=true` transiently only during an explicitly authorized migration run.

---

## 4. Local Backup Strategy (`I:` + `F:`), Isolated Restore Drill & Temporary Storage Exception

1. **Writer Quiescence:** `netstat -ano` confirmed `0` listeners on `8081`, `8090`, `8091`, and `5173`.
2. **Verified Local Backup Copies (`I:` Primary + `F:` Secondary):**

| Copy | Path | Size (Bytes) | SHA-256 | `pg_restore --list` |
|---|---|---:|---|---|
| Primary (`I:`) | `I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_v11_preflight_20261210_151444.dump` | `96,832` | `5BEA4CAE6BAD8C9ABADC5CBD01B08FC2A050617DE1B15FF80C07A1F14078A853` | Exit `0` (`183` lines, `168` TOC items) |
| Secondary (`F:`) | `F:\SOMNISENSE_ADVANCED_BACKUPS\somnisense_advanced_v11_preflight_copy_20261210_151444.dump` | `96,832` | `5BEA4CAE6BAD8C9ABADC5CBD01B08FC2A050617DE1B15FF80C07A1F14078A853` | Exit `0` (`183` lines, `168` TOC items) |

   - **SHA-256 Equality:** `SRC_SHA == DST_SHA` (`True`). Existing backups on `I:` and existing files on `F:` were preserved untouched.
3. **Isolated Restore Drill Evidence Preserved (`PASS`):**
   - Earlier preflight restore of `somnisense_advanced_v11_preflight_20261210_151444.dump` into temporary DB `somnisense_m3c_preflight_drill_20261210` (`OWNER somnisense_migrator`) via `pg_restore --exit-on-error` exited `0` (`RESTORE_EXIT=0`), verified `11` successful Flyway rows (`V1`–`V11`) and exact baseline row parity (`patients=2 | recording_sessions=4 | prediction_runs=3 | audit_logs=385 | users=2 | tenants=1`), and dropped `somnisense_m3c_preflight_drill_20261210`.
4. **Physical Disk Topology, Temporary Exception & Residual Risk:**
   - `Get-PhysicalDisk` and `Get-Partition` confirm only **1 physical disk** is attached: `DeviceId = 0`, `MTFDKBA1T0QGN-1BN1AABHA` (`SSD`, `NVMe`, `953.9 GB`). Both `I:` (`252.0 GB`, `178.2 GB` free) and `F:` (`400.0 GB`, `16.5 GB` free) — as well as `C:` (`300.7 GB`, `93.6 GB` free) — **share `DiskNumber = 0`**.
   - **Project-Lead-Approved Temporary Exception:** Because external physical storage is unavailable on this workstation, the project lead authorized using `I:` (primary) and `F:` (secondary) temporarily for cutover preflight.
   - **Independent Physical Disaster-Recovery Storage Status:** **DEFERRED — NOT SATISFIED.** Dual-partition local copies protect against single-file accidental deletion or logical database corruption during `V12` cutover, **not** against physical failure, controller fault, or loss of `DiskNumber = 0`. A verified copy on an external/physically separate storage device remains required for full disaster recovery.

---

## 5. Final Preflight Assessment & Verdict

**VERDICT: `PREFLIGHT PASS WITH CONDITIONS (TEMPORARY SINGLE-NVME EXCEPTION)`**

- **Ready for Separate Cutover Authorization:**
  - `flyway_schema_history` verified `1..11` (`V1`–`V11` all `success = true`, `V12` absent; `version=9` artifact explained by `VARCHAR` sorting).
  - Live `somnisense_app` and `somnisense_migrator` confirmed `rolsuper=false, rolbypassrls=false`.
  - `V12__rls_context_helpers_and_policies.sql` SHA-256 verified (`C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0`).
  - Dual local `V11` custom-format backups verified on `I:` and `F:` (`96,832` bytes, identical SHA-256 `5BEA4CAE6BAD8C9ABADC5CBD01B08FC2A050617DE1B15FF80C07A1F14078A853`, both `pg_restore --list` exit `0` / `168` TOC items) plus isolated restore drill `RESTORE_EXIT=0`.
  - Runtime Flyway-disablement and migrator credential-isolation procedure retained in Section 3 (`$env:SPRING_FLYWAY_ENABLED = "false"` + blanked child `SOMNISENSE_MIGRATOR_PASSWORD` for ordinary runtime, preserving `.env` for Docker Compose).
- **Mandatory Residual Conditions:**
  1. **Independent Physical Disaster-Recovery Storage:** Marked **DEFERRED, NOT SATISFIED**; replicate the verified `V11` (and post-cutover `V12`) dump off `DiskNumber = 0` as soon as external/off-host storage is available.
  2. **Runtime Startup Discipline:** Always launch normal Spring Boot runtime processes with `$env:SPRING_FLYWAY_ENABLED = "false"` and cleared `$env:SOMNISENSE_MIGRATOR_PASSWORD = ""`.

*Stopped cleanly; awaiting separate cutover authorization.*
