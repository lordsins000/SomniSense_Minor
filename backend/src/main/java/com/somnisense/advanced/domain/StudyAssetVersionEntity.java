package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "study_asset_versions")
public class StudyAssetVersionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "asset_version_id", nullable = false, updatable = false)
    private UUID assetVersionId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private RecordingSessionEntity session;

    @Enumerated(EnumType.STRING)
    @Column(name = "stream_kind", updatable = false)
    private DomainEnums.StreamKind streamKind;

    @Column(name = "logical_channel_key", nullable = false, updatable = false)
    private String logicalChannelKey;

    @Column(name = "version_number", nullable = false, updatable = false)
    private Integer versionNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_role", nullable = false, updatable = false)
    private DomainEnums.AssetRole assetRole = DomainEnums.AssetRole.ORIGINAL;

    @Column(name = "source_asset_version_id", updatable = false)
    private UUID sourceAssetVersionId;

    @Column(name = "supersedes_version_id", updatable = false)
    private UUID supersedesVersionId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "transformation_provenance_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String transformationProvenanceJson = "{}";

    @Column(name = "original_filename", nullable = false, updatable = false)
    private String originalFilename;

    @Column(name = "storage_uri", nullable = false, updatable = false)
    private String storageUri;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "sha256_hex", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    private String sha256Hex;

    @Column(name = "byte_size", nullable = false, updatable = false)
    private Long byteSize;

    @Enumerated(EnumType.STRING)
    @Column(name = "detected_format", nullable = false, updatable = false)
    private DomainEnums.DetectedFileFormat detectedFormat;

    @Enumerated(EnumType.STRING)
    @Column(name = "detection_confidence", nullable = false, updatable = false)
    private DomainEnums.DetectionConfidence detectionConfidence;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "detection_evidence_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String detectionEvidenceJson = "{}";

    @Enumerated(EnumType.STRING)
    @Column(name = "mapping_status", nullable = false, updatable = false)
    private DomainEnums.MappingStatus mappingStatus;

    @Column(name = "sample_rate_hz", updatable = false)
    private Integer sampleRateHz;

    @Column(name = "duration_seconds", updatable = false)
    private Double durationSeconds;

    @Column(name = "audio_channels", updatable = false)
    private Integer audioChannels;

    @Column(name = "recording_coverage_start_s", updatable = false)
    private Double recordingCoverageStartS;

    @Column(name = "recording_coverage_end_s", updatable = false)
    private Double recordingCoverageEndS;

    @Column(name = "clock_timezone", updatable = false)
    private String clockTimezone;

    @Column(name = "clock_uncertainty_note", updatable = false)
    private String clockUncertaintyNote;

    @Enumerated(EnumType.STRING)
    @Column(name = "validation_status", nullable = false, updatable = false)
    private DomainEnums.ValidationStatus validationStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_findings_json", nullable = false, updatable = false, columnDefinition = "jsonb")
    private String validationFindingsJson = "[]";

    @Column(name = "upload_idempotency_key", updatable = false)
    private String uploadIdempotencyKey;

    @Column(name = "uploaded_by_subject", nullable = false, updatable = false)
    private String uploadedBySubject;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "is_current", nullable = false)
    private boolean current = true;

    protected StudyAssetVersionEntity() {
    }

    public StudyAssetVersionEntity(
            UUID tenantId,
            RecordingSessionEntity session,
            DomainEnums.StreamKind streamKind,
            String logicalChannelKey,
            int versionNumber,
            DomainEnums.AssetRole assetRole,
            UUID sourceAssetVersionId,
            UUID supersedesVersionId,
            String transformationProvenanceJson,
            String originalFilename,
            String storageUri,
            String sha256Hex,
            long byteSize,
            DomainEnums.DetectedFileFormat detectedFormat,
            DomainEnums.DetectionConfidence detectionConfidence,
            String detectionEvidenceJson,
            DomainEnums.MappingStatus mappingStatus,
            Integer sampleRateHz,
            Double durationSeconds,
            Integer audioChannels,
            Double recordingCoverageStartS,
            Double recordingCoverageEndS,
            String clockTimezone,
            String clockUncertaintyNote,
            DomainEnums.ValidationStatus validationStatus,
            String validationFindingsJson,
            String uploadIdempotencyKey,
            String uploadedBySubject
    ) {
        this.tenantId = tenantId;
        this.session = session;
        this.streamKind = streamKind;
        this.logicalChannelKey = logicalChannelKey;
        this.versionNumber = versionNumber;
        this.assetRole = assetRole != null ? assetRole : DomainEnums.AssetRole.ORIGINAL;
        this.sourceAssetVersionId = sourceAssetVersionId;
        this.supersedesVersionId = supersedesVersionId;
        this.transformationProvenanceJson = transformationProvenanceJson != null ? transformationProvenanceJson : "{}";
        this.originalFilename = originalFilename;
        this.storageUri = storageUri;
        this.sha256Hex = sha256Hex;
        this.byteSize = byteSize;
        this.detectedFormat = detectedFormat;
        this.detectionConfidence = detectionConfidence;
        this.detectionEvidenceJson = detectionEvidenceJson != null ? detectionEvidenceJson : "{}";
        this.mappingStatus = mappingStatus;
        this.sampleRateHz = sampleRateHz;
        this.durationSeconds = durationSeconds;
        this.audioChannels = audioChannels;
        this.recordingCoverageStartS = recordingCoverageStartS;
        this.recordingCoverageEndS = recordingCoverageEndS;
        this.clockTimezone = clockTimezone;
        this.clockUncertaintyNote = clockUncertaintyNote;
        this.validationStatus = validationStatus;
        this.validationFindingsJson = validationFindingsJson != null ? validationFindingsJson : "[]";
        this.uploadIdempotencyKey = uploadIdempotencyKey;
        this.uploadedBySubject = uploadedBySubject;
        this.createdAt = Instant.now();
        this.current = true;
    }

    public void markSuperseded() {
        this.current = false;
    }

    public UUID getAssetVersionId() { return assetVersionId; }
    public UUID getTenantId() { return tenantId; }
    public RecordingSessionEntity getSession() { return session; }
    public DomainEnums.StreamKind getStreamKind() { return streamKind; }
    public String getLogicalChannelKey() { return logicalChannelKey; }
    public Integer getVersionNumber() { return versionNumber; }
    public DomainEnums.AssetRole getAssetRole() { return assetRole; }
    public UUID getSourceAssetVersionId() { return sourceAssetVersionId; }
    public UUID getSupersedesVersionId() { return supersedesVersionId; }
    public String getTransformationProvenanceJson() { return transformationProvenanceJson; }
    public String getOriginalFilename() { return originalFilename; }
    public String getStorageUri() { return storageUri; }
    public String getSha256Hex() { return sha256Hex; }
    public Long getByteSize() { return byteSize; }
    public DomainEnums.DetectedFileFormat getDetectedFormat() { return detectedFormat; }
    public DomainEnums.DetectionConfidence getDetectionConfidence() { return detectionConfidence; }
    public String getDetectionEvidenceJson() { return detectionEvidenceJson; }
    public DomainEnums.MappingStatus getMappingStatus() { return mappingStatus; }
    public Integer getSampleRateHz() { return sampleRateHz; }
    public Double getDurationSeconds() { return durationSeconds; }
    public Integer getAudioChannels() { return audioChannels; }
    public Double getRecordingCoverageStartS() { return recordingCoverageStartS; }
    public Double getRecordingCoverageEndS() { return recordingCoverageEndS; }
    public String getClockTimezone() { return clockTimezone; }
    public String getClockUncertaintyNote() { return clockUncertaintyNote; }
    public DomainEnums.ValidationStatus getValidationStatus() { return validationStatus; }
    public String getValidationFindingsJson() { return validationFindingsJson; }
    public String getUploadIdempotencyKey() { return uploadIdempotencyKey; }
    public String getUploadedBySubject() { return uploadedBySubject; }
    public Instant getCreatedAt() { return createdAt; }
    public boolean isCurrent() { return current; }
}
