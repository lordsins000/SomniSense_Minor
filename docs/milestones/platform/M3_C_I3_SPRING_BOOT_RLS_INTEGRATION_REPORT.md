# SOMNISENSE ADVANCED — M3-C-I3 Spring Boot RLS Integration Report

- **Milestone:** `M3-C — PostgreSQL 19 RLS` (**Stage I3: Spring Boot Application & Transaction Context Integration**)
- **Prerequisites:**
  - [`M3_C_I1_BACKUP_RESTORE_REPORT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_I1_BACKUP_RESTORE_REPORT.md) (`PASS`)
  - [`M3_C_I2_V12_RLS_IMPLEMENTATION_REPORT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_I2_V12_RLS_IMPLEMENTATION_REPORT.md) (`PASS`)
- **Architecture Source of Truth:**
  - [`M3_C_G1_RLS_TENANT_CONTEXT_ARCHITECTURE.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_G1_RLS_TENANT_CONTEXT_ARCHITECTURE.md)
  - [`M3_C_G1_RLS_THREAT_MODEL_AND_SECURITY_ACCEPTANCE_MATRIX.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_G1_RLS_THREAT_MODEL_AND_SECURITY_ACCEPTANCE_MATRIX.md)
  - [`M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md)
- **Date:** `2026-12-10`
- **Canonical Cutover Boundary:** **DISPOSABLE POSTGRESQL 19 TESTCONTAINERS ONLY.** Live canonical `somnisense_advanced` (`127.0.0.1:5434`) remains at **Flyway `V11`** with **0 RLS tables**. Controlled canonical cutover is documented in Section 6 and awaits separate authorization.
- **Independent Security Auditor Verdict:** **`PASS`** (read-only audit by `security-auditor`; 0 Critical / 0 High / 0 Medium; 3 non-blocking Low notes documented in Section 8).

---

## 1. Executive Summary

Spring Boot application-layer PostgreSQL Row-Level Security (RLS) integration (`M3-C-I3`) has been implemented and verified end-to-end against disposable `postgres:19.0-alpine3.23` Testcontainers running `V1`–`V12`. All targeted `M3-C-I3` and `M3-C-I2` security suites (`M3CPoolSizeOneRlsIntegrationTest`, `M3CRlsSpringIntegrationTest`, `M3CV12RlsDatabaseMigrationTest`, and `SecurityConfigFailClosedTest`) pass (`16/16`, `0` failures, `0` errors), along with all Python (`207` root research + `19` inference + `5` simulator), `uv lock --check` (`3/3`), and frontend (`typecheck`, `lint`, `87/87` Vitest, production Vite build) checks.

During real PG19 `V12` integration testing, three genuine integration findings were identified and resolved without weakening any `V12` RLS policy or `D1`–`D3` guarantee:

1. **PostgreSQL `INSERT ... RETURNING` vs. `audit_logs_select` (`AuditLogEntity`):** `AuditLogEntity` used `GenerationType.IDENTITY`, causing Hibernate 7 to emit `INSERT INTO audit_logs ... RETURNING audit_id` and triggering PG19 RLS evaluation against `audit_logs_select` (`ROLE_system_admin` only), failing `42501` for `ROLE_gateway_anonymous` and `ROLE_researcher_analyst` audit writes. Switched [`AuditLogEntity.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/domain/AuditLogEntity.java) to `GenerationType.SEQUENCE` backed by existing sequence `audit_logs_audit_id_seq` (which already grants `USAGE, SELECT` to `somnisense_app` in `V2`), eliminating `RETURNING` while keeping `audit_logs_select` strictly limited to `ROLE_system_admin`.
2. **Missing Outer `@Transactional` Boundaries Around Derived JPA Queries (`RegistryAndAuditController`, `IdentityLifecycleService`, `SessionService`):**
   - `RegistryAndAuditController.listModels()` and `listAuditLogs()` lacked `@Transactional`, causing `modelVersionRepository.findAllByOrderByCreatedAtDesc()`, `IdentityLifecycleService.requireActiveAdminActor()`, and `auditLogRepository.findAllByOrderByOccurredAtDesc()` to run outside `TenantContextJpaTransactionManager.doBegin()` with empty GUCs (`[]` / `ADMIN_ACCOUNT_NOT_FOUND`). Added `@Transactional` on both controller methods (`RegistryAndAuditController.java`) and `@Transactional(readOnly = true)` on `requireActiveAdminActor()`.
   - `SessionService.assignReviewer()` previously ran `requireEligibleReviewerInTenant()` inside the active `ROLE_researcher_analyst` write transaction, where `V12` `users_select` hides other users' records. Split `SessionService.assignReviewer()` into `readTx` (session tenant lookup) -> isolated `ROLE_auth_resolver` read (`requireEligibleReviewerInTenant`) -> `writeTx` (assignment + audit), preserving pool-size-1 safety and strict `users_select` scoping.
