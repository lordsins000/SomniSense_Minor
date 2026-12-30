# SOMNISENSE ADVANCED — M3-C-I1 Backup & Restore Readiness Report

- **Milestone:** `M3-C — PostgreSQL 19 RLS` (**Stage I1: Backup & Restore Readiness ONLY**)
- **Date:** `2026-12-09`
- **Status:** **`PASS`** *(Verified Ready for `M3-C-I2` — Independent Read-Only Review: **`PASS`**)*
- **Stage Boundary Confirmation:** **I1 ONLY.** No `V12` migration was created or executed, RLS was **not** enabled, and zero application source code, runtime configuration, Docker/Keycloak, M1/M2/M3-A/M3-B, `SOMNISENSE Basic`, or `F:` drive files were touched.

---

## 1. Pre-M3-C Environment, Container & Baseline Verification

### 1.1 PostgreSQL Container & Database Identity
- **Target Container:** `somnisense-advanced-postgres` (`postgres:19.0-alpine3.23`, `Up 2 hours (healthy)`, bound `127.0.0.1:5434->5432/tcp`).
- **Engine & Active Database:** `PostgreSQL 19.0 on x86_64-pc-linux-musl, compiled by gcc (Alpine 15.2.0) 15.2.0, 64-bit` — active database `somnisense_advanced` (`DBS` initially `postgres,somnisense_advanced`). *(Unrelated `somnisense-postgres-1` (`SOMNISENSE Basic`) was untouched.)*
- **Offline Privileged Backup / Restore Identity:** `somnisense_pg_admin` (`rolsuper=true`, used exclusively via container Unix socket; zero credentials printed or persisted). `somnisense_app` and `somnisense_migrator` retain `rolsuper=false, rolbypassrls=false`.

### 1.2 Frozen M1 Runtime Bundle Integrity (`I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1`)
- `bundle_manifest.json`: SHA-256 `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5` (**UNCHANGED**)
- `artifacts\p4b02\frozen_model_manifest.json`: SHA-256 `9c6988182093e729c3ad254c5d9199ebf5b5b71e47f30fa10ae1bb2a59c2b3c1` (**UNCHANGED**)
- `artifacts\p4b02\model_weights.pt`: SHA-256 `3e3dbad9c78b9a88b8624a7f2f7c6f944d722158ed6609b399d8ee46a3245688` (**UNCHANGED**)

---

## 2. Fresh Pre-M3-C Backup & Integrity Verification

- **Backup File:** `I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_pre_m3c_20261209_214503.dump` (`pg_dump -U somnisense_pg_admin -d somnisense_advanced -Fc`, `96,832` bytes).
- **Backup SHA-256:** `97704442ddfc6782262e42ab125a8ac0d0aee34f816bed826c9e2a576d7ae285`
- **`pg_restore --list` Verification:** Exited `0` with `168` TOC items (`183` total lines).
- **Pre-Existing Backups Preserved:** All 4 earlier backups (`somnisense_advanced_20261208_220836.dump`, `somnisense_advanced_pre_m1_f2_20261208_073227.dump`, `somnisense_advanced_pre_m1_f7_20261208_133305.dump`, `somnisense_advanced_pre_m3b_20261209_181405.dump`) remain untouched.

---

## 3. Isolated Drill Database Restore & Verification (`somnisense_m3c_i1_drill_20261209_214503`)

Restored from `somnisense_advanced_pre_m3c_20261209_214503.dump` into uniquely named isolated DB `somnisense_m3c_i1_drill_20261209_214503` (`OWNER somnisense_migrator`) via `pg_restore -U somnisense_pg_admin -d somnisense_m3c_i1_drill_20261209_214503 --exit-on-error` (exited `0`).

### 3.1 Flyway `V1`–`V11` Checksum Comparison

| Rank / Version | Script | Live Pre-Backup | Drill DB | Live Post-Restore |
|---|---|---:|---:|---:|
| `1` / `1` | `V1__initial_core_schema.sql` | `-1124165246` (`true`) | `-1124165246` (`true`) | `-1124165246` (`true`) |
| `2` / `2` | `V2__roles_and_seed_models.sql` | `-731442091` (`true`) | `-731442091` (`true`) | `-731442091` (`true`) |
| `3` / `3` | `V3__retention_and_timeline_constraints.sql` | `-1630563801` (`true`) | `-1630563801` (`true`) | `-1630563801` (`true`) |
| `4` / `4` | `V4__tighten_app_role_privileges.sql` | `720961346` (`true`) | `720961346` (`true`) | `720961346` (`true`) |
| `5` / `5` | `V5__active_run_unique_index.sql` | `1247567945` (`true`) | `1247567945` (`true`) | `1247567945` (`true`) |
| `6` / `6` | `V6__register_qualified_p6b_model.sql` | `-1012441674` (`true`) | `-1012441674` (`true`) | `-1012441674` (`true`) |
| `7` / `7` | `V7__recording_session_finalization.sql` | `-1046713075` (`true`) | `-1046713075` (`true`) | `-1046713075` (`true`) |
| `8` / `8` | `V8__prediction_run_quality_reference.sql` | `1792989447` (`true`) | `1792989447` (`true`) | `1792989447` (`true`) |
| `9` / `9` | `V9__harden_prediction_run_lineage_immutability.sql` | `1122426373` (`true`) | `1122426373` (`true`) | `1122426373` (`true`) |
| `10` / `10` | `V10__identity_tenant_lifecycle_foundation.sql` | `1562719537` (`true`) | `1562719537` (`true`) | `1562719537` (`true`) |
| `11` / `11` | `V11__oidc_bff_session_and_authorized_client.sql` | `-1873138272` (`true`) | `-1873138272` (`true`) | `-1873138272` (`true`) |

