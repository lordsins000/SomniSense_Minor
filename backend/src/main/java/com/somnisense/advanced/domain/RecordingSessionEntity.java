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
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "recording_sessions")
public class RecordingSessionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private PatientEntity patient;

    @Column(name = "owner_subject", nullable = false)
    private String ownerSubject;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status", nullable = false)
    private DomainEnums.SessionLifecycleStatus lifecycleStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "sync_contract", nullable = false)
    private DomainEnums.SyncContract syncContract;

    @Column(name = "sync_slope")
    private Double syncSlope;

    @Column(name = "sync_intercept_s")
    private Double syncInterceptS;

    @Column(name = "duration_seconds", nullable = false)
    private Double durationSeconds;

    @Column(name = "purge_due_at")
    private Instant purgeDueAt;

    @Column(name = "purged_at")
    private Instant purgedAt;

    @Column(name = "ingested_at", nullable = false, updatable = false)
    private Instant ingestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Column(name = "finalized_at")
    private Instant finalizedAt;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    @Column(name = "study_title")
    private String studyTitle;

    @Enumerated(EnumType.STRING)
    @Column(name = "study_type", nullable = false)
    private DomainEnums.StudyType studyType = DomainEnums.StudyType.OVERNIGHT_PSG;

    @Column(name = "recording_started_at")
    private Instant recordingStartedAt;

    @Column(name = "recording_ended_at")
    private Instant recordingEndedAt;

    @Column(name = "recording_timezone")
    private String recordingTimezone;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "device_metadata_json", nullable = false, columnDefinition = "jsonb")
    private String deviceMetadataJson = "{}";

    @Column(name = "study_notes")
    private String studyNotes;

    @Enumerated(EnumType.STRING)
    @Column(name = "clinical_workflow_status", nullable = false)
    private DomainEnums.ClinicalWorkflowStatus clinicalWorkflowStatus = DomainEnums.ClinicalWorkflowStatus.DRAFT;

    @Column(name = "idempotency_key", updatable = false)
    private String idempotencyKey;

    @Column(name = "workflow_version", nullable = false)
    private int workflowVersion = 0;

    @Column(name = "clinical_review_submitted_at")
    private Instant clinicalReviewSubmittedAt;

    @Column(name = "clinical_review_submitted_by")
    private String clinicalReviewSubmittedBy;

    @Column(name = "clinical_assigned_doctor_subject")
    private String clinicalAssignedDoctorSubject;

    @Column(name = "clinical_status_updated_at")
    private Instant clinicalStatusUpdatedAt;

    @Column(name = "clinical_status_updated_by")
    private String clinicalStatusUpdatedBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Column(name = "updated_by_subject")
    private String updatedBySubject;

    protected RecordingSessionEntity() {
    }

    public RecordingSessionEntity(
            PatientEntity patient,
            String ownerSubject,
            DomainEnums.SyncContract syncContract,
            Double syncSlope,
            Double syncInterceptS,
            Double durationSeconds
    ) {
        this(patient, ownerSubject, syncContract, syncSlope, syncInterceptS, durationSeconds, null);
    }

    public RecordingSessionEntity(
            PatientEntity patient,
            String ownerSubject,
            DomainEnums.SyncContract syncContract,
            Double syncSlope,
            Double syncInterceptS,
            Double durationSeconds,
            UUID tenantId
    ) {
        this.patient = patient;
        this.ownerSubject = ownerSubject;
        this.lifecycleStatus = DomainEnums.SessionLifecycleStatus.CREATED;
        this.syncContract = syncContract;
        this.syncSlope = syncSlope;
        this.syncInterceptS = syncInterceptS;
        this.durationSeconds = durationSeconds;
        this.tenantId = tenantId;
        this.ingestedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getSessionId() { return sessionId; }
    public UUID getTenantId() { return tenantId; }
    public PatientEntity getPatient() { return patient; }
    public String getOwnerSubject() { return ownerSubject; }
    public DomainEnums.SessionLifecycleStatus getLifecycleStatus() { return lifecycleStatus; }
    public void setLifecycleStatus(DomainEnums.SessionLifecycleStatus lifecycleStatus) { this.lifecycleStatus = lifecycleStatus; }
    public DomainEnums.SyncContract getSyncContract() { return syncContract; }
    public Double getSyncSlope() { return syncSlope; }
    public Double getSyncInterceptS() { return syncInterceptS; }
    public Double getDurationSeconds() { return durationSeconds; }
    public Instant getPurgeDueAt() { return purgeDueAt; }
    public Instant getPurgedAt() { return purgedAt; }
    public Instant getIngestedAt() { return ingestedAt; }
    public void updateStudyMetadata(
            String studyTitle,
            DomainEnums.StudyType studyType,
            Instant recordingStartedAt,
            Instant recordingEndedAt,
            String recordingTimezone,
            String deviceMetadataJson,
            String studyNotes,
            String actorSubject
    ) {
        this.studyTitle = trimToNull(studyTitle);
        if (studyType != null) {
            this.studyType = studyType;
        }
        this.recordingStartedAt = recordingStartedAt;
        this.recordingEndedAt = recordingEndedAt;
        this.recordingTimezone = trimToNull(recordingTimezone);
        if (deviceMetadataJson != null && !deviceMetadataJson.isBlank()) {
            this.deviceMetadataJson = deviceMetadataJson;
        }
        this.studyNotes = trimToNull(studyNotes);
        this.updatedBySubject = trimToNull(actorSubject);
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = trimToNull(idempotencyKey);
    }

    public void setClinicalWorkflowStatus(DomainEnums.ClinicalWorkflowStatus clinicalWorkflowStatus) {
        if (clinicalWorkflowStatus != null) {
            this.clinicalWorkflowStatus = clinicalWorkflowStatus;
            this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        }
    }

    public void transitionClinicalWorkflow(
            DomainEnums.ClinicalWorkflowStatus nextStatus,
            String actorSubject,
            String assignedDoctorSubject,
            boolean submittingForReview
    ) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.clinicalWorkflowStatus = nextStatus;
        this.workflowVersion += 1;
        this.clinicalStatusUpdatedAt = now;
        this.clinicalStatusUpdatedBy = trimToNull(actorSubject);
        if (submittingForReview) {
            this.clinicalReviewSubmittedAt = now;
            this.clinicalReviewSubmittedBy = trimToNull(actorSubject);
        }
        if (assignedDoctorSubject != null) {
            this.clinicalAssignedDoctorSubject = trimToNull(assignedDoctorSubject);
        }
        this.updatedAt = now;
    }

    public int getWorkflowVersion() { return workflowVersion; }
    public Instant getClinicalReviewSubmittedAt() { return clinicalReviewSubmittedAt; }
    public String getClinicalReviewSubmittedBy() { return clinicalReviewSubmittedBy; }
    public String getClinicalAssignedDoctorSubject() { return clinicalAssignedDoctorSubject; }
    public Instant getClinicalStatusUpdatedAt() { return clinicalStatusUpdatedAt; }
    public String getClinicalStatusUpdatedBy() { return clinicalStatusUpdatedBy; }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Instant getFinalizedAt() { return finalizedAt; }
    public void setFinalizedAt(Instant finalizedAt) { this.finalizedAt = finalizedAt; }
    public boolean isFinalized() { return finalizedAt != null; }
    public String getStudyTitle() { return studyTitle; }
    public DomainEnums.StudyType getStudyType() { return studyType; }
    public Instant getRecordingStartedAt() { return recordingStartedAt; }
    public Instant getRecordingEndedAt() { return recordingEndedAt; }
    public String getRecordingTimezone() { return recordingTimezone; }
    public String getDeviceMetadataJson() { return deviceMetadataJson; }
    public String getStudyNotes() { return studyNotes; }
    public DomainEnums.ClinicalWorkflowStatus getClinicalWorkflowStatus() { return clinicalWorkflowStatus; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }
}
