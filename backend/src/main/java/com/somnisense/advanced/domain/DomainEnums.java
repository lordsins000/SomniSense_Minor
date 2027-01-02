package com.somnisense.advanced.domain;

public final class DomainEnums {

    private DomainEnums() {
    }

    public enum CohortOrigin {
        APSAA_V2, SCIENCEDB_19070, MESA, UCDDB, OSASUD, SYNTHETIC_SIM
    }

    public enum SyncContract {
        CONTRACT_A_RETROSPECTIVE, CONTRACT_B_STREAMING, UNSYNCHRONIZED
    }

    public enum SessionLifecycleStatus {
        CREATED, UPLOADING, STREAM_VALIDATED, SYNC_AUDITED, READY, FAILED, ARCHIVED
    }

    public enum StreamKind {
        RAW_AUDIO_WAV, SPO2_1HZ_CSV, HR_1HZ_CSV, ANNOTATIONS_JSON
    }

    public enum CalibrationKind {
        none, temperature_only, platt, isotonic, cubic_logit
    }

    public enum JobStatus {
        QUEUED, LOADING_CHECKPOINTS, EXTRACTING_FEATURES,
        INFERRING, CALIBRATING, POSTPROCESSING, COMPLETED, ABSTAINED_FULL, FAILED
    }

    public enum OperatingRegime {
        MAXF1, FA_LE_10, FA_LE_5, FA_LE_5_CONSERVATIVE
    }

    public enum CalibrationStatus {
        CALIBRATED_TRAIN_ONLY, UNCALIBRATED_RAW
    }

    public enum AuditOutcome {
        ALLOW, DENY, ERROR
    }

    public enum TenantStatus {
        ACTIVE, SUSPENDED
    }

    public enum AccountStatus {
        PENDING_ACTIVATION, ACTIVE, SUSPENDED
    }

    public enum MembershipStatus {
        ACTIVE, SUSPENDED
    }

    public enum LinkStatus {
        ACTIVE, REVOKED
    }

    public enum TenantRole {
        researcher_analyst, clinician_reviewer, ml_operator, patient
    }

    public enum PlatformRoleName {
        system_admin
    }

    public enum ConsentScope {
        PORTAL_SUMMARY_READ
    }

    public enum ConsentEventType {
        GRANTED, WITHDRAWN
    }

    public enum StudyType {
        OVERNIGHT_PSG, HOME_SLEEP_TEST, RESPIRATORY_AUDIO_SCREEN, RESEARCH_PROTOCOL
    }

    public enum ClinicalWorkflowStatus {
        DRAFT,
        UPLOADED,
        SUBMITTED_FOR_PROCESSING,
        AWAITING_DOCTOR_REVIEW,
        UNDER_REVIEW,
        IN_REVIEW,
        RETURNED_FOR_CORRECTION,
        RESUBMITTED,
        APPROVED,
        REJECTED,
        CANCELLED,
        RELEASED
    }

    public enum ClinicalReportStatus {
        DRAFT, UNDER_REVIEW, APPROVED, REJECTED, RELEASED
    }

    public enum ClinicalReviewEventType {
        SUBMITTED_FOR_REVIEW,
        REVIEW_STARTED,
        CLINICAL_NOTE,
        RETURNED_FOR_CORRECTION,
        RESUBMITTED,
        APPROVED,
        REJECTED,
        CANCELLED,
        REPORT_VERSION_CREATED,
        REPORT_RELEASED,
        REVISION_REQUESTED
    }

    public enum AiReviewDisposition {
        NO_AI_RUN_AVAILABLE,
        REVIEWED_AGREED,
        REVIEWED_MODIFIED,
        REVIEWED_OVERRIDDEN,
        REVIEWED_INSUFFICIENT_QUALITY
    }

