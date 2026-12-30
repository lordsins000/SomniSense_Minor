# SOMNISENSE ADVANCED — M3-C-G1 Implementation Readiness & Final Design Closure Report

- **Milestone:** `M3-C-G1 — PostgreSQL RLS Architecture & Readiness (Final Design Closure)`
- **Date:** `2026-12-09`
- **Status:** **`PASS`** *(Final Design Reconciliation Verified by Independent Security Auditor — Zero Cycles, Zero Remaining Issues; M3-C Implementation Remains UNAUTHORIZED)*
- **Baseline:** `M3-A PASS`, `M3-B PASS`, `V1`–`V11` immutable, `M1`/`M2`/`SOMNISENSE Basic` frozen, zero code/DDL/DML changes executed.

---

## 1. Approved Decision Record (`D1`–`D3`)

| Decision ID | Topic | Approved Resolution | Architectural & Implementation Consequence |
|---|---|---|---|
| **D1** | `V11` BFF Session Tables (`spring_session`, `spring_session_attributes`, `oauth2_authorized_client`, `oidc_provider_sessions`) | **Option A Approved:** `ENABLE` + `FORCE ROW LEVEL SECURITY` on all four `V11` tables | Use dedicated `ROLE_bff_session_store` transaction context; **no** second HikariCP pool; wrap `Spring Session`, `JdbcOAuth2AuthorizedClientService`, and `SessionRevocationService` operations in `@Transactional` boundaries (`W1`, `W4`). |
| **D2** | `ROLE_system_admin` Clinical Access Scope | **Explicit Active Tenant Approved** | All clinical/research data access—including `system_admin`—requires an explicitly bound active `somnisense.tenant_id`. Cross-tenant governance (`tenants`, `users`, `platform_roles`, `tenant_memberships`, `audit_logs`) remains separately authorized and audit-logged. |
| **D3** | `patients.patient_pseudonym` Uniqueness | **Global Uniqueness Preserved** | Preserve `V1` global `UNIQUE(patient_pseudonym)` and `409 PATIENT_PSEUDONYM_UNAVAILABLE` handling in `SessionService`. No uniqueness schema migration. |

---

## 2. Additive `V12+` Migration & Rollout Plan (Workstream 6)

1. **`V12__rls_context_helpers_and_policies.sql` (executed strictly by `somnisense_migrator`):**
   - Creates `STABLE SECURITY INVOKER` helpers (`current_somnisense_tenant_id()`, `current_somnisense_user_id()`, `current_somnisense_actor_subject()`, `current_somnisense_auth_issuer()`, `current_somnisense_auth_subject()`, `has_somnisense_role(TEXT)`, `clinical_session_readable(UUID)`) and narrow `STABLE SECURITY DEFINER` boolean-only mapping predicates (`internal_session_in_active_tenant(UUID)`, `internal_patient_in_active_tenant(UUID)`, owned by `somnisense_migrator`, `SET search_path = pg_catalog, public`); grants `EXECUTE` to `somnisense_app`.
   - Installs `AFTER INSERT` `SECURITY DEFINER` triggers (`trg_patients_sync_tenant_link`, `trg_recording_sessions_sync_tenant_map`) to populate `tenant_patient_links` / `session_tenant_map` automatically for new records while `somnisense_app` `INSERT` stays revoked, plus `BEFORE UPDATE` `enforce_recording_session_role_column_guards()` (`SECURITY INVOKER`) blocking worker `owner_subject`/`patient_id`/`tenant_id` mutations.
   - Applies `ALTER TABLE ... ENABLE ROW LEVEL SECURITY` and `ALTER TABLE ... FORCE ROW LEVEL SECURITY` across all **21** application/identity/governance/audit/BFF tables.
   - Executes `REVOKE INSERT ON session_tenant_map, tenant_patient_links FROM somnisense_app;` (**Finding 1**), paired with M3-C service updates removing transitional `save()` writes on those legacy backfill tables (`SessionService.createSession` & `IdentityLifecycleService` read `entity.getTenantId()` directly with `NULL` fallback).
   - Creates exact `RESTRICTIVE` and `PERMISSIVE` policies per `M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md` without touching `V1`–`V11` or mutating `V7`/`V9`/`V1` immutable records.
