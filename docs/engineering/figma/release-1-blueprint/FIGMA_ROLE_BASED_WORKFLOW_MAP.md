# SOMNISENSE ADVANCED — Role-Based Workflow Map

**Source Baseline:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (+ local uncommitted working tree)  
**Authorization Source:** `SecurityConfig.java`, `SessionAccessGuard.java:13-85`, `ClinicalWorkflowController.java`, `ClinicalWorkflowStateMachine.java:16-116`, `PatientController.java`, `PatientPortalController.java`, `GovernanceAdminController.java`, `RegistryAndAuditController.java`, `NotificationController.java`, `SimulatorController.java`, `DomainEnums.java:62-68`.

---

## 1. Platform vs. Tenant Role Model

| Role Identifier | Scope | Core Authority | Explicit Denials |
|---|---|---|---|
| `system_admin` | **Platform role** (`platform_roles`) | Pre-provision OIDC users, update user status, grant/revoke platform roles & tenant memberships, create/update tenant status, revoke user sessions, link/revoke 1:1 patient-user links (requires `X-Tenant-ID`), inspect tenant reviewer assignments (`patientPseudonym=null`), read audit logs (`/api/v1/audit-logs`), read model registry/readiness/contract. | Denied at HTTP layer on `/api/v1/patients/**`, `/api/v1/sessions/**`, `/api/v1/clinical/**`, `/api/v1/patient/**`, `/api/v1/notifications/**`. Cannot self-suspend, self-promote, or cause last-admin lockout. *(Note declared RLS defense-in-depth gap on 5 legacy tables in `BLK-05`.)* |
| `researcher_analyst` | **Tenant role** (`tenant_memberships`) | Manage tenant patients & `PORTAL_SUMMARY_READ` consent; create own sessions; upload/inspect/map/download asset versions; edit study metadata; submit readiness; finalize own sessions; trigger QC & inference runs; view own run provenance/events/timeline; manage reviewer assignments; submit/resubmit/cancel clinical review; request revision on approved/released; read own notifications & model registry. | Denied on other researchers' sessions, clinical review doctor actions (`start-review`, `return-for-correction`, `notes`, create/edit/approve/reject/release report), `/api/v1/admin/**`, `/api/v1/audit-logs`, `/api/v1/patient/**`. |
| `clinician_reviewer` | **Tenant role** (`tenant_memberships`) | Manage tenant patients & consent (Wait — `/api/v1/patients/**` allows both `researcher_analyst` and `clinician_reviewer`!); read **assigned** sessions, metadata, asset versions, downloads, readiness, QC history, runs, provenance, events, timeline; execute doctor clinical workflow (`start-review`, `return-for-correction`, `notes`, create/edit/approve/reject/release report, download clinician PDF, `request-revision`); read own notifications & model registry. | **CANNOT** create sessions, upload/map/download-write assets, edit metadata, submit study, finalize, trigger `quality-check`, dispatch inference runs, manage reviewer assignments, `submit-for-review`, `resubmit`, or `cancel-review` (`SessionAccessGuard.canModifySession` = owner `researcher_analyst` ONLY). Denied on `/api/v1/admin/**`, `/api/v1/audit-logs`, `/api/v1/patient/**`. |
| `ml_operator` | **Tenant role** (`tenant_memberships`) | **Read-only technical role:** `/workspace` (model KPIs), `/research` (`GET /api/v1/models`, `/models/active/runtime-readiness`, `/models/active/input-contract`), `/settings`, `/gateway-access`. | Denied on `/api/v1/patients/**`, `/api/v1/sessions/**`, `/api/v1/clinical/**`, `/api/v1/admin/**`, `/api/v1/audit-logs`, `/api/v1/patient/**`, `/api/v1/notifications/**`. Zero model write/train/upload/activate endpoints exist. |
| `patient` | **Tenant role** (`tenant_memberships`) | **Self-service read + consent withdraw:** `/patient-portal`, `/settings` (simplified view), `/gateway-access`; `GET /api/v1/patient/consent`, `POST /api/v1/patient/consent/withdraw`, `GET /api/v1/patient/reports`, `GET /api/v1/patient/reports/{reportId}`, `GET /api/v1/patient/reports/{reportId}/pdf`, own `RELEASED`-only notifications. | Denied on raw recordings, unapproved/unreleased reports, clinical notes, AI provenance/snapshots, researcher/doctor/admin workspaces, self-upload, and legacy AI summary (`403 LEGACY_PATIENT_SUMMARY_DISABLED` by default). Synthetic patients (`SYNTHETIC_SIM`/`ADV_SIM_*`) cannot be linked. |