    public enum WorkflowNotificationType {
        STUDY_SUBMITTED_FOR_REVIEW,
        STUDY_RETURNED_FOR_CORRECTION,
        STUDY_RESUBMITTED,
        STUDY_REJECTED,
        STUDY_CANCELLED,
        REPORT_APPROVED,
        REPORT_RELEASED,
        REVISION_REQUESTED
    }

    public enum NotificationRecipientRole {
        researcher_analyst, clinician_reviewer, patient
    }

    public enum DetectedFileFormat {
        WAV_PCM16, WAV_OTHER, CSV, JSON, UNKNOWN
    }

    public enum DetectionConfidence {
        HIGH, MEDIUM, LOW, AMBIGUOUS, MANUAL, UNSUPPORTED
    }

    public enum MappingStatus {
        AUTO_MAPPED, NEEDS_MAPPING, USER_CONFIRMED, REJECTED, UNSUPPORTED
    }

    public enum ValidationStatus {
        PASS, WARNING, ERROR, UNKNOWN
    }

    public enum AssetRole {
        ORIGINAL, DERIVED
    }

    public enum MappingDecisionSource {
        AUTO_DETECTED, USER_CONFIRMED, USER_CORRECTED
    }

    public enum ModelInputRequirement {
        REQUIRED, OPTIONAL, ACCEPTED_UNUSED, OPTIONAL_UNUSED, UNSUPPORTED, UNVERIFIED
    }

    public enum TechnicalReadinessStatus {
        READY_FOR_PROCESSING, READY_WITH_WARNINGS, INCOMPLETE, BLOCKED
    }

    public enum AssetSource {
        STUDY_ASSET_VERSIONS, LEGACY_STREAM_ASSETS
    }

    public enum RuntimeReadinessStatus {
        READY, MODEL_RUNTIME_NOT_PROVISIONED, RUNTIME_BUNDLE_UNVERIFIED, INFERENCE_SERVICE_DISABLED
    }

    public enum IdpProvisioningStatus {
        LINKED, INVITED, PENDING_VERIFICATION, DISABLED
    }

    public enum PatientVerificationMethod {
        IN_PERSON_ID_CHECK,
        INSTITUTIONAL_RECORD_MATCH,
        SIGNED_REQUEST_FORM,
        APPROVED_ADMIN_VERIFICATION,
        LEGACY_UNRECORDED
    }

    public enum PatientSex {
        FEMALE, MALE, INTERSEX, OTHER, UNKNOWN, NOT_RECORDED
    }

    public enum BloodGroup {
        A_POS, A_NEG, B_POS, B_NEG, AB_POS, AB_NEG, O_POS, O_NEG, UNKNOWN, NOT_RECORDED
    }

    public enum PatientRecordStatus {
        ACTIVE, INACTIVE, ARCHIVED
    }

    public enum TriStateHistory {
        YES, NO, UNKNOWN, NOT_RECORDED
    }

    public enum SmokingHistory {
        NEVER, FORMER, CURRENT, UNKNOWN, NOT_RECORDED
    }

    public enum AlcoholUseHistory {
        NONE, OCCASIONAL, REGULAR, UNKNOWN, NOT_RECORDED
    }

    public enum MedicationStatus {
        ACTIVE, STOPPED, UNKNOWN, NOT_RECORDED
    }

    public enum AllergySeverity {
        MILD, MODERATE, SEVERE, UNKNOWN, NOT_RECORDED
    }

    public enum AllergyVerificationStatus {
        CONFIRMED, SUSPECTED, NEGATED, UNKNOWN, NOT_RECORDED
    }

    public enum CredentialVerificationStatus {
        UNVERIFIED, PENDING_REVIEW, VERIFIED, REJECTED, SUSPENDED
    }

    public enum CareAssignmentRole {
        PRIMARY_DOCTOR, ASSIGNED_CLINICIAN, REVIEWER, CARE_TEAM
    }

    public enum CareAssignmentStatus {
        ACTIVE, ENDED
    }
}
