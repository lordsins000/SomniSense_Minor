# SOMNISENSE ADVANCED — Backend Traceability Matrix

**Source Baseline:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (+ local uncommitted working tree).  
**Coverage:** All **11 Spring Boot controllers (91 mapped handler methods)**, all **8 FastAPI internal inference endpoints**, and summary of **10 optional FastAPI simulator endpoints**.

---

## 1. Spring Boot Gateway Traceability (Browser-Facing `/api/v1/**` & `/dev-auth/**`)

### 1.1 Auth & Local Dev (`AuthController.java`, `LocalDevAuthController.java`, `GovernanceAdminController.java`)
| Figma Screen / Component | UI Action / Field | HTTP & Path | Req / Resp DTO | Guard | Service / Handler | Entity / Table | Source Line |
|---|---|---|---|---|---|---|---|
| App bootstrap (`csrf.ts`) | CSRF cookie init | `GET /api/v1/auth/csrf` | `—` → `CsrfBootstrapResponse` | `permitAll` | `AuthController.csrf` | Cookie `XSRF-TOKEN` | `AuthController.java:66-73` |
| `SessionStatusControl` | Sign out | `POST /api/v1/auth/logout` | `—` → `LogoutResponse(loggedOut, idpLogoutUrl)` | Authenticated (incl. suspended/pending) | `SecurityContextLogoutHandler`, `SessionRevocationService`, `AuditService` | `SPRING_SESSION`, `audit_logs` | `AuthController.java:79-104` |
| SCR-17 `/settings`, `AuthProvider` | Load current account | `GET /api/v1/auth/me` | `—` → `UserAccountDetailResponse` | `isAuthenticated()` (incl. pending) | `IdentityLifecycleService` | `users`, `platform_roles`, `tenant_memberships` | `GovernanceAdminController.java:40-44` |
| SCR-02/03 `LocalDevAuthDialog` *(dev only)* | Mint local JWT | `POST /dev-auth/token` | `TokenRequest(subject, roles)` → `TokenResponse` | `@Profile("local")` + `local-dev-auth-enabled=true` | `LocalDevAuthController` | `users` (local provision) | `LocalDevAuthController.java:51-62` |

