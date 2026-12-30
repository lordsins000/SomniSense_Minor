# SOMNISENSE ADVANCED — M3-C-G1 PostgreSQL RLS & Transaction-Scoped Tenant Context Architecture

- **Milestone:** `M3-C-G1` (Final Design Closure — Read-Only Architecture Audit, Zero Code/Schema Changes)
- **Role:** Principal AI Architect (lead), Database Schema Investigator, Backend Transaction Investigator
- **Date:** `2026-12-09`
- **Status:** `D1–D3 APPROVED; FINAL DESIGN CLOSURE — M3-C IMPLEMENTATION REMAINS UNAUTHORIZED`
- **Baseline:** `M3-A PASS`, `M3-B PASS`, Flyway `V1`–`V11` frozen, PostgreSQL `19` (`somnisense_advanced`), `somnisense_app` runtime role, `somnisense_migrator` owner/migrator role, `M1`/`M2`/`SOMNISENSE Basic` frozen.

---

## 1. Purpose, Approved Decisions (`D1`–`D3`) & Trust Boundary

This specification defines the PostgreSQL Row-Level Security (`RLS`) and Spring Boot transaction-scoped context architecture for **M3-C** under the three approved Project Lead decisions:
- **D1 — Option A:** `ENABLE` and `FORCE ROW LEVEL SECURITY` on all four `V11` BFF tables (`spring_session`, `spring_session_attributes`, `oauth2_authorized_client`, `oidc_provider_sessions`) gated to a dedicated `ROLE_bff_session_store` transaction context (no second HikariCP pool; explicit `@Transactional` boundaries around Spring Session, `JdbcOAuth2AuthorizedClientService`, and `SessionRevocationService`).
- **D2 — Explicit Active Tenant:** All clinical and research data access—including `system_admin`—requires an explicitly bound active `somnisense.tenant_id`. Cross-tenant governance remains separately authorized and audit-logged.
- **D3 — Global Pseudonym Uniqueness:** Preserve `V1` global `UNIQUE(patient_pseudonym)` and `409 PATIENT_PSEUDONYM_UNAVAILABLE` handling; no uniqueness schema change.

### GUC-Backed RLS Trust Boundary (Non-Negotiable Reality)
Custom PostgreSQL GUCs set via `set_config('somnisense.*', ..., true)` (`is_local = true`) are **application-set transaction-local variables** owned by the active `somnisense_app` connection:
- **What GUC-backed RLS protects against:** Accidental missing `tenant_id`, ownership, or role predicates in Spring Data JPA, Hibernate, or `JdbcOperations` (defense-in-depth at the database layer), preventing cross-tenant and cross-role data leakage across application bugs.
- **What GUC-backed RLS does NOT protect against:** Arbitrary SQL injection, unparameterized dynamic SQL, or compromised `somnisense_app` database credentials (any SQL running on the `somnisense_app` session can call `set_config(...)` or `SET LOCAL`).
- **Mandatory Compensating Controls:** Trusted Spring Boot BFF/Gateway enforcement (`AccountLifecycleFilter`, `@PreAuthorize`, `SessionAccessGuard`, `IdentityLifecycleService`), strictly parameterized JPA/JDBC queries (`PreparedStatement` only; zero string concatenation), least-privilege `somnisense_app` (`rolsuper=false`, `rolbypassrls=false`, `0` owned tables), and immutable `V1`/`V7`/`V9` triggers.

**Production multi-tenant isolation is NOT claimed until M3-C implementation, adversarial testing (`AT-1`–`AT-20`), and independent security sign-off pass.**

---

## 2. Live PostgreSQL 19 Role, Ownership & Function Audit (Workstream 3)

Verified directly against live `somnisense-advanced-postgres` (`somnisense_advanced`) and `V1`–`V11` migrations:

