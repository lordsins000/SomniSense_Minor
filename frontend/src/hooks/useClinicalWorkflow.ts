import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/lib/auth';
import type { ClinicalWorkflowStatus } from '@/types/api/p2';
import type {
  AddClinicalNoteRequest,
  ApproveClinicalReportRequest,
  CreateClinicalReportRequest,
  RejectClinicalReportRequest,
  ReleaseClinicalReportRequest,
  RequestRevisionRequest,
  SubmitForReviewRequest,
  TransitionWorkflowRequest,
  UpdateClinicalReportRequest,
} from '@/types/api/p4';
import {
  addClinicalNote,
  approveClinicalReport,
  cancelClinicalReview,
  createClinicalReportVersion,
  getClinicalStudyReview,
  getNotificationUnreadCount,
  listClinicalReviewQueue,
  listOwnReleasedReports,
  listWorkflowNotifications,
  markWorkflowNotificationRead,
  rejectClinicalReport,
  releaseClinicalReport,
  requestClinicalRevision,
  resubmitStudyForReview,
  returnStudyForCorrection,
  startClinicalReview,
  submitStudyForDoctorReview,
  updateClinicalReportDraft,
} from '@/lib/api/p4Client';

export const clinicalKeys = {
  all: ['somnisense', 'clinical'] as const,
  queue: (status: ClinicalWorkflowStatus | 'ALL') => ['somnisense', 'clinical', 'queue', status] as const,
  review: (sessionId: string) => ['somnisense', 'clinical', 'review', sessionId] as const,
  patientReports: ['somnisense', 'portal', 'released-reports'] as const,
  notifications: ['somnisense', 'notifications'] as const,
  unreadCount: ['somnisense', 'notifications', 'unread'] as const,
};

export function useClinicalReviewQueueQuery(status: ClinicalWorkflowStatus | 'ALL' = 'ALL', enabled = true) {
  const { apiClient } = useAuth();
  return useQuery({
    queryKey: clinicalKeys.queue(status),
    queryFn: ({ signal }) => listClinicalReviewQueue(apiClient, status === 'ALL' ? undefined : status, signal),
    enabled,
  });
}

export function useClinicalStudyReviewQuery(sessionId: string | undefined, enabled = true) {
  const { apiClient } = useAuth();
  return useQuery({
    queryKey: clinicalKeys.review(sessionId ?? ''),
    queryFn: ({ signal }) => getClinicalStudyReview(apiClient, sessionId!, signal),
    enabled: Boolean(sessionId) && enabled,
  });
}

function useInvalidateClinical(sessionId: string) {
  const qc = useQueryClient();
  return () => {
    void qc.invalidateQueries({ queryKey: clinicalKeys.review(sessionId) });
    void qc.invalidateQueries({ queryKey: clinicalKeys.all });
    void qc.invalidateQueries({ queryKey: clinicalKeys.notifications });
    void qc.invalidateQueries({ queryKey: clinicalKeys.unreadCount });
  };
}

export function useClinicalWorkflowActions(sessionId: string) {
  const { apiClient } = useAuth();
  const invalidate = useInvalidateClinical(sessionId);

  return {
    submitForReview: useMutation({
      mutationFn: (body: SubmitForReviewRequest) => submitStudyForDoctorReview(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    startReview: useMutation({
      mutationFn: (body: TransitionWorkflowRequest) => startClinicalReview(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    returnForCorrection: useMutation({
      mutationFn: (body: TransitionWorkflowRequest) => returnStudyForCorrection(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    resubmit: useMutation({
      mutationFn: (body: TransitionWorkflowRequest) => resubmitStudyForReview(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    cancel: useMutation({
      mutationFn: (body: TransitionWorkflowRequest) => cancelClinicalReview(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    requestRevision: useMutation({
      mutationFn: (body: RequestRevisionRequest) => requestClinicalRevision(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    addNote: useMutation({
      mutationFn: (body: AddClinicalNoteRequest) => addClinicalNote(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    createReport: useMutation({
      mutationFn: (body: CreateClinicalReportRequest) => createClinicalReportVersion(apiClient, sessionId, body),
      onSuccess: invalidate,
    }),
    updateReport: useMutation({
      mutationFn: ({ reportId, body }: { reportId: string; body: UpdateClinicalReportRequest }) =>
        updateClinicalReportDraft(apiClient, sessionId, reportId, body),
      onSuccess: invalidate,
    }),
    approveReport: useMutation({
      mutationFn: ({ reportId, body }: { reportId: string; body: ApproveClinicalReportRequest }) =>
        approveClinicalReport(apiClient, sessionId, reportId, body),
      onSuccess: invalidate,
    }),
    rejectReport: useMutation({
      mutationFn: ({ reportId, body }: { reportId: string; body: RejectClinicalReportRequest }) =>
        rejectClinicalReport(apiClient, sessionId, reportId, body),
      onSuccess: invalidate,
    }),
    releaseReport: useMutation({
      mutationFn: ({ reportId, body }: { reportId: string; body: ReleaseClinicalReportRequest }) =>
        releaseClinicalReport(apiClient, sessionId, reportId, body),
      onSuccess: invalidate,
    }),
  };
}

export function useOwnReleasedReportsQuery(enabled = true) {
  const { apiClient } = useAuth();
  return useQuery({
    queryKey: clinicalKeys.patientReports,
    queryFn: ({ signal }) => listOwnReleasedReports(apiClient, signal),
    enabled,
  });
}

export function useWorkflowNotificationsQuery(enabled = true) {
  const { apiClient } = useAuth();
  return useQuery({
    queryKey: clinicalKeys.notifications,
    queryFn: ({ signal }) => listWorkflowNotifications(apiClient, signal),
    enabled,
  });
}

export function useNotificationUnreadCountQuery(enabled = true) {
  const { apiClient } = useAuth();
  return useQuery({
    queryKey: clinicalKeys.unreadCount,
    queryFn: ({ signal }) => getNotificationUnreadCount(apiClient, signal),
    enabled,
    refetchInterval: 60_000,
  });
}

export function useMarkNotificationReadMutation() {
  const { apiClient } = useAuth();
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (notificationId: string) => markWorkflowNotificationRead(apiClient, notificationId),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: clinicalKeys.notifications });
      void qc.invalidateQueries({ queryKey: clinicalKeys.unreadCount });
    },
  });
}
