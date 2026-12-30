# SOMNISENSE ADVANCED — Screen-by-Screen Figma Blueprint

**Source Baseline:** Local working tree `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor` (`phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` + `112` modified tracked, `345` untracked).  
**Companion Docs:** See `FIGMA_RELEASE_1_SITEMAP.md`, `FIGMA_FIELD_AND_COMPONENT_CATALOG.md`, `FIGMA_INTERACTION_AND_STATE_SPECIFICATION.md`, `FIGMA_BACKEND_TRACEABILITY_MATRIX.md`, `FIGMA_REPORT_AND_PDF_DESIGN_SPEC.md`, `FIGMA_DESIGN_SYSTEM_SPEC.md`, and `FIGMA_UNRESOLVED_QUESTIONS_AND_BLOCKERS.md`.  
**Legend:** Every field marks whether it is **Persisted**, **Computed**, **DTO-only**, **Backend-generated**, or **UI-only**. Any unverified mapping is explicitly flagged.

---

## SCR-01 — Portal Entry (`/` — `PortalEntryPage.tsx`)
- **Category / Shell:** Public entry; portal-entry shell (NO sidebar, NO header, NO top warning banner).
- **Roles:** Public (authenticated users immediately redirect via `homeForRoles`: staff → `/workspace`, patient-only → `/patient-portal`, no role → `/access-required`).
- **Entry / Exit:** Root URL → `/admin/login` or `/user/login`.
- **Layout Blueprint:** Full-viewport `.ss-hero-surface bg-canvas`, centered `max-w-5xl` container:
  1. **Header:** Centered `size-14` microscope icon chip (`bg-accent-soft border-accent-border`), eyebrow `SOMNISENSE ADVANCED`, H1 `"Sleep-study research, made clear."`, concise subtitle.
  2. **2-column card grid (`md:grid-cols-2`):**
     - **Card 1 — Research & Care Team:** Icon chip (`BriefcaseBusiness`, accent), title, description (researchers, doctors, ML analysts, admins), 2 check bullets, full-width primary CTA `"Continue to staff sign in"` → `/admin/login`.
     - **Card 2 — Participant Portal:** Icon chip (`HeartHandshake`, success teal), title, description (released reports & consent), 2 check bullets, full-width secondary CTA `"Continue to participant sign in"` → `/user/login`.
  3. **Footer note:** Rounded panel with `ShieldCheck` icon: `"Non-clinical research platform. SOMNISENSE ADVANCED is not a medical device and does not provide diagnosis, treatment recommendations, or emergency care."`
- **API / Data Fields:** None (pure static entry + `useOptionalAuth()` redirect check).
- **States:** Unauthenticated (default); Authenticated redirect (`<Navigate />`).
- **Components:** `Card`, `Button`, `Microscope`, `BriefcaseBusiness`, `HeartHandshake`, `ShieldCheck`.

---

## SCR-02 / SCR-03 — Portal Sign-In (`/admin/login`, `/user/login` — `PortalLoginPage.tsx`)
- **Category / Shell:** Public auth entry; portal-entry shell.
- **Roles:** Public (staff vs. participant copy variant only — **portal choice does NOT grant roles**).
- **Layout Blueprint:** Centered `max-w-md` card inside `bg-canvas`:
  - Back ghost button `"All portals"` → `/`.
  - Icon chip (`BriefcaseBusiness` or `HeartHandshake`), info `Badge` (`"Staff portal"` / `"Participant portal"`).
  - H1 (`"Staff sign in"` / `"Welcome back"`), brief copy explaining access depends on assigned roles.
  - Primary full-width CTA (`KeyRound` icon):
    - In `bff-oidc` mode: `"Continue with organization SSO"` → Keycloak OIDC redirect.
    - In `local-dev` mode: `"Continue to sign in"` → opens `LocalDevAuthDialog` (subject input + role checkboxes + `"Mint local token"`). *Design note: label `LocalDevAuthDialog` clearly as **Development Sign-In Only** — never expose in production SSO frames.*
  - Fine-print disclosure: `"Portal selection does not grant access. Your account roles determine which workspace opens after sign-in."`
- **Fields (Local Dev Dialog only — NOT production OIDC):**

| UI Label | Exact API Property | DTO | Type | DB Mapping | Required | Editable | Validation | Role | Source |
|---|---|---|---|---|---|---|---|---|---|
| Subject | `subject` | `LocalDevTokenRequest` | `string` | Auto-provisioned into `users.oidc_subject` (`local` profile only) | Yes | Yes | Non-blank | Dev only | `LocalDevAuthController.java:51`, `types/api/index.ts:69` |
| Roles | `roles` | `LocalDevTokenRequest` | `SomnisenseRole[]` | `ALLOWED_ROLES` check; mapped to DB membership | Yes | Yes | Subset of 5 roles | Dev only | `LocalDevAuthController.java:51-62` |

- **API:** Production SSO → Spring Security OAuth2 Authorization Code + PKCE S256 redirect (`SecurityConfig.java:147-271`, `OidcBffConfiguration.java:188-203`); CSRF bootstrap `GET /api/v1/auth/csrf`; Logout `POST /api/v1/auth/logout`. Dev only → `POST /dev-auth/token` (`@Profile("local")`).
- **States:** Loading (`auth.status === 'loading'`), SSO redirect, Dev dialog open/error, Authenticated redirect.
- **No password-reset, self-registration, MFA, or provider-picker controls exist.**