| Check | Observed Live State | Verdict |
|---|---|---|
| `somnisense_app` attributes | `rolsuper=false`, `rolbypassrls=false`, `rolcreatedb=false`, `rolcreaterole=false`, `rolinherit=false` | **PASS** (cannot bypass RLS) |
| `somnisense_migrator` attributes | `rolsuper=false`, `rolbypassrls=false`, `rolcreatedb=false`, `rolcreaterole=false`, `rolinherit=false` | **PASS** (migration authority) |
| `somnisense_pg_admin` attributes | `rolsuper=true`, `rolbypassrls=true`, `rolcreatedb=true`, `rolcreaterole=true` | **ADMIN/OFFLINE ONLY** |
| Table ownership (`public.*`) | **All 22 tables** (`21` app/identity/session + `flyway_schema_history`) owned by `somnisense_migrator` | **PASS** (`somnisense_app` owns `0` tables) |
| Schema `public` & Sequences | `CREATE` revoked from `PUBLIC` & `somnisense_app` (`V2`); `audit_logs_audit_id_seq` `USAGE` granted only to `somnisense_app` & `somnisense_migrator` | **PASS** |
| Trigger functions (`public.*`) | `reject_audit_mutation`, `reject_finalized_stream_asset_mutation`, `enforce_finalized_recording_immutability`, `enforce_prediction_run_lineage_immutability` — all `prosecdef=false` (`SECURITY INVOKER`), owned by `somnisense_migrator` | **PASS** |

### Referential Integrity & Uniqueness Side-Channel Analysis
1. **`patients.patient_pseudonym` (`V1` `UNIQUE` — Decision D3):** Global uniqueness raises `23505` on cross-tenant pseudonym collisions; `SessionService.createSession` catches `DataIntegrityViolationException` and returns `409 PATIENT_PSEUDONYM_UNAVAILABLE` without disclosing the owning tenant.
2. **Cross-Tenant UUID Probing via FKs (`23503` vs `42501`):** Every child table `WITH CHECK` policy (`recording_sessions`, `session_reviewer_assignments`, `stream_assets`, `signal_quality_assessments`, `prediction_runs`, `predicted_event_intervals`, `session_tenant_map`, `session_owner_user_map`, `tenant_patient_links`, `patient_user_links`) explicitly checks parent visibility within the current tenant (`EXISTS (SELECT 1 FROM ...)`), forcing cross-tenant parent UUIDs to fail closed with `42501` instead of linking or probing FKs.
3. **`SECURITY INVOKER` Trigger (`V7` `reject_finalized_stream_asset_mutation`):** Runs under `somnisense_app` RLS visibility; hidden sessions evaluate to `NULL` `finalized_at` and fail closed (`23514`).

---

## 3. PostgreSQL RLS, `SET LOCAL` Context & Policy Semantics (Workstream 2)

### 3.1 Canonical Transaction-Local Context Variables (GUCs)
Every JDBC transaction executed by `somnisense_app` binds `is_local = true` GUCs via parameterized `SELECT set_config(..., ?, true)`:

| GUC Name | Semantics | Fail-Closed Default (Unset / `''`) |
|---|---|---|
| `somnisense.tenant_id` | Active `tenants.tenant_id` UUID (required for all clinical/research operations per **D2**) | `''` -> `NULL` -> **0 tenant rows** |
| `somnisense.user_id` | Authenticated `users.user_id` UUID | `''` -> `NULL` -> **0 user-owned rows** |
| `somnisense.actor_subject` | Authenticated `oidc_subject`, `'anonymous'`, `'system_worker'`, `'system_recovery'`, or `'bff_session_store'` | `''` -> denied on protected writes |
| `somnisense.actor_roles` | Comma-delimited canonical role tokens (exact array match) | `''` -> **no role access** |
| `somnisense.auth_issuer` | Exact IdP `oidc_issuer` bound strictly during pre-auth resolution (`ROLE_auth_resolver` / `ROLE_local_dev_provisioner`) | `''` -> **0 identity-resolver rows** |
| `somnisense.auth_subject` | Exact IdP `oidc_subject` bound strictly during pre-auth resolution (`ROLE_auth_resolver` / `ROLE_local_dev_provisioner`) | `''` -> **0 identity-resolver rows** |

