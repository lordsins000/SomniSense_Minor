# SOMNISENSE ADVANCED — P7 External Dependency Acceptance Report

**Date:** 2026-12-25  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch:** `phase1/p1-foundation-remediation`  
**Base HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792`  
**Scope:** External dependency verification (Docker Desktop, 24 Testcontainers suites, Keycloak 26.8.2 `oidc-test` OIDC BFF browser workflows, P6B staging inspection) and Release 1 re-assessment. No P8 work performed. No repository source code, test code, or `V1`–`V25` migrations were modified.

**Final Release 1 Verdict: `NOT ACCEPTED / BLOCKED`**

---

## 1. Executive Summary

| Dependency / Verification Track | Status | Evidence Summary |
|---|---|---|
| Preservation & Git baseline | **PASS** | `STAGED=0`, `MOD=63`, `UNTRACKED=241` (`-uall`), `V1`–`V14` diff `0`, `P1.0A` and `P1.0C` archives intact |
| Docker Desktop & local image cache | **PASS** | Docker Engine `29.10.2` healthy (`12.35 GB` RAM allocated); all 4 required images cached locally (zero downloads) |
| 24 Docker/Testcontainers suites | **FAIL** *(2 real defects + 48 stale/blocked)* | `92` tests: `42` passed, `15` failed, `35` errored, `0` skipped. **6 suites** passed 100%; uncovered **2 genuine runtime defects** (see §4) and reconciled all 48 remaining failures/errors (see §3.2) |
| Keycloak 26.8.2 `oidc-test` & OIDC BFF E2E | **PASS WITH DEFECT** (`16/17`) | Full PKCE `S256` OIDC BFF flow across Pending, Admin, Staff, Doctor, and Patient passed on isolated PG19 `V1`–`V25`; single failure reproduced Bug #1 (`GET /api/v1/admin/assignments` returning `0` instead of `1`) |
| P6B authoritative 28-file runtime bundle | **BLOCKED** | `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` and `data/runtime_bundles/` absent; no prohibited paths searched; no artifacts fabricated; `MODEL_RUNTIME_NOT_PROVISIONED` fail-closed verified live |
| Existing P7 / P7B regression baselines | **PASS (Unchanged Tree)** | Backend offline `161/161`, Frontend `typecheck`/`lint`/`vitest 114/114`/`build`, Python `pytest 33 passed`, PG19 `V1`–`V25` applied cleanly |
| Release 1 Acceptance | **`NOT ACCEPTED / BLOCKED`** | Blocked by absent P6B runtime bundle, 2 newly verified runtime defects, and stale Testcontainers suite expectations |

---

## 2. Preservation Preflight & Post-Run State

Both preflight and post-run checks returned identical repository state:

| Metric | Value |
|---|---|
| Active branch | `phase1/p1-foundation-remediation` |
| Active HEAD | `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` |
| Original branch / HEAD | `p2/p2-final-closure-readiness` / `20f4fdb84e6237d49af500278bf4e27d5d7c9792` |
| Staged files | `0` |
| Modified tracked files | `63` |
| Untracked files (`git status --porcelain -uall`) | `241` *(202 directory-collapsed entries without `-uall`)* |
| Flyway migrations on disk | `25` (`V1`–`V25`) |
| Diff across `V1`–`V14` | `0` files |
| `P1.0A` archive manifest (`_preservation_backup/P1.0A_20261223_214405/manifests/SHA256SUMS.csv`) | Present (`431` lines) |
| `P1.0C` quarantine manifest (`quarantine-inventory.csv`) | Present (`251` lines: header + 250 entries) |

No commits, pushes, merges, rebases, remote changes, deployments, simulator edits, or `V1`–`V25` edits occurred.

---

## 3. Docker Desktop & All 24 Testcontainers Integration Suites

### 3.1 Docker Environment

- **Executable:** `C:\Program Files\Docker\Docker\Docker Desktop.exe`
- **Daemon:** `29.10.2` (`Docker Desktop`, `Mem=12346941440`) — kept alive via a managed daemon waiter task during verification after observing that a non-daemon shell exit terminated the child Docker Desktop process tree.
- **Pre-cached required images (zero image pulls):**
  - `postgres:19.0-alpine3.23` (`sha256:40ad7e457013448b5522c6c5d30dccb8248959c41adc0e56c1785be4293bbd67`)
  - `postgres:18-alpine` (`sha256:4239b4eefbca93fc6c8acc998198c6fdccfdf74d1c05f4aebf882998bdc01411`)
  - `quay.io/keycloak/keycloak:26.8.2` (`sha256:b12c63c23040beff917078db3d32acfefae21383dc96362cd4b47dd7a9e3ec43`)
  - `testcontainers/ryuk:0.14.0` (`sha256:7c1a8a9a47c780ed0f983770a662f80deb115d95cce3e2daa3d12115b8cd28f0`)
- **Pre-existing Compose containers:** Left running and untouched (`somnisense-advanced-postgres`, `somnisense-frontend-1`, `somnisense-backend-1`, `somnisense-postgres-1`, `somnisense-ai-service-1`, `somnisense-simulator-worker-1`, plus stopped `somnisense-stage5-live-postgres`).

### 3.2 Complete 24-Suite Surefire Matrix

Executed offline via `.\mvnw.cmd -o` with JDK 25 Mockito agent (`-javaagent:...\mockito-core-5.24.0.jar`) in two batches (`Batch 1`: `1m46s`; `Batch 2`: `1m39s`):

| Test Suite | Tests | Passed | Failed | Errors | Skipped | Time | Root Cause Category |
|---|---:|---:|---:|---:|---:|---:|---|
| `M1AApplicationIntegrationTest` | 4 | 4 | 0 | 0 | 0 | 12.978s | PASS |
| `M1B2InferenceIntegrationTest` | 2 | 0 | 2 | 0 | 0 | 4.405s | `503` fail-closed (`MODEL_RUNTIME_NOT_PROVISIONED`) vs. expected `202`/`400` |
| `M1C3SimulatorIntegrationTest` | 3 | 3 | 0 | 0 | 0 | 7.831s | PASS |
| `M1C4EndToEndWorkflowIntegrationTest` | 1 | 0 | 0 | 1 | 0 | 1.601s | `@Tag("real-runtime")` missing P6B bundle dir |
| `M1C5HardeningIntegrationTest` | 1 | 0 | 0 | 1 | 0 | 1.618s | `@Tag("real-runtime")` missing P6B bundle dir |
| `M3AIdentityTenantLifecycleIntegrationTest` | 6 | 5 | 1 | 0 | 0 | 4.705s | Stale assertion: `V16` removed `ROLE_system_admin` from `tenant_patient_links_select` |
| `M3BOidcBffSecurityIntegrationTest` | 6 | 6 | 0 | 0 | 0 | 4.472s | PASS |
| `M3CPoolSizeOneRlsIntegrationTest` | 1 | 1 | 0 | 0 | 0 | 3.232s | PASS |
| `M3CRlsSpringIntegrationTest` | 3 | 2 | 1 | 0 | 0 | 4.568s | `503` fail-closed (`MODEL_RUNTIME_NOT_PROVISIONED`) vs. expected `202` |
| `M3CV12RlsDatabaseMigrationTest` | 6 | 6 | 0 | 0 | 0 | 2.277s | PASS |
| `M4AdminGovernanceIntegrationTest` | 2 | 1 | 1 | 0 | 0 | 4.153s | **REAL DEFECT #1** — `GET /api/v1/admin/assignments` returns `0` vs `1` |
| `M5PatientPortalAdversarialIntegrationTest` | 3 | 0 | 3 | 0 | 0 | 26.221s | P6 `H-3` (`403 LEGACY_PATIENT_SUMMARY_DISABLED`) on legacy summary endpoints |
| `M5PatientPortalBackendIntegrationTest` | 1 | 0 | 1 | 0 | 0 | 11.773s | P6 `H-3` (`403 LEGACY_PATIENT_SUMMARY_DISABLED`) |
| `M5PatientPortalPoolSizeOneIntegrationTest` | 2 | 0 | 2 | 0 | 0 | 9.311s | 1× P6 `H-3` + 1× **REAL DEFECT #2** (`HTTP 500` Hikari pool-size-1 self-deadlock) |
| `M5Stage3BDurableQueueIntegrationTest` | 3 | 0 | 0 | 3 | 0 | 3.435s | Stale test SQL: `INSERT INTO public.patients` violates `V15` `patients_insert` RLS |
| `M5Stage3CGpuLeaseIntegrationTest` | 6 | 2 | 0 | 4 | 0 | 3.848s | Stale test SQL: `V15` `patients_insert` RLS |
| `M5V13DatabaseMigrationTest` | 3 | 3 | 0 | 0 | 0 | 2.905s | PASS |
| `P0New9TenantDrainCoalescingIntegrationTest` | 4 | 3 | 1 | 0 | 0 | 10.942s | `503` fail-closed (`MODEL_RUNTIME_NOT_PROVISIONED`) vs. expected `202` |
| `P1ContractRemediationIntegrationTest` | 4 | 2 | 1 | 1 | 0 | 5.572s | 1× `503` fail-closed + 1× `V15` `patients_insert` RLS |
| `P2QcStage2QualificationTest` | 10 | 0 | 0 | 10 | 0 | 3.517s | Stale test SQL: `V15` `patients_insert` RLS |
| `P2QdRecoveryAndFencingIntegrationTest` | 9 | 0 | 0 | 9 | 0 | 3.768s | Stale test SQL: `V15` `patients_insert` RLS |
| `P2QeConsolidatedIntegrationFailureTest` | 5 | 4 | 1 | 0 | 0 | 12.879s | `503` fail-closed (`MODEL_RUNTIME_NOT_PROVISIONED`) vs. expected `202` |
| `P2V14DurableRetrySchedulingIntegrationTest` | 6 | 0 | 0 | 6 | 0 | 3.176s | Stale test SQL: `V15` `patients_insert` RLS |
| `P2V14MigrationAndUpgradeTest` | 1 | 0 | 1 | 0 | 0 | 2.556s | Stale version check: expected Flyway version `14`, actual `25` |
| **TOTAL (24 suites)** | **92** | **42** | **15** | **35** | **0** | **3m25s** | **6 suites 100% green; 50 discrepancies reconciled** |

Exact discrepancy reconciliation (`1 + 1 + 33 + 6 + 5 + 2 + 1 + 1 = 50 = 15F + 35E`):

- **2 Genuine production runtime defects** (detailed in §4).
- **33 Test-helper RLS policy drift errors** (`BadSqlGrammarException` / `PSQLException: new row violates row-level security policy for table "patients"`): `V15` tightened `patients_insert` so `system_admin` test fixtures can no longer insert patient rows directly.
- **6 P3.5 fail-closed expectations** (`POST /api/v1/sessions/{sid}/runs` returns `503` instead of `202`/`400` because P6B is not provisioned).
- **5 P6 `H-3` legacy summary expectations** (`GET /api/v1/patient/summary*` returns `403 LEGACY_PATIENT_SUMMARY_DISABLED` by design).
- **2 P6B `@Tag("real-runtime")` errors** (`M1C4`, `M1C5` require explicit frozen runtime bundle path).
- **1 `V16` RLS expectation** (`M3A:388` reads `tenant_patient_links` under `ROLE_system_admin`).
- **1 Flyway version assertion** (`P2V14MigrationAndUpgradeTest:69` hardcodes `14`, actual `25`).

---

## 4. Newly Verified Production Runtime Defects (No Code Changed Here)

Per scope instructions (no unrequested repository modifications; report defects accurately), both defects are documented with exact root causes and minimal proposed fixes for the next authorized remediation pass:

### Defect #1 — `GET /api/v1/admin/assignments` Silently Returns Empty (`[]`) for `system_admin`

- **Severity:** High (functional governance defect)
- **Evidence:** Reproduced identically in `M4AdminGovernanceIntegrationTest.java:187` (`JSON path "$.length()" expected:<1> but was:<0>`) **and** in live Keycloak 26.8.2 OIDC BFF E2E (`Expected 1 assignment, got 0`).
- **Root Cause:** `backend/src/main/java/com/somnisense/advanced/repository/SessionReviewerAssignmentRepository.java:14` executes:
  ```java
  @Query("SELECT a FROM SessionReviewerAssignmentEntity a JOIN FETCH a.session s JOIN FETCH s.patient p ORDER BY a.assignedAt DESC")
  ```
  `V16__p13_closeout_least_privilege_rls.sql:55-72` intentionally removed `ROLE_system_admin` from `patients_select`, so the inner join to `s.patient p` silently filters out every row when `system_admin` queries assignments—even though `SessionService.listReviewerAssignmentsForAdmin` (`SessionService.java:292`) passes `null` for `patientPseudonym` and never reads `p`.
- **Minimal Proposed Fix:** Remove `JOIN FETCH s.patient p` from `findAllWithSessionOrderByAssignedAtDesc()` (no database migration or RLS weakening required).

### Defect #2 — `revokeTenantMembership` Deadlocks HikariCP Under Pool Size 1 (`HTTP 500`)

- **Severity:** Medium–High (reliability / connection-pool starvation under concurrency or tight pools)
- **Evidence:** `M5PatientPortalPoolSizeOneIntegrationTest.java:212` (`DELETE /api/v1/admin/tenants/.../memberships/.../researcher_analyst` returned `HTTP 500 CannotCreateTransactionException` after `HikariPool-2 - Connection is not available, request timed out after 5000ms (total=1, active=1, idle=0, waiting=0)`).
- **Root Cause:** `IdentityLifecycleService.revokeTenantMembership` (`IdentityLifecycleService.java:1174-1194`) is `@Transactional` and calls `revokeActiveSessionsAfterCommit(targetUser)` (`IdentityLifecycleService.java:1032-1046`), which uses `TransactionSynchronization.afterCommit()`. In Spring's `AbstractPlatformTransactionManager`, `afterCommit()` executes **before** the outer JDBC connection is released back to the pool; starting a nested/independent transaction inside `afterCommit()` holds one connection while blocking for a second.
- **Minimal Proposed Fix:** Invoke session revocation in `afterCompletion(int status)` when `status == STATUS_COMMITTED` (after connection release), or move revocation outside the `@Transactional` boundary after commit completes.

---

## 5. Keycloak 26.8.2 `oidc-test` & Authenticated OIDC BFF Browser Workflows

Executed end-to-end against real `quay.io/keycloak/keycloak:26.8.2` (`somnisense-keycloak` + `somnisense-keycloak-postgres` PG18, loopback `:8180`), isolated disposable PostgreSQL 19 (`:55446`, `V1`–`V25` applied with `somnisense_migrator` and `somnisense_app` `NOBYPASSRLS`), Spring Boot BFF (`:8081`, `--somnisense.security.local-dev-auth-enabled=false`), Vite React dev server (`:5173`, `VITE_AUTH_MODE=bff-oidc`), and cached headless Playwright Chromium. All secrets remained strictly transient in memory and were never printed or written to disk.

### 5.1 Discovery & First-Admin Bootstrap

- OIDC discovery verified: `issuer=http://127.0.0.1:8180/realms/somnisense-research`, `pkce=plain,S256`, `backchannel=True`.
- Official offline `infra/postgres/admin/bootstrap_first_system_admin.sql` executed as `somnisense_migrator` and succeeded (`BOOTSTRAPPED_FIRST_SYSTEM_ADMIN`).
- **Operational note (`bootstrap-oidc-test.ps1`):** `docker compose --profile oidc-test up -d keycloak-postgres` fails if `POSTGRES_ADMIN_PASSWORD`, `SOMNISENSE_APP_PASSWORD`, and `SOMNISENSE_MIGRATOR_PASSWORD` are unset, because Compose interpolates the unstarted default `postgres` service's required variables. Workaround used transient unused in-memory placeholders without modifying `.env` or starting `services.postgres`.