---

## SCR-04 — Workspace Access Not Assigned (`/access-required` — `AccessRequiredPage.tsx`)
- **Category / Shell:** Portal-entry shell.
- **Purpose:** Shown when an authenticated account holds zero platform/tenant roles (e.g., `PENDING_ACTIVATION` user pre-provisioned by admin).
- **Layout Blueprint:** Centered `max-w-lg` card: warning icon chip (`ShieldAlert`), H1 `"Workspace access not assigned"`, explanatory text directing user to study/system administrator, outline CTA `"Return to portal choices"` → `/`.
- **API:** None.

---

## SCR-05 — Role-Adaptive Dashboard (`/workspace` — `OverviewPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `system_admin` (redirects/blocks `patient`).
- **Layout Blueprint:**
  1. **Hero section (`.ss-hero-surface`):** Role badge (`Research Workspace` / `Doctor Workspace` / `ML Analyst Workspace` / `Administrator Workspace`), live `P6B Runtime: Ready | <status>` badge (when `runtimeQuery.data` present), role-tailored headline & subtitle, primary CTA(s) filtered by role (`Open Studies & Uploads`, `Open Review Queue`, `Open Administration`, `Inspect P6B Models`).
  2. **KPI Metric Grid (`sm:grid-cols-2 lg:grid-cols-4`):**
     - `Accessible studies` (count + finalized count) — shown to `researcher_analyst`/`clinician_reviewer` ONLY.
     - `Pending review` (`AWAITING_DOCTOR_REVIEW` + `UNDER_REVIEW`) — shown to `researcher_analyst`/`clinician_reviewer` ONLY.
     - `Released reports` (`RELEASED`) — shown to `researcher_analyst`/`clinician_reviewer` ONLY.
     - `Research models` (count + active P6B status) — shown to all 4 staff roles.
  3. **Guided Study Workflow Strip (`researcher_analyst` ONLY):** Horizontal pill chain: `1 Participant → 2 Study Details → 3 Upload → 4 Validate → 5 Finalize → 6 Quality Check → 7 AI Analysis → 8 Results → 9 Review`.
  4. **Quick-Access Shortcuts Grid:** Filtered by `auth.hasAnyRole(item.roles)` (max 8 cards).
- **API Calls:** `GET /api/v1/sessions` (researcher/clinician), `GET /api/v1/clinical/queue?status=ALL` (researcher/clinician), `GET /api/v1/models` (all 4), `GET /api/v1/models/active/runtime-readiness` (all 4).
- **States:** Loading (`—`), Partial error (`N/A` + retryable `ErrorState` banner `WORKSPACE_DATA_UNAVAILABLE`), Populated, Runtime unavailable warning badge.

---

## SCR-06 — Participants Registry & Portal Links (`/patients` — `PatientRegistryPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** Frontend allows `researcher_analyst`, `clinician_reviewer` *(NOTE: backend `PatientController.java` matches — `system_admin` and `patient` are DENIED at both HTTP and route guard! See **BLK-05** regarding unreachable `AdminPatientLinksOverviewCard` & `system_admin` link controls mounted here, and **BLK-06** regarding clinician write policy.)*
- **Layout Blueprint:**
  1. **Header:** Badges (`M5`, `Tenant-Scoped Registry`, `X-Tenant-ID`), links (`Workspace Context` → `/settings`; `Admin Governance` → `/admin` if `system_admin`), H1 `"Patient Registry & Portal Links"`.
  2. **Non-clinical warning strip (`role="note"`):** Explicitly states `SYNTHETIC_SIM`/`ADV_SIM_*` are excluded from portal linking and consent.
  3. **12-column split (`lg:grid-cols-12`):**
     - **Left (`lg:col-span-5`) — `PatientDirectoryPanel`:** Search input, cohort filter (`ALL` + 6 `CohortOrigin` values), `"Register Participant"` create form (pseudonym, cohort, displayLabel, externalMrn, notesSummary), scrollable selectable list.
     - **Right (`lg:col-span-7`) — `PatientProfileAndConsentPanel`:** Selected pseudonym, cohort badge, `portalEligible` badge, `patientId`, `tenantId`, `createdAt`, non-clinical boundary note, edit profile form (`PUT /patients/{id}`), **`PORTAL_SUMMARY_READ` consent status + history + Grant/Withdraw controls** (non-synthetic only), and *(unreachable for pure admin — BLK-05)* portal-user link card.
- **Exact Fields:**