---

## 2. Journey A — Researcher / Sleep-Study Operator (`researcher_analyst`)

```mermaid
flowchart LR
    P["1. Participant<br/>POST /patients"] --> C["2. Consent (if non-sim)<br/>POST /patients/:id/consent"]
    C --> S["3. New Study<br/>POST /sessions"]
    S --> M["4. Metadata (opt)<br/>PUT /sessions/:id/metadata"]
    M --> U["5. Multi-File Upload<br/>POST /assets/upload"]
    U --> Map["6. Mapping (if needed)<br/>POST /assets/:vid/mapping"]
    Map --> R["7. Readiness & Submit<br/>GET /readiness + POST /submit"]
    R --> F["8. Finalize (locks SHA)<br/>POST /sessions/:id/finalize"]
    F --> Q["9. Quality Check<br/>POST /quality-check<br/>(T1 500 BLOCKER)"]
    Q --> I["10. AI Inference Run<br/>POST /runs"]
    I --> Res["11. Results & Provenance<br/>GET /timeline, /events, /provenance"]
    Res --> Rev["12. Assign & Submit Review<br/>PUT /assignments + POST /submit-for-review"]
```

| Step | Screen | Exact API Call | Precondition / Guard | Key State Effect |
|---:|---|---|---|---|
| 1 | `/patients` | `POST /api/v1/patients` | `researcher_analyst` (or `clinician_reviewer`), tenant-scoped `(tenant_id, patient_pseudonym)` unique | Inserts `patients` row. Note: `ADV_SIM_*` requires `SYNTHETIC_SIM`. |
| 2 | `/patients` | `POST /api/v1/patients/{patientId}/consent` | Non-synthetic patient only | Appends `GRANTED`/`WITHDRAWN` to `patient_consent_events` (`PORTAL_SUMMARY_READ`). |
| 3 | `/recordings` (`CreateSessionDialog`) | `POST /api/v1/sessions` | `researcher_analyst` only; `CONTRACT_A_RETROSPECTIVE`; rejects `MESA` (`COHORT_ON_HOLD`), `duration in (0, 172800]`, `syncSlope in [0.1, 10.0]` | Creates `recording_sessions` (`lifecycleStatus=CREATED`, `clinicalWorkflowStatus=DRAFT`). |
| 4 | `/recordings/:sessionId` | `PUT /api/v1/sessions/{sessionId}/metadata` | `canModifySession` (owner, not finalized) | Updates `study_title`, `study_type`, timestamps, timezone, `device_metadata`, `study_notes`. |
| 5 | `/recordings/:sessionId` (`MultiFileUploadPanel`) | `POST /api/v1/sessions/{sessionId}/assets/upload` | `canModifySession` enforced pre-multipart by `StreamUploadAuthorizationFilter`; max 16 files; `Idempotency-Key` optional | Inspects bytes via `RecordingInspectorService`; stores immutable `study_asset_versions` (`is_current=true`); auto-maps or flags `NEEDS_MAPPING`. |
| 6 | `/recordings/:sessionId` (`GuidedMappingModal`) | `POST /api/v1/sessions/{sessionId}/assets/{assetVersionId}/mapping` | `canModifySession`; rejects `UNKNOWN`/`UNSUPPORTED`/`REJECTED` formats; session not finalized | Creates NEW immutable `study_asset_versions` row + appends `asset_mapping_decisions`. *(Caveat: positional col 0/1 downstream; `BLK-01`.)* |
| 7 | `/recordings/:sessionId` (`StudyReadinessPanel`) | `GET /api/v1/sessions/{sessionId}/readiness` → `POST /api/v1/sessions/{sessionId}/submit` | `canSubmitForProcessing=true` (both required WAV & SpO₂ mapped, zero ERROR findings, zero pending mappings, positive overlap) | Sets `clinicalWorkflowStatus=SUBMITTED_FOR_PROCESSING` (technical status unchanged). |
| 8 | `/recordings/:sessionId` (`FinalizeSessionDialog`) | `POST /api/v1/sessions/{sessionId}/finalize` *(in `SimulatorController.java:34`)* | `canModifySession`; `StreamValidator` passes; positive timeline overlap; optional simulator inspect if enabled | Sets `finalizedAt`; locks session assets via DB triggers; verifies `inputSnapshotSha256`. |
| 9 | `/signal-quality?sessionId=...` | `POST /api/v1/sessions/{sessionId}/quality-check` | `canModifySession`; `finalizedAt != null`; inference enabled; audio admission budget | Calls FastAPI `/internal/v1/quality-audit`; persists `signal_quality_assessments`; moves `CREATED`/`UPLOADING`/`STREAM_VALIDATED` → `SYNC_AUDITED`. **Unresolved 2026-12-28 T1 HTTP 500 (`BLK-03`).** |
| 10 | `/inference-runs?sessionId=...` | `POST /api/v1/sessions/{sessionId}/runs` | `canModifySession`; live P6B readiness `executionAllowed=true`; valid WAV+SpO₂; prior QC assessment exists (`QUALITY_ASSESSMENT_REQUIRED`); single active run index (`V5`) | Enqueues `prediction_runs` (`202`, `QUEUED`), pins `prediction_run_asset_inputs` (`V20`); worker acquires GPU lease (`V13`) and invokes FastAPI `/internal/v1/infer`. |
| 11 | `/event-analysis?sessionId=...` & `/inference-runs` | `GET .../runs/{runId}/events`, `/timeline`, `/provenance` | `canReadSession`; run terminal (`COMPLETED` or `ABSTAINED_FULL`) | Read-only display of event intervals, 1 Hz timeline traces, abstention mask, and pinned SHA-256 provenance. |
| 12 | `/recordings/:sessionId` / `/clinical-review/:sessionId` | `PUT /api/v1/sessions/{sessionId}/assignments` + `POST /api/v1/clinical/sessions/{sessionId}/submit-for-review` | `canManageAssignments` / `canModifySession`; target doctor must be `ACTIVE` with `ACTIVE` `clinician_reviewer` membership in tenant | Assigns reviewer; transitions `clinicalWorkflowStatus` → `AWAITING_DOCTOR_REVIEW`; notifies doctor. |

