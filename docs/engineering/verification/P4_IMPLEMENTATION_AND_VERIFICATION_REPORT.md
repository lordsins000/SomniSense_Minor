# SOMNISENSE ADVANCED — P4 Implementation & Verification Report

**Clinical Workflow, Doctor Review, Versioned Reporting, Controlled Patient Release & Notifications**

- **Date:** 2026-12-24
- **Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`
- **Branch:** `phase1/p1-foundation-remediation`
- **HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`
- **Original Preserved Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792`
- **Overall Verdict:** **`PASS WITH CONDITIONS`** *(see Sections 8, 9, and 11 — implementation is complete and verified against offline unit suites and isolated PostgreSQL 19 `V1`–`V22`, while live P6B AI inference, frontend runtime build/Vitest, Docker/Testcontainers Spring integration tests, and Project Lead disposition of legacy `/api/v1/patient/summary` remain open)*

> **Important Distinction:** This report certifies **P4 application workflow implementation** using synthetic test fixtures only. It does **not** certify live P6B model inference, clinical efficacy, or medical regulatory validation.

---

## 1. Implemented Functionality

- **Separate clinical workflow state machine** (`ClinicalWorkflowStateMachine.java`) decoupled from technical ingestion (`SessionLifecycleStatus`) and AI processing (`PredictionRun.JobStatus`). AI completion never approves or releases a clinical report.
  - Lifecycle: `DRAFT / UPLOADED / SUBMITTED_FOR_PROCESSING` → `AWAITING_DOCTOR_REVIEW` → `UNDER_REVIEW` (legacy `IN_REVIEW` normalized) → `RETURNED_FOR_CORRECTION` → `RESUBMITTED` → `AWAITING_DOCTOR_REVIEW`, or `APPROVED` → `RELEASED`, plus `REJECTED`, `CANCELLED`, and `APPROVED / RELEASED` → `AWAITING_DOCTOR_REVIEW` revision cycles.
- **Doctor review queue & study review detail** (`ClinicalWorkflowService.java`):
  - Role-scoped queue (`/api/v1/clinical/queue`) with normalized workflow status filtering.
  - Reviewer eligibility validated via `IdentityLifecycleService.requireEligibleReviewerInTenant(...)` before assignment, transition, or notification emission.
  - Append-only clinical notes and transition audit trail (`clinical_review_events`).
  - Optimistic concurrency checks (`workflow_version`, `version_lock`).
- **Versioned clinical reports & deterministic PDF 1.4 generation** (`ClinicalReportService.java`, `ClinicalReportPdfGenerator.java`):
  - Zero external dependencies; pure-Java deterministic PDF 1.4 renderer (`Locale.ROOT`, exact `xref` byte offsets, tab sanitization, `MAX_CHARS_BODY=76`).
  - Strict separation between clinician-entered conclusions and optional model-generated research provenance (`aiOutputSnapshot` is nullable; zero invented findings when P6B is unavailable).
  - **Dedicated patient-safe PDF** (`generatePatientSafePdf`, stored separately under `patient_pdf_*`) omits `clinicalIndication`, `studyFindingsNotes`, `aiReviewDisposition`, AI provenance, asset manifests, and `approvalAttestation`.
  - Unambiguous length-prefixed canonical SHA-256 (`v2`) covering identity, provenance, clinician fields, `patientPseudonym`, `studyTitle`, `recordingStartedAt`, `approver`, `approvedAt`, and `approvalAttestation`.
  - Atomic staging/promotion of both clinician and patient-safe PDFs via `BlobStoragePort` with dual rollback cleanup on DB persistence failure.
  - Immutable `APPROVED`, `RELEASED`, and `REJECTED` versions; corrections create new versions.
- **Controlled patient release & retrieval** (`/api/v1/patient/reports/**`):
  - Explicit doctor-only release gated on `APPROVED`, current version, and non-synthetic cohort (`SYNTHETIC_SIM` / `ADV_SIM_*` blocked).
  - Patient retrieval uses `REPEATABLE READ` MVCC snapshot + `ROLE_portal_summary_reader`, requires active account/tenant/membership/1:1 link/`PORTAL_SUMMARY_READ` consent, and returns uniform `404 REPORT_NOT_FOUND` for unknown, cross-patient, draft, approved-unreleased, or rejected report IDs.
  - Patient PDF download streams strictly the patient-safe PDF (`Cache-Control: no-store`, `X-Content-Type-Options: nosniff`, `X-Content-SHA256`).
- **In-app workflow notifications** (`WorkflowNotificationService.java`, `NotificationController.java`):
  - Tenant-scoped, recipient- and role-isolated notifications for submission, return, resubmission, rejection, cancellation, approval, release, and revision requests.
  - Generic, non-sensitive notification text (zero clinical conclusions, pseudonyms, or AI metrics).
  - Patient `REPORT_RELEASED` notification gated on active `PORTAL_SUMMARY_READ == GRANTED` consent; DB check + RLS strictly forbid non-`REPORT_RELEASED` notifications for patients.
  - `system_admin` has **zero** access to clinical review, reports, events, or workflow notifications.
- **Cross-phase workflow protection** (`StudyAssetService.java`):
  - `submitStudyForProcessing` rejects resetting `clinical_workflow_status` outside `{DRAFT, UPLOADED, SUBMITTED_FOR_PROCESSING}` with `409 CLINICAL_WORKFLOW_ALREADY_ACTIVE`.

---

## 2. Architecture & Database Changes

- **Additive schema only** — zero edits to tracked migrations `V1`–`V14` (`git diff -- backend/src/main/resources/db/migration/` = `0` lines); `V15`–`V20` preserved untouched in the working tree.
- **New tables (all `ENABLE` + `FORCE ROW LEVEL SECURITY` + `RESTRICTIVE` tenant isolation):**
  - `public.clinical_reports` (versioned reports, immutable triggers, composite FKs, clinician + patient-safe PDF metadata)
  - `public.clinical_review_events` (append-only immutable audit trail; `somnisense_app` lacks `UPDATE`/`DELETE` grant)
  - `public.workflow_notifications` (recipient-isolated, `read_at` write-once, patient `REPORT_RELEASED`-only invariant)
- **Extensions to `public.recording_sessions`:**
  - Extended `chk_rs_clinical_workflow_status` constraint.
  - Added `workflow_version`, `clinical_review_submitted_at`, `clinical_review_submitted_by`, `clinical_assigned_doctor_subject`, `clinical_status_updated_at`, `clinical_status_updated_by`.
  - Added `recording_sessions_update_clinician_workflow` RLS policy paired with `BEFORE UPDATE` column-guard trigger `trg_rs_clinician_column_guards`.
- **Pool-size-1 safety:** `auditService.recordIndependent(...)` calls hoisted outside `readTx` in `ClinicalWorkflowService` and `ClinicalReportService`; `requireEligibleReviewerInTenant(...)` hoisted outside `writeTx` in `ClinicalWorkflowService.submitForDoctorReview`.

---

## 3. New Flyway Migrations

| Migration | Purpose |
|---|---|
| `V21__p4_clinical_workflow_reporting_and_notifications.sql` | Clinical workflow constraint/columns, `clinical_reports`, `clinical_review_events`, `workflow_notifications`, immutability triggers, and `ENABLE`/`FORCE` RLS policies |
| `V22__p4_hardening_patient_pdf_and_rls_guards.sql` | Dedicated `patient_pdf_*` columns, `BEFORE INSERT` initial-status guard on `clinical_reports`, tightened immutability trigger across `RELEASED`/`APPROVED`/`REJECTED`, `ROLE_clinician_reviewer` column-guard trigger + tightened `recording_sessions` RLS, and `workflow_notifications` `AND` + `RELEASED`-report RLS hardening |

---

## 4. API & Frontend Changes

### New Backend Files (17)
- **Domain:** `ClinicalReportEntity.java`, `ClinicalReviewEventEntity.java`, `WorkflowNotificationEntity.java`
- **Repositories:** `ClinicalReportRepository.java`, `ClinicalReviewEventRepository.java`, `WorkflowNotificationRepository.java`
- **Services:** `ClinicalWorkflowStateMachine.java`, `ClinicalWorkflowService.java`, `ClinicalReportService.java`, `ClinicalReportPdfGenerator.java`, `WorkflowNotificationService.java`
- **Web:** `P4Dtos.java`, `ClinicalWorkflowController.java`, `NotificationController.java`
- **Migrations:** `V21__p4_clinical_workflow_reporting_and_notifications.sql`, `V22__p4_hardening_patient_pdf_and_rls_guards.sql`
- **Tests:** `P4ClinicalWorkflowAndReportingTest.java`

### Modified Backend Files
- `DomainEnums.java`, `RecordingSessionEntity.java`, `PatientPortalController.java` (additive `/api/v1/patient/reports/**`), `StudyAssetService.java` (workflow-reset guard)

### Key Endpoints
- `GET /api/v1/clinical/queue`
- `GET /api/v1/clinical/sessions/{sessionId}/review`
- `POST /api/v1/clinical/sessions/{sessionId}/{submit-for-review|start-review|return-for-correction|resubmit|cancel-review|request-revision|notes}`
- `GET /api/v1/clinical/sessions/{sessionId}/reports`
- `POST /api/v1/clinical/sessions/{sessionId}/reports`
- `PUT /api/v1/clinical/sessions/{sessionId}/reports/{reportId}`
- `POST /api/v1/clinical/sessions/{sessionId}/reports/{reportId}/{approve|reject|release}`
- `GET /api/v1/clinical/sessions/{sessionId}/reports/{reportId}/pdf`
- `GET /api/v1/patient/reports`, `GET /api/v1/patient/reports/{reportId}`, `GET /api/v1/patient/reports/{reportId}/pdf`
- `GET /api/v1/notifications`, `GET /api/v1/notifications/unread-count`, `POST /api/v1/notifications/{notificationId}/read`

### Frontend Files
- **New (8):** `frontend/src/types/api/p4.ts`, `frontend/src/lib/api/p4Client.ts`, `frontend/src/hooks/useClinicalWorkflow.ts`, `frontend/src/components/clinical/WorkflowStatusBadge.tsx`, `frontend/src/components/clinical/NotificationBellMenu.tsx`, `frontend/src/components/portal/PatientReleasedReportsSection.tsx`, `frontend/src/pages/clinical/ClinicalReviewQueuePage.tsx`, `frontend/src/pages/clinical/ClinicalStudyReviewPage.tsx`
- **Modified:** `frontend/src/types/api/p2.ts` (added 5 P4 `ClinicalWorkflowStatus` literals), `frontend/src/pages/lazyPages.tsx`, `frontend/src/app/routes.tsx`, `frontend/src/config/navigation.ts`, `frontend/src/components/layout/TopHeader.tsx`, `frontend/src/pages/portal/PatientPortalPage.tsx` (`"My reports"` renders strictly `PatientReleasedReportsSection` with link/consent loading/error handling)
- **Post-review fix applied:** Moved `useEffect` above the early `if (!eligible) return null;` return in `NotificationBellMenu.tsx` (Rules of Hooks fix `R1`) and passed `consentError={consentQuery.isError}` from `PatientPortalPage.tsx` to `PatientReleasedReportsSection.tsx`.

---

## 5. Clinical Workflow Verification

- State-machine transition matrix, role-based `allowedActions`, AI-vs-approval separation, and revision/resubmission audit sequences passed in `P4ClinicalWorkflowAndReportingTest`.
- PDF 1.4 byte-for-byte determinism, `%PDF-1.4` header, exact `xref` offset, `%%EOF`, escaping, and patient-safe redaction verified in unit test.
- Isolated `V1`–`V22` PostgreSQL 19 verification confirmed `DRAFT` → `APPROVED` → `RELEASED` lifecycle, immutable triggers, and RLS behavior end-to-end.

---

## 6. Security & Tenant-Isolation Results (Isolated PostgreSQL 19, `V1`–`V22`)

Executed as `somnisense_migrator` (migrations) and `somnisense_app` (`NOBYPASSRLS`, assertions) against a fresh isolated PG19 cluster (`task-1437`):

- `clinical_reports:true:true`, `clinical_review_events:true:true`, `workflow_notifications:true:true` (`ENABLE` + `FORCE RLS`).
- `ALL_16_P4_V21_V22_RLS_AND_IMMUTABILITY_CHECKS_PASSED` / `P4_V21_PG19_UPGRADE_AND_RLS_VERIFIED=PASS`:
  1. `ROLE_system_admin` sees `0` rows on all 3 P4 tables.
  2. `ROLE_patient` sees only own `RELEASED` report (`1` row; approved-unreleased and other-patient excluded) and own `REPORT_RELEASED` notification.
  3. `ROLE_portal_summary_reader` enforces identical `RELEASED`-only linked-patient RLS.
  4. Assigned `ROLE_clinician_reviewer` sees assigned reports (`3`) and own notifications (`1`).
  5. Unassigned `ROLE_clinician_reviewer` sees `0` rows.
  6. Cross-tenant `ROLE_clinician_reviewer` sees `0` rows.
  7–9. `RELEASED`/`APPROVED` report mutation and `is_current_version: false -> true` resurrection rejected (`55000`).
  10. `clinical_review_events` `UPDATE` rejected (`42501` privilege + trigger defense-in-depth).
  11. `workflow_notifications` message mutation and second `read_at` write rejected (`55000`).
  12. Patient non-`REPORT_RELEASED` notification rejected (`42501` RLS + `23514` check constraint).
  13. Direct `APPROVED` `INSERT` rejected by `V22` `BEFORE INSERT` trigger (`23514`).
  14. `ROLE_clinician_reviewer` mutation of `duration_seconds` on `recording_sessions` rejected by `V22` column guard (`42501`).
  15. `ROLE_clinician_reviewer` `REPORT_RELEASED` notification referencing unreleased `APPROVED` report rejected (`42501`).
  16. Colliding `oidc_subject` with wrong `user_id` sees `0` patient notifications (`AND` check).

---

## 7. Test Results

### Offline Backend Unit Suites — `152/152 PASS` (`0` failures, `0` errors, `0` skipped)
Command (with JDK 25 Mockito agent):
`.\mvnw.cmd -o "-DargLine=-javaagent:C:\Users\LORD\.m2\repository\org\mockito\mockito-core\5.24.0\mockito-core-5.24.0.jar" "-Dtest=<22 suites>" test` (`task-1432`, `BUILD SUCCESS` in `18.726 s`):

| Test Suite | Passed |
|---|---:|
| `ActuatorHealthConfigurationTest` | `3` |
| `DatabaseStartupSafetyTest` | `16` |
| `FilesystemBlobStorageContractTest` | `5` |
| `M1C5UnitHardeningTest` | `5` |
| `M4ProvisioningValidationUnitTest` | `1` |
| `M5PatientBackendUnitTest` | `3` |
| `M5Stage3BDurableQueueUnitTest` | `3` |
| `M5Stage3CGpuLeaseUnitTest` | `4` |
| `OperationalMetricsTest` | `2` |
| `P0New9CoalescingUnitTest` | `7` |
| `P13IdentityRbacAndPatientDomainTest` | `10` |
| `P1ContractRemediationUnitTest` | `4` |
| `P2QdReadinessAndRecoveryUnitTest` | `3` |
| `P2StudyUploadAndVersioningTest` | `13` |
| `P3AssetToInferenceBridgeTest` | `5` |
| `P4ClinicalWorkflowAndReportingTest` | `6` |
| `RequestCorrelationTest` | `1` |
| `SecurityConfigFailClosedTest` | `8` |
| `InferenceRetryPolicyTest` | `39` |
| `ArtifactReconciliationDryRunQualificationTest` | `8` |
| `AtomicFilesystemPromotionTest` | `5` |
| `TelemetryLogObservabilityTest` | `1` |
| **Total (22 suites)** | **`152`** |

### Not Executed (Environment Constraints)
- **Frontend `tsc`, ESLint, Vitest, Playwright, Vite build:** `frontend/node_modules` is absent locally (no network installs authorized).
- **Spring Boot / Testcontainers `*IntegrationTest` suites:** Docker unavailable inside sandbox.
- **Live P6B inference:** blocked by missing 28-file runtime bundle (Section 11).

---

## 8. QA & Independent Reviewer Verdicts (2-Iteration Cap)

- **P4 Security Auditor (`4c248063-3ad3-43ba-ba33-e5778dce9cea`):**
  - Iteration 1: `BLOCKED` (`H-1`, `H-2`, `H-3`, `M-1`–`M-4`, `L-1`–`L-3`).
  - Iteration 2 (after `V22` & code hardening): **`PASS WITH CONDITIONS`** — `H-1`, `H-2`, `M-1`–`M-4`, `W6`, `W3` **verified CLOSED**; residual condition `H-3` (legacy `/api/v1/patient/summary`, Section 9).
- **P4 Independent Code Reviewer (`b795b3d3-99ad-47b2-93ce-a0cedf82cef6`):**
  - Iteration 1: `REQUEST CHANGES` (`E1`–`E6`, `W1`–`W9`, `I1`–`I3`).
  - Iteration 2: All prior `ERROR`s `E1`–`E6` and `W1`/`W3`/`W4`/`W5`/`W6`/`W7`/`I1`/`I2` **verified CLOSED**; caught 1 new hook-order regression (`R1`: `useEffect` after early return in `NotificationBellMenu.tsx`) plus `consentError` prop gap in `PatientReleasedReportsSection.tsx`. **Both fixed immediately post-review** (not re-submitted due to the 2-iteration cap; verified by direct source inspection, runtime frontend execution still blocked by absent `node_modules`).

---

## 9. Remaining Defects, Open Conditions & Limitations

1. **Condition `H-3` (Open Project Lead Decision — Legacy `F-002` / `F-024`):** Legacy `GET /api/v1/patient/summary` and `/summary/sessions/{sessionId}` remain intentionally untouched so `M5PatientBackendUnitTest` stays green. `PatientPortalPage` `"My reports"` tab renders exclusively doctor-released reports (`PatientReleasedReportsSection`), while `Home` and `My recordings` still surface legacy non-clinical summaries. Obtain Project Lead approval to deprecate/gate legacy `/summary` before production patient-portal launch.
2. **Non-blocking backlog items:**
   - Optional optimistic-lock tokens (`W2`): `expectedWorkflowVersion` / `expectedVersionLock` remain nullable when omitted by callers.
   - Dual-role users (`L-2` / `W8`): users holding both `clinician_reviewer` and `researcher_analyst` currently see assigned-only queue entries and highest-precedence-role notifications.
   - `V22` minor polish: lock `released_by_subject`/`released_at` when `NEW.report_status = 'APPROVED'`, lock `clinical_review_submitted_*` for `clinician_reviewer`, add composite `(session_id, patient_id, tenant_id)` FK on `clinical_reports`, and fail closed in Java if `role == patient && userId == null`.
   - `ClinicalStudyReviewPage`: add `predictionRunId` selector dropdown when `predictionRunCount > 0`.
   - `ClinicalWorkflowService.listReviewQueue`: optimize per-session N+1 queries.
   - `ClinicalReportPdfGenerator`: add WinAnsi Latin-1 support / proportional glyph-width wrapping for non-ASCII or very wide lines.
   - `NotificationBellMenu`: add outside-click dismissal.
   - Add dedicated frontend Vitest tests and Spring Boot pool-size-1 / MockMvc integration tests once `node_modules` and Docker are available.
   - `R1` post-review fix in `NotificationBellMenu.tsx` has not been re-verified by `eslint`/`tsc` due to absent `node_modules`.

---

## 10. Git & Preservation Integrity

- **Branch:** `phase1/p1-foundation-remediation` (unchanged)
- **HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (unchanged)
- **Original branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (unchanged)
- **Staged:** `0`
- **Modified tracked:** `50` (46 prior + `PatientPortalController.java`, `TopHeader.tsx`, `PatientPortalPage.tsx`, `lazyPages.tsx`)
- **Untracked:** `231` (`205` prior + `25` new P4 files + this report; `docs/README.md` already untracked and updated in place)
- **Tracked migrations diff (`V1`–`V14`):** `0` lines changed
- **Preservation archives:** Intact (`P1.0A` manifest `431` lines = header + `430` entries; `P1.0C` quarantine manifest `252` lines = header + `251` entries)
- **Root Markdown files:** Only `AGENTS.md`, `AUDIT_REPORT.md`, and `README.md` (zero arbitrary root reports created)
- **Commits / pushes / merges / remote changes:** None

---

## 11. P3.5 Dependency Limitations

- The Python 3.12.16 inference environment (`inference_service\.venv`, 69 packages offline, CUDA/CPU verified) is ready per [`P3.5_ENVIRONMENT_REMEDIATION_REPORT.md`](P3.5_ENVIRONMENT_REMEDIATION_REPORT.md).
- However, the **authoritative 28-file P6B runtime bundle** (`P6B_Hardened6B_DualPath_PlattCal_v1` v1.0.0) remains absent from the approved workspace (`I:\` access prohibited).
- Accordingly, P4 operates cleanly without live AI inference (`aiInferenceAvailable = false`, explicit `MODEL_RUNTIME_NOT_PROVISIONED` notice shown in the review UI, nullable `prediction_run_id` / `ai_output_snapshot_json`), preserving the exact integration boundary for later P3.5 bundle provisioning.
