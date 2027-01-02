# M1 — Secure Platform Foundation Acceptance Report

**Branch:** `feature/backend-m1-foundation` (branched from `phase1/p1-foundation-remediation` @ `7daa395b57acef29bb1fb6ced09bcfe8ff33f40f`)  
**Scope:** Backend, database (`V26`–`V29`), Keycloak realm template, and security/documentation deliverables (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`).  
**Verdict:** **`PASS WITH EXTERNAL & FOLLOW-UP CONDITIONS`** *(All Critical/High findings closed; real PostgreSQL 19 & unit tests passing; external SMTP/MFA/live-Keycloak and frontend `POST .../verify` migration honestly noted.)*

---

## 1. Delivered Scope

| Workstream | Key Artifacts |
|---|---|
| **`BLK-05-RLS` Closure (`V26`)** | `backend/src/main/resources/db/migration/V26__m1_blk05_rls_least_privilege_hardening.sql`; `SessionReviewerAssignmentRepository.findAllForAdminOrderByAssignedAtDesc()` (native projection eliminating `recording_sessions` join) |
| **Identity & Patient/Professional Domain (`V27`)** | `V27__m1_patient_professional_domain_and_link_verification.sql` (7 new `ENABLE` + `FORCE RLS` tables, `NO DELETE` grants, zero `ROLE_system_admin` PHI access; `users` email-verification columns; `patient_user_links` verification provenance); entities, repositories, `IdentityProvisioningService`, `KeycloakAdminClient`, `TestEmailDeliveryAdapter`, `PatientDomainService`, `PatientDomainController`, `M1Dtos`, `OpenApiConfig` |
| **Review Remediation (`V28` & `V29`)** | `V28__m1_review_remediation_security_hardening.sql` & `V29__m1_final_trigger_and_lifecycle_polish.sql` (`internal_sync_oidc_email_verification`, `internal_clinician_eligible_in_tenant`, assignment-scoped `ROLE_clinician_reviewer` RLS across all 6 V27 patient/care tables, `professional_profiles` credential guard + admin auto-reset, `patient_user_links` explicit provenance & immutable `patient_id`/`user_id`, `patient_profiles` `FOR UPDATE` merge guard + `ARCHIVED`/non-merged check + `merge_reason`, `patient_care_assignments.end_reason`) |
| **OIDC & Keycloak Hardening** | `OidcBffConfiguration` (prod HTTPS overrides incl. `revocationUri`, `requireEmailVerified=true`, type-safe JWT claim check), `KeycloakAdminClient` (HTTPS + same-origin check, path-segment validation, `ALLOWED_REQUIRED_ACTIONS`, `Location` prefix check), `infra/keycloak/realm-somnisense-research.json` (`verifyEmail`, `resetPasswordAllowed`, 5 realm roles, `backchannel.logout.revoke.offline.tokens: "true"`) |
| **Documentation** | [`docs/architecture/M1_PATIENT_DATA_DICTIONARY_AND_ROLE_MATRIX.md`](../../architecture/M1_PATIENT_DATA_DICTIONARY_AND_ROLE_MATRIX.md), [`docs/engineering/OIDC_AND_IDENTITY_LIFECYCLE.md`](../OIDC_AND_IDENTITY_LIFECYCLE.md), [`docs/engineering/PATIENT_IDENTITY_VERIFICATION_AND_LINKING_WORKFLOW.md`](../PATIENT_IDENTITY_VERIFICATION_AND_LINKING_WORKFLOW.md) |

Preserved untouched: `V1`–`V25` migrations, `P6B`/`SQE`, `SOMNISENSE BASIC`, `frontend/`, `simulator/`, `maxAttempts = 1`, local filesystem storage, and the `57` pre-existing untracked excluded/held files + `BACKEND_CURRENT_STATE_AUDIT.md`.

---

## 2. Independent Reviews & Remediation

1. **Initial Reviews:** Security Auditor returned `OPEN_THREATS` (2 Critical, 5 High, 5 Medium, 4 Low); Independent Code Reviewer returned `REQUEST CHANGES` (2 Critical, 4 High, 6 Medium, 13 Low).
2. **Remediation (`V28` + Java/Keycloak):** Closed all Critical and High findings (removed HTTP from DB transactions, deferred `system_admin` grant until activation, atomic verified patient linking, disabled legacy unverified `PUT .../user-links/...` → `410 GONE VERIFICATION_REQUIRED`, assignment-scoped `ROLE_clinician_reviewer` RLS, `POST /api/v1/patients/duplicates/search`, URI/path/header hardening).
3. **Second Independent Reviews:**
   - **Security Auditor (`e2573de7`):** **0 Critical, 0 High**, 2 Medium (`M-1`, `M-2`), 5 Low/Info.
   - **Independent Code Reviewer (`729073db`):** **0 Blocker**, 5 Warnings (`W-1`–`W-5`), 5 Notes.
4. **Final Polish (`V29` + Java):** Closed `M-1`/`W-2` (immutable `patient_id`/`user_id` on `patient_user_links`), `M-2`/`W-5` (admin credential-edit auto-reset + `PENDING_REVIEW` clearing), `W-1` (`PENDING_VERIFICATION → LINKED` + preserve `LINKED` when already verified), `W-3` (`FOR UPDATE` merge target lock + reject `ARCHIVED`/already-merged targets), `W-4` (`IdpAdminProperties`-consistent `email_verified` gating), `L-3` (`revocationUri` HTTPS check + type-safe claim check), and `L-4` (prod non-blank `issuerUri` check in `KeycloakAdminClient`).
   - *Deliberate note on `L-1`:* `users_migrator_clinician_eligibility_select` intentionally omits a nested `tenant_memberships` subquery because PostgreSQL 19 rejected that cross-table policy cycle with `SQLSTATE 42P17` during live migration testing. The policy is reachable only via `SECURITY DEFINER` owned by `somnisense_migrator`, and `internal_clinician_eligible_in_tenant()` returns a tenant-scoped boolean only.

---

## 3. Executed Verification Results (Real Runs, Synthetic Data Only)

### Fast Offline Unit & Security Tests (`backend\mvnw.cmd -f backend/pom.xml -o test`)
- `GlobalExceptionHandlerDiagnosticsTest`: **2/2 PASS**
- `M1IdentityAndPatientDomainUnitTest`: **9/9 PASS** *(re-verified post-`V29`)*
- `M4ProvisioningValidationUnitTest`: **1/1 PASS**
- `M5PatientBackendUnitTest`: **3/3 PASS**
- `P13IdentityRbacAndPatientDomainTest`: **10/10 PASS**
- `SecurityConfigFailClosedTest`: **8/8 PASS**
- **Total unit/security:** **`33/33 PASS`**

### Consolidated Final Regression Directly Against `V1`–`V29` (2027-01-02)
- Executed all **`26`** unit, security, and real PostgreSQL 19 Testcontainers suites in one consolidated run (`backend\mvnw.cmd -f backend/pom.xml -o test`): **`119/119 PASS`, `0` failures, `0` errors, `0` skipped** (`BUILD SUCCESS`, `5m14s`).
  - Unit/security (`6` classes, `33` tests): `GlobalExceptionHandlerDiagnosticsTest` (`2`), `M1IdentityAndPatientDomainUnitTest` (`9`), `M4ProvisioningValidationUnitTest` (`1`), `M5PatientBackendUnitTest` (`3`), `P13IdentityRbacAndPatientDomainTest` (`10`), `SecurityConfigFailClosedTest` (`8`).
  - Real PostgreSQL 19 Testcontainers (`20` classes, `86` tests): `M1SecurePlatformFoundationIntegrationTest` (upgrading `V25 → V29`, **`36/36 FORCE RLS`**, `somnisense_app` `NOBYPASSRLS`), `M3AIdentityTenantLifecycleIntegrationTest`, `M3BOidcBffSecurityIntegrationTest`, `M3CRlsSpringIntegrationTest`, `M3CV12RlsDatabaseMigrationTest`, `M3CPoolSizeOneRlsIntegrationTest`, `M4AdminGovernanceIntegrationTest`, `M5V13DatabaseMigrationTest`, `M5PatientPortalBackendIntegrationTest`, `M5PatientPortalAdversarialIntegrationTest`, `M5PatientPortalPoolSizeOneIntegrationTest`, `M5Stage3BDurableQueueIntegrationTest`, `M5Stage3CGpuLeaseIntegrationTest`, `P1ContractRemediationIntegrationTest`, `P2V14MigrationAndUpgradeTest`, `P2QcStage2QualificationTest`, `P2QdRecoveryAndFencingIntegrationTest`, `P3AssetToInferenceBridgeTest`, `P4ClinicalWorkflowAndReportingTest`, `P6SecurityReliabilityHardeningTest`.

### Excluded / Held Files Reconciliation (`57` Original vs. `25` Short-Status Entries)
- Verified against `docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json`: **`57/57` `EXCLUDE` / `CONTINUE_HOLD` files present and SHA-256 intact** (`0` missing, `0` mismatched).
- Breakdown: `.kilo` (`1`), `.vscode` (`1`), `docs/engineering/figma/release-1-blueprint.zip` (`1`), `docs/engineering/verification/*.webp` (`17`), `docs/quality_assurance/screenshots/ux_redesign/*.png` (`34`), `r7_cycle*.json` (`3`) = **`57`** files.
- `git status --short -uall` shows **`58`** total untracked files (`57` original + `docs/engineering/verification/BACKEND_CURRENT_STATE_AUDIT.md`). Without `-uall`, Git collapses `.kilo/`, `.vscode/`, and `ux_redesign/` into 1 directory line each, producing the **`25`** entries shown by `git status --short`.
- `git diff --name-only 94f6c722..HEAD -- backend/src/main/resources/db/migration/` confirms zero changes to `V1`–`V25`. `P6B`, `SQE`, `frontend/`, `simulator/`, and `SOMNISENSE BASIC` remain untouched.

---

## 4. Known External Dependencies & Follow-Ups (Honestly Disclosed)

1. **Frontend Follow-Up (`feature/dashboard-ui`):** `frontend/src/lib/api/client.ts:1185` still calls legacy `PUT /api/v1/admin/patients/{patientId}/user-links/{userId}`, which now intentionally fails closed with **`410 GONE` (`VERIFICATION_REQUIRED`)**. Frontend must migrate to `POST /api/v1/admin/patients/{patientId}/user-links/{userId}/verify` with explicit verification metadata.
2. **External Production SMTP:** Not configured or tested end-to-end against a real mail relay.
3. **Live Keycloak Admin REST, Backchannel Logout & Mandatory MFA:** Tested via loopback HTTP stub and realm template JSON; live Keycloak end-to-end provisioning, offline-token revocation, and mandatory MFA flow (`CONFIGURE_TOTP` / `webauthn-register`) remain deployment-time checks.
4. **Deferred Non-Blocking Review Notes:**
   - Unassigned `clinician_reviewer` writes failing RLS `42501` map to HTTP 500 rather than 403/404; `system_admin` supplying a nonexistent `primaryTenantId` hits FK error rather than 404.
   - `triggerPasswordReset` / `triggerEmailVerification` emit `ALLOW` audit on success only (no `DENY`/`FAIL` audit on external IdP HTTP failure).
   - No dedicated MockMvc PG19 integration test yet for `PatientDomainController` (`findPotentialDuplicates` with `dob=null`) or `IdentityProvisioningService` end-to-end.
   - Production `infra/keycloak/realm-somnisense-research.json` URLs (`http://127.0.0.1` / `http://host.docker.internal`) must be overridden to HTTPS before production deployment.