**Correction / Cancellation / Revision Loop (Researcher Owner):**
- If doctor returns study (`RETURNED_FOR_CORRECTION`) or rejects (`REJECTED`), owner may `POST .../resubmit` (records `RESUBMITTED` event, returns to `AWAITING_DOCTOR_REVIEW`).
- From `AWAITING_DOCTOR_REVIEW` or `RESUBMITTED`, owner may `POST .../cancel-review` (non-blank note required) → `CANCELLED`.
- From `APPROVED` or `RELEASED`, owner (or assigned doctor) may `POST .../request-revision` (non-blank note required) → `AWAITING_DOCTOR_REVIEW` (prior reports stay immutable).

---

## 3. Journey B — Clinician / Doctor (`clinician_reviewer`)

```mermaid
stateDiagram-v2
    [*] --> AWAITING_DOCTOR_REVIEW: Researcher submits
    AWAITING_DOCTOR_REVIEW --> UNDER_REVIEW: Doctor start-review
    UNDER_REVIEW --> RETURNED_FOR_CORRECTION: Doctor return (note req)
    RETURNED_FOR_CORRECTION --> AWAITING_DOCTOR_REVIEW: Owner resubmit
    UNDER_REVIEW --> REJECTED: Doctor reject (reason req)
    REJECTED --> AWAITING_DOCTOR_REVIEW: Owner resubmit
    AWAITING_DOCTOR_REVIEW --> CANCELLED: Owner cancel (note req)
    UNDER_REVIEW --> APPROVED: Doctor approve (conclusion req + dual PDF)
    APPROVED --> RELEASED: Doctor separate release (non-sim only)
    APPROVED --> AWAITING_DOCTOR_REVIEW: Request revision (note req)
    RELEASED --> AWAITING_DOCTOR_REVIEW: Request revision (note req)
```