3. **Offline First-Admin Bootstrap under `V12` `FORCE RLS`:** Updated [`infra/postgres/admin/bootstrap_first_system_admin.sql`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/admin/bootstrap_first_system_admin.sql) so that strictly after rejecting `current_user = 'somnisense_app'`, the restricted offline operator/migrator transaction binds transaction-local `somnisense.actor_subject` and `somnisense.actor_roles = 'ROLE_system_admin'` (`is_local = true`).

---

## 2. Files Added & Modified in M3-C-I3

### 2.1 Backend Production Sources (`backend/src/main/java/com/somnisense/advanced/`)

| File | Summary of M3-C-I3 Changes |
|---|---|
| [`security/DbExecutionContext.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/DbExecutionContext.java) | Immutable record encapsulating the 6 transaction-local PG GUCs (`tenantId`, `userId`, `actorSubject`, `actorRoles`, `authIssuer`, `authSubject`) and factory methods (`empty`, `anonymous`, `authResolver`, `localDevProvisioner`, `bffSessionStore`, `systemWorker`, `systemRecovery`, `authenticatedUser`). |
| [`security/DbContextHolder.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/DbContextHolder.java) | `ThreadLocal<DbExecutionContext>` with scoped `runWithContext`, `runWithContextVoid`, `getOrEmpty()`, and `clear()` cleanup restoring prior context in `finally`. |
| [`security/TenantContextJpaTransactionManager.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/TenantContextJpaTransactionManager.java) | Extends `JpaTransactionManager` with `HibernateJpaDialect` and `setNestedTransactionAllowed(false)`. Inside `doBegin()`, verifies `!connection.getAutoCommit()` and executes parameterized `SELECT pg_catalog.set_config(..., ?, true)` for all 6 GUCs before any application SQL executes. On any failure, rolls back quietly, evicts/aborts the connection on `HikariDataSource`, cleans up transaction holders, and rethrows `CannotCreateTransactionException` fail-closed. |
| [`security/RlsTransactionConfiguration.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/RlsTransactionConfiguration.java) | Registers `@Primary` `transactionManager` (`TenantContextJpaTransactionManager`) and `@Bean("springSessionTransactionOperations")` wrapping Spring Session JDBC operations in `ROLE_bff_session_store` (`PROPAGATION_REQUIRES_NEW` when nested inside a non-BFF transaction; `PROPAGATION_REQUIRED` otherwise). |
| [`security/AccountLifecycleFilter.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/AccountLifecycleFilter.java) | Passes optional `X-Tenant-ID` header into `IdentityLifecycleService.evaluateRequestLifecycle(...)`, honors returned `HttpStatus` (`400`/`403`) on denial, refreshes Spring Security authorities from PostgreSQL when present, and binds/restores `DbContextHolder` around `filterChain.doFilter`. |
| [`service/IdentityLifecycleService.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java) | Read-only repeat OIDC login (`findOrRegisterOidcPendingUser`), `ROLE_auth_resolver` scoping for authority/reviewer lookup, two-phase `ensureLocalDevUserProvisioned`, active-tenant resolution (`X-Tenant-ID`, single-tenant fallback, `DEFAULT_RESEARCH_TENANT_ID`, `D2` `null` tenant for `system_admin` without membership/header except `/api/v1/admin/patients/**`), and strict DB-backed role projection into `DbExecutionContext`. Preserved backward-compatible constructor/method overloads. |
| [`security/OidcBffConfiguration.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/OidcBffConfiguration.java) | Wires `PlatformTransactionManager` into `JdbcOidcSessionRegistry`; wraps `JdbcOAuth2AuthorizedClientService` (`load`/`save`/`remove`) inside `ROLE_bff_session_store` transactions (**W1**); binds `DbExecutionContext.authResolver(...)` around `somnisenseOidcUserService`. |
| [`security/JdbcOidcSessionRegistry.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/JdbcOidcSessionRegistry.java) | Replaced `@Transactional` with explicit `ROLE_bff_session_store` `TransactionOperations` bound before `doBegin()`; preserved 2-arg and 3-arg constructors alongside 4-arg constructor. |
| [`security/SessionRevocationService.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/SessionRevocationService.java) | Removed `@Transactional` AOP traps; binds `ROLE_bff_session_store` before starting `REQUIRES_NEW` (`revokeAllSessionsForUser`) or `bffTx` (`revokeSessionById`, `onSessionDestroyed`, `removeAuthorizedClient`) targeted revocation without cross-user deletion (**LP-2**). |
| [`security/JdbcBackedOidcBackChannelLogoutHandler.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/JdbcBackedOidcBackChannelLogoutHandler.java) | Executes `auditService.recordIndependent` inside `DbExecutionContext.bffSessionStore()` during back-channel logout handling. |
| [`domain/AuditLogEntity.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/domain/AuditLogEntity.java) | Switched ID generation from `GenerationType.IDENTITY` to `GenerationType.SEQUENCE` (`audit_logs_audit_id_seq`, `allocationSize = 1`) so non-admin `INSERT`s do not use `RETURNING audit_id` against `audit_logs_select`. |
| [`service/AuditService.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/AuditService.java) | Preserved 1-arg constructor (`AuditLogRepository`), autowired `PlatformTransactionManager`, and in `recordIndependent()` binds `ROLE_gateway_anonymous` fallback when `DbContextHolder` lacks roles/subject before starting `REQUIRES_NEW`. |
| [`service/SessionService.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/SessionService.java) | Removed transitional `tenantPatientLinkRepository.save` and `sessionTenantMapRepository.save` calls from `createSession()`, relying on `V12` `AFTER INSERT` triggers via `saveAndFlush`; split `assignReviewer()` to evaluate `requireEligibleReviewerInTenant` cleanly under `ROLE_auth_resolver`. |
| [`service/InferenceOrchestrationService.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java) | Enforces single-shot `AtomicBoolean startupRecoveryExecuted` guard on `recoverOrphanedRunsOnStartup()` (`IllegalStateException` on replay); enumerates `ACTIVE` tenants under `ROLE_system_recovery` (`tenantId = null`) then executes per-tenant orphan recovery + `STARTUP_ORPHAN_RUN_RECOVERY` audit; wraps `executeRunAsync` in `DbContextHolder.runWithContextVoid(systemWorker(tenantId), ...)` and flushes `predicted_event_intervals` before marking `prediction_runs` terminal. |
| [`web/GovernanceAdminController.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/GovernanceAdminController.java) | Added optional `@RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId` parameter to `/admin/patients/{patientId}/user-links/{userId}` aligned with OpenAPI and `AccountLifecycleFilter`. |
| [`web/RegistryAndAuditController.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java) | Added `@Transactional` to `listModels()` and `listAuditLogs()` so derived JPA queries execute within `TenantContextJpaTransactionManager` GUC-bound transactions. |