### 5.2 Complete 17-Check Browser Workflow Matrix (`16/17 PASSED`, `1/17 FAILED`)

| # | Check | Result | Observed Evidence |
|---:|---|---|---|
| 1 | Unauthenticated SPA load & `/api/v1/auth/me` | **PASS** | `unauth /api/v1/auth/me=401` |
| 2 | Pending user: Keycloak PKCE `S256` login & cookie flags | **PASS** | `PKCE=S256`, `state`/`nonce` present, `SOMNISENSE_SESSION` `HttpOnly=true`, `SameSite=Lax` *(note: `/login/staff` SSO button was not located within 8s timeout; test navigated to `/oauth2/authorization/keycloak`)* |
| 3 | Pending user: zero-privilege provisioning | **PASS** | `accountStatus=PENDING_ACTIVATION`, `0` platform roles, `0` memberships, `/api/v1/patients=403` |
| 4 | Pending user: logout & cookie replay rejection | **PASS** | `logout=200`, subsequent & replayed cookie both `401` |
| 5 | Admin: OIDC login resolves `system_admin` | **PASS** | `accountStatus=ACTIVE`, `platformRoles=system_admin` |
| 6 | Admin: CSRF enforcement on mutating POST | **PASS** | Missing `X-XSRF-TOKEN` rejected `403` |
| 7 | Admin: create Tenant B with CSRF | **PASS** | `201 Created` (`p7-oidc-tenant-b`) |
| 8 | Admin: least-privilege clinical queue denial | **PASS** | `GET /api/v1/clinical/queue=403` |
| 9 | Staff: OIDC login resolves `researcher_analyst` | **PASS** | `memberships=["researcher_analyst"]` |
| 10 | Staff: cross-tenant isolation | **PASS** | Foreign Tenant B `GET /api/v1/patients=403` |
| 11 | Staff creates patient (`ADV_APSAA_9101`) & Admin links account | **PASS** | `201 Created` + link succeeded *(earlier run with `ADV_SIM_9101` correctly rejected `400 SYNTHETIC_PATIENT_PORTAL_FORBIDDEN`, and consent before link correctly rejected `409 PATIENT_PORTAL_LINK_REQUIRED`)* |
| 12 | Staff grants consent, creates study, assigns doctor, uploads SpO2 CSV & submits | **PASS** | `wf=AWAITING_DOCTOR_REVIEW`; `/models/active/runtime-readiness` = `MODEL_RUNTIME_NOT_PROVISIONED` |
| 13 | Admin: `GET /api/v1/admin/assignments` | **FAIL** | Returned `0` instead of `1` (**Defect #1**, `JOIN FETCH s.patient` vs `V16` RLS) |
| 14 | Doctor: queue → start review → draft → approve → release (`V25` 3-arg fn) | **PASS** | `status=RELEASED`; Staff approve attempt rejected `403` |
| 15 | Patient: released reports list & patient-safe PDF download | **PASS** | `reports=1`, `%PDF-` (`2784` bytes) |
| 16 | Patient: legacy AI summary & privileged endpoints denied | **PASS** | `legacy=403 (LEGACY_PATIENT_SUMMARY_DISABLED)`, `admin=403`, `queue=403` |
| 17 | Admin session revocation invalidates Doctor OIDC BFF session | **PASS** | `revokedSessions=1`, Doctor next `/api/v1/auth/me=401` |

**Teardown verified:** `KC_SYNTHETIC_USERS_CLEANED=5`, `somnisense-keycloak` (`Exited (143)`) and `somnisense-keycloak-postgres` (`Exited (0)`) stopped with persistent volumes preserved, and all temporary PG19/storage/log directories deleted.

---

## 6. P6B Authoritative Runtime Bundle Inspection

Inspected **only** the approved C-workspace location:

- `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` → **ABSENT** (`False`).
- `data/runtime_bundles/` → **ABSENT** (`False`).
- `_transfer_staging/` contains only: `somnisense_all_refs.bundle`, `tracked_modifications.patch`, `transfer_sha256_manifest.csv`.

Per instructions:
- Prohibited drives/locations (`I:\`, former project roots, `SOMNISENSE Basic`) were **not** accessed.
- No artifacts were reconstructed, substituted, or fabricated.
- PyTorch CUDA/CPU inference and Java provenance execution remain **BLOCKED** pending delivery of the verified 28-artifact bundle.
- Fail-closed runtime status (`MODEL_RUNTIME_NOT_PROVISIONED`) remained enforced live in both Testcontainers and Keycloak OIDC BFF runs.

---

## 7. Prior Regression Baselines & Reviews (Unchanged Source Tree)

Because zero source, test, or migration files changed during this external-dependency verification cycle, the following P7/P7B results on the identical working tree remain current:

- **Backend offline unit suites (P7B):** `25/25` suites, `161/161` passed.
- **Frontend (P7):** TypeScript `typecheck` exit `0`, ESLint `0` errors / `0` warnings, Vitest `21/21` files (`114/114` passed), Vite production build exit `0`.
- **Python `inference_service` (P7):** `33` passed, `1` Starlette warning (`Python 3.12.16`, `torch 2.11.0+cu128`, CUDA RTX 5050 + CPU).
- **PostgreSQL 19 `V1`–`V25` (P7B + this run):** Clean migration through `V25` verified again on disposable PG19 (`DISPOSABLE_PG19_READY migrations=25`), plus P7B `ALL_8_V25_LEAST_PRIVILEGE_CHECKS_PASSED`.
- **Independent reviews (P7B):** Security Auditor `PASS`, Independent Code Reviewer `APPROVE WITH NOTES` *(note: Defect #1 and Defect #2 above require re-review once fixed in an authorized code pass)*.

---

## 8. Release 1 Acceptance Gate Summary

| Gate | Verdict | Reason / Remaining Dependency |
|---|---|---|
| Preservation & Git hygiene (`V1`–`V14` intact) | **PASS** | Identical pre/post state, `STAGED=0`, archives intact |
| Docker Desktop & local image cache | **PASS** | `29.10.2` healthy, all images local |
| PG19 `V1`–`V25` migrations & RLS least privilege | **PASS** | Clean apply + P7B 8/8 V25 checks + live OIDC `RELEASED` flow |
| Keycloak 26.8.2 OIDC BFF (`PKCE S256`, CSRF, revocation, isolation) | **PASS** *(16/17; admin assignments hit Defect #1)* | Core SSO/session/role/patient-PDF lifecycle verified live; `/login/staff` SSO button click still worth a quick UI smoke check |
| All 24 Testcontainers integration suites | **FAIL** | 2 genuine runtime defects + 48 stale/P6B-blocked expectations |
| P6B 28-artifact bundle, CUDA/CPU inference & Java provenance | **BLOCKED** | Authoritative bundle absent from `_transfer_staging/` |
| Production readiness / Release 1 sign-off | **`NOT ACCEPTED / BLOCKED`** | Missing P6B bundle + Defect #1 + Defect #2 + Testcontainers remediation |

## 9. Required Next Actions (Awaiting Project Lead Authorization)

1. **Authorize surgical fixes for Defect #1 & Defect #2** (no schema migration required):
   - Remove unused `JOIN FETCH s.patient p` from `SessionReviewerAssignmentRepository.java:14`.
   - Move `revokeActiveSessionsAfterCommit` execution in `IdentityLifecycleService.java` to run after connection release (`afterCompletion(STATUS_COMMITTED)` or post-tx).
2. **Authorize updating stale Testcontainers expectations** (`V15` `patients_insert` helper role, `V16` `M3A:388`, `P2V14MigrationAndUpgradeTest:69`, `P6` `H-3` legacy summary assertions, and `P3.5` `503` vs. mocked-bundle test config) — without weakening production security or RLS.
3. **Optional DX cleanup:** Make `infra/keycloak/bootstrap-oidc-test.ps1` work cleanly without requiring placeholder `POSTGRES_ADMIN_PASSWORD` / `SOMNISENSE_*_PASSWORD` vars for the unstarted `postgres` service, and confirm the `/login/staff` SPA SSO button timing in `bff-oidc` mode.
4. **External deliverable:** Project Lead supplies the authoritative 28-artifact `P6B_Hardened6B_DualPath_PlattCal_v1` bundle under `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` to unblock live CUDA/CPU inference, Java provenance, and `M1C4`/`M1C5` `@Tag("real-runtime")` suites.
