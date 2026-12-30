# SOMNISENSE ADVANCED — Authoritative Database Schema Reference (`V1`–`V25`)

**Generated From:** Fresh isolated disposable **PostgreSQL 19.0** database migrated sequentially through `V1`–`V25` using `somnisense_migrator` (`NOSUPERUSER`, `NOBYPASSRLS`) on 2026-12-25.  
**Companion Artifacts:**
- Schema-only DDL export: [`database/SOMNISENSE_SCHEMA_V1_V25.sql`](database/SOMNISENSE_SCHEMA_V1_V25.sql) (`236,994` bytes, SHA-256 `df07daf13778a4527abc39b8c1e37c2d939891d2d187a2468f05b473b6247289`)
- Machine-readable catalog inventory: [`database/schema_inventory_v1_v25.json`](database/schema_inventory_v1_v25.json)
- Domain ER diagrams & logical relationships: [`database/DATABASE_RELATIONSHIP_MAP.md`](database/DATABASE_RELATIONSHIP_MAP.md)
- Setup, migration, restore & verification guide: [`database/README.md`](database/README.md)

> **Non-Clinical Research Prototype Notice:** SOMNISENSE ADVANCED is a research platform prototype. Zero patient records, synthetic test rows, passwords, or credentials are contained in this documentation package or the SQL schema export.

---

## 1. Snapshot Summary & Object Inventory

| Metric | Count | Notes |
|---|---:|---|
| PostgreSQL version | `19.0` | `PostgreSQL 19.0 on x86_64-windows, compiled by msvc-19.44.35230, 64-bit` |
| User schemas | `1` | `public` (owned by `somnisense_migrator`) |
| Non-built-in extensions | `1` | `pgcrypto` `1.4` (plus built-in `plpgsql` `1.0`) |
| Tables (`public`) | `29` | **All 29** have `ENABLE` + `FORCE ROW LEVEL SECURITY` |
| Views / Materialized views | `0` | None |
| Sequences | `1` | `audit_logs_audit_id_seq` |
| Columns | `343` | Across all 29 tables |
| Primary key constraints | `29` | One per table |
| Foreign key constraints | `53` | Includes composite same-session/patient/version FKs |
| Unique constraints | `15` | Plus additional partial unique indexes |
| Check constraints | `159` | Domain enums, bounds, SHA-256 hex, immutability invariants |
| Indexes (`public`) | `104` | Includes PK, unique, partial unique, and lookup indexes |
| User-defined functions | `37` | `9` `SECURITY DEFINER` (all pinned to `search_path=pg_catalog, public`) |
| Stored procedures | `0` | None |
| Triggers (non-internal) | `25` | Immutability, append-only, fencing, column guards, tenant-map sync |
| RLS-enabled / RLS-forced tables | `29` / `29` | 100% coverage across `public` tables |
| RLS policies | `103` | Permissive + restrictive tenant-isolation policies |

---

## 2. Roles, Permissions, Extensions & Tenant Isolation Architecture

### 2.1 Database Roles (`infra/postgres/init/01_init_roles.sh`)

| Role | Login | Superuser | Createdb | Createrole | Inherit | BypassRLS | Responsibility |
|---|---|---|---|---|---|---|---|
| `somnisense_app` | `True` | `False` | `False` | `False` | `False` | `False` | Runtime Spring Boot JDBC role. Subject to **all** `ENABLE/FORCE RLS` policies. |
| `somnisense_migrator` | `True` | `False` | `False` | `False` | `False` | `False` | Owns DB, schema `public`, tables, functions, and runs Flyway migrations & offline first-admin bootstrap. |

### 2.2 Extensions & Sequences

| Type | Name | Schema / Version | Owner / ACL |
|---|---|---|---|
| Extension | `pgcrypto` | `public` / `1.4` | Trusted extension (`pgcrypto` required by schema export) |
| Extension | `plpgsql` | `pg_catalog` / `1.0` | Trusted extension (`pgcrypto` required by schema export) |
| Sequence | `audit_logs_audit_id_seq` | `public` (`owner=somnisense_migrator`) | `{somnisense_migrator=rwU/somnisense_migrator,somnisense_app=rU/somnisense_migrator}` |

### 2.3 Transaction-Scoped RLS Context (GUCs)

The Spring Boot backend binds transaction-local PostgreSQL settings (`SET LOCAL` / `set_config(..., true)`) on every connection before executing application queries:
- Active tenant ID (`somnisense.tenant_id`)
- Active actor user UUID (`somnisense.user_id`)
- Active actor OIDC subject (`somnisense.actor_subject`)
- Active role set (`somnisense.actor_roles`, e.g., `ROLE_researcher_analyst`, `ROLE_clinician_reviewer`, `ROLE_system_admin`, `ROLE_patient`, `ROLE_system_worker`, `ROLE_portal_summary_reader`, `ROLE_worker_input_reader`, `ROLE_patient_link_resolver`)

With **no** context bound, `somnisense_app` sees **`0` rows** across all tenant/domain tables (verified directly on restored DB: `somnisense_app|0|0|0` for `patients`, `recording_sessions`, `clinical_reports`).

### 2.4 Notable Schema Nuances & Legacy / Out-of-Scope Objects

- **Dual asset tables (`stream_assets` vs. `study_asset_versions`):** `stream_assets` (V1) is preserved for legacy compatibility; `study_asset_versions` (V17–V19) is the **authoritative** immutable multi-file upload store. `prediction_run_asset_inputs` (V20) bridges inference runs to exact immutable versions (plus nullable `legacy_stream_asset_id`).
- **Dual tenant-mapping projections:** `patients.tenant_id` + `tenant_patient_links` and `recording_sessions.tenant_id` + `session_tenant_map` are kept synchronized by `AFTER INSERT` `SECURITY DEFINER` triggers (`trg_patients_sync_tenant_link`, `trg_recording_sessions_sync_tenant_map`) to keep RLS dependency graphs strictly acyclic.
- **Superseded `SECURITY DEFINER` overload:** `internal_resolve_released_patient_recipient(p_patient_id uuid)` (V24) remains in `pg_proc` but has `EXECUTE` revoked from `PUBLIC` and `somnisense_app` (`V25`). Only the 3-argument `STABLE` V25 overload is callable by `somnisense_app`.
- **Legacy / simulator-guarded artifacts:** `SYNTHETIC_SIM` cohort origin and `ADV_SIM_*` pseudonym guard trigger (`trg_patient_user_links_non_synthetic`) are preserved in the schema; simulator workers remain out of scope for Release 1 clinical workflows.
- **Known application-query caveat (verified post-P7):** `V16` removed `ROLE_system_admin` from `patients_select`; see [`../engineering/verification/P7_EXTERNAL_DEPENDENCY_ACCEPTANCE_REPORT.md`](../engineering/verification/P7_EXTERNAL_DEPENDENCY_ACCEPTANCE_REPORT.md) for the `GET /api/v1/admin/assignments` `JOIN FETCH s.patient` defect.

---

## 3. Complete Table-by-Table Data Dictionary (29 Tables, 343 Columns)

### 1. Multi-Tenancy, Identity & OIDC BFF Sessions

#### `tenants`

Multi-tenant organization registry defining tenant slugs, display names, and lifecycle status (`ACTIVE`/`SUSPENDED`).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `6`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `tenant_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_slug` | `text` | NOT NULL | — |
| 3 | `display_name` | `text` | NOT NULL | — |
| 4 | `tenant_status` | `text` | NOT NULL | `'ACTIVE'::text` |
| 5 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 6 | `updated_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `tenants_tenant_slug_check` | `CHECK` | `CHECK ((tenant_slug ~ '^[a-z0-9][a-z0-9_-]{1,63}$'::text))` | — |
| `tenants_tenant_status_check` | `CHECK` | `CHECK ((tenant_status = ANY (ARRAY['ACTIVE'::text, 'SUSPENDED'::text])))` | — |
| `tenants_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `tenants_display_name_not_null` | `n` | `NOT NULL display_name` | — |
| `tenants_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `tenants_tenant_slug_not_null` | `n` | `NOT NULL tenant_slug` | — |
| `tenants_tenant_status_not_null` | `n` | `NOT NULL tenant_status` | — |
| `tenants_updated_at_not_null` | `n` | `NOT NULL updated_at` | — |
| `tenants_pkey` | `PRIMARY KEY` | `PRIMARY KEY (tenant_id)` | — |
| `tenants_tenant_slug_key` | `UNIQUE` | `UNIQUE (tenant_slug)` | — |

**Indexes:**

- `tenants_pkey`: `CREATE UNIQUE INDEX tenants_pkey ON public.tenants USING btree (tenant_id)`
- `tenants_tenant_slug_key`: `CREATE UNIQUE INDEX tenants_tenant_slug_key ON public.tenants USING btree (tenant_slug)`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `tenants_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `has_somnisense_role('ROLE_system_admin'::text)` |
| `tenants_migrator_release_recipient_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) AND has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = current_somnisense_tenant_id()) AND (tenant_status = 'ACTIVE'::text))` | — |
| `tenants_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_system_admin'::text) OR (tenant_id = current_somnisense_tenant_id()) OR (has_somnisense_role('ROLE_system_recovery'::text) AND (tenant_status = 'ACTIVE'::text)) OR (has_somnisense_role('ROLE_auth_resolver'::text) AND (EXISTS ( SELECT 1    FROM (tenant_memberships tm      JOIN users u ON ((u.user_id = tm.user_id)))   WHERE ((tm.tenant_id = tenants.tenant_id) AND (u.oidc_issuer = current_somnisense_auth_issuer()) AND (u.oidc_subject = current_somnisense_auth_subject()))))))` | — |
| `tenants_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_system_admin'::text)` | `has_somnisense_role('ROLE_system_admin'::text)` |

---

#### `users`

Canonical OIDC-backed user identities keyed by `(oidc_issuer, oidc_subject)` with lifecycle status (`PENDING_ACTIVATION`/`ACTIVE`/`SUSPENDED`/`DEACTIVATED`).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `10`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `user_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `oidc_issuer` | `text` | NOT NULL | — |
| 3 | `oidc_subject` | `text` | NOT NULL | — |
| 4 | `display_name` | `text` | NULL | — |
| 5 | `email` | `text` | NULL | — |
| 6 | `account_status` | `text` | NOT NULL | — |
| 7 | `activated_at` | `timestamp with time zone` | NULL | — |
| 8 | `suspended_at` | `timestamp with time zone` | NULL | — |
| 9 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 10 | `updated_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `users_account_status_check` | `CHECK` | `CHECK ((account_status = ANY (ARRAY['PENDING_ACTIVATION'::text, 'ACTIVE'::text, 'SUSPENDED'::text])))` | — |
| `users_oidc_issuer_check` | `CHECK` | `CHECK ((length(btrim(oidc_issuer)) > 0))` | — |
| `users_oidc_subject_check` | `CHECK` | `CHECK ((length(btrim(oidc_subject)) > 0))` | — |
| `users_account_status_not_null` | `n` | `NOT NULL account_status` | — |
| `users_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `users_oidc_issuer_not_null` | `n` | `NOT NULL oidc_issuer` | — |
| `users_oidc_subject_not_null` | `n` | `NOT NULL oidc_subject` | — |
| `users_updated_at_not_null` | `n` | `NOT NULL updated_at` | — |
| `users_user_id_not_null` | `n` | `NOT NULL user_id` | — |
| `users_pkey` | `PRIMARY KEY` | `PRIMARY KEY (user_id)` | — |
| `users_oidc_issuer_oidc_subject_key` | `UNIQUE` | `UNIQUE (oidc_issuer, oidc_subject)` | — |

**Indexes:**

- `idx_users_account_status`: `CREATE INDEX idx_users_account_status ON public.users USING btree (account_status)`
- `users_oidc_issuer_oidc_subject_key`: `CREATE UNIQUE INDEX users_oidc_issuer_oidc_subject_key ON public.users USING btree (oidc_issuer, oidc_subject)`
- `users_pkey`: `CREATE UNIQUE INDEX users_pkey ON public.users USING btree (user_id)`

**RLS Policies (`5`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `users_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `((has_somnisense_role('ROLE_auth_resolver'::text) AND (oidc_issuer = current_somnisense_auth_issuer()) AND (oidc_subject = current_somnisense_auth_subject()) AND (account_status = 'PENDING_ACTIVATION'::text) AND (activated_at IS NULL) AND (suspended_at IS NULL)) OR (has_somnisense_role('ROLE_local_dev_provisioner'::text) AND (oidc_issuer = 'somnisense-local-dev'::text) AND (oidc_subject = current_somnisense_auth_subject())) OR has_somnisense_role('ROLE_system_admin'::text))` |
| `users_migrator_definer_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) AND (pg_trigger_depth() > 0))` | — |
| `users_migrator_release_recipient_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) AND has_somnisense_role('ROLE_clinician_reviewer'::text) AND (account_status = 'ACTIVE'::text) AND (EXISTS ( SELECT 1    FROM ((patient_user_links pul      JOIN recording_sessions rs ON ((rs.patient_id = pul.patient_id)))      JOIN session_reviewer_assignments sra ON ((sra.session_id = rs.session_id)))   WHERE ((pul.user_id = users.user_id) AND (pul.link_status = 'ACTIVE'::text) AND internal_patient_in_active_tenant(pul.patient_id) AND (rs.tenant_id = current_somnisense_tenant_id()) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))` | — |
| `users_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_system_admin'::text) OR (user_id = current_somnisense_user_id()) OR ((has_somnisense_role('ROLE_auth_resolver'::text) OR has_somnisense_role('ROLE_local_dev_provisioner'::text)) AND (oidc_issuer = current_somnisense_auth_issuer()) AND (oidc_subject = current_somnisense_auth_subject())))` | — |
| `users_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_system_admin'::text)` | `has_somnisense_role('ROLE_system_admin'::text)` |

---

#### `platform_roles`

Platform-wide role grants (e.g., `system_admin`) separate from tenant-scoped roles.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `4`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arwd/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `platform_role_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `user_id` | `uuid` | NOT NULL | — |
| 3 | `role_name` | `text` | NOT NULL | — |
| 4 | `granted_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `platform_roles_role_name_check` | `CHECK` | `CHECK ((role_name = 'system_admin'::text))` | — |
| `platform_roles_user_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `platform_roles_granted_at_not_null` | `n` | `NOT NULL granted_at` | — |
| `platform_roles_platform_role_id_not_null` | `n` | `NOT NULL platform_role_id` | — |
| `platform_roles_role_name_not_null` | `n` | `NOT NULL role_name` | — |
| `platform_roles_user_id_not_null` | `n` | `NOT NULL user_id` | — |
| `platform_roles_pkey` | `PRIMARY KEY` | `PRIMARY KEY (platform_role_id)` | — |
| `platform_roles_user_id_role_name_key` | `UNIQUE` | `UNIQUE (user_id, role_name)` | — |

**Indexes:**

- `platform_roles_pkey`: `CREATE UNIQUE INDEX platform_roles_pkey ON public.platform_roles USING btree (platform_role_id)`
- `platform_roles_user_id_role_name_key`: `CREATE UNIQUE INDEX platform_roles_user_id_role_name_key ON public.platform_roles USING btree (user_id, role_name)`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `platform_roles_delete` | `PERMISSIVE` | `DELETE` | `public` | `has_somnisense_role('ROLE_system_admin'::text)` | — |
| `platform_roles_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_local_dev_provisioner'::text))` |
| `platform_roles_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_system_admin'::text) OR (user_id = current_somnisense_user_id()) OR (has_somnisense_role('ROLE_auth_resolver'::text) AND (EXISTS ( SELECT 1    FROM users u   WHERE ((u.user_id = platform_roles.user_id) AND (u.oidc_issuer = current_somnisense_auth_issuer()) AND (u.oidc_subject = current_somnisense_auth_subject()))))))` | — |
| `platform_roles_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_system_admin'::text)` | `has_somnisense_role('ROLE_system_admin'::text)` |

---

#### `tenant_memberships`

Tenant-scoped role grants (`researcher_analyst`, `clinician_reviewer`, `patient`) with lifecycle status and active-tenant enforcement.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `7`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arwd/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `membership_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `user_id` | `uuid` | NOT NULL | — |
| 4 | `tenant_role` | `text` | NOT NULL | — |
| 5 | `membership_status` | `text` | NOT NULL | `'ACTIVE'::text` |
| 6 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 7 | `updated_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `tenant_memberships_membership_status_check` | `CHECK` | `CHECK ((membership_status = ANY (ARRAY['ACTIVE'::text, 'SUSPENDED'::text])))` | — |
| `tenant_memberships_tenant_role_check` | `CHECK` | `CHECK ((tenant_role = ANY (ARRAY['researcher_analyst'::text, 'clinician_reviewer'::text, 'ml_operator'::text, 'patient'::text])))` | — |
| `tenant_memberships_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `tenant_memberships_user_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `tenant_memberships_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `tenant_memberships_membership_id_not_null` | `n` | `NOT NULL membership_id` | — |
| `tenant_memberships_membership_status_not_null` | `n` | `NOT NULL membership_status` | — |
| `tenant_memberships_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `tenant_memberships_tenant_role_not_null` | `n` | `NOT NULL tenant_role` | — |
| `tenant_memberships_updated_at_not_null` | `n` | `NOT NULL updated_at` | — |
| `tenant_memberships_user_id_not_null` | `n` | `NOT NULL user_id` | — |
| `tenant_memberships_pkey` | `PRIMARY KEY` | `PRIMARY KEY (membership_id)` | — |
| `tenant_memberships_tenant_id_user_id_tenant_role_key` | `UNIQUE` | `UNIQUE (tenant_id, user_id, tenant_role)` | — |

**Indexes:**

- `idx_tenant_memberships_tenant_role`: `CREATE INDEX idx_tenant_memberships_tenant_role ON public.tenant_memberships USING btree (tenant_id, tenant_role, membership_status)`
- `idx_tenant_memberships_user_status`: `CREATE INDEX idx_tenant_memberships_user_status ON public.tenant_memberships USING btree (user_id, membership_status)`
- `tenant_memberships_pkey`: `CREATE UNIQUE INDEX tenant_memberships_pkey ON public.tenant_memberships USING btree (membership_id)`
- `tenant_memberships_tenant_id_user_id_tenant_role_key`: `CREATE UNIQUE INDEX tenant_memberships_tenant_id_user_id_tenant_role_key ON public.tenant_memberships USING btree (tenant_id, user_id, tenant_role)`

