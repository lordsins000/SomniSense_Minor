# SOMNISENSE ADVANCED — M3-A Implementation Report
## Identity, Tenant & Account Lifecycle Foundation

**Milestone:** M3-A  
**Status:** IMPLEMENTED, MIGRATED & VERIFIED (`PASS`)  
**Date:** 2026-12-08  
**Architecture Baseline:** `M3_G1_IDENTITY_AND_TENANT_ISOLATION_ARCHITECTURE.md` & `M3_G1_THREAT_MODEL_AND_SECURITY_ACCEPTANCE_MATRIX.md`  
**Boundary Constraints:** No M3-B (OIDC/BFF/PKCE), no M3-C (`ROW LEVEL SECURITY` / `CREATE POLICY` / `set_config`), no edits to `V1`–`V9`, `SOMNISENSE Basic`, frozen M1 bundle (`P6B_Hardened6B_DualPath_PlattCal_v1`), or SQE `v1.0.1`.

---

## 1. Executive Summary

Milestone M3-A delivers the additive PostgreSQL identity, multi-tenant, account-lifecycle, legacy backfill, and governance foundation for `SOMNISENSE ADVANCED` while preserving every V1–V9 contract, finalized session (`V7`), terminal inference lineage (`V9`), audit log (`V1`), and frozen research baseline.

After two remediation cycles and independent security re-review, the M3-A Independent Security Reviewer issued **PASS (0 blockers, 0 warnings)**, the full backend Maven suite passed **30/30** tests against PostgreSQL 19 (`postgres:19.0-alpine3.23`), Flyway `V10` applied cleanly to both an isolated drill restore and the active local `somnisense_advanced` database, and all regression suites passed cleanly.

---

## 2. Database Migration (`V10`) & Immutable Baseline Verification

### 2.1 Pre-M3-A Logical Backup & Isolated Drill Verification
- **Backup File:** `I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_20261208_220836.dump`
- **Backup SHA-256:** `f6df4efe15f386c84f7ee9bac2298ff338be766693f5c73fd651ac1d30d6a4d1`
- **Archive Integrity:** Verified via `pg_restore --list` (`88` TOC entries) and restored into an isolated disposable database (`somnisense_m3a_drill`), where `V10` execution (`INSERT 0 1`, `INSERT 0 2`, `INSERT 0 2`, `INSERT 0 0`, `INSERT 0 4`, `INSERT 0 4`, `INSERT 0 2`), idempotency, and zero `V1`–`V9` mutations were proven before dropping `somnisense_m3a_drill`.

### 2.2 Additive Schema & Legacy Backfill (`V10__identity_tenant_lifecycle_foundation.sql`)
- **Migration SHA-256:** `C9C18318E829FC0E2D9C11290F83BFEB6817BCAD8A326AB70B07C88166A513E8`
- **New Tables:**
  - `tenants` (seeded deterministically with `default_research_tenant`, UUID `00000000-0000-4000-8000-000000000001`, status `ACTIVE`)
  - `users` (`UNIQUE (oidc_issuer, oidc_subject)`, account lifecycle status `PENDING_ACTIVATION | ACTIVE | SUSPENDED`)
  - `platform_roles` (`UNIQUE (user_id, role_name)`, supports `system_admin`)
  - `tenant_memberships` (`UNIQUE (tenant_id, user_id, tenant_role)` enabling multiple roles per user within the same tenant)
  - `tenant_patient_links` (`UNIQUE (patient_id)` enforcing `tenant_id` binding)
  - `patient_user_links` (`UNIQUE (patient_id, user_id)` for portal patient linking)
  - `session_tenant_map` and `session_owner_user_map` (non-mutating additive session mappings)
- **Nullable Write Columns:** Added nullable `tenant_id` to `patients` and `recording_sessions` for **new inserts only**; finalized `V7` and terminal `V9` rows were never updated.
- **Least-Privilege Permissions (`somnisense_app`):** Granted scoped `SELECT`/`INSERT`/`UPDATE`/`DELETE` across the new M3-A tables and applied `REVOKE INSERT, UPDATE ON model_versions`, `REVOKE UPDATE ON stream_assets, signal_quality_assessments`, and `REVOKE UPDATE, DELETE ON predicted_event_intervals`.

