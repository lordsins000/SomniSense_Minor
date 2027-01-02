# SOMNISENSE ADVANCED — Database Setup & Schema Guide (`V1`–`V31`)

- **Current Canonical Schema:** `V1`–`V31` (`38` tables, `38/38` `ENABLE + FORCE RLS`, `163` policies, `75` FKs, `48` functions, `30` triggers)
- **PostgreSQL Engine:** `19.0` (`postgres:19.0-alpine3.23`)
- **Historical `V1`–`V25` package:** Preserved unchanged (see [`README.md`](README.md)); do **not** use `V1`–`V25` for new M1–M3 development.
- **No Frontend Direct DB Credentials:** Frontend contributors integrate exclusively via the HTTP API ([`../openapi/somnisense-v1-openapi.json`](../openapi/somnisense-v1-openapi.json)); never distribute database credentials to browser teams.

## 1. Prerequisites & Extensions

- PostgreSQL `19.0`
- Extension `pgcrypto` (trusted extension; created by `V1` and declared in `SOMNISENSE_SCHEMA_V1_V31.sql`)
- Roles required **before** restoring `SOMNISENSE_SCHEMA_V1_V31.sql`:
  - `somnisense_migrator`: `LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS` (owns schema and `SECURITY DEFINER` helpers)
  - `somnisense_app`: `LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS` (Spring Boot runtime role)

## 2. Bootstrap Fresh Disposable Database (Placeholder Credentials Only)

```sql
CREATE DATABASE somnisense_dev_local;

CREATE ROLE somnisense_migrator WITH LOGIN PASSWORD '<transient-migrator-password>' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS;
CREATE ROLE somnisense_app      WITH LOGIN PASSWORD '<transient-app-password>'      NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS;

REVOKE ALL ON DATABASE somnisense_dev_local FROM PUBLIC;
ALTER DATABASE somnisense_dev_local OWNER TO somnisense_migrator;
GRANT CONNECT ON DATABASE somnisense_dev_local TO somnisense_migrator, somnisense_app;
```

Connect to `somnisense_dev_local` as superuser:

```sql
ALTER SCHEMA public OWNER TO somnisense_migrator;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE, CREATE ON SCHEMA public TO somnisense_migrator;
GRANT USAGE ON SCHEMA public TO somnisense_app;
```

## 3. Option A — Flyway Migrations `V1`–`V31` (Authoritative Runtime Path)

Run Spring Boot once with `SPRING_FLYWAY_ENABLED=true`, `SOMNISENSE_MIGRATOR_USER=somnisense_migrator`, and `SOMNISENSE_MIGRATOR_PASSWORD=<transient>` on a fresh isolated database port (never protected `:5434`). Set `SPRING_FLYWAY_ENABLED=false` for normal runtime operation.

> **Important:** Always run Flyway under `somnisense_migrator`. Policies introduced in `V12`–`V31` reference `current_user = 'somnisense_migrator'` inside narrow `SECURITY DEFINER` helpers.

## 4. Option B — Schema-Only Restore (`SOMNISENSE_SCHEMA_V1_V31.sql`)

```powershell
psql -h 127.0.0.1 -p <disposable-port> -U postgres -d somnisense_dev_local -v ON_ERROR_STOP=1 -f docs/architecture/database/SOMNISENSE_SCHEMA_V1_V31.sql
```

`SOMNISENSE_SCHEMA_V1_V31.sql` is a schema-only `pg_dump` export (zero data rows, zero passwords, omits `flyway_schema_history`). Use Option A when Flyway tracking is required.

## 5. Verify Roles & `38/38` `FORCE RLS`

```sql
SELECT rolname, rolsuper, rolbypassrls FROM pg_roles
WHERE rolname IN ('somnisense_migrator', 'somnisense_app') ORDER BY rolname;

SELECT count(*) AS total_tables,
       count(*) FILTER (WHERE relrowsecurity AND relforcerowsecurity) AS force_rls_tables
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public' AND c.relkind = 'r' AND c.relname <> 'flyway_schema_history';
-- Expected: total_tables = 38, force_rls_tables = 38
```