### 2.2 Infrastructure Script & New Integration Tests

| File | Purpose |
|---|---|
| [`infra/postgres/admin/bootstrap_first_system_admin.sql`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/admin/bootstrap_first_system_admin.sql) | Binds transaction-local `somnisense.actor_subject` and `somnisense.actor_roles = 'ROLE_system_admin'` after verifying `current_user <> 'somnisense_app'`, preserving offline first-admin bootstrap under `V12` `FORCE RLS`. |
| [`backend/src/test/java/com/somnisense/advanced/M3CPoolSizeOneRlsIntegrationTest.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M3CPoolSizeOneRlsIntegrationTest.java) | `AT-6` verification with real `HikariDataSource` `maximum-pool-size = 1`: commit cleanup + PID reuse, rollback cleanup + PID reuse, and injected `applyContextToConnection` `SQLException` causing fail-closed `CannotCreateTransactionException`, zero app SQL execution, and connection eviction (new `pg_backend_pid()`). |
| [`backend/src/test/java/com/somnisense/advanced/M3CRlsSpringIntegrationTest.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M3CRlsSpringIntegrationTest.java) | Full Spring Boot + PG19 `V12` RLS suite (`maximum-pool-size = 8`): concurrent Tenant A/B isolation + `REQUIRES_NEW` preservation (`AT-7`), `D2` `system_admin` header gating, forged/malformed `X-Tenant-ID`, suspended memberships (`AT-3`), `ROLE_patient` base-table denial (`AT-15`), `somnisense_app` direct `session_tenant_map` INSERT denial (`AT-19`), `/api/v1/models` and `/api/v1/audit-logs` RLS boundaries, OIDC read-only repeat login + `D1 Option A` BFF isolation + targeted suspension revocation (`AT-17`) + back-channel logout, async `ROLE_system_worker` interval flush + event readback (`AT-11`, `AT-20`), and single-shot per-tenant orphan recovery (`AT-14`). |

