import type {
  CalibrationStatus,
  CohortOrigin,
  JobStatus,
  OperatingRegime,
  SessionLifecycleStatus,
  SyncContract,
} from './index';
import type { ClinicalWorkflowStatus, StudyType } from './p2';

export type ClinicalReportStatus =
  | 'DRAFT'
  | 'UNDER_REVIEW'
  | 'APPROVED'
  | 'REJECTED'
  | 'RELEASED';

export type ClinicalReviewEventType =
  | 'SUBMITTED_FOR_REVIEW'
  | 'REVIEW_STARTED'
  | 'CLINICAL_NOTE'
  | 'RETURNED_FOR_CORRECTION'
  | 'RESUBMITTED'
  | 'APPROVED'
  | 'REJECTED'
  | 'CANCELLED'
  | 'REPORT_VERSION_CREATED'
  | 'REPORT_RELEASED'
  | 'REVISION_REQUESTED';

export type AiReviewDisposition =
  | 'NO_AI_RUN_AVAILABLE'
  | 'REVIEWED_AGREED'
  | 'REVIEWED_MODIFIED'
  | 'REVIEWED_OVERRIDDEN'
  | 'REVIEWED_INSUFFICIENT_QUALITY';

export type WorkflowNotificationType =
  | 'STUDY_SUBMITTED_FOR_REVIEW'
  | 'STUDY_RETURNED_FOR_CORRECTION'
  | 'STUDY_RESUBMITTED'
  | 'STUDY_REJECTED'
  | 'STUDY_CANCELLED'
  | 'REPORT_APPROVED'
  | 'REPORT_RELEASED'
  | 'REVISION_REQUESTED';

export type NotificationRecipientRole =
  | 'researcher_analyst'
  | 'clinician_reviewer'
  | 'patient';

export interface SubmitForReviewRequest {
  assignedDoctorSubject?: string;
  note?: string;
  expectedWorkflowVersion?: number;
}

export interface TransitionWorkflowRequest {
  note?: string;
  expectedWorkflowVersion?: number;
}

export interface RequestRevisionRequest {
  note: string;
  expectedWorkflowVersion?: number;
}

export interface AddClinicalNoteRequest {
  note: string;
  reportId?: string;
}

export interface CreateClinicalReportRequest {
  predictionRunId?: string;
  reportTitle: string;
  clinicalIndication?: string;
  studyFindingsNotes?: string;
  clinicianConclusion?: string;
  recommendations?: string;
  patientFacingSummary?: string;
  aiReviewDisposition?: AiReviewDisposition;
}

export interface UpdateClinicalReportRequest {
  reportTitle?: string;
  clinicalIndication?: string;
  studyFindingsNotes?: string;
  clinicianConclusion?: string;
  recommendations?: string;
  patientFacingSummary?: string;
  aiReviewDisposition?: AiReviewDisposition;
  expectedVersionLock?: number;
}

export interface ApproveClinicalReportRequest {
  attestation?: string;
  expectedVersionLock?: number;
  expectedWorkflowVersion?: number;
}

export interface RejectClinicalReportRequest {
  reason: string;
  expectedVersionLock?: number;
  expectedWorkflowVersion?: number;
}

export interface ReleaseClinicalReportRequest {
  expectedVersionLock?: number;
  expectedWorkflowVersion?: number;
}

export interface ClinicalReviewQueueItemResponse {
  sessionId: string;
  patientId: string;
  patientPseudonym: string;
  cohortOrigin: CohortOrigin;
  studyTitle: string | null;
  studyType: StudyType;
  lifecycleStatus: SessionLifecycleStatus;
  clinicalWorkflowStatus: ClinicalWorkflowStatus;
  workflowVersion: number;
  ownerSubject: string;
  assignedDoctorSubject: string | null;
  clinicalReviewSubmittedAt: string | null;
  clinicalStatusUpdatedAt: string | null;
  reportCount: number;
  currentReportStatus: ClinicalReportStatus | null;
  currentReportVersion: number | null;
  predictionRunCount: number;
  latestRunStatus: JobStatus | null;
}

export interface ClinicalReviewEventResponse {
  eventId: string;
  sessionId: string;
  reportId: string | null;
  eventType: ClinicalReviewEventType;
  fromStatus: string | null;
  toStatus: string | null;
  clinicalNote: string | null;
  actorSubject: string;
  actorRole: string;
  requestId: string;
  createdAt: string;
}

