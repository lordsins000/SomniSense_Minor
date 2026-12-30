# SOMNISENSE ADVANCED — Database Setup & Schema Package Guide (`V1`–`V25`)

This directory contains the authoritative PostgreSQL 19.0 schema export, relationship diagrams, and machine-readable catalog inventory generated from a **fresh, isolated, disposable PostgreSQL 19 database** migrated sequentially through `V1`–`V25`.

## Contents

| File | Purpose |
|---|---|
| [`SOMNISENSE_SCHEMA_V1_V25.sql`](SOMNISENSE_SCHEMA_V1_V25.sql) | `pg_dump --schema-only` export (`236,994` bytes, SHA-256 `df07daf13778a4527abc39b8c1e37c2d939891d2d187a2468f05b473b6247289`). Zero rows, zero passwords, zero secrets. |
| [`DATABASE_RELATIONSHIP_MAP.md`](DATABASE_RELATIONSHIP_MAP.md) | Domain-split Mermaid ER diagrams, explicit non-FK logical relationships, and all `53` FK constraints. |
| [`schema_inventory_v1_v25.json`](schema_inventory_v1_v25.json) | Complete machine-readable JSON catalog of tables, columns, constraints, indexes, sequences, functions, triggers, RLS flags, and policies. |
| [`../DATABASE_SCHEMA_REFERENCE.md`](../DATABASE_SCHEMA_REFERENCE.md) | Full human-readable data dictionary (`29` tables, `343` columns, `103` policies, `37` functions, `25` triggers, migration history). |

---

## 1. Prerequisites

- **PostgreSQL:** `19.0` (`postgres:19.0-alpine3.23` Docker image or local PostgreSQL 19 installation).
- **Extension prerequisite:** `pgcrypto` (trusted extension in PG19; created automatically by `V1` and declared in `SOMNISENSE_SCHEMA_V1_V25.sql` via `CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA public;`).
- **Required roles (must exist BEFORE restoring the SQL export):**
  - `somnisense_migrator`: `LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS` (owns database, schema `public`, tables, and functions).
  - `somnisense_app`: `LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS` (Spring Boot runtime JDBC role, subject to all `FORCE RLS` policies).
- **Credential rule:** Supply passwords transiently via environment variables or secret manager. Never commit `.env` files or write real passwords into SQL scripts or docs.

---

## 2. Create Roles & Safe Local Developer Database

The canonical role-initialization script is [`../../../infra/postgres/init/01_init_roles.sh`](../../../infra/postgres/init/01_init_roles.sh). For a standalone local disposable database (`somnisense_dev_local`), run as PostgreSQL superuser (`postgres`):

```sql
CREATE DATABASE somnisense_dev_local;

CREATE ROLE somnisense_migrator WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS PASSWORD '<transient-migrator-password>';
CREATE ROLE somnisense_app      WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS PASSWORD '<transient-app-password>';

REVOKE ALL ON DATABASE somnisense_dev_local FROM PUBLIC;
ALTER DATABASE somnisense_dev_local OWNER TO somnisense_migrator;
GRANT CONNECT ON DATABASE somnisense_dev_local TO somnisense_migrator, somnisense_app;
```

Then connect to `somnisense_dev_local` as `postgres`:

```sql
ALTER SCHEMA public OWNER TO somnisense_migrator;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO somnisense_migrator;
GRANT USAGE ON SCHEMA public TO somnisense_app;
```

---

## 3. Option A — Apply Migrations `V1`–`V25` Sequentially (Authoritative Workflow)

Recommended for Flyway-managed environments (`Spring Boot` with `SPRING_FLYWAY_ENABLED=true` on a fresh isolated port) or direct ordered `psql` execution as `somnisense_migrator`:

```powershell
# Using psql against an isolated local DB (supply PGPASSWORD transiently in memory)
$migDir = "backend\src\main\resources\db\migration"
$migrations = Get-ChildItem $migDir -Filter "V*.sql" | Sort-Object { [int]($_.Name -replace "^V(\d+)__.*$", "$1") }
foreach ($m in $migrations) {
    psql -h 127.0.0.1 -p 55447 -U somnisense_migrator -d somnisense_dev_local -v ON_ERROR_STOP=1 -q -f $m.FullName
    if ($LASTEXITCODE -ne 0) { throw "Migration failed: $($m.Name)" }
}
```

> **Important:** After initial migration, set `SPRING_FLYWAY_ENABLED=false` for normal Spring Boot runtime startup so the app connects strictly as `somnisense_app`.

---

## 4. Option B — Restore from `SOMNISENSE_SCHEMA_V1_V25.sql`

Use this for rapid schema inspection, ER tooling, or spinning up a clean disposable clone **after** completing Section 2:

```powershell
psql -h 127.0.0.1 -p 55447 -U postgres -d somnisense_dev_local -v ON_ERROR_STOP=1 -f docs\architecture\database\SOMNISENSE_SCHEMA_V1_V25.sql
```

> **Note on `flyway_schema_history`:** Because `SOMNISENSE_SCHEMA_V1_V25.sql` was exported from a pure `psql` sequential `V1`–`V25` apply without Flyway metadata rows, it intentionally omits `flyway_schema_history`. For Flyway-tracked environments, use Option A (Section 3).

---

## 5. Verify Roles, RLS & Connectivity

```sql
-- 1. Confirm NOBYPASSRLS and NOSUPERUSER on both roles
SELECT rolname, rolcanlogin, rolsuper, rolcreatedb, rolcreaterole, rolinherit, rolbypassrls
FROM pg_roles WHERE rolname IN ('somnisense_migrator', 'somnisense_app') ORDER BY rolname;

-- 2. Confirm 29/29 tables have ENABLE + FORCE RLS and 103 policies exist
SELECT count(*) FILTER (WHERE relrowsecurity) AS rls_enabled,
       count(*) FILTER (WHERE relforcerowsecurity) AS rls_forced
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relkind = 'r';
SELECT count(*) AS policies FROM pg_policies WHERE schemaname = 'public';

-- 3. Connect as somnisense_app with NO GUCs set: must return 0 rows everywhere
SELECT current_user,
       (SELECT count(*) FROM public.patients) AS patients,
       (SELECT count(*) FROM public.recording_sessions) AS sessions,
       (SELECT count(*) FROM public.clinical_reports) AS reports;
```

Expected baseline: `rls_enabled = 29`, `rls_forced = 29`, `policies = 103`, `somnisense_app|0|0|0`.

---

## 6. Offline First `system_admin` Bootstrap (OIDC Mode)

After configuring Keycloak OIDC, provision the very first `system_admin` **offline** as `somnisense_migrator` (never `somnisense_app`) using [`../../../infra/postgres/admin/bootstrap_first_system_admin.sql`](../../../infra/postgres/admin/bootstrap_first_system_admin.sql) — see [`../../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md).

## 7. Safety Rules

- Never run `docker compose down -v` on persistent project containers.
- Never target the canonical `V12` container (`:5434`) or existing project databases for scratch experiments.
- Never edit `V1`–`V25` directly; always add a new forward-only migration (`V26+`).
