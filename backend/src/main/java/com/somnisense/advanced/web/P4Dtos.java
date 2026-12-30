package com.somnisense.advanced.web;

import com.somnisense.advanced.domain.DomainEnums;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class P4Dtos {

    private P4Dtos() {
    }

    public record SubmitForReviewRequest(
            @Size(max = 255) String assignedDoctorSubject,
            @Size(max = 4000) String note,
            @Min(0) Integer expectedWorkflowVersion
    ) {
    }

    public record TransitionWorkflowRequest(
            @Size(max = 4000) String note,
            @Min(0) Integer expectedWorkflowVersion
    ) {
    }

    public record AddClinicalNoteRequest(
            @NotBlank @Size(max = 4000) String note,
            UUID reportId
    ) {
    }

    public record CreateClinicalReportRequest(
            UUID predictionRunId,
            @NotBlank @Size(max = 200) String reportTitle,
            @Size(max = 2000) String clinicalIndication,
            @Size(max = 8000) String studyFindingsNotes,
            @Size(max = 4000) String clinicianConclusion,
            @Size(max = 4000) String recommendations,
            @Size(max = 4000) String patientFacingSummary,
            DomainEnums.AiReviewDisposition aiReviewDisposition
    ) {
    }

    public record UpdateClinicalReportRequest(
            @Size(max = 200) String reportTitle,
            @Size(max = 2000) String clinicalIndication,
            @Size(max = 8000) String studyFindingsNotes,
            @Size(max = 4000) String clinicianConclusion,
            @Size(max = 4000) String recommendations,
            @Size(max = 4000) String patientFacingSummary,
            DomainEnums.AiReviewDisposition aiReviewDisposition,
            @Min(0) Integer expectedVersionLock
    ) {
    }

    public record ApproveClinicalReportRequest(
            @Size(max = 1000) String attestation,
            @Min(0) Integer expectedVersionLock,
            @Min(0) Integer expectedWorkflowVersion
    ) {
    }

    public record RejectClinicalReportRequest(
            @NotBlank @Size(max = 2000) String reason,
            @Min(0) Integer expectedVersionLock,
            @Min(0) Integer expectedWorkflowVersion
    ) {
    }

    public record ReleaseClinicalReportRequest(
            @Min(0) Integer expectedVersionLock,
            @Min(0) Integer expectedWorkflowVersion
    ) {
    }

    public record RequestRevisionRequest(
            @NotBlank @Size(max = 4000) String note,
            @Min(0) Integer expectedWorkflowVersion
    ) {
    }

    public record ClinicalReviewQueueItemResponse(
            UUID sessionId,
            UUID patientId,
            String patientPseudonym,
            DomainEnums.CohortOrigin cohortOrigin,
            String studyTitle,
            DomainEnums.StudyType studyType,
            DomainEnums.SessionLifecycleStatus lifecycleStatus,
            DomainEnums.ClinicalWorkflowStatus clinicalWorkflowStatus,
            int workflowVersion,
            String ownerSubject,
            String assignedDoctorSubject,
            Instant clinicalReviewSubmittedAt,
            Instant clinicalStatusUpdatedAt,
            int reportCount,
            DomainEnums.ClinicalReportStatus currentReportStatus,
            Integer currentReportVersion,
            int predictionRunCount,
            DomainEnums.JobStatus latestRunStatus
    ) {
    }

    public record ClinicalReviewEventResponse(
            UUID eventId,
            UUID sessionId,
            UUID reportId,
            DomainEnums.ClinicalReviewEventType eventType,
            String fromStatus,
            String toStatus,
            String clinicalNote,
            String actorSubject,
            String actorRole,
            UUID requestId,
            Instant createdAt
    ) {
    }

    public record ClinicalReportAssetSnapshotItem(
            UUID assetVersionId,
            String streamKind,
            int versionNumber,
            String originalFilename,
            String sha256Hex,
            long byteSize
    ) {
    }

    public record ClinicalReportAiSnapshotDto(
            UUID runId,
            DomainEnums.JobStatus jobStatus,
            String modelTag,
            String modelBundleSha256,
            DomainEnums.OperatingRegime operatingRegime,
            DomainEnums.CalibrationStatus calibrationStatus,
            DomainEnums.SyncContract syncContractUsed,
            Float abstainPct,
            Float eventRatePerValidHour,
            String outputNpzSha256,
            Instant completedAt,
            boolean researchSupportOnly,
            String notice
    ) {
    }

    public record ClinicalReportResponse(
            UUID reportId,
            UUID tenantId,
            UUID sessionId,
            UUID patientId,
            String patientPseudonym,
            UUID predictionRunId,
            int versionNumber,
            UUID supersedesReportId,
            DomainEnums.ClinicalReportStatus reportStatus,
            boolean currentVersion,
            int versionLock,
            String modelTag,
            String modelBundleSha256,
            String inputSnapshotSha256,
            List<ClinicalReportAssetSnapshotItem> assetSnapshot,
            ClinicalReportAiSnapshotDto aiOutputSnapshot,
            String reportTitle,
            String clinicalIndication,
            String studyFindingsNotes,
            String clinicianConclusion,
            String recommendations,
            String patientFacingSummary,
            DomainEnums.AiReviewDisposition aiReviewDisposition,
            String createdBySubject,
            Instant createdAt,
            Instant updatedAt,
            String updatedBySubject,
            String approvedBySubject,
            Instant approvedAt,
            String approvalAttestation,
            String rejectedBySubject,
            Instant rejectedAt,
            String rejectionReason,
            String releasedBySubject,
            Instant releasedAt,
            String reportSha256,
            String pdfSha256,
            Long pdfByteSize,
            boolean pdfAvailable,
            String disclaimer
    ) {
    }

    public record ClinicalStudyReviewDetailResponse(
            UUID sessionId,
            UUID patientId,
            String patientPseudonym,
            DomainEnums.CohortOrigin cohortOrigin,
            String studyTitle,
            DomainEnums.StudyType studyType,
            Instant recordingStartedAt,
            Instant recordingEndedAt,
            String recordingTimezone,
            String studyNotes,
            DomainEnums.SessionLifecycleStatus lifecycleStatus,
            DomainEnums.ClinicalWorkflowStatus clinicalWorkflowStatus,
            int workflowVersion,
            String ownerSubject,
            String assignedDoctorSubject,
            Instant clinicalReviewSubmittedAt,
            String clinicalReviewSubmittedBy,
            Instant clinicalStatusUpdatedAt,
            String clinicalStatusUpdatedBy,
            List<String> allowedNextActions,
            List<ClinicalReportResponse> reports,
            List<ClinicalReviewEventResponse> events,
            int predictionRunCount,
            boolean aiInferenceAvailable,
            String aiAvailabilityNotice
    ) {
    }

    public record PatientReleasedReportResponse(
            UUID reportId,
            UUID sessionId,
            String patientPseudonym,
            String studyTitle,
            DomainEnums.StudyType studyType,
            Instant recordingStartedAt,
            String recordingTimezone,
            int versionNumber,
            boolean currentVersion,
            String reportTitle,
            String patientFacingSummary,
            String clinicianConclusion,
            String recommendations,
            String approvedBySubject,
            Instant approvedAt,
            String releasedBySubject,
            Instant releasedAt,
            String reportSha256,
            String pdfSha256,
            Long pdfByteSize,
            boolean pdfAvailable,
            String clinicalDisclaimer
    ) {
    }

    public record WorkflowNotificationResponse(
            UUID notificationId,
            DomainEnums.NotificationRecipientRole recipientRole,
            DomainEnums.WorkflowNotificationType notificationType,
            UUID sessionId,
            UUID reportId,
            String title,
            String message,
            String createdBySubject,
            Instant createdAt,
            Instant readAt
    ) {
    }

    public record NotificationUnreadCountResponse(
            long unreadCount
    ) {
    }
}