export interface ClinicalReportAssetSnapshotItem {
  assetVersionId: string;
  streamKind: string | null;
  versionNumber: number;
  originalFilename: string;
  sha256Hex: string;
  byteSize: number;
}

export interface ClinicalReportAiSnapshotDto {
  runId: string;
  jobStatus: JobStatus;
  modelTag: string | null;
  modelBundleSha256: string | null;
  operatingRegime: OperatingRegime | null;
  calibrationStatus: CalibrationStatus | null;
  syncContractUsed: SyncContract | null;
  abstainPct: number | null;
  eventRatePerValidHour: number | null;
  outputNpzSha256: string | null;
  completedAt: string | null;
  researchSupportOnly: boolean;
  notice: string;
}

export interface ClinicalReportResponse {
  reportId: string;
  tenantId: string;
  sessionId: string;
  patientId: string;
  patientPseudonym: string;
  predictionRunId: string | null;
  versionNumber: number;
  supersedesReportId: string | null;
  reportStatus: ClinicalReportStatus;
  currentVersion: boolean;
  versionLock: number;
  modelTag: string | null;
  modelBundleSha256: string | null;
  inputSnapshotSha256: string | null;
  assetSnapshot: ClinicalReportAssetSnapshotItem[];
  aiOutputSnapshot: ClinicalReportAiSnapshotDto | null;
  reportTitle: string;
  clinicalIndication: string | null;
  studyFindingsNotes: string | null;
  clinicianConclusion: string | null;
  recommendations: string | null;
  patientFacingSummary: string | null;
  aiReviewDisposition: AiReviewDisposition | null;
  createdBySubject: string;
  createdAt: string;
  updatedAt: string;
  updatedBySubject: string | null;
  approvedBySubject: string | null;
  approvedAt: string | null;
  approvalAttestation: string | null;
  rejectedBySubject: string | null;
  rejectedAt: string | null;
  rejectionReason: string | null;
  releasedBySubject: string | null;
  releasedAt: string | null;
  reportSha256: string | null;
  pdfSha256: string | null;
  pdfByteSize: number | null;
  pdfAvailable: boolean;
  disclaimer: string;
}

export interface ClinicalStudyReviewDetailResponse {
  sessionId: string;
  patientId: string;
  patientPseudonym: string;
  cohortOrigin: CohortOrigin;
  studyTitle: string | null;
  studyType: StudyType;
  recordingStartedAt: string | null;
  recordingEndedAt: string | null;
  recordingTimezone: string | null;
  studyNotes: string | null;
  lifecycleStatus: SessionLifecycleStatus;
  clinicalWorkflowStatus: ClinicalWorkflowStatus;
  workflowVersion: number;
  ownerSubject: string;
  assignedDoctorSubject: string | null;
  clinicalReviewSubmittedAt: string | null;
  clinicalReviewSubmittedBy: string | null;
  clinicalStatusUpdatedAt: string | null;
  clinicalStatusUpdatedBy: string | null;
  allowedNextActions: string[];
  reports: ClinicalReportResponse[];
  events: ClinicalReviewEventResponse[];
  predictionRunCount: number;
  aiInferenceAvailable: boolean;
  aiAvailabilityNotice: string;
}

export interface PatientReleasedReportResponse {
  reportId: string;
  sessionId: string;
  patientPseudonym: string;
  studyTitle: string | null;
  studyType: StudyType;
  recordingStartedAt: string | null;
  recordingTimezone: string | null;
  versionNumber: number;
  currentVersion: boolean;
  reportTitle: string;
  patientFacingSummary: string | null;
  clinicianConclusion: string | null;
  recommendations: string | null;
  approvedBySubject: string | null;
  approvedAt: string | null;
  releasedBySubject: string | null;
  releasedAt: string | null;
  reportSha256: string | null;
  pdfSha256: string | null;
  pdfByteSize: number | null;
  pdfAvailable: boolean;
  clinicalDisclaimer: string;
}

export interface WorkflowNotificationResponse {
  notificationId: string;
  recipientRole: NotificationRecipientRole;
  notificationType: WorkflowNotificationType;
  sessionId: string;
  reportId: string | null;
  title: string;
  message: string;
  createdBySubject: string;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationUnreadCountResponse {
  unreadCount: number;
}