---

## 3. Verification & Test Results

### 3.1 Targeted M3-C & Security Regression Suites (Disposable PG19 `V1`–`V12`)

Command:
`.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=M3CPoolSizeOneRlsIntegrationTest,M3CRlsSpringIntegrationTest,M3CV12RlsDatabaseMigrationTest,SecurityConfigFailClosedTest"`

| Test Class | Tests | Failures | Errors | Skipped | Verified Scope |
|---|---:|---:|---:|---:|---|
| `M3CPoolSizeOneRlsIntegrationTest` | 1 | 0 | 0 | 0 | Pool-size-1 commit, rollback, `doBegin` bind failure, zero SQL, connection eviction (`AT-6`) |
| `M3CRlsSpringIntegrationTest` | 3 | 0 | 0 | 0 | Spring BFF/Bearer/worker/recovery/registry/audit/revocation/trigger continuity under `V12` `FORCE RLS` |
| `M3CV12RlsDatabaseMigrationTest` | 6 | 0 | 0 | 0 | `V1`–`V11` -> `V12` migration, `21` tables `FORCE RLS`, DAG/functions/triggers, PG19 SQL adversarial matrix |
| `SecurityConfigFailClosedTest` | 6 | 0 | 0 | 0 | Prod fail-closed OIDC/local-dev guards and internal token separation |
| **Total** | **16** | **0** | **0** | **0** | **`BUILD SUCCESS`** |

### 3.2 Full Backend Maven Suite Under V12 (`.\backend\mvnw.cmd -f backend\pom.xml test`)

- **Observed Result:** `Tests run: 46, Failures: 6, Errors: 9, Skipped: 0` (`31` passed).
- **Root Classification of the 15 Legacy Pre-RLS Fixture Failures/Errors (Frozen `M1`–`M3B` Tests Left Untouched per Scope Boundary):**
  - **Direct test-thread DB access without `DbContextHolder` GUC binding (`11` cases):** `M1AApplicationIntegrationTest.databaseAppRolePrivilegesAndAuditImmutabilityEnforced` (`42501` on raw SQL without `ROLE_system_admin` GUC), `M1C3SimulatorIntegrationTest` (`247`, `425`), `M1C4EndToEndWorkflowIntegrationTest` (`465`), `M1C5HardeningIntegrationTest` (`326`), `M3AIdentityTenantLifecycleIntegrationTest` (`168`, `290`, `415`, `531`), and `M3BOidcBffSecurityIntegrationTest` (`300`, `495` reading `oidc_provider_sessions` without `ROLE_bff_session_store`).
  - **Table-level `V10` `model_versions` write revocation & `V12` `SELECT`-only policy (`2` cases):** `M1B2InferenceIntegrationTest.ensureActiveModel` (`304`) x2 (`ERROR: permission denied for table model_versions` under `V10` table-level `REVOKE INSERT, UPDATE ON model_versions FROM somnisense_app` and `V12` `SELECT`-only RLS policy).
  - **Decision `D2` (`system_admin` without `X-Tenant-ID`, `1` case):** `M1C4EndToEndWorkflowIntegrationTest` (`542`) returning `404` when `system_admin` queries tenant clinical session endpoints without `X-Tenant-ID`.
  - **Inline copy of `M3B` bootstrap SQL (`1` case):** `M3BOidcBffSecurityIntegrationTest.offlineFirstAdminBootstrapSqlRejectsAppRoleAndDuplicateAdminAndCommitsAuthorizedBootstrap` (`574`) executing an inline SQL string (without the `set_config` added to `infra/postgres/admin/bootstrap_first_system_admin.sql`) as `somnisense_migrator` under `V12` `FORCE RLS`.

