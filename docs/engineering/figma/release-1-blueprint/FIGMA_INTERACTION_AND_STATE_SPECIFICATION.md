# SOMNISENSE ADVANCED — Interaction & State Specification

**Source Baseline:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (+ local uncommitted working tree).  
**Global Error Handler:** `backend/src/main/java/com/somnisense/advanced/web/GlobalExceptionHandler.java:16-87`  
**Frontend Error Mapping:** `frontend/src/lib/api/errors.ts` (`ApiClientError`), `frontend/src/lib/api/csrf.ts` (`XSRF-TOKEN` → `X-XSRF-TOKEN`).

---

## 1. Universal Platform States (Apply Across Every Protected Screen)

| State | Trigger | Required UI Behavior | Source |
|---|---|---|---|
| **Initial Loading** | `isLoading === true` | `LoadingState` spinner + descriptive label (never show fake zeros or empty state while loading) | `components/ui/LoadingState.tsx` |
| **Unauthenticated / Session Expired (401)** | Missing/expired JWT or BFF session | Clear QueryCache/auth state, prompt redirect to `/admin/login` or `/user/login` (`UNAUTHORIZED_401` / `SESSION_EXPIRED`) | `types/api/index.ts:81-84`, `NotificationBellMenu.tsx:14` |
| **Account Pending / Suspended (403)** | `AccountLifecycleFilter` blocks non-`/auth/me`, non-`/auth/logout` requests | `AccountLifecycleErrorState` with explicit account status and sign-out action | `IdentityLifecycleService.java:523-532` |
| **Permission Denied (403)** | Role guard or `SessionAccessGuard` rejection | `ErrorState` (`FORBIDDEN_ROLE` or server `ProblemDetail`), no retry button for deterministic 403 | `AuditGovernancePanel.tsx:171`, `AdminGovernancePage.tsx:26` |
| **Network / Service Unavailable** | Fetch failure / `503` / FastAPI down | `ErrorState` with `onRetry`; never fabricate success or hide failure | `ErrorState.tsx`, `FastApiInferenceClient.java` |
| **Unhandled Server Error (500)** | `GlobalExceptionHandler` catch-all | `ErrorState` showing `INTERNAL_ERROR` + `"An unexpected internal error occurred."` *(Note: backend does NOT currently log stack trace — `BLK-03`!)* | `GlobalExceptionHandler.java:65-75` |
| **Optimistic-Lock Conflict (409)** | `CONCURRENT_WORKFLOW_CONFLICT` or `CONCURRENT_MODIFICATION` | Keep user aware, prompt `Refresh` to reload latest `workflowVersion` / `versionLock` before retrying | `ClinicalWorkflowService.java`, `ClinicalReportService.java` |
| **Route Crash** | Uncaught render error | `ErrorBoundary` (keyed by `location.pathname`) + `"Return to Overview"` | `AppShell.tsx:83-92` |
| **Router Error** | React Router loader/resolution throw | Root `errorElement` (`ROUTER_ERROR`) + `"Reload workspace"` | `routes.tsx:55-67` |

---

## 2. Screen-by-Screen State Matrix

