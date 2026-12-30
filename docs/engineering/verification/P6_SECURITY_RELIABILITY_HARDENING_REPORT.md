# SOMNISENSE ADVANCED — P6 Security, Reliability & Production Hardening Report

**Date:** 2026-12-25  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch:** `phase1/p1-foundation-remediation` (`HEAD`: `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`)  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` (`20f4fdb84e6237d49af500278bf4e27d5d7c9792`)  
**Overall Verdict:** **PASS WITH CONDITIONS**

---

## 1. Executive Summary

P6 hardened the complete P1–P5 application across frontend role-policy alignment, legacy patient-summary remediation (`H-3`), dual-role capability isolation, mandatory optimistic concurrency locks (`W2`), additive PostgreSQL integrity hardening (`V23`), clinical PDF Unicode transliteration, and full offline/PG19/Chromium verification.

- **Security Auditor Verdict:** `PASS WITH CONDITIONS` (0 Critical, 0 High; 1 Medium dual-role trigger gap in initial `V23` — **remediated and runtime-verified in Iteration 2**).
- **Independent Code Reviewer Verdict:** `APPROVE WITH NOTES` (0 Blockers; all 4 Warnings + Notes #5, #6, and #9 — **remediated and re-verified in Iteration 2**).
- **Backend Offline Unit Suites:** **25/25 suites, 160/160 tests PASSED** (0 failures, 0 errors, 0 skipped).
- **Frontend Verification:** TypeScript `exit 0`, ESLint `exit 0` (**0 errors, 0 warnings**), Vitest **21/21 files, 114/114 tests PASSED**, Vite production build `exit 0` (`584ms`).
- **PostgreSQL 19 (`V1`–`V23`, `somnisense_migrator` + `somnisense_app`, `NOBYPASSRLS`):** **22/22 checks PASSED** (`P6_V23_PG19_UPGRADE_AND_RLS_VERIFIED=PASS`).
- **Headless Chromium Smoke Test (`frontend/dist`):** **PASSED** (`exit 0`, 0 `pageErrors`, 0 `consoleErrors`).
- **Remaining External/Environment Conditions:** Docker daemon pipe unavailable inside sandbox (Testcontainers Spring Boot `*IntegrationTest` unexecuted); P6B 28-file runtime model bundle remains unprovisioned (P3.5 dependency, `MODEL_RUNTIME_NOT_PROVISIONED` fail-closed preserved).

---

## 2. Security Findings & Resolutions

| ID | Severity | Area | Status | Resolution & Evidence |
|---|---|---|---|---|
| **H-3** | High (from P4/P5) | Legacy `/api/v1/patient/summary` & `/summary/sessions/{sessionId}` | **CLOSED** | Added `somnisense.portal.legacy-ai-summary-enabled` (default `false` in `AppProperties.java`, `application.yml`, `application-local.yml`). Fails closed with `403 LEGACY_PATIENT_SUMMARY_DISABLED` and independent `DENY` audit before any DB query. `/api/v1/patient/reports/**` unaffected. |
| **W2** | Medium (from P4) | Optional optimistic lock fields on clinical workflow & report mutations | **CLOSED** | `ClinicalWorkflowService.assertWorkflowVersion` and `ClinicalReportService.assertVersionLock` / `assertWorkflowVersion` reject `null` with `400 OPTIMISTIC_LOCK_REQUIRED` and mismatch with `409`. All frontend callers already supply both fields. |
| **L-2 / W8** | Medium/Low | Dual-role capability union & patient `userId` null-fallback | **CLOSED** | `ClinicalWorkflowService.listReviewQueue` unions assigned + owned sessions (deduplicated). `WorkflowNotificationService` unions all eligible non-admin roles (`clinician_reviewer`, `researcher_analyst`, `patient`) and fails closed with `403 PATIENT_USER_ID_REQUIRED` when `ROLE_patient` lacks `userId`. |
| **P6-SEC-M1** | Medium (P6 Audit) | `V23` dual-role bypass of `enforce_clinician_workflow_column_guards()` | **CLOSED (Iter. 2)** | Changed trigger predicate from `NOT has_somnisense_role('ROLE_researcher_analyst')` to `OLD.owner_subject IS DISTINCT FROM public.current_somnisense_actor_subject()`. Verified by PG19 check #22 (`42501`). |
| **P6-SEC-L6 / CR-N5** | Low | Unbound `clinical_review_submitted_by` on revision transition | **CLOSED (Iter. 2)** | Tightened `V23` exception branch to require `NEW.clinical_review_submitted_by IS NOT DISTINCT FROM public.current_somnisense_actor_subject()`. Verified by PG19 checks #20 (allow own actor) and #21 (reject forged actor, `42501`). |
| **P6-CR-W1** | Warning (P6 Review) | In-flight cross-tenant cache race on `setActiveTenantId` | **CLOSED (Iter. 2)** | Added `void queryClient.cancelQueries();` immediately before `queryClient.removeQueries();` in `AuthProvider.tsx`. |
| **P6-CR-W2** | Warning (P6 Review) | Vacuous `'Withdraw Consent'` assertion in unlinked portal test | **CLOSED (Iter. 2)** | Updated query to exact button label `'Withdraw sharing consent'` in `patientRegistryAndPortalWorkflow.test.tsx`. |
| **P6-CR-W3 / W4** | Warning (P6 Review) | Stale test names in `qualityAndInferenceWorkflow.test.tsx` & `M5PatientBackendUnitTest.java` | **CLOSED (Iter. 2)** | Renamed both tests to match P1.3 role separation and tenant-scoped pseudonym uniqueness. |
| **P6-CR-N6** | Note (P6 Review) | `WorkstreamEAndIRecoverySecurityTest` only checked `ROLE_system_admin` | **CLOSED (Iter. 2)** | Added `doesNotContain("ROLE_portal_summary_reader")` assertions on caller context restoration. |

---

## 3. Authorization Matrix (Verified Enforced)

| Capability / Endpoint | `system_admin` | `researcher_analyst` (owner) | `clinician_reviewer` (assigned) | `patient` (linked + consent) |
|---|---|---|---|---|
| `/api/v1/admin/**` (users, tenants, memberships, patient-links) | ALLOW | DENY | DENY | DENY |
| `/api/v1/patients` (list, create, read, update, consent) | DENY | ALLOW | ALLOW | DENY |
| `/api/v1/sessions/{id}/assignments` (assign/revoke reviewer) | DENY | ALLOW (owner) | DENY | DENY |
| `/api/v1/clinical/queue` | DENY | ALLOW (owned) | ALLOW (assigned) | DENY |
| `/api/v1/clinical/sessions/{id}/submit-for-review`, `resubmit`, `cancel-review` | DENY | ALLOW (owner) | DENY | DENY |
| `/api/v1/clinical/sessions/{id}/start-review`, `return-for-correction`, `notes` | DENY | DENY | ALLOW (assigned) | DENY |
| `/api/v1/clinical/sessions/{id}/reports` (create/edit/approve/reject/release) | DENY | DENY | ALLOW (assigned) | DENY |
| `/api/v1/clinical/sessions/{id}/request-revision` | DENY | ALLOW (owner) | ALLOW (assigned) | DENY |
| `/api/v1/patient/reports/**` (released reports & patient-safe PDF) | DENY | DENY | DENY | ALLOW (own `RELEASED` only) |
| `/api/v1/patient/summary/**` (legacy unapproved AI summary) | DENY | DENY | DENY | **DISABLED by default** (`403 LEGACY_PATIENT_SUMMARY_DISABLED`) |
| `/api/v1/notifications/**` | DENY | ALLOW (own role/subject) | ALLOW (own role/subject) | ALLOW (own `user_id` + `subject`, `REPORT_RELEASED` only) |

**Dual-role policy:** Effective permissions derive solely from active-tenant memberships. A user holding `researcher_analyst` + `clinician_reviewer` sees a deduplicated union of owned and assigned items in the review queue and notifications, while remaining column-locked at the PostgreSQL layer on any session they do not own.

---

## 4. Legacy Endpoint Remediation (`H-3`)

- **Flag:** `somnisense.portal.legacy-ai-summary-enabled` (env `SOMNISENSE_LEGACY_AI_SUMMARY_ENABLED`), defaulting to `false` in `AppProperties.java` (compact constructor, 4-arg constructor, `effectivePortal()`), `application.yml`, and `application-local.yml`.
- **Fail-closed behavior:** Both `PatientPortalSummaryService.getOwnPortalSummary` and `getOwnSessionSummary` deny before opening any DB read/projection transaction, emit `auditService.recordIndependent(..., "PATIENT_SUMMARY_READ", target, AuditOutcome.DENY)`, and throw `403 LEGACY_PATIENT_SUMMARY_DISABLED`.
- **UI handling:** `PatientSummarySection.tsx` explicitly detects `LEGACY_PATIENT_SUMMARY_DISABLED` and directs patients to the **My reports** tab for clinician-approved, explicitly released reports.
- **Compatibility verified:** `M5PatientBackendUnitTest.java` tests both default-disabled blocking (`403` + `DENY` audit) and explicit `legacyAiSummaryEnabled = true` compatibility. `WorkstreamEAndIRecoverySecurityTest.java` verifies context restoration without leaking `ROLE_system_admin` or `ROLE_portal_summary_reader`.

---

## 5. Concurrency, Immutability & PDF Integrity

- **Mandatory Optimistic Locks (`W2`):** `expectedWorkflowVersion` and `expectedVersionLock` are now strictly required (`400 OPTIMISTIC_LOCK_REQUIRED` when null, `409 CONCURRENT_WORKFLOW_CONFLICT` / `CONCURRENT_MODIFICATION` when stale), paired with pessimistic row locks (`findLockedBySessionId`, `findLockedByReportIdAndSessionId`). Verified in `P6SecurityReliabilityHardeningTest.java` and `P4ClinicalWorkflowAndReportingTest.java`.
- **Immutable Reports & Patient-Safe PDF (`ClinicalReportPdfGenerator.java`):**
  - `generatePatientSafePdf` continues to omit `clinicalIndication`, `studyFindingsNotes`, `aiReviewDisposition`, AI provenance, and asset manifests (`H-1` intact).
  - Added Unicode clinical symbol transliteration (`≤`→`<=`, `≥`→`>=`, `±`→`+/-`, `µ`/`μ`→`u`, `°`→` deg`, `×`→`x`, `…`→`...`, `−`→`-`) before printable ASCII filtering so clinical units never silently corrupt to `?`.
  - Multi-page `startxref` byte offset integrity verified in `P6SecurityReliabilityHardeningTest`.
- **Minor hygiene:** Removed unused `NotNull` import in `P4Dtos.java`.

---

## 6. File Storage Security (Reviewed)

Reviewed `LocalFilesystemBlobStorageAdapter.java`:
- Strong key regex, rejects leading slashes, colons, `..`, empty/`.`/`.staging` segments.
- Normalized prefix containment check and symlink rejection along parent chain and target.
- Constant-time `MessageDigest.isEqual` SHA-256 verification.
- Atomic temp staging with `channel.force(true)` and failure cleanup.
- Low-severity follow-up noted: `deleteCommittedBlob` swallows cleanup exceptions; recommend logging key/exception class in a future ops pass.

---

## 7. Queue & Inference Resilience (Reviewed)

Reviewed `DurableInferenceQueueService.java` and `InferenceRetryPolicy.java`:
- Tenant-bound execution contexts (`systemWorker`, `workerInputReader`, `systemRecovery`), lease token + fencing generation + `clock_timestamp()` + PostgreSQL fencing GUCs.
- Prefers pinned `prediction_run_asset_inputs` with fail-closed `PINNED_ASSET_SNAPSHOT_MISSING`; blocks `MESA` (`COHORT_ON_HOLD`).
- Conservative `FailureClass.AMBIGUOUS` default for unknown/transient/timeout errors; permanent security/fencing/checksum errors never retry; bounded 3-attempt policy with jittered backoff capped at 30s.
- Missing P6B runtime bundle remains fail-closed (`MODEL_RUNTIME_NOT_PROVISIONED`); no model weights modified, transferred, or fabricated.

---

## 8. Database & RLS Verification (`V23` Additive Migration)

**File added:** `backend/src/main/resources/db/migration/V23__p6_clinical_integrity_and_composite_fk_hardening.sql` (`V1`–`V22` unmodified; `MIG_TRACKED_DIFF=0` for tracked `V1`–`V14`).
1. Locks `released_by_subject`, `released_at`, and `updated_by_subject` while `clinical_reports.report_status = 'APPROVED'`.
2. Tightens `enforce_clinician_workflow_column_guards()`: locks `recording_sessions` non-workflow columns whenever `OLD.owner_subject IS DISTINCT FROM current_somnisense_actor_subject()` (closing the dual-role bypass), and locks `clinical_review_submitted_*` except when transitioning `APPROVED`/`RELEASED` → `AWAITING_DOCTOR_REVIEW` with `NEW.clinical_review_submitted_by` bound to `current_somnisense_actor_subject()`.
3. Adds `UNIQUE (session_id, patient_id)` on `recording_sessions` (`uq_recording_sessions_session_patient`) and composite `FOREIGN KEY (session_id, patient_id)` on `clinical_reports` (`fk_cr_session_patient`).

**Isolated PostgreSQL 19 Execution (`verify_p6_v23_pg19.ps1`):**
- Applied `V1`–`V23` sequentially as `somnisense_migrator` (`NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS`).
- Verified `ENABLE` + `FORCE ROW LEVEL SECURITY` (`true:true`) on `clinical_reports`, `clinical_review_events`, and `workflow_notifications`.
- Executed **22/22 assertions** as `somnisense_app` (`NOBYPASSRLS`), including prior P4/V21/V22 isolation/immutability checks plus:
  - #17: Setting `released_*` while status stays `APPROVED` rejected (`55000`).
  - #18: Clinician forging `clinical_review_submitted_by` rejected (`42501`).
  - #19: Composite FK mismatch (`session A` + `patient B`) rejected (`23503`).
  - #20: Legitimate clinician revision transition (`APPROVED` → `AWAITING_DOCTOR_REVIEW`) with own actor allowed.
  - #21: Forged `clinical_review_submitted_by` during revision transition rejected (`42501`).
  - #22: Dual-role (`ROLE_clinician_reviewer,ROLE_researcher_analyst`) non-owner `duration_seconds` mutation rejected (`42501`).
- Result: **`ALL_22_P6_V21_V22_V23_RLS_AND_INTEGRITY_CHECKS_PASSED` (`P6_V23_PG19_UPGRADE_AND_RLS_VERIFIED=PASS`)**.

---

## 9. Frontend & Backend Regression Results

### Frontend (`frontend/`) — Post Iteration 2 Fixes
- `npm run typecheck` (`tsc -b --noEmit`): **PASS** (`exit 0`).
- `npm run lint` (`eslint .`): **PASS** (`exit 0`, **0 errors, 0 warnings** — `AuthProvider.tsx:331` warning resolved).
- `npm run test` (`vitest run`): **21/21 test files PASSED, 114/114 tests PASSED** (`32.53s`), including new `p6Hardening.test.tsx` (5/5) and updated P1.3 role-policy tests in `patientRegistryAndPortalWorkflow.test.tsx` & `qualityAndInferenceWorkflow.test.tsx`.
- `npm run build` (`tsc -b && vite build`): **PASS** (`584ms`, `exit 0`).

### Backend (`backend/`, JDK 25 + Mockito javaagent) — Post Iteration 2 Fixes
- All **25 offline unit suites**: **160/160 tests PASSED** (0 failures, 0 errors, 0 skipped, `22.911s`), including new `P6SecurityReliabilityHardeningTest.java`.

---

## 10. Docker & Browser End-to-End Testing Results

- **Docker / Testcontainers:** **BLOCKED (Environment)** — `\\.\pipe\docker_engine` returned `False` and `C:\Users\LORD\.docker\config.json` access was denied inside the sandbox. Spring Boot Testcontainers `*IntegrationTest` suites (e.g., `M5V13DatabaseMigrationTest`) were **not** executed against live Docker.
- **Headless Chromium Smoke Test (`frontend/dist`):** **PASS** (`exit 0`, **0 `pageErrors`**, **0 `consoleErrors`**) executed via locally cached Playwright (`_npx\e41f203b7505f1fb\node_modules\playwright`) and `chromium_headless_shell-1255`:
  - `/` → `Welcome. Choose your portal.` (`bodyLen: 523`)
  - `/admin/login` → `Staff sign in` (`bodyLen: 279`)
  - `/user/login` → `Welcome back` (`bodyLen: 248`)
  - `/clinical-review` → `Authentication Required` (`bodyLen: 769`)
  *(Note: unauthenticated SPA shell smoke test against static `dist/`; authenticated full-stack browser E2E requires live backend + Keycloak + PostgreSQL via Docker.)*

---

## 11. Independent Reviews

- **P6 Security Auditor (`security-auditor`):** **`PASS WITH CONDITIONS`** — 0 Critical, 0 High. Flagged 1 Medium (`V23` dual-role trigger scope) + 6 Low. Medium and attribution Low (#6) **remediated and PG19-verified in Iteration 2**; remaining Low items documented below.
- **P6 Independent Code Reviewer (`independent-code-reviewer`):** **`APPROVE WITH NOTES`** — 0 Blockers. All 4 Warnings (`AuthProvider` `cancelQueries()`, vacuous `'Withdraw sharing consent'` test, 2 stale test names) and Notes #5, #6, #9 **remediated and re-verified in Iteration 2**.

---

## 12. Remaining Risks & Open Conditions

1. **Docker/Testcontainers Spring Boot integration tests** (`M1C4`, `M3C`, `M5`, `V23` via JPA) remain unexecuted due to unavailable Docker daemon pipe inside the sandbox. **Classification:** Environment-blocked verification condition.
2. **P6B runtime bundle (28 files)** remains unprovisioned (P3.5 dependency). Live AI inference stays fail-closed (`MODEL_RUNTIME_NOT_PROVISIONED`). **Classification:** External provisioning dependency.
3. **Full authenticated browser E2E** (live Keycloak OIDC BFF + backend + PostgreSQL) remains unexecuted. **Classification:** Environment-blocked verification condition.
4. **Low hygiene follow-ups (non-blocking):**
   - `PatientPortalPage.tsx` still triggers one expected `403 LEGACY_PATIENT_SUMMARY_DISABLED` fetch on `Home`/`My recordings` when default-disabled (creates `DENY` audit noise; consider exposing a UI capability flag in P7).
   - `ClinicalWorkflowController` keeps `@RequestBody(required = false)` with service-level `400 OPTIMISTIC_LOCK_REQUIRED` rejection (safe at runtime; tighten OpenAPI `@NotNull` later if desired).
   - `ClinicalReportService.listReportsForSession` and `openAuthorizedPdfDownload` rely on controller `@PreAuthorize` + DB RLS without duplicated Java ownership check.
   - `LocalFilesystemBlobStorageAdapter.deleteCommittedBlob` swallows cleanup exceptions without logging; log key + exception class in future ops pass.
   - `ClinicalWorkflowService.toQueueItem` performs 2 queries per session row (N+1); `resubmitAfterCorrection` does not re-check assigned doctor eligibility.
   - `V15`–`V23` are currently uncommitted/untracked in Git, so Git alone cannot attest immutability until committed.

---

## 13. Git & Preservation Integrity

- **Branch:** `phase1/p1-foundation-remediation`
- **HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (unchanged; zero commits, pushes, merges, or rebases)
- **Preserved original branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (unchanged)
- **Staged files:** `0`
- **Modified tracked files:** `62` (all intentional uncommitted P1.2B–P6 changes)
- **Untracked files:** `236` *(prior to adding this report)*
- **Migrations:** `23` files (`V1`–`V23`); `V1`–`V14` tracked diff lines: **`0`**
- **Preservation archives:** `P1.0A_20261223_214405` (`SHA256SUMS.csv`: `431` lines) and `_quarantine_P1.0C_*` (`SHA256SUMS.csv`: `252` lines) untouched.
- **No modifications** to `I:\`, former project roots, `SOMNISENSE Basic`, simulator, model weights, or `frontend/package.json` / `package-lock.json`.

**Status: P6 complete (`PASS WITH CONDITIONS`). Stopping as instructed — P7 not started.**