### 1.2 Administration & Audit (`GovernanceAdminController.java`, `RegistryAndAuditController.java`)
| Figma Screen / Panel | UI Action | HTTP & Path | Req / Resp DTO | Guard | Entity / Table | Source Line |
|---|---|---|---|---|---|---|
| SCR-16 `UserGovernancePanel` | List users | `GET /api/v1/admin/users` | `—` → `List<UserAccountResponse>` | `hasRole('system_admin')` | `users` | `GovernanceAdminController.java:46-52` |
| SCR-16 `UserGovernancePanel` | Pre-provision OIDC user | `POST /api/v1/admin/users` | `ProvisionUserRequest` → `201 UserAccountDetailResponse` | `system_admin` | `users` (`PENDING_ACTIVATION`) | `:54-68` |
| SCR-16 `UserGovernancePanel` | User detail | `GET /api/v1/admin/users/{userId}` | `—` → `UserAccountDetailResponse` | `system_admin` | `users`, `platform_roles`, `tenant_memberships` | `:79-83` |
| SCR-16 `UserGovernancePanel` | Activate / suspend user | `PATCH /api/v1/admin/users/{userId}/status` | `AccountStatusUpdateRequest` → `UserAccountResponse` | `system_admin` (no self-suspend/last-admin) | `users`, `SPRING_SESSION` | `:85-93` |
| *Backend-only (`BLK-10`)* | Force revoke sessions | `POST /api/v1/admin/users/{userId}/sessions/revoke` | `—` → `{userId, revokedSessions}` | `system_admin` | `SPRING_SESSION` | `:95-103` |
| SCR-16 `UserGovernancePanel` | List user memberships | `GET /api/v1/admin/users/{userId}/memberships` | `—` → `List<TenantMembershipResponse>` | `system_admin` | `tenant_memberships` | `:105-109` |
| SCR-16 `UserGovernancePanel` | Grant tenant membership | `PUT /api/v1/admin/tenants/{tenantId}/memberships` | `GrantTenantMembershipRequest` → `TenantMembershipResponse` | `system_admin` (no self-grant) | `tenant_memberships` | `:139-148` |
| *Backend-only (`BLK-10`)* | Update membership status | `PATCH /api/v1/admin/tenants/{tenantId}/memberships/{userId}/{tenantRole}/status` | `MembershipStatusUpdateRequest` → `TenantMembershipResponse` | `system_admin` | `tenant_memberships` | `:150-160` |
| SCR-16 `UserGovernancePanel` | Revoke tenant membership | `DELETE /api/v1/admin/tenants/{tenantId}/memberships/{userId}/{tenantRole}` | `—` → `204` | `system_admin` | `tenant_memberships` | `:162-171` |
| SCR-16 `UserGovernancePanel` | Grant platform role | `PUT /api/v1/admin/users/{userId}/platform-roles/{roleName}` | `—` → `UserAccountDetailResponse` | `system_admin` (no self-promo) | `platform_roles` | `:173-181` |
| SCR-16 `UserGovernancePanel` | Revoke platform role | `DELETE /api/v1/admin/users/{userId}/platform-roles/{roleName}` | `—` → `UserAccountDetailResponse` | `system_admin` (no self/last-admin) | `platform_roles` | `:183-191` |
| SCR-16 `TenantGovernancePanel` | List tenants | `GET /api/v1/admin/tenants` | `—` → `List<TenantResponse>` | `system_admin` | `tenants` | `:111-117` |
| SCR-16 `TenantGovernancePanel` | Create tenant | `POST /api/v1/admin/tenants` | `CreateTenantRequest` → `201 TenantResponse` | `system_admin` | `tenants` | `:119-127` |
| *Backend-only (`BLK-10`)* | Update tenant status | `PATCH /api/v1/admin/tenants/{tenantId}/status` | `TenantStatusUpdateRequest` → `TenantResponse` | `system_admin` | `tenants` | `:129-137` |
| SCR-16 `ReviewerOversightPanel` | List tenant assignments | `GET /api/v1/admin/assignments` (`X-Tenant-ID?`) | `—` → `List<AdminReviewerAssignmentResponse>` (`patientPseudonym=null`) | `system_admin` | `session_reviewer_assignments` | `:70-77` |
| SCR-06* (`BLK-05`) | List all patient links | `GET /api/v1/admin/patient-links` (`X-Tenant-ID` req) | `—` → `List<AdminPatientUserLinkDetailResponse>` (`patientPseudonym=null`) | `system_admin` | `patient_user_links` | `:193-200` |
| SCR-06* (`BLK-05`) | List patient links | `GET /api/v1/admin/patients/{patientId}/user-links` (`X-Tenant-ID` req) | `—` → `List<AdminPatientUserLinkDetailResponse>` | `system_admin` | `patient_user_links` | `:202-210` |
| SCR-06* (`BLK-05`) | Create 1:1 link | `PUT /api/v1/admin/patients/{patientId}/user-links/{userId}` (`X-Tenant-ID` req) | `—` → `PatientUserLinkResponse` | `system_admin` (non-synthetic, ACTIVE) | `patient_user_links` | `:212-221` |
| SCR-06* (`BLK-05`) | Revoke 1:1 link | `DELETE /api/v1/admin/patients/{patientId}/user-links/{userId}` (`X-Tenant-ID` req) | `—` → `204` | `system_admin` | `patient_user_links` | `:223-232` |
| SCR-16 `AuditGovernancePanel` | Query audit logs | `GET /api/v1/audit-logs?limit&outcome&actionType&actorSubject` | `—` → `List<AuditLogResponse>` | `system_admin` + `requireActiveAdminActor` | `audit_logs` (`limit` 1..500) | `RegistryAndAuditController.java:57-104` |