| UI Label | Exact API Property | DTO | Type | DB Mapping | Required | Editable | Validation | Role | Source |
|---|---|---|---|---|---|---|---|---|---|
| Pseudonym | `patientPseudonym` | `CreatePatientRequest` / `PatientRecordResponse` | `string` | `patients.patient_pseudonym` (unique per `tenant_id`, V15) | Yes (create) | Create only | `ADV_SIM_*` requires `SYNTHETIC_SIM` | Researcher / Clinician* | `PatientController.java:50`, `PatientEntity` |
| Cohort Origin | `cohortOrigin` | `CreatePatientRequest` / `PatientRecordResponse` | `CohortOrigin` | `patients.cohort_origin NOT NULL` | Yes (create) | Create only | Enum (6 cohorts) | Researcher / Clinician* | `DomainEnums.java` |
| Display Label | `displayLabel` | `CreatePatientRequest` / `UpdatePatientRequest` | `string \| null` | `patients.display_label` (V15) | No | Yes | Length | Researcher / Clinician* | `PatientController.java:73` |
| External MRN | `externalMrn` | Same | `string \| null` | `patients.external_mrn` (V15) | No | Yes | Length (research code only) | Researcher / Clinician* | `PatientController.java:73` |
| Notes Summary | `notesSummary` | Same | `string \| null` | `patients.notes_summary` (V15) | No | Yes | Free text | Researcher / Clinician* | `PatientController.java:73` |
| Provenance | `provenance` | `PatientRecordResponse` | `ProvenanceKind` | **DTO-only (computed)** | — | No | — | Read | `PatientRecordResponse` |
| Portal Eligible | `portalEligible` | `PatientRecordResponse` | `boolean` | **DTO-only (computed: non-synthetic)** | — | No | — | Read | `PatientRecordResponse` |
| Consent Scope | `consentScope` | `PatientConsentStatusResponse` | `string` | `patient_consent_events.consent_scope` | — | No | Fixed `PORTAL_SUMMARY_READ` | Read | `PatientConsentEventEntity` |
| Consent Event Type | `eventType` | `RecordPatientConsentRequest` | `GRANTED \| WITHDRAWN` | `patient_consent_events.event_type` (append-only) | Yes | Select | Non-synthetic only | Researcher / Clinician* | `PatientController.java:94` |
| Policy Version | `policyVersion` | `RecordPatientConsentRequest` | `string` | `patient_consent_events.policy_version` | Yes | Yes | 1–64 chars (default `m5-portal-consent-v1`) | Researcher / Clinician* | `PatientProfileAndConsentPanel.tsx:157` |

- **API:** `GET`/`POST /api/v1/patients`, `GET`/`PUT /api/v1/patients/{patientId}`, `GET`/`POST /api/v1/patients/{patientId}/consent`. *(Admin link endpoints belong under `/admin` — see BLK-05.)*
- **States:** Loading, Empty, Filtered empty, Populated, Selected detail loading, Validation error, API/403/401 error (`AccountLifecycleErrorState`), Synthetic-excluded banner, Consent withdrawal confirmation.

---

## SCR-07 — Studies & Uploads Directory (`/recordings` — `RecordingsPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `researcher_analyst` (read + create), `clinician_reviewer` (read-only view of assigned studies; info notice shown).
- **Layout Blueprint:**
  1. **Header:** H1 `"Studies & Uploads"`, subtitle, `Refresh` button, `New Study` primary button (`researcher_analyst` only). Read-only info banner when `!canCreateSessions`.
  2. **Filter Card:** 3-column grid (`md:grid-cols-3`): `Search` input (pseudonym/sessionId/owner), `Source Cohort` select, `Study Status` select (`ALL` / `UNFINALIZED` / `FINALIZED`), result count badge (`X of Y`).
  3. **Studies List:** Stacked horizontal cards (`ul` list), each showing `patientPseudonym`, `ProvenanceBadge`, `Badge` (`Finalized` / `Open for Uploads`), `durationSeconds`, `ingestedAt`, `ownerSubject`, and `"Open Study"` button → `/recordings/:sessionId`.
  4. **Modal — `CreateSessionDialog`:** Opens on `"New Study"`. Navigates to `/recordings/{created.sessionId}` on success.
- **Exact Fields (`CreateSessionDialog` & List Item):**

| UI Label | Exact API Property | DTO | Type | DB Mapping | Required | Editable | Validation | Role | Source |
|---|---|---|---|---|---|---|---|---|---|
| Participant Pseudonym | `patientPseudonym` | `CreateSessionRequest` / `SessionResponse` | `string` | `patients.patient_pseudonym` (via FK `recording_sessions.patient_id`) | Yes | Create only | Tenant-scoped; `ADV_SIM_*` ↔ `SYNTHETIC_SIM` | Researcher | `SessionController.java:58` |
| Source Cohort | `cohortOrigin` | Same | `CohortOrigin` | `patients.cohort_origin` | Yes | Create only | Rejects `MESA` (`COHORT_ON_HOLD`) | Researcher | `SessionController.java:58` |
| Sync Contract | `syncContract` | Same | `SyncContract` | `recording_sessions.sync_contract` | Yes | Create only | `CONTRACT_A_RETROSPECTIVE` only | Researcher | `RecordingFinalizationService.java:245` |
| Sync Slope | `syncSlope` | Same | `number \| null` | `recording_sessions.sync_slope` | No (default `1.0`) | Create only | Finite `[0.1, 10.0]` | Researcher | `RecordingFinalizationService.java` |
| Sync Intercept (s) | `syncInterceptS` | Same | `number \| null` | `recording_sessions.sync_intercept_s` | No (default `0.0`) | Create only | Finite `[-172800, 172800]` | Researcher | `RecordingFinalizationService.java` |
| Duration (s) | `durationSeconds` | Same | `number` | `recording_sessions.duration_seconds` | Yes | Create only | Finite `(0, 172800]` | Researcher | `RecordingFinalizationService.java` |
| Finalized At | `finalizedAt` | `SessionResponse` | `string \| null` | `recording_sessions.finalized_at` (V7 immutable) | — | No | Backend-set | Read | `RecordingSessionEntity` |
| Lifecycle Status | `lifecycleStatus` | `SessionResponse` | `SessionLifecycleStatus` | `recording_sessions.lifecycle_status` | — | No | Backend-set | Read | `RecordingSessionEntity` |

