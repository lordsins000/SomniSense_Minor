# SOMNISENSE ADVANCED — P7 Defect Remediation & Test-Suite Alignment Report

**Date:** 2026-12-25  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch:** `phase1/p1-foundation-remediation`  
**Base HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792`  
**Prior Reports (Preserved Untouched):**
- [`P7_FULL_SYSTEM_VERIFICATION_AND_RELEASE_1_ACCEPTANCE_REPORT.md`](P7_FULL_SYSTEM_VERIFICATION_AND_RELEASE_1_ACCEPTANCE_REPORT.md)
- [`P7_RELEASE_1_BLOCKER_CLOSURE_REPORT.md`](P7_RELEASE_1_BLOCKER_CLOSURE_REPORT.md)
- [`P7_EXTERNAL_DEPENDENCY_ACCEPTANCE_REPORT.md`](P7_EXTERNAL_DEPENDENCY_ACCEPTANCE_REPORT.md)

**Final Release 1 Acceptance Verdict: `NOT ACCEPTED / BLOCKED`**  
*(Non-AI, database, security, Testcontainers [22/22], and live Keycloak 26.8.2 OIDC BFF [17/17] gates **PASS**; Release 1 remains strictly **`BLOCKED`** solely because the authoritative 28-artifact P6B runtime bundle is absent from `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/`.)*

---

## 1. Executive Summary

| Track | Status | Exact Verified Result |
|---|---|---|
| **Defect #1** (`GET /api/v1/admin/assignments`) | **CLOSED** | Removed unused `JOIN FETCH s.patient p` from `SessionReviewerAssignmentRepository.java:14`; verified in `M4AdminGovernanceIntegrationTest` (`2/2`) **and** live Keycloak OIDC BFF E2E (`count=1`). |
| **Defect #2** (HikariCP pool-size-1 deadlock) | **CLOSED** | Separated `inWriteTx(...)` commit boundary from post-commit session revocation across all 5 revocation paths in `IdentityLifecycleService.java` + switched fallback sync to `afterCompletion(STATUS_COMMITTED)`; verified in `M5PatientPortalPoolSizeOneIntegrationTest` (`2/2`). |
| **25 Backend Offline Unit Suites + JAR** | **PASS** | **`161/161` tests passed** (`0` fail, `0` err, `0` skip) + repackaged Spring Boot JAR (`20.657s`). |
| **22 Non-P6B Docker/Testcontainers Suites** | **PASS** | **`91/91` tests passed** (`0` fail, `0` err, `0` skip) across all 22 applicable PostgreSQL 19 Testcontainers suites. |
| **2 P6B `@Tag("real-runtime")` Suites** | **BLOCKED** | `M1C4EndToEndWorkflowIntegrationTest` and `M1C5HardeningIntegrationTest` remain blocked pending the authoritative 28-file P6B bundle (no substitute weights created). |
| **Live Keycloak 26.8.2 OIDC BFF E2E** | **PASS** | **`17/17` checks passed** (`0` failed, `PLAYWRIGHT_OIDC_EXIT=0`) on isolated PG19 `V1`–`V25` (`NOBYPASSRLS`) + Spring Boot BFF (`local-dev-auth-enabled=false`) + Vite `bff-oidc` + Playwright Chromium. |
| **Migrations (`V1`–`V25`) & RLS** | **PASS (Untouched)** | Zero migrations added or modified (`V1`–`V14` diff `0`, `V1`–`V25` count `25`). Clean sequential apply verified on disposable PG19 (`29/29` `ENABLE+FORCE RLS`, `103` policies). |
| **Independent Reviews** | **PASS WITH CONDITIONS / APPROVE WITH NOTES** | Security Auditor: **`PASS WITH CONDITIONS`** (`0` Critical/High/Medium, `2` Low). Independent Code Reviewer: **`APPROVE WITH NOTES`** (`0` Blockers, `2` Warnings, hygiene notes). |

---

## 2. Production Defect Remediations (Zero Schema Migrations)

### Defect #1 — `GET /api/v1/admin/assignments` Returned `0` Rows for `system_admin`

- **Root Cause:** `backend/src/main/java/com/somnisense/advanced/repository/SessionReviewerAssignmentRepository.java:14` inner-joined `s.patient p` (`JOIN FETCH s.patient p`). `V16__p13_closeout_least_privilege_rls.sql` intentionally removed `ROLE_system_admin` from `patients_select`, causing PostgreSQL RLS to silently filter out every assignment row—even though `SessionService.listReviewerAssignmentsForAdmin` (`SessionService.java:292`) passes `null` for `patientPseudonym` and never touches `s.patient`.
- **Implemented Fix:** Removed `JOIN FETCH s.patient p` from `findAllWithSessionOrderByAssignedAtDesc()`:
  ```java
  @Query("SELECT a FROM SessionReviewerAssignmentEntity a JOIN FETCH a.session s ORDER BY a.assignedAt DESC")
  List<SessionReviewerAssignmentEntity> findAllWithSessionOrderByAssignedAtDesc();
  ```
- **Security Impact:** Zero RLS weakening; `system_admin` still has zero SELECT access on `public.patients` and receives `patientPseudonym = null`.
- **Verification:** `M4AdminGovernanceIntegrationTest` (`2/2` passed) and live Keycloak 26.8.2 OIDC BFF E2E (`[PASS] Admin: GET /api/v1/admin/assignments — count=1`).

### Defect #2 — HikariCP Pool-Size-1 Self-Deadlock in `revokeTenantMembership`

- **Root Cause:** `IdentityLifecycleService.revokeTenantMembership` (and the sibling revocation methods) ran inside `@Transactional` / `inWriteTx(...)` and called `revokeActiveSessionsAfterCommit(targetUser)`, which registered a `TransactionSynchronization.afterCommit()` callback. Because Spring invokes `afterCommit()` **before** `cleanupAfterCompletion()` returns the JDBC connection to HikariCP, starting `SessionRevocationService.revokeAllSessionsForUser` (`PROPAGATION_REQUIRES_NEW`) held 1 connection while waiting for a 2nd (`HTTP 500 CannotCreateTransactionException`, `5000ms` timeout under pool size 1).
- **Implemented Fix (`backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java`):**
  1. Removed `@Transactional` from `updateAccountStatus`, `updateTenantMembershipStatusDto`, `updateTenantMembershipStatus`, `revokeTenantMembership`, `revokePlatformRole`, and `revokePlatformRoleDto`.
  2. Followed the existing non-overlapping pattern from `revokeUserSessionsForAdmin`: executed DB writes, eager `oidcIssuer`/`oidcSubject` proxy initialization (`open-in-view: false`), and `ALLOW` audit logging inside `inWriteTx(...)`, returning the initialized target `UserEntity` so the JDBC connection is committed and released **before** invoking `revokeActiveSessionsAfterCommit(targetUser)`.
  3. Updated `revokePatientPortalUser` so revocation runs **outside** both `inWriteTx(...)` and `DbContextHolder.runWithContext(...ROLE_patient_link_resolver...)`.
  4. Changed the fallback synchronization (used only if an external caller ever wraps these methods inside an outer transaction) from `afterCommit()` to `afterCompletion(int status)` gated strictly on `status == TransactionSynchronization.STATUS_COMMITTED`, preventing both pool-size-1 deadlock and revocation on rollback.
  5. Preserved propagation of revocation exceptions on the primary non-transactional path (never silently reported as success).
- **Verification:** `M5PatientPortalPoolSizeOneIntegrationTest` (`2/2` passed), `M5PatientPortalAdversarialIntegrationTest` (`3/3` passed), and live Keycloak OIDC BFF E2E (`revokedSessions=1`, doctor next `/api/v1/auth/me=401`).

---

## 3. Alignment of the 48 Outdated Testcontainers Discrepancies

No production RLS policies, grants, or fail-closed guards were weakened.

| Category | Suites Modified | Change Summary & Rationale |
|---|---|---|
| **A. `V15` `patients_insert` RLS (33 errors)** | `M5Stage3BDurableQueueIntegrationTest`, `M5Stage3CGpuLeaseIntegrationTest`, `P2QcStage2QualificationTest`, `P2QdRecoveryAndFencingIntegrationTest`, `P2V14DurableRetrySchedulingIntegrationTest`, `P1ContractRemediationIntegrationTest` | Split fixture contexts to match least privilege: `ROLE_system_admin` strictly for `INSERT INTO public.tenants`, and `ROLE_researcher_analyst` (with matching `owner_subject`) for `patients`, `recording_sessions`, `stream_assets`, and `prediction_runs`. `patients_insert` RLS untouched. |
| **B. P3.5 runtime fail-closed `503` (6 failures)** | `M1B2InferenceIntegrationTest`, `M3CRlsSpringIntegrationTest`, `P0New9TenantDrainCoalescingIntegrationTest`, `P1ContractRemediationIntegrationTest`, `P2QeConsolidatedIntegrationFailureTest` | Added explicitly documented, test-scoped `@MockitoBean ModelRuntimeReadinessService` returning `READY` **strictly** for mock-server queue-orchestration, BOLA, coalescing, and recovery tests. Production `ModelRuntimeReadinessService` remains 100% fail-closed (`MODEL_RUNTIME_NOT_PROVISIONED`). Zero fake bundles or real-inference claims. |
| **C. P6 `H-3` legacy patient summary (5 failures)** | `M5PatientPortalBackendIntegrationTest`, `M5PatientPortalPoolSizeOneIntegrationTest`, `M5PatientPortalAdversarialIntegrationTest` | Updated obsolete `/api/v1/patient/summary*` assertions to verify `403 LEGACY_PATIENT_SUMMARY_DISABLED` and independent `PATIENT_SUMMARY_READ` `DENY` audit entries while keeping `somnisense.portal.legacy-ai-summary-enabled=false`. In `M5PatientPortalAdversarialIntegrationTest:231`, added `ROLE_patient_link_resolver` solely to reach and verify the `V13` synthetic-patient DB trigger (`DataIntegrityViolationException`). |
| **D. P6B `@Tag("real-runtime")` (2 errors)** | `M1C4EndToEndWorkflowIntegrationTest` *(carried-over 6-line P1.3 `F-015a` diff untouched in this pass)*, `M1C5HardeningIntegrationTest` *(clean)* | Preserved as **`BLOCKED`** pending delivery of the authoritative 28-file P6B bundle. No substitute weights or fake artifacts created. |
| **E. `V16` `tenant_patient_links` visibility (1 failure) + follow-on assertions** | `M3AIdentityTenantLifecycleIntegrationTest`, `M4AdminGovernanceIntegrationTest` | In `M3A`: verified `system_admin` receives `Optional.empty()` on `tenant_patient_links` while `researcher_analyst` reads it, and aligned pseudonym uniqueness check with `V15` tenant scoping (Tenant B `201`, duplicate in default tenant `409`). In `M4`: verified `admin` receives `403` on `DELETE /assignments` while owning `researcher_analyst` revokes cleanly (`204`). |
| **F. Historical `V14` migration boundary (1 failure)** | `P2V14MigrationAndUpgradeTest` | Pinned Flyway `.target("14")` on both the fresh `V1`–`V14` check and the `V13 → V14` upgrade step to preserve the historical `V14` migration boundary test without blindly replacing `14` with `25`. Full `V1`–`V25` path verified independently in PG19 and all Spring Boot Testcontainers suites. |

---

## 4. Complete Verification Results

### 4.1 All 24 Docker/Testcontainers Suites (`22/22` Applicable Passed, `2/2` P6B Blocked)

| Test Suite | Tests | Passed | Failed | Errors | Skipped | Time | Status |
|---|---:|---:|---:|---:|---:|---:|---|
| `M1AApplicationIntegrationTest` | 4 | 4 | 0 | 0 | 0 | 27.467s | **PASS** |
| `M1B2InferenceIntegrationTest` | 2 | 2 | 0 | 0 | 0 | 19.260s | **PASS** *(isolated readiness test double)* |
| `M1C3SimulatorIntegrationTest` | 3 | 3 | 0 | 0 | 0 | 21.353s | **PASS** |
| `M1C4EndToEndWorkflowIntegrationTest` | 1 | 0 | 0 | 0 | 0 | — | **BLOCKED** (`@Tag("real-runtime")`, P6B bundle absent) |
| `M1C5HardeningIntegrationTest` | 1 | 0 | 0 | 0 | 0 | — | **BLOCKED** (`@Tag("real-runtime")`, P6B bundle absent) |
| `M3AIdentityTenantLifecycleIntegrationTest` | 6 | 6 | 0 | 0 | 0 | 12.170s | **PASS** |
| `M3BOidcBffSecurityIntegrationTest` | 6 | 6 | 0 | 0 | 0 | 4.594s | **PASS** |
| `M3CPoolSizeOneRlsIntegrationTest` | 1 | 1 | 0 | 0 | 0 | 3.367s | **PASS** |
| `M3CRlsSpringIntegrationTest` | 3 | 3 | 0 | 0 | 0 | 4.836s | **PASS** *(isolated readiness test double)* |
| `M3CV12RlsDatabaseMigrationTest` | 6 | 6 | 0 | 0 | 0 | 2.327s | **PASS** |
| `M4AdminGovernanceIntegrationTest` | 2 | 2 | 0 | 0 | 0 | 4.890s | **PASS** *(Defect #1 verified fixed)* |
| `M5PatientPortalAdversarialIntegrationTest` | 3 | 3 | 0 | 0 | 0 | 13.176s | **PASS** |
| `M5PatientPortalBackendIntegrationTest` | 1 | 1 | 0 | 0 | 0 | 5.127s | **PASS** |
| `M5PatientPortalPoolSizeOneIntegrationTest` | 2 | 2 | 0 | 0 | 0 | 11.991s | **PASS** *(Defect #2 verified fixed)* |
| `M5Stage3BDurableQueueIntegrationTest` | 3 | 3 | 0 | 0 | 0 | 5.962s | **PASS** |
| `M5Stage3CGpuLeaseIntegrationTest` | 6 | 6 | 0 | 0 | 0 | 6.374s | **PASS** |
| `M5V13DatabaseMigrationTest` | 3 | 3 | 0 | 0 | 0 | 3.127s | **PASS** |
| `P0New9TenantDrainCoalescingIntegrationTest` | 4 | 4 | 0 | 0 | 0 | 13.214s | **PASS** *(isolated readiness test double)* |
| `P1ContractRemediationIntegrationTest` | 4 | 4 | 0 | 0 | 0 | 5.409s | **PASS** *(isolated readiness test double)* |
| `P2QcStage2QualificationTest` | 10 | 10 | 0 | 0 | 0 | 4.795s | **PASS** |
| `P2QdRecoveryAndFencingIntegrationTest` | 9 | 9 | 0 | 0 | 0 | 15.292s | **PASS** |
| `P2QeConsolidatedIntegrationFailureTest` | 5 | 5 | 0 | 0 | 0 | 14.024s | **PASS** *(isolated readiness test double)* |
| `P2V14DurableRetrySchedulingIntegrationTest` | 6 | 6 | 0 | 0 | 0 | 6.270s | **PASS** |
| `P2V14MigrationAndUpgradeTest` | 2 | 2 | 0 | 0 | 0 | 2.784s | **PASS** *(historical `V1`–`V14` boundary)* |
| **APPLICABLE TOTAL (22 suites)** | **91** | **91** | **0** | **0** | **0** | — | **`100%` PASS** |

### 4.2 Backend Offline Unit Suites & Packaging
- **25/25 suites, `161/161` tests PASSED** (`0` fail, `0` err, `0` skip, `20.657s`) with JDK 25 + Mockito javaagent.
- Repackaged Spring Boot JAR built cleanly (`backend/target/somnisense-advanced-backend-0.1.0-SNAPSHOT.jar`).

### 4.3 Live Keycloak 26.8.2 OIDC BFF Playwright Chromium E2E (`17/17 PASSED`)

Executed on isolated PG19 `V1`–`V25` (`NOBYPASSRLS`), offline `bootstrap_first_system_admin.sql`, real Keycloak 26.8.2 (`:8180`), repackaged Spring Boot BFF (`:8081`, `--somnisense.security.local-dev-auth-enabled=false`), Vite (`:5173`, `VITE_AUTH_MODE=bff-oidc`), and cached Playwright Chromium:

- `OIDC_BFF_SUMMARY: PASSED=17 FAILED=0 TOTAL=17` (`PLAYWRIGHT_OIDC_EXIT=0`).
- **Defect #1 verified live:** `[PASS] Admin: GET /api/v1/admin/assignments — count=1`.
- **Verified full lifecycle:** PKCE `S256`, `HttpOnly` + `SameSite=Lax` cookie, `PENDING_ACTIVATION` zero-privilege login, logout & cookie replay `401`, CSRF `403`, cross-tenant `403`, admin clinical queue `403`, patient link/consent/SpO2 upload/review/approve/release (`V25` 3-arg fn), staff approve `403`, patient PDF (`%PDF-`, `2784` bytes), legacy summary `403 LEGACY_PATIENT_SUMMARY_DISABLED`, and admin session revocation (`revokedSessions=1`, doctor next request `401`).
- **Operational notes preserved:** `/login/staff` SSO button selector timed out within 8s (login fell back to `/oauth2/authorization/keycloak`); `bootstrap-oidc-test.ps1` still requires unused placeholder env vars for unstarted `services.postgres` Compose interpolation.
- **Clean teardown:** `KC_SYNTHETIC_USERS_CLEANED=5`, Keycloak containers stopped with volumes preserved, temporary PG19/storage/logs deleted.

### 4.4 Frontend & Python Regressions
- Zero frontend or Python source files were modified in this pass; prior P7 baselines remain current (`typecheck` `0`, `lint` `0` errors/`0` warnings, Vitest `21/21` [`114/114`], Vite build `0`; `inference_service` pytest `33` passed, `1` Starlette warning, `Python 3.12.16`, `torch 2.11.0+cu128`).

---

## 5. Independent Review Verdicts & Carry-Forward Notes

- **Security Auditor (`security-auditor`):** **`PASS WITH CONDITIONS`** — **`0` Critical, `0` High, `0` Medium**.
  - `[LOW]` On the fallback `afterCompletion(STATUS_COMMITTED)` path (unused by current non-transactional callers), Spring logs rather than rethrows exceptions; keep callers non-transactional or add durable retry/alerting if a future `@Transactional` caller is added.
  - `[LOW]` `M5PatientPortalAdversarialIntegrationTest` replaced opt-in projection-checkpoint race tests with `LEGACY_PATIENT_SUMMARY_DISABLED` checks under the P6 `H-3` default; restore those tests under an explicit opt-in property override if the legacy flag is ever enabled.
- **Independent Code Reviewer (`independent-code-reviewer`):** **`APPROVE WITH NOTES`** — **`0` Blockers**.
  - `[WARNING]` Pre-existing: `denyGovernance(...)` (`REQUIRES_NEW` audit write) is still called inside `inWriteTx` on DENY paths (`LAST_ADMIN_LOCKOUT_PREVENTED`, `SELF_SUSPENSION_FORBIDDEN`, `SELF_ROLE_REVOKE_FORBIDDEN`, `ADMIN_ROLE_REQUIRED`). Recommend deferring via `DeferredDenyAuditException` in a future hardening pass so DENY paths are also pool-size-1 safe.
  - `[WARNING]` Post-commit revocation failure handling differs between active-sync (logged/swallowed by Spring) and non-tx (throws HTTP 500 after DB commit); recommend structured error logging + best-effort failure audit in a future pass.
  - `[NOTE]` Hygiene follow-ups: unused `tenant` proxy init on direct entity-returning `updateTenantMembershipStatus`, stale comments in `M5PatientPortalBackendIntegrationTest:163` and `M5PatientPortalPoolSizeOneIntegrationTest:145`, direct `GET /api/v1/patient/consent` check for `patientA2` non-inheritance, dead `@MockitoSpyBean`/imports in `M5PatientPortalAdversarialIntegrationTest`, and `M1C4EndToEndWorkflowIntegrationTest.java:630-635`'s carried-over 6-line P1.3 `F-015a` diff (untouched in this pass).

---

## 6. Files Modified in This Pass (18 Source/Test Files + 2 Docs)

Production (`2` files):
- `backend/src/main/java/com/somnisense/advanced/repository/SessionReviewerAssignmentRepository.java`
- `backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java`

Tests (`16` files):
- `M1B2InferenceIntegrationTest.java`, `M3AIdentityTenantLifecycleIntegrationTest.java`, `M3CRlsSpringIntegrationTest.java`, `M4AdminGovernanceIntegrationTest.java`, `M5PatientPortalAdversarialIntegrationTest.java`, `M5PatientPortalBackendIntegrationTest.java`, `M5PatientPortalPoolSizeOneIntegrationTest.java`, `M5Stage3BDurableQueueIntegrationTest.java`, `M5Stage3CGpuLeaseIntegrationTest.java`, `P0New9TenantDrainCoalescingIntegrationTest.java`, `P1ContractRemediationIntegrationTest.java`, `P2QcStage2QualificationTest.java`, `P2QdRecoveryAndFencingIntegrationTest.java`, `P2QeConsolidatedIntegrationFailureTest.java`, `P2V14DurableRetrySchedulingIntegrationTest.java`, `P2V14MigrationAndUpgradeTest.java`

Documentation (`2` files):
- `docs/engineering/verification/P7_DEFECT_REMEDIATION_AND_TEST_ALIGNMENT_REPORT.md` *(new)*
- `docs/README.md` *(index updated)*

---

## 7. Final Release 1 Acceptance Assessment & Git Integrity

- **Non-AI Application, Security, DB (`V1`–`V25`), Testcontainers (`22/22`), & Keycloak 26.8.2 OIDC BFF (`17/17`):** **PASS**
- **P6B AI Runtime Bundle (`_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/`), CUDA/CPU Inference, Java Provenance, & `M1C4`/`M1C5` `@Tag("real-runtime")`:** **BLOCKED**
- **Final Release 1 Acceptance:** **`NOT ACCEPTED / BLOCKED`** *(missing authoritative 28-artifact P6B bundle)*

### Final Git & Preservation State
- **Branch / Base HEAD:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`
- **Original Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (untouched)
- **Counts:** `STAGED=0`, `MOD=74`, `UNTRACKED=248` *(including this report)*, `MIG_COUNT=25`, `V1_V14_DIFF=0`, `ALL_MIG_TRACKED_DIFF=0`
- **Archives:** `P1.0A_20261223_214405` and `_quarantine_P1.0C_*` intact.
- **No commits, pushes, merges, rebases, remote changes, deployments, simulator edits, or P8 work performed. Stopping as instructed.**