### 2.3 Active Local PostgreSQL Verification (`somnisense_advanced` on `:5434`)
Flyway `V10` applied via controlled Spring Boot (`local` profile) startup with `/actuator/health` returning `{"groups":["liveness","readiness"],"status":"UP"}`.

**Flyway Schema History (`V1`–`V9` Checksums Preserved Identically):**
- `1` (`V1__initial_core_schema.sql`): `-1124165246` (`success=true`)
- `2` (`V2__roles_and_seed_models.sql`): `-731442091` (`success=true`)
- `3` (`V3__retention_and_timeline_constraints.sql`): `-1630563801` (`success=true`)
- `4` (`V4__tighten_app_role_privileges.sql`): `720961346` (`success=true`)
- `5` (`V5__active_run_unique_index.sql`): `1247567945` (`success=true`)
- `6` (`V6__register_qualified_p6b_model.sql`): `-1012441674` (`success=true`)
- `7` (`V7__recording_session_finalization.sql`): `-1046713075` (`success=true`)
- `8` (`V8__prediction_run_quality_reference.sql`): `1792989447` (`success=true`)
- `9` (`V9__harden_prediction_run_lineage_immutability.sql`): `1122426373` (`success=true`)
- `10` (`V10__identity_tenant_lifecycle_foundation.sql`): `1562719537` (`success=true`)

**Post-Migration Row Counts:**
- Preserved Core Tables: `patients=2`, `recording_sessions=4`, `session_reviewer_assignments=0`, `stream_assets=5`, `signal_quality_assessments=3`, `model_versions=2`, `prediction_runs=3`, `predicted_event_intervals=0`, `audit_logs=385`.
- M3-A Identity & Backfill Tables: `tenants=1`, `users=2` (`researcher.f3`, `live_res`), `platform_roles=0`, `tenant_memberships=2`, `tenant_patient_links=2`, `patient_user_links=0`, `session_tenant_map=4`, `session_owner_user_map=4`.
- Frozen Runtime Bundle Manifest (`I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\bundle_manifest.json`) SHA-256: `DABA4D9094EF4F597068159BAEE8B4614981835FAAB23262AF65B5CFC92176D5` (unmodified).

---

## 3. Implemented Backend Components

- **Entities & Repositories (`backend/src/main/java/com/somnisense/advanced/{domain,repository}`):**
  - Updated `DomainEnums.java`, `PatientEntity.java`, `RecordingSessionEntity.java`.
  - Added `TenantEntity`, `UserEntity`, `PlatformRoleEntity`, `TenantMembershipEntity`, `TenantPatientLinkEntity`, `PatientUserLinkEntity`, `SessionTenantMapEntity`, `SessionOwnerUserMapEntity` and corresponding Spring Data JPA repositories.
  - Added `@Lock(LockModeType.PESSIMISTIC_WRITE)` `findAllByRoleNameForUpdate` and scalar SQL queries `countActiveUsersWithRole` / `isUserActiveWithRole` to `PlatformRoleRepository.java` to eliminate Hibernate L1-cache staleness during concurrent `system_admin` mutations.
- **Identity, Tenant & Governance Service (`IdentityLifecycleService.java`):**
  - Implements `evaluateRequestLifecycle` (strictly fail-closed for `PENDING_ACTIVATION` / `SUSPENDED` / blank `INVALID_SUBJECT`; permits only `/api/v1/auth/me`, `/api/v1/account/me`, and `POST /api/v1/auth/logout` where appropriate).
  - Enforces `ensureLocalDevUserProvisioned` strictly under `local` (and `!prod`) when `local-dev-auth-enabled=true`; preserves explicit pre-existing `PENDING_ACTIVATION` or `SUSPENDED` accounts upon local token re-minting (`LocalDevAuthController.java`).
  - Validates tenant status (`ACTIVE`) and `ACTIVE researcher_analyst` membership in `resolveActiveTenantForSessionWrite` for both explicit `X-Tenant-ID` headers and omitted (`default_research_tenant`) writes (`SessionController.java` / `SessionService.java`).
  - Enforces issuer-scoped active `clinician_reviewer` membership in the session tenant inside `requireEligibleReviewerInTenant`, trimming and persisting canonical `oidcSubject` on assignment (`SessionService.java`).
  - Protects administrative operations via `requireActiveAdminActor` (verifying DB account `ACTIVE` status + DB `system_admin` role even if an unexpired JWT claims `system_admin`), blocks self-promotion/self-role-grant/self-role-revoke/self-suspension, blocks synthetic simulator (`ADV_SIM_*` / `SYNTHETIC_SIM`) patient portal links, requires `ACTIVE patient` tenant membership for `linkPatientPortalUser`, serializes last-admin protection (`lockSystemAdminsAndVerifyActor`), and emits independent `DENY` audit events via `denyGovernance`.