- **API:** `GET /api/v1/sessions`, `POST /api/v1/sessions` (supports `Idempotency-Key`, `X-Tenant-ID`).
- **States:** Loading, Empty (with `New Study` CTA for researcher), Filtered empty (`Clear Filters`), Error + retry, Populated, Read-only clinician notice.

---

## SCR-08 — Study Workspace (`/recordings/:sessionId` — `RecordingDetailPage.tsx`)
- **Category / Shell:** Authenticated `AppShell` (nested route `"Study Workspace"`).
- **Roles:** Owner `researcher_analyst` (full upload/map/metadata/submit/finalize/assign); assigned `clinician_reviewer` (read-only view — info banner explains owner-only writes).
- **Layout Blueprint (top-to-bottom single-column flow):**
  1. **Header:** `Back to Studies`, `Refresh`, `ProvenanceBadge`, `StatusBadge` (`Finalized (Locked)` / `Draft / Open for Uploads`), H1 `patientPseudonym`, metadata line (`duration`, `ingestedAt`, `finalizedAt`). When finalized: quick links to `Quality Check` (`/signal-quality?sessionId=`), `AI Analysis` (`/inference-runs?sessionId=`), `Results` (`/event-analysis?sessionId=`).
  2. **Fail-closed error banner:** Shown if `assetVersionsQuery` or `readinessQuery` fails (locks Finalize).
  3. **`StudyWorkflowStepper`:** Interactive 9-step progress bar + recommended next action CTA (scrolls to upload/mapping or opens finalize dialog).
  4. **`MultiFileUploadPanel` (`#study-upload-panel`):** Drag-and-drop / file picker (up to 16 files per batch), client-side pre-upload `fileInspector.ts` preview (format, role badge: `Required for P6B` / `Stored — not used by P6B` / `Optional context` / `Needs manual channel mapping`, findings, `finalizeCompatible`), stable per-batch `Idempotency-Key`, partial-batch retry keeping confirmed files intact. *Annotate **BLK-02** CSV nuances.*
  5. **`StudyReadinessPanel`:** Live runtime readiness banner (`READY` / `MODEL_RUNTIME_NOT_PROVISIONED` / `RUNTIME_BUNDLE_UNVERIFIED` / `INFERENCE_SERVICE_DISABLED`), 4-modality checklist (`RAW_AUDIO_WAV`, `SPO2_1HZ_CSV`, `HR_1HZ_CSV`, `ANNOTATIONS_JSON`), `crossFileAlignmentStatus`, findings list, and `"Submit Study for Processing"` button (`POST /submit`).
  6. **Finalize Study Card (`!isFinalized`):** 3 prerequisite badges (`CONTRACT_A_RETROSPECTIVE`, positive duration, required WAV+SpO₂ validated) + `"Finalize Study"` button opening `FinalizeSessionDialog` (irreversible lock confirmation).
  7. **`AssetVersionHistoryCard` (`#asset-version-history`):** Immutable version timeline per channel, SHA-256 checksum, validation findings, `"Download"` (`GET .../download`), `"Confirm / Remap Channel"` opening **`GuidedMappingModal`** (*Annotate **BLK-01**: SpO₂ positional col 0/1 enforced downstream*).
  8. **`ReviewerAssignmentsCard`:** List assigned doctors, assign eligible `clinician_reviewer` (`PUT .../assignments`), revoke (`DELETE .../assignments/{sub}`). Owner researcher only.
  9. **Collapsed / Secondary Legacy `StreamAssetCard` section:** Shows legacy `stream_assets` integrity badges when present (`checksumVerified`).
- **Exact Fields (`StudyAssetVersionResponse`, `StudyReadinessResponse`, `ConfirmAssetMappingRequest`):**

| UI Label | Exact API Property | DTO | Type | DB Mapping | Required | Editable | Validation | Role | Source |
|---|---|---|---|---|---|---|---|---|---|
| Filename | `originalFilename` | `StudyAssetVersionResponse` | `string` | `study_asset_versions.original_filename` | — | No | Backend-captured | Read | `StudyAssetVersionEntity` |
| Channel | `streamKind` | `StudyAssetVersionResponse` / `ConfirmAssetMappingRequest` | `StreamKind \| null` | `study_asset_versions.stream_kind` (immutable; remap creates new version) | Yes (map) | Via remap modal | Compatible with `detectedFormat` | Owner researcher | `StudyAssetController.java:122` |
| Version # | `versionNumber` | `StudyAssetVersionResponse` | `number` | `study_asset_versions.version_number` | — | No | Auto-increment per channel | Read | `StudyAssetVersionEntity` |
| Current Flag | `isCurrent` | `StudyAssetVersionResponse` | `boolean` | `study_asset_versions.is_current` | — | No | Partial unique true/channel | Read | `V18`/`V19` |
| SHA-256 | `sha256Hex` | `StudyAssetVersionResponse` | `string` | `study_asset_versions.sha256_hex` (`CHAR(64)`) | — | No | Computed server-side | Read | `StudyAssetVersionEntity` |
| Timestamp Column | `timestampColumn` | `ConfirmAssetMappingRequest` | `string \| null` | `asset_mapping_decisions.timestamp_column` | No | In modal | **BLK-01: NOT honored by BE-SV/QA!** | Owner researcher | `StudyAssetService.java:544` |
| Measurement Column | `measurementColumn` | `ConfirmAssetMappingRequest` | `string \| null` | `asset_mapping_decisions.measurement_column` | No | In modal | **BLK-01: NOT honored by BE-SV/QA!** | Owner researcher | `StudyAssetService.java:544` |
| Timezone Override | `timezoneOverride` | `ConfirmAssetMappingRequest` | `string \| null` | `asset_mapping_decisions.timezone_override` | No | In modal | **BLK-01: NOT honored downstream** | Owner researcher | `StudyAssetService.java:544` |
| Mapping Rationale | `rationale` | `ConfirmAssetMappingRequest` | `string \| null` | `asset_mapping_decisions.rationale` | No | In modal | Free text | Owner researcher | `StudyAssetService.java:544` |
| Readiness Status | `technicalReadinessStatus` | `StudyReadinessResponse` | `READY_FOR_PROCESSING \| READY_WITH_WARNINGS \| INCOMPLETE \| BLOCKED` | **DTO-only (computed)** | — | No | Server-computed | Read | `StudyReadinessService.java` |
| Runtime Bundle Verified | `runtimeBundleVerified` | `StudyReadinessResponse` | `boolean` | **DTO-only (live probe)** | — | No | Outside DB tx | Read | `StudyReadinessService.java:149` |