All GUC helper functions (`current_somnisense_tenant_id()`, `current_somnisense_user_id()`, `current_somnisense_actor_subject()`, `current_somnisense_auth_issuer()`, `current_somnisense_auth_subject()`, `has_somnisense_role(TEXT)`) are `STABLE SECURITY INVOKER` owned by `somnisense_migrator` (`GRANT EXECUTE` to `somnisense_app`) and validate UUIDs via regex before casting so malformed inputs evaluate safely to `NULL` (`false`).

### 3.1a Internal Mapping-Table Predicate Contract & Continuity Triggers (`Finding 1` / `LP-1`)
To keep `session_tenant_map` and `tenant_patient_links` hidden from direct `SELECT` by `ROLE_clinician_reviewer`, `ROLE_patient`, `ROLE_system_worker`, and `ROLE_system_recovery` while preserving dependent `L1`–`L3` RLS policies, `FORCE ROW LEVEL SECURITY`, and **full continuity for newly inserted M3+ records**:

1. **Exact `SECURITY DEFINER` Boolean Predicate Contract:**
   - Functions owned by `somnisense_migrator`:
     - `internal_session_in_active_tenant(p_session_id UUID) RETURNS BOOLEAN`
     - `internal_patient_in_active_tenant(p_patient_id UUID) RETURNS BOOLEAN`
   - **Hardening & Semantics:**
     - `STABLE SECURITY DEFINER`, `SET search_path = pg_catalog, public`, all table references schema-qualified (`public.session_tenant_map`, `public.tenant_patient_links`).
     - `REVOKE ALL ON FUNCTION ... FROM PUBLIC`; `GRANT EXECUTE ... TO somnisense_app`.
     - **Exact supplied UUID match** (`stm.session_id = p_session_id` / `tpl.patient_id = p_patient_id`) **AND active tenant match** (`stm.tenant_id = public.current_somnisense_tenant_id()` / `tpl.tenant_id = public.current_somnisense_tenant_id()`).
     - Returns strictly **`BOOLEAN`** (`FALSE` via `EXISTS`/`COALESCE` for `NULL` UUID, unset/malformed `tid()`, missing record, or cross-tenant record). Never returns rows or text.
     - **No `SET ROLE somnisense_migrator`:** `somnisense_app` has `rolinherit = false` and zero membership in `somnisense_migrator`; runtime `SET ROLE somnisense_migrator` fails (`42501`). Policies on `session_tenant_map` and `tenant_patient_links` permit `current_user = 'somnisense_migrator'` internally under `FORCE ROW LEVEL SECURITY` while direct `SELECT` by `somnisense_app` denies unprivileged roles (`0` rows).
2. **Trusted New-Record Mapping Continuity (`AFTER INSERT` Triggers):**
   - `V12` revokes `INSERT` on `session_tenant_map` and `tenant_patient_links` from `somnisense_app` (`REVOKE INSERT`), preventing runtime mapping forgery.
   - To ensure newly inserted `patients` and `recording_sessions` (carrying direct non-null `tenant_id = tid()`) automatically populate `tenant_patient_links` and `session_tenant_map` for `pat_in_tid()` / `sess_in_tid()` (`session_reviewer_assignments`, `session_owner_user_map`, `ROLE_system_recovery`, and future M5 `patient_user_links`):
     - `V12` installs `AFTER INSERT` `SECURITY DEFINER` triggers (`trg_patients_sync_tenant_link`, `trg_recording_sessions_sync_tenant_map`, owned by `somnisense_migrator`, `SET search_path = pg_catalog, public`) that insert `(NEW.tenant_id, NEW.patient_id)` into `public.tenant_patient_links` and `(NEW.session_id, NEW.tenant_id)` into `public.session_tenant_map` (`ON CONFLICT DO NOTHING`) inside the same transaction.
     - Mapping tables remain **pure `L0`** (`sess_in_tid()` / `pat_in_tid()` query only `session_tenant_map` / `tenant_patient_links`), preserving the **100% acyclic `L0`–`L4` DAG**.

