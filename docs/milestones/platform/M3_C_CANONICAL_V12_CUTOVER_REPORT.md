# SOMNISENSE ADVANCED — M3-C Canonical PostgreSQL V12 Cutover Report

**Milestone:** `M3-C` — Canonical PostgreSQL 19 `V12` RLS Cutover  
**Authorization:** Approved by Project Lead  
**Target Database:** Canonical `somnisense_advanced` (`127.0.0.1:5434`, container `somnisense-advanced-postgres`, PostgreSQL `19.0`)  
**Migration Baseline Prior to Cutover:** Flyway `V1`–`V11` (`RLS_COUNT=0`)  
**Pre-Cutover Gate References:**
- `docs/milestones/platform/M3_C_I3_SPRING_BOOT_RLS_INTEGRATION_REPORT.md` (Section 6)
- `docs/milestones/platform/M3_C_CANONICAL_CUTOVER_PREFLIGHT_REPORT.md` (`PREFLIGHT PASS WITH CONDITIONS`)

**Final Verdict:** **`PASS`**

---

## 1. Executive Summary

Authorized cutover of `V12__rls_context_helpers_and_policies.sql` (`SHA-256: C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0`) onto canonical `somnisense_advanced` completed cleanly at `2026-12-10T15:48:11+05:30` in `0.133s` using `somnisense_migrator` credentials transiently.

All **21** protected application tables now enforce `ENABLE ROW LEVEL SECURITY` and `FORCE ROW LEVEL SECURITY` in canonical `public` schema, governed by **67** `pg_policy` policies (including **6** `RESTRICTIVE` tenant guards), **6** transaction-local GUC helpers, **2** `SECURITY DEFINER` tenant predicates, **3** `V12` triggers, and fail-closed `somnisense_app` runtime isolation (`rolsuper = false`, `rolbypassrls = false`). All **V1–V11** Flyway checksums and all protected **M1 / M2 / M3-A / M3-B** data baselines (`patients=2`, `recording_sessions=4`, `prediction_runs=3`, `model_versions=2`, `stream_assets=5`, `signal_quality_assessments=3`) remain 100% preserved.

