# SOMNISENSE ADVANCED — M5 Stage 5 Isolated Database Report (Path B)

**Milestone:** M5 Stage 5 — Live Integration Database Preparation (Path B)  
**Date:** 2026-12-11  
**Mode:** Isolated PostgreSQL 19 Provisioning + Migrator-Only Flyway V1–V13 + Verification  
**Final Verdict:** **PASS**

> **Non-Clinical Research Prototype Disclaimer:** SOMNISENSE ADVANCED is strictly a non-clinical research prototype and is not cleared for clinical diagnosis or patient care.

---

## 1. Provisioned Infrastructure & Identity Boundaries

- **Container Name:** `somnisense-stage5-live-postgres`
- **Container Image:** `postgres:19.0-alpine3.23`
- **Container Status:** `healthy`
- **Dedicated Docker Volume:** `somnisense_stage5_live_v13_pgdata` *(newly created; zero reuse or mutation of `somnisense_advanced_pgdata`, `somnisense_keycloak_pgdata`, or `somnisense_postgres_data`)*
- **Loopback Host Binding:** `127.0.0.1:5435->5432/tcp` (`TCP_5435_OPEN=True`)
- **Database Name:** `somnisense_advanced`
- **Role Initialization:** Executed [01_init_roles.sh](../../../infra/postgres/init/01_init_roles.sh) at container bootstrap using transient in-memory credentials matching local `.env` role names (zero secret values logged or written to tracked files):
  - Database & `public` schema owner: `somnisense_migrator`
  - `somnisense_app`: `rolsuper=f`, `rolinherit=f`, `rolcreaterole=f`, `rolcreatedb=f`, `rolcanlogin=t`, `rolbypassrls=f`
  - `somnisense_migrator`: `rolsuper=f`, `rolinherit=f`, `rolcreaterole=f`, `rolcreatedb=f`, `rolcanlogin=t`, `rolbypassrls=f`
  - `somnisense_pg_admin`: `rolsuper=t`, `rolinherit=t`, `rolcreaterole=t`, `rolcreatedb=t`, `rolcanlogin=t`, `rolbypassrls=t` (init/admin verification only)

---

## 2. Flyway Migration Execution (`V1`–`V13`)

Executed directly via `org.flywaydb.core.Flyway.migrate()` against `jdbc:postgresql://127.0.0.1:5435/somnisense_advanced` authenticating strictly as `somnisense_migrator` against unmodified repository migrations (`backend/src/main/resources/db/migration`), without starting Spring Boot or Hibernate:

- **Result:** `FLYWAY_TARGET=13 EXECUTED=13 SUCCESS=true` (total execution `00:00.520s`)
- **History Verification (`public.flyway_schema_history`):** **`13|13`** (`COUNT(*) = 13`, `MAX(installed_rank) = 13`, all 13 rows `success = t`, `installed_by = somnisense_migrator`):
  1. `V1` — initial core schema
  2. `V2` — roles and seed models
  3. `V3` — retention and timeline constraints
  4. `V4` — tighten app role privileges
  5. `V5` — active run unique index
  6. `V6` — register qualified p6b model
  7. `V7` — recording session finalization
  8. `V8` — prediction run quality reference
  9. `V9` — harden prediction run lineage immutability
  10. `V10` — identity tenant lifecycle foundation
  11. `V11` — oidc bff session and authorized client
  12. `V12` — rls context helpers and policies
  13. `V13` — m5 patient consent durable queue and gpu leases

---

## 3. Security, RLS, Privilege & Seed Verification (`127.0.0.1:5435`)

- **Table Ownership, RLS & Policy Coverage (All 23 Protected Tables):**
  Every table in `public` (excluding `flyway_schema_history`) is owned by `somnisense_migrator` and has **both `relrowsecurity = true` and `relforcerowsecurity = true`** with expected `pg_policy` counts:
  - `audit_logs` (`2`), `inference_resource_leases` (`2`), `model_versions` (`1`), `oauth2_authorized_client` (`4`), `oidc_provider_sessions` (`4`), `patient_consent_events` (`4`), `patient_user_links` (`3`), `patients` (`7`), `platform_roles` (`4`), `predicted_event_intervals` (`2`), `prediction_runs` (`5`), `recording_sessions` (`6`), `session_owner_user_map` (`2`), `session_reviewer_assignments` (`4`), `session_tenant_map` (`2`), `signal_quality_assessments` (`2`), `spring_session` (`4`), `spring_session_attributes` (`4`), `stream_assets` (`2`), `tenant_memberships` (`5`), `tenant_patient_links` (`2`), `tenants` (`3`), `users` (`4`).
