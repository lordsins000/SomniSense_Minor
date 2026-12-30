# SOMNISENSE ADVANCED — Field & Component Catalog

**Source Baseline:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (+ local uncommitted working tree).  
**TypeScript Sources:** `frontend/src/types/api/index.ts`, `p2.ts`, `p4.ts`.  
**Database Mapping Sources:** JPA entities (`backend/src/main/java/com/somnisense/advanced/domain/*.java`) & Flyway `V1`–`V25` (declared schema files only — not live DB verified).

---

## 1. Field Persistence Classification Legend

- **`PERSISTED`** — stored directly in a PostgreSQL column (declared in `V1`–`V25`).
- **`IMMUTABLE`** — persisted column enforced `updatable=false` and/or DB trigger-locked.
- **`COMPUTED`** — calculated at request time from persisted records or live probes.
- **`DTO_ONLY`** — present on API JSON response only; zero backing DB column.
- **`BACKEND_HIDDEN`** — stored in DB (e.g., internal `storage_uri`, `patient_pdf_storage_uri`) and **never** sent to the browser.

---

## 2. Core Domain DTO-to-Database Dictionary

### 2.1 Identity & Governance (`UserAccountDetailResponse`, `TenantResponse`, `TenantMembershipResponse`, `AdminPatientUserLinkDetailResponse`)
| API Property | Type | Backing Table.Column | Classification | Exposure / Notes |
|---|---|---|---|---|
| `userId` | `UUID` | `users.user_id` | `PERSISTED` (PK) | Admin & `/auth/me` |
| `oidcIssuer` | `string` | `users.oidc_issuer` | `IMMUTABLE` | Composite unique w/ `oidc_subject` |
| `oidcSubject` | `string` | `users.oidc_subject` | `IMMUTABLE` | Used as `actor_subject` / `owner_subject` |
| `displayName` | `string \| null` | `users.display_name` | `PERSISTED` | Shown in header & patient profile |
| `accountStatus` | `PENDING_ACTIVATION \| ACTIVE \| SUSPENDED` | `users.account_status` | `PERSISTED` | Enforced by `AccountLifecycleFilter` |
| `platformRoles` | `string[]` | `platform_roles.role_name` | `PERSISTED` | Currently `system_admin` only |
| `tenantMemberships` | `TenantMembershipSummary[]` | `tenant_memberships.*` | `PERSISTED` | `tenantRole`: `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `patient` |
| `tenantId` | `UUID` | `tenants.tenant_id` | `PERSISTED` (PK) | Bound via `X-Tenant-ID` |
| `tenantSlug` | `string` | `tenants.tenant_slug` | `PERSISTED` (Unique) | `^[a-z0-9][a-z0-9_-]{1,63}$` |
| `tenantStatus` | `ACTIVE \| SUSPENDED` | `tenants.tenant_status` | `PERSISTED` | No UI control in `/admin` yet (`BLK-10`) |
| `patientPseudonym` *(admin DTOs)* | `string \| null` | — | `DTO_ONLY` | **Always `null`** in `AdminReviewerAssignmentResponse` (`SessionService.java:294`) & `AdminPatientUserLinkDetailResponse` (`IdentityLifecycleService.java:1501`) |
| `linkStatus` | `ACTIVE \| REVOKED` | `patient_user_links.link_status` | `PERSISTED` | Partial unique 1:1 active link (`V13`) |

### 2.2 Participant & Consent (`PatientRecordResponse`, `PatientConsentStatusResponse`)
| API Property | Type | Backing Table.Column | Classification | Notes |
|---|---|---|---|---|
| `patientId` | `UUID` | `patients.patient_id` | `PERSISTED` (PK) | — |
| `tenantId` | `UUID \| null` | `patients.tenant_id` | `IMMUTABLE` | Tenant isolation scope |
| `patientPseudonym` | `string` | `patients.patient_pseudonym` | `PERSISTED` | Unique per `(tenant_id, patient_pseudonym)` (`V15`) |
| `cohortOrigin` | `CohortOrigin` | `patients.cohort_origin` | `PERSISTED` (`NOT NULL`) | `MESA` on hold at inference |
| `provenance` | `SYNTHETIC_FIXTURE \| REAL_RECORDING` | — | `DTO_ONLY` / `COMPUTED` | Derived from `cohortOrigin` |
| `portalEligible` | `boolean` | — | `DTO_ONLY` / `COMPUTED` | `false` for `SYNTHETIC_SIM` / `ADV_SIM_*` |
| `displayLabel` | `string \| null` | `patients.display_label` | `PERSISTED` (`V15`) | Editable by researcher/clinician |
| `externalMrn` | `string \| null` | `patients.external_mrn` | `PERSISTED` (`V15`) | Non-PHI research identifier only |
| `notesSummary` | `string \| null` | `patients.notes_summary` | `PERSISTED` (`V15`) | Editable summary note |
| `effectiveStatus` | `GRANTED \| WITHDRAWN \| NONE` | Latest `patient_consent_events.event_type` | `COMPUTED` | Scope fixed `PORTAL_SUMMARY_READ` |
| `history` | `ConsentEvent[]` | `patient_consent_events.*` | `IMMUTABLE` (`V13`) | Append-only event stream |

### 2.3 Study / Session & Assets (`SessionResponse`, `StudyMetadataResponse`, `StudyAssetVersionResponse`, `AssetMappingDecisionResponse`)
| API Property | Type | Backing Table.Column | Classification | Notes |
|---|---|---|---|---|
| `sessionId` | `UUID` | `recording_sessions.session_id` | `PERSISTED` (PK) | — |
| `ownerSubject` | `string` | `recording_sessions.owner_subject` | `PERSISTED` | Owning `researcher_analyst` |
| `lifecycleStatus` | `SessionLifecycleStatus` | `recording_sessions.lifecycle_status` | `PERSISTED` | Technical state (separate from clinical!) |
| `clinicalWorkflowStatus` | `ClinicalWorkflowStatus` | `recording_sessions.clinical_workflow_status` | `PERSISTED` (`V21`) | Clinical review state machine |
| `workflowVersion` | `number` | `recording_sessions.workflow_version` | `PERSISTED` (`V21`) | Optimistic lock counter |
| `syncContract` | `SyncContract` | `recording_sessions.sync_contract` | `PERSISTED` | Only `CONTRACT_A_RETROSPECTIVE` allowed |
| `syncSlope` / `syncInterceptS` | `number \| null` | `recording_sessions.sync_slope` / `sync_intercept_s` | `PERSISTED` | Affine clock alignment |
| `durationSeconds` | `number` | `recording_sessions.duration_seconds` | `PERSISTED` | `(0, 172800]` |
| `finalizedAt` | `string \| null` | `recording_sessions.finalized_at` | `IMMUTABLE` once set (`V7`) | Gate for QC & inference |
| `studyTitle` / `studyType` / `recordingStartedAt` / `recordingEndedAt` / `recordingTimezone` / `deviceMetadata` / `studyNotes` | mixed | `recording_sessions.*` (`V17`) | `PERSISTED` | Editable via `PUT /metadata` until finalized |
| `assetVersionId` | `UUID` | `study_asset_versions.asset_version_id` | `PERSISTED` (PK) | — |
| `logicalChannelKey` | `string` | `study_asset_versions.logical_channel_key` | `IMMUTABLE` (`V19`) | `UNMAPPED_<sha16>` if ambiguous |
| `versionNumber` | `number` | `study_asset_versions.version_number` | `IMMUTABLE` | Unique `(session_id, logical_channel_key, version_number)` |
| `isCurrent` | `boolean` | `study_asset_versions.is_current` | `PERSISTED` | Only col mutable (`true → false`) |
| `sha256Hex` / `byteSize` | `string` / `number` | `study_asset_versions.sha256_hex` / `byte_size` | `IMMUTABLE` | Verified against disk on read/download |
| `storage_uri` | — | `study_asset_versions.storage_uri` | **`BACKEND_HIDDEN`** | Never returned to browser |
| `detectionEvidence` / `validationFindings` | `JSONB` | `study_asset_versions.*` | `IMMUTABLE` | Contains `columns` candidates for modal |
| `timestampColumn` / `measurementColumn` / `timezoneOverride` | `string \| null` | `asset_mapping_decisions.*` | `IMMUTABLE` (`V17`) | **BLK-01: NOT passed to BE-SV/QA!** |
| `checksumVerified` / `idempotentReplay` | `boolean` | — | `DTO_ONLY` / `COMPUTED` | Legacy `StreamAssetResponse` |

### 2.4 Quality, Inference, Events, Provenance & Models
| API Property | Type | Backing Table.Column | Classification | Notes |
|---|---|---|---|---|
| `qcId` | `UUID` | `signal_quality_assessments.qc_id` | `PERSISTED` (PK) | — |
| `qcSchemaVersion` | `string` | `signal_quality_assessments.qc_schema_version` | `PERSISTED` | `"phase6b_qc_24_v1"` (NOT `"SQE v1.0.1"`) |
| `validAudioPct` / `validSpo2Pct` / `clippedMaskedPct` | `number` | `signal_quality_assessments.*` | `PERSISTED` | `0–100` |
| `featureQuantiles` | `JSONB` | `signal_quality_assessments.feature_quantiles` | `PERSISTED` | 24 causal features (`support_s`, `p0..p100`) |
| `runId` | `UUID` | `prediction_runs.run_id` | `PERSISTED` (PK) | — |
| `jobStatus` | `JobStatus` | `prediction_runs.job_status` | `PERSISTED` | Active/terminal enum (9 states) |
| `abstainPct` / `audioActivePct` / `spo2ActivePct` / `meanGatePhys` / `meanGateAudio` / `maxGateAudioObserved` | `number \| null` | `prediction_runs.*` | `PERSISTED` | Nullable until complete |
| `eventRatePerValidHour` | `number \| null` | `prediction_runs.event_rate_per_valid_hour` | `PERSISTED` | **NOT polysomnographic AHI** |
| `outputNpzSha256` | `string \| null` | `prediction_runs.output_npz_sha256` | `PERSISTED` | `output_npz_uri` is `BACKEND_HIDDEN` |
| `pinnedInputs` | `RunInputAssetProvenanceDto[]` | `prediction_run_asset_inputs.*` | `IMMUTABLE` (`V20`) | Exact snapshot pinned to run |
| `t_rel_s`, `spo2_1hz`, `prob_1hz`, `abstain_mask`, `gate_phys`, `gate_audio` | arrays | Read from `.npz` via FastAPI | `COMPUTED` / `DTO_ONLY` | Never persisted in Postgres rows |
| `modelTag` / `bundleSha256` / `calibratorSha256` / `activeForResearch` | mixed | `model_versions.*` | `PERSISTED` | Read-only registry |
| `runtimeBundleVerified` / `executionAllowed` / `status` | mixed | Live FastAPI `/health` + disk manifest | `COMPUTED` / `DTO_ONLY` | Evaluated outside DB tx |

### 2.5 Clinical Reports & Notifications (`ClinicalReportResponse`, `PatientReleasedReportResponse`, `WorkflowNotificationResponse`)
- Full clinician vs. patient-safe field matrix documented in `FIGMA_REPORT_AND_PDF_DESIGN_SPEC.md` §§1–4.
- `clinician_pdf_storage_uri` and `patient_pdf_storage_uri` are **`BACKEND_HIDDEN`** (`pdfAvailable` is `DTO_ONLY`).
- `workflow_notifications`: append-only except `read_at` (set once via `POST /api/v1/notifications/{id}/read`); patient rows enforced `RELEASED`-only by DB constraint `chk_wn_patient_only_released` (`V21`) and RLS (`V22`).

---

## 3. Reusable Figma Component Catalog

| Component | Source File | Purpose / Props | Variants & States | Role Visibility | API Dependency |
|---|---|---|---|---|---|
| `AppShell` | `layout/AppShell.tsx` | Frame wrapper (portal vs. authenticated shell) | Portal, Authenticated desktop (`>=1024`), Tablet/Mobile (`<1024`), Light/Dark | All | Route-level |
| `NonClinicalBanner` | `layout/NonClinicalBanner.tsx` | Persistent top research disclaimer strip | Single warning variant | All authenticated | Static |
| `SidebarNav` | `layout/SidebarNav.tsx` | Role-filtered navigation with collapsed `Advanced Tools` | Staff, Doctor, ML, Admin, Patient-only | Role-filtered | `useOptionalAuth()` |
| `TopHeader` | `layout/TopHeader.tsx` | Breadcrumb, bell, theme toggle, session status | Compact (`<1440px`), Wide (`>=1440px`) | All authenticated | `NotificationBellMenu`, `SessionStatusControl` |
| `MobileNavDrawer` | `layout/MobileNavDrawer.tsx` | Accessible slide-over nav (`<1024px`) | Closed, Open, Escape closes | All authenticated | None |
| `NotificationBellMenu` | `clinical/NotificationBellMenu.tsx` | Unread badge + popover list + mark-read | Hidden (admin/ml), Closed, Open, Loading, Empty, Error, Mark-read error | Researcher, Clinician, Patient | `/api/v1/notifications*` |
| `WorkflowStatusBadge` / `ReportStatusBadge` | `clinical/WorkflowStatusBadge.tsx` | Paired icon+label workflow/report badges | All 12 workflow states + 5 report states | Staff/Clinician | Static map |
| `ProvenanceBadge` | `recordings/ProvenanceBadge.tsx` | Distinguishes `SYNTHETIC_FIXTURE` vs `REAL_RECORDING` | Synthetic (warning), Real (info/neutral) | Researcher, Clinician | Session DTO |
| `StudyWorkflowStepper` | `recordings/StudyWorkflowStepper.tsx` | 9-step horizontal progress + next CTA | Draft, Needs-mapping, Blocked, Ready, Finalized, QC-done, Run-done, In-review | Researcher, Clinician | Derived from queries |
| `MultiFileUploadPanel` | `recordings/MultiFileUploadPanel.tsx` | Drag/drop batch upload + client pre-inspection + partial retry | Idle, Queued, Inspecting, Uploading, Partial failure, Duplicate replay, Needs mapping, Read-only | Owner researcher | `POST .../assets/upload` |
| `GuidedMappingModal` | `recordings/GuidedMappingModal.tsx` | Modal confirming channel & column mapping | Open, Compatible/Incompatible, Pending, Error, Escape close | Owner researcher | `POST .../assets/{vid}/mapping` |
| `StudyReadinessPanel` | `recordings/StudyReadinessPanel.tsx` | 4-modality readiness + live runtime + submit CTA | Loading, Error, `BLOCKED`, `INCOMPLETE`, `READY_WITH_WARNINGS`, `READY_FOR_PROCESSING` | Researcher (read), Owner (submit) | `GET .../readiness`, `POST .../submit` |
| `AssetVersionHistoryCard` | `recordings/AssetVersionHistoryCard.tsx` | Immutable version list, findings, download, remap | Loading, Error, Empty, Populated, Remap pending, Download error | Researcher, Clinician (read) | `GET .../assets`, `/download` |
| `CreateSessionDialog` / `FinalizeSessionDialog` | `recordings/` | Create study & irreversible lock confirm modals | Closed, Open, Submitting, Validation error, API error | Owner researcher | `POST /sessions`, `POST .../finalize` |
| `ReviewerAssignmentsCard` | `recordings/ReviewerAssignmentsCard.tsx` | Assign/revoke doctor reviewer on study | Populated, Empty, Assign error, Revoke error | Owner researcher | `PUT`/`DELETE .../assignments` |
| `SessionSelectorCard` | `recordings/SessionSelectorCard.tsx` | Shared dropdown session picker (QC, Runs, Results) | Loading, Empty, Error, Selected | Researcher, Clinician | `GET /api/v1/sessions` |
| `QualityEligibilityCard` / `QualityAssessmentInspector` | `quality/` | QC preconditions/trigger + 24-feature quantiles | Eligible, Blocked, Running, 500 Error (`BLK-03`), Populated | Owner (run), Clinician (read) | `POST .../quality-check`, `GET .../quality` |
| `InferenceLaunchPanel` / `InitiateInferenceDialog` / `PredictionRunDetailPanel` | `inference/` | Regime/model dispatch + confirmation + run telemetry | Eligible, Blocked (no QC / bundle down / active run), Confirming, Polling, `COMPLETED`, `ABSTAINED_FULL`, `FAILED` | Owner (run), Clinician (read) | `POST`/`GET .../runs`, `/provenance` |
| `EventTimelineViewer` / `EventIntervalsTable` / `EventDetailPanel` | `event-analysis/` | 1 Hz signal chart + abstention shade + event jump table | Loading, Sync-unverified, `ABSTAINED_FULL`, `FAILED`, Zoomed, Event selected | Researcher, Clinician | `GET .../events`, `/timeline` |
| `PatientDirectoryPanel` / `PatientProfileAndConsentPanel` | `patients/` | Directory + create/edit + consent + link* | Loading, Empty, Populated, Synthetic-excluded, Consent confirm | Researcher, Clinician* | `/api/v1/patients*` |
| `PatientConsentCard` / `PatientReleasedReportsSection` | `portal/` | Self-withdraw consent + released-only report cards | Unlinked, Withdrawn, Consent loading/error, Empty, Released + PDF download | Patient | `/api/v1/patient/*` |
| `UserGovernancePanel` / `TenantGovernancePanel` / `ReviewerOversightPanel` / `AuditGovernancePanel` | `admin/` | Admin CRUD tabs & immutable audit log table | Loading, Empty, Populated, Unset D2 tenant note, Error (`403`/`409`) | `system_admin` | `/api/v1/admin/*`, `/audit-logs` |
| UI Primitives (`Button`, `Badge`, `StatusBadge`, `Card`, `Input`, `Label`, `EmptyState`, `ErrorState`, `LoadingState`, `Tooltip`, `Separator`, `IconButton`, `ErrorBoundary`) | `components/ui/` | Base design-system atoms (see `FIGMA_DESIGN_SYSTEM_SPEC.md` §3) | Full standard matrix | Shared | None |

> **Accessibility rule for all Figma component variants:** Never distinguish status by color alone; include explicit icon + text label, `aria-label` on icon-only controls, `tabular-nums` on numbers/timestamps, and visible `2px` focus ring (`#0b4f6c` light / `#8fd6ee` dark).