| Step | Screen | API Call | Guard / Constraint |
|---:|---|---|---|
| 1 | `/clinical-review` | `GET /api/v1/clinical/queue?status=...` | Returns assigned studies only for pure `clinician_reviewer` |
| 2 | `/clinical-review/:sessionId` | `GET /api/v1/clinical/sessions/{sessionId}/review` | `canReadSession` |
| 3 | `/recordings/:sessionId`, `/signal-quality`, `/inference-runs`, `/event-analysis` | `GET` read endpoints only | Read-only evidence inspection; **no upload/finalize/QC/infer write controls** |
| 4 | `/clinical-review/:sessionId` | `POST /api/v1/clinical/sessions/{sessionId}/start-review` | Assigned `clinician_reviewer` + `expectedWorkflowVersion` |
| 5 | `/clinical-review/:sessionId` | `POST /api/v1/clinical/sessions/{sessionId}/notes` | Assigned `clinician_reviewer` (private clinical review event in any state) |
| 6 | `/clinical-review/:sessionId` | `POST .../reports` (create) or `PUT .../reports/{reportId}` (edit) | Assigned `clinician_reviewer`; editable only in `DRAFT`/`UNDER_REVIEW`; `expectedVersionLock` required on update |
| 7 | `/clinical-review/:sessionId` | `POST .../reports/{reportId}/approve` | Assigned `clinician_reviewer`; non-blank `clinicianConclusion`; generates & locks **both** clinician PDF + patient-safe PDF (`reportSha256`) |
| 8 | `/clinical-review/:sessionId` | `POST .../reports/{reportId}/reject` | Assigned `clinician_reviewer`; mandatory `reason` + locks |
| 9 | `/clinical-review/:sessionId` | `POST .../reports/{reportId}/release` | **Separate release gate**; `APPROVED` report + non-synthetic portal-eligible patient; notifies owner & consented linked patient via V25 SECURITY DEFINER lookup |
| 10 | `/clinical-review/:sessionId` | `GET .../reports/{reportId}/pdf` | `canReadSession` (streams clinician PDF with `X-Content-SHA256`) |

*Important:* Successful AI inference **never** creates, approves, or releases a clinical report.

---

## 4. Journey C — Platform Administrator (`system_admin`)