### 3.2 Canonical Execution-Role Registry (Single Source of Truth)

| Role Token | Origin / Profile | Required GUCs | Permitted Tables & Operations | Context Establishment Path |
|---|---|---|---|---|
| `ROLE_researcher_analyst` | `tenant_memberships` (`ACTIVE`, any profile) | `tenant_id`, `user_id`, `actor_subject`, `actor_roles` | Tenant-scoped `patients`, `recording_sessions` (`owner_subject = sub()` for `UPDATE`), `tenant_patient_links`, `session_tenant_map`, `session_owner_user_map`, `session_reviewer_assignments` (owned sessions), `stream_assets`, `signal_quality_assessments`, `prediction_runs`, `predicted_event_intervals` (`SELECT`), `model_versions` (`SELECT`), `audit_logs` (`INSERT`) | `AccountLifecycleFilter` -> `DbContextHolder` -> `TenantContextJpaTransactionManager.doBegin` |
| `ROLE_clinician_reviewer` | `tenant_memberships` (`ACTIVE`, any profile) | `tenant_id`, `user_id`, `actor_subject`, `actor_roles` | **Assigned sessions only:** `SELECT` on `recording_sessions` matching `session_reviewer_assignments.reviewer_subject = sub()`, linked `patients`, `stream_assets`, `signal_quality_assessments`, `prediction_runs`, `predicted_event_intervals`, own `session_reviewer_assignments`, `model_versions`; `audit_logs` (`INSERT`). **Zero** `session_owner_user_map` access and **zero** writes to clinical data. | `AccountLifecycleFilter` -> `DbContextHolder` -> `TenantContextJpaTransactionManager.doBegin` |
| `ROLE_ml_operator` | `tenant_memberships` (`ACTIVE`, any profile) | `tenant_id`, `user_id`, `actor_subject`, `actor_roles` | `model_versions` (`SELECT`), `audit_logs` (`INSERT`). Zero clinical session/patient access. | `AccountLifecycleFilter` -> `DbContextHolder` -> `TenantContextJpaTransactionManager.doBegin` |
| `ROLE_patient` | `tenant_memberships` (`ACTIVE`, future M5 portal) | `tenant_id`, `user_id`, `actor_subject`, `actor_roles` | **M3-C Zero Clinical Base-Table Access (M5 Deferred):** `SELECT` **only** on own `ACTIVE` `patient_user_links` (`user_id = uid()`) scoped to active `tid()` via `tenant_patient_links`; `audit_logs` (`INSERT`). **Zero `SELECT`** on base `patients`, `recording_sessions`, `stream_assets`, `signal_quality_assessments`, `prediction_runs`, `predicted_event_intervals`, `session_reviewer_assignments`, or `session_owner_user_map`. Future M5 summary portal must use explicit field projection + tenant-scoped authorization. | `AccountLifecycleFilter` -> `DbContextHolder` -> `TenantContextJpaTransactionManager.doBegin` |
| `ROLE_system_admin` | `platform_roles` (`system_admin`, any profile) | `user_id`, `actor_subject`, `actor_roles`; plus **`tenant_id` mandatory for all clinical/research tables (D2)** | Platform governance (`tenants`, `users`, `platform_roles`, `tenant_memberships`, `patient_user_links`, `audit_logs` `SELECT`/`INSERT`). Clinical tables **strictly scoped to `tenant_id = tid()`**. **Zero** direct `SELECT`/`INSERT`/`UPDATE`/`DELETE` on the 4 `V11` BFF tables (`spring_session*`, `oauth2_authorized_client`, `oidc_provider_sessions`); user suspension delegates targeted cleanup to `ROLE_bff_session_store` (`REQUIRES_NEW`). | `AccountLifecycleFilter` -> `DbContextHolder` -> `TenantContextJpaTransactionManager.doBegin` |
| `ROLE_auth_resolver` | Internal pre-auth resolver (any profile) | `auth_issuer`, `auth_subject`, `actor_subject='auth_resolver'`, `actor_roles` | Exact `(oidc_issuer, oidc_subject)` lookup on `users`, `PENDING_ACTIVATION`-only `INSERT` on `users` (**zero `UPDATE` on `users`**), `SELECT` on matching `platform_roles`/`tenant_memberships`/`tenants`, `audit_logs` (`INSERT`). **Never** activates users, updates status, or grants roles. | `jwtAuthConverter`, `somnisenseOidcUserService`, `AccountLifecycleFilter`, `GovernanceAdminController` `/me` |
| `ROLE_local_dev_provisioner` | Strictly `@Profile("local")` + `local-dev-auth-enabled=true` | `auth_issuer='somnisense-local-dev'`, `auth_subject`, `tenant_id` (`default_research_tenant`), `actor_roles` | Local-dev synthetic user/role provisioning on `users`, `platform_roles`, `tenant_memberships` (`local` profile only; fails closed outside `local`). | `LocalDevAuthController` / `IdentityLifecycleService.ensureLocalDevUserProvisioned` |
| `ROLE_system_worker` | Internal async inference executor (`somni-infer-*`) | `tenant_id` (session tenant), `actor_subject='system_worker'`, `actor_roles` | Minimal inference scope in `tid()`: `SELECT`/`UPDATE` on `recording_sessions` & `prediction_runs` (legacy tenant check via `internal_session_in_active_tenant`); **`INSERT` only** on `predicted_event_intervals` (zero `SELECT`/`UPDATE`/`DELETE`) and `audit_logs`. Zero access to `patients`, `session_tenant_map`, `tenant_patient_links`, `stream_assets`, `signal_quality_assessments`, or `model_versions`. | `InferenceOrchestrationService.executeRunAsync` explicit `DbContextHolder.runWithWorkerContext` |
| `ROLE_system_recovery` | Internal **startup-only** single-shot recovery (`AtomicBoolean`) | **`tenant_id` (D2 per-tenant loop)**, `actor_subject='system_recovery'`, `actor_roles` | Enumerates `ACTIVE` `tenants` (`SELECT tenant_id` only), then binds **each tenant's `tid()` explicitly** to `SELECT`/`UPDATE` `prediction_runs` via `internal_session_in_active_tenant(session_id)` **only** where `job_status IN ('QUEUED','LOADING_CHECKPOINTS','EXTRACTING_FEATURES','INFERRING','CALIBRATING','POSTPROCESSING')` (`WITH CHECK (job_status = 'FAILED')`); `audit_logs` (`INSERT`). Zero direct mapping-table or clinical-table access. | `InferenceOrchestrationService.recoverOrphanedRunsOnStartup` (`ApplicationReadyEvent`, single-shot `AtomicBoolean`) |
| `ROLE_bff_session_store` | Internal HTTP session / OIDC BFF correlation (**D1 Option A**) | `actor_subject='bff_session_store'`, `actor_roles` | `SELECT, INSERT, UPDATE, DELETE` on `spring_session`, `spring_session_attributes`, `oauth2_authorized_client`, `oidc_provider_sessions` + `audit_logs` (`INSERT`). Covers HTTP session lifecycle, back-channel logout, and **targeted `principal_name = ?` revocation** upon admin suspension (`REQUIRES_NEW` invoked by `SessionRevocationService`). Zero clinical/identity table access. | Wrapped `@Transactional` BFF session/client/logout/revocation boundaries (`SessionRepositoryFilter`, `JdbcOAuth2AuthorizedClientService`, `JdbcOidcSessionRegistry`, `SessionRevocationService`) |
| `ROLE_gateway_anonymous` | Unauthenticated gateway (`401`/`403`/logout audit) | `actor_subject='anonymous'`, `actor_roles` | `audit_logs` (`INSERT` only). Zero read/write access to any other table. | `SecurityConfig` entry points / `AccountLifecycleFilter` -> `AuditService.recordIndependent` (`REQUIRES_NEW`) |