- **API:** `GET`/`PUT .../metadata`, `POST .../assets/upload`, `GET .../assets`, `GET .../assets/{vid}/mappings`, `POST .../assets/{vid}/mapping`, `GET .../assets/{vid}/download`, `GET .../readiness`, `POST .../submit`, `POST .../finalize` *(in `SimulatorController.java:34`)*, `PUT`/`DELETE .../assignments`.
- **States:** Invalid UUID, Loading, API Error, Finalized-locked, Archived/Failed-locked, Checksum mismatch, Needs-mapping warning, Partial batch upload retry, Readiness `BLOCKED`/`INCOMPLETE`/`READY_WITH_WARNINGS`/`READY_FOR_PROCESSING`, Idempotent finalize replay, Runtime unavailable.

---

## SCR-09 — Recording Quality / Signal Quality (`/signal-quality` — `SignalQualityPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `researcher_analyst` (read + run QC on own finalized sessions); `clinician_reviewer` (read-only on assigned sessions).
- **Layout Blueprint:**
  1. **Header:** Badges (`Protected Route · M1-D4`, *UI label currently reads `"SQE v1.0.1 / phase6b_qc_24_v1"` — **use `phase6b_qc_24_v1` in Figma, see BLK-11***, `/api/v1/sessions/{sessionId}/quality`), H1 `"Signal Quality Assessment"`.
  2. **`SessionSelectorCard`:** Session dropdown + refresh + `"Open Session Detail"` link.
  3. **`QualityEligibilityCard`:** Shows finalization & checksum prerequisites, `qcRuleProfile` selector (`R6_Composite_Hardened6B` default, `R7_Composite_Plus_FloorJump120s`, `R0_Phase6A_Rail01`), `"Run Quality Check"` button (owner researcher only) + cancel button while running, and error alert panel (**MUST prominently support HTTP 500 `INTERNAL_ERROR` per unresolved 2026-12-28 T1 incident — BLK-03!**).
  4. **`QualityAssessmentInspector`:** Persisted assessment history list + detail summary (`validAudioPct`, `validSpo2Pct`, `clippedMaskedPct`, `qcSchemaVersion`, `assessedAt`, `syncContract`, `featureQuantiles` table with `support_s`, `p0`, `p50`, `p95`, `p99`, `p100`).
  5. **Footer info note:** Confirms browser never calls FastAPI directly.
- **Exact Fields:**

| UI Label | Exact API Property | DTO | Type | DB Mapping | Required | Editable | Validation | Role | Source |
|---|---|---|---|---|---|---|---|---|---|
| QC Rule Profile | `qcRuleProfile` | `QualityCheckRequest` | `R6_Composite_Hardened6B \| R7_Composite_Plus_FloorJump120s \| R0_Phase6A_Rail01` | Sent to FastAPI only | No (default R6) | Select | Enum | Owner researcher | `SessionController.java:147`, `schemas.py:59` |
| Schema Version | `qcSchemaVersion` | `QualityAssessmentResponse` | `string` | `signal_quality_assessments.qc_schema_version` | — | No | `"phase6b_qc_24_v1"` | Read | `SignalQualityAssessmentEntity` |
| Valid Audio (%) | `validAudioPct` | Same | `number` | `signal_quality_assessments.valid_audio_pct` | — | No | `0–100` | Read | `SignalQualityAssessmentEntity` |
| Valid SpO₂ (%) | `validSpo2Pct` | Same | `number` | `signal_quality_assessments.valid_spo2_pct` | — | No | `0–100` | Read | `SignalQualityAssessmentEntity` |
| Clipped Masked (%) | `clippedMaskedPct` | Same | `number` | `signal_quality_assessments.clipped_masked_pct` | — | No | `0–100` | Read | `SignalQualityAssessmentEntity` |
| Feature Quantiles | `featureQuantiles` | Same | `Record<string, QuantileSummaryDto>` | `signal_quality_assessments.feature_quantiles` (`JSONB`) | — | No | 24 causal features | Read | `SignalQualityAssessmentEntity` |