**RLS Policies (`6`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `tenant_memberships_delete` | `PERMISSIVE` | `DELETE` | `public` | `has_somnisense_role('ROLE_system_admin'::text)` | — |
| `tenant_memberships_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_system_admin'::text) OR (has_somnisense_role('ROLE_local_dev_provisioner'::text) AND (tenant_id = current_somnisense_tenant_id())))` |
| `tenant_memberships_migrator_definer_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) AND (pg_trigger_depth() > 0))` | — |
| `tenant_memberships_migrator_release_recipient_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) AND has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = current_somnisense_tenant_id()) AND (tenant_role = 'patient'::text) AND (membership_status = 'ACTIVE'::text) AND (EXISTS ( SELECT 1    FROM ((patient_user_links pul      JOIN recording_sessions rs ON ((rs.patient_id = pul.patient_id)))      JOIN session_reviewer_assignments sra ON ((sra.session_id = rs.session_id)))   WHERE ((pul.user_id = tenant_memberships.user_id) AND (pul.link_status = 'ACTIVE'::text) AND internal_patient_in_active_tenant(pul.patient_id) AND (rs.tenant_id = current_somnisense_tenant_id()) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))` | — |
| `tenant_memberships_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_system_admin'::text) OR (user_id = current_somnisense_user_id()) OR (has_somnisense_role('ROLE_auth_resolver'::text) AND (EXISTS ( SELECT 1    FROM users u   WHERE ((u.user_id = tenant_memberships.user_id) AND (u.oidc_issuer = current_somnisense_auth_issuer()) AND (u.oidc_subject = current_somnisense_auth_subject()))))) OR (has_somnisense_role('ROLE_local_dev_provisioner'::text) AND (tenant_id = current_somnisense_tenant_id())))` | — |
| `tenant_memberships_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_system_admin'::text)` | `has_somnisense_role('ROLE_system_admin'::text)` |

---

#### `spring_session`

Spring Session JDBC backing table storing authenticated BFF HTTP session metadata (`SOMNISENSE_SESSION`).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `7`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arwd/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `primary_id` | `character(36)` | NOT NULL | — |
| 2 | `session_id` | `character(36)` | NOT NULL | — |
| 3 | `creation_time` | `bigint` | NOT NULL | — |
| 4 | `last_access_time` | `bigint` | NOT NULL | — |
| 5 | `max_inactive_interval` | `integer` | NOT NULL | — |
| 6 | `expiry_time` | `bigint` | NOT NULL | — |
| 7 | `principal_name` | `character varying(512)` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `spring_session_creation_time_not_null` | `n` | `NOT NULL creation_time` | — |
| `spring_session_expiry_time_not_null` | `n` | `NOT NULL expiry_time` | — |
| `spring_session_last_access_time_not_null` | `n` | `NOT NULL last_access_time` | — |
| `spring_session_max_inactive_interval_not_null` | `n` | `NOT NULL max_inactive_interval` | — |
| `spring_session_primary_id_not_null` | `n` | `NOT NULL primary_id` | — |
| `spring_session_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `spring_session_pk` | `PRIMARY KEY` | `PRIMARY KEY (primary_id)` | — |

**Indexes:**

- `spring_session_ix1`: `CREATE UNIQUE INDEX spring_session_ix1 ON public.spring_session USING btree (session_id)`
- `spring_session_ix2`: `CREATE INDEX spring_session_ix2 ON public.spring_session USING btree (expiry_time)`
- `spring_session_ix3`: `CREATE INDEX spring_session_ix3 ON public.spring_session USING btree (principal_name)`
- `spring_session_pk`: `CREATE UNIQUE INDEX spring_session_pk ON public.spring_session USING btree (primary_id)`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `spring_session_delete` | `PERMISSIVE` | `DELETE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `spring_session_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `has_somnisense_role('ROLE_bff_session_store'::text)` |
| `spring_session_select` | `PERMISSIVE` | `SELECT` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `spring_session_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | `has_somnisense_role('ROLE_bff_session_store'::text)` |

---

#### `spring_session_attributes`

Serialized Spring Session attributes linked to `spring_session.primary_id` with `ON DELETE CASCADE`.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `3`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arwd/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_primary_id` | `character(36)` | NOT NULL | — |
| 2 | `attribute_name` | `character varying(200)` | NOT NULL | — |
| 3 | `attribute_bytes` | `bytea` | NOT NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `spring_session_attributes_fk` | `FOREIGN KEY` | `FOREIGN KEY (session_primary_id) REFERENCES spring_session(primary_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `spring_session_attributes_attribute_bytes_not_null` | `n` | `NOT NULL attribute_bytes` | — |
| `spring_session_attributes_attribute_name_not_null` | `n` | `NOT NULL attribute_name` | — |
| `spring_session_attributes_session_primary_id_not_null` | `n` | `NOT NULL session_primary_id` | — |
| `spring_session_attributes_pk` | `PRIMARY KEY` | `PRIMARY KEY (session_primary_id, attribute_name)` | — |

**Indexes:**

- `spring_session_attributes_ix1`: `CREATE INDEX spring_session_attributes_ix1 ON public.spring_session_attributes USING btree (session_primary_id)`
- `spring_session_attributes_pk`: `CREATE UNIQUE INDEX spring_session_attributes_pk ON public.spring_session_attributes USING btree (session_primary_id, attribute_name)`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `spring_session_attributes_delete` | `PERMISSIVE` | `DELETE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `spring_session_attributes_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `has_somnisense_role('ROLE_bff_session_store'::text)` |
| `spring_session_attributes_select` | `PERMISSIVE` | `SELECT` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `spring_session_attributes_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | `has_somnisense_role('ROLE_bff_session_store'::text)` |

---

#### `oauth2_authorized_client`

Spring Security `JdbcOAuth2AuthorizedClientService` persistence for OIDC access/refresh tokens per principal.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `10`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arwd/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `client_registration_id` | `character varying(100)` | NOT NULL | — |
| 2 | `principal_name` | `character varying(512)` | NOT NULL | — |
| 3 | `access_token_type` | `character varying(100)` | NOT NULL | — |
| 4 | `access_token_value` | `bytea` | NOT NULL | — |
| 5 | `access_token_issued_at` | `timestamp with time zone` | NOT NULL | — |
| 6 | `access_token_expires_at` | `timestamp with time zone` | NOT NULL | — |
| 7 | `access_token_scopes` | `character varying(1000)` | NULL | `NULL::character varying` |
| 8 | `refresh_token_value` | `bytea` | NULL | — |
| 9 | `refresh_token_issued_at` | `timestamp with time zone` | NULL | — |
| 10 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `oauth2_authorized_client_access_token_expires_at_not_null` | `n` | `NOT NULL access_token_expires_at` | — |
| `oauth2_authorized_client_access_token_issued_at_not_null` | `n` | `NOT NULL access_token_issued_at` | — |
| `oauth2_authorized_client_access_token_type_not_null` | `n` | `NOT NULL access_token_type` | — |
| `oauth2_authorized_client_access_token_value_not_null` | `n` | `NOT NULL access_token_value` | — |
| `oauth2_authorized_client_client_registration_id_not_null` | `n` | `NOT NULL client_registration_id` | — |
| `oauth2_authorized_client_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `oauth2_authorized_client_principal_name_not_null` | `n` | `NOT NULL principal_name` | — |
| `oauth2_authorized_client_pk` | `PRIMARY KEY` | `PRIMARY KEY (client_registration_id, principal_name)` | — |

**Indexes:**

- `oauth2_authorized_client_pk`: `CREATE UNIQUE INDEX oauth2_authorized_client_pk ON public.oauth2_authorized_client USING btree (client_registration_id, principal_name)`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `oauth2_authorized_client_delete` | `PERMISSIVE` | `DELETE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `oauth2_authorized_client_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `has_somnisense_role('ROLE_bff_session_store'::text)` |
| `oauth2_authorized_client_select` | `PERMISSIVE` | `SELECT` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `oauth2_authorized_client_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | `has_somnisense_role('ROLE_bff_session_store'::text)` |

---

#### `oidc_provider_sessions`

Persistent correlation between Spring BFF `client_session_id` and Keycloak `(oidc_issuer, oidc_subject, oidc_session_id)` for back-channel/admin revocation.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `13`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arwd/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `client_session_id` | `character varying(255)` | NOT NULL | — |
| 2 | `oidc_issuer` | `character varying(512)` | NOT NULL | — |
| 3 | `oidc_subject` | `character varying(255)` | NOT NULL | — |
| 4 | `oidc_session_id` | `character varying(255)` | NULL | — |
| 5 | `oidc_audiences_json` | `text` | NOT NULL | — |
| 6 | `principal_name` | `character varying(512)` | NOT NULL | — |
| 7 | `authorities_json` | `text` | NOT NULL | — |
| 8 | `id_token_value` | `text` | NOT NULL | — |
| 9 | `id_token_issued_at` | `timestamp with time zone` | NOT NULL | — |
| 10 | `id_token_expires_at` | `timestamp with time zone` | NULL | — |
| 11 | `id_token_claims_json` | `text` | NOT NULL | — |
| 12 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 13 | `expires_at` | `timestamp with time zone` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `oidc_provider_sessions_authorities_json_not_null` | `n` | `NOT NULL authorities_json` | — |
| `oidc_provider_sessions_client_session_id_not_null` | `n` | `NOT NULL client_session_id` | — |
| `oidc_provider_sessions_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `oidc_provider_sessions_id_token_claims_json_not_null` | `n` | `NOT NULL id_token_claims_json` | — |
| `oidc_provider_sessions_id_token_issued_at_not_null` | `n` | `NOT NULL id_token_issued_at` | — |
| `oidc_provider_sessions_id_token_value_not_null` | `n` | `NOT NULL id_token_value` | — |
| `oidc_provider_sessions_oidc_audiences_json_not_null` | `n` | `NOT NULL oidc_audiences_json` | — |
| `oidc_provider_sessions_oidc_issuer_not_null` | `n` | `NOT NULL oidc_issuer` | — |
| `oidc_provider_sessions_oidc_subject_not_null` | `n` | `NOT NULL oidc_subject` | — |
| `oidc_provider_sessions_principal_name_not_null` | `n` | `NOT NULL principal_name` | — |
| `oidc_provider_sessions_pkey` | `PRIMARY KEY` | `PRIMARY KEY (client_session_id)` | — |

**Indexes:**

- `idx_oidc_provider_sessions_expires_at`: `CREATE INDEX idx_oidc_provider_sessions_expires_at ON public.oidc_provider_sessions USING btree (expires_at)`
- `idx_oidc_provider_sessions_iss_sid`: `CREATE INDEX idx_oidc_provider_sessions_iss_sid ON public.oidc_provider_sessions USING btree (oidc_issuer, oidc_session_id)`
- `idx_oidc_provider_sessions_iss_sub`: `CREATE INDEX idx_oidc_provider_sessions_iss_sub ON public.oidc_provider_sessions USING btree (oidc_issuer, oidc_subject)`
- `idx_oidc_provider_sessions_principal`: `CREATE INDEX idx_oidc_provider_sessions_principal ON public.oidc_provider_sessions USING btree (principal_name)`
- `oidc_provider_sessions_pkey`: `CREATE UNIQUE INDEX oidc_provider_sessions_pkey ON public.oidc_provider_sessions USING btree (client_session_id)`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `oidc_provider_sessions_delete` | `PERMISSIVE` | `DELETE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `oidc_provider_sessions_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `has_somnisense_role('ROLE_bff_session_store'::text)` |
| `oidc_provider_sessions_select` | `PERMISSIVE` | `SELECT` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | — |
| `oidc_provider_sessions_update` | `PERMISSIVE` | `UPDATE` | `public` | `has_somnisense_role('ROLE_bff_session_store'::text)` | `has_somnisense_role('ROLE_bff_session_store'::text)` |

---

### 2. Patient Registry, Linking & Consent

#### `patients`

Tenant-scoped pseudonymized patient registry (`ADV_*` format, cohort origin, attribution, non-PII metadata).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `10`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `patient_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `patient_pseudonym` | `text` | NOT NULL | — |
| 3 | `cohort_origin` | `text` | NOT NULL | — |
| 4 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 5 | `tenant_id` | `uuid` | NULL | — |
| 6 | `display_label` | `text` | NULL | — |
| 7 | `external_mrn` | `text` | NULL | — |
| 8 | `notes_summary` | `text` | NULL | — |
| 9 | `updated_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 10 | `updated_by_subject` | `text` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_patients_cohort_origin` | `CHECK` | `CHECK ((cohort_origin = ANY (ARRAY['APSAA_V2'::text, 'SCIENCEDB_19070'::text, 'MESA'::text, 'UCDDB'::text, 'OSASUD'::text, 'SYNTHETIC_SIM'::text])))` | — |
| `chk_patients_display_label_len` | `CHECK` | `CHECK (((display_label IS NULL) OR (char_length(display_label) <= 160)))` | — |
| `chk_patients_external_mrn_len` | `CHECK` | `CHECK (((external_mrn IS NULL) OR (char_length(external_mrn) <= 64)))` | — |
| `chk_patients_notes_summary_len` | `CHECK` | `CHECK (((notes_summary IS NULL) OR (char_length(notes_summary) <= 1000)))` | — |
| `chk_patients_synthetic_pseudonym_binding` | `CHECK` | `CHECK (((cohort_origin = 'SYNTHETIC_SIM'::text) = (patient_pseudonym ~ '^ADV_SIM_[0-9]{4,}$'::text)))` | — |
| `chk_patients_updated_by_subject_len` | `CHECK` | `CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255)))` | — |
| `patients_patient_pseudonym_check` | `CHECK` | `CHECK ((patient_pseudonym ~ '^ADV_[A-Z]+_[0-9]{4,}$'::text))` | — |
| `patients_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `patients_cohort_origin_not_null` | `n` | `NOT NULL cohort_origin` | — |
| `patients_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `patients_patient_id_not_null` | `n` | `NOT NULL patient_id` | — |
| `patients_patient_pseudonym_not_null` | `n` | `NOT NULL patient_pseudonym` | — |
| `patients_updated_at_not_null` | `n` | `NOT NULL updated_at` | — |
| `patients_pkey` | `PRIMARY KEY` | `PRIMARY KEY (patient_id)` | — |

**Indexes:**

- `idx_patients_tenant`: `CREATE INDEX idx_patients_tenant ON public.patients USING btree (tenant_id)`
- `idx_patients_tenant_created_at`: `CREATE INDEX idx_patients_tenant_created_at ON public.patients USING btree (tenant_id, created_at DESC)`
- `patients_pkey`: `CREATE UNIQUE INDEX patients_pkey ON public.patients USING btree (patient_id)`
- `uq_patients_null_tenant_pseudonym`: `CREATE UNIQUE INDEX uq_patients_null_tenant_pseudonym ON public.patients USING btree (patient_pseudonym) WHERE (tenant_id IS NULL)`
- `uq_patients_tenant_external_mrn`: `CREATE UNIQUE INDEX uq_patients_tenant_external_mrn ON public.patients USING btree (tenant_id, external_mrn) WHERE ((tenant_id IS NOT NULL) AND (external_mrn IS NOT NULL))`
- `uq_patients_tenant_pseudonym`: `CREATE UNIQUE INDEX uq_patients_tenant_pseudonym ON public.patients USING btree (tenant_id, patient_pseudonym) WHERE (tenant_id IS NOT NULL)`

**Triggers:**

- `trg_patients_sync_tenant_link`: `CREATE TRIGGER trg_patients_sync_tenant_link AFTER INSERT ON public.patients FOR EACH ROW EXECUTE FUNCTION sync_patient_tenant_link_after_insert()`

**RLS Policies (`7`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `patients_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text))` |
| `patients_migrator_definer_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) AND (pg_trigger_depth() > 0))` | — |
| `patients_restrictive_tenant_insert` | `RESTRICTIVE` | `INSERT` | `public` | — | `((tenant_id IS NOT NULL) AND (tenant_id = current_somnisense_tenant_id()))` |
| `patients_restrictive_tenant_select` | `RESTRICTIVE` | `SELECT` | `public` | `((tenant_id = current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND internal_patient_in_active_tenant(patient_id)))` | — |
| `patients_restrictive_tenant_update` | `RESTRICTIVE` | `UPDATE` | `public` | `((tenant_id = current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND internal_patient_in_active_tenant(patient_id)))` | `((tenant_id = current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND internal_patient_in_active_tenant(patient_id)))` |
| `patients_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR has_somnisense_role('ROLE_worker_input_reader'::text) OR has_somnisense_role('ROLE_patient_link_resolver'::text) OR (has_somnisense_role('ROLE_portal_summary_reader'::text) AND (EXISTS ( SELECT 1    FROM patient_user_links pul   WHERE ((pul.patient_id = patients.patient_id) AND (pul.user_id = current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text))))))` | — |
| `patients_update` | `PERMISSIVE` | `UPDATE` | `public` | `(has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text))` | `(has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text))` |

---

#### `tenant_patient_links`

Canonical internal RLS tenant-mapping projection for `patients`, maintained by `trg_patients_sync_tenant_link` to keep RLS policies acyclic.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `4`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=r/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `link_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `patient_id` | `uuid` | NOT NULL | — |
| 4 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `tenant_patient_links_patient_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `tenant_patient_links_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `tenant_patient_links_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `tenant_patient_links_link_id_not_null` | `n` | `NOT NULL link_id` | — |
| `tenant_patient_links_patient_id_not_null` | `n` | `NOT NULL patient_id` | — |
| `tenant_patient_links_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `tenant_patient_links_pkey` | `PRIMARY KEY` | `PRIMARY KEY (link_id)` | — |
| `tenant_patient_links_patient_id_key` | `UNIQUE` | `UNIQUE (patient_id)` | — |

**Indexes:**

- `idx_tenant_patient_links_tenant`: `CREATE INDEX idx_tenant_patient_links_tenant ON public.tenant_patient_links USING btree (tenant_id)`
- `tenant_patient_links_patient_id_key`: `CREATE UNIQUE INDEX tenant_patient_links_patient_id_key ON public.tenant_patient_links USING btree (patient_id)`
- `tenant_patient_links_pkey`: `CREATE UNIQUE INDEX tenant_patient_links_pkey ON public.tenant_patient_links USING btree (link_id)`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `tenant_patient_links_insert_trigger_only` | `PERMISSIVE` | `INSERT` | `public` | — | `(CURRENT_USER = 'somnisense_migrator'::name)` |
| `tenant_patient_links_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) OR ((tenant_id = current_somnisense_tenant_id()) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR has_somnisense_role('ROLE_worker_input_reader'::text) OR has_somnisense_role('ROLE_patient_link_resolver'::text))))` | — |

---

#### `patient_user_links`

Links a patient portal `users` account to a non-synthetic `patients` row (1:1 active partial unique indexes enforced in V13).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `6`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `link_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `patient_id` | `uuid` | NOT NULL | — |
| 3 | `user_id` | `uuid` | NOT NULL | — |
| 4 | `link_status` | `text` | NOT NULL | `'ACTIVE'::text` |
| 5 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 6 | `updated_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `patient_user_links_link_status_check` | `CHECK` | `CHECK ((link_status = ANY (ARRAY['ACTIVE'::text, 'REVOKED'::text])))` | — |
| `patient_user_links_patient_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `patient_user_links_user_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `patient_user_links_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `patient_user_links_link_id_not_null` | `n` | `NOT NULL link_id` | — |
| `patient_user_links_link_status_not_null` | `n` | `NOT NULL link_status` | — |
| `patient_user_links_patient_id_not_null` | `n` | `NOT NULL patient_id` | — |
| `patient_user_links_updated_at_not_null` | `n` | `NOT NULL updated_at` | — |
| `patient_user_links_user_id_not_null` | `n` | `NOT NULL user_id` | — |
| `patient_user_links_pkey` | `PRIMARY KEY` | `PRIMARY KEY (link_id)` | — |
| `patient_user_links_patient_id_user_id_key` | `UNIQUE` | `UNIQUE (patient_id, user_id)` | — |

**Indexes:**

- `idx_patient_user_links_user`: `CREATE INDEX idx_patient_user_links_user ON public.patient_user_links USING btree (user_id, link_status)`
- `patient_user_links_patient_id_user_id_key`: `CREATE UNIQUE INDEX patient_user_links_patient_id_user_id_key ON public.patient_user_links USING btree (patient_id, user_id)`
- `patient_user_links_pkey`: `CREATE UNIQUE INDEX patient_user_links_pkey ON public.patient_user_links USING btree (link_id)`
- `uq_patient_user_links_one_active_per_patient`: `CREATE UNIQUE INDEX uq_patient_user_links_one_active_per_patient ON public.patient_user_links USING btree (patient_id) WHERE (link_status = 'ACTIVE'::text)`
- `uq_patient_user_links_one_active_per_user`: `CREATE UNIQUE INDEX uq_patient_user_links_one_active_per_user ON public.patient_user_links USING btree (user_id) WHERE (link_status = 'ACTIVE'::text)`

**Triggers:**

- `trg_patient_user_links_non_synthetic`: `CREATE TRIGGER trg_patient_user_links_non_synthetic BEFORE INSERT OR UPDATE ON public.patient_user_links FOR EACH ROW EXECUTE FUNCTION enforce_patient_user_link_non_synthetic()`

**RLS Policies (`3`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `patient_user_links_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_system_admin'::text) AND internal_patient_in_active_tenant(patient_id))` |
| `patient_user_links_select` | `PERMISSIVE` | `SELECT` | `public` | `(((has_somnisense_role('ROLE_patient'::text) OR has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (user_id = current_somnisense_user_id()) AND (link_status = 'ACTIVE'::text) AND internal_patient_in_active_tenant(patient_id)) OR (internal_patient_in_active_tenant(patient_id) AND (has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text))))` | — |
| `patient_user_links_update` | `PERMISSIVE` | `UPDATE` | `public` | `(has_somnisense_role('ROLE_system_admin'::text) AND internal_patient_in_active_tenant(patient_id))` | `(has_somnisense_role('ROLE_system_admin'::text) AND internal_patient_in_active_tenant(patient_id))` |