### 3.3 Python, Lockfile, and Frontend Regression Checks

| Check | Command | Observed Result |
|---|---|---|
| Root Research Python (`pytest`) | `uv run --frozen pytest` | **207 passed**, `0` failed (`22.28s`) |
| Inference Service (`pytest`) | `uv --project inference_service run --frozen pytest inference_service/tests` | **19 passed**, `0` failed (`43.17s`) |
| Simulator Service (`pytest`) | `uv --project simulator_service run --frozen pytest simulator_service/tests` | **5 passed**, `0` failed (`2.19s`) |
| Lockfile Consistency (`uv`) | `uv lock --check`; `uv --project inference_service lock --check`; `uv --project simulator_service lock --check` | **All 3 passed** (`67`, `91`, `32` packages; exit `0`) |
| Frontend Typecheck | `npm --prefix frontend run typecheck` | **Passed** (exit `0`) |
| Frontend ESLint | `npm --prefix frontend run lint` | **Passed** (exit `0`) |
| Frontend Vitest | `npm --prefix frontend run test` | **17 files / 87 passed**, `0` failed (`38.42s`) |
| Frontend Vite Production Build | `npm --prefix frontend run build` | **Passed** (`1.40s`, exit `0`) |

---

## 4. Acceptance Test (`AT-1`–`AT-20`) Integration Coverage Summary

| Scenario | Verified Layer (`I2` DB / `I3` Spring) | Status |
|---|---|---|
| `AT-1`–`AT-5` Cross-tenant SELECT/INSERT/UPDATE/DELETE & suspended membership/user | `I2` + `I3` (`M3CRlsSpringIntegrationTest`) | **Verified PASS** |
| `AT-6` HikariCP pool-size-1 commit, rollback, `doBegin` exception eviction, zero app SQL | `I3` (`M3CPoolSizeOneRlsIntegrationTest`) | **Verified PASS** |
| `AT-7` Pool >= 2 concurrent Tenant A/B isolation & `REQUIRES_NEW` outer GUC preservation | `I3` (`M3CRlsSpringIntegrationTest`) | **Verified PASS** |
| `AT-8` (`W2`/`W3`) Least-privilege `platform_roles`, `tenant_memberships`, `audit_logs` | `I2` + `I3` (`M3CV12`, `M3CRlsSpringIntegrationTest`) | **Verified PASS** |
| `AT-9`–`AT-13`, `AT-15`, `AT-16`, `AT-18`–`AT-20` Clinical/reviewer/patient/trigger/worker guards | `I2` + `I3` (`M3CV12`, `M3CRlsSpringIntegrationTest`) | **Verified PASS** |
| `AT-14` Per-tenant single-shot startup orphan recovery (`ORPHANED_BY_RESTART`) | `I2` + `I3` (`M3CV12`, `M3CRlsSpringIntegrationTest`) | **Verified PASS** |
| `AT-17` (`D1 Option A` / `W1` / `LP-2`) `ROLE_bff_session_store` isolation & targeted revocation | `I2` + `I3` (`M3CV12`, `M3CRlsSpringIntegrationTest`) | **Verified PASS** |

---

## 5. Canonical Database & Frozen Baseline Preservation Check

Verified directly against running canonical container `somnisense-advanced-postgres` (`127.0.0.1:5434`):

