# SOMNISENSE ADVANCED — M3-C-I2 V12 RLS Database Implementation Report

- **Milestone:** `M3-C — PostgreSQL 19 RLS` (**Stage I2: V12 RLS Database Implementation & Isolated Validation**)
- **Prerequisite:** [`M3_C_I1_BACKUP_RESTORE_REPORT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_I1_BACKUP_RESTORE_REPORT.md) (`PASS`)
- **Failure Diagnosis Record:** [`M3_C_I2_FAILURE_DIAGNOSIS_REPORT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_I2_FAILURE_DIAGNOSIS_REPORT.md) (`ROOT CAUSE IDENTIFIED` + Verified Fix)
- **Date:** `2026-12-09`
- **Cutover Boundary:** **DISPOSABLE POSTGRESQL 19 TESTCONTAINERS ONLY.** Live canonical `somnisense_advanced` (`:5434`) was **not** migrated to `V12`, RLS was **not** enabled outside Testcontainers, and zero Java runtime (`TenantContextJpaTransactionManager`, BFF, worker, recovery) changes occurred (`M3-C-I3` scope).

---

## 1. Deliverables & Architecture Alignment

1. **Additive Migration Created:** [`backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql) (`1,066` lines, `40,696` bytes, SHA-256 `C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0`)
   - **Six `STABLE SECURITY INVOKER` Transaction-Context GUC Helpers** (`SET search_path = pg_catalog, public`, UUID regex validation returning `NULL::uuid` on missing/blank/malformed values):
     - `public.current_somnisense_tenant_id()`
     - `public.current_somnisense_user_id()`
     - `public.current_somnisense_actor_subject()`
     - `public.current_somnisense_auth_issuer()`
     - `public.current_somnisense_auth_subject()`
     - `public.has_somnisense_role(TEXT)`
   - **Two Hardened Boolean `STABLE SECURITY DEFINER` Predicates** (owned by `somnisense_migrator`, `SET search_path = pg_catalog, public`, `REVOKE ALL ... FROM PUBLIC`, `GRANT EXECUTE` to `somnisense_app`):
     - `public.internal_session_in_active_tenant(UUID)`
     - `public.internal_patient_in_active_tenant(UUID)`
   - **Acyclic Clinical Readability Helper (`L2` Edge):** `public.clinical_session_readable(UUID)` (`STABLE SECURITY INVOKER`)
   - **Trusted Continuity & Guard Triggers (`FDR-1` & `FDR-2`):**
     - `trg_patients_sync_tenant_link` (`AFTER INSERT ON public.patients` -> `SECURITY DEFINER sync_patient_tenant_link_after_insert()`)
     - `trg_recording_sessions_sync_tenant_map` (`AFTER INSERT ON public.recording_sessions` -> `SECURITY DEFINER sync_recording_session_tenant_map_after_insert()`)
     - `trg_recording_sessions_worker_column_guards` (`BEFORE UPDATE ON public.recording_sessions` -> `SECURITY INVOKER enforce_recording_session_role_column_guards()`, rejecting non-lifecycle mutations including `owner_subject`/`patient_id`/`tenant_id` whenever `ROLE_system_worker` is active without `ROLE_system_admin`, with `SQLSTATE 42501`)
   - **Pre-RLS Defensive Backfill:** Idempotent `ON CONFLICT DO NOTHING` backfill into `tenant_patient_links` and `session_tenant_map` for direct-tenant `V10`–`V11` rows before `FORCE RLS`.
   - **Least-Privilege Revocations:** `REVOKE ALL ON FUNCTION ... FROM PUBLIC`; `REVOKE INSERT ON public.session_tenant_map, public.tenant_patient_links FROM somnisense_app`.
   - **`ENABLE` + `FORCE ROW LEVEL SECURITY` + Full Acyclic `L0`–`L4` Policy Matrix:** Enabled and forced across all `21` application/identity/BFF tables (`6` `RESTRICTIVE` `polpermissive=false` tenant guards on `patients` and `recording_sessions`; `PERMISSIVE` role/tenant policies across all `21` tables including all `4` `V11` BFF tables under **D1 Option A**).
2. **Isolated PostgreSQL 19 Validation Suite:** [`backend/src/test/java/com/somnisense/advanced/M3CV12RlsDatabaseMigrationTest.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M3CV12RlsDatabaseMigrationTest.java) (`6` test methods against `postgres:19.0-alpine3.23`, seeded at `target("11")` then migrated through `V12`).
3. **Empirical & Audit-Hardened G1/V12 Reconciliations (Without Weakening Security):**
   - [`docs/milestones/platform/M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md):
     - Updated `recording_sessions_insert` (`L2`) and `recording_sessions_update` `WITH CHECK` (`L2`) to validate `patient_id` via `internal_patient_in_active_tenant(recording_sessions.patient_id)` (`L0`), eliminating the PG19 `42P17` cycle while preventing cross-tenant `patient_id` re-binding on unfinalized sessions (`42501` before FK).
     - Reconciled `prediction_runs_select` & `prediction_runs_update` `WITH CHECK` (`L3`) so `ROLE_system_recovery` can transition active-tenant non-terminal runs solely to `('FAILED', 'ORPHANED_BY_RESTART')` while keeping `COMPLETED`, `ABSTAINED_FULL`, and ordinary `FAILED` runs hidden from recovery `SELECT` (`42501` PostgreSQL `FOR SELECT` `WCO` interaction documented in `M3_C_I2_FAILURE_DIAGNOSIS_REPORT.md`).
     - Hardened `predicted_event_intervals_insert` (`L4`) so `ROLE_system_worker` can insert intervals only into non-terminal `prediction_runs` (`'QUEUED'`, `'LOADING_CHECKPOINTS'`, `'EXTRACTING_FEATURES'`, `'INFERRING'`, `'CALIBRATING'`, `'POSTPROCESSING'`), and removed the combined-role bypass (`ROLE_researcher_analyst`) in `enforce_recording_session_role_column_guards()`.

---

## 2. Test Execution Evidence

1. **Focused Recovery Regression Run (`task-9099`):**
   `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=M3CV12RlsDatabaseMigrationTest#at8At14AuthResolverAndTenantBoundSystemRecoveryWithoutRecursion"`
   - Outcome: **`Tests run: 1, Failures: 0, Errors: 0, Skipped: 0` — BUILD SUCCESS**
2. **Full `V12` Testcontainers Class (`task-9152` — Post-Audit-Hardening Run):**
   `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=M3CV12RlsDatabaseMigrationTest"`
   - Outcome: **`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0` — BUILD SUCCESS**
   - *(Note: `at1At4At5At6At9TenantIsolationSequentialConnectionReuseAndImmutability` now also verifies `AT-5` tenant reassignment rejection on `patients` & `recording_sessions` and cross-tenant `patient_id` re-binding rejection with `SQLSTATE 42501`.)*
   - Covered test methods:
     1. `verifyV1ToV12ChecksumsRoleAttributesTableOwnershipRlsAndPolicies`
     2. `at2AndAt10MissingBlankAndMalformedContextFailClosedAcrossAll21Tables`
     3. `at1At4At5At6At9TenantIsolationSequentialConnectionReuseAndImmutability`
     4. `at12At13At16ReviewerPatientAndSecurityDefinerContractWithoutRecursion`
     5. `at8At14AuthResolverAndTenantBoundSystemRecoveryWithoutRecursion`
     6. `at11At15At17At18At19At20MappingContinuityBffIsolationAndWorkerOwnershipGuards`
3. **Fail-Closed Startup Guard Check (`task-9108`):**
   `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=SecurityConfigFailClosedTest"`
   - Outcome: **`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0` — BUILD SUCCESS**
4. **Python Lockfile Check:** `uv lock --check` exited `0` (`Resolved 67 packages in 1ms`).

---

## 3. Exact `AT-1`–`AT-20` Coverage Classification (No Premature Full-Suite Claim)

| Test ID | Status at M3-C-I2 Exit | Database-Layer Evidence Verified | Remaining Work (`M3-C-I3`) |
|---|---|---|---|
| **AT-1** | **Fully Passed (DB Level)** | Tenant A sees only Tenant A clinical rows (`patients`, `recording_sessions`); `system_admin` requires explicit `tid()` (`D2`). | Spring service / HTTP integration with `TenantContextJpaTransactionManager`. |
| **AT-2** | **Fully Passed (DB Level)** | Unset/`NULL`, `""`, and malformed `"not-a-uuid"` fail closed across all `21` tables (`0` rows; `42501` on write; `model_versions` accessible only to authenticated research roles). | Gateway + `JdbcTemplate`/`JPA` fail-closed integration test. |
| **AT-3** | **Deferred to M3-C-I3** | DB role projection relies on Spring context binding. | `AccountLifecycleFilter`, suspended user / inactive `tenant_memberships` exclusion, `403` verification. |
| **AT-4** | **Partially Validated (DB Level)** | Cross-tenant `INSERT` on `patients` (`42501`) and cross-tenant `UPDATE` on `prediction_runs` (`0` rows) verified. | Full service-layer cross-tenant `INSERT`/`UPDATE`/`DELETE` across `session_reviewer_assignments` & child tables. |
| **AT-5** | **Fully Passed (DB Level)** | Tenant reassignment `UPDATE patients/recording_sessions SET tenant_id = B` (`42501`), cross-tenant `patient_id` re-binding (`42501`), and `V7`/`V9` finalized/terminal immutability (`23514`) verified. | Re-verify through JPA service boundary in `M3-C-I3`. |
| **AT-6** | **Partially Validated (DB Level)** | Sequential `TX1` rollback -> `TX2` clean GUC state verified (`is_local = true`). | HikariCP `maximum-pool-size = 1` commit/rollback/exception-eviction integration tests (`TenantContextJpaTransactionManager`). |
| **AT-7** | **Deferred to M3-C-I3** | Multi-connection concurrency + `REQUIRES_NEW`. | `AuditService.recordIndependent` (`REQUIRES_NEW`) + concurrent Tenant A/B Spring threads (`pool >= 2`). |
| **AT-8** | **Fully Passed (DB Level)** | Non-admin sees `0` `audit_logs` and only own `tenant_memberships` row (`W3`). | Governance API `platform_roles` write rejection test. |
| **AT-9** | **Fully Passed (DB Level)** | Cross-tenant `PAT_B` UUID probe on `INSERT INTO recording_sessions` fails with RLS `42501` (not `23503`). | Re-verify `409 PATIENT_PSEUDONYM_UNAVAILABLE` (`D3`) with RLS active. |
| **AT-10** | **Fully Passed** | All `21` tables have `rowsecurity = true` & `relforcerowsecurity = true`, `tableowner = somnisense_migrator`, `6` `RESTRICTIVE` policies (`polpermissive = false`), `12` hardened functions, `somnisense_app`/`migrator` non-superuser/non-bypassrls. | Repeat catalog assertion against live DB during `M3-C-I3` cutover. |
| **AT-11** | **Partially Validated (DB Level)** | `ROLE_system_worker` gets `0` rows on `predicted_event_intervals`/`patients`/`stream_assets`/`signal_quality_assessments`/`model_versions`; inserts intervals & updates `recording_sessions`. | `executeRunAsync` worker ThreadLocal context binding & cleanup (`somni-infer-*`). |
| **AT-12** | **Fully Passed (DB Level)** | Acyclic `clinician_reviewer` reads ONLY `SESS_A1_ASSIGNED` + `PAT_A_LEGACY` + intervals (`0` `42P17`); `0` rows on `session_owner_user_map`, `session_tenant_map`, `tenant_patient_links`; `0` rows on `UPDATE`. | API-level reviewer integration test. |
| **AT-13** | **Fully Passed (DB Level)** | `ROLE_patient` gets `0` rows across `11` clinical/model/mapping tables; reads ONLY own `ACTIVE` `PAT_A_NEW` link when `tid()=A` and `0` rows when `tid()=B` or `REVOKED`. | API integration test. |
| **AT-14** | **Partially Validated (DB Level)** | Non-recursive `ROLE_auth_resolver` (`INSERT PENDING_ACTIVATION`, `0` rows on `UPDATE users`, `42501` on `INSERT platform_roles`) and tenant-scoped `ROLE_system_recovery` (`0` rows on `predicted_event_intervals`, transitions `RUN_A1_QUEUED` -> `('FAILED','ORPHANED_BY_RESTART')`, rejects `COMPLETED`/`ARBITRARY_ERROR`) verified. | Single-shot `AtomicBoolean` `recoverOrphanedRunsOnStartup()`, multi-tenant loop & `AuditService` (`STARTUP_ORPHAN_RUN_RECOVERY`) integration. |
| **AT-15** | **Fully Passed (DB Level)** | Direct `INSERT` on `session_tenant_map` & `tenant_patient_links` rejected (`42501`); same-tenant `recording_sessions` `INSERT ... RETURNING *` succeeds with zero `42P17`. | Service-layer verification. |
| **AT-16** | **Fully Passed** | Direct `SELECT` on mapping tables hidden (`0` rows) for non-research roles; boolean helpers enforce exact match + fail `FALSE` on `NULL`/cross-tenant; `SET ROLE somnisense_migrator` fails `42501`. | None (complete at DB layer). |
| **AT-17** | **Partially Validated (DB Level)** | `ROLE_system_admin` has `0` `SELECT` & `0` `DELETE` on all `4` `V11` BFF tables; `ROLE_bff_session_store` has CRUD access. | Transactional `SessionRevocationService` (`REQUIRES_NEW` `ROLE_bff_session_store`) + `JdbcOAuth2AuthorizedClientService` (`W1`). |
| **AT-18** | **Fully Passed (DB Level)** | Researcher forged `owner_subject` `INSERT` and reassignment `UPDATE` both rejected `42501`. | Controller/service negative test. |
| **AT-19** | **Fully Passed (DB Level)** | `AFTER INSERT` triggers populate `tenant_patient_links` & `session_tenant_map` automatically for new records; downstream reviewer assignments, `clinician_reviewer` read (`0` `42P17`), and patient link read all succeed. | Startup recovery against newly inserted session in `M3-C-I3`. |
| **AT-20** | **Fully Passed (DB Level)** | `ROLE_system_worker` updates `lifecycle_status = 'READY'`, while mutating `owner_subject` or `patient_id` fails `42501` via `trg_recording_sessions_worker_column_guards` with zero `42P17`. | `executeRunAsync` end-to-end verification. |

---

## 4. Protected Baseline & Non-Cutover Verification

- **Flyway `V1`–`V11` Checksums & Files:** All `11` baseline migrations (`V1` through `V11`) verified unmodified in git working tree timestamps and via exact matching checksums (`-1124165246` through `-1873138272`) in Testcontainers `flyway_schema_history`.
- **Canonical Live PostgreSQL 19 (`somnisense-advanced-postgres`, `:5434`) Untouched:**
  - `SELECT max(installed_rank), count(*) FROM flyway_schema_history WHERE success` -> `11|11`
  - `SELECT count(*) FROM pg_tables WHERE schemaname = current_schema() AND rowsecurity = true` -> `0`
  - Live record counts unchanged (`tenants=1, users=2, patients=2, recording_sessions=4, prediction_runs=3, audit_logs=385`).
- **Frozen M1 Runtime Bundle SHA-256 Unchanged (`I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1`):**
  - `bundle_manifest.json`: `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5`
  - `artifacts\p4b02\frozen_model_manifest.json`: `9c6988182093e729c3ad254c5d9199ebf5b5b71e47f30fa10ae1bb2a59c2b3c1`
  - `artifacts\p4b02\model_weights.pt`: `3e3dbad9c78b9a88b8624a7f2f7c6f944d722158ed6609b399d8ee46a3245688`
- **No Unrelated Modifications:** Zero application Java, Python, React frontend, Docker Compose, Keycloak, or `SOMNISENSE Basic` files altered; zero Git commits or pushes performed.

---

## 5. Independent Security Auditor Review & Stage Verdict

- **Independent Security Auditor (`2b373c19-d17e-464b-ac97-507922692753`, Read-Only Re-Audit):** **`PASS`**
  - Initial `PASS WITH CONDITIONS` findings were resolved prior to live cutover (`recording_sessions_update` `WITH CHECK` `internal_patient_in_active_tenant(patient_id)`, combined-role guard cleanup in `enforce_recording_session_role_column_guards()`, non-terminal status restriction in `predicted_event_intervals_insert`, `AT-5` negative tests in `M3CV12RlsDatabaseMigrationTest`, and matrix/report synchronization).
  - Re-audit confirmed all remediations in place, `M3CV12RlsDatabaseMigrationTest` (`6/6`) passing after final SQL/test edits, `SecurityConfigFailClosedTest` (`6/6`) passing, and `V1`–`V11`, Java main, Python, frontend, Docker, Keycloak, and `SOMNISENSE Basic` untouched.
- **Stage `M3-C-I2` Final Verdict:** **`PASS`** — `V12` (`C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0`) is verified against disposable PostgreSQL 19 Testcontainers across all `21` protected tables, canonical `somnisense_advanced` (`:5434`) remains untouched on `V1`–`V11` with RLS disabled, and frozen M1/M2/M3-A/M3-B baselines are preserved.
- **Ready for `M3-C-I3` (Upon Explicit Authorization):** Implement `DbContextHolder`, `TenantContextJpaTransactionManager` (`REQUIRES_NEW` + HikariCP pool `1`/`>=2` checks), `AccountLifecycleFilter` projection, `SessionService.createSession` trigger-continuity alignment (remove direct mapping-table `save()` calls), `IdentityLifecycleService.findOrRegisterOidcPendingUser` repeat-login read-only handling, `@Transactional` `W1` / `REQUIRES_NEW` `ROLE_bff_session_store` revocation, per-tenant `AtomicBoolean` `recoverOrphanedRunsOnStartup()`, `executeRunAsync` `ROLE_system_worker` context binding, full `AT-1`–`AT-20` integration suite, and controlled canonical database cutover. *(Stopped cleanly at Stage I2; M3-C-I3 has NOT begun.)*