- **API:** `POST /api/v1/sessions/{sessionId}/quality-check` (`201`), `GET /api/v1/sessions/{sessionId}/quality`.
- **Critical Note (`BLK-03`):** T1 disposable smoke test on 2026-12-28 returned HTTP 500 `INTERNAL_ERROR` here; root cause remains `INCONCLUSIVE`. Design a clear failure + correlation/retry-guidance state and never depict QC as unconditionally passing.

---

## SCR-10 — Processing Status / Inference Runs (`/inference-runs` — `InferenceRunsPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `researcher_analyst` (read + dispatch on own sessions); `clinician_reviewer` (read-only on assigned sessions).
- **Layout Blueprint:**
  1. **`SessionSelectorCard`:** Session selector + refresh + link to `/recordings/:sessionId`.
  2. **`InferenceLaunchPanel`:** Eligibility checklist (finalized, valid WAV+SpO₂, prior QC assessment exists, active P6B model bundle ready, zero active run), selectors: `modelTag`, `operatingRegime` (`MAXF1`, `FA_LE_10`, `FA_LE_5`, `FA_LE_5_CONSERVATIVE` — **all 4 marked `validated_for_unseen_runtime: false`, BLK-12!**), `calibrationMode` (`CALIBRATED_TRAIN_ONLY` / `UNCALIBRATED_RAW`), `qcRuleProfile`, `applyQualitySafetyRules` checkbox, `"Run P6B Analysis"` button → opens **`InitiateInferenceDialog`** confirmation modal.
  3. **Session Prediction Runs History Card:** List of persisted runs (`runId`, `jobStatus` badge, `modelTag`, `operatingRegime`, `createdAt`, selected state) with `Refresh Runs` button; polls automatically while any run is active (`QUEUED` → `LOADING_CHECKPOINTS` → `EXTRACTING_FEATURES` → `INFERRING` → `CALIBRATING` → `POSTPROCESSING`).
  4. **`PredictionRunDetailPanel`:** Full run metrics (`abstainPct`, `audioActivePct`, `spo2ActivePct`, `meanGatePhys`, `meanGateAudio`, `maxGateAudioObserved`, `eventRatePerValidHour` — *NOT AHI*), `errorCode` explanation on `FAILED`, `hardQualityMaskedReasons`, `hysteresisConfig`, SHA-256 digests (`bundleSha256`, `calibratorSha256`, `outputNpzSha256`), pinned asset inputs (`GET .../provenance`), and `"Open Results"` link → `/event-analysis?sessionId=&runId=`.
- **API:** `POST /api/v1/sessions/{sessionId}/runs` (`202`, supports `Idempotency-Key`), `GET .../runs`, `GET .../runs/{runId}`, `GET .../runs/{runId}/provenance`, `GET /api/v1/models`, `GET /api/v1/sessions/{sessionId}/quality`.
- **No retry-backoff countdown ETA exists in DTO (`BLK-15`).**

---

## SCR-11 — Research Results / Event Analysis (`/event-analysis` — `EventAnalysisPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `researcher_analyst`, `clinician_reviewer` (read-only).
- **Layout Blueprint:**
  1. **`SessionSelectorCard`** + run selector (supports `?sessionId=&runId=`).
  2. **Run Context & Provenance Card:** `ProvenanceBadge`, `StatusBadge` (`COMPLETED` / `ABSTAINED_FULL` / `FAILED` / active), `calibrationStatus`, `researchDisclaimer`, quick links to Run Detail & Signal Quality, conditional banners for active/failed/`ABSTAINED_FULL` (*explicitly states: **"Abstention is NOT a negative finding"**!*), and 4 summary KPI tiles (`Predicted Event Rate (/valid hr) — "Not polysomnographic AHI"`, Abstain %, Audio/SpO₂ active %, Model/Regime).
  3. **`EventTimelineViewer`:** Synchronized 1 Hz plot (`t_rel_s` x-axis): `spo2_1hz`, `prob_1hz`, `abstain_mask` shaded region (distinct non-alarm neutral/warning pattern), `gate_phys`/`gate_audio`, zoom in/out, pan left/right, scrubber, downsample factor (`1..60`). Disabled gracefully when terminal check fails or sync unverified.
  4. **`EventIntervalsTable` + `EventDetailPanel`:** Predicted intervals (`onset_rel_s`, `offset_rel_s`, `duration_s`, `peak_prob`, `mean_prob`, `modality_mode`), clicking a row jumps timeline window to the event (`computeEventJumpWindow`).
- **API:** `GET .../runs`, `GET .../runs/{runId}/events`, `GET .../runs/{runId}/timeline?startS=&endS=&downsampleFactor=`, `GET .../quality`.
- **Do NOT render PSG AHI, severity gauges, or diagnostic labels.**

---

## SCR-12 — Clinical Review Queue (`/clinical-review` — `ClinicalReviewQueuePage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `clinician_reviewer` (`"Doctor Review Queue"` — assigned studies), `researcher_analyst` (`"Review Tracking"` — own studies).
- **Layout Blueprint:**
  1. **Header:** Icon + role-adaptive H1, subtitle, `Refresh` button.
  2. **3 KPI Cards:** `Awaiting review`, `Under active review`, `Released reports` (computed from `status=ALL` query; shows `—` while loading/errored).
  3. **Status Filter Pills (`role="group"`):** `All statuses`, `Awaiting review`, `Under review`, `Returned`, `Approved`, `Released`, `Rejected` (`aria-pressed`).
  4. **Queue Table (`min-w-[640px]` horizontal scroll on mobile):** Columns: `Participant / Study` (`patientPseudonym`, `studyTitle ?? studyType`), `Review Status` (`WorkflowStatusBadge`), `Analysis` (`latestRunStatus` / `NO RUN` + count), `Report` (`ReportStatusBadge` + `vN` or `"Draft not started"`), `Updated`, `Action` (`"Review Study"` → `/clinical-review/:sessionId`).