- **Flyway Schema Version:** Highest successful rank `11` (`version = 11`, migrations `1..11` `success = t`; **`V12` not applied**).
- **RLS State on Canonical DB:** `SELECT count(*) FROM pg_tables WHERE schemaname='public' AND rowsecurity` = **`0`**.
- **Canonical Row Counts Preserved:** `patients = 2`, `recording_sessions = 4`, `prediction_runs = 3`, `audit_logs = 385`, `users = 2`, `tenants = 1` (matches `M3-C-I1` baseline).
- **Frozen Migrations (`V1`–`V11`) & `V12` Hash:** `V1`–`V11` unmodified; `V12__rls_context_helpers_and_policies.sql` SHA-256 = `C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0` (unchanged from `M3-C-I2`).
- **Frozen M1 Runtime Bundle (`P6B_Hardened6B_DualPath_PlattCal_v1`):** `bundle_manifest.json` SHA-256 = `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5` (unchanged).
- **Protected Workspaces:** `SOMNISENSE Basic`, frozen Phases `4A`–`6B`, and `SQE v1.0.1` untouched. No Git commits or pushes performed.

---

## 6. Separately Controlled Canonical Database (`V12`) Cutover Plan

> [!IMPORTANT]
> Canonical cutover is **NOT** part of `M3-C-I3` and must be executed only under explicit cutover authorization in a dedicated maintenance window.