---

#### `patient_consent_events`

Append-only, immutable patient consent ledger (`PORTAL_SUMMARY_READ` grants and withdrawals).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `10`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `consent_event_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `patient_id` | `uuid` | NOT NULL | — |
| 4 | `user_id` | `uuid` | NOT NULL | — |
| 5 | `consent_scope` | `text` | NOT NULL | — |
| 6 | `event_type` | `text` | NOT NULL | — |
| 7 | `policy_version` | `text` | NOT NULL | — |
| 8 | `actor_subject` | `text` | NOT NULL | — |
| 9 | `request_id` | `uuid` | NULL | — |
| 10 | `occurred_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `patient_consent_events_actor_subject_check` | `CHECK` | `CHECK ((length(btrim(actor_subject)) > 0))` | — |
| `patient_consent_events_consent_scope_check` | `CHECK` | `CHECK ((consent_scope = 'PORTAL_SUMMARY_READ'::text))` | — |
| `patient_consent_events_event_type_check` | `CHECK` | `CHECK ((event_type = ANY (ARRAY['GRANTED'::text, 'WITHDRAWN'::text])))` | — |
| `patient_consent_events_policy_version_check` | `CHECK` | `CHECK ((length(btrim(policy_version)) > 0))` | — |
| `patient_consent_events_patient_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `patient_consent_events_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `patient_consent_events_user_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `patient_consent_events_actor_subject_not_null` | `n` | `NOT NULL actor_subject` | — |
| `patient_consent_events_consent_event_id_not_null` | `n` | `NOT NULL consent_event_id` | — |
| `patient_consent_events_consent_scope_not_null` | `n` | `NOT NULL consent_scope` | — |
| `patient_consent_events_event_type_not_null` | `n` | `NOT NULL event_type` | — |
| `patient_consent_events_occurred_at_not_null` | `n` | `NOT NULL occurred_at` | — |
| `patient_consent_events_patient_id_not_null` | `n` | `NOT NULL patient_id` | — |
| `patient_consent_events_policy_version_not_null` | `n` | `NOT NULL policy_version` | — |
| `patient_consent_events_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `patient_consent_events_user_id_not_null` | `n` | `NOT NULL user_id` | — |
| `patient_consent_events_pkey` | `PRIMARY KEY` | `PRIMARY KEY (consent_event_id)` | — |

**Indexes:**

- `idx_patient_consent_events_lookup`: `CREATE INDEX idx_patient_consent_events_lookup ON public.patient_consent_events USING btree (tenant_id, patient_id, user_id, consent_scope, occurred_at DESC, consent_event_id DESC)`
- `idx_patient_consent_events_user`: `CREATE INDEX idx_patient_consent_events_user ON public.patient_consent_events USING btree (user_id, occurred_at DESC)`
- `patient_consent_events_pkey`: `CREATE UNIQUE INDEX patient_consent_events_pkey ON public.patient_consent_events USING btree (consent_event_id)`

**Triggers:**

- `trg_patient_consent_events_immutable`: `CREATE TRIGGER trg_patient_consent_events_immutable BEFORE DELETE OR UPDATE ON public.patient_consent_events FOR EACH ROW EXECUTE FUNCTION reject_patient_consent_mutation()`
- `trg_patient_consent_events_invariants`: `CREATE TRIGGER trg_patient_consent_events_invariants BEFORE INSERT ON public.patient_consent_events FOR EACH ROW EXECUTE FUNCTION enforce_patient_consent_event_invariants()`
- `trg_patient_consent_events_no_truncate`: `CREATE TRIGGER trg_patient_consent_events_no_truncate BEFORE TRUNCATE ON public.patient_consent_events FOR EACH STATEMENT EXECUTE FUNCTION reject_patient_consent_mutation()`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `patient_consent_events_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(((has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text)) AND internal_patient_in_active_tenant(patient_id) AND (actor_subject = current_somnisense_actor_subject())) OR (has_somnisense_role('ROLE_patient'::text) AND (event_type = 'WITHDRAWN'::text) AND (user_id = current_somnisense_user_id()) AND (actor_subject = current_somnisense_actor_subject()) AND (EXISTS ( SELECT 1    FROM patient_user_links pul   WHERE ((pul.patient_id = patient_consent_events.patient_id) AND (pul.user_id = current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text) AND internal_patient_in_active_tenant(pul.patient_id))))))` |
| `patient_consent_events_restrictive_tenant_insert` | `RESTRICTIVE` | `INSERT` | `public` | — | `((tenant_id IS NOT NULL) AND (tenant_id = current_somnisense_tenant_id()))` |
| `patient_consent_events_restrictive_tenant_select` | `RESTRICTIVE` | `SELECT` | `public` | `(tenant_id = current_somnisense_tenant_id())` | — |
| `patient_consent_events_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR ((has_somnisense_role('ROLE_patient'::text) OR has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (user_id = current_somnisense_user_id()) AND (EXISTS ( SELECT 1    FROM patient_user_links pul   WHERE ((pul.patient_id = patient_consent_events.patient_id) AND (pul.user_id = current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text) AND internal_patient_in_active_tenant(pul.patient_id))))))` | — |

---

### 3. Studies / Recording Sessions & Assignments

#### `recording_sessions`

Core sleep-study/session aggregate holding patient link, sync contract, finalization state, P2 study metadata, and P4 clinical workflow state.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `30`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `patient_id` | `uuid` | NOT NULL | — |
| 3 | `owner_subject` | `text` | NOT NULL | — |
| 4 | `lifecycle_status` | `text` | NOT NULL | — |
| 5 | `sync_contract` | `text` | NOT NULL | — |
| 6 | `sync_slope` | `double precision` | NULL | — |
| 7 | `sync_intercept_s` | `double precision` | NULL | — |
| 8 | `duration_seconds` | `double precision` | NOT NULL | — |
| 9 | `purge_due_at` | `timestamp with time zone` | NULL | — |
| 10 | `purged_at` | `timestamp with time zone` | NULL | — |
| 11 | `ingested_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 12 | `finalized_at` | `timestamp with time zone` | NULL | — |
| 13 | `tenant_id` | `uuid` | NULL | — |
| 14 | `study_title` | `text` | NULL | — |
| 15 | `study_type` | `text` | NOT NULL | `'OVERNIGHT_PSG'::text` |
| 16 | `recording_started_at` | `timestamp with time zone` | NULL | — |
| 17 | `recording_ended_at` | `timestamp with time zone` | NULL | — |
| 18 | `recording_timezone` | `text` | NULL | — |
| 19 | `device_metadata_json` | `jsonb` | NOT NULL | `'{}'::jsonb` |
| 20 | `study_notes` | `text` | NULL | — |
| 21 | `clinical_workflow_status` | `text` | NOT NULL | `'DRAFT'::text` |
| 22 | `idempotency_key` | `text` | NULL | — |
| 23 | `updated_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 24 | `updated_by_subject` | `text` | NULL | — |
| 25 | `workflow_version` | `integer` | NOT NULL | `0` |
| 26 | `clinical_review_submitted_at` | `timestamp with time zone` | NULL | — |
| 27 | `clinical_review_submitted_by` | `text` | NULL | — |
| 28 | `clinical_assigned_doctor_subject` | `text` | NULL | — |
| 29 | `clinical_status_updated_at` | `timestamp with time zone` | NULL | — |
| 30 | `clinical_status_updated_by` | `text` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_recording_sessions_finalized_after_ingested` | `CHECK` | `CHECK (((finalized_at IS NULL) OR (finalized_at >= ingested_at)))` | — |
| `chk_recording_sessions_purge_after_ingest` | `CHECK` | `CHECK (((purged_at IS NULL) OR (purged_at >= ingested_at)))` | — |
| `chk_rs_clin_doctor_len` | `CHECK` | `CHECK (((clinical_assigned_doctor_subject IS NULL) OR (char_length(clinical_assigned_doctor_subject) <= 255)))` | — |
| `chk_rs_clin_submitted_by_len` | `CHECK` | `CHECK (((clinical_review_submitted_by IS NULL) OR (char_length(clinical_review_submitted_by) <= 255)))` | — |
| `chk_rs_clin_updated_by_len` | `CHECK` | `CHECK (((clinical_status_updated_by IS NULL) OR (char_length(clinical_status_updated_by) <= 255)))` | — |
| `chk_rs_clinical_workflow_status` | `CHECK` | `CHECK ((clinical_workflow_status = ANY (ARRAY['DRAFT'::text, 'UPLOADED'::text, 'SUBMITTED_FOR_PROCESSING'::text, 'AWAITING_DOCTOR_REVIEW'::text, 'UNDER_REVIEW'::text, 'IN_REVIEW'::text, 'RETURNED_FOR_CORRECTION'::text, 'RESUBMITTED'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text, 'RELEASED'::text])))` | — |
| `chk_rs_idempotency_key_len` | `CHECK` | `CHECK (((idempotency_key IS NULL) OR (char_length(idempotency_key) <= 128)))` | — |
| `chk_rs_recording_range` | `CHECK` | `CHECK (((recording_ended_at IS NULL) OR (recording_started_at IS NULL) OR (recording_ended_at >= recording_started_at)))` | — |
| `chk_rs_recording_tz_len` | `CHECK` | `CHECK (((recording_timezone IS NULL) OR (char_length(recording_timezone) <= 64)))` | — |
| `chk_rs_study_notes_len` | `CHECK` | `CHECK (((study_notes IS NULL) OR (char_length(study_notes) <= 2000)))` | — |
| `chk_rs_study_title_len` | `CHECK` | `CHECK (((study_title IS NULL) OR (char_length(study_title) <= 160)))` | — |
| `chk_rs_study_type` | `CHECK` | `CHECK ((study_type = ANY (ARRAY['OVERNIGHT_PSG'::text, 'HOME_SLEEP_TEST'::text, 'RESPIRATORY_AUDIO_SCREEN'::text, 'RESEARCH_PROTOCOL'::text])))` | — |
| `chk_rs_updated_by_len` | `CHECK` | `CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255)))` | — |
| `chk_rs_workflow_version_nonneg` | `CHECK` | `CHECK ((workflow_version >= 0))` | — |
| `recording_sessions_duration_seconds_check` | `CHECK` | `CHECK ((duration_seconds >= (0.0)::double precision))` | — |
| `recording_sessions_lifecycle_status_check` | `CHECK` | `CHECK ((lifecycle_status = ANY (ARRAY['CREATED'::text, 'UPLOADING'::text, 'STREAM_VALIDATED'::text, 'SYNC_AUDITED'::text, 'READY'::text, 'FAILED'::text, 'ARCHIVED'::text])))` | — |
| `recording_sessions_sync_contract_check` | `CHECK` | `CHECK ((sync_contract = ANY (ARRAY['CONTRACT_A_RETROSPECTIVE'::text, 'CONTRACT_B_STREAMING'::text, 'UNSYNCHRONIZED'::text])))` | — |
| `recording_sessions_sync_slope_check` | `CHECK` | `CHECK (((sync_slope IS NULL) OR (sync_slope > (0.0)::double precision)))` | — |
| `recording_sessions_patient_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `recording_sessions_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `recording_sessions_clinical_workflow_status_not_null` | `n` | `NOT NULL clinical_workflow_status` | — |
| `recording_sessions_device_metadata_json_not_null` | `n` | `NOT NULL device_metadata_json` | — |
| `recording_sessions_duration_seconds_not_null` | `n` | `NOT NULL duration_seconds` | — |
| `recording_sessions_ingested_at_not_null` | `n` | `NOT NULL ingested_at` | — |
| `recording_sessions_lifecycle_status_not_null` | `n` | `NOT NULL lifecycle_status` | — |
| `recording_sessions_owner_subject_not_null` | `n` | `NOT NULL owner_subject` | — |
| `recording_sessions_patient_id_not_null` | `n` | `NOT NULL patient_id` | — |
| `recording_sessions_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `recording_sessions_study_type_not_null` | `n` | `NOT NULL study_type` | — |
| `recording_sessions_sync_contract_not_null` | `n` | `NOT NULL sync_contract` | — |
| `recording_sessions_updated_at_not_null` | `n` | `NOT NULL updated_at` | — |
| `recording_sessions_workflow_version_not_null` | `n` | `NOT NULL workflow_version` | — |
| `recording_sessions_pkey` | `PRIMARY KEY` | `PRIMARY KEY (session_id)` | — |
| `uq_recording_sessions_session_patient` | `UNIQUE` | `UNIQUE (session_id, patient_id)` | — |

**Indexes:**

- `idx_recording_sessions_finalized_at`: `CREATE INDEX idx_recording_sessions_finalized_at ON public.recording_sessions USING btree (finalized_at) WHERE (finalized_at IS NOT NULL)`
- `idx_recording_sessions_owner_status`: `CREATE INDEX idx_recording_sessions_owner_status ON public.recording_sessions USING btree (owner_subject, lifecycle_status)`
- `idx_recording_sessions_patient`: `CREATE INDEX idx_recording_sessions_patient ON public.recording_sessions USING btree (patient_id)`
- `idx_recording_sessions_purge_due`: `CREATE INDEX idx_recording_sessions_purge_due ON public.recording_sessions USING btree (purge_due_at) WHERE (purged_at IS NULL)`
- `idx_recording_sessions_tenant`: `CREATE INDEX idx_recording_sessions_tenant ON public.recording_sessions USING btree (tenant_id)`
- `idx_rs_clinical_workflow_status`: `CREATE INDEX idx_rs_clinical_workflow_status ON public.recording_sessions USING btree (tenant_id, clinical_workflow_status, clinical_status_updated_at DESC)`
- `recording_sessions_pkey`: `CREATE UNIQUE INDEX recording_sessions_pkey ON public.recording_sessions USING btree (session_id)`
- `uq_recording_sessions_session_patient`: `CREATE UNIQUE INDEX uq_recording_sessions_session_patient ON public.recording_sessions USING btree (session_id, patient_id)`
- `uq_recording_sessions_tenant_owner_idem`: `CREATE UNIQUE INDEX uq_recording_sessions_tenant_owner_idem ON public.recording_sessions USING btree (tenant_id, owner_subject, idempotency_key) WHERE ((tenant_id IS NOT NULL) AND (idempotency_key IS NOT NULL))`

**Triggers:**

- `trg_recording_sessions_immutable_finalized`: `CREATE TRIGGER trg_recording_sessions_immutable_finalized BEFORE UPDATE ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION enforce_finalized_recording_immutability()`
- `trg_recording_sessions_sync_tenant_map`: `CREATE TRIGGER trg_recording_sessions_sync_tenant_map AFTER INSERT ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION sync_recording_session_tenant_map_after_insert()`
- `trg_recording_sessions_worker_column_guards`: `CREATE TRIGGER trg_recording_sessions_worker_column_guards BEFORE UPDATE ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION enforce_recording_session_role_column_guards()`
- `trg_rs_clinician_column_guards`: `CREATE TRIGGER trg_rs_clinician_column_guards BEFORE UPDATE ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION enforce_clinician_workflow_column_guards()`