### 3.2 Exact Table Ownership, RLS State & Row Counts (`22` Tables in `public`)
- **Table Ownership & RLS in Drill DB:** All `22` tables (`21` application/identity/session tables + `flyway_schema_history`) restored with `tableowner = somnisense_migrator`, `rowsecurity = false`, and `43` table-grant entries (`somnisense_app`, `somnisense_migrator`).
- **Exact Row Counts (Pre-Backup = Drill DB = Post-Restore):**
  - `tenants = 1`, `users = 2`, `platform_roles = 0`, `tenant_memberships = 2`
  - `patients = 2`, `tenant_patient_links = 2`, `patient_user_links = 0`
  - `recording_sessions = 4`, `session_tenant_map = 4`, `session_owner_user_map = 4`, `session_reviewer_assignments = 0`
  - `stream_assets = 5`, `signal_quality_assessments = 3`, `model_versions = 2`, `prediction_runs = 3`, `predicted_event_intervals = 0`
  - `audit_logs = 385`, `flyway_schema_history = 11`
  - `spring_session = 0`, `spring_session_attributes = 0`, `oauth2_authorized_client = 0`, `oidc_provider_sessions = 0`

### 3.3 Identity, Tenant, Patient & Finalized Session Parity (Live vs. Drill DB)
- `tenants`: `00000000-0000-4000-8000-000000000001 | default_research_tenant | ACTIVE`
- `users`: `7082c8e6-3bfb-4076-8af9-34ae8d774ebb` (`somnisense-local-dev | live_res | ACTIVE`), `842fafcc-d6f7-4e9d-9e3d-025cb3a00b20` (`somnisense-local-dev | researcher.f3 | ACTIVE`)
- `tenant_memberships`: Both users `researcher_analyst | ACTIVE` on `00000000-0000-4000-8000-000000000001`
- `patients`: `ADV_SIM_9001` (`f461beaa-8949-4318-8a2d-39004162910b`, `SYNTHETIC_SIM`), `ADV_SIM_9101` (`0655057c-48ae-4049-8564-e6168b1d3a87`, `SYNTHETIC_SIM`)
- `recording_sessions`: `0be985d6-3b9f-42d8-85af-8a509cb8aac7` (`researcher.f3 | READY | finalized_at=2026-12-08 02:19:36.127985+00`), plus `6e058521-...`, `85f4f56f-...`, `b5b711fe-...` (`live_res | STREAM_VALIDATED | NULL`)

---

## 4. Cleanup & Original Database Preservation

- Dropped **only** the temporary drill database `somnisense_m3c_i1_drill_20261209_214503` and deleted temporary `/tmp/somnisense_advanced_pre_m3c_20261209_214503.dump` inside `somnisense-advanced-postgres`.
- Verified active databases afterward: `postgres,somnisense_advanced`.
- Confirmed `somnisense_advanced` pre- vs. post-checks (`LIVE_PRE_COUNTS == LIVE_POST_COUNTS` and `V1`–`V11` checksums identical).

---

## 5. Independent Read-Only Review & Readiness Verdict

- **Independent Reviewer Verdict (`5c82c822-75e0-4d50-a3e4-430f8d71a4fb`):** **`PASS`** (strictly read-only repository and report consistency audit: zero `V12` migration present, `V1`–`V11` immutable, zero post-`M3-B` edits to application code, runtime configuration, `docker-compose.yml`, `infra/`, or M1/M2 assets, zero secret exposure, zero Git commits or pushes).
- **Stage `M3-C-I1` Acceptance Verdict:** **`PASS`** — Pre-M3-C custom-format backup verified (`97704442ddfc6782262e42ab125a8ac0d0aee34f816bed826c9e2a576d7ae285`, `168` TOC items), isolated drill database restored cleanly with 100% parity across all `22` tables (`somnisense_migrator` ownership, `V1`–`V11` checksums, row counts, and identity/tenant records), drill database dropped, and live `somnisense_advanced` preserved untouched. **Ready for `M3-C-I2` upon Stage I2 authorization.** *(Stopping after I1; `V12`, RLS, and code changes have NOT begun.)*