1. **Maintenance Freeze & Pre-Cutover Backup:**
   - Stop all Spring Boot gateway, `inference_service`, and `simulator_service` processes so zero application sessions write during migration. Leave `somnisense-advanced-postgres` (`127.0.0.1:5434`) running (`NEVER execute docker compose down -v`).
   - Confirm `V12__rls_context_helpers_and_policies.sql` SHA-256 equals `C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0`.
   - Take a fresh custom-format backup into `I:\SOMNISENSE_ADVANCED_DATA\backups\` using `pg_dump -Fc` under `somnisense_migrator`, compute its SHA-256, and validate it via `pg_restore --list`.
2. **Apply `V12` via Migrator Authority Only:**
   - Run Flyway migrate using `somnisense_migrator` credentials (either backend startup with `SOMNISENSE_MIGRATOR_USER=somnisense_migrator` or Flyway CLI) against `127.0.0.1:5434/somnisense_advanced`.
   - Confirm `flyway_schema_history` shows `installed_rank = 12` (`success = t`) and `V1`–`V11` checksums are unchanged.
3. **Post-Cutover Schema & Policy Verification (Before Starting Application):**
   - Verify `relrowsecurity = true` and `relforcerowsecurity = true` across all `21` protected tables (`SELECT relname, relrowsecurity, relforcerowsecurity FROM pg_class ...`).
   - Verify `pg_policy.polpermissive = false` on the `6` `RESTRICTIVE` tenant guards (`patients` & `recording_sessions` SELECT/INSERT/UPDATE) and zero unexpected superuser/`BYPASSRLS` flags on `somnisense_app`.
   - Verify `V12` backfill row counts in `session_tenant_map` (`4`) and `tenant_patient_links` (`2`) and confirm no M1 baseline data was altered.
4. **Controlled Startup & Functional Smoke Verification:**
   - Start `inference_service`, `simulator_service`, Spring Boot BFF (`8081` local / TLS gateway), and React SPA (`5173`).
   - Verify `/actuator/health`, `GET /api/v1/models`, `GET /api/v1/audit-logs` (`system_admin` vs non-admin), `X-Tenant-ID` isolation, and (when deploying clean OIDC) [`infra/postgres/admin/bootstrap_first_system_admin.sql`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/admin/bootstrap_first_system_admin.sql).
5. **Rollback Runbook (`V12` Is Irreversible In-Place):**
   - Because `V12` enforces `FORCE RLS` and revokes `somnisense_app` privileges across `21` tables, rollback requires stopping application writers and restoring the pre-cutover `pg_dump -Fc` backup into a clean/recreated target database via privileged offline DBA/migrator tooling, verifying row counts and checksums before restarting traffic.

---

## 7. Remaining Limitations & Open Notes

- **Pre-Cutover State:** Canonical `somnisense_advanced` remains on `V11` (`0` RLS tables) until Section 6 cutover is authorized. Running `AuditLogEntity` (`GenerationType.SEQUENCE` on `audit_logs_audit_id_seq`) is already compatible with both `V11` and `V12`.
- **Legacy Pre-RLS Test Fixtures:** The `15` failures in the full `46`-test Maven run belong strictly to frozen pre-RLS (`M1`–`M3B`) tests that access tables directly from test threads without GUC context, attempt revoked `model_versions` writes, omit `X-Tenant-ID` as `system_admin`, or embed an older inline copy of `bootstrap_first_system_admin.sql`. Those files remain frozen per scope boundary; if future maintenance opens them, updating test fixtures to use `DbContextHolder` / `X-Tenant-ID` will align them with `V12`.
- **GUC-Backed RLS Trust Boundary (M3-G1):** Transaction-local GUCs bound by `TenantContextJpaTransactionManager` defend against accidental missing tenant predicates, cross-tenant handler bugs, and pooled connection leakage, but cannot independently defend against a compromised `somnisense_app` credential or arbitrary SQL execution.

---

## 8. Independent Security Auditor Review

- **Reviewer:** `security-auditor` (`M3-C-I3 Independent Security Auditor`, read-only inspection)
- **Verdict:** **`PASS`** (0 Critical, 0 High, 0 Medium findings)
- **Verified Security Boundaries:**
  - `TenantContextJpaTransactionManager.doBegin()` fail-closed 6-GUC binding (`autoCommit = false`, parameterized `is_local = true` `set_config`, `rs.next()` check, rollback + `HikariDataSource.evictConnection`/`abort` + holder cleanup before app SQL).
  - Elimination of `@Transactional` AOP traps across `JdbcOidcSessionRegistry`, `SessionRevocationService`, `OidcBffConfiguration`, `RlsTransactionConfiguration`, `AuditService.recordIndependent`, `IdentityLifecycleService`, and `SessionService.assignReviewer`.
  - **D1 Option A:** `ROLE_bff_session_store` isolation and targeted revocation across all four `V11` BFF tables.
  - **D2:** Explicit active-tenant gating for `system_admin`, read-only OIDC repeat login (`findOrRegisterOidcPendingUser`), and strictly DB-projected roles.
  - **`AuditLogEntity` Sequence ID Fix:** `GenerationType.SEQUENCE` on `audit_logs_audit_id_seq` prevents `RETURNING` against `audit_logs_select`, keeping `audit_logs` reads restricted to `ROLE_system_admin`.
  - **`InferenceOrchestrationService`:** Single-shot `AtomicBoolean` per-tenant orphan recovery and `ROLE_system_worker` interval-before-terminal flush with cleanup.
  - **`bootstrap_first_system_admin.sql`:** Rejects `somnisense_app` before setting transaction-local `ROLE_system_admin` context under `FORCE RLS`.
- **Non-Blocking Low Notes (Recorded for Awareness):**
  1. `local` profile forged `X-Tenant-ID` with local-dev JWT retains JWT authorities in `Authentication` while `DbExecutionContext` projects empty roles, causing list audit writes (`audit_logs_insert`) to fail with `42501` / HTTP 500 instead of HTTP 403 while still leaking 0 cross-tenant rows (prod/OIDC refreshes `Authentication` authorities from PostgreSQL cleanly).
  2. `AuditService.resolveAuditContext` relies on factories/filters keeping `actorSubject` non-blank whenever `actorRoles != null` (`IdentityLifecycleService.evaluateRequestLifecycle` guarantees this at entry).
  3. Section 3.2 wording updated above to distinguish `V10` table-level `REVOKE INSERT, UPDATE ON model_versions` from `V12` `SELECT`-only RLS policy.
- **Conditions Noted by Auditor:** Test execution evidence was verified separately by the main agent (`16/16` targeted PG19 + security suites, `31/46` full Maven suite with `15` legacy pre-RLS fixtures, `207`/`19`/`5` Python, `3/3` `uv lock --check`, `87/87` Vitest + frontend checks); canonical `somnisense_advanced` remains on `V11` until Section 6 cutover is authorized.