**RLS Policies (`7`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `recording_sessions_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(((has_somnisense_role('ROLE_researcher_analyst'::text) AND (owner_subject = current_somnisense_actor_subject())) OR has_somnisense_role('ROLE_system_admin'::text)) AND internal_patient_in_active_tenant(patient_id))` |
| `recording_sessions_restrictive_tenant_insert` | `RESTRICTIVE` | `INSERT` | `public` | — | `((tenant_id IS NOT NULL) AND (tenant_id = current_somnisense_tenant_id()))` |
| `recording_sessions_restrictive_tenant_select` | `RESTRICTIVE` | `SELECT` | `public` | `((tenant_id = current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND internal_session_in_active_tenant(session_id)))` | — |
| `recording_sessions_restrictive_tenant_update` | `RESTRICTIVE` | `UPDATE` | `public` | `((tenant_id = current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND internal_session_in_active_tenant(session_id)))` | `((tenant_id = current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND internal_session_in_active_tenant(session_id)))` |
| `recording_sessions_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_system_worker'::text) OR has_somnisense_role('ROLE_worker_input_reader'::text) OR (has_somnisense_role('ROLE_portal_summary_reader'::text) AND (EXISTS ( SELECT 1    FROM patient_user_links pul   WHERE ((pul.patient_id = recording_sessions.patient_id) AND (pul.user_id = current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text))))) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = recording_sessions.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject()))))))` | — |
| `recording_sessions_update` | `PERMISSIVE` | `UPDATE` | `public` | `((has_somnisense_role('ROLE_researcher_analyst'::text) AND (owner_subject = current_somnisense_actor_subject())) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_system_worker'::text))` | `(((has_somnisense_role('ROLE_researcher_analyst'::text) AND (owner_subject = current_somnisense_actor_subject())) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_system_worker'::text)) AND internal_patient_in_active_tenant(patient_id))` |
| `recording_sessions_update_clinician_workflow` | `PERMISSIVE` | `UPDATE` | `public` | `(has_somnisense_role('ROLE_clinician_reviewer'::text) AND internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = recording_sessions.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))` | `(has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = current_somnisense_tenant_id()) AND internal_patient_in_active_tenant(patient_id) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = recording_sessions.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))` |

---

#### `session_tenant_map`

Internal RLS tenant-mapping projection for `recording_sessions`, maintained by `trg_recording_sessions_sync_tenant_map`.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `3`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=r/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_id` | `uuid` | NOT NULL | — |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `mapped_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `session_tenant_map_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `session_tenant_map_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `session_tenant_map_mapped_at_not_null` | `n` | `NOT NULL mapped_at` | — |
| `session_tenant_map_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `session_tenant_map_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `session_tenant_map_pkey` | `PRIMARY KEY` | `PRIMARY KEY (session_id)` | — |

**Indexes:**

- `idx_session_tenant_map_tenant`: `CREATE INDEX idx_session_tenant_map_tenant ON public.session_tenant_map USING btree (tenant_id)`
- `session_tenant_map_pkey`: `CREATE UNIQUE INDEX session_tenant_map_pkey ON public.session_tenant_map USING btree (session_id)`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `session_tenant_map_insert_trigger_only` | `PERMISSIVE` | `INSERT` | `public` | — | `(CURRENT_USER = 'somnisense_migrator'::name)` |
| `session_tenant_map_select` | `PERMISSIVE` | `SELECT` | `public` | `((CURRENT_USER = 'somnisense_migrator'::name) OR ((tenant_id = current_somnisense_tenant_id()) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text))))` | — |

---

#### `session_owner_user_map`

Maps `recording_sessions.session_id` to its owning `users.user_id` for FK-enforced owner resolution.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `3`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_id` | `uuid` | NOT NULL | — |
| 2 | `owner_user_id` | `uuid` | NOT NULL | — |
| 3 | `mapped_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `session_owner_user_map_owner_user_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (owner_user_id) REFERENCES users(user_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `session_owner_user_map_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `session_owner_user_map_mapped_at_not_null` | `n` | `NOT NULL mapped_at` | — |
| `session_owner_user_map_owner_user_id_not_null` | `n` | `NOT NULL owner_user_id` | — |
| `session_owner_user_map_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `session_owner_user_map_pkey` | `PRIMARY KEY` | `PRIMARY KEY (session_id)` | — |

**Indexes:**

- `idx_session_owner_user_map_owner`: `CREATE INDEX idx_session_owner_user_map_owner ON public.session_owner_user_map USING btree (owner_user_id)`
- `session_owner_user_map_pkey`: `CREATE UNIQUE INDEX session_owner_user_map_pkey ON public.session_owner_user_map USING btree (session_id)`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `session_owner_user_map_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` |
| `session_owner_user_map_select` | `PERMISSIVE` | `SELECT` | `public` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` | — |

---

#### `session_reviewer_assignments`

Delegates clinician review access for a `recording_sessions` row to a `reviewer_subject` (OIDC subject string).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `4`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arwd/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `assignment_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NOT NULL | — |
| 3 | `reviewer_subject` | `text` | NOT NULL | — |
| 4 | `assigned_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `session_reviewer_assignments_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `session_reviewer_assignments_assigned_at_not_null` | `n` | `NOT NULL assigned_at` | — |
| `session_reviewer_assignments_assignment_id_not_null` | `n` | `NOT NULL assignment_id` | — |
| `session_reviewer_assignments_reviewer_subject_not_null` | `n` | `NOT NULL reviewer_subject` | — |
| `session_reviewer_assignments_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `session_reviewer_assignments_pkey` | `PRIMARY KEY` | `PRIMARY KEY (assignment_id)` | — |
| `session_reviewer_assignments_session_id_reviewer_subject_key` | `UNIQUE` | `UNIQUE (session_id, reviewer_subject)` | — |

**Indexes:**

- `idx_session_reviewer_subject`: `CREATE INDEX idx_session_reviewer_subject ON public.session_reviewer_assignments USING btree (reviewer_subject)`
- `session_reviewer_assignments_pkey`: `CREATE UNIQUE INDEX session_reviewer_assignments_pkey ON public.session_reviewer_assignments USING btree (assignment_id)`
- `session_reviewer_assignments_session_id_reviewer_subject_key`: `CREATE UNIQUE INDEX session_reviewer_assignments_session_id_reviewer_subject_key ON public.session_reviewer_assignments USING btree (session_id, reviewer_subject)`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `session_reviewer_assignments_delete` | `PERMISSIVE` | `DELETE` | `public` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` | — |
| `session_reviewer_assignments_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` |
| `session_reviewer_assignments_select` | `PERMISSIVE` | `SELECT` | `public` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (reviewer_subject = current_somnisense_actor_subject()))))` | — |
| `session_reviewer_assignments_update` | `PERMISSIVE` | `UPDATE` | `public` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` |

---

### 4. Recording Assets & Immutable Versioning

#### `stream_assets`

Legacy single-file physiological recording asset records (V1). Coexists with authoritative P2 `study_asset_versions`.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `8`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `asset_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NOT NULL | — |
| 3 | `stream_kind` | `text` | NOT NULL | — |
| 4 | `storage_uri` | `text` | NOT NULL | — |
| 5 | `sha256_hex` | `character(64)` | NOT NULL | — |
| 6 | `byte_size` | `bigint` | NOT NULL | — |
| 7 | `sample_rate_hz` | `integer` | NOT NULL | — |
| 8 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_stream_assets_logical_key_only` | `CHECK` | `CHECK (((storage_uri !~ '^(/\|[A-Za-z]:\|\\\\\|file:\|https?:\|s3:)'::text) AND (storage_uri !~ '\.\.'::text)))` | — |
| `stream_assets_byte_size_check` | `CHECK` | `CHECK ((byte_size > 0))` | — |
| `stream_assets_sample_rate_hz_check` | `CHECK` | `CHECK ((sample_rate_hz > 0))` | — |
| `stream_assets_sha256_hex_check` | `CHECK` | `CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text))` | — |
| `stream_assets_stream_kind_check` | `CHECK` | `CHECK ((stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))` | — |
| `stream_assets_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `stream_assets_asset_id_not_null` | `n` | `NOT NULL asset_id` | — |
| `stream_assets_byte_size_not_null` | `n` | `NOT NULL byte_size` | — |
| `stream_assets_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `stream_assets_sample_rate_hz_not_null` | `n` | `NOT NULL sample_rate_hz` | — |
| `stream_assets_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `stream_assets_sha256_hex_not_null` | `n` | `NOT NULL sha256_hex` | — |
| `stream_assets_storage_uri_not_null` | `n` | `NOT NULL storage_uri` | — |
| `stream_assets_stream_kind_not_null` | `n` | `NOT NULL stream_kind` | — |
| `stream_assets_pkey` | `PRIMARY KEY` | `PRIMARY KEY (asset_id)` | — |
| `stream_assets_session_id_stream_kind_key` | `UNIQUE` | `UNIQUE (session_id, stream_kind)` | — |

**Indexes:**

- `stream_assets_pkey`: `CREATE UNIQUE INDEX stream_assets_pkey ON public.stream_assets USING btree (asset_id)`
- `stream_assets_session_id_stream_kind_key`: `CREATE UNIQUE INDEX stream_assets_session_id_stream_kind_key ON public.stream_assets USING btree (session_id, stream_kind)`

**Triggers:**

- `trg_stream_assets_reject_finalized_session`: `CREATE TRIGGER trg_stream_assets_reject_finalized_session BEFORE INSERT OR DELETE OR UPDATE ON public.stream_assets FOR EACH ROW EXECUTE FUNCTION reject_finalized_stream_asset_mutation()`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `stream_assets_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(clinical_session_readable(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` |
| `stream_assets_select` | `PERMISSIVE` | `SELECT` | `public` | `(clinical_session_readable(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_worker_input_reader'::text)))` | — |

---

#### `study_asset_versions`

