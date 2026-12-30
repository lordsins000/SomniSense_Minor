# SOMNISENSE ADVANCED — M3-C-I2 Failure Diagnosis Report

- **Milestone:** `M3-C-I2` (`V12` RLS Context Helpers & Policies — Diagnostic-First Root Cause Analysis)
- **Date:** `2026-12-09`
- **Target Scope:** `V12__rls_context_helpers_and_policies.sql` + `M3CV12RlsDatabaseMigrationTest.java` in disposable PostgreSQL 19.0 Testcontainers (`postgres:19.0-alpine3.23`)
- **Final Verdict:** **ROOT CAUSE IDENTIFIED**

---

## 1. Executive Summary & Latest Observed Failure

Across the latest Testcontainers PostgreSQL 19.0 runs ([`task-8970.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8970.log), [`task-8982.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8982.log), [`task-8987.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8987.log), [`task-8997.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8997.log), and Surefire reports `backend/target/surefire-reports/*M3CV12*`), **Flyway `V1`–`V12` migration passes cleanly**, **5 of 6 test methods pass**, and **only one defect remains active**:

- **Failing Test Method:** [`M3CV12RlsDatabaseMigrationTest.at8At14AuthResolverAndTenantBoundSystemRecoveryWithoutRecursion`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M3CV12RlsDatabaseMigrationTest.java#L530-L598)
- **Failing Line:** `M3CV12RlsDatabaseMigrationTest.java:564` in [`task-8970.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8970.log#L78-L96); `:590` after temporary diagnostic probes in [`task-8997.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8997.log#L84-L102)
- **Failing SQL Statement:**
  ```sql
  UPDATE prediction_runs SET job_status = 'FAILED' WHERE run_id = '44444444-4444-4444-8444-444444444401'
  ```
  *(executed as `somnisense_app` with `somnisense.actor_roles = 'ROLE_system_recovery'` and `somnisense.tenant_id = '00000000-0000-4000-8000-000000000001'`)*
- **Exact Exception & SQLSTATE:**
  `org.postgresql.util.PSQLException` — **SQLSTATE `42501`**:
  `ERROR: new row violates row-level security policy for table "prediction_runs"`

**Root Cause:** In PostgreSQL 19, an `UPDATE` statement referencing target columns (`WHERE run_id = ...` — emitted both by our JDBC SQL and by Hibernate `runRepository.save(run)` in [`InferenceOrchestrationService.java:130-141`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java#L130-L141)) evaluates **`FOR SELECT` `USING` policies as `WithCheckOption` constraints on the post-update tuple** to forbid writing rows into states invisible under `SELECT`. In [`V12__rls_context_helpers_and_policies.sql:953-969`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L953-L969), `prediction_runs_select` restricts `ROLE_system_recovery` to `job_status IN ('QUEUED', 'LOADING_CHECKPOINTS', 'EXTRACTING_FEATURES', 'INFERRING', 'CALIBRATING', 'POSTPROCESSING')` (omitting `'FAILED'`), whereas `prediction_runs_update` `WITH CHECK` ([`V12:1005-1012`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L1005-L1012)) requires `job_status = 'FAILED'`. Thus the state transition `'QUEUED' -> 'FAILED'` passes `prediction_runs_update` `USING` and `WITH CHECK`, yet is aborted (`42501`) by `prediction_runs_select` against the resulting `'FAILED'` row.

---

## 2. Classification of Historical & Current Failures (`task-8920` – `task-8997`)

| Category | Run Log | Defect Summary & Exact Evidence | Status |
|---|---|---|---|
| **Migration failure** | *None* (`task-8920`..`task-8997`) | `Flyway` `V1`–`V12` applied cleanly on empty PG19 and populated `V11`->`V12` databases (`0.13s–0.21s`). *(Pre-V12 backfill `V12:243–253` added in `task-8960`–`task-8970` cycle for direct-tenant `V10`–`V11` rows created before triggers exist.)* | **Clean (0 migration errors)** |
| **Policy failure (Prior, Fixed)** | `task-8946` | `recording_sessions_insert` (`L3`) queried `patients` (`L3`), whose `patients_select` (`clinician_reviewer`) queried `recording_sessions`, triggering PG19 relation cycle **`42P17`**. Fixed by checking `public.internal_patient_in_active_tenant(recording_sessions.patient_id)` (`L0`) in [`V12:814`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L814) and documented in `M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md`. | **Resolved (0 `42P17` regressions in `task-8970`)** |
| **Policy failure (Active Root Cause)** | `task-8970`, `task-8982`, `task-8987`, `task-8997` | `prediction_runs_select` ([`V12:953-969`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L953-L969)) forbids `job_status = 'FAILED'` for `ROLE_system_recovery`, conflicting with `prediction_runs_update` `WITH CHECK` ([`V12:1005-1012`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L1005-L1012)) and raising **`42501`**. | **Active (Root Cause Identified)** |
| **Fixture failures (Prior, Fixed)** | `task-8927`, `task-8938`, `task-8960` | Invalid `patients` `cohort_origin` (`LOCAL_PSG_AUDIO`) / `patient_pseudonym` (`V1` check constraint), nonexistent `linked_by_user_id` on `patient_user_links`, missing `lifecycle_status` in `INSERT INTO recording_sessions`. | **Resolved** |
| **Test-harness failures (Prior, Fixed + Cleanup Needed)** | `task-8920`, `task-8946`, `task-8997` | (1) `task-8920`: seeding after `V12` without GUCs under `FORCE RLS` (`patients_restrictive_tenant_insert`); fixed via `target("11")` -> seed -> `V12`. (2) `task-8946`: uppercase `'PUBLIC'` in `has_function_privilege`, expecting `42501` instead of `0` rows when `UPDATE USING` filters out rows, missing `app.rollback()` causing `25P02`, and strict `0` assertion on global `model_versions`. (3) Current: temporary diagnostic prints and duplicate probes exist at [`M3CV12RlsDatabaseMigrationTest.java:561-589`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M3CV12RlsDatabaseMigrationTest.java#L561-L589) from `task-8982`/`8987`/`8997` and must be removed when applying the fix. | **Prior resolved; `L561–589` diagnostic cleanup pending** |

---

## 3. Five-Point Investigation of `prediction_runs UPDATE`

All checks below are established directly from [`V12__rls_context_helpers_and_policies.sql`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L952-L1013), [`M3CV12RlsDatabaseMigrationTest.java`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M3CV12RlsDatabaseMigrationTest.java#L559-L598), and PG19 runtime output in [`task-8997.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8997.log#L77-L102):

1. **`UPDATE USING` ([`V12:981-1004`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L981-L1004)):**
   Evaluates `TRUE` for `ROLE_system_recovery` on `RUN_A1_QUEUED` (`session_id = SESS_A2_UNASSIGNED`, `job_status = 'QUEUED'`): `has_somnisense_role('ROLE_system_recovery')` is `true`, `internal_session_in_active_tenant(session_id)` is `true`, and `'QUEUED'` is in `('QUEUED', 'LOADING_CHECKPOINTS', 'EXTRACTING_FEATURES', 'INFERRING', 'CALIBRATING', 'POSTPROCESSING')`. (Verified: `SELECT count(*) FROM prediction_runs` returned `1` with `run_id = RUN_A1_QUEUED` at `L574–575`, and PG did not return `0` rows updated.)
2. **`UPDATE WITH CHECK` ([`V12:1005-1012`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L1005-L1012)):**
   Evaluates `clinical_session_readable(session_id) OR (has_somnisense_role('ROLE_system_recovery') AND internal_session_in_active_tenant(session_id) AND job_status = 'FAILED')`.
   - For `SET job_status = 'QUEUED'` (`L577`): correctly failed `42501` (`UPDATE_TO_QUEUED_ERR=42501` in `task-8997.log:81`) because `'QUEUED' != 'FAILED'`.
   - For `SET job_status = 'FAILED'` (`L590`): `prediction_runs_update` `WITH CHECK` itself evaluates **`TRUE`**.
   - *(Secondary hygiene observation at `V12:1006`: `WITH CHECK`'s first branch uses bare `clinical_session_readable(session_id)` without repeating `AND (has_somnisense_role('ROLE_researcher_analyst') OR has_somnisense_role('ROLE_system_admin') OR has_somnisense_role('ROLE_system_worker'))` from `USING`. While `USING` already blocks `ROLE_clinician_reviewer` (`0` rows touched), aligning `WITH CHECK` symmetrically with `USING` avoids over-broad `WITH CHECK` expression semantics.)*
3. **`SELECT`-Policy Interaction ([`V12:953-969`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L953-L969)) — THE ROOT CAUSE:**
   PostgreSQL enforces `FOR SELECT` policies (`prediction_runs_select`) as `WithCheckOption` checks on the post-update tuple whenever `UPDATE` requires `SELECT` access on target columns (`WHERE run_id = ...`, even without `RETURNING`). `prediction_runs_select` only allows `ROLE_system_recovery` to see non-terminal runs (`'QUEUED'`, ..., `'POSTPROCESSING'`), rejecting `'FAILED'`.
   **Controlled A/B Proof in `task-8997.log:82`:** Executing the identical statement `UPDATE prediction_runs SET job_status = 'FAILED' WHERE run_id = '...'` in the same transaction flow as `ROLE_researcher_analyst` (for whom `clinical_session_readable(session_id)` satisfies `prediction_runs_select` even when `job_status = 'FAILED'`) succeeded cleanly with `UPDATE_AS_RES_ROWS=1`, proving no trigger (`V8`/`V9`), FK constraint, or table privilege blocked the update.
4. **Parent-Table RLS Visibility:**
   `clinical_session_readable(session_id)` ([`V12:140-162`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L140-L162)) reads `recording_sessions` (`L2`) and intentionally excludes `ROLE_system_recovery` (`false`). `ROLE_system_recovery` instead checks tenant ownership via `L0` `SECURITY DEFINER` `public.internal_session_in_active_tenant(session_id)` (`session_tenant_map`), which returned `true` (`BEFORE_UPD ... check=true`). Parent-table visibility did not cause the failure.
5. **Transaction-Local GUC Values:**
   Directly logged immediately prior to the failing statement ([`task-8997.log:80`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8997.log#L80)):
   `roles=ROLE_system_recovery`, `tid=00000000-0000-4000-8000-000000000001`, `has_somnisense_role('ROLE_system_recovery') AND internal_session_in_active_tenant(SESS_A2_UNASSIGNED) = true`. Context binding is intact.

---

## 4. Verification of Earlier `42P17` Fixes (No Regressions)

In [`task-8970.log:77-98`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-8970.log#L77-L98), all `5` remaining test methods in `M3CV12RlsDatabaseMigrationTest` passed on PostgreSQL 19.0 after switching `recording_sessions_insert` (`V12:814`) to `public.internal_patient_in_active_tenant(recording_sessions.patient_id)` (`L0`):
- `verifyV1ToV12ChecksumsRoleAttributesTableOwnershipRlsAndPolicies` — PASS
- `at2AndAt10MissingBlankAndMalformedContextFailClosedAcrossAll21Tables` — PASS
- `at1At4At5At6At9TenantIsolationSequentialConnectionReuseAndImmutability` — PASS (including `AT-9` cross-tenant `patient_id` probe failing `42501` without `42P17`)
- `at12At13At16ReviewerPatientAndSecurityDefinerContractWithoutRecursion` — PASS (including `AT-12` assigned reviewer seeing session + patient without `42P17`)
- `at11At15At17At18At19At20MappingContinuityBffIsolationAndWorkerOwnershipGuards` — PASS (including `AT-19` new patient + session creation `RETURNING *` and downstream reviewer/patient links)

Zero `42P17` recursion regressions occurred.

---

## 5. Smallest Justified Correction (Ready to Apply)

To resolve the PG19 `UPDATE` vs `FOR SELECT` check without weakening recovery least privilege (`COMPLETED`, `ABSTAINED_FULL`, and ordinary non-restart `FAILED` runs remain completely hidden from `ROLE_system_recovery`):

1. **`V12__rls_context_helpers_and_policies.sql` (`prediction_runs_select` and `prediction_runs_update`):**
   - In `prediction_runs_select` ([`V12:958-968`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L958-L968)), keep `ROLE_system_recovery` scoped strictly by `internal_session_in_active_tenant(session_id)` and allow selecting non-terminal statuses **or** `(job_status = 'FAILED' AND error_code = 'ORPHANED_BY_RESTART')` — the exact terminal state produced by [`InferenceOrchestrationService.recoverOrphanedRunsOnStartup()`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java#L134) (`run.markFailed("ORPHANED_BY_RESTART")`).
   - In `prediction_runs_update` ([`V12:1005-1012`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L1005-L1012)), tighten `ROLE_system_recovery` `WITH CHECK` to `job_status = 'FAILED' AND error_code = 'ORPHANED_BY_RESTART'` (still leaving `USING` strictly at `job_status IN ('QUEUED', ..., 'POSTPROCESSING')` so already-terminal runs — even `ORPHANED_BY_RESTART` ones — cannot be re-targeted, alongside `V9` trigger `23514`), and match the `clinical_session_readable(session_id)` branch with `USING`'s explicit writer roles (`ROLE_researcher_analyst`, `ROLE_system_admin`, `ROLE_system_worker`).
2. **`M3CV12RlsDatabaseMigrationTest.java` (`at8At14AuthResolverAndTenantBoundSystemRecoveryWithoutRecursion`):**
   - Remove the temporary diagnostic probes (`L561–589`), update the valid recovery SQL to `SET job_status = 'FAILED', error_code = 'ORPHANED_BY_RESTART'`, and verify both negative cases: transitioning to `'FAILED'` with a disallowed `error_code`, transitioning to `'COMPLETED'`, or targeting a Tenant B run all fail (`42501` / `0` rows).
3. **`docs/milestones/platform/M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md`:**
   - Synchronize row `prediction_runs` (`L70`) with the tightened `SELECT` and `UPDATE` predicates so G1 documentation remains 1:1 with `V12`.

---

## 6. Post-Fix Verification Results

After applying the exact correction above (`V12:952-1028`, `M3CV12RlsDatabaseMigrationTest.java:559-586`, and `M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md:70`):

1. **Focused Failing Test Run ([`task-9099.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-9099.log)):**
   `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=M3CV12RlsDatabaseMigrationTest#at8At14AuthResolverAndTenantBoundSystemRecoveryWithoutRecursion"`
   - Result: **Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS**
2. **Complete `V12` Test Class Run ([`task-9103.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-9103.log), re-verified after audit hardening in [`task-9152.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-9152.log)):**
   `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=M3CV12RlsDatabaseMigrationTest"`
   - Result: **Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS**
3. **Fail-Closed Startup Guard Run ([`task-9108.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-9108.log)):**
   `.\backend\mvnw.cmd -f backend\pom.xml test "-Dtest=SecurityConfigFailClosedTest"`
   - Result: **Tests run: 6, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS**
4. **Canonical Database Non-Cutover Confirmed:** Live `somnisense-advanced-postgres` (`:5434`, `somnisense_advanced`) remains at Flyway rank `11` (`11/11` applied) with `0` tables having `rowsecurity = true` and unmodified baseline counts (`tenants=1, users=2, patients=2, recording_sessions=4, prediction_runs=3, audit_logs=385`).