### 3.3 PostgreSQL `PERMISSIVE` vs. `RESTRICTIVE` Policy Combination Semantics
In PostgreSQL, for a given `(table, command)`:
- All applicable **`PERMISSIVE`** (`polpermissive = true`) policies are combined with logical **`OR`** (a row passes if *any* permissive policy allows it).
- All applicable **`RESTRICTIVE`** (`polpermissive = false`) policies are combined with logical **`AND`** on top of the permissive result (a row passes **only** if at least one permissive policy passes **AND every** restrictive policy passes).

**Security Design Rule:**
- Never place a broad `PERMISSIVE` policy (e.g., `ROLE_patient` on `recording_sessions` or `ROLE_auth_resolver` on `users`) alongside another table policy without ensuring either (a) each `PERMISSIVE` policy is strictly self-contained and mutually non-broadening, or (b) a **`RESTRICTIVE`** baseline policy enforces mandatory invariants (e.g., `RESTRICTIVE` tenant-isolation guard `tenant_id = tid()` on direct tenant tables for all clinical roles, ensuring no permissive role policy can ever leak cross-tenant rows).
- Every `CREATE POLICY` in `V12+` must be verified post-migration against `pg_policy` (`polname`, `polcmd`, `polpermissive`, `pg_get_expr(polqual, polrelid)`, `pg_get_expr(polwithcheck, polrelid)`).