Authoritative P2 immutable multi-file recording asset versions with SHA-256 checksums, detection/mapping/validation metadata, and supersession lineage.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `31`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `asset_version_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `session_id` | `uuid` | NOT NULL | — |
| 4 | `stream_kind` | `text` | NULL | — |
| 5 | `logical_channel_key` | `text` | NOT NULL | — |
| 6 | `version_number` | `integer` | NOT NULL | — |
| 7 | `asset_role` | `text` | NOT NULL | `'ORIGINAL'::text` |
| 8 | `source_asset_version_id` | `uuid` | NULL | — |
| 9 | `supersedes_version_id` | `uuid` | NULL | — |
| 10 | `transformation_provenance_json` | `jsonb` | NOT NULL | `'{}'::jsonb` |
| 11 | `original_filename` | `text` | NOT NULL | — |
| 12 | `storage_uri` | `text` | NOT NULL | — |
| 13 | `sha256_hex` | `character(64)` | NOT NULL | — |
| 14 | `byte_size` | `bigint` | NOT NULL | — |
| 15 | `detected_format` | `text` | NOT NULL | — |
| 16 | `detection_confidence` | `text` | NOT NULL | — |
| 17 | `detection_evidence_json` | `jsonb` | NOT NULL | `'{}'::jsonb` |
| 18 | `mapping_status` | `text` | NOT NULL | — |
| 19 | `sample_rate_hz` | `integer` | NULL | — |
| 20 | `duration_seconds` | `double precision` | NULL | — |
| 21 | `audio_channels` | `integer` | NULL | — |
| 22 | `recording_coverage_start_s` | `double precision` | NULL | — |
| 23 | `recording_coverage_end_s` | `double precision` | NULL | — |
| 24 | `clock_timezone` | `text` | NULL | — |
| 25 | `clock_uncertainty_note` | `text` | NULL | — |
| 26 | `validation_status` | `text` | NOT NULL | — |
| 27 | `validation_findings_json` | `jsonb` | NOT NULL | `'[]'::jsonb` |
| 28 | `upload_idempotency_key` | `text` | NULL | — |
| 29 | `uploaded_by_subject` | `text` | NOT NULL | — |
| 30 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 31 | `is_current` | `boolean` | NOT NULL | `true` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_sav_coverage_range` | `CHECK` | `CHECK (((recording_coverage_end_s IS NULL) OR (recording_coverage_start_s IS NULL) OR (recording_coverage_end_s >= recording_coverage_start_s)))` | — |
| `chk_sav_derived_requires_source` | `CHECK` | `CHECK (((asset_role <> 'DERIVED'::text) OR (source_asset_version_id IS NOT NULL)))` | — |
| `study_asset_versions_asset_role_check` | `CHECK` | `CHECK ((asset_role = ANY (ARRAY['ORIGINAL'::text, 'DERIVED'::text])))` | — |
| `study_asset_versions_audio_channels_check` | `CHECK` | `CHECK (((audio_channels IS NULL) OR (audio_channels > 0)))` | — |
| `study_asset_versions_byte_size_check` | `CHECK` | `CHECK ((byte_size > 0))` | — |
| `study_asset_versions_clock_timezone_check` | `CHECK` | `CHECK (((clock_timezone IS NULL) OR (char_length(clock_timezone) <= 64)))` | — |
| `study_asset_versions_clock_uncertainty_note_check` | `CHECK` | `CHECK (((clock_uncertainty_note IS NULL) OR (char_length(clock_uncertainty_note) <= 500)))` | — |
| `study_asset_versions_detected_format_check` | `CHECK` | `CHECK ((detected_format = ANY (ARRAY['WAV_PCM16'::text, 'WAV_OTHER'::text, 'CSV'::text, 'JSON'::text, 'UNKNOWN'::text])))` | — |
| `study_asset_versions_detection_confidence_check` | `CHECK` | `CHECK ((detection_confidence = ANY (ARRAY['HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'AMBIGUOUS'::text, 'MANUAL'::text, 'UNSUPPORTED'::text])))` | — |
| `study_asset_versions_duration_seconds_check` | `CHECK` | `CHECK (((duration_seconds IS NULL) OR (duration_seconds >= (0.0)::double precision)))` | — |
| `study_asset_versions_logical_channel_key_check` | `CHECK` | `CHECK (((char_length(logical_channel_key) >= 1) AND (char_length(logical_channel_key) <= 128)))` | — |
| `study_asset_versions_mapping_status_check` | `CHECK` | `CHECK ((mapping_status = ANY (ARRAY['AUTO_MAPPED'::text, 'NEEDS_MAPPING'::text, 'USER_CONFIRMED'::text, 'REJECTED'::text, 'UNSUPPORTED'::text])))` | — |
| `study_asset_versions_original_filename_check` | `CHECK` | `CHECK (((char_length(original_filename) >= 1) AND (char_length(original_filename) <= 255)))` | — |
| `study_asset_versions_sample_rate_hz_check` | `CHECK` | `CHECK (((sample_rate_hz IS NULL) OR (sample_rate_hz > 0)))` | — |
| `study_asset_versions_sha256_hex_check` | `CHECK` | `CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text))` | — |
| `study_asset_versions_storage_uri_check` | `CHECK` | `CHECK (((char_length(storage_uri) >= 1) AND (char_length(storage_uri) <= 512)))` | — |
| `study_asset_versions_stream_kind_check` | `CHECK` | `CHECK (((stream_kind IS NULL) OR (stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text]))))` | — |
| `study_asset_versions_upload_idempotency_key_check` | `CHECK` | `CHECK (((upload_idempotency_key IS NULL) OR (char_length(upload_idempotency_key) <= 128)))` | — |
| `study_asset_versions_uploaded_by_subject_check` | `CHECK` | `CHECK (((char_length(uploaded_by_subject) >= 1) AND (char_length(uploaded_by_subject) <= 255)))` | — |
| `study_asset_versions_validation_status_check` | `CHECK` | `CHECK ((validation_status = ANY (ARRAY['PASS'::text, 'WARNING'::text, 'ERROR'::text, 'UNKNOWN'::text])))` | — |
| `study_asset_versions_version_number_check` | `CHECK` | `CHECK ((version_number >= 1))` | — |
| `fk_sav_session_source_version` | `FOREIGN KEY` | `FOREIGN KEY (session_id, source_asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `fk_sav_session_supersedes_version` | `FOREIGN KEY` | `FOREIGN KEY (session_id, supersedes_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `study_asset_versions_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `study_asset_versions_source_asset_version_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (source_asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `study_asset_versions_supersedes_version_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (supersedes_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `study_asset_versions_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `study_asset_versions_asset_role_not_null` | `n` | `NOT NULL asset_role` | — |
| `study_asset_versions_asset_version_id_not_null` | `n` | `NOT NULL asset_version_id` | — |
| `study_asset_versions_byte_size_not_null` | `n` | `NOT NULL byte_size` | — |
| `study_asset_versions_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `study_asset_versions_detected_format_not_null` | `n` | `NOT NULL detected_format` | — |
| `study_asset_versions_detection_confidence_not_null` | `n` | `NOT NULL detection_confidence` | — |
| `study_asset_versions_detection_evidence_json_not_null` | `n` | `NOT NULL detection_evidence_json` | — |
| `study_asset_versions_is_current_not_null` | `n` | `NOT NULL is_current` | — |
| `study_asset_versions_logical_channel_key_not_null` | `n` | `NOT NULL logical_channel_key` | — |
| `study_asset_versions_mapping_status_not_null` | `n` | `NOT NULL mapping_status` | — |
| `study_asset_versions_original_filename_not_null` | `n` | `NOT NULL original_filename` | — |
| `study_asset_versions_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `study_asset_versions_sha256_hex_not_null` | `n` | `NOT NULL sha256_hex` | — |
| `study_asset_versions_storage_uri_not_null` | `n` | `NOT NULL storage_uri` | — |
| `study_asset_versions_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `study_asset_versions_transformation_provenance_json_not_null` | `n` | `NOT NULL transformation_provenance_json` | — |
| `study_asset_versions_uploaded_by_subject_not_null` | `n` | `NOT NULL uploaded_by_subject` | — |
| `study_asset_versions_validation_findings_json_not_null` | `n` | `NOT NULL validation_findings_json` | — |
| `study_asset_versions_validation_status_not_null` | `n` | `NOT NULL validation_status` | — |
| `study_asset_versions_version_number_not_null` | `n` | `NOT NULL version_number` | — |
| `study_asset_versions_pkey` | `PRIMARY KEY` | `PRIMARY KEY (asset_version_id)` | — |
| `study_asset_versions_session_id_logical_channel_key_version_key` | `UNIQUE` | `UNIQUE (session_id, logical_channel_key, version_number)` | — |

**Indexes:**

- `idx_sav_session_current`: `CREATE INDEX idx_sav_session_current ON public.study_asset_versions USING btree (session_id, is_current, created_at DESC)`
- `idx_sav_tenant_session`: `CREATE INDEX idx_sav_tenant_session ON public.study_asset_versions USING btree (tenant_id, session_id)`
- `study_asset_versions_pkey`: `CREATE UNIQUE INDEX study_asset_versions_pkey ON public.study_asset_versions USING btree (asset_version_id)`
- `study_asset_versions_session_id_logical_channel_key_version_key`: `CREATE UNIQUE INDEX study_asset_versions_session_id_logical_channel_key_version_key ON public.study_asset_versions USING btree (session_id, logical_channel_key, version_number)`
- `uq_sav_session_asset_version`: `CREATE UNIQUE INDEX uq_sav_session_asset_version ON public.study_asset_versions USING btree (session_id, asset_version_id)`
- `uq_sav_session_channel_current`: `CREATE UNIQUE INDEX uq_sav_session_channel_current ON public.study_asset_versions USING btree (session_id, logical_channel_key) WHERE (is_current = true)`
- `uq_sav_session_upload_idem`: `CREATE UNIQUE INDEX uq_sav_session_upload_idem ON public.study_asset_versions USING btree (session_id, upload_idempotency_key) WHERE (upload_idempotency_key IS NOT NULL)`

**Triggers:**

- `trg_sav_reject_finalized_session`: `CREATE TRIGGER trg_sav_reject_finalized_session BEFORE INSERT OR UPDATE ON public.study_asset_versions FOR EACH ROW EXECUTE FUNCTION reject_finalized_p2_asset_mutation()`
- `trg_study_asset_versions_immutable`: `CREATE TRIGGER trg_study_asset_versions_immutable BEFORE DELETE OR UPDATE ON public.study_asset_versions FOR EACH ROW EXECUTE FUNCTION enforce_study_asset_version_immutability()`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `sav_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_in_active_tenant(session_id) AND internal_session_owned_by_actor(session_id) AND (uploaded_by_subject = current_somnisense_actor_subject()))` |
| `sav_restrictive_tenant` | `RESTRICTIVE` | `ALL` | `public` | `(tenant_id = current_somnisense_tenant_id())` | `(tenant_id = current_somnisense_tenant_id())` |
| `sav_select` | `PERMISSIVE` | `SELECT` | `public` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_worker_input_reader'::text) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = study_asset_versions.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))))` | — |
| `sav_update` | `PERMISSIVE` | `UPDATE` | `public` | `(has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_in_active_tenant(session_id) AND internal_session_owned_by_actor(session_id))` | `(has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_in_active_tenant(session_id) AND internal_session_owned_by_actor(session_id))` |

---

#### `asset_mapping_decisions`

Append-only audit trail of clinician/staff channel-mapping decisions bound to `(session_id, asset_version_id)`.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `13`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `decision_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `session_id` | `uuid` | NOT NULL | — |
| 4 | `asset_version_id` | `uuid` | NOT NULL | — |
| 5 | `prior_stream_kind` | `text` | NULL | — |
| 6 | `assigned_stream_kind` | `text` | NOT NULL | — |
| 7 | `timestamp_column` | `text` | NULL | — |
| 8 | `measurement_column` | `text` | NULL | — |
| 9 | `timezone_override` | `text` | NULL | — |
| 10 | `decision_source` | `text` | NOT NULL | — |
| 11 | `rationale` | `text` | NULL | — |
| 12 | `decided_by_subject` | `text` | NOT NULL | — |
| 13 | `decided_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `asset_mapping_decisions_assigned_stream_kind_check` | `CHECK` | `CHECK ((assigned_stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))` | — |
| `asset_mapping_decisions_decided_by_subject_check` | `CHECK` | `CHECK (((char_length(decided_by_subject) >= 1) AND (char_length(decided_by_subject) <= 255)))` | — |
| `asset_mapping_decisions_decision_source_check` | `CHECK` | `CHECK ((decision_source = ANY (ARRAY['AUTO_DETECTED'::text, 'USER_CONFIRMED'::text, 'USER_CORRECTED'::text])))` | — |
| `asset_mapping_decisions_measurement_column_check` | `CHECK` | `CHECK (((measurement_column IS NULL) OR (char_length(measurement_column) <= 128)))` | — |
| `asset_mapping_decisions_rationale_check` | `CHECK` | `CHECK (((rationale IS NULL) OR (char_length(rationale) <= 500)))` | — |
| `asset_mapping_decisions_timestamp_column_check` | `CHECK` | `CHECK (((timestamp_column IS NULL) OR (char_length(timestamp_column) <= 128)))` | — |
| `asset_mapping_decisions_timezone_override_check` | `CHECK` | `CHECK (((timezone_override IS NULL) OR (char_length(timezone_override) <= 64)))` | — |
| `asset_mapping_decisions_asset_version_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `asset_mapping_decisions_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `asset_mapping_decisions_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `fk_amd_session_asset_version` | `FOREIGN KEY` | `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `asset_mapping_decisions_asset_version_id_not_null` | `n` | `NOT NULL asset_version_id` | — |
| `asset_mapping_decisions_assigned_stream_kind_not_null` | `n` | `NOT NULL assigned_stream_kind` | — |
| `asset_mapping_decisions_decided_at_not_null` | `n` | `NOT NULL decided_at` | — |
| `asset_mapping_decisions_decided_by_subject_not_null` | `n` | `NOT NULL decided_by_subject` | — |
| `asset_mapping_decisions_decision_id_not_null` | `n` | `NOT NULL decision_id` | — |
| `asset_mapping_decisions_decision_source_not_null` | `n` | `NOT NULL decision_source` | — |
| `asset_mapping_decisions_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `asset_mapping_decisions_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `asset_mapping_decisions_pkey` | `PRIMARY KEY` | `PRIMARY KEY (decision_id)` | — |

**Indexes:**

- `asset_mapping_decisions_pkey`: `CREATE UNIQUE INDEX asset_mapping_decisions_pkey ON public.asset_mapping_decisions USING btree (decision_id)`
- `idx_amd_asset_version`: `CREATE INDEX idx_amd_asset_version ON public.asset_mapping_decisions USING btree (asset_version_id, decided_at DESC)`
- `idx_amd_session`: `CREATE INDEX idx_amd_session ON public.asset_mapping_decisions USING btree (session_id, decided_at DESC)`

**Triggers:**

- `trg_amd_reject_finalized_session`: `CREATE TRIGGER trg_amd_reject_finalized_session BEFORE INSERT ON public.asset_mapping_decisions FOR EACH ROW EXECUTE FUNCTION reject_finalized_p2_asset_mutation()`
- `trg_asset_mapping_decisions_append_only`: `CREATE TRIGGER trg_asset_mapping_decisions_append_only BEFORE DELETE OR UPDATE ON public.asset_mapping_decisions FOR EACH ROW EXECUTE FUNCTION reject_asset_mapping_decision_mutation()`

**RLS Policies (`3`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `amd_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_in_active_tenant(session_id) AND internal_session_owned_by_actor(session_id) AND (decided_by_subject = current_somnisense_actor_subject()))` |
| `amd_restrictive_tenant` | `RESTRICTIVE` | `ALL` | `public` | `(tenant_id = current_somnisense_tenant_id())` | `(tenant_id = current_somnisense_tenant_id())` |
| `amd_select` | `PERMISSIVE` | `SELECT` | `public` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = asset_mapping_decisions.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))))` | — |

---

### 5. Signal Quality, Model Registry & Durable Inference

#### `signal_quality_assessments`

Per-session signal quality check (QC) results authorizing inference runs.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `8`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `qc_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NOT NULL | — |
| 3 | `qc_schema_version` | `text` | NOT NULL | — |
| 4 | `valid_audio_pct` | `real` | NOT NULL | — |
| 5 | `valid_spo2_pct` | `real` | NOT NULL | — |
| 6 | `clipped_masked_pct` | `real` | NOT NULL | — |
| 7 | `feature_quantiles` | `jsonb` | NOT NULL | — |
| 8 | `assessed_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `signal_quality_assessments_clipped_masked_pct_check` | `CHECK` | `CHECK (((clipped_masked_pct >= (0.0)::double precision) AND (clipped_masked_pct <= (100.0)::double precision)))` | — |
| `signal_quality_assessments_valid_audio_pct_check` | `CHECK` | `CHECK (((valid_audio_pct >= (0.0)::double precision) AND (valid_audio_pct <= (100.0)::double precision)))` | — |
| `signal_quality_assessments_valid_spo2_pct_check` | `CHECK` | `CHECK (((valid_spo2_pct >= (0.0)::double precision) AND (valid_spo2_pct <= (100.0)::double precision)))` | — |
| `signal_quality_assessments_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `signal_quality_assessments_assessed_at_not_null` | `n` | `NOT NULL assessed_at` | — |
| `signal_quality_assessments_clipped_masked_pct_not_null` | `n` | `NOT NULL clipped_masked_pct` | — |
| `signal_quality_assessments_feature_quantiles_not_null` | `n` | `NOT NULL feature_quantiles` | — |
| `signal_quality_assessments_qc_id_not_null` | `n` | `NOT NULL qc_id` | — |
| `signal_quality_assessments_qc_schema_version_not_null` | `n` | `NOT NULL qc_schema_version` | — |
| `signal_quality_assessments_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `signal_quality_assessments_valid_audio_pct_not_null` | `n` | `NOT NULL valid_audio_pct` | — |
| `signal_quality_assessments_valid_spo2_pct_not_null` | `n` | `NOT NULL valid_spo2_pct` | — |
| `signal_quality_assessments_pkey` | `PRIMARY KEY` | `PRIMARY KEY (qc_id)` | — |
| `uq_signal_quality_assessments_session_qc` | `UNIQUE` | `UNIQUE (session_id, qc_id)` | — |

**Indexes:**

- `idx_signal_qc_session_assessed`: `CREATE INDEX idx_signal_qc_session_assessed ON public.signal_quality_assessments USING btree (session_id, assessed_at DESC)`
- `signal_quality_assessments_pkey`: `CREATE UNIQUE INDEX signal_quality_assessments_pkey ON public.signal_quality_assessments USING btree (qc_id)`
- `uq_signal_quality_assessments_session_qc`: `CREATE UNIQUE INDEX uq_signal_quality_assessments_session_qc ON public.signal_quality_assessments USING btree (session_id, qc_id)`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `signal_quality_assessments_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(clinical_session_readable(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` |
| `signal_quality_assessments_select` | `PERMISSIVE` | `SELECT` | `public` | `(clinical_session_readable(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` | — |

---

#### `model_versions`

Registered AI model versions (e.g., `P6B_Hardened6B_DualPath_PlattCal_v1`) with manifest URI, SHA-256 commitments, and active flag.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `9`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=r/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `model_version_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `model_tag` | `text` | NOT NULL | — |
| 3 | `architecture` | `text` | NOT NULL | — |
| 4 | `calibration_kind` | `text` | NOT NULL | — |
| 5 | `bundle_sha256` | `character(64)` | NOT NULL | — |
| 6 | `calibrator_sha256` | `character(64)` | NULL | — |
| 7 | `manifest_uri` | `text` | NOT NULL | — |
| 8 | `active_for_research` | `boolean` | NOT NULL | `true` |
| 9 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_model_versions_logical_manifest_key_only` | `CHECK` | `CHECK (((manifest_uri !~ '^(/\|[A-Za-z]:\|\\\\\|file:\|https?:\|s3:)'::text) AND (manifest_uri !~ '\.\.'::text)))` | — |
| `model_versions_bundle_sha256_check` | `CHECK` | `CHECK ((bundle_sha256 ~ '^[a-f0-9]{64}$'::text))` | — |
| `model_versions_calibration_kind_check` | `CHECK` | `CHECK ((calibration_kind = ANY (ARRAY['none'::text, 'temperature_only'::text, 'platt'::text, 'isotonic'::text, 'cubic_logit'::text])))` | — |
| `model_versions_calibrator_sha256_check` | `CHECK` | `CHECK (((calibrator_sha256 IS NULL) OR (calibrator_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `model_versions_active_for_research_not_null` | `n` | `NOT NULL active_for_research` | — |
| `model_versions_architecture_not_null` | `n` | `NOT NULL architecture` | — |
| `model_versions_bundle_sha256_not_null` | `n` | `NOT NULL bundle_sha256` | — |
| `model_versions_calibration_kind_not_null` | `n` | `NOT NULL calibration_kind` | — |
| `model_versions_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `model_versions_manifest_uri_not_null` | `n` | `NOT NULL manifest_uri` | — |
| `model_versions_model_tag_not_null` | `n` | `NOT NULL model_tag` | — |
| `model_versions_model_version_id_not_null` | `n` | `NOT NULL model_version_id` | — |
| `model_versions_pkey` | `PRIMARY KEY` | `PRIMARY KEY (model_version_id)` | — |
| `model_versions_model_tag_key` | `UNIQUE` | `UNIQUE (model_tag)` | — |

**Indexes:**

- `model_versions_model_tag_key`: `CREATE UNIQUE INDEX model_versions_model_tag_key ON public.model_versions USING btree (model_tag)`
- `model_versions_pkey`: `CREATE UNIQUE INDEX model_versions_pkey ON public.model_versions USING btree (model_version_id)`

**RLS Policies (`1`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `model_versions_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR has_somnisense_role('ROLE_ml_operator'::text) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_worker_input_reader'::text))` | — |

---

#### `prediction_runs`

Durable inference execution queue, lease/fencing state, retry scheduling (V14), model/QC/input lineage, and terminal result provenance.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `43`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `run_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NOT NULL | — |
| 3 | `model_version_id` | `uuid` | NOT NULL | — |
| 4 | `job_status` | `text` | NOT NULL | — |
| 5 | `calibration_status` | `text` | NOT NULL | — |
| 6 | `sync_contract_used` | `text` | NOT NULL | — |
| 7 | `operating_regime` | `text` | NOT NULL | — |
| 8 | `qc_rule_profile` | `text` | NOT NULL | `'R6_Composite_Hardened6B'::text` |
| 9 | `apply_quality_safety_rules` | `boolean` | NOT NULL | `true` |
| 10 | `calibrator_sha256` | `character(64)` | NULL | — |
| 11 | `hysteresis_config` | `jsonb` | NOT NULL | — |
| 12 | `hard_quality_masked_reasons` | `jsonb` | NOT NULL | `'[]'::jsonb` |
| 13 | `output_npz_uri` | `text` | NULL | — |
| 14 | `output_npz_sha256` | `character(64)` | NULL | — |
| 15 | `abstain_pct` | `real` | NULL | — |
| 16 | `audio_active_pct` | `real` | NULL | — |
| 17 | `spo2_active_pct` | `real` | NULL | — |
| 18 | `mean_gate_phys` | `real` | NULL | — |
| 19 | `mean_gate_audio` | `real` | NULL | — |
| 20 | `max_gate_audio_observed` | `real` | NULL | — |
| 21 | `event_rate_per_valid_hour` | `real` | NULL | — |
| 22 | `error_code` | `text` | NULL | — |
| 23 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 24 | `completed_at` | `timestamp with time zone` | NULL | — |
| 25 | `quality_assessment_id` | `uuid` | NULL | — |
| 26 | `worker_id` | `text` | NULL | — |
| 27 | `worker_lease_token` | `uuid` | NULL | — |
| 28 | `claimed_at` | `timestamp with time zone` | NULL | — |
| 29 | `lease_expires_at` | `timestamp with time zone` | NULL | — |
| 30 | `heartbeat_at` | `timestamp with time zone` | NULL | — |
| 31 | `attempt_count` | `integer` | NOT NULL | `0` |
| 32 | `max_attempts` | `integer` | NOT NULL | `1` |
| 33 | `fencing_generation` | `bigint` | NULL | — |
| 34 | `next_attempt_at` | `timestamp with time zone` | NULL | — |
| 35 | `asset_source` | `text` | NULL | — |
| 36 | `input_contract_version` | `text` | NULL | — |
| 37 | `input_snapshot_sha256` | `character(64)` | NULL | — |
| 38 | `model_bundle_sha256` | `character(64)` | NULL | — |
| 39 | `model_manifest_uri` | `text` | NULL | — |
| 40 | `preprocessing_digest` | `character(64)` | NULL | — |
| 41 | `runtime_version` | `text` | NULL | — |
| 42 | `idempotency_key` | `text` | NULL | — |
| 43 | `started_at` | `timestamp with time zone` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_pr_asset_source` | `CHECK` | `CHECK (((asset_source IS NULL) OR (asset_source = ANY (ARRAY['STUDY_ASSET_VERSIONS'::text, 'LEGACY_STREAM_ASSETS'::text]))))` | — |
| `chk_pr_idempotency_key_len` | `CHECK` | `CHECK (((idempotency_key IS NULL) OR (char_length(idempotency_key) <= 128)))` | — |
| `chk_pr_input_contract_len` | `CHECK` | `CHECK (((input_contract_version IS NULL) OR (char_length(input_contract_version) <= 64)))` | — |
| `chk_pr_input_snapshot_sha256` | `CHECK` | `CHECK (((input_snapshot_sha256 IS NULL) OR (input_snapshot_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `chk_pr_model_bundle_sha256` | `CHECK` | `CHECK (((model_bundle_sha256 IS NULL) OR (model_bundle_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `chk_pr_model_manifest_len` | `CHECK` | `CHECK (((model_manifest_uri IS NULL) OR (char_length(model_manifest_uri) <= 512)))` | — |
| `chk_pr_preprocessing_digest` | `CHECK` | `CHECK (((preprocessing_digest IS NULL) OR (preprocessing_digest ~ '^[a-f0-9]{64}$'::text)))` | — |
| `chk_pr_runtime_version_len` | `CHECK` | `CHECK (((runtime_version IS NULL) OR (char_length(runtime_version) <= 64)))` | — |
| `chk_prediction_runs_attempt_counts` | `CHECK` | `CHECK (((attempt_count >= 0) AND (max_attempts >= 1) AND (attempt_count <= max_attempts)))` | — |
| `chk_prediction_runs_fencing_generation` | `CHECK` | `CHECK (((fencing_generation IS NULL) OR (fencing_generation >= 0)))` | — |
| `chk_prediction_runs_lease_window` | `CHECK` | `CHECK ((((worker_id IS NULL) AND (worker_lease_token IS NULL) AND (claimed_at IS NULL) AND (lease_expires_at IS NULL) AND (heartbeat_at IS NULL)) OR ((worker_id IS NOT NULL) AND (length(btrim(worker_id)) > 0) AND (worker_lease_token IS NOT NULL) AND (claimed_at IS NOT NULL) AND (lease_expires_at IS NOT NULL) AND (lease_expires_at >= claimed_at) AND ((heartbeat_at IS NULL) OR (heartbeat_at >= claimed_at)))))` | — |
| `chk_prediction_runs_logical_npz_key_only` | `CHECK` | `CHECK (((output_npz_uri IS NULL) OR ((output_npz_uri !~ '^(/\|[A-Za-z]:\|\\\\\|file:\|https?:\|s3:)'::text) AND (output_npz_uri !~ '\.\.'::text))))` | — |
| `chk_prediction_runs_retry_eligibility` | `CHECK` | `CHECK (((next_attempt_at IS NULL) OR ((job_status = 'QUEUED'::text) AND (worker_lease_token IS NULL))))` | — |
| `prediction_runs_abstain_pct_check` | `CHECK` | `CHECK (((abstain_pct >= (0.0)::double precision) AND (abstain_pct <= (100.0)::double precision)))` | — |
| `prediction_runs_audio_active_pct_check` | `CHECK` | `CHECK (((audio_active_pct >= (0.0)::double precision) AND (audio_active_pct <= (100.0)::double precision)))` | — |
| `prediction_runs_calibration_status_check` | `CHECK` | `CHECK ((calibration_status = ANY (ARRAY['CALIBRATED_TRAIN_ONLY'::text, 'UNCALIBRATED_RAW'::text])))` | — |
| `prediction_runs_calibrator_sha256_check` | `CHECK` | `CHECK (((calibrator_sha256 IS NULL) OR (calibrator_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `prediction_runs_event_rate_per_valid_hour_check` | `CHECK` | `CHECK ((event_rate_per_valid_hour >= (0.0)::double precision))` | — |
| `prediction_runs_job_status_check` | `CHECK` | `CHECK ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text, 'COMPLETED'::text, 'ABSTAINED_FULL'::text, 'FAILED'::text])))` | — |
| `prediction_runs_operating_regime_check` | `CHECK` | `CHECK ((operating_regime = ANY (ARRAY['MAXF1'::text, 'FA_LE_10'::text, 'FA_LE_5'::text, 'FA_LE_5_CONSERVATIVE'::text])))` | — |
| `prediction_runs_output_npz_sha256_check` | `CHECK` | `CHECK (((output_npz_sha256 IS NULL) OR (output_npz_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `prediction_runs_spo2_active_pct_check` | `CHECK` | `CHECK (((spo2_active_pct >= (0.0)::double precision) AND (spo2_active_pct <= (100.0)::double precision)))` | — |
| `prediction_runs_sync_contract_used_check` | `CHECK` | `CHECK ((sync_contract_used = ANY (ARRAY['CONTRACT_A_RETROSPECTIVE'::text, 'CONTRACT_B_STREAMING'::text, 'UNSYNCHRONIZED'::text])))` | — |
| `fk_prediction_runs_session_quality` | `FOREIGN KEY` | `FOREIGN KEY (session_id, quality_assessment_id) REFERENCES signal_quality_assessments(session_id, qc_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `prediction_runs_model_version_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (model_version_id) REFERENCES model_versions(model_version_id)` | `NO ACTION` / `NO ACTION` |
| `prediction_runs_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `prediction_runs_apply_quality_safety_rules_not_null` | `n` | `NOT NULL apply_quality_safety_rules` | — |
| `prediction_runs_attempt_count_not_null` | `n` | `NOT NULL attempt_count` | — |
| `prediction_runs_calibration_status_not_null` | `n` | `NOT NULL calibration_status` | — |
| `prediction_runs_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `prediction_runs_hard_quality_masked_reasons_not_null` | `n` | `NOT NULL hard_quality_masked_reasons` | — |
| `prediction_runs_hysteresis_config_not_null` | `n` | `NOT NULL hysteresis_config` | — |
| `prediction_runs_job_status_not_null` | `n` | `NOT NULL job_status` | — |
| `prediction_runs_max_attempts_not_null` | `n` | `NOT NULL max_attempts` | — |
| `prediction_runs_model_version_id_not_null` | `n` | `NOT NULL model_version_id` | — |
| `prediction_runs_operating_regime_not_null` | `n` | `NOT NULL operating_regime` | — |
| `prediction_runs_qc_rule_profile_not_null` | `n` | `NOT NULL qc_rule_profile` | — |
| `prediction_runs_run_id_not_null` | `n` | `NOT NULL run_id` | — |
| `prediction_runs_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `prediction_runs_sync_contract_used_not_null` | `n` | `NOT NULL sync_contract_used` | — |
| `prediction_runs_pkey` | `PRIMARY KEY` | `PRIMARY KEY (run_id)` | — |

**Indexes:**

- `idx_prediction_runs_active_lease_expiry`: `CREATE INDEX idx_prediction_runs_active_lease_expiry ON public.prediction_runs USING btree (lease_expires_at) WHERE ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])) AND (lease_expires_at IS NOT NULL))`
- `idx_prediction_runs_qc_id`: `CREATE INDEX idx_prediction_runs_qc_id ON public.prediction_runs USING btree (quality_assessment_id) WHERE (quality_assessment_id IS NOT NULL)`
- `idx_prediction_runs_queued_created`: `CREATE INDEX idx_prediction_runs_queued_created ON public.prediction_runs USING btree (created_at, run_id) WHERE (job_status = 'QUEUED'::text)`
- `idx_prediction_runs_queued_retry_eligibility`: `CREATE INDEX idx_prediction_runs_queued_retry_eligibility ON public.prediction_runs USING btree (COALESCE(next_attempt_at, created_at), created_at, run_id) WHERE (job_status = 'QUEUED'::text)`
- `idx_prediction_runs_session_created`: `CREATE INDEX idx_prediction_runs_session_created ON public.prediction_runs USING btree (session_id, created_at DESC)`
- `idx_prediction_runs_worker_ownership`: `CREATE INDEX idx_prediction_runs_worker_ownership ON public.prediction_runs USING btree (worker_id, worker_lease_token, fencing_generation) WHERE (worker_lease_token IS NOT NULL)`
- `prediction_runs_pkey`: `CREATE UNIQUE INDEX prediction_runs_pkey ON public.prediction_runs USING btree (run_id)`
- `uq_prediction_runs_session_idem`: `CREATE UNIQUE INDEX uq_prediction_runs_session_idem ON public.prediction_runs USING btree (session_id, idempotency_key) WHERE (idempotency_key IS NOT NULL)`
- `uq_prediction_runs_session_run`: `CREATE UNIQUE INDEX uq_prediction_runs_session_run ON public.prediction_runs USING btree (session_id, run_id)`
- `uq_prediction_runs_single_active_per_session`: `CREATE UNIQUE INDEX uq_prediction_runs_single_active_per_session ON public.prediction_runs USING btree (session_id) WHERE (job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text]))`

**Triggers:**

- `trg_prediction_runs_lineage_immutability`: `CREATE TRIGGER trg_prediction_runs_lineage_immutability BEFORE UPDATE ON public.prediction_runs FOR EACH ROW EXECUTE FUNCTION enforce_prediction_run_lineage_immutability()`
- `trg_prediction_runs_worker_fencing`: `CREATE TRIGGER trg_prediction_runs_worker_fencing BEFORE UPDATE ON public.prediction_runs FOR EACH ROW EXECUTE FUNCTION enforce_prediction_run_worker_fencing()`

**RLS Policies (`5`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `prediction_runs_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(clinical_session_readable(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text)))` |
| `prediction_runs_recovery_lease_reconcile` | `PERMISSIVE` | `UPDATE` | `public` | `(has_somnisense_role('ROLE_system_recovery'::text) AND internal_session_in_active_tenant(session_id) AND (lease_expires_at IS NOT NULL) AND (lease_expires_at < clock_timestamp()) AND (job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])))` | `(has_somnisense_role('ROLE_system_recovery'::text) AND internal_session_in_active_tenant(session_id) AND (((job_status = 'QUEUED'::text) AND (worker_id IS NULL) AND (worker_lease_token IS NULL) AND (claimed_at IS NULL) AND (lease_expires_at IS NULL) AND (heartbeat_at IS NULL)) OR ((job_status = 'FAILED'::text) AND (error_code = ANY (ARRAY['ORPHANED_BY_RESTART'::text, 'WORKER_LEASE_EXPIRED'::text])))))` |
| `prediction_runs_recovery_lease_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_system_recovery'::text) AND internal_session_in_active_tenant(session_id) AND (job_status = 'FAILED'::text) AND (error_code = 'WORKER_LEASE_EXPIRED'::text))` | — |
| `prediction_runs_select` | `PERMISSIVE` | `SELECT` | `public` | `(clinical_session_readable(session_id) OR (has_somnisense_role('ROLE_system_recovery'::text) AND internal_session_in_active_tenant(session_id) AND ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])) OR ((job_status = 'FAILED'::text) AND (error_code = 'ORPHANED_BY_RESTART'::text)))))` | — |
| `prediction_runs_update` | `PERMISSIVE` | `UPDATE` | `public` | `((clinical_session_readable(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_system_worker'::text))) OR (has_somnisense_role('ROLE_system_recovery'::text) AND internal_session_in_active_tenant(session_id) AND (job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text]))))` | `((clinical_session_readable(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_system_worker'::text))) OR (has_somnisense_role('ROLE_system_recovery'::text) AND internal_session_in_active_tenant(session_id) AND (job_status = 'FAILED'::text) AND (error_code = 'ORPHANED_BY_RESTART'::text)))` |

---

#### `prediction_run_asset_inputs`

Immutable P3 bridge linking each `prediction_runs` row to exact `study_asset_versions` (and optional legacy `stream_assets`) with verified SHA-256 snapshots.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `13`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `input_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `session_id` | `uuid` | NOT NULL | — |
| 4 | `run_id` | `uuid` | NOT NULL | — |
| 5 | `stream_kind` | `text` | NOT NULL | — |
| 6 | `asset_source` | `text` | NOT NULL | — |
| 7 | `asset_version_id` | `uuid` | NULL | — |
| 8 | `legacy_stream_asset_id` | `uuid` | NULL | — |
| 9 | `version_number` | `integer` | NULL | — |
| 10 | `storage_uri` | `text` | NOT NULL | — |
| 11 | `sha256_hex` | `character(64)` | NOT NULL | — |
| 12 | `byte_size` | `bigint` | NOT NULL | — |
| 13 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_prai_source_binding` | `CHECK` | `CHECK ((((asset_source = 'STUDY_ASSET_VERSIONS'::text) AND (asset_version_id IS NOT NULL) AND (legacy_stream_asset_id IS NULL)) OR ((asset_source = 'LEGACY_STREAM_ASSETS'::text) AND (legacy_stream_asset_id IS NOT NULL) AND (asset_version_id IS NULL))))` | — |
| `prediction_run_asset_inputs_asset_source_check` | `CHECK` | `CHECK ((asset_source = ANY (ARRAY['STUDY_ASSET_VERSIONS'::text, 'LEGACY_STREAM_ASSETS'::text])))` | — |
| `prediction_run_asset_inputs_byte_size_check` | `CHECK` | `CHECK ((byte_size > 0))` | — |
| `prediction_run_asset_inputs_sha256_hex_check` | `CHECK` | `CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text))` | — |
| `prediction_run_asset_inputs_storage_uri_check` | `CHECK` | `CHECK (((char_length(storage_uri) >= 1) AND (char_length(storage_uri) <= 512)))` | — |
| `prediction_run_asset_inputs_stream_kind_check` | `CHECK` | `CHECK ((stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))` | — |
| `prediction_run_asset_inputs_version_number_check` | `CHECK` | `CHECK (((version_number IS NULL) OR (version_number >= 1)))` | — |
| `fk_prai_session_asset_version` | `FOREIGN KEY` | `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `fk_prai_session_run` | `FOREIGN KEY` | `FOREIGN KEY (session_id, run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `prediction_run_asset_inputs_legacy_stream_asset_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (legacy_stream_asset_id) REFERENCES stream_assets(asset_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `prediction_run_asset_inputs_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `prediction_run_asset_inputs_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `prediction_run_asset_inputs_asset_source_not_null` | `n` | `NOT NULL asset_source` | — |
| `prediction_run_asset_inputs_byte_size_not_null` | `n` | `NOT NULL byte_size` | — |
| `prediction_run_asset_inputs_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `prediction_run_asset_inputs_input_id_not_null` | `n` | `NOT NULL input_id` | — |
| `prediction_run_asset_inputs_run_id_not_null` | `n` | `NOT NULL run_id` | — |
| `prediction_run_asset_inputs_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `prediction_run_asset_inputs_sha256_hex_not_null` | `n` | `NOT NULL sha256_hex` | — |
| `prediction_run_asset_inputs_storage_uri_not_null` | `n` | `NOT NULL storage_uri` | — |
| `prediction_run_asset_inputs_stream_kind_not_null` | `n` | `NOT NULL stream_kind` | — |
| `prediction_run_asset_inputs_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `prediction_run_asset_inputs_pkey` | `PRIMARY KEY` | `PRIMARY KEY (input_id)` | — |
| `prediction_run_asset_inputs_run_id_stream_kind_key` | `UNIQUE` | `UNIQUE (run_id, stream_kind)` | — |

**Indexes:**

- `idx_prai_asset_version_id`: `CREATE INDEX idx_prai_asset_version_id ON public.prediction_run_asset_inputs USING btree (asset_version_id) WHERE (asset_version_id IS NOT NULL)`
- `idx_prai_run_id`: `CREATE INDEX idx_prai_run_id ON public.prediction_run_asset_inputs USING btree (run_id)`
- `idx_prai_session_id`: `CREATE INDEX idx_prai_session_id ON public.prediction_run_asset_inputs USING btree (session_id)`
- `prediction_run_asset_inputs_pkey`: `CREATE UNIQUE INDEX prediction_run_asset_inputs_pkey ON public.prediction_run_asset_inputs USING btree (input_id)`
- `prediction_run_asset_inputs_run_id_stream_kind_key`: `CREATE UNIQUE INDEX prediction_run_asset_inputs_run_id_stream_kind_key ON public.prediction_run_asset_inputs USING btree (run_id, stream_kind)`

**Triggers:**

- `trg_prediction_run_asset_inputs_immutable`: `CREATE TRIGGER trg_prediction_run_asset_inputs_immutable BEFORE DELETE OR UPDATE ON public.prediction_run_asset_inputs FOR EACH ROW EXECUTE FUNCTION reject_prediction_run_asset_input_mutation()`

**RLS Policies (`3`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `prai_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_in_active_tenant(session_id) AND internal_session_owned_by_actor(session_id))` |
| `prai_restrictive_tenant` | `RESTRICTIVE` | `ALL` | `public` | `(tenant_id = current_somnisense_tenant_id())` | `(tenant_id = current_somnisense_tenant_id())` |
| `prai_select` | `PERMISSIVE` | `SELECT` | `public` | `(internal_session_in_active_tenant(session_id) AND (has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_system_worker'::text) OR has_somnisense_role('ROLE_worker_input_reader'::text) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = prediction_run_asset_inputs.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))))` | — |

---

#### `predicted_event_intervals`

Model-predicted apnea/hypopnea event intervals linked to a `prediction_runs` row, protected by worker-fencing insert trigger.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `7`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `interval_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `run_id` | `uuid` | NOT NULL | — |
| 3 | `onset_rel_s` | `double precision` | NOT NULL | — |
| 4 | `offset_rel_s` | `double precision` | NOT NULL | — |
| 5 | `peak_prob` | `real` | NOT NULL | — |
| 6 | `mean_prob` | `real` | NOT NULL | — |
| 7 | `used_audio_branch` | `boolean` | NOT NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `predicted_event_intervals_check` | `CHECK` | `CHECK ((offset_rel_s > onset_rel_s))` | — |
| `predicted_event_intervals_mean_prob_check` | `CHECK` | `CHECK (((mean_prob >= (0.0)::double precision) AND (mean_prob <= (1.0)::double precision)))` | — |
| `predicted_event_intervals_onset_rel_s_check` | `CHECK` | `CHECK ((onset_rel_s >= (0.0)::double precision))` | — |
| `predicted_event_intervals_peak_prob_check` | `CHECK` | `CHECK (((peak_prob >= (0.0)::double precision) AND (peak_prob <= (1.0)::double precision)))` | — |
| `predicted_event_intervals_run_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (run_id) REFERENCES prediction_runs(run_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `predicted_event_intervals_interval_id_not_null` | `n` | `NOT NULL interval_id` | — |
| `predicted_event_intervals_mean_prob_not_null` | `n` | `NOT NULL mean_prob` | — |
| `predicted_event_intervals_offset_rel_s_not_null` | `n` | `NOT NULL offset_rel_s` | — |
| `predicted_event_intervals_onset_rel_s_not_null` | `n` | `NOT NULL onset_rel_s` | — |
| `predicted_event_intervals_peak_prob_not_null` | `n` | `NOT NULL peak_prob` | — |
| `predicted_event_intervals_run_id_not_null` | `n` | `NOT NULL run_id` | — |
| `predicted_event_intervals_used_audio_branch_not_null` | `n` | `NOT NULL used_audio_branch` | — |
| `predicted_event_intervals_pkey` | `PRIMARY KEY` | `PRIMARY KEY (interval_id)` | — |

**Indexes:**

- `idx_predicted_events_run_onset`: `CREATE INDEX idx_predicted_events_run_onset ON public.predicted_event_intervals USING btree (run_id, onset_rel_s)`
- `predicted_event_intervals_pkey`: `CREATE UNIQUE INDEX predicted_event_intervals_pkey ON public.predicted_event_intervals USING btree (interval_id)`

**Triggers:**

- `trg_predicted_event_intervals_worker_fencing`: `CREATE TRIGGER trg_predicted_event_intervals_worker_fencing BEFORE INSERT ON public.predicted_event_intervals FOR EACH ROW EXECUTE FUNCTION enforce_predicted_event_interval_fencing()`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `predicted_event_intervals_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(has_somnisense_role('ROLE_system_worker'::text) AND (EXISTS ( SELECT 1    FROM prediction_runs pr   WHERE ((pr.run_id = predicted_event_intervals.run_id) AND (pr.job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text]))))))` |
| `predicted_event_intervals_select` | `PERMISSIVE` | `SELECT` | `public` | `((has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR has_somnisense_role('ROLE_system_admin'::text)) AND (EXISTS ( SELECT 1    FROM prediction_runs pr   WHERE (pr.run_id = predicted_event_intervals.run_id))))` | — |

---

#### `inference_resource_leases`

Database-coordinated singleton GPU/inference resource lease table enforcing monotonic fencing tokens.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `7`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=rw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `resource_key` | `text` | NOT NULL | — |
| 2 | `owner_id` | `text` | NULL | — |
| 3 | `lease_token` | `uuid` | NULL | — |
| 4 | `fencing_generation` | `bigint` | NOT NULL | `0` |
| 5 | `acquired_at` | `timestamp with time zone` | NULL | — |
| 6 | `heartbeat_at` | `timestamp with time zone` | NULL | — |
| 7 | `expires_at` | `timestamp with time zone` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_inference_resource_lease_state` | `CHECK` | `CHECK ((((owner_id IS NULL) AND (lease_token IS NULL) AND (acquired_at IS NULL) AND (heartbeat_at IS NULL) AND (expires_at IS NULL)) OR ((owner_id IS NOT NULL) AND (length(btrim(owner_id)) > 0) AND (lease_token IS NOT NULL) AND (acquired_at IS NOT NULL) AND (heartbeat_at IS NOT NULL) AND (expires_at IS NOT NULL) AND (expires_at >= acquired_at) AND (heartbeat_at >= acquired_at))))` | — |
| `inference_resource_leases_fencing_generation_check` | `CHECK` | `CHECK ((fencing_generation >= 0))` | — |
| `inference_resource_leases_resource_key_check` | `CHECK` | `CHECK ((resource_key = 'primary_cuda_gpu'::text))` | — |
| `inference_resource_leases_fencing_generation_not_null` | `n` | `NOT NULL fencing_generation` | — |
| `inference_resource_leases_resource_key_not_null` | `n` | `NOT NULL resource_key` | — |
| `inference_resource_leases_pkey` | `PRIMARY KEY` | `PRIMARY KEY (resource_key)` | — |

**Indexes:**

- `inference_resource_leases_pkey`: `CREATE UNIQUE INDEX inference_resource_leases_pkey ON public.inference_resource_leases USING btree (resource_key)`

**Triggers:**

- `trg_inference_resource_leases_monotonicity`: `CREATE TRIGGER trg_inference_resource_leases_monotonicity BEFORE UPDATE ON public.inference_resource_leases FOR EACH ROW EXECUTE FUNCTION enforce_inference_lease_monotonicity()`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `inference_resource_leases_select` | `PERMISSIVE` | `SELECT` | `public` | `(has_somnisense_role('ROLE_system_worker'::text) OR has_somnisense_role('ROLE_system_recovery'::text) OR has_somnisense_role('ROLE_system_admin'::text))` | — |
| `inference_resource_leases_update` | `PERMISSIVE` | `UPDATE` | `public` | `(has_somnisense_role('ROLE_system_worker'::text) OR has_somnisense_role('ROLE_system_recovery'::text))` | `(has_somnisense_role('ROLE_system_worker'::text) OR has_somnisense_role('ROLE_system_recovery'::text))` |

---

### 6. Clinical Workflow, Reporting & Notifications

#### `clinical_reports`

Versioned clinician reports bound to `(session_id, patient_id)` and optional `(session_id, prediction_run_id)` with immutable approved/released states and PDF provenance.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `41`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `report_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `session_id` | `uuid` | NOT NULL | — |
| 4 | `patient_id` | `uuid` | NOT NULL | — |
| 5 | `prediction_run_id` | `uuid` | NULL | — |
| 6 | `version_number` | `integer` | NOT NULL | — |
| 7 | `supersedes_report_id` | `uuid` | NULL | — |
| 8 | `report_status` | `text` | NOT NULL | `'DRAFT'::text` |
| 9 | `is_current_version` | `boolean` | NOT NULL | `true` |
| 10 | `version_lock` | `integer` | NOT NULL | `0` |
| 11 | `model_tag` | `text` | NULL | — |
| 12 | `model_bundle_sha256` | `character(64)` | NULL | — |
| 13 | `input_snapshot_sha256` | `character(64)` | NULL | — |
| 14 | `asset_snapshot_json` | `jsonb` | NOT NULL | `'[]'::jsonb` |
| 15 | `ai_output_snapshot_json` | `jsonb` | NULL | — |
| 16 | `report_title` | `text` | NOT NULL | — |
| 17 | `clinical_indication` | `text` | NULL | — |
| 18 | `study_findings_notes` | `text` | NULL | — |
| 19 | `clinician_conclusion` | `text` | NULL | — |
| 20 | `recommendations` | `text` | NULL | — |
| 21 | `patient_facing_summary` | `text` | NULL | — |
| 22 | `ai_review_disposition` | `text` | NULL | — |
| 23 | `created_by_subject` | `text` | NOT NULL | — |
| 24 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 25 | `updated_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 26 | `updated_by_subject` | `text` | NULL | — |
| 27 | `approved_by_subject` | `text` | NULL | — |
| 28 | `approved_at` | `timestamp with time zone` | NULL | — |
| 29 | `approval_attestation` | `text` | NULL | — |
| 30 | `rejected_by_subject` | `text` | NULL | — |
| 31 | `rejected_at` | `timestamp with time zone` | NULL | — |
| 32 | `rejection_reason` | `text` | NULL | — |
| 33 | `released_by_subject` | `text` | NULL | — |
| 34 | `released_at` | `timestamp with time zone` | NULL | — |
| 35 | `report_sha256` | `character(64)` | NULL | — |
| 36 | `pdf_storage_uri` | `text` | NULL | — |
| 37 | `pdf_sha256` | `character(64)` | NULL | — |
| 38 | `pdf_byte_size` | `bigint` | NULL | — |
| 39 | `patient_pdf_storage_uri` | `text` | NULL | — |
| 40 | `patient_pdf_sha256` | `character(64)` | NULL | — |
| 41 | `patient_pdf_byte_size` | `bigint` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_cr_approved_fields` | `CHECK` | `CHECK (((report_status <> ALL (ARRAY['APPROVED'::text, 'RELEASED'::text])) OR ((approved_by_subject IS NOT NULL) AND (approved_at IS NOT NULL) AND (report_sha256 IS NOT NULL) AND (clinician_conclusion IS NOT NULL))))` | — |
| `chk_cr_patient_pdf_bytes` | `CHECK` | `CHECK (((patient_pdf_byte_size IS NULL) OR (patient_pdf_byte_size > 0)))` | — |
| `chk_cr_patient_pdf_sha256` | `CHECK` | `CHECK (((patient_pdf_sha256 IS NULL) OR (patient_pdf_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `chk_cr_patient_pdf_uri_len` | `CHECK` | `CHECK (((patient_pdf_storage_uri IS NULL) OR (char_length(patient_pdf_storage_uri) <= 512)))` | — |
| `chk_cr_rejected_fields` | `CHECK` | `CHECK (((report_status <> 'REJECTED'::text) OR ((rejected_by_subject IS NOT NULL) AND (rejected_at IS NOT NULL) AND (rejection_reason IS NOT NULL))))` | — |
| `chk_cr_released_fields` | `CHECK` | `CHECK (((report_status <> 'RELEASED'::text) OR ((released_by_subject IS NOT NULL) AND (released_at IS NOT NULL) AND (approved_at IS NOT NULL))))` | — |
| `clinical_reports_ai_review_disposition_check` | `CHECK` | `CHECK (((ai_review_disposition IS NULL) OR (ai_review_disposition = ANY (ARRAY['NO_AI_RUN_AVAILABLE'::text, 'REVIEWED_AGREED'::text, 'REVIEWED_MODIFIED'::text, 'REVIEWED_OVERRIDDEN'::text, 'REVIEWED_INSUFFICIENT_QUALITY'::text]))))` | — |
| `clinical_reports_approval_attestation_check` | `CHECK` | `CHECK (((approval_attestation IS NULL) OR (char_length(approval_attestation) <= 1000)))` | — |
| `clinical_reports_approved_by_subject_check` | `CHECK` | `CHECK (((approved_by_subject IS NULL) OR (char_length(approved_by_subject) <= 255)))` | — |
| `clinical_reports_clinical_indication_check` | `CHECK` | `CHECK (((clinical_indication IS NULL) OR (char_length(clinical_indication) <= 2000)))` | — |
| `clinical_reports_clinician_conclusion_check` | `CHECK` | `CHECK (((clinician_conclusion IS NULL) OR (char_length(clinician_conclusion) <= 4000)))` | — |
| `clinical_reports_created_by_subject_check` | `CHECK` | `CHECK (((char_length(created_by_subject) >= 1) AND (char_length(created_by_subject) <= 255)))` | — |
| `clinical_reports_input_snapshot_sha256_check` | `CHECK` | `CHECK (((input_snapshot_sha256 IS NULL) OR (input_snapshot_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `clinical_reports_model_bundle_sha256_check` | `CHECK` | `CHECK (((model_bundle_sha256 IS NULL) OR (model_bundle_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `clinical_reports_model_tag_check` | `CHECK` | `CHECK (((model_tag IS NULL) OR (char_length(model_tag) <= 128)))` | — |
| `clinical_reports_patient_facing_summary_check` | `CHECK` | `CHECK (((patient_facing_summary IS NULL) OR (char_length(patient_facing_summary) <= 4000)))` | — |
| `clinical_reports_pdf_byte_size_check` | `CHECK` | `CHECK (((pdf_byte_size IS NULL) OR (pdf_byte_size > 0)))` | — |
| `clinical_reports_pdf_sha256_check` | `CHECK` | `CHECK (((pdf_sha256 IS NULL) OR (pdf_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `clinical_reports_pdf_storage_uri_check` | `CHECK` | `CHECK (((pdf_storage_uri IS NULL) OR (char_length(pdf_storage_uri) <= 512)))` | — |
| `clinical_reports_recommendations_check` | `CHECK` | `CHECK (((recommendations IS NULL) OR (char_length(recommendations) <= 4000)))` | — |
| `clinical_reports_rejected_by_subject_check` | `CHECK` | `CHECK (((rejected_by_subject IS NULL) OR (char_length(rejected_by_subject) <= 255)))` | — |
| `clinical_reports_rejection_reason_check` | `CHECK` | `CHECK (((rejection_reason IS NULL) OR (char_length(rejection_reason) <= 2000)))` | — |
| `clinical_reports_released_by_subject_check` | `CHECK` | `CHECK (((released_by_subject IS NULL) OR (char_length(released_by_subject) <= 255)))` | — |
| `clinical_reports_report_sha256_check` | `CHECK` | `CHECK (((report_sha256 IS NULL) OR (report_sha256 ~ '^[a-f0-9]{64}$'::text)))` | — |
| `clinical_reports_report_status_check` | `CHECK` | `CHECK ((report_status = ANY (ARRAY['DRAFT'::text, 'UNDER_REVIEW'::text, 'APPROVED'::text, 'REJECTED'::text, 'RELEASED'::text])))` | — |
| `clinical_reports_report_title_check` | `CHECK` | `CHECK (((char_length(report_title) >= 1) AND (char_length(report_title) <= 200)))` | — |
| `clinical_reports_study_findings_notes_check` | `CHECK` | `CHECK (((study_findings_notes IS NULL) OR (char_length(study_findings_notes) <= 8000)))` | — |
| `clinical_reports_updated_by_subject_check` | `CHECK` | `CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255)))` | — |
| `clinical_reports_version_lock_check` | `CHECK` | `CHECK ((version_lock >= 0))` | — |
| `clinical_reports_version_number_check` | `CHECK` | `CHECK ((version_number >= 1))` | — |
| `clinical_reports_patient_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `clinical_reports_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `clinical_reports_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `fk_cr_session_patient` | `FOREIGN KEY` | `FOREIGN KEY (session_id, patient_id) REFERENCES recording_sessions(session_id, patient_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `fk_cr_session_run` | `FOREIGN KEY` | `FOREIGN KEY (session_id, prediction_run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `fk_cr_session_supersedes` | `FOREIGN KEY` | `FOREIGN KEY (session_id, supersedes_report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `clinical_reports_asset_snapshot_json_not_null` | `n` | `NOT NULL asset_snapshot_json` | — |
| `clinical_reports_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `clinical_reports_created_by_subject_not_null` | `n` | `NOT NULL created_by_subject` | — |
| `clinical_reports_is_current_version_not_null` | `n` | `NOT NULL is_current_version` | — |
| `clinical_reports_patient_id_not_null` | `n` | `NOT NULL patient_id` | — |
| `clinical_reports_report_id_not_null` | `n` | `NOT NULL report_id` | — |
| `clinical_reports_report_status_not_null` | `n` | `NOT NULL report_status` | — |
| `clinical_reports_report_title_not_null` | `n` | `NOT NULL report_title` | — |
| `clinical_reports_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `clinical_reports_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `clinical_reports_updated_at_not_null` | `n` | `NOT NULL updated_at` | — |
| `clinical_reports_version_lock_not_null` | `n` | `NOT NULL version_lock` | — |
| `clinical_reports_version_number_not_null` | `n` | `NOT NULL version_number` | — |
| `clinical_reports_pkey` | `PRIMARY KEY` | `PRIMARY KEY (report_id)` | — |
| `clinical_reports_session_id_report_id_key` | `UNIQUE` | `UNIQUE (session_id, report_id)` | — |
| `clinical_reports_session_id_version_number_key` | `UNIQUE` | `UNIQUE (session_id, version_number)` | — |

**Indexes:**

- `clinical_reports_pkey`: `CREATE UNIQUE INDEX clinical_reports_pkey ON public.clinical_reports USING btree (report_id)`
- `clinical_reports_session_id_report_id_key`: `CREATE UNIQUE INDEX clinical_reports_session_id_report_id_key ON public.clinical_reports USING btree (session_id, report_id)`
- `clinical_reports_session_id_version_number_key`: `CREATE UNIQUE INDEX clinical_reports_session_id_version_number_key ON public.clinical_reports USING btree (session_id, version_number)`
- `idx_cr_patient_released`: `CREATE INDEX idx_cr_patient_released ON public.clinical_reports USING btree (tenant_id, patient_id, released_at DESC) WHERE ((report_status = 'RELEASED'::text) AND (released_at IS NOT NULL))`
- `idx_cr_tenant_session`: `CREATE INDEX idx_cr_tenant_session ON public.clinical_reports USING btree (tenant_id, session_id, version_number DESC)`
- `uq_clinical_reports_session_current`: `CREATE UNIQUE INDEX uq_clinical_reports_session_current ON public.clinical_reports USING btree (session_id) WHERE (is_current_version = true)`

**Triggers:**

- `trg_clinical_reports_immutable`: `CREATE TRIGGER trg_clinical_reports_immutable BEFORE DELETE OR UPDATE ON public.clinical_reports FOR EACH ROW EXECUTE FUNCTION enforce_clinical_report_immutability()`
- `trg_clinical_reports_initial_status`: `CREATE TRIGGER trg_clinical_reports_initial_status BEFORE INSERT ON public.clinical_reports FOR EACH ROW EXECUTE FUNCTION enforce_clinical_report_initial_status()`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `cr_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `(internal_session_in_active_tenant(session_id) AND (created_by_subject = current_somnisense_actor_subject()) AND (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject()))))))` |
| `cr_restrictive_tenant` | `RESTRICTIVE` | `ALL` | `public` | `(tenant_id = current_somnisense_tenant_id())` | `(tenant_id = current_somnisense_tenant_id())` |
| `cr_select` | `PERMISSIVE` | `SELECT` | `public` | `((has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_owned_by_actor(session_id)) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject()))))) OR ((has_somnisense_role('ROLE_patient'::text) OR has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (report_status = 'RELEASED'::text) AND (released_at IS NOT NULL) AND (EXISTS ( SELECT 1    FROM patient_user_links pul   WHERE ((pul.patient_id = clinical_reports.patient_id) AND (pul.user_id = current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text) AND internal_patient_in_active_tenant(pul.patient_id))))))` | — |
| `cr_update` | `PERMISSIVE` | `UPDATE` | `public` | `(has_somnisense_role('ROLE_clinician_reviewer'::text) AND internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))` | `(has_somnisense_role('ROLE_clinician_reviewer'::text) AND internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))` |

---

#### `clinical_review_events`

Append-only audit trail of clinical workflow transitions, doctor review actions, notes, and report lifecycle events.

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `12`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `event_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `session_id` | `uuid` | NOT NULL | — |
| 4 | `report_id` | `uuid` | NULL | — |
| 5 | `event_type` | `text` | NOT NULL | — |
| 6 | `from_status` | `text` | NULL | — |
| 7 | `to_status` | `text` | NULL | — |
| 8 | `clinical_note` | `text` | NULL | — |
| 9 | `actor_subject` | `text` | NOT NULL | — |
| 10 | `actor_role` | `text` | NOT NULL | — |
| 11 | `request_id` | `uuid` | NOT NULL | — |
| 12 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `clinical_review_events_actor_role_check` | `CHECK` | `CHECK (((char_length(actor_role) >= 1) AND (char_length(actor_role) <= 64)))` | — |
| `clinical_review_events_actor_subject_check` | `CHECK` | `CHECK (((char_length(actor_subject) >= 1) AND (char_length(actor_subject) <= 255)))` | — |
| `clinical_review_events_clinical_note_check` | `CHECK` | `CHECK (((clinical_note IS NULL) OR (char_length(clinical_note) <= 4000)))` | — |
| `clinical_review_events_event_type_check` | `CHECK` | `CHECK ((event_type = ANY (ARRAY['SUBMITTED_FOR_REVIEW'::text, 'REVIEW_STARTED'::text, 'CLINICAL_NOTE'::text, 'RETURNED_FOR_CORRECTION'::text, 'RESUBMITTED'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text, 'REPORT_VERSION_CREATED'::text, 'REPORT_RELEASED'::text, 'REVISION_REQUESTED'::text])))` | — |
| `clinical_review_events_from_status_check` | `CHECK` | `CHECK (((from_status IS NULL) OR (char_length(from_status) <= 64)))` | — |
| `clinical_review_events_to_status_check` | `CHECK` | `CHECK (((to_status IS NULL) OR (char_length(to_status) <= 64)))` | — |
| `clinical_review_events_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `clinical_review_events_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `fk_cre_session_report` | `FOREIGN KEY` | `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `clinical_review_events_actor_role_not_null` | `n` | `NOT NULL actor_role` | — |
| `clinical_review_events_actor_subject_not_null` | `n` | `NOT NULL actor_subject` | — |
| `clinical_review_events_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `clinical_review_events_event_id_not_null` | `n` | `NOT NULL event_id` | — |
| `clinical_review_events_event_type_not_null` | `n` | `NOT NULL event_type` | — |
| `clinical_review_events_request_id_not_null` | `n` | `NOT NULL request_id` | — |
| `clinical_review_events_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `clinical_review_events_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `clinical_review_events_pkey` | `PRIMARY KEY` | `PRIMARY KEY (event_id)` | — |

**Indexes:**

- `clinical_review_events_pkey`: `CREATE UNIQUE INDEX clinical_review_events_pkey ON public.clinical_review_events USING btree (event_id)`
- `idx_cre_tenant_session_time`: `CREATE INDEX idx_cre_tenant_session_time ON public.clinical_review_events USING btree (tenant_id, session_id, created_at DESC)`

**Triggers:**

- `trg_clinical_review_events_append_only`: `CREATE TRIGGER trg_clinical_review_events_append_only BEFORE DELETE OR UPDATE ON public.clinical_review_events FOR EACH ROW EXECUTE FUNCTION reject_clinical_review_event_mutation()`

**RLS Policies (`3`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `cre_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `((actor_subject = current_somnisense_actor_subject()) AND internal_session_in_active_tenant(session_id) AND ((has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_owned_by_actor(session_id)) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = clinical_review_events.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))))))` |
| `cre_restrictive_tenant` | `RESTRICTIVE` | `ALL` | `public` | `(tenant_id = current_somnisense_tenant_id())` | `(tenant_id = current_somnisense_tenant_id())` |
| `cre_select` | `PERMISSIVE` | `SELECT` | `public` | `((has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_owned_by_actor(session_id)) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = clinical_review_events.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject()))))))` | — |

---

#### `workflow_notifications`

Scoped clinician/staff/patient workflow notifications with immutable content (only read-state transition allowed on update).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `13`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=arw/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `notification_id` | `uuid` | NOT NULL | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NOT NULL | — |
| 3 | `recipient_user_id` | `uuid` | NULL | — |
| 4 | `recipient_subject` | `text` | NOT NULL | — |
| 5 | `recipient_role` | `text` | NOT NULL | — |
| 6 | `notification_type` | `text` | NOT NULL | — |
| 7 | `session_id` | `uuid` | NOT NULL | — |
| 8 | `report_id` | `uuid` | NULL | — |
| 9 | `title` | `text` | NOT NULL | — |
| 10 | `message` | `text` | NOT NULL | — |
| 11 | `created_by_subject` | `text` | NOT NULL | — |
| 12 | `created_at` | `timestamp with time zone` | NOT NULL | `now()` |
| 13 | `read_at` | `timestamp with time zone` | NULL | — |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `chk_wn_patient_only_released` | `CHECK` | `CHECK (((recipient_role <> 'patient'::text) OR (notification_type = 'REPORT_RELEASED'::text)))` | — |
| `workflow_notifications_created_by_subject_check` | `CHECK` | `CHECK (((char_length(created_by_subject) >= 1) AND (char_length(created_by_subject) <= 255)))` | — |
| `workflow_notifications_message_check` | `CHECK` | `CHECK (((char_length(message) >= 1) AND (char_length(message) <= 1000)))` | — |
| `workflow_notifications_notification_type_check` | `CHECK` | `CHECK ((notification_type = ANY (ARRAY['STUDY_SUBMITTED_FOR_REVIEW'::text, 'STUDY_RETURNED_FOR_CORRECTION'::text, 'STUDY_RESUBMITTED'::text, 'STUDY_REJECTED'::text, 'STUDY_CANCELLED'::text, 'REPORT_APPROVED'::text, 'REPORT_RELEASED'::text, 'REVISION_REQUESTED'::text])))` | — |
| `workflow_notifications_recipient_role_check` | `CHECK` | `CHECK ((recipient_role = ANY (ARRAY['researcher_analyst'::text, 'clinician_reviewer'::text, 'patient'::text])))` | — |
| `workflow_notifications_recipient_subject_check` | `CHECK` | `CHECK (((char_length(recipient_subject) >= 1) AND (char_length(recipient_subject) <= 255)))` | — |
| `workflow_notifications_title_check` | `CHECK` | `CHECK (((char_length(title) >= 1) AND (char_length(title) <= 160)))` | — |
| `fk_wn_session_report` | `FOREIGN KEY` | `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `workflow_notifications_recipient_user_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (recipient_user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `workflow_notifications_session_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` / `CASCADE` |
| `workflow_notifications_tenant_id_fkey` | `FOREIGN KEY` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` / `RESTRICT` |
| `workflow_notifications_created_at_not_null` | `n` | `NOT NULL created_at` | — |
| `workflow_notifications_created_by_subject_not_null` | `n` | `NOT NULL created_by_subject` | — |
| `workflow_notifications_message_not_null` | `n` | `NOT NULL message` | — |
| `workflow_notifications_notification_id_not_null` | `n` | `NOT NULL notification_id` | — |
| `workflow_notifications_notification_type_not_null` | `n` | `NOT NULL notification_type` | — |
| `workflow_notifications_recipient_role_not_null` | `n` | `NOT NULL recipient_role` | — |
| `workflow_notifications_recipient_subject_not_null` | `n` | `NOT NULL recipient_subject` | — |
| `workflow_notifications_session_id_not_null` | `n` | `NOT NULL session_id` | — |
| `workflow_notifications_tenant_id_not_null` | `n` | `NOT NULL tenant_id` | — |
| `workflow_notifications_title_not_null` | `n` | `NOT NULL title` | — |
| `workflow_notifications_pkey` | `PRIMARY KEY` | `PRIMARY KEY (notification_id)` | — |

**Indexes:**

- `idx_wn_recipient_unread`: `CREATE INDEX idx_wn_recipient_unread ON public.workflow_notifications USING btree (tenant_id, recipient_subject, read_at, created_at DESC)`
- `workflow_notifications_pkey`: `CREATE UNIQUE INDEX workflow_notifications_pkey ON public.workflow_notifications USING btree (notification_id)`

**Triggers:**

- `trg_workflow_notifications_immutable`: `CREATE TRIGGER trg_workflow_notifications_immutable BEFORE DELETE OR UPDATE ON public.workflow_notifications FOR EACH ROW EXECUTE FUNCTION enforce_workflow_notification_immutability()`

**RLS Policies (`4`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `wn_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `((created_by_subject = current_somnisense_actor_subject()) AND internal_session_in_active_tenant(session_id) AND ((has_somnisense_role('ROLE_researcher_analyst'::text) AND internal_session_owned_by_actor(session_id) AND (recipient_role = 'clinician_reviewer'::text)) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1    FROM session_reviewer_assignments sra   WHERE ((sra.session_id = workflow_notifications.session_id) AND (sra.reviewer_subject = current_somnisense_actor_subject())))) AND ((recipient_role <> 'patient'::text) OR ((recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id IS NOT NULL) AND (report_id IS NOT NULL) AND (EXISTS ( SELECT 1    FROM clinical_reports cr   WHERE ((cr.report_id = workflow_notifications.report_id) AND (cr.session_id = workflow_notifications.session_id) AND (cr.report_status = 'RELEASED'::text) AND (cr.released_at IS NOT NULL)))))))))` |
| `wn_restrictive_tenant` | `RESTRICTIVE` | `ALL` | `public` | `(tenant_id = current_somnisense_tenant_id())` | `(tenant_id = current_somnisense_tenant_id())` |
| `wn_select` | `PERMISSIVE` | `SELECT` | `public` | `((has_somnisense_role('ROLE_researcher_analyst'::text) AND (recipient_role = 'researcher_analyst'::text) AND (recipient_subject = current_somnisense_actor_subject())) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (recipient_role = 'clinician_reviewer'::text) AND (recipient_subject = current_somnisense_actor_subject())) OR (has_somnisense_role('ROLE_patient'::text) AND (recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id = current_somnisense_user_id()) AND (recipient_subject = current_somnisense_actor_subject())))` | — |
| `wn_update` | `PERMISSIVE` | `UPDATE` | `public` | `((has_somnisense_role('ROLE_researcher_analyst'::text) AND (recipient_role = 'researcher_analyst'::text) AND (recipient_subject = current_somnisense_actor_subject())) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (recipient_role = 'clinician_reviewer'::text) AND (recipient_subject = current_somnisense_actor_subject())) OR (has_somnisense_role('ROLE_patient'::text) AND (recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id = current_somnisense_user_id()) AND (recipient_subject = current_somnisense_actor_subject())))` | `((has_somnisense_role('ROLE_researcher_analyst'::text) AND (recipient_role = 'researcher_analyst'::text) AND (recipient_subject = current_somnisense_actor_subject())) OR (has_somnisense_role('ROLE_clinician_reviewer'::text) AND (recipient_role = 'clinician_reviewer'::text) AND (recipient_subject = current_somnisense_actor_subject())) OR (has_somnisense_role('ROLE_patient'::text) AND (recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id = current_somnisense_user_id()) AND (recipient_subject = current_somnisense_actor_subject())))` |

---

### 7. Security Audit Trail

#### `audit_logs`

Append-only security and governance audit trail (`UPDATE`/`DELETE`/`TRUNCATE` blocked by trigger).

- **Owner:** `somnisense_migrator` | **RLS Enabled:** `True` | **RLS Forced:** `True` | **Columns:** `8`
- **Table ACL:** `{somnisense_migrator=arwdDxtm/somnisense_migrator,somnisense_app=ar/somnisense_migrator}`

| # | Column | PostgreSQL Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `audit_id` | `bigint` | NOT NULL | `nextval('audit_logs_audit_id_seq'::regclass)` |
| 2 | `actor_subject` | `text` | NOT NULL | — |
| 3 | `actor_role` | `text` | NOT NULL | — |
| 4 | `action_type` | `text` | NOT NULL | — |
| 5 | `target_resource` | `text` | NOT NULL | — |
| 6 | `request_id` | `uuid` | NOT NULL | — |
| 7 | `outcome` | `text` | NOT NULL | — |
| 8 | `occurred_at` | `timestamp with time zone` | NOT NULL | `now()` |

**Constraints:**

| Name | Type | Definition | FK Action (`UPDATE`/`DELETE`) |
|---|---|---|---|
| `audit_logs_outcome_check` | `CHECK` | `CHECK ((outcome = ANY (ARRAY['ALLOW'::text, 'DENY'::text, 'ERROR'::text])))` | — |
| `audit_logs_action_type_not_null` | `n` | `NOT NULL action_type` | — |
| `audit_logs_actor_role_not_null` | `n` | `NOT NULL actor_role` | — |
| `audit_logs_actor_subject_not_null` | `n` | `NOT NULL actor_subject` | — |
| `audit_logs_audit_id_not_null` | `n` | `NOT NULL audit_id` | — |
| `audit_logs_occurred_at_not_null` | `n` | `NOT NULL occurred_at` | — |
| `audit_logs_outcome_not_null` | `n` | `NOT NULL outcome` | — |
| `audit_logs_request_id_not_null` | `n` | `NOT NULL request_id` | — |
| `audit_logs_target_resource_not_null` | `n` | `NOT NULL target_resource` | — |
| `audit_logs_pkey` | `PRIMARY KEY` | `PRIMARY KEY (audit_id)` | — |

**Indexes:**

- `audit_logs_pkey`: `CREATE UNIQUE INDEX audit_logs_pkey ON public.audit_logs USING btree (audit_id)`
- `idx_audit_logs_actor_action`: `CREATE INDEX idx_audit_logs_actor_action ON public.audit_logs USING btree (actor_subject, action_type)`
- `idx_audit_logs_occurred`: `CREATE INDEX idx_audit_logs_occurred ON public.audit_logs USING btree (occurred_at DESC)`

**Triggers:**

- `trg_audit_logs_immutable`: `CREATE TRIGGER trg_audit_logs_immutable BEFORE DELETE OR UPDATE ON public.audit_logs FOR EACH ROW EXECUTE FUNCTION reject_audit_mutation()`
- `trg_audit_logs_no_truncate`: `CREATE TRIGGER trg_audit_logs_no_truncate BEFORE TRUNCATE ON public.audit_logs FOR EACH STATEMENT EXECUTE FUNCTION reject_audit_mutation()`

**RLS Policies (`2`):**

| Policy | Mode | Cmd | Roles | USING | WITH CHECK |
|---|---|---|---|---|---|
| `audit_logs_insert` | `PERMISSIVE` | `INSERT` | `public` | — | `((current_somnisense_actor_subject() IS NOT NULL) AND (has_somnisense_role('ROLE_gateway_anonymous'::text) OR has_somnisense_role('ROLE_auth_resolver'::text) OR has_somnisense_role('ROLE_local_dev_provisioner'::text) OR has_somnisense_role('ROLE_system_worker'::text) OR has_somnisense_role('ROLE_system_recovery'::text) OR has_somnisense_role('ROLE_bff_session_store'::text) OR has_somnisense_role('ROLE_system_admin'::text) OR has_somnisense_role('ROLE_researcher_analyst'::text) OR has_somnisense_role('ROLE_clinician_reviewer'::text) OR has_somnisense_role('ROLE_ml_operator'::text) OR has_somnisense_role('ROLE_patient'::text)))` |
| `audit_logs_select` | `PERMISSIVE` | `SELECT` | `public` | `has_somnisense_role('ROLE_system_admin'::text)` | — |

---

## 4. Database Functions Catalog (`37` Functions, `9` `SECURITY DEFINER`)

| Function Signature | Return Type | Lang | Volatility | SecDef | Config (`search_path`) | ACL |
|---|---|---|---|---|---|---|
| `clinical_session_readable(p_session_id uuid)` | `boolean` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_actor_subject()` | `text` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_auth_issuer()` | `text` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_auth_subject()` | `text` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_fencing_generation()` | `bigint` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_gpu_lease_token()` | `uuid` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_tenant_id()` | `uuid` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_user_id()` | `uuid` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `current_somnisense_worker_lease_token()` | `uuid` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `enforce_clinical_report_immutability()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_clinical_report_initial_status()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_clinician_workflow_column_guards()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_finalized_recording_immutability()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `—` | `` |
| `enforce_inference_lease_monotonicity()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_patient_consent_event_invariants()` | `trigger` | `plpgsql` | `VOLATILE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_patient_user_link_non_synthetic()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_predicted_event_interval_fencing()` | `trigger` | `plpgsql` | `VOLATILE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_prediction_run_lineage_immutability()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `` |
| `enforce_prediction_run_worker_fencing()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_recording_session_role_column_guards()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `enforce_study_asset_version_immutability()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `` |
| `enforce_workflow_notification_immutability()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `has_somnisense_role(target_role text)` | `boolean` | `sql` | `STABLE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `internal_patient_in_active_tenant(p_patient_id uuid)` | `boolean` | `sql` | `STABLE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `internal_resolve_released_patient_recipient(p_patient_id uuid)` | `TABLE(user_id uuid, oidc_subject text)` | `sql` | `VOLATILE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `internal_resolve_released_patient_recipient(p_patient_id uuid, p_session_id uuid, p_report_id uuid)` | `TABLE(user_id uuid, oidc_subject text)` | `sql` | `STABLE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `internal_session_in_active_tenant(p_session_id uuid)` | `boolean` | `sql` | `STABLE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `internal_session_owned_by_actor(p_session_id uuid)` | `boolean` | `sql` | `STABLE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator,somnisense_app=X/somnisense_migrator}` |
| `reject_asset_mapping_decision_mutation()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `` |
| `reject_audit_mutation()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `—` | `` |
| `reject_clinical_review_event_mutation()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `reject_finalized_p2_asset_mutation()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `reject_finalized_stream_asset_mutation()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `—` | `` |
| `reject_patient_consent_mutation()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `reject_prediction_run_asset_input_mutation()` | `trigger` | `plpgsql` | `VOLATILE` | `False` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `sync_patient_tenant_link_after_insert()` | `trigger` | `plpgsql` | `VOLATILE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |
| `sync_recording_session_tenant_map_after_insert()` | `trigger` | `plpgsql` | `VOLATILE` | `True` | `search_path=pg_catalog, public` | `{somnisense_migrator=X/somnisense_migrator}` |

> Every `SECURITY DEFINER` function is owned by `somnisense_migrator` and pins `search_path=pg_catalog, public`. Trigger functions have `EXECUTE` withheld from `somnisense_app`.

---

## 5. Flyway Migration History (`V1`–`V25`)

| Version | Migration File | Purpose |
|---:|---|---|
| `V1` | [`V1__initial_core_schema.sql`](../../backend/src/main/resources/db/migration/V1__initial_core_schema.sql) | Initial core schema (`patients`, `recording_sessions`, `stream_assets`, `signal_quality_assessments`, `model_versions`, `prediction_runs`, `predicted_event_intervals`, `session_reviewer_assignments`, `audit_logs`). |
| `V2` | [`V2__roles_and_seed_models.sql`](../../backend/src/main/resources/db/migration/V2__roles_and_seed_models.sql) | Database role grants and initial model registry seed rows. |
| `V3` | [`V3__retention_and_timeline_constraints.sql`](../../backend/src/main/resources/db/migration/V3__retention_and_timeline_constraints.sql) | Data retention and timeline integrity constraints. |
| `V4` | [`V4__tighten_app_role_privileges.sql`](../../backend/src/main/resources/db/migration/V4__tighten_app_role_privileges.sql) | Tightened `somnisense_app` role privileges (least privilege baseline). |
| `V5` | [`V5__active_run_unique_index.sql`](../../backend/src/main/resources/db/migration/V5__active_run_unique_index.sql) | Partial unique index preventing TOCTOU duplicate concurrent active inference runs per session. |
| `V6` | [`V6__register_qualified_p6b_model.sql`](../../backend/src/main/resources/db/migration/V6__register_qualified_p6b_model.sql) | Registered qualified `P6B_Hardened6B_DualPath_PlattCal_v1` model version metadata (bundle remains external/unprovisioned). |
| `V7` | [`V7__recording_session_finalization.sql`](../../backend/src/main/resources/db/migration/V7__recording_session_finalization.sql) | Recording session finalization columns and finalized-asset mutation guards. |
| `V8` | [`V8__prediction_run_quality_reference.sql`](../../backend/src/main/resources/db/migration/V8__prediction_run_quality_reference.sql) | Composite FK binding `prediction_runs.quality_assessment_id` to the same session QC assessment. |
| `V9` | [`V9__harden_prediction_run_lineage_immutability.sql`](../../backend/src/main/resources/db/migration/V9__harden_prediction_run_lineage_immutability.sql) | Hardened `prediction_runs` write-once lineage and terminal immutability trigger. |
| `V10` | [`V10__identity_tenant_lifecycle_foundation.sql`](../../backend/src/main/resources/db/migration/V10__identity_tenant_lifecycle_foundation.sql) | M3-A identity & tenant lifecycle (`tenants`, `users`, `platform_roles`, `tenant_memberships`, `tenant_patient_links`, `session_tenant_map`, `session_owner_user_map`). |
| `V11` | [`V11__oidc_bff_session_and_authorized_client.sql`](../../backend/src/main/resources/db/migration/V11__oidc_bff_session_and_authorized_client.sql) | M3-B OIDC BFF persistence (`spring_session`, `spring_session_attributes`, `oauth2_authorized_client`, `oidc_provider_sessions`). |
| `V12` | [`V12__rls_context_helpers_and_policies.sql`](../../backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql) | M3-C transaction-scoped GUC helper functions, `ENABLE/FORCE ROW LEVEL SECURITY`, mapping-sync triggers, and RLS policies. |
| `V13` | [`V13__m5_patient_consent_durable_queue_and_gpu_leases.sql`](../../backend/src/main/resources/db/migration/V13__m5_patient_consent_durable_queue_and_gpu_leases.sql) | M5 `patient_user_links`, append-only `patient_consent_events`, durable queue columns, and `inference_resource_leases`. |
| `V14` | [`V14__durable_retry_scheduling.sql`](../../backend/src/main/resources/db/migration/V14__durable_retry_scheduling.sql) | Durable retry scheduling columns, constraints, and jitter/backoff state checks on `prediction_runs`. |
| `V15` | [`V15__p13_identity_rbac_patient_domain.sql`](../../backend/src/main/resources/db/migration/V15__p13_identity_rbac_patient_domain.sql) | P1.3 tenant-scoped patient domain foundation (`patients.tenant_id`, pseudonym uniqueness per tenant, attribution, hardened `patients_insert` RLS). |
| `V16` | [`V16__p13_closeout_least_privilege_rls.sql`](../../backend/src/main/resources/db/migration/V16__p13_closeout_least_privilege_rls.sql) | P1.3 closeout least-privilege RLS: removed `ROLE_system_admin` from `patients_select` and `tenant_patient_links_select`. |
| `V17` | [`V17__p2_study_metadata_versioning_and_upload.sql`](../../backend/src/main/resources/db/migration/V17__p2_study_metadata_versioning_and_upload.sql) | P2 study metadata lifecycle, immutable multi-file `study_asset_versions`, and append-only `asset_mapping_decisions`. |
| `V18` | [`V18__p2_hardening_triggers_and_constraints.sql`](../../backend/src/main/resources/db/migration/V18__p2_hardening_triggers_and_constraints.sql) | P2 hardening: finalized-session immutability triggers and constraints on `study_asset_versions` and `asset_mapping_decisions`. |
| `V19` | [`V19__p2_closeout_asset_immutability_hardening.sql`](../../backend/src/main/resources/db/migration/V19__p2_closeout_asset_immutability_hardening.sql) | P2 closeout: locked `logical_channel_key`, `stream_kind`, detection/mapping/validation fields, and `is_current` transition guards. |
| `V20` | [`V20__p3_asset_to_inference_bridge_and_provenance.sql`](../../backend/src/main/resources/db/migration/V20__p3_asset_to_inference_bridge_and_provenance.sql) | P3 asset-to-inference bridge: `prediction_run_asset_inputs` immutable provenance table and run-input triggers/RLS. |
| `V21` | [`V21__p4_clinical_workflow_reporting_and_notifications.sql`](../../backend/src/main/resources/db/migration/V21__p4_clinical_workflow_reporting_and_notifications.sql) | P4 clinical workflow state machine on `recording_sessions`, versioned `clinical_reports`, `clinical_review_events`, and `workflow_notifications`. |
| `V22` | [`V22__p4_hardening_patient_pdf_and_rls_guards.sql`](../../backend/src/main/resources/db/migration/V22__p4_hardening_patient_pdf_and_rls_guards.sql) | P4 hardening: initial report status trigger, patient-safe PDF storage URI fields, clinician column-guard triggers, and RLS fixes. |
| `V23` | [`V23__p6_clinical_integrity_and_composite_fk_hardening.sql`](../../backend/src/main/resources/db/migration/V23__p6_clinical_integrity_and_composite_fk_hardening.sql) | P6 security/reliability hardening: `released_*` lock while `APPROVED`, dual-role non-owner guard, `fk_cr_session_patient` composite FK. |
| `V24` | [`V24__p7_release_notification_linked_patient_subject.sql`](../../backend/src/main/resources/db/migration/V24__p7_release_notification_linked_patient_subject.sql) | P7 release-notification recipient lookup (`users_migrator_release_recipient_select` + 1-arg `internal_resolve_released_patient_recipient`). |
| `V25` | [`V25__p7_release_recipient_least_privilege_hardening.sql`](../../backend/src/main/resources/db/migration/V25__p7_release_recipient_least_privilege_hardening.sql) | P7 blocker closure: tightened migrator policies, added `STABLE SECURITY DEFINER` 3-arg `internal_resolve_released_patient_recipient`, revoked `EXECUTE` on superseded 1-arg overload. |

---

## 6. Developer SQL Examples (RLS-Safe, Read-Only)

Always run application queries inside a transaction with transaction-local GUCs bound:

```sql
-- 1. Inspect studies in an active tenant as researcher_analyst
BEGIN;
SELECT set_config('somnisense.tenant_id', '<tenant-uuid>', true);
SELECT set_config('somnisense.actor_subject', '<oidc-sub>', true);
SELECT set_config('somnisense.actor_roles', 'ROLE_researcher_analyst', true);

SELECT session_id, patient_id, sync_contract, clinical_workflow_status, finalized_at
FROM public.recording_sessions
ORDER BY created_at DESC
LIMIT 20;
COMMIT;
```

```sql
-- 2. Inspect current immutable asset versions for a study
SELECT asset_version_id, logical_channel_key, stream_kind, version_number,
       is_current, mapping_status, validation_status, sha256_hex
FROM public.study_asset_versions
WHERE session_id = '<session-uuid>'
ORDER BY logical_channel_key, version_number;
```

```sql
-- 3. Verify released clinical reports and linked patient recipient (V25)
SELECT report_id, version_number, report_status, approved_at, released_at, pdf_sha256_hex
FROM public.clinical_reports
WHERE session_id = '<session-uuid>'
ORDER BY version_number DESC;
```

```sql
-- 4. Inspect inference run input provenance (exact pinned asset versions)
SELECT i.run_id, i.asset_version_id, i.legacy_stream_asset_id, i.logical_channel_key, i.sha256_hex
FROM public.prediction_run_asset_inputs i
WHERE i.run_id = '<run-uuid>';
```

---

## 7. Local Developer Connection Guidance (No Credentials)

- **PostgreSQL version:** `19.0` (`postgres:19.0-alpine3.23` or local Windows PG19 binaries).
- **Required env vars:** `SOMNISENSE_DB_HOST`, `SOMNISENSE_DB_PORT`, `SOMNISENSE_DB_NAME`, `SOMNISENSE_APP_USER` (`somnisense_app`), `SOMNISENSE_APP_PASSWORD` (runtime only), `SOMNISENSE_MIGRATOR_USER` (`somnisense_migrator`), `SOMNISENSE_MIGRATOR_PASSWORD` (migrations/offline bootstrap only).
- **Never** run the Spring Boot runtime as `postgres` or `somnisense_migrator`. Keep `SPRING_FLYWAY_ENABLED=false` against already-migrated targets.
- For full bootstrap, restore, and RLS verification steps, see [`database/README.md`](database/README.md).