### 1.3 Participants & Consent (`PatientController.java`)
All 6 endpoints require `hasAnyRole('researcher_analyst','clinician_reviewer')` (`system_admin` & `patient` denied).

| Figma Screen | Action | HTTP & Path | DTOs | Table | Line |
|---|---|---|---|---|---|
| SCR-06 `PatientDirectoryPanel` | List/filter patients | `GET /api/v1/patients?cohortOrigin&q&limit=100` | `List<PatientRecordResponse>` | `patients` | `PatientController.java:38-48` |
| SCR-06 `PatientDirectoryPanel` | Register patient | `POST /api/v1/patients` | `CreatePatientRequest` → `201 PatientRecordResponse` | `patients` | `:50-61` |
| SCR-06 `PatientProfileAndConsentPanel` | Get detail | `GET /api/v1/patients/{patientId}` | `PatientRecordResponse` | `patients` | `:63-71` |
| SCR-06 `PatientProfileAndConsentPanel` | Update profile | `PUT /api/v1/patients/{patientId}` | `UpdatePatientRequest` → `PatientRecordResponse` | `patients` | `:73-82` |
| SCR-06 `PatientProfileAndConsentPanel` | Get consent | `GET /api/v1/patients/{patientId}/consent` | `PatientConsentStatusResponse` | `patient_consent_events` | `:84-92` |
| SCR-06 `PatientProfileAndConsentPanel` | Record consent | `POST /api/v1/patients/{patientId}/consent` | `RecordPatientConsentRequest` → `201 PatientConsentStatusResponse` | `patient_consent_events` | `:94-107` |

### 1.4 Sessions, Quality, Runs, Timeline & Assignments (`SessionController.java`)
| Figma Screen | Action | HTTP & Path | DTOs | Guard | Service → Entity / Downstream | Line |
|---|---|---|---|---|---|---|
| SCR-05/07 | List sessions | `GET /api/v1/sessions` | `List<SessionResponse>` | Researcher/Clinician | `SessionService` → `recording_sessions` | `SessionController.java:52-56` |
| SCR-07 `CreateSessionDialog` | Create session | `POST /api/v1/sessions` | `CreateSessionRequest` → `201 SessionResponse` | `researcher_analyst` | `SessionService` → `recording_sessions`, `patients` | `:58-70` |
| SCR-08 | Session detail | `GET /api/v1/sessions/{sessionId}` | `SessionResponse` | `canReadSession` | `SessionService` → `recording_sessions`, `stream_assets` | `:72-76` |
| SCR-08 (legacy) | Upload stream (multipart) | `PUT /api/v1/sessions/{sessionId}/streams/{streamKind}` | `MultipartFile` → `StreamAssetResponse` | `canModifySession` + pre-multipart filter | `StreamIngestService` → `stream_assets` | `:78-92` |
| SCR-08 (legacy) | Upload stream (octet) | `PUT /api/v1/sessions/{sessionId}/streams/{streamKind}` | raw bytes → `StreamAssetResponse` | Same | `StreamIngestService` → `stream_assets` | `:94-108` |
| SCR-08 (legacy) | List/get streams | `GET .../streams` & `GET .../streams/{streamKind}` | `StreamAssetResponse` | `canReadSession` | `stream_assets` | `:110-124` |
| SCR-08 `ReviewerAssignmentsCard` | Assign reviewer | `PUT /api/v1/sessions/{sessionId}/assignments` | `AssignReviewerRequest` → `ReviewerAssignmentResponse` | `canManageAssignments` | `SessionService` → `session_reviewer_assignments` | `:126-134` |
| SCR-08 (`BLK-05` in `/admin`) | Revoke reviewer | `DELETE /api/v1/sessions/{sessionId}/assignments/{reviewerSubject}` | `204` | `canManageAssignments` *(owner only!)* | `session_reviewer_assignments` | `:136-145` |
| SCR-09 `QualityEligibilityCard` | Run QC (**BLK-03**) | `POST /api/v1/sessions/{sessionId}/quality-check` | `QualityCheckRequest?` → `201 QualityAssessmentResponse` | `canModifySession` | `InferenceOrchestrationService` → FastAPI `/internal/v1/quality-audit` → `signal_quality_assessments` | `:147-158` |
| SCR-09 `QualityAssessmentInspector` | List QC history | `GET /api/v1/sessions/{sessionId}/quality` | `List<QualityAssessmentResponse>` | `canReadSession` | `signal_quality_assessments` | `:160-167` |
| SCR-10 `InitiateInferenceDialog` | Dispatch run | `POST /api/v1/sessions/{sessionId}/runs` | `CreateRunRequest?` → `202 PredictionRunResponse` | `canModifySession` | `InferenceOrchestrationService` → `prediction_runs`, `prediction_run_asset_inputs` → worker → FastAPI `/internal/v1/infer` | `:169-182` |
| SCR-10/11 | List / get runs | `GET .../runs`, `GET .../runs/{runId}` | `PredictionRunResponse` | `canReadSession` | `prediction_runs` | `:184-201` |
| SCR-11 `EventIntervalsTable` | List events | `GET .../runs/{runId}/events` | `List<PredictedEventResponse>` | `canReadSession` | `predicted_event_intervals` | `:203-211` |
| SCR-11 `EventTimelineViewer` | Timeline slice | `GET .../runs/{runId}/timeline?startS&endS&downsampleFactor` | `TimelineSliceApiResponse` | `canReadSession` | FastAPI `/internal/v1/timeline-slice` (reads `.npz`) | `:213-224` |