2. **Atomic Cutover & Locking:**
   - `ENABLE/FORCE RLS` + `CREATE POLICY` acquire brief metadata `ACCESS EXCLUSIVE` locks. Drain/stop backend (`:8081`) and inference (`:8090`), take pre-M3-C backup, drill-restore into an isolated DB, deploy updated backend (`TenantContextJpaTransactionManager` + `DbContextHolder` + `W1` wrapping + `AtomicBoolean` startup recovery) alongside `V12`, start backend, and execute the post-migration `pg_policy.polpermissive` check and `AT-1`–`AT-20`.
3. **Rollback Limitations:** Flyway Community has no automatic `undo`; rollback requires restoring the pre-M3-C dump or applying a forward corrective `V13` migration as `somnisense_migrator`.

---

## 3. Post-RLS Backup & Restore Procedure (Remediation 7)

Under `ENABLE` + `FORCE ROW LEVEL SECURITY`, `somnisense_app` sees only tenant-scoped rows (or `0` rows without GUCs) and **must never be used for backups or restores**.

1. **Privileged Offline Backup Identity:** Run backups strictly under an offline privileged operator identity (`somnisense_migrator` or `somnisense_pg_admin`, never configured in runtime `application*.yml` / `SOMNISENSE_APP_*`).
2. **Custom-Format Backup & Integrity Verification:**
   ```powershell
   docker exec -e PGPASSWORD="<offline-migrator-or-pg-admin-secret>" somnisense-advanced-postgres `
     pg_dump -U somnisense_pg_admin -d somnisense_advanced -Fc -f /tmp/pre_m3c_backup.dump
   docker cp somnisense-advanced-postgres:/tmp/pre_m3c_backup.dump I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_post_rls_YYYYMMDD_HHMMSS.dump
   docker exec somnisense-advanced-postgres rm -f /tmp/pre_m3c_backup.dump
   pg_restore --list I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_post_rls_YYYYMMDD_HHMMSS.dump
   Get-FileHash I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_post_rls_YYYYMMDD_HHMMSS.dump -Algorithm SHA256
   ```
   *(Verify `pg_restore --list` includes `SECURITY POLICY`, `ENABLE ROW SECURITY`, and `V1`–`V12` objects.)*
3. **Isolated Drill Restore & Post-Restore RLS Verification:**
   - Restore to a temporary drill database (`somnisense_rls_restore_drill`) as `somnisense_pg_admin` (preserving `somnisense_migrator` ownership of all 22 tables).
   - Verify `SELECT tablename, rowsecurity, relforcerowsecurity FROM pg_tables ...` confirms `true`/`true` on all **21** protected tables, `pg_policy` count/expressions match `V12`, `V1`–`V12` Flyway checksums match, and baseline row counts (`patients`, `recording_sessions`, `prediction_runs`, `audit_logs`) are 100% preserved. Drop drill DB cleanly afterward.

---

## 4. Remediation Traceability Matrix

| Item | Requirement / Audit Finding | Where Addressed |
|---|---|---|
| **D1 (Option A)** | `ENABLE`+`FORCE RLS` on all 4 `V11` BFF tables via `ROLE_bff_session_store`, no second pool, explicit `@Transactional` boundaries | `Architecture §1, §3.2, §4.1`; `Coverage Matrix §2.4`; `Threat Model AT-10`; `Readiness §1` |
| **D2** | Explicit active tenant required for all clinical/research access including `system_admin` | `Architecture §1, §3.1, §3.2`; `Coverage Matrix §2.1`; `Threat Model AT-1`; `Readiness §1` |
| **D3** | Preserve `V1` global `UNIQUE(patient_pseudonym)` + `409 PATIENT_PSEUDONYM_UNAVAILABLE` | `Architecture §1, §2`; `Threat Model T-RLS-5, AT-9`; `Readiness §1` |
| **Rem 1** | Restrict `clinician_reviewer` strictly to assigned sessions (`session_reviewer_assignments.reviewer_subject = sub()`) | `Architecture §3.2`; `Coverage Matrix §2.1, §2.2`; `Threat Model T-RLS-8, AT-12` |
| **Rem 2** | Exclude `ROLE_patient` from raw audio, physiological recordings, QC, and prediction data | `Architecture §3.2`; `Coverage Matrix §2.1, §2.2, §2.3`; `Threat Model T-RLS-8, AT-13` |
| **Rem 3** | Narrow `ROLE_auth_resolver` to exact `(auth_iss(), auth_sub())`; forbid activation/role grants | `Architecture §3.1, §3.2`; `Coverage Matrix §2.1, §2.3`; `Threat Model AT-14` |
| **Rem 4** | Canonical Execution-Role Registry covering all roles (`ROLE_system_recovery`, `ROLE_bff_session_store`, `ROLE_local_dev_provisioner`, etc.) | `Architecture §3.2` (single authoritative 11-role table) |
| **Rem 5** | Constrain startup recovery (`AtomicBoolean`, unfinished runs only, `FAILED` only, audit-logged) | `Architecture §3.2, §4.1`; `Coverage Matrix §2.1, §2.2`; `Threat Model T-RLS-9, AT-14` |
| **Rem 6** | Document `PERMISSIVE` (`OR`) vs `RESTRICTIVE` (`AND`) semantics + `pg_policy.polpermissive` query | `Architecture §3.3`; `Coverage Matrix §1, §3`; `Threat Model AT-10` |
| **Rem 7** | Complete post-RLS backup & restore procedure using offline privileged identity | `Readiness §3` |
| **W1** | Transactional wrapping for `JdbcOAuth2AuthorizedClientService` & `SessionRevocationService.removeAuthorizedClient` | `Architecture §4.1`; `Readiness §1` |
| **W2** | Restrict `platform_roles` `INSERT` (`ROLE_system_admin` / `local`-only `ROLE_local_dev_provisioner`) | `Architecture §3.2`; `Coverage Matrix §2.3`; `Threat Model AT-14` |
| **W3** | Restrict `tenant_memberships` `SELECT` (`tenant_id = tid()` for `ROLE_system_admin` only) | `Coverage Matrix §2.1`; `Threat Model AT-8` |
| **W4** | Extend `AT-10` to all 21 tables including the 4 `V11` BFF tables | `Threat Model AT-10` |
| **Blocker 1** | Break `recording_sessions` <-> `session_reviewer_assignments` <-> `patients` RLS cycle (`42P17`) via `session_tenant_map` & `tenant_patient_links` | `Coverage Matrix §1.2 (DAG), §2.1, §2.2`; `Threat Model AT-12` |
| **Blocker 2** | Remove `users` `UPDATE` self-referencing subquery (`42P17`); disallow `ROLE_auth_resolver` `UPDATE` on `users` | `Architecture §3.2, §4.1`; `Coverage Matrix §1.2, §2.3`; `Threat Model AT-14` |
| **Blocker 3** | Reconcile `ROLE_system_recovery` with `D2` using explicit per-tenant `tid()` recovery loop | `Architecture §3.2, §4.1`; `Coverage Matrix §2.1, §2.2`; `Threat Model AT-14` |
| **Finding 1** | Revoke `somnisense_app` `INSERT` on `session_tenant_map` & `tenant_patient_links` in `V12`; keep both `SELECT`-only `L0` | `Coverage Matrix §1.2, §2.1`; `Threat Model AT-15`; `Readiness §2` |
| **Finding 2** | Replace `NOT ROLE_patient` with explicit allow-list on `predicted_event_intervals`; trim `ROLE_system_worker` & exclude `ROLE_system_recovery` | `Architecture §3.2`; `Coverage Matrix §2.2, §2.3`; `Threat Model AT-11, AT-14` |
| **Recon 1** | Remove `ROLE_patient` `SELECT` from base `patients` & `recording_sessions` (M5 summary deferred); gate `patient_user_links` to `user_id=uid() AND ACTIVE` + `pat_in_tid` | `Architecture §3.2`; `Coverage Matrix §1.2, §2.1, §2.2`; `Threat Model AT-13` |
| **Recon 2** | Remove `ROLE_clinician_reviewer` `SELECT` from `session_owner_user_map` (zero backend usage) | `Architecture §3.2`; `Coverage Matrix §2.2`; `Threat Model AT-12` |
| **LP-1** | Hide `session_tenant_map` & `tenant_patient_links` from direct `SELECT` by `clinician_reviewer`/`patient`/`worker`/`recovery` via hardened `SECURITY DEFINER` boolean predicates | `Architecture §3.1a, §3.2`; `Coverage Matrix §1, §2.1, §2.2`; `Threat Model AT-16` |
| **LP-2** | Remove `ROLE_system_admin` `SELECT`/`DELETE` from all 4 `V11` BFF tables; route suspension cleanup through `SessionRevocationService` `REQUIRES_NEW` `ROLE_bff_session_store` | `Architecture §3.2, §4.1`; `Coverage Matrix §2.4`; `Threat Model AT-17` |
| **LP-3** | Enforce `owner_subject = sub()` in both `INSERT` & `UPDATE` `WITH CHECK` for `ROLE_researcher_analyst` on `recording_sessions`; evaluate column-level `UPDATE` | `Coverage Matrix §2.1`; `Threat Model AT-18` |
| **FDR-1** | Trusted `AFTER INSERT` `SECURITY DEFINER` triggers syncing `tenant_patient_links` / `session_tenant_map` for new records while `somnisense_app` `INSERT` stays revoked | `Architecture §3.1a`; `Coverage Matrix §2.1`; `Threat Model AT-19`; `Readiness §2` |
| **FDR-2** | `BEFORE UPDATE` `enforce_recording_session_role_column_guards()` preserving `owner_subject`/`patient_id`/`tenant_id` for `ROLE_system_worker` without `42P17` | `Architecture §4.1`; `Coverage Matrix §2.1`; `Threat Model AT-20`; `Readiness §2` |
| **FDR-3** | Explicit `SECURITY DEFINER` boolean contract + `NOINHERIT` / no `SET ROLE somnisense_migrator` + `AT-1`–`AT-20` suite reconciliation | `Architecture §3.1a`; `Threat Model §2, AT-16`; `Readiness §2` |

---

## 5. Independent Security Auditor Final Design Reconciliation Re-Audit

- **Final Verdict:** **`PASS`** (`ec5b58e0-79da-4525-8edf-2ff5721f8fda`, strictly read-only re-audit of all four `M3-C-G1` documents against `V1`–`V11` and backend source).
- **Verified Final Reconciliations (`FDR-1`–`FDR-3`):**
  - **`FDR-1` (New-Record Mapping Continuity):** `somnisense_app` `INSERT` stays revoked on `session_tenant_map` and `tenant_patient_links`, while `V12` `AFTER INSERT` `SECURITY DEFINER` triggers (`trg_patients_sync_tenant_link`, `trg_recording_sessions_sync_tenant_map`, owned by `somnisense_migrator`, `SET search_path = pg_catalog, public`) populate `(NEW.tenant_id, NEW.patient_id)` and `(NEW.session_id, NEW.tenant_id)` inside the same transaction (`current_user = 'somnisense_migrator'` in `INSERT` `WITH CHECK` under `FORCE RLS`), preserving pure `L0` `sess_in_tid()`/`pat_in_tid()` and the acyclic `L0`–`L4` DAG (`AT-19`).
  - **`FDR-2` (Worker `owner_subject` Preservation):** `BEFORE UPDATE` trigger `enforce_recording_session_role_column_guards()` (`SECURITY INVOKER`) inspects `OLD.*` vs `NEW.*` directly (zero `42P17` recursion) and raises `42501` if `ROLE_system_worker` alters `owner_subject`, `patient_id`, `tenant_id`, or non-lifecycle columns (`AT-20`).
  - **`FDR-3` (`SECURITY DEFINER` Contract & `AT-1`–`AT-20`):** `internal_session_in_active_tenant` / `internal_patient_in_active_tenant` specify exact supplied UUID + active `tid()` matching, `FALSE` for `NULL`/unset `tid()`/missing/cross-tenant records, boolean output only, and `NOINHERIT` / no application `SET ROLE somnisense_migrator` (`AT-16`).
- **Read-Only Compliance:** All 21 tables, 11 execution roles, `L0`–`L4` DAG edges, `D1`–`D3`, `LP-1`–`LP-3`, and `AT-1`–`AT-20` are reconciled with zero remaining issues. Zero code edits, zero DDL/DML, zero `V12` creation/execution, zero RLS enablement, zero Docker/Keycloak/M1/M2/M3-A/M3-B/`SOMNISENSE Basic` changes, and zero Git commits/pushes. Production tenant isolation is **not** claimed until M3-C implementation and `AT-1`–`AT-20` pass.
