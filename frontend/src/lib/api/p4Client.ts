import type { ClinicalWorkflowStatus } from '@/types/api/p2';
import type {
  AddClinicalNoteRequest,
  ApproveClinicalReportRequest,
  ClinicalReportResponse,
  ClinicalReviewEventResponse,
  ClinicalReviewQueueItemResponse,
  ClinicalStudyReviewDetailResponse,
  CreateClinicalReportRequest,
  NotificationUnreadCountResponse,
  PatientReleasedReportResponse,
  RejectClinicalReportRequest,
  ReleaseClinicalReportRequest,
  RequestRevisionRequest,
  SubmitForReviewRequest,
  TransitionWorkflowRequest,
  UpdateClinicalReportRequest,
  WorkflowNotificationResponse,
} from '@/types/api/p4';
import type { ApiClient } from './client';
import { ApiClientError } from './errors';

const SAFE_UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

function assertUuid(value: string, label: string): string {
  const trimmed = value.trim();
  if (!SAFE_UUID_PATTERN.test(trimmed)) {
    throw new ApiClientError({
      kind: 'config',
      status: null,
      code: `INVALID_${label.toUpperCase()}_ID`,
      title: `Invalid ${label} Identifier`,
      message: `${label} identifier must be a valid UUID.`,
      retryable: false,
    });
  }
  return trimmed;
}

function triggerBlobDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  try {
    document.body.appendChild(anchor);
    anchor.click();
  } finally {
    anchor.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}

export function listClinicalReviewQueue(
  apiClient: ApiClient,
  status?: ClinicalWorkflowStatus,
  signal?: AbortSignal,
) {
  const query = status ? `?status=${encodeURIComponent(status)}` : '';
  return apiClient.get<ClinicalReviewQueueItemResponse[]>(`/clinical/queue${query}`, { signal });
}

export function getClinicalStudyReview(apiClient: ApiClient, sessionId: string, signal?: AbortSignal) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.get<ClinicalStudyReviewDetailResponse>(`/clinical/sessions/${encodeURIComponent(id)}/review`, { signal });
}

export function submitStudyForDoctorReview(apiClient: ApiClient, sessionId: string, body: SubmitForReviewRequest) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalStudyReviewDetailResponse, SubmitForReviewRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/submit-for-review`,
    body,
  );
}

export function startClinicalReview(apiClient: ApiClient, sessionId: string, body: TransitionWorkflowRequest = {}) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalStudyReviewDetailResponse, TransitionWorkflowRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/start-review`,
    body,
  );
}

export function returnStudyForCorrection(apiClient: ApiClient, sessionId: string, body: TransitionWorkflowRequest) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalStudyReviewDetailResponse, TransitionWorkflowRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/return-for-correction`,
    body,
  );
}

export function resubmitStudyForReview(apiClient: ApiClient, sessionId: string, body: TransitionWorkflowRequest = {}) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalStudyReviewDetailResponse, TransitionWorkflowRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/resubmit`,
    body,
  );
}

export function cancelClinicalReview(apiClient: ApiClient, sessionId: string, body: TransitionWorkflowRequest) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalStudyReviewDetailResponse, TransitionWorkflowRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/cancel-review`,
    body,
  );
}

export function requestClinicalRevision(apiClient: ApiClient, sessionId: string, body: RequestRevisionRequest) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalStudyReviewDetailResponse, RequestRevisionRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/request-revision`,
    body,
  );
}

