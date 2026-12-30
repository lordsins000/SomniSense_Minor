package com.somnisense.advanced.web;

import com.somnisense.advanced.domain.DomainEnums;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class P2Dtos {

    private P2Dtos() {
    }

    public record ValidationFinding(
            String code,
            DomainEnums.ValidationStatus severity,
            String field,
            String message,
            String remediation
    ) {
    }

    public record ColumnCandidate(
            String name,
            int index,
            String role,
            String detectedUnit,
            double numericRatio,
            Double minValue,
            Double maxValue
    ) {
    }

    public record AudioMetadata(
            String containerFormat,
            boolean pcm16,
            Integer sampleRateHz,
            Integer channels,
            Integer bitsPerSample,
            Long frameCount,
            Double durationSeconds
    ) {
    }

    public record CsvTimingSummary(
            String delimiter,
            String detectedTimestampColumn,
            String detectedMeasurementColumn,
            String timestampFormat,
            String detectedTimezone,
            long rowCount,
            long missingValueCount,
            long duplicateTimestampCount,
            long outOfOrderTimestampCount,
            long gapCount,
            long malformedRowCount,
            boolean midnightRolloverDetected,
            Double estimatedSampleRateHz,
            Double medianIntervalSeconds,
            Double minIntervalSeconds,
            Double maxIntervalSeconds,
            Double coverageStartSeconds,
            Double coverageEndSeconds,
            Double coverageDurationSeconds
    ) {
    }

    public record UpdateStudyMetadataRequest(
            @Size(max = 160) String studyTitle,
            DomainEnums.StudyType studyType,
            Instant recordingStartedAt,
            Instant recordingEndedAt,
            @Size(max = 64) String recordingTimezone,
            Map<String, Object> deviceMetadata,
            @Size(max = 2000) String studyNotes
    ) {
    }

    public record StudyMetadataResponse(
            UUID sessionId,
            UUID patientId,
            String patientPseudonym,
            UUID tenantId,
            String studyTitle,
            DomainEnums.StudyType studyType,
            Instant recordingStartedAt,
            Instant recordingEndedAt,
            String recordingTimezone,
            Map<String, Object> deviceMetadata,
            String studyNotes,
            DomainEnums.SessionLifecycleStatus lifecycleStatus,
            DomainEnums.ClinicalWorkflowStatus clinicalWorkflowStatus,
            DomainEnums.SyncContract syncContract,
            Double durationSeconds,
            Instant ingestedAt,
            Instant finalizedAt,
            Instant updatedAt,
            String updatedBySubject
    ) {
    }

    public record StudyAssetVersionResponse(
            UUID assetVersionId,
            UUID sessionId,
            DomainEnums.StreamKind streamKind,
            String logicalChannelKey,
            int versionNumber,
            DomainEnums.AssetRole assetRole,
            UUID sourceAssetVersionId,
            UUID supersedesVersionId,
            Map<String, Object> transformationProvenance,
            String originalFilename,
            String sha256Hex,
            long byteSize,
            DomainEnums.DetectedFileFormat detectedFormat,
            DomainEnums.DetectionConfidence detectionConfidence,
            Map<String, Object> detectionEvidence,
            DomainEnums.MappingStatus mappingStatus,
            Integer sampleRateHz,
            Double durationSeconds,
            Integer audioChannels,
            Double recordingCoverageStartS,
            Double recordingCoverageEndS,
            String clockTimezone,
            String clockUncertaintyNote,
            DomainEnums.ValidationStatus validationStatus,
            List<ValidationFinding> validationFindings,
            String uploadedBySubject,
            Instant createdAt,
            boolean isCurrent
    ) {
    }

    public record FileUploadItemResult(
            String originalFilename,
            String status,
            String message,
            StudyAssetVersionResponse assetVersion
    ) {
    }

    public record MultiFileUploadResponse(
            UUID sessionId,
            int totalFiles,
            int acceptedCount,
            int needsMappingCount,
            int duplicateReplayCount,
            int rejectedCount,
            List<FileUploadItemResult> results
    ) {
    }

    public record ConfirmAssetMappingRequest(
            @NotNull DomainEnums.StreamKind streamKind,
            @Size(max = 128) String timestampColumn,
            @Size(max = 128) String measurementColumn,
            @Size(max = 64) String timezoneOverride,
            @Size(max = 500) String rationale
    ) {
    }

    public record AssetMappingDecisionResponse(
            UUID decisionId,
            UUID assetVersionId,
            String priorStreamKind,
            DomainEnums.StreamKind assignedStreamKind,
            String timestampColumn,
            String measurementColumn,
            String timezoneOverride,
            DomainEnums.MappingDecisionSource decisionSource,
            String rationale,
            String decidedBySubject,
            Instant decidedAt
    ) {
    }

    public record ModalityContractEntry(
            DomainEnums.StreamKind streamKind,
            DomainEnums.ModelInputRequirement requirement,
            boolean consumedByActiveModel,
            String expectedFormat,
            String rationale
    ) {
    }

    public record ActiveModelInputContractResponse(
            String modelTag,
            String architecture,
            String calibrationKind,
            boolean activeForResearch,
            boolean runtimeBundleVerified,
            String runtimeBundleNote,
            List<ModalityContractEntry> modalities
    ) {
    }

    public record StudyModalityReadiness(
            DomainEnums.StreamKind streamKind,
            DomainEnums.ModelInputRequirement requirement,
            boolean present,
            boolean mapped,
            UUID currentAssetVersionId,
            Integer currentVersionNumber,
            DomainEnums.ValidationStatus validationStatus,
            Double durationSeconds,
            Double coverageStartSeconds,
            Double coverageEndSeconds
    ) {
    }

    public record StudyReadinessResponse(
            UUID sessionId,
            DomainEnums.TechnicalReadinessStatus technicalReadinessStatus,
            DomainEnums.SessionLifecycleStatus lifecycleStatus,
            DomainEnums.ClinicalWorkflowStatus clinicalWorkflowStatus,
            boolean canSubmitForProcessing,
            String activeModelTag,
            boolean runtimeBundleVerified,
            String runtimeBundleNote,
            List<StudyModalityReadiness> modalities,
            List<StudyAssetVersionResponse> currentAssets,
            List<StudyAssetVersionResponse> pendingMappingAssets,
            DomainEnums.ValidationStatus crossFileAlignmentStatus,
            String crossFileAlignmentNote,
            List<String> missingRequiredChannels,
            List<ValidationFinding> findings,
            String disclaimer
    ) {
    }

    public record SubmitStudyResponse(
            UUID sessionId,
            DomainEnums.SessionLifecycleStatus lifecycleStatus,
            DomainEnums.ClinicalWorkflowStatus clinicalWorkflowStatus,
            DomainEnums.TechnicalReadinessStatus technicalReadinessStatus,
            String message,
            Instant submittedAt
    ) {
    }
}