### 1.5 Study Assets, Readiness, Provenance & Models (`StudyAssetController.java`, `RegistryAndAuditController.java`, `SimulatorController.java`)
| Figma Screen | Action | HTTP & Path | DTOs | Guard | Service → Entity / FastAPI | Line |
|---|---|---|---|---|---|---|
| SCR-05/14/18 | List models | `GET /api/v1/models` | `List<ModelVersionResponse>` | 4 staff roles | `model_versions` | `RegistryAndAuditController.java:46-55` |
| SCR-05/08/14 | Live runtime readiness | `GET /api/v1/models/active/runtime-readiness` | `RuntimeReadinessResponse` | 4 staff roles | `ModelRuntimeReadinessService` → disk manifest + FastAPI `/health` | `StudyAssetController.java:50-54` |
| SCR-08/14 | Active input contract | `GET /api/v1/models/active/input-contract` | `ActiveModelInputContractResponse` | 4 staff roles | `StudyReadinessService` | `:66-70` |
| SCR-10 | Run provenance | `GET /api/v1/sessions/{sessionId}/runs/{runId}/provenance` | `RunProvenanceResponse` | `canReadSession` | `prediction_runs`, `prediction_run_asset_inputs` | `:56-64` |
| SCR-08 | Get / update metadata | `GET`/`PUT /api/v1/sessions/{sessionId}/metadata` | `UpdateStudyMetadataRequest` → `StudyMetadataResponse` | `canReadSession` / `canModifySession` | `recording_sessions` | `:72-89` |
| SCR-08 `MultiFileUploadPanel` | Multi-file upload | `POST /api/v1/sessions/{sessionId}/assets/upload` | `files[]` → `MultiFileUploadResponse` | `canModifySession` + pre-multipart filter | `StudyAssetService` + `RecordingInspectorService` → `study_asset_versions` | `:91-101` |
| SCR-08 `AssetVersionHistoryCard` | List versions | `GET /api/v1/sessions/{sessionId}/assets` | `List<StudyAssetVersionResponse>` | `canReadSession` | `study_asset_versions` | `:103-110` |
| SCR-08 `AssetVersionHistoryCard` | Mapping history | `GET .../assets/{assetVersionId}/mappings` | `List<AssetMappingDecisionResponse>` | `canReadSession` | `asset_mapping_decisions` | `:112-120` |
| SCR-08 `GuidedMappingModal` | Confirm / remap | `POST .../assets/{assetVersionId}/mapping` | `ConfirmAssetMappingRequest` → `StudyAssetVersionResponse` | `canModifySession` | `StudyAssetService` → new immutable version + `asset_mapping_decisions` (**BLK-01**) | `:122-131` |
| SCR-08 `StudyReadinessPanel` | Readiness check | `GET /api/v1/sessions/{sessionId}/readiness` | `StudyReadinessResponse` | `canReadSession` | `StudyReadinessService` (+ live probe outside tx) | `:133-140` |
| SCR-08 `StudyReadinessPanel` | Submit study | `POST /api/v1/sessions/{sessionId}/submit` | `SubmitStudyResponse` | `canModifySession` | `StudyAssetService` → `recording_sessions` | `:142-149` |
| SCR-08 `AssetVersionHistoryCard` | Download original | `GET .../assets/{assetVersionId}/download` | `InputStreamResource` (`nosniff`, `X-Content-SHA256`) | `canReadSession` | `LocalFilesystemBlobStorageAdapter` | `:151-168` |
| SCR-08 `FinalizeSessionDialog` | **Finalize study (CORE)** | `POST /api/v1/sessions/{sessionId}/finalize` | `SessionFinalizeResponse` | `canModifySession` | `RecordingFinalizationService` + `StreamValidator` *(in `SimulatorController`!)* | `SimulatorController.java:34-41` |
| SCR-19 *(Excluded)* | Optional simulator playbacks (5 routes) | `POST`/`GET`/`DELETE /simulator/playbacks*`, `/control`, `/window` | Playback DTOs | `canModifySession` | Disabled by default (`501 SIMULATOR_SERVICE_DISABLED`) | `SimulatorController.java:43-97` |