export function addClinicalNote(apiClient: ApiClient, sessionId: string, body: AddClinicalNoteRequest) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalReviewEventResponse, AddClinicalNoteRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/notes`,
    body,
  );
}

export function createClinicalReportVersion(
  apiClient: ApiClient,
  sessionId: string,
  body: CreateClinicalReportRequest,
) {
  const id = assertUuid(sessionId, 'Session');
  return apiClient.post<ClinicalReportResponse, CreateClinicalReportRequest>(
    `/clinical/sessions/${encodeURIComponent(id)}/reports`,
    body,
  );
}

export function updateClinicalReportDraft(
  apiClient: ApiClient,
  sessionId: string,
  reportId: string,
  body: UpdateClinicalReportRequest,
) {
  const sId = assertUuid(sessionId, 'Session');
  const rId = assertUuid(reportId, 'Report');
  return apiClient.put<ClinicalReportResponse, UpdateClinicalReportRequest>(
    `/clinical/sessions/${encodeURIComponent(sId)}/reports/${encodeURIComponent(rId)}`,
    body,
  );
}

export function approveClinicalReport(
  apiClient: ApiClient,
  sessionId: string,
  reportId: string,
  body: ApproveClinicalReportRequest = {},
) {
  const sId = assertUuid(sessionId, 'Session');
  const rId = assertUuid(reportId, 'Report');
  return apiClient.post<ClinicalReportResponse, ApproveClinicalReportRequest>(
    `/clinical/sessions/${encodeURIComponent(sId)}/reports/${encodeURIComponent(rId)}/approve`,
    body,
  );
}

export function rejectClinicalReport(
  apiClient: ApiClient,
  sessionId: string,
  reportId: string,
  body: RejectClinicalReportRequest,
) {
  const sId = assertUuid(sessionId, 'Session');
  const rId = assertUuid(reportId, 'Report');
  return apiClient.post<ClinicalReportResponse, RejectClinicalReportRequest>(
    `/clinical/sessions/${encodeURIComponent(sId)}/reports/${encodeURIComponent(rId)}/reject`,
    body,
  );
}

export function releaseClinicalReport(
  apiClient: ApiClient,
  sessionId: string,
  reportId: string,
  body: ReleaseClinicalReportRequest = {},
) {
  const sId = assertUuid(sessionId, 'Session');
  const rId = assertUuid(reportId, 'Report');
  return apiClient.post<ClinicalReportResponse, ReleaseClinicalReportRequest>(
    `/clinical/sessions/${encodeURIComponent(sId)}/reports/${encodeURIComponent(rId)}/release`,
    body,
  );
}

export async function downloadClinicalReportPdf(
  apiClient: ApiClient,
  sessionId: string,
  reportId: string,
  versionNumber: number,
  signal?: AbortSignal,
): Promise<void> {
  const sId = assertUuid(sessionId, 'Session');
  const rId = assertUuid(reportId, 'Report');
  const blob = await apiClient.getBlob(
    `/clinical/sessions/${encodeURIComponent(sId)}/reports/${encodeURIComponent(rId)}/pdf`,
    { signal },
  );
  triggerBlobDownload(blob, `somnisense-report-v${versionNumber}-${rId.slice(0, 8)}.pdf`);
}

export function listOwnReleasedReports(apiClient: ApiClient, signal?: AbortSignal) {
  return apiClient.get<PatientReleasedReportResponse[]>('/patient/reports', { signal });
}

export async function downloadOwnReleasedReportPdf(
  apiClient: ApiClient,
  reportId: string,
  versionNumber: number,
  signal?: AbortSignal,
): Promise<void> {
  const rId = assertUuid(reportId, 'Report');
  const blob = await apiClient.getBlob(`/patient/reports/${encodeURIComponent(rId)}/pdf`, { signal });
  triggerBlobDownload(blob, `somnisense-released-report-v${versionNumber}.pdf`);
}

export function listWorkflowNotifications(apiClient: ApiClient, signal?: AbortSignal) {
  return apiClient.get<WorkflowNotificationResponse[]>('/notifications', { signal });
}

export function getNotificationUnreadCount(apiClient: ApiClient, signal?: AbortSignal) {
  return apiClient.get<NotificationUnreadCountResponse>('/notifications/unread-count', { signal });
}

export function markWorkflowNotificationRead(apiClient: ApiClient, notificationId: string) {
  const nId = assertUuid(notificationId, 'Notification');
  return apiClient.post<WorkflowNotificationResponse>(`/notifications/${encodeURIComponent(nId)}/read`);
}
