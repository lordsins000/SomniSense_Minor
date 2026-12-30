# SOMNISENSE ADVANCED — M3-C-G1 Schema Classification, Policy DAG & Coverage Matrix

- **Milestone:** `M3-C-G1` (Final Technical Closure — Acyclic Policy DAG & Reconciled 21-Table Matrix, Zero Code/Schema Changes)
- **Date:** `2026-12-09`
- **Database Baseline:** PostgreSQL `19` (`somnisense_advanced`), Flyway `V1`–`V11` (`21` application/identity/session tables + `flyway_schema_history`)

---

## 1. Helper Predicates, `PERMISSIVE`/`RESTRICTIVE` Semantics & Acyclic Policy DAG

> **Helper Functions (`owned by somnisense_migrator`, `GRANT EXECUTE` to `somnisense_app`):**  
> - `STABLE SECURITY INVOKER`: `tid() = current_somnisense_tenant_id()`, `uid() = current_somnisense_user_id()`, `sub() = current_somnisense_actor_subject()`, `auth_iss() = current_somnisense_auth_issuer()`, `auth_sub() = current_somnisense_auth_subject()`, `role(r) = has_somnisense_role(r)`.  
> - `STABLE SECURITY DEFINER` (`SET search_path = pg_catalog, public`): `sess_in_tid(s_id) = internal_session_in_active_tenant(s_id)`, `pat_in_tid(p_id) = internal_patient_in_active_tenant(p_id)` — return `BOOLEAN` only (`current_user = 'somnisense_migrator'` inside `FORCE RLS` mapping tables, keeping `session_tenant_map` and `tenant_patient_links` unreadable via direct `SELECT` for `ROLE_clinician_reviewer`, `ROLE_patient`, `ROLE_system_worker`, and `ROLE_system_recovery`).

### 1.1 PostgreSQL Policy Evaluation Semantics
- All **`PERMISSIVE`** (`polpermissive = true`) policies on `(table, cmd)` are **`OR`-ed** together.
- All **`RESTRICTIVE`** (`polpermissive = false`) policies on `(table, cmd)` are **`AND`-ed** onto the permissive result.
- Every table below sets **`ENABLE ROW LEVEL SECURITY`** and **`FORCE ROW LEVEL SECURITY`**.

### 1.2 Directed Policy-Dependency Graph (Guaranteed Cycle-Free DAG)

To prevent PostgreSQL `SQLSTATE 42P17` (`infinite recursion detected in policy`), every RLS policy and helper function strictly references **only lower-level tables** (`Level k -> Level < k`) with **zero self-references**:

```mermaid
flowchart TD
    L0["Level 0 (Pure GUC Predicates — Zero Table Queries):<br/>session_tenant_map (SELECT only) | tenant_patient_links (SELECT only) | users | model_versions | audit_logs |<br/>spring_session | spring_session_attributes | oauth2_authorized_client | oidc_provider_sessions"]
    L1["Level 1 (Queries Level 0 Only):<br/>platform_roles -> users<br/>tenant_memberships -> users<br/>session_reviewer_assignments -> session_tenant_map<br/>patient_user_links -> tenant_patient_links<br/>session_owner_user_map -> session_tenant_map"]
    L2["Level 2 (Queries Level 0 & Level 1 Only):<br/>tenants -> tenant_memberships, users<br/>recording_sessions -> session_tenant_map, tenant_patient_links, session_reviewer_assignments"]
    L3["Level 3 (Queries Level 0, 1, 2 Only):<br/>stream_assets -> recording_sessions<br/>signal_quality_assessments -> recording_sessions<br/>prediction_runs -> recording_sessions, session_tenant_map<br/>patients -> tenant_patient_links, recording_sessions (SELECT)"]
    L4["Level 4 (Queries Level 3 Only):<br/>predicted_event_intervals -> prediction_runs"]

    L4 --> L3 --> L2 --> L1 --> L0
```