| Screen | Loading | Empty | Populated | Validation Error | API/500 Error | 403 Denied | Conflict (409) | Partial / Degraded | Pending / Polling | Special State |
|---|---|---|---|---|---|---|---|---|---|---|
| SCR-01 `/` | Auth check | — | 2 portal cards | — | — | — | — | — | — | Auth redirect |
| SCR-02/03 Login | Button disabled | — | Portal card | Dev dialog fields | Dev token fail | — | — | Dev-only notice | OIDC redirect | Auth redirect |
| SCR-04 `/access-required` | — | — | Static notice | — | — | — | — | — | — | Return CTA |
| SCR-05 `/workspace` | `—` KPIs | — | Role-filtered KPIs + cards | — | Partial `N/A` + retry | Role-filtered | — | Runtime non-READY badge | — | Guided 9-step strip (researcher) |
| SCR-06 `/patients` | Directory + detail | No patients / filtered empty | Split directory + detail | Pseudonym / policy version | Error + retry | `system_admin`/patient denied | Duplicate pseudonym (`tenant_id`) | — | Saving/recording | Synthetic-excluded; consent withdraw confirm |
| SCR-07 `/recordings` | Skeleton/spinner | No studies / filtered empty | Card list | `CreateSessionDialog` fields | Error + retry | Clinician read-only banner | `PATIENT_COHORT_CONFLICT` / `MESA` hold | — | Creating | Idempotent session replay |
| SCR-08 `/recordings/:id` | Full-page load | Zero uploads | Full guided workspace | Client `fileInspector` ERRORs | Fail-closed lock on assets/readiness error | Owner-only write notice | Finalize/remap lock | `READY_WITH_WARNINGS` / partial batch upload | Uploading / finalizing | `NEEDS_MAPPING` modal; checksum mismatch; archived/failed lock; idempotent finalize |
| SCR-09 `/signal-quality` | Session + QC load | Zero assessments | Eligibility + quantiles table | — | **HTTP 500 `INTERNAL_ERROR` (`BLK-03`)** | Clinician read-only | — | Missing audio/SpO₂ | Running + Cancel button | `phase6b_qc_24_v1` display |
| SCR-10 `/inference-runs` | Detail + models + runs | No runs | Launch panel + run list + detail | Missing QC / invalid regime | Upstream inference error | Clinician read-only | Active run exists (`V5` unique index) | Bundle unverified / disabled | **Active polling** (`QUEUED`→`POSTPROCESSING`) | `COMPLETED`, `ABSTAINED_FULL`, `FAILED` (`errorCode`) |
| SCR-11 `/event-analysis` | Events + timeline load | No terminal runs / 0 events | Context + 1 Hz chart + table | Window bounds | Timeline slice error | `canReadSession` | — | Sync unverified disables chart | Active run unlock notice | `ABSTAINED_FULL` ("NOT negative!"); `FAILED` detail |
| SCR-12 `/clinical-review` | Table load | No matching filter | KPIs + queue table | — | Queue error / KPI `—` | Doctor vs. tracking | — | Summary unavailable | Refresh spinner | Dual-role union |
| SCR-13 `/clinical-review/:id` | Review load | No reports / 0 notes | Actions + editor + history + events | Blank note/conclusion/reason | Action alert banner | Role-gated actions | `workflowVersion` / `versionLock` 409 | `!aiInferenceAvailable` banner | Downloading PDF | Dirty draft reset; separate Approve vs Release |
| SCR-14 `/research` | Models load | Zero models | KPIs + contract table + cards | — | Probe unavailable | All 4 staff read | — | `MODEL_RUNTIME_NOT_PROVISIONED` | Refresh spinner | Read-only notice |
| SCR-15 `/patient-portal` | Consent + reports load | No released reports | 4 tabs + report cards | — | Consent check fail | Unlinked / withdrawn gate | — | Superseded prior version badge | PDF download spinner | 2-step consent withdraw confirm |
| SCR-16 `/admin` | Users/tenants/assignments/audit | Empty tables | 4 tabbed panels | Slug / issuer / subject | Mutation error state | `system_admin` only; **BLK-05** | `USER_ALREADY_EXISTS`, `LAST_ADMIN_LOCKOUT`, `SELF_SUSPENSION` | D2 unset `X-Tenant-ID` note | Action spinner | Self-protection locks |
| SCR-17 `/settings` | Account load | No memberships | Profile + tenant switcher | UUID regex | Error + retry | Patient simplified view | — | — | Refresh | Manual D2 bind (admin) |
| SCR-18 `/gateway-access` | Models probe | — | Session claims card | — | Probe error | Protected | — | — | Probe spinner | Diagnostic only |
| SCR-19 `/simulator` | *(Excluded)* | — | — | — | `501 SIMULATOR_SERVICE_DISABLED` | Researcher only | — | — | — | Optional / excluded |
| SCR-20 `*` | — | 404 `EmptyState` | — | — | — | — | — | — | — | Echoes pathname |

---

## 3. Critical Action & Confirmation Matrix