---

## 4. Spring Boot Transaction & Connection-Pool Integration (Workstream 4)

```mermaid
sequenceDiagram
    participant Req as HTTP Request / Worker
    participant Filter as Auth + AccountLifecycleFilter
    participant Ctx as DbContextHolder (ThreadLocal Snapshot)
    participant TxMgr as TenantContextJpaTransactionManager
    participant PG as PostgreSQL 19 (HikariCP Pool=8)

    Req->>Filter: Authenticate + resolve user_id, roles, active_tenant_id (or internal role)
    Filter->>Ctx: Bind immutable DbExecutionContext (ThreadLocal is NEVER relied on alone!)
    Req->>TxMgr: @Transactional / TransactionTemplate (readTx / writeTx / REQUIRES_NEW)
    TxMgr->>PG: Borrow Connection, super.doBegin() (autoCommit = false)
    TxMgr->>PG: PreparedStatement: SELECT set_config('somnisense.*', ?, true) x6
    alt Context binding fails
        TxMgr->>PG: Rollback + evict broken connection (ZERO app SQL runs!)
        TxMgr-->>Req: Fail closed (500/503)
    else Context verified
        TxMgr->>PG: Execute JPA/Hibernate & JdbcOperations SQL on same Connection
        TxMgr->>PG: COMMIT / ROLLBACK (PG auto-clears all is_local=true GUCs)
    end
    Filter->>Ctx: finally { DbContextHolder.clear(); }
```