Controlled runtime restart and authenticated smoke tests passed across all five tiers (`5434`, `8090`, `8091`, `8081`, `5173`) with `SPRING_FLYWAY_ENABLED=false` and empty migrator/admin secrets in the runtime environment. One local-profile observation (`local`-dev foreign `X-Tenant-ID` returning `500` via PostgreSQL RLS `42501` instead of `403`, whereas non-local OIDC principals project empty authorities to `403`) is documented transparently under [Section 7](#7-deviations-and-observations).

---

## 2. Final Maintenance Checks (Pre-Cutover)

Verified at `2026-12-10T15:45:12+05:30` before applying `V12`:

| Check | Expected | Observed Result | Status |
|---|---|---|---|
| Writer ports clear (`8081`, `8090`, `8091`, `5173`) | `0` open ports | `OPEN_PORTS_COUNT=0` | `PASS` |
| Postgres container & endpoint | Healthy at `127.0.0.1:5434` | `somnisense-advanced-postgres \| Up 31 minutes (healthy) \| 127.0.0.1:5434->5432/tcp` | `PASS` |
| Approved `V12` SHA-256 | `C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0` | Exact match | `PASS` |
| Pre-cutover Flyway `V1`–`V11` | All `success=t`, `V12` absent | Ranks `1..11` present and `true`; `RLS_COUNT=0` | `PASS` |
| Primary backup (`I:`) SHA-256 & `pg_restore --list` | `5BEA4CAE6BAD8C9ABADC5CBD01B08FC2A050617DE1B15FF80C07A1F14078A853`, exit `0` | Exact SHA-256 match, `96,832` bytes, `RESTORE_LIST_EXIT=0` | `PASS` |
| Secondary copy (`F:`) SHA-256 & `pg_restore --list` | `5BEA4CAE6BAD8C9ABADC5CBD01B08FC2A050617DE1B15FF80C07A1F14078A853`, exit `0` | Exact SHA-256 match, `96,832` bytes, `RESTORE_LIST_EXIT=0` | `PASS` |
| Pre-cutover data baselines | Intact | `patients=2`, `recording_sessions=4`, `prediction_runs=3`, `audit_logs=385`, `users=2`, `tenants=1` | `PASS` |

### Verified Backup References (Preserved Untouched)
- **Primary (`I:`):** `I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_v11_preflight_20261210_151444.dump` (`96,832` bytes, `SHA-256: 5BEA4CAE6BAD8C9ABADC5CBD01B08FC2A050617DE1B15FF80C07A1F14078A853`)
- **Secondary (`F:`):** `F:\SOMNISENSE_ADVANCED_BACKUPS\somnisense_advanced_v11_preflight_copy_20261210_151444.dump` (`96,832` bytes, `SHA-256: 5BEA4CAE6BAD8C9ABADC5CBD01B08FC2A050617DE1B15FF80C07A1F14078A853`)
- **Condition Carried Forward:** Both partitions reside on physical `DiskNumber 0` under the project-lead-approved temporary single-NVMe exception; off-device physical disaster-recovery storage remains deferred.

---

## 3. V12 Migration Execution

To enforce strict separation between migration authority (`somnisense_migrator`) and normal Spring Boot runtime (`somnisense_app`), `V12` was executed directly against `jdbc:postgresql://127.0.0.1:5434/somnisense_advanced` via the project's pinned Flyway dependencies (`org.flywaydb.core.Flyway`, `backend/pom.xml` runtime classpath, `--target=12`) using `somnisense_migrator` credentials held transiently in process memory and cleared immediately after execution:

- **Migration Window:** `2026-12-10T15:48:09.3136739+05:30` → `2026-12-10T15:48:11.0034826+05:30`
- **Pre-Validation (`V1`–`V11`, `ignoreMigrationPatterns="*:pending"`):** `PRE_VALIDATE_SUCCESS=true` (12 migrations validated against filesystem & applied history)
- **Pending Script Verified:** `12 | V12__rls_context_helpers_and_policies.sql | -1897699877` (`PENDING_COUNT=1`)
- **Execution Output:** `Migrating schema "public" to version "12 - rls context helpers and policies"`; `Successfully applied 1 migration to schema "public", now at version v12 (execution time 00:00.133s)`
- **Outcome:** `MIGRATE_SUCCESS=true`, `MIGRATIONS_EXECUTED=1`, `TARGET_SCHEMA_VERSION=12`, exit code `0`.

No edits were made to `V1`–`V11` or `V12`, no `V13+` migrations were created or run, and `docker compose down -v` was never executed.

---

## 4. Post-Migration Database & RLS Verification

Read-only catalog and role verification against `somnisense_advanced` (`127.0.0.1:5434`):

### 4.1 Flyway Schema History (`V1`–`V12`)

| Rank | Version | Script | Checksum | Installed By | Success | Preserved |
|---:|---|---|---:|---|---|---|
| 1 | 1 | `V1__initial_core_schema.sql` | `-1124165246` | `somnisense_migrator` | `t` | Unchanged |
| 2 | 2 | `V2__roles_and_seed_models.sql` | `-731442091` | `somnisense_migrator` | `t` | Unchanged |
| 3 | 3 | `V3__retention_and_timeline_constraints.sql` | `-1630563801` | `somnisense_migrator` | `t` | Unchanged |
| 4 | 4 | `V4__tighten_app_role_privileges.sql` | `720961346` | `somnisense_migrator` | `t` | Unchanged |
| 5 | 5 | `V5__active_run_unique_index.sql` | `1247567945` | `somnisense_migrator` | `t` | Unchanged |
| 6 | 6 | `V6__register_qualified_p6b_model.sql` | `-1012441674` | `somnisense_migrator` | `t` | Unchanged |
| 7 | 7 | `V7__recording_session_finalization.sql` | `-1046713075` | `somnisense_migrator` | `t` | Unchanged |
| 8 | 8 | `V8__prediction_run_quality_reference.sql` | `1792989447` | `somnisense_migrator` | `t` | Unchanged |
| 9 | 9 | `V9__harden_prediction_run_lineage_immutability.sql` | `1122426373` | `somnisense_migrator` | `t` | Unchanged |
| 10 | 10 | `V10__identity_tenant_lifecycle_foundation.sql` | `1562719537` | `somnisense_migrator` | `t` | Unchanged |
| 11 | 11 | `V11__oidc_bff_session_and_authorized_client.sql` | `-1873138272` | `somnisense_migrator` | `t` | Unchanged |
| **12** | **12** | **`V12__rls_context_helpers_and_policies.sql`** | **`-1897699877`** | **`somnisense_migrator`** | **`t`** | **Applied** |

### 4.2 RLS & Policy Enforcement Summary

- **Protected Tables (`21 / 21`):** `audit_logs`, `model_versions`, `oauth2_authorized_client`, `oidc_provider_sessions`, `patient_user_links`, `patients`, `platform_roles`, `predicted_event_intervals`, `prediction_runs`, `recording_sessions`, `session_owner_user_map`, `session_reviewer_assignments`, `session_tenant_map`, `signal_quality_assessments`, `spring_session`, `spring_session_attributes`, `stream_assets`, `tenant_memberships`, `tenant_patient_links`, `tenants`, `users` — all verified with `relrowsecurity = t`, `relforcerowsecurity = t`, and `owner = somnisense_migrator`. `flyway_schema_history` retains `f / f` (`owner = somnisense_migrator`).
- **Policies (`pg_policy`):** `67` total policies in `public`, including all **`6` `RESTRICTIVE` (`polpermissive = f`)** tenant guards:
  - `patients`: `patients_restrictive_tenant_select` (`SELECT`), `patients_restrictive_tenant_insert` (`INSERT`), `patients_restrictive_tenant_update` (`UPDATE`)
  - `recording_sessions`: `recording_sessions_restrictive_tenant_select` (`SELECT`), `recording_sessions_restrictive_tenant_insert` (`INSERT`), `recording_sessions_restrictive_tenant_update` (`UPDATE`)
- **Security Functions (`somnisense_migrator`-owned, `search_path = pg_catalog, public`):**
  - `6` GUC helpers (`prosecdef = f`): `current_somnisense_tenant_id`, `current_somnisense_user_id`, `current_somnisense_actor_subject`, `current_somnisense_auth_issuer`, `current_somnisense_auth_subject`, `has_somnisense_role`
  - `2` `SECURITY DEFINER` mapping predicates (`prosecdef = t`): `internal_patient_in_active_tenant`, `internal_session_in_active_tenant`
  - Plus `clinical_session_readable`, `enforce_recording_session_role_column_guards`, `sync_patient_tenant_link_after_insert` (`prosecdef = t`), `sync_recording_session_tenant_map_after_insert` (`prosecdef = t`)
- **Triggers (`public`, `tgenabled = O`):** `trg_patients_sync_tenant_link` (`patients`), `trg_recording_sessions_sync_tenant_map` & `trg_recording_sessions_worker_column_guards` (`recording_sessions`), alongside preserved `V1`/`V7`/`V9` immutability triggers.
- **Role Flags (`pg_roles`):**
  - `somnisense_app`: `rolsuper=f`, `rolbypassrls=f`, `rolcreatedb=f`, `rolcreaterole=f`, `rolcanlogin=t`
  - `somnisense_migrator`: `rolsuper=f`, `rolbypassrls=f`, `rolcreatedb=f`, `rolcreaterole=f`, `rolcanlogin=t`
- **Unbound Runtime Role Fail-Closed Proof (`somnisense_app` with zero GUC context):** Querying `patients`, `recording_sessions`, `prediction_runs`, `audit_logs`, `users`, and `spring_session` returned `0 | 0 | 0 | 0 | 0 | 0`.

### 4.3 Backfill & Baseline Data Integrity (Pre-Smoke vs Post-Smoke)

| Table | Pre-Cutover | Post-V12 (Pre-Smoke) | Post-Smoke | Status |
|---|---:|---:|---:|---|
| `tenants` | `1` | `1` | `1` | Preserved |
| `users` | `2` | `2` | `3` | `+1` local smoke admin (`cutover.smoke.admin`) |
| `platform_roles` | `0` | `0` | `1` | `+1` local smoke admin role |
| `tenant_memberships` | `2` | `2` | `2` | Preserved |
| `patients` | `2` | `2` | `2` | **Preserved (`ADV_SIM_9001`, `ADV_SIM_9101`)** |
| `tenant_patient_links` | `2` | `2` | `2` | **Backfill count exact (`2`)** |
| `recording_sessions` | `4` | `4` | `4` | **Preserved** |
| `session_tenant_map` | `4` | `4` | `4` | **Backfill count exact (`4`)** |
| `session_owner_user_map` | `4` | `4` | `4` | **Preserved** |
| `stream_assets` | `5` | `5` | `5` | **Preserved** |
| `signal_quality_assessments` | `3` | `3` | `3` | **Preserved** |
| `model_versions` | `2` | `2` | `2` | **Preserved** |
| `prediction_runs` | `3` | `3` | `3` | **Preserved** |
| `audit_logs` | `385` | `385` | `414` | Append-only audit events recorded during smoke run |

---

## 5. Controlled Application Restart & Smoke Tests

Executed at `2026-12-10T15:57:34.9983036+05:30` → `2026-12-10T15:57:49.7603885+05:30` (`ALL_SERVICES_UP=True` at `15:57:44.0214346+05:30`):

- **Runtime Environment Controls:**
  - Two distinct 48-character hex ephemeral tokens generated in parent memory (`$tokInf`, `$tokSim`; never written to `.env`, disk, or logs).
  - `SPRING_FLYWAY_ENABLED=false` enforced; `SOMNISENSE_MIGRATOR_PASSWORD=""` and `POSTGRES_ADMIN_PASSWORD=""` explicitly cleared for runtime processes (`BACKEND_FLYWAY_LOG_LINES=0`).
  - `inference_service` (`127.0.0.1:8090`, `--workers 1`), `simulator_service` (`127.0.0.1:8091`), Spring Boot gateway (`127.0.0.1:8081`, `--spring.profiles.active=local`, `-Xmx512m`), and Vite frontend (`127.0.0.1:5173`, sensitive tokens/flags/DB passwords stripped) launched in isolated process scopes.

### Verified Smoke Results

| Check | Endpoint / Target | Observed Result | Status |
|---|---|---|---|
| Inference Health & Bundle | `GET :8090/internal/v1/health` (valid token) | `200`, `P6B_Hardened6B_DualPath_PlattCal_v1`, `artifact_count=27`, `manifest_verified=true`, `torch_device=cuda` | `PASS` |
| Simulator Health | `GET :8091/internal/v1/health` (valid token) | `200`, `CONTRACT_A_RETROSPECTIVE`, `active_playback_slots=0` | `PASS` |
| Gateway & Proxy Health | `GET :8081/actuator/health`, `:5173/actuator/health`, `:5173/` | `200 UP`, `200 UP`, `200` | `PASS` |
| Internal Token Fail-Closed | `:8090` / `:8091` missing or swapped token | `401`, `401`, `401`, `401` (`INVALID_INTERNAL_TOKEN`) | `PASS` |
| Flyway Disabled & Startup Recovery | Backend startup log (`backend-out.log`) | `BACKEND_FLYWAY_LOG_LINES=0`; `ApplicationReadyEvent` per-tenant orphan recovery ran cleanly with 0 errors | `PASS` |
| Auth & Lifecycle (`/me`) | `POST /dev-auth/token`, `GET /api/v1/auth/me` (`researcher.f3`) | `200`, `ACTIVE`, `default_research_tenant`, `researcher_analyst` | `PASS` |
| Model Registry | `GET :8081/api/v1/models` & `:5173/api/v1/models` | `200` on both, `COUNT=2`, active `P6B_Hardened6B_DualPath_PlattCal_v1` | `PASS` |
| Researcher Audit Denial | `GET /api/v1/audit-logs` (`researcher.f3`) | `403 Forbidden` | `PASS` |
| Owner Session Isolation | `GET /api/v1/sessions` (`researcher.f3` vs `live_res`) | `researcher.f3` sees `1` (`0be985d6-...`); `live_res` sees `3`; `live_res` `GET .../0be985d6-...` -> `403` | `PASS` |
| Session Quality, Runs, Events & Worker Timeline | `GET .../quality`, `.../runs`, `.../runs/08e5f8b3-.../events`, `.../timeline?startS=0&endS=10` | `quality=200`, `runs=200 (3)`, `events=200 (0)`, `timeline=200 (1275 bytes via :8090)` | `PASS` |
| Simulator End-to-End Flow | `POST .../0be985d6-.../simulator/playbacks` -> `GET` -> `DELETE` | `201 Created` (`STATE=READY`), `200`, `204` (`:8091` volatile slot cleaned) | `PASS` |
| Admin Audit Logs & `D2` Isolation | `system_admin` (`cutover.smoke.admin`): `/audit-logs`, `/sessions` (no `X-Tenant-ID` vs default tenant `X-Tenant-ID`) | `/audit-logs=200 (5)`, `D2` without header `200 []`, with explicit `X-Tenant-ID` `200` (`4` sessions) | `PASS` |
| Reverse Service Shutdown | `5173` → `8081` → `8091` → `8090` | `POST_SHUTDOWN_OPEN_PORTS=0` (`somnisense-advanced-postgres` `:5434` remains healthy) | `PASS` |

---

## 6. Recovery Readiness Confirmation

Had any migration or clinical/RLS verification step failed, application writers were stopped and the clean-database restore procedure using the verified `I:`/`F:` `V11` custom-format backups (`somnisense_advanced_v11_preflight_20261210_151444.dump`) was confirmed ready prior to execution. Restore rollback was not needed and not executed.

---

## 7. Deviations and Observations

1. **Direct Flyway Execution Runner:** Instead of launching the full Spring Boot web context for migration, `V12` was executed directly via `org.flywaydb.core.Flyway` against `127.0.0.1:5434` using `somnisense_migrator` only, ensuring `somnisense_app` was not coupled to migration execution and runtime JPA/HTTP beans booted only after `V12` verification.
2. **Local-Profile Foreign `X-Tenant-ID` Handling (`500` vs `403`, Non-Blocking / Fail-Closed):** When `researcher.f3` (`somnisense-local-dev` JWT) supplied an unjoined `X-Tenant-ID` (`00000000-0000-4000-8000-999999999999`), `IdentityLifecycleService.buildActiveLifecycleDecision` (`line 523`) kept the local JWT authorities on `SecurityContext` while setting `DbExecutionContext` `actorRoles` to empty (`""`). Spring `@PreAuthorize` passed into `SessionService`, where PostgreSQL `V12` RLS blocked `audit_logs_insert` (`SQLState 42501`, `ERROR: new row violates row-level security policy for table "audit_logs"`), rolling back cleanly and returning masked `500 INTERNAL_ERROR` with **zero data exposure** (`BACKEND_ERROR_LINES=1` corresponds solely to this check). Non-local OIDC principals enter `permitWithRolesAndContext` (`line 527`), projecting `[]` authorities and returning `403`. No source modifications were made during cutover per strict scope; harmonizing local-dev authority projection for explicit unjoined `X-Tenant-ID` headers can be tracked as a small follow-up improvement.
3. **Synthetic Local Admin Smoke Row:** Minting a `local` `system_admin` token (`cutover.smoke.admin`) created `1` `somnisense-local-dev` `users` row (`2 -> 3`), `1` `platform_roles` row (`0 -> 1`), and normal append-only `audit_logs` records (`385 -> 414`) while leaving all clinical, patient, session, model, and prediction data unchanged.
4. **Post-Verification Process State:** All four runtime services (`8090`, `8091`, `8081`, `5173`) were cleanly stopped in reverse order after smoke verification (`POST_SHUTDOWN_OPEN_PORTS=0`), leaving PostgreSQL `19` (`somnisense-advanced-postgres` on `127.0.0.1:5434`) healthy at `V12`.

---

## 8. Final Verdict

**Verdict: `PASS`**

- Canonical `somnisense_advanced` (`127.0.0.1:5434`) is migrated cleanly to Flyway `V12` with verified `ENABLE` + `FORCE ROW LEVEL SECURITY` on all **21** protected tables and all **V1–V11** checksums and protected baselines intact.
- Runtime execution enforces `SPRING_FLYWAY_ENABLED=false` and migrator credential exclusion, and end-to-end smoke checks across authentication, governance routes, tenant isolation (`D2`), inference timeline slicing, and simulator playback succeeded cleanly.
- Operational condition carried forward: temporary single-NVMe local backup exception (`DiskNumber 0` for `I:` and `F:`) remains open until off-device physical disaster-recovery storage is provided.
- **Git Status Note:** No Git commits or pushes were performed; awaiting separate project-lead authorization for any Git or follow-up work.