- **API:** `GET /api/v1/clinical/queue?status=...` (dual-role deduplicated union).

---

## SCR-13 — Study Review & Report Workspace (`/clinical-review/:sessionId` — `ClinicalStudyReviewPage.tsx`)
- **Category / Shell:** Authenticated `AppShell` (nested `"Study Review & Report"`).
- **Roles:** Assigned `clinician_reviewer` (doctor actions + report editor + approve/reject/release + PDF); owning `researcher_analyst` (submit/resubmit/cancel/request-revision + read reports/events + clinician PDF).
- **Layout Blueprint:**
  1. **Header:** `Back to Clinical Review`, `Refresh`, `WorkflowStatusBadge`, `Tech: {lifecycleStatus}` badge, `v{workflowVersion}` badge, H1 `{patientPseudonym} — {studyTitle ?? studyType}`, owner/assigned doctor/AI-run count meta.
  2. **AI availability warning banner** when `!detail.aiInferenceAvailable`.
  3. **Workflow Actions Card:** `assignedDoctorSubject` input (on `SUBMIT_FOR_REVIEW`), `workflowNote` rationale input, server-driven buttons gated by `allowedNextActions`: `Submit for Doctor Review`, `Start Doctor Review`, `Return for Correction` (note req), `Resubmit After Correction`, `Cancel Submission` (note req), `Request New Report Revision` (note req).
  4. **Clinical Report Editor Card (`clinician_reviewer` only):** Detailed in `FIGMA_REPORT_AND_PDF_DESIGN_SPEC.md` §2. Includes Create/Save Draft, `Reset to saved vN`, Approve (`attestation` input + separate button), Reject (`reason` input + separate button), and **separate Release to Patient button**.
  5. **Private Clinical Notes Card (`clinician_reviewer`):** `POST .../notes`.
  6. **Report Version History & PDF Download List:** Shows every report version (`vN`, status, attribution, SHA-256) with `Download PDF` button (`GET .../reports/{reportId}/pdf`).
  7. **Audit / Review Timeline (`detail.events`):** Append-only chronological review events (`ClinicalReviewEventResponse`).
- **API:** All 15 session-scoped endpoints in `ClinicalWorkflowController.java` (see Traceability Matrix).

---

## SCR-14 — Research Models & Provenance (`/research` — `ResearchPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `system_admin` (**read-only for all roles**).
- **Layout Blueprint:**
  1. **Header:** H1 `"Research Models & Provenance"`, subtitle (explicitly states `"Read-only by design"`), `Refresh`.
  2. **3 KPI Cards:** `Live runtime status` (`READY` / `Unavailable` / status), `Registered model versions`, `Active for research`.
  3. **Active Model Input Contract Table:** `Modality` (`RAW_AUDIO_WAV`, `SPO2_1HZ_CSV`, `HR_1HZ_CSV`, `ANNOTATIONS_JSON`), `Contract Role` (`REQUIRED` / `ACCEPTED UNUSED` / `OPTIONAL UNUSED`), `Consumed by P6B` (`Yes — model input` vs `No — stored only`), `Expected Format`.
  4. **Registered Bundles & Calibration Lineage Cards:** `modelTag`, active badge, `calibrationKind`, `architecture`, `modelVersionId`, `createdAt`, `bundleSha256`, `calibratorSha256`.
  5. **Footer prototype note:** States retraining, replacement, and artifact manipulation are disabled.
- **API:** `GET /api/v1/models`, `GET /api/v1/models/active/runtime-readiness`, `GET /api/v1/models/active/input-contract`.
- **Do NOT add train/tune/upload/activate controls.**

---

## SCR-15 — Participant Portal (`/patient-portal` — `PatientPortalPage.tsx`)
- **Category / Shell:** Authenticated `AppShell` (patient-only sidebar: `My Portal`, `Account`).
- **Roles:** `patient` only.
- **Layout Blueprint:**
  1. **Hero Card (`.ss-hero-surface`):** `HeartHandshake` teal chip, `Participant Portal` badge, greeting `"Welcome back, {firstName}."`, `"My Profile"` button → `/settings`.
  2. **Horizontal Pill Tab Bar:** `Home`, `My Reports`, `My Participation`, `Consent & Privacy`.
  3. **Tab `home`:** 3 summary cards (`Released reports` count, `Sharing consent` status, `Account link` status), unlinked warning card if `!consent.linked`, CTA card `"Open My Reports"`, embedded `PatientConsentCard`.
  4. **Tab `reports` (`PatientReleasedReportsSection`):** Strictly **released-only** report cards (`Released by clinician` badge, `vN`, `Prior version` warning if superseded, `reportTitle`, `studyTitle`, `releasedAt`, `patientFacingSummary`, `clinicianConclusion`, `recommendations`, `approvedBySubject`, `releasedBySubject`, truncated `pdfSha256`, `"Download PDF"` button). *Zero raw recordings, clinical notes, AI snapshots, or asset manifests.*
  5. **Tab `participation`:** Static explanation + `Portal Account Link` + `Active Sharing Consent` + link to `/settings`.
  6. **Tab `privacy`:** `PatientConsentCard` with two-step withdrawal confirmation (`Withdraw sharing consent` → `Confirm withdrawal`). No self-grant exists.
  7. **Footer disclosure:** Non-clinical research disclaimer.