**Cycle-Breaking Proofs (Blockers 1–3 Resolved):**
1. **`recording_sessions` <-> `session_reviewer_assignments` Broken:** `session_reviewer_assignments` validates tenant ownership via **`session_tenant_map` (Level 0)**—never via `recording_sessions` or `clinical_session_readable()`.
2. **`recording_sessions` <-> `patients` Relation Cycle Prevented (`42P17` Empirical Fix):** PostgreSQL evaluates relation-level policy cycles across commands (`INSERT` `WITH CHECK` -> `patients SELECT` -> `recording_sessions SELECT` triggers `42P17`). Because `trg_patients_sync_tenant_link` (`FDR-1`) populates `tenant_patient_links` atomically for all new patients, `recording_sessions` `INSERT` validates `patient_id` via pure `L0` `pat_in_tid(recording_sessions.patient_id)`, keeping `recording_sessions` strictly at `L2` with zero edges to `patients`.
3. **Legacy Mapping `INSERT` Revoked (`Finding 1`):** `V12` executes `REVOKE INSERT ON session_tenant_map, tenant_patient_links FROM somnisense_app;` (new M3+ rows carry direct non-null `tenant_id`), eliminating runtime insertion into legacy mapping tables cleanly.
3. **`users` Self-Reference Eliminated:** `users` policies use **zero** subqueries on `users`; `ROLE_auth_resolver` has **no `UPDATE` policy** on `users`.
4. **`session_tenant_map` / `tenant_patient_links` Kept Pure Level 0:** Neither `INSERT` policy queries `recording_sessions` or `patients` (FK constraints + `tenant_id = tid()` enforce integrity without upward policy edges).

---

## 2. Complete 21-Table Classification & Reconciled Policy Matrix

### 2.1 Direct & Hybrid Tenant-Owned Tables (`6` Tables)