- **Triggers Verified (`15` non-internal triggers):**
  - `audit_logs`: `trg_audit_logs_immutable`, `trg_audit_logs_no_truncate`
  - `inference_resource_leases`: `trg_inference_resource_leases_monotonicity`
  - `patient_consent_events`: `trg_patient_consent_events_immutable`, `trg_patient_consent_events_invariants`, `trg_patient_consent_events_no_truncate`
  - `patient_user_links`: `trg_patient_user_links_non_synthetic`
  - `patients`: `trg_patients_sync_tenant_link`
  - `predicted_event_intervals`: `trg_predicted_event_intervals_worker_fencing`
  - `prediction_runs`: `trg_prediction_runs_lineage_immutability`, `trg_prediction_runs_worker_fencing`
  - `recording_sessions`: `trg_recording_sessions_immutable_finalized`, `trg_recording_sessions_sync_tenant_map`, `trg_recording_sessions_worker_column_guards`
  - `stream_assets`: `trg_stream_assets_reject_finalized_session`
- **V13 Lease Table & Seed Data Verified:**
  - `public.inference_resource_leases`: columns `(resource_key, owner_id, lease_token, fencing_generation, acquired_at, heartbeat_at, expires_at)`; seeded singleton row `primary_cuda_gpu|0|` present.
  - `public.model_versions`: `P6B_Hardened6B_DualPath_PlattCal_v1|t` (`P6B_Hardened6B_DualPath_PlattCal_PENDING|f`).
  - `public.tenants`: `default_research_tenant|ACTIVE`.
- **Least-Privilege `somnisense_app` Verification (`has_table_privilege`):**
  - `audit_logs`: `SELECT=t, INSERT=t, UPDATE=f, DELETE=f`
  - `inference_resource_leases`: `SELECT=t, INSERT=f, UPDATE=t, DELETE=f`
  - `patient_consent_events`: `SELECT=t, INSERT=t, UPDATE=f, DELETE=f`
  - `patient_user_links`: `SELECT=t, INSERT=t, UPDATE=t, DELETE=f`
  - `prediction_runs`: `SELECT=t, INSERT=t, UPDATE=t, DELETE=f`
  - `session_tenant_map` & `tenant_patient_links`: `SELECT=t, INSERT=f, UPDATE=f, DELETE=f`
- **Application Connectivity & Fail-Closed RLS Check:**
  - Connected as `somnisense_app` to `127.0.0.1:5435` without tenant GUCs (`SELECT current_user, COUNT(*) FROM public.patients;`) -> `somnisense_app|0` (connects cleanly and fails closed).

---

## 4. Canonical Database & Migration Preservation Evidence

- **Canonical PostgreSQL (`127.0.0.1:5434`, `somnisense-advanced-postgres`):** Untouched at **`12|12`** (`V1`–`V12` applied; `V13` absent).
- **Unmodified Migration Files SHA-256:**
  - `V12__rls_context_helpers_and_policies.sql`: `C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0`
  - `V13__m5_patient_consent_durable_queue_and_gpu_leases.sql`: `27B8939EBEB13483553EB55171C9569BF3AAA49CD01BA9E0ECC1EECEEBA28B40`
- **Volumes & Sibling Containers:** Only `somnisense_stage5_live_v13_pgdata` was added; all pre-existing Docker volumes and running containers remained untouched.

---

## 5. Readiness for Stage 5 Live Bring-Up

The isolated V13 database on `127.0.0.1:5435` is ready for live integration tests when launched with:
- `SOMNISENSE_DB_PORT=5435`
- `SPRING_FLYWAY_ENABLED=false`
- `--spring.profiles.active=local`