- **API:** `GET /api/v1/patient/consent`, `POST /api/v1/patient/consent/withdraw`, `GET /api/v1/patient/reports`, `GET /api/v1/patient/reports/{reportId}/pdf`. *(Legacy `/patient/summary` returns `403` by default — NOT mounted.)*

---

## SCR-16 — Administration Governance (`/admin` — `AdminGovernancePage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** `system_admin` only.
- **Layout Blueprint:**
  1. **Header:** Badges (`M4`, `system_admin Only`, `X-Tenant-ID` / `No Active Tenant Bound (D2)`), H1 `"Admin Governance & Audit Operations"`, links *(NOTE: current `<Link to="/patients">` in source is **broken for pure `system_admin` — omit in Figma, see BLK-05!**)*.
  2. **4-Tab Bar (`role="tablist"`):** `Users & Roles`, `Tenants ({n})`, `Reviewer Oversight`, `Audit Logs`. *(Provisional 5th tab recommendation flagged in **BLK-05**: `Patient Portal Links`, moving admin link UI out of `/patients`.)*
  3. **Tab `users` (`UserGovernancePanel`):** Pre-provision OIDC user form (`oidcIssuer`, `oidcSubject`, `displayName` → starts `PENDING_ACTIVATION`); searchable user directory + detail panel with status actions (`ACTIVE`/`SUSPENDED`), platform role grant/revoke (`system_admin`), tenant membership grant/revoke. *(Missing UI for membership status PATCH & force session revoke — **BLK-10**.)*
  4. **Tab `tenants` (`TenantGovernancePanel`):** Create tenant form (`tenantSlug`, `displayName`), tenants table (`tenantSlug`, `displayName`, `tenantId`, `tenantStatus`, bind/clear `X-Tenant-ID`). *(Missing UI for `PATCH .../status` — **BLK-10**.)*
  5. **Tab `assignments` (`ReviewerOversightPanel`):** D2 unset-tenant note, delegations table (`patientPseudonym` *always `null` in backend!*, `ownerSubject`, `reviewerSubject`, `assignedAt`, `sessionId`, `Revoke`). *(**BLK-05:** source link to `/recordings/:id` and `DELETE /sessions/.../assignments/...` button both fail with 403 for pure `system_admin`! Mark provisional until backend fixed.)*
  6. **Tab `audit` (`AuditGovernancePanel`):** Filters (`limit` 25/50/100/250/500, `outcome` ALL/ALLOW/DENY/ERROR, `actionType`, `actorSubject`), newest-first immutable table (`auditId`, `occurredAt`, `actorSubject`, `actorRole`, `actionType`, `targetResource`, `outcome`, `requestId`).
- **API:** See `GovernanceAdminController` + `RegistryAndAuditController` (`GET /api/v1/audit-logs`).

---

## SCR-17 — Account & Settings (`/settings` — `SettingsPage.tsx`)
- **Category / Shell:** Authenticated `AppShell`.
- **Roles:** All 5 roles (`SOMNISENSE_ROLES`).
- **Variants:**
  - **Patient-only:** Simplified `max-w-2xl` card displaying `displayName`, `accountStatus` badge (`Active`/`Pending`/`Suspended`), and `"Return to your portal"` → `/patient-portal`.
  - **Staff / Admin:** Full profile card (`oidcSubject`, `accountStatus`, `oidcIssuer`, `userId`, `platformRoles`, `tenantMemberships` list) + **Active Tenant Workspace (`X-Tenant-ID`)** card with member tenant switcher dropdown + `system_admin`-only manual Tenant UUID bind form (`UUID_PATTERN` validated).
- **API:** `GET /api/v1/auth/me`.

---

## SCR-18 — Gateway Session Utility (`/gateway-access` — `GatewayAccessPage.tsx`)
- **Category / Shell:** Authenticated `AppShell` (not in sidebar; secondary diagnostic route).
- **Roles:** All 5 roles.
- **Layout Blueprint:** Session context card (`subject`, `roles` badges), `"Query /api/v1/models"` connectivity probe button, `"Return to Overview"` link.
- **API:** `GET /api/v1/models` (on demand).

---

## SCR-19 — Optional Simulator (`/simulator` — `SimulatorPage.tsx`) — *EXCLUDED FROM PRIMARY RELEASE 1*
- **Classification:** Optional / **Disabled by default** (`SOMNISENSE_SIMULATOR_ENABLED=false`, HTTP `501 SIMULATOR_SERVICE_DISABLED` when off; `advancedOnly: true` collapsed in sidebar).
- **Roles:** `researcher_analyst` only.
- **Do NOT include in core Release 1 Figma flows**; document only as optional retrospective playback sandbox (`POST`/`GET`/`DELETE /api/v1/sessions/{id}/simulator/playbacks`, `/control`, `/window`).

---

## SCR-20 — Not Found Fallback (`*` — `NotFoundPage.tsx`)
- **Category / Shell:** Inside `AppShell`.
- **Layout Blueprint:** H1 `"Route Not Found"`, `EmptyState` with `HTTP 404 · UNKNOWN ROUTE` badge, echoes `location.pathname`, primary CTA `"Return to Overview"` → `/`.