| Capability | Backend API | Visible UI in `/admin` (or `/patients`) | Status / Gap |
|---|---|---|---|
| List & inspect users | `GET /api/v1/admin/users`, `GET /api/v1/admin/users/{userId}` | `/admin` → `Users & Roles` tab | **Implemented** |
| Pre-provision OIDC user (`PENDING_ACTIVATION`) | `POST /api/v1/admin/users` | `/admin` → `Users & Roles` tab | **Implemented** |
| Activate / suspend user | `PATCH /api/v1/admin/users/{userId}/status` | `/admin` → `Users & Roles` tab | **Implemented** |
| Grant / revoke platform role (`system_admin`) | `PUT`/`DELETE /api/v1/admin/users/{userId}/platform-roles/{roleName}` | `/admin` → `Users & Roles` tab | **Implemented** |
| Grant / revoke tenant membership | `PUT`/`DELETE /api/v1/admin/tenants/{tenantId}/memberships...` | `/admin` → `Users & Roles` tab | **Implemented** |
| Update membership status (`ACTIVE`/`SUSPENDED`) | `PATCH .../memberships/{userId}/{tenantRole}/status` | Not exposed in `UserGovernancePanel` | **Backend-only (`BLK-10`)** |
| Force-revoke user sessions | `POST /api/v1/admin/users/{userId}/sessions/revoke` | Not exposed in `UserGovernancePanel` | **Backend-only (`BLK-10`)** |
| List & create tenants + bind active `X-Tenant-ID` | `GET`/`POST /api/v1/admin/tenants` | `/admin` → `Tenants` tab & `/settings` | **Implemented** |
| Suspend / activate tenant | `PATCH /api/v1/admin/tenants/{tenantId}/status` | Not exposed in `TenantGovernancePanel` | **Backend-only (`BLK-10`)** |
| List & revoke reviewer delegations (`X-Tenant-ID`) | `GET /api/v1/admin/assignments`, `DELETE /api/v1/sessions/{id}/assignments/{sub}` | `/admin` → `Reviewer Oversight` tab | **Partial** — `patientPseudonym` is `null`; **revoke button calls `DELETE /sessions/.../assignments/...` which requires `canManageAssignments` (owner `researcher_analyst` ONLY!) — `system_admin` gets 403!** *(NEW source mismatch — `BLK-05`!)* |
| Link / revoke 1:1 patient-user links (`X-Tenant-ID`) | `GET /api/v1/admin/patient-links`, `GET`/`PUT`/`DELETE /api/v1/admin/patients/{id}/user-links...` | Mounted **inside `/patients`**, which pure `system_admin` **cannot open!** | **Route-guard mismatch (`BLK-05`)** |
| Read filterable audit logs | `GET /api/v1/audit-logs` | `/admin` → `Audit Logs` tab | **Implemented** (`limit` clamped `1..500`) |

---

## 5. Journey D — ML Operator (`ml_operator`)

1. Sign in via `/admin/login` → redirected to `/workspace`.
2. Dashboard shows only `Research models` KPI card + `P6B Runtime` badge + shortcut to `/research`.
3. Open `/research`:
   - `GET /api/v1/models` (registered model tags, architectures, calibration kinds, bundle/calibrator SHA-256).
   - `GET /api/v1/models/active/runtime-readiness` (live probe: `READY`, `MODEL_RUNTIME_NOT_PROVISIONED`, `RUNTIME_BUNDLE_UNVERIFIED`, `INFERENCE_SERVICE_DISABLED`).
   - `GET /api/v1/models/active/input-contract` (exact modalities: WAV required, SpO₂ required, HR accepted-unused, Annotations optional-unused).
4. **Explicitly read-only:** no training, tuning, weight upload, bundle activation, or participant/session/clinical access.

---

## 6. Journey E — Participant / Patient (`patient`)

1. Sign in via `/user/login` → redirected to `/patient-portal`.
2. **Home tab:** summary tiles (`Released reports`, `Sharing consent`, `Account link`), unlinked notice if `!consent.linked`, shortcut to `My Reports`, and embedded `PatientConsentCard`.
3. **My Reports tab:** calls `GET /api/v1/patient/reports` **only when** `linked === true && effectiveStatus === 'GRANTED'`; renders patient-safe fields (`reportTitle`, `studyTitle`, `versionNumber`, `patientFacingSummary`, `clinicianConclusion`, `recommendations`, `approvedBySubject`, `releasedBySubject`, `pdfSha256`) and `Download PDF` (`GET /api/v1/patient/reports/{reportId}/pdf`).
4. **My Participation tab:** static explanation + link status + consent status + link to `/settings`.
5. **Consent & Privacy tab:** `PatientConsentCard` with two-step withdrawal confirmation (`POST /api/v1/patient/consent/withdraw`). No self-grant exists (grant requires staff via `/api/v1/patients/{id}/consent`).
6. **My Profile (`/settings`):** simplified card showing `displayName` and `accountStatus` only.
7. **Legacy summary:** `GET /api/v1/patient/summary` & `/summary/sessions/{id}` return `403 LEGACY_PATIENT_SUMMARY_DISABLED` by default. (`PatientSummarySection.tsx` exists on disk but is no longer mounted in `PatientPortalPage.tsx`.)
