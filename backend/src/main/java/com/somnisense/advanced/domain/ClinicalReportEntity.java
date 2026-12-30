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
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Versioned clinical report entity. Content and provenance are immutable once APPROVED or RELEASED;
 * corrections always create a new version superseding the prior version.
 */
@Entity
@Table(name = "clinical_reports")
public class ClinicalReportEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "report_id", nullable = false, updatable = false)
    private UUID reportId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private RecordingSessionEntity session;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false, updatable = false)
    private PatientEntity patient;

    @Column(name = "prediction_run_id", updatable = false)
    private UUID predictionRunId;

    @Column(name = "version_number", nullable = false, updatable = false)
    private int versionNumber;

    @Column(name = "supersedes_report_id", updatable = false)
    private UUID supersedesReportId;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_status", nullable = false)
    private DomainEnums.ClinicalReportStatus reportStatus = DomainEnums.ClinicalReportStatus.DRAFT;

    @Column(name = "is_current_version", nullable = false)
    private boolean currentVersion = true;

    @Version
    @Column(name = "version_lock", nullable = false)
    private int versionLock;

    @Column(name = "model_tag", updatable = false)
    private String modelTag;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "model_bundle_sha256", length = 64, columnDefinition = "char(64)", updatable = false)
    private String modelBundleSha256;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "input_snapshot_sha256", length = 64, columnDefinition = "char(64)", updatable = false)
    private String inputSnapshotSha256;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "asset_snapshot_json", nullable = false, columnDefinition = "jsonb", updatable = false)
    private String assetSnapshotJson = "[]";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "ai_output_snapshot_json", columnDefinition = "jsonb", updatable = false)
    private String aiOutputSnapshotJson;

    @Column(name = "report_title", nullable = false)
    private String reportTitle;

    @Column(name = "clinical_indication")
    private String clinicalIndication;

    @Column(name = "study_findings_notes")
    private String studyFindingsNotes;

    @Column(name = "clinician_conclusion")
    private String clinicianConclusion;

    @Column(name = "recommendations")
    private String recommendations;

    @Column(name = "patient_facing_summary")
    private String patientFacingSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "ai_review_disposition")
    private DomainEnums.AiReviewDisposition aiReviewDisposition;

    @Column(name = "created_by_subject", nullable = false, updatable = false)
    private String createdBySubject;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Column(name = "updated_by_subject")
    private String updatedBySubject;

    @Column(name = "approved_by_subject")
    private String approvedBySubject;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "approval_attestation")
    private String approvalAttestation;

    @Column(name = "rejected_by_subject")
    private String rejectedBySubject;

    @Column(name = "rejected_at")
    private Instant rejectedAt;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "released_by_subject")
    private String releasedBySubject;

    @Column(name = "released_at")
    private Instant releasedAt;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "report_sha256", length = 64, columnDefinition = "char(64)")
    private String reportSha256;

    @Column(name = "pdf_storage_uri")
    private String pdfStorageUri;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "pdf_sha256", length = 64, columnDefinition = "char(64)")
    private String pdfSha256;

    @Column(name = "pdf_byte_size")
    private Long pdfByteSize;

    @Column(name = "patient_pdf_storage_uri")
    private String patientPdfStorageUri;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "patient_pdf_sha256", length = 64, columnDefinition = "char(64)")
    private String patientPdfSha256;

    @Column(name = "patient_pdf_byte_size")
    private Long patientPdfByteSize;

    protected ClinicalReportEntity() {
    }

    public ClinicalReportEntity(
            UUID tenantId,
            RecordingSessionEntity session,
            PatientEntity patient,
            UUID predictionRunId,
            int versionNumber,
            UUID supersedesReportId,
            String modelTag,
            String modelBundleSha256,
            String inputSnapshotSha256,
            String assetSnapshotJson,
            String aiOutputSnapshotJson,
            String reportTitle,
            String clinicalIndication,
            String studyFindingsNotes,
            String clinicianConclusion,
            String recommendations,
            String patientFacingSummary,
            DomainEnums.AiReviewDisposition aiReviewDisposition,
            String createdBySubject
    ) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.tenantId = tenantId;
        this.session = session;
        this.patient = patient;
        this.predictionRunId = predictionRunId;
        this.versionNumber = versionNumber;
        this.supersedesReportId = supersedesReportId;
        this.reportStatus = DomainEnums.ClinicalReportStatus.DRAFT;
        this.currentVersion = true;
        this.modelTag = trimToNull(modelTag);
        this.modelBundleSha256 = trimToNull(modelBundleSha256);
        this.inputSnapshotSha256 = trimToNull(inputSnapshotSha256);
        this.assetSnapshotJson = assetSnapshotJson != null && !assetSnapshotJson.isBlank() ? assetSnapshotJson : "[]";
        this.aiOutputSnapshotJson = trimToNull(aiOutputSnapshotJson);
        this.reportTitle = reportTitle.trim();
        this.clinicalIndication = trimToNull(clinicalIndication);
        this.studyFindingsNotes = trimToNull(studyFindingsNotes);
        this.clinicianConclusion = trimToNull(clinicianConclusion);
        this.recommendations = trimToNull(recommendations);
        this.patientFacingSummary = trimToNull(patientFacingSummary);
        this.aiReviewDisposition = aiReviewDisposition;
        this.createdBySubject = createdBySubject;
        this.createdAt = now;
        this.updatedAt = now;
        this.updatedBySubject = createdBySubject;
    }

    public void updateDraftContent(
            String reportTitle,
            String clinicalIndication,
            String studyFindingsNotes,
            String clinicianConclusion,
            String recommendations,
            String patientFacingSummary,
            DomainEnums.AiReviewDisposition aiReviewDisposition,
            String actorSubject
    ) {
        if (reportStatus != DomainEnums.ClinicalReportStatus.DRAFT
                && reportStatus != DomainEnums.ClinicalReportStatus.UNDER_REVIEW) {
            throw new IllegalStateException("Only DRAFT or UNDER_REVIEW clinical reports may be edited.");
        }
        if (reportTitle != null && !reportTitle.isBlank()) {
            this.reportTitle = reportTitle.trim();
        }
        this.clinicalIndication = trimToNull(clinicalIndication);
        this.studyFindingsNotes = trimToNull(studyFindingsNotes);
        this.clinicianConclusion = trimToNull(clinicianConclusion);
        this.recommendations = trimToNull(recommendations);
        this.patientFacingSummary = trimToNull(patientFacingSummary);
        this.aiReviewDisposition = aiReviewDisposition;
        this.updatedBySubject = trimToNull(actorSubject);
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void markUnderReview(String actorSubject) {
        if (reportStatus != DomainEnums.ClinicalReportStatus.DRAFT) {
            throw new IllegalStateException("Only DRAFT reports may transition to UNDER_REVIEW.");
        }
        this.reportStatus = DomainEnums.ClinicalReportStatus.UNDER_REVIEW;
        this.updatedBySubject = trimToNull(actorSubject);
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void approve(
            String approverSubject,
            Instant approvedAt,
            String attestation,
            String reportSha256,
            String pdfStorageUri,
            String pdfSha256,
            Long pdfByteSize,
            String patientPdfStorageUri,
            String patientPdfSha256,
            Long patientPdfByteSize
    ) {
        if (reportStatus != DomainEnums.ClinicalReportStatus.DRAFT
                && reportStatus != DomainEnums.ClinicalReportStatus.UNDER_REVIEW) {
            throw new IllegalStateException("Only DRAFT or UNDER_REVIEW reports may be approved.");
        }
        this.reportStatus = DomainEnums.ClinicalReportStatus.APPROVED;
        this.approvedBySubject = approverSubject;
        this.approvedAt = approvedAt.truncatedTo(ChronoUnit.MICROS);
        this.approvalAttestation = trimToNull(attestation);
        this.reportSha256 = reportSha256;
        this.pdfStorageUri = pdfStorageUri;
        this.pdfSha256 = pdfSha256;
        this.pdfByteSize = pdfByteSize;
        this.patientPdfStorageUri = patientPdfStorageUri;
        this.patientPdfSha256 = patientPdfSha256;
        this.patientPdfByteSize = patientPdfByteSize;
        this.updatedBySubject = approverSubject;
        this.updatedAt = this.approvedAt;
    }

    public void reject(String actorSubject, Instant rejectedAt, String reason) {
        if (reportStatus != DomainEnums.ClinicalReportStatus.DRAFT
                && reportStatus != DomainEnums.ClinicalReportStatus.UNDER_REVIEW) {
            throw new IllegalStateException("Only DRAFT or UNDER_REVIEW reports may be rejected.");
        }
        this.reportStatus = DomainEnums.ClinicalReportStatus.REJECTED;
        this.rejectedBySubject = actorSubject;
        this.rejectedAt = rejectedAt.truncatedTo(ChronoUnit.MICROS);
        this.rejectionReason = reason.trim();
        this.updatedBySubject = actorSubject;
        this.updatedAt = this.rejectedAt;
    }

    public void release(String actorSubject, Instant releasedAt) {
        if (reportStatus != DomainEnums.ClinicalReportStatus.APPROVED) {
            throw new IllegalStateException("Only APPROVED reports may be released to a patient.");
        }
        this.reportStatus = DomainEnums.ClinicalReportStatus.RELEASED;
        this.releasedBySubject = actorSubject;
        this.releasedAt = releasedAt.truncatedTo(ChronoUnit.MICROS);
        this.updatedBySubject = actorSubject;
        this.updatedAt = this.releasedAt;
    }

    public void markSuperseded() {
        this.currentVersion = false;
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public UUID getReportId() { return reportId; }
    public UUID getTenantId() { return tenantId; }
    public RecordingSessionEntity getSession() { return session; }
    public PatientEntity getPatient() { return patient; }
    public UUID getPredictionRunId() { return predictionRunId; }
    public int getVersionNumber() { return versionNumber; }
    public UUID getSupersedesReportId() { return supersedesReportId; }
    public DomainEnums.ClinicalReportStatus getReportStatus() { return reportStatus; }
    public boolean isCurrentVersion() { return currentVersion; }
    public int getVersionLock() { return versionLock; }
    public String getModelTag() { return modelTag; }
    public String getModelBundleSha256() { return modelBundleSha256; }
    public String getInputSnapshotSha256() { return inputSnapshotSha256; }
    public String getAssetSnapshotJson() { return assetSnapshotJson; }
    public String getAiOutputSnapshotJson() { return aiOutputSnapshotJson; }
    public String getReportTitle() { return reportTitle; }
    public String getClinicalIndication() { return clinicalIndication; }
    public String getStudyFindingsNotes() { return studyFindingsNotes; }
    public String getClinicianConclusion() { return clinicianConclusion; }
    public String getRecommendations() { return recommendations; }
    public String getPatientFacingSummary() { return patientFacingSummary; }
    public DomainEnums.AiReviewDisposition getAiReviewDisposition() { return aiReviewDisposition; }
    public String getCreatedBySubject() { return createdBySubject; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }
    public String getApprovedBySubject() { return approvedBySubject; }
    public Instant getApprovedAt() { return approvedAt; }
    public String getApprovalAttestation() { return approvalAttestation; }
    public String getRejectedBySubject() { return rejectedBySubject; }
    public Instant getRejectedAt() { return rejectedAt; }
    public String getRejectionReason() { return rejectionReason; }
    public String getReleasedBySubject() { return releasedBySubject; }
    public Instant getReleasedAt() { return releasedAt; }
    public String getReportSha256() { return reportSha256; }
    public String getPdfStorageUri() { return pdfStorageUri; }
    public String getPdfSha256() { return pdfSha256; }
    public Long getPdfByteSize() { return pdfByteSize; }
    public String getPatientPdfStorageUri() { return patientPdfStorageUri; }
    public String getPatientPdfSha256() { return patientPdfSha256; }
    public Long getPatientPdfByteSize() { return patientPdfByteSize; }
}