| UI Action | Role | API / Method | Preconditions | Confirmation Pattern | Resulting State | Failure Handling | Evidence |
|---|---|---|---|---|---|---|---|
| Register participant | Researcher / Clinician* | `POST /api/v1/patients` | Unique `(tenant_id, pseudonym)`; `ADV_SIM_*` ↔ `SYNTHETIC_SIM` | Form submit | Added & auto-selected | Inline error / 409 | `PatientController.java:50` |
| Grant / withdraw consent (staff) | Researcher / Clinician* | `POST /api/v1/patients/{id}/consent` | Non-synthetic patient; `policyVersion` 1–64 chars | Direct button | Appends immutable event | Inline error (`AccountLifecycleErrorState`) | `PatientController.java:94` |
| Self-withdraw consent (patient) | Patient | `POST /api/v1/patient/consent/withdraw` | Linked + `GRANTED` | **2-step inline confirmation** (`Withdraw` → `Confirm withdrawal`) | `WITHDRAWN`; reports immediately hidden | `AccountLifecycleErrorState` | `PatientConsentCard.tsx:148-174` |
| Create study | Researcher | `POST /api/v1/sessions` | `CONTRACT_A_RETROSPECTIVE`; duration `(0, 172800]`; non-`MESA` | `CreateSessionDialog` submit | `CREATED` / `DRAFT`; navigates to `/recordings/:id` | Dialog error (`COHORT_ON_HOLD`, `COHORT_PSEUDONYM_MISMATCH`) | `SessionController.java:58` |
| Upload batch (≤16 files) | Owner researcher | `POST .../assets/upload` | Not finalized; pre-multipart guard; stable `Idempotency-Key` | File drop / Upload button | Per-file `ACCEPTED` / `NEEDS_MAPPING` / `DUPLICATE_REPLAY` / `REJECTED` | Confirmed files retained; failed subset retryable w/ new key | `StudyAssetController.java:91` |
| Confirm / remap channel | Owner researcher | `POST .../assets/{vid}/mapping` | Not finalized; compatible format (`WAV`/`CSV`/`JSON`) | `GuidedMappingModal` submit | New immutable version created; prior preserved | Inline error; `Escape` blocked while pending | `GuidedMappingModal.tsx`, `StudyAssetService.java:441` |
| Submit study for processing | Owner researcher | `POST .../submit` | `canSubmitForProcessing === true` | Direct button | `clinicalWorkflowStatus=SUBMITTED_FOR_PROCESSING` | Inline alert | `StudyAssetController.java:142` |
| Finalize study | Owner researcher | `POST .../finalize` *(in `SimulatorController.java:34`)* | `StreamValidator` + overlap + `CONTRACT_A_RETROSPECTIVE` | **`FinalizeSessionDialog` (irreversible lock)** | `finalizedAt` set; assets frozen | Error stays inside dialog | `RecordingFinalizationService.java:68` |
| Run quality check | Owner researcher | `POST .../quality-check` | `finalizedAt != null`; inference enabled | Direct button + Cancel support | Persists `signal_quality_assessments`; `SYNC_AUDITED` | Error card (**T1 500 `INTERNAL_ERROR` — `BLK-03`**) | `SessionController.java:147` |
| Dispatch P6B inference | Owner researcher | `POST .../runs` | Live P6B ready; prior QC exists; no active run | **`InitiateInferenceDialog` confirmation** | `202` `QUEUED`; polls to terminal | Error inside dialog & panel | `SessionController.java:169` |
| Assign / revoke reviewer | Owner researcher | `PUT`/`DELETE .../assignments` | Target `ACTIVE` `clinician_reviewer` in tenant | Direct action | Assignment created/deleted | Inline error (`REVIEWER_NOT_ELIGIBLE`) | `SessionController.java:126,136` |
| Submit for doctor review | Owner researcher | `POST /clinical/.../submit-for-review` | Eligible doctor + `expectedWorkflowVersion` | Button + note/subject | `AWAITING_DOCTOR_REVIEW` + notifies doctor | Inline error / 409 | `ClinicalWorkflowController.java:62` |
| Return / Cancel / Reject / Revision | Doctor (Return/Reject) / Owner (Cancel) / Both (Revision) | `POST /clinical/...` | Mandatory non-blank `note` or `reason` + lock version | Disabled until note non-empty | State transition + immutable event + notification | Inline error / 409 | `ClinicalWorkflowController.java:86-128,186` |
| Approve report | Assigned doctor | `POST .../reports/{id}/approve` | Non-blank `clinicianConclusion` + `versionLock` + `workflowVersion` | Direct button (+ optional attestation) | `APPROVED`; dual PDFs committed atomically | Alert banner / 409 | `ClinicalReportService.java:306` |
| Release report to patient | Assigned doctor | `POST .../reports/{id}/release` | Report `APPROVED`; non-synthetic patient + lock versions | **Separate button from Approve** | `RELEASED`; notifies owner + consented patient | Alert banner / 409 | `ClinicalReportService.java:493` |
| Download PDF (clinician / patient) | Authorized role | `GET .../pdf` | `pdfAvailable=true` (+ patient consent/link/released) | Direct download | Binary stream (`nosniff`, `no-store`, `X-Content-SHA256`) | Inline alert | `ClinicalWorkflowController.java:212`, `PatientPortalController.java:99` |
| Revoke reviewer (from `/admin`) | `system_admin` | `DELETE /sessions/{id}/assignments/{sub}` | **Currently BROKEN — backend requires owner `researcher_analyst` (`BLK-05`)** | Direct button | **Fails 403 for pure `system_admin`** | ErrorState | `ReviewerOversightPanel.tsx:148`, `SessionAccessGuard.java:53` |