- **Security Filter & Controllers (`AccountLifecycleFilter.java`, `SecurityConfig.java`, `GovernanceAdminController.java`, `RegistryAndAuditController.java`):**
  - Inserted `AccountLifecycleFilter` (non-`@Bean` `OncePerRequestFilter`) after `BearerTokenAuthenticationFilter` in `SecurityConfig`.
  - Added governance endpoints under `/api/v1/auth/me` and `/api/v1/admin/{users,tenants,patients}` in `GovernanceAdminController` (including `/api/v1/admin/users/{userId}/memberships`).
  - Guarded `/api/v1/audit-logs` with `identityLifecycleService.requireActiveAdminActor(auth)` in `RegistryAndAuditController`.
- **API DTOs (`ApiDtos.java`):**
  - Added governance request/response DTOs and exposed optional `tenantId` on session responses.

---

## 4. Independent Security Review & Scope Verification

- **Reviewer:** `M3-A Independent Security Reviewer`
- **Review Progression:**
  1. Initial audit identified 2 blockers (`default_research_tenant` write-membership bypass when `X-Tenant-ID` omitted; stale JWT admin access without DB role check on admin/audit endpoints), 2 warnings (`LOCAL_DEV_ISSUER` reviewer fallback + TOCTOU/DENY audit gaps), and 4 notes.
  2. Remediation pass resolved both blockers, Warning 1, `DENY` audit symmetry, and Notes 1–4, while identifying 1 remaining Hibernate L1-cache staleness warning on concurrent last-admin transitions.
  3. Final remediation introduced `PlatformRoleRepository.isUserActiveWithRole`, `lockSystemAdminsAndVerifyActor`, scalar `countActiveUsersWithRole`, and `concurrentMutualAdminSuspensionNeverLeavesZeroActiveAdmins` -> **Verdict: `PASS` (0 blockers, 0 warnings)**.
- **Scope Boundary Confirmation:**
  - PostgreSQL catalog confirms `pg_policies=0` and `rls_enabled=0` across `public` schema.
  - Static check over `backend/src/main` confirms zero `OidcIdTokenDecoderFactory`, `ROW LEVEL SECURITY`, `CREATE POLICY`, or `set_config(` references.

---

## 5. Verification Summary

| Suite / Check | Scope | Result |
|---|---|---|
| Backend Maven (`backend\.\mvnw.cmd test`) | PostgreSQL 19 Testcontainers integration + security suites (`M1A`, `M1B`, `M3A`, `SecurityConfigFailClosed`) | **30 run, 0 failed, 0 errors, 0 skipped** |
| Root Python (`pytest tests`) | Core ML, causal alignment, calibration, fusion & simulator units | **207 passed** |
| Inference Service (`inference_service\.venv` `pytest inference_service\tests`) | FastAPI inference, audio safety, stress matrix & bundle checks | **19 passed** |
| Simulator Service (`simulator_service\.venv` `pytest simulator_service\tests`) | FastAPI simulator API checks | **5 passed** |
| Frontend (`npm run typecheck`, `lint`, `test`, `build`) | TypeScript, ESLint, Vitest + production Vite bundle | **83/83 passed (16 files)** |
| Local DB Flyway Migration & Health Probe | Active local PostgreSQL (`:5434`) `V1`–`V10` + Spring Boot `/actuator/health` | **UP**, `V1`–`V9` checksums unchanged, `V10` applied |

---

## 6. Readiness for M3-B

M3-A is complete and ready for separate **M3-B** authorization (real OIDC provider integration, Spring Security OAuth2 BFF with PKCE + session cookie + CSRF, `OidcIdTokenDecoderFactory` multi-tenant issuer verification, and non-`local` `dev-auth` hard-disablement).