### 1.6 Clinical Workflow, Reports, Notifications & Patient Portal
| Controller | Method & Path | Guard | DTOs / Table | Line |
|---|---|---|---|---|
| `ClinicalWorkflowController` | `GET /api/v1/clinical/queue?status` | Researcher / Clinician | `List<ClinicalReviewQueueItemResponse>` | `:44-51` |
| `ClinicalWorkflowController` | `GET /api/v1/clinical/sessions/{id}/review` | `canReadSession` | `ClinicalStudyReviewDetailResponse` | `:53-60` |
| `ClinicalWorkflowController` | `POST .../submit-for-review` | `canModifySession` | `SubmitForReviewRequest` → `recording_sessions`, `clinical_review_events`, `workflow_notifications` | `:62-70` |
| `ClinicalWorkflowController` | `POST .../start-review` | `clinician_reviewer` + `canReadSession` | `TransitionWorkflowRequest` | `:72-84` |
| `ClinicalWorkflowController` | `POST .../return-for-correction` | `clinician_reviewer` + `canReadSession` | `TransitionWorkflowRequest` (note req) | `:86-94` |
| `ClinicalWorkflowController` | `POST .../resubmit` | `canModifySession` | `TransitionWorkflowRequest` | `:96-108` |
| `ClinicalWorkflowController` | `POST .../cancel-review` | `canModifySession` | `TransitionWorkflowRequest` (note req) | `:110-118` |
| `ClinicalWorkflowController` | `POST .../request-revision` | `canReadSession` | `RequestRevisionRequest` (note req) | `:120-128` |
| `ClinicalWorkflowController` | `POST .../notes` | `clinician_reviewer` + `canReadSession` | `AddClinicalNoteRequest` → `clinical_review_events` | `:130-138` |
| `ClinicalWorkflowController` | `GET .../reports` | `canReadSession` | `List<ClinicalReportResponse>` (`clinical_reports`) | `:140-147` |
| `ClinicalWorkflowController` | `POST .../reports` | `clinician_reviewer` + `canReadSession` | `CreateClinicalReportRequest` → `clinical_reports` | `:149-157` |
| `ClinicalWorkflowController` | `PUT .../reports/{reportId}` | `clinician_reviewer` + `canReadSession` | `UpdateClinicalReportRequest` (`versionLock`) | `:159-168` |
| `ClinicalWorkflowController` | `POST .../reports/{reportId}/approve` | `clinician_reviewer` + `canReadSession` | `ApproveClinicalReportRequest` → dual PDFs committed | `:170-184` |
| `ClinicalWorkflowController` | `POST .../reports/{reportId}/reject` | `clinician_reviewer` + `canReadSession` | `RejectClinicalReportRequest` (`reason`) | `:186-195` |
| `ClinicalWorkflowController` | `POST .../reports/{reportId}/release` | `clinician_reviewer` + `canReadSession` | `ReleaseClinicalReportRequest` → V25 recipient lookup | `:197-210` |
| `ClinicalWorkflowController` | `GET .../reports/{reportId}/pdf` | `canReadSession` | Clinician PDF stream (`nosniff`, `X-Content-SHA256`) | `:212-230` |
| `NotificationController` | `GET /api/v1/notifications`, `/unread-count`, `POST /{id}/read` | Researcher / Clinician / Patient | `workflow_notifications` | `NotificationController.java:28-47` |
| `PatientPortalController` | `GET /api/v1/patient/consent`, `POST /consent/withdraw` | `patient` | `patient_consent_events` | `:42-59` |
| `PatientPortalController` | `GET /api/v1/patient/summary`, `/summary/sessions/{id}` | `patient` | **Disabled `403 LEGACY_PATIENT_SUMMARY_DISABLED`** | `:61-78` |
| `PatientPortalController` | `GET /api/v1/patient/reports`, `/{reportId}`, `/{reportId}/pdf` | `patient` + active link + `GRANTED` consent + `RELEASED` | `PatientReleasedReportResponse` / `patient_pdf_storage_uri` | `:80-116` |