### 4.1 Resolved Transaction & Audit Findings (`W1` + Startup Recovery)
1. **Single `JpaTransactionManager` + `TransactionTemplate` (`doBegin` Hook):** Subclassing `JpaTransactionManager` (`TenantContextJpaTransactionManager`) binds all `6` GUCs on the exact `Connection` right after `super.doBegin(...)` verifies `autoCommit == false`, covering `@Transactional`, `readTx`, `writeTx`, and `Propagation.REQUIRES_NEW` (`AuditService.recordIndependent`, `hikari.maximum-pool-size = 8 >= 2`). `Propagation.NESTED` remains unsupported/prohibited.
2. **`W1` & `Finding 2` — Transactional Wrapping & Targeted BFF Revocation (`D1 Option A`):**
   - `JdbcOAuth2AuthorizedClientService` (`OidcBffConfiguration.java`) and `SessionRevocationService.removeAuthorizedClient` are currently **non-transactional**.
   - Under **D1 Option A**, M3-C must wrap `OAuth2AuthorizedClientService`, `SessionRevocationService.removeAuthorizedClient`, and Spring Session `SessionRepository` callbacks in `@Transactional` boundaries under `TenantContextJpaTransactionManager` with `ROLE_bff_session_store`.
   - **Targeted Admin Suspension Path (`Finding 2`):** When an authorized `ACTIVE` `system_admin` suspends a user in `IdentityLifecycleService.updateAccountStatus` (after verifying non-self-suspension, non-last-admin, and writing `audit_logs`), `SessionRevocationService.revokeAllSessionsForUser(targetUser)` executes inside a **`Propagation.REQUIRES_NEW` `@Transactional` boundary** explicitly bound to **`ROLE_bff_session_store`**, performing targeted `WHERE principal_name = ?` cleanup across `spring_session`, `oidc_provider_sessions`, and `oauth2_authorized_client` while `ROLE_system_admin` itself holds zero `SELECT` or `DELETE` access on any `V11` BFF table.
3. **Startup Orphan Recovery (`InferenceOrchestrationService.recoverOrphanedRunsOnStartup` — Reconciled with D2):**
   - Guarded by an `AtomicBoolean` single-shot flag invoked strictly on `ApplicationReadyEvent` (rejecting any post-startup re-invocation).
   - Step 1: Enumerates `ACTIVE` `tenant_id` values from `tenants` under `ROLE_system_recovery` (no clinical tables accessed).
   - Step 2: Iterates per `tenantId`, opening a dedicated `TransactionTemplate` (`writeTx`) wrapped in `try { DbContextHolder.bindRecoveryContext(tenantId); ... } finally { DbContextHolder.clear(); }` so **`somnisense.tenant_id` is explicitly bound per D2** for every recovery query/update.
   - Updates only `ACTIVE_NON_TERMINAL_STATUSES` -> `FAILED` (`ORPHANED_BY_RESTART`) scoped by `session_tenant_map.tenant_id = tid()` and emits an immutable `AuditService.record(...)` entry (`actor_subject = 'system_recovery'`, `action_type = 'STARTUP_ORPHAN_RUN_RECOVERY'`) inside that same tenant transaction.
4. **Async Inference (`executeRunAsync` on `somni-infer-*`) & Worker Ownership Protection:** Receives explicit `(tenantId, actorSubject)` from `enqueueRun` and wraps execution in `try { bindWorkerContext(...) } finally { clear(); }`. To prevent `ROLE_system_worker` from mutating `owner_subject` (or `patient_id`/`tenant_id`) on `recording_sessions` without introducing a self-referencing RLS subquery (`42P17`), `V12` installs a `BEFORE UPDATE` trigger (`enforce_recording_session_role_column_guards()`, `SECURITY INVOKER`) that rejects any change to `owner_subject`, `patient_id`, `tenant_id`, or non-lifecycle columns when `has_somnisense_role('ROLE_system_worker')` (complementing column-level `UPDATE` narrowing and `V7` finalized-row locks).
5. **Non-Recursive `users` Resolution (`ROLE_auth_resolver`):** `ROLE_auth_resolver` holds **no `UPDATE` policy on `users`** (`findOrRegisterOidcPendingUser` inserts `PENDING_ACTIVATION` rows and returns existing rows read-only on repeat logins), eliminating self-referencing `users` subqueries (`42P17`). If IdP display-name/email sync on login is ever added later, it must use a `BEFORE UPDATE` trigger inspecting `OLD.*` vs `NEW.*` (never a self-referencing RLS subquery).