| Table (`Level`) | `somnisense_app` Privs | `polpermissive` | `SELECT` (`USING`) | `INSERT` (`WITH CHECK`) | `UPDATE` (`USING` & `WITH CHECK`) | `DELETE` (`USING`) |
|---|---|---|---|---|---|---|
| **`session_tenant_map`** (`L0`) | **`SELECT` ONLY** *(`V12` revokes `INSERT` from `somnisense_app`)* | `PERMISSIVE` | `current_user = 'somnisense_migrator' OR (tenant_id = tid() AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin')))` *(hides rows from direct `SELECT` by `clinician_reviewer`/`patient`/`worker`/`recovery`)* | `current_user = 'somnisense_migrator'` *(trusted `AFTER INSERT` trigger `trg_recording_sessions_sync_tenant_map` only)* | *Revoked (`V10`)* | *Revoked (`V10`)* |
| **`tenant_patient_links`** (`L0`) | **`SELECT` ONLY** *(`V12` revokes `INSERT` from `somnisense_app`)* | `PERMISSIVE` | `current_user = 'somnisense_migrator' OR (tenant_id = tid() AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin')))` *(hides rows from direct `SELECT` by `clinician_reviewer`/`patient`/`worker`)* | `current_user = 'somnisense_migrator'` *(trusted `AFTER INSERT` trigger `trg_patients_sync_tenant_link` only)* | *Revoked (`V10`)* | *Revoked (`V10`)* |
| **`tenant_memberships`** (`L1`) | `SELECT, INSERT, UPDATE, DELETE` | `PERMISSIVE` | `role('ROLE_system_admin') OR user_id = uid() OR (role('ROLE_auth_resolver') AND EXISTS (SELECT 1 FROM users u WHERE u.user_id = tenant_memberships.user_id AND u.oidc_issuer = auth_iss() AND u.oidc_subject = auth_sub())) OR (role('ROLE_local_dev_provisioner') AND tenant_id = tid())` *(W3)* | `role('ROLE_system_admin') OR (role('ROLE_local_dev_provisioner') AND tenant_id = tid())` *(W2/W3)* | `role('ROLE_system_admin')` (`USING` & `WITH CHECK` preserving `tenant_id`) | `role('ROLE_system_admin')` |
| **`tenants`** (`L2`) | `SELECT, INSERT, UPDATE` | `PERMISSIVE` | `role('ROLE_system_admin') OR tenant_id = tid() OR (role('ROLE_system_recovery') AND tenant_status = 'ACTIVE') OR (role('ROLE_auth_resolver') AND EXISTS (SELECT 1 FROM tenant_memberships tm JOIN users u ON u.user_id = tm.user_id WHERE tm.tenant_id = tenants.tenant_id AND u.oidc_issuer = auth_iss() AND u.oidc_subject = auth_sub()))` | `role('ROLE_system_admin')` | `role('ROLE_system_admin')` (`USING` & `WITH CHECK`) | *Revoked (`V10`)* |
| **`recording_sessions`** (`L2`) | `SELECT, INSERT, UPDATE` | `RESTRICTIVE` tenant guard + `PERMISSIVE` role rules | **Tenant match (`AND`):** `(tenant_id = tid() OR (tenant_id IS NULL AND sess_in_tid(session_id)))` **AND** (`role('ROLE_researcher_analyst')` OR `role('ROLE_system_admin')` **(D2)** OR `role('ROLE_system_worker')` OR `(role('ROLE_clinician_reviewer') AND EXISTS (SELECT 1 FROM session_reviewer_assignments sra WHERE sra.session_id = recording_sessions.session_id AND sra.reviewer_subject = sub()))`) *(excludes `ROLE_patient`; M5 summary deferred)* | `tenant_id IS NOT NULL AND tenant_id = tid() AND ((role('ROLE_researcher_analyst') AND owner_subject = sub()) OR role('ROLE_system_admin')) AND pat_in_tid(recording_sessions.patient_id)` *(researcher cannot forge `owner_subject`; `AFTER INSERT` trigger syncs `session_tenant_map`)* | `USING` = `(tenant_id = tid() OR (tenant_id IS NULL AND sess_in_tid(session_id)))` AND ((`role('ROLE_researcher_analyst')` AND `owner_subject = sub()`) OR `role('ROLE_system_admin')` OR `role('ROLE_system_worker')`); `WITH CHECK` = `(tenant_id = tid() OR (tenant_id IS NULL AND sess_in_tid(session_id)))` AND ((`role('ROLE_researcher_analyst')` AND `owner_subject = sub()`) OR `role('ROLE_system_admin')` OR `role('ROLE_system_worker')`) **AND `pat_in_tid(recording_sessions.patient_id)`** **+ `BEFORE UPDATE` trigger `enforce_recording_session_role_column_guards()` blocking `owner_subject`/`patient_id`/`tenant_id` changes by `ROLE_system_worker`** *(zero `42P17` recursion; `V7` locks finalized fields)* | *Revoked (`V4`)* |
| **`patients`** (`L3`) | `SELECT, INSERT, UPDATE` | `RESTRICTIVE` tenant guard + `PERMISSIVE` role rules | **Tenant match (`AND`):** `(tenant_id = tid() OR (tenant_id IS NULL AND pat_in_tid(patient_id)))` **AND** (`role('ROLE_researcher_analyst')` OR `role('ROLE_system_admin')` **(D2)** OR `(role('ROLE_clinician_reviewer') AND EXISTS (SELECT 1 FROM recording_sessions rs WHERE rs.patient_id = patients.patient_id)))` *(excludes `ROLE_patient` & `ROLE_system_worker`; M5 summary deferred)* | `tenant_id IS NOT NULL AND tenant_id = tid() AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin'))` | `USING` = `(tenant_id = tid() OR (tenant_id IS NULL AND pat_in_tid(patient_id)))` AND (`ROLE_researcher_analyst`/`ROLE_system_admin`); `WITH CHECK` = `(tenant_id = tid() OR (tenant_id IS NULL AND pat_in_tid(patient_id)))` AND (`ROLE_researcher_analyst`/`ROLE_system_admin`) | *Revoked (`V4`)* |

> **Deferred M5 Patient Portal Summary Contract (`Finding 1`):** Because PostgreSQL RLS restricts rows rather than columns, M3-C denies `ROLE_patient` `SELECT` on base `patients` and `recording_sessions`. Future **M5** patient portal views (`/api/v1/my/sessions`) must expose **only** explicit non-clinical summary field projections (`patient_pseudonym`, `cohort_origin`, `sync_contract`, `lifecycle_status`, `duration_seconds`, `finalized_at`—never internal regression parameters, storage keys, raw streams, QC, or predictions) through a dedicated tenant-scoped read projection gated by `ACTIVE` `patient_user_links` + `tenant_patient_links.tenant_id = tid()`.

### 2.2 Indirectly Tenant-Owned Tables (`7` Tables)

> Helper `clinical_session_readable(s_id UUID)` (`L2` dependency) checks `EXISTS (SELECT 1 FROM recording_sessions rs WHERE rs.session_id = s_id)` **AND** `(role('ROLE_researcher_analyst') OR role('ROLE_clinician_reviewer') OR role('ROLE_system_admin') OR role('ROLE_system_worker'))`. `ROLE_patient` has **zero** access to any table below except own `patient_user_links`.

| Table (`Level`) | `somnisense_app` Privs | `polpermissive` | `SELECT` (`USING`) | `INSERT` (`WITH CHECK`) | `UPDATE` (`USING` & `WITH CHECK`) | `DELETE` (`USING`) |
|---|---|---|---|---|---|---|
| **`session_reviewer_assignments`** (`L1`) | `SELECT, INSERT, UPDATE, DELETE` | `PERMISSIVE` | `sess_in_tid(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin') OR (role('ROLE_clinician_reviewer') AND reviewer_subject = sub()))` | `sess_in_tid(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin'))` | Same as `INSERT` | Same as `INSERT` |
| **`session_owner_user_map`** (`L1`) | `SELECT, INSERT` | `PERMISSIVE` | `sess_in_tid(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin'))` *(Finding 2: excludes `ROLE_clinician_reviewer`)* | `sess_in_tid(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin'))` | *Revoked (`V10`)* | *Revoked (`V10`)* |
| **`patient_user_links`** (`L1`) | `SELECT, INSERT, UPDATE` | `PERMISSIVE` | `(role('ROLE_patient') AND user_id = uid() AND link_status = 'ACTIVE' AND pat_in_tid(patient_id)) OR (pat_in_tid(patient_id) AND (role('ROLE_system_admin') OR role('ROLE_researcher_analyst')))` *(Finding 1: uses `L0` `pat_in_tid` without exposing `tenant_patient_links` directly)* | `role('ROLE_system_admin') AND pat_in_tid(patient_id)` | Same as `INSERT` | *Revoked (`V10`)* |
| **`stream_assets`** (`L3`) | `SELECT, INSERT` | `PERMISSIVE` | `clinical_session_readable(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_clinician_reviewer') OR role('ROLE_system_admin'))` *(excludes `ROLE_system_worker`)* | `clinical_session_readable(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin'))` | *Revoked (`V10`)* | *Revoked (`V4`)* |
| **`signal_quality_assessments`** (`L3`) | `SELECT, INSERT` | `PERMISSIVE` | `clinical_session_readable(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_clinician_reviewer') OR role('ROLE_system_admin'))` *(excludes `ROLE_system_worker`)* | `clinical_session_readable(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin'))` | *Revoked (`V10`)* | *Revoked (`V4`)* |
| **`prediction_runs`** (`L3`) | `SELECT, INSERT, UPDATE` | `PERMISSIVE` | `clinical_session_readable(session_id) OR (role('ROLE_system_recovery') AND sess_in_tid(session_id) AND (job_status IN ('QUEUED','LOADING_CHECKPOINTS','EXTRACTING_FEATURES','INFERRING','CALIBRATING','POSTPROCESSING') OR (job_status = 'FAILED' AND error_code = 'ORPHANED_BY_RESTART')))` | `clinical_session_readable(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin'))` | `USING`: `(clinical_session_readable(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin') OR role('ROLE_system_worker'))) OR (role('ROLE_system_recovery') AND sess_in_tid(session_id) AND job_status IN ('QUEUED','LOADING_CHECKPOINTS','EXTRACTING_FEATURES','INFERRING','CALIBRATING','POSTPROCESSING'))`; `WITH CHECK`: `(clinical_session_readable(session_id) AND (role('ROLE_researcher_analyst') OR role('ROLE_system_admin') OR role('ROLE_system_worker'))) OR (role('ROLE_system_recovery') AND sess_in_tid(session_id) AND job_status = 'FAILED' AND error_code = 'ORPHANED_BY_RESTART')` | *Revoked (`V4`)* |
| **`predicted_event_intervals`** (`L4`) | `SELECT, INSERT` | `PERMISSIVE` | **`(role('ROLE_researcher_analyst') OR role('ROLE_clinician_reviewer') OR role('ROLE_system_admin'))`** `AND EXISTS (SELECT 1 FROM prediction_runs pr WHERE pr.run_id = predicted_event_intervals.run_id)` *(Finding 2: explicit allow-list; excludes `ROLE_patient`, `ROLE_system_recovery`, `ROLE_system_worker`, `ROLE_ml_operator`)* | `role('ROLE_system_worker') AND EXISTS (SELECT 1 FROM prediction_runs pr WHERE pr.run_id = predicted_event_intervals.run_id AND pr.job_status IN ('QUEUED','LOADING_CHECKPOINTS','EXTRACTING_FEATURES','INFERRING','CALIBRATING','POSTPROCESSING'))` *(worker `INSERT` on active non-terminal runs only)* | *Revoked (`V10`)* | *Revoked (`V10`)* |

### 2.3 Global/Shared, System/Governance & Immutable/Audit Tables (`4` Tables)

| Table (`Level`) | `somnisense_app` Privs | `polpermissive` | `SELECT` (`USING`) | `INSERT` (`WITH CHECK`) | `UPDATE` (`USING` & `WITH CHECK`) | `DELETE` (`USING`) |
|---|---|---|---|---|---|---|
| **`model_versions`** (`L0`) | `SELECT` | `PERMISSIVE` | `role('ROLE_researcher_analyst') OR role('ROLE_clinician_reviewer') OR role('ROLE_ml_operator') OR role('ROLE_system_admin')` *(excludes `ROLE_patient` & `ROLE_system_worker`)* | *Revoked (`V10`)* | *Revoked (`V10`)* | *Revoked (`V4`)* |
| **`users`** (`L0`) | `SELECT, INSERT, UPDATE` | `PERMISSIVE` | `role('ROLE_system_admin') OR user_id = uid() OR ((role('ROLE_auth_resolver') OR role('ROLE_local_dev_provisioner')) AND oidc_issuer = auth_iss() AND oidc_subject = auth_sub())` | `(role('ROLE_auth_resolver') AND oidc_issuer = auth_iss() AND oidc_subject = auth_sub() AND account_status = 'PENDING_ACTIVATION' AND activated_at IS NULL AND suspended_at IS NULL) OR (role('ROLE_local_dev_provisioner') AND oidc_issuer = 'somnisense-local-dev' AND oidc_subject = auth_sub()) OR role('ROLE_system_admin')` | **`role('ROLE_system_admin')` ONLY** *(zero self-reference; `ROLE_auth_resolver` cannot `UPDATE` `users`)* | *Revoked (`V10`)* |
| **`platform_roles`** (`L1`) | `SELECT, INSERT, UPDATE, DELETE` | `PERMISSIVE` | `role('ROLE_system_admin') OR user_id = uid() OR (role('ROLE_auth_resolver') AND EXISTS (SELECT 1 FROM users u WHERE u.user_id = platform_roles.user_id AND u.oidc_issuer = auth_iss() AND u.oidc_subject = auth_sub()))` | `role('ROLE_system_admin') OR role('ROLE_local_dev_provisioner')` *(W2: never `ROLE_auth_resolver`)* | `role('ROLE_system_admin')` | `role('ROLE_system_admin')` |
| **`audit_logs`** (`L0`) | `SELECT, INSERT` | `PERMISSIVE` | `role('ROLE_system_admin')` | `sub() IS NOT NULL AND (role('ROLE_gateway_anonymous') OR role('ROLE_auth_resolver') OR role('ROLE_local_dev_provisioner') OR role('ROLE_system_worker') OR role('ROLE_system_recovery') OR role('ROLE_bff_session_store') OR role('ROLE_system_admin') OR role('ROLE_researcher_analyst') OR role('ROLE_clinician_reviewer') OR role('ROLE_ml_operator') OR role('ROLE_patient'))` | *Blocked (`V1` + `V2`)* | *Blocked (`V1` + `V2`)* |

### 2.4 BFF Session & OIDC Infrastructure Tables — Approved **Decision D1 Option A** (`4` Tables, All `L0`)

| Table (`Level`) | `somnisense_app` Privs | `polpermissive` | `SELECT` (`USING`) | `INSERT` (`WITH CHECK`) | `UPDATE` (`USING` & `WITH CHECK`) | `DELETE` (`USING`) |
|---|---|---|---|---|---|---|
| **`spring_session`** (`L0`) | `SELECT, INSERT, UPDATE, DELETE` | `PERMISSIVE` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` |
| **`spring_session_attributes`** (`L0`) | `SELECT, INSERT, UPDATE, DELETE` | `PERMISSIVE` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` |
| **`oauth2_authorized_client`** (`L0`) | `SELECT, INSERT, UPDATE, DELETE` | `PERMISSIVE` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` |
| **`oidc_provider_sessions`** (`L0`) | `SELECT, INSERT, UPDATE, DELETE` | `PERMISSIVE` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` | `role('ROLE_bff_session_store')` |

*(Finding 2: `ROLE_system_admin` has **zero** direct `SELECT`/`DELETE` access on all four `V11` BFF tables; admin-triggered suspension invokes `SessionRevocationService` under `REQUIRES_NEW` `ROLE_bff_session_store`.)*

---

## 3. Mandatory Post-Migration `pg_policy.polpermissive` Verification Query

```sql
SELECT c.relname AS table_name,
       p.polname AS policy_name,
       p.polcmd  AS cmd,
       p.polpermissive AS is_permissive,
       pg_get_expr(p.polqual, p.polrelid) AS using_expr,
       pg_get_expr(p.polwithcheck, p.polrelid) AS with_check_expr
FROM pg_policy p
JOIN pg_class c ON c.oid = p.polrelid
JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE n.nspname = 'public'
ORDER BY c.relname, p.polpermissive, p.polcmd, p.polname;
```
Every row must show `rowsecurity = true` and `relforcerowsecurity = true` on all `21` tables, with `polpermissive = false` on all `RESTRICTIVE` tenant guards and `polpermissive = true` on all role policies.