---

## 2. Internal-Only FastAPI Inference Endpoints (`inference_service/somnisense_inference/main.py` — NEVER Called by Browser)

All require `X-Internal-Service-Token` (`hmac.compare_digest`, loopback `127.0.0.1:8090`, OpenAPI docs disabled).

| Method & Path | Request Schema | Response Schema | Called By (Spring Boot) | Line |
|---|---|---|---|---|
| `GET /internal/v1/health` | — | `HealthResponse` (always HTTP 200; `DEGRADED` if bundle invalid) | `FastApiInferenceClient.fetchRuntimeHealth` | `main.py:195` |
| `GET /internal/v1/liveness` | — | `{"status":"UP"}` | Ops probe | `:251` |
| `GET /internal/v1/readiness` | — | `{"status":"UP"}` (200) / `{"status":"DOWN"}` (503) | Ops probe | `:256` |
| `GET /internal/v1/cuda-status` | — | `{"busy", "active_slot"}` | Ops probe | `:263` |
| `GET /internal/v1/metrics` | — | bounded request/GPU counters | Ops probe | `:270` |
| `POST /internal/v1/quality-audit` | `QualityAuditRequest` *(no column mapping!)* | `QualityAuditResponse` (`phase6b_qc_24_v1`) | `InferenceOrchestrationService.triggerQualityCheck` | `:276` |
| `POST /internal/v1/infer` | `InferRequest` + optional GPU lease headers *(WAV + SpO₂ only!)* | `InferResponse` (`P6B_Hardened6B_DualPath_PlattCal_v1`) | Queue worker in `InferenceOrchestrationService` | `:301` |
| `POST /internal/v1/timeline-slice` | `TimelineSliceRequest` | `TimelineSliceResponse` (1 Hz arrays from `.npz`) | `SessionController` timeline handler | `:339` |

*(Optional separate simulator service on `127.0.0.1:8091`, disabled by default, exposes 10 internal `/internal/v1/*` routes under its own `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` — excluded from Release 1 core blueprint.)*
