package com.somnisense.advanced.web;

import com.somnisense.advanced.domain.DomainEnums;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * M1 DTOs for IdP user invitation, verified patient linking, real-world patient profiles,
 * contacts, structured medications/allergies, clinical/sleep context, professional profiles,
 * and care-team assignments.
 */
public final class M1Dtos {

    private M1Dtos() {
    }

    // ---- IdP invitation & verified linking ----

    public record InviteUserRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 120) String firstName,
            @NotBlank @Size(max = 120) String lastName,
            UUID tenantId,
            DomainEnums.TenantRole tenantRole,
            boolean grantSystemAdmin,
            boolean sendInvitationEmail
    ) {
    }

    public record InviteUserResponse(
            UUID userId,
            String oidcIssuer,
            String oidcSubject,
            String email,
            boolean emailVerified,
            boolean invitationEmailTriggered,
            DomainEnums.AccountStatus accountStatus,
            DomainEnums.IdpProvisioningStatus idpProvisioningStatus
    ) {
    }

    public record VerifiedPatientLinkRequest(
            @NotNull DomainEnums.PatientVerificationMethod verificationMethod,
            @Size(max = 500) String verificationNotesSummary
    ) {
    }

    public record VerifiedPatientLinkResponse(
            UUID linkId,
            UUID patientId,
            UUID userId,
            DomainEnums.LinkStatus linkStatus,
            UUID verifiedByUserId,
            String verifiedBySubject,
            DomainEnums.PatientVerificationMethod verificationMethod,
            Instant verifiedAt,
            String verificationNotesSummary,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    // ---- Real-world patient profile (age computed from dateOfBirth, never stored) ----

    public record UpsertPatientProfileRequest(
            @Size(max = 64) String hospitalMrn,
            @NotBlank @Size(max = 120) String firstName,
            @Size(max = 120) String middleName,
            @NotBlank @Size(max = 120) String lastName,
            LocalDate dateOfBirth,
            DomainEnums.PatientSex sex,
            @Size(max = 64) String gender,
            DomainEnums.BloodGroup bloodGroup,
            @Size(max = 32) String preferredLanguage,
            DomainEnums.PatientRecordStatus recordStatus
    ) {
    }

    public record PatientProfileResponse(
            UUID patientId,
            UUID tenantId,
            String hospitalMrn,
            String firstName,
            String middleName,
            String lastName,
            LocalDate dateOfBirth,
            Integer ageYears,
            DomainEnums.PatientSex sex,
            String gender,
            DomainEnums.BloodGroup bloodGroup,
            String preferredLanguage,
            DomainEnums.PatientRecordStatus recordStatus,
            UUID mergedIntoPatientId,
            String mergeReason,
            Instant createdAt,
            String createdBySubject,
            Instant updatedAt,
            String updatedBySubject
    ) {
    }

    // ---- Contact details ----

    public record UpsertPatientContactRequest(
            @Size(max = 40) String primaryPhone,
            @Size(max = 40) String secondaryPhone,
            @Email @Size(max = 254) String email,
            @Size(max = 255) String addressLine,
            @Size(max = 100) String city,
            @Size(max = 100) String stateRegion,
            @Size(max = 32) String postalCode,
            @Size(max = 100) String country,
            @Size(max = 160) String emergencyContactName,
            @Size(max = 80) String emergencyContactRelationship,
            @Size(max = 40) String emergencyContactPhone
    ) {
    }

    public record PatientContactResponse(
            UUID patientId,
            UUID tenantId,
            String primaryPhone,
            String secondaryPhone,
            String email,
            String addressLine,
            String city,
            String stateRegion,
            String postalCode,
            String country,
            String emergencyContactName,
            String emergencyContactRelationship,
            String emergencyContactPhone,
            Instant createdAt,
            String createdBySubject,
            Instant updatedAt,
            String updatedBySubject
    ) {
    }

    // ---- Structured medications & allergies ----

    public record MedicationRequest(
            @NotBlank @Size(max = 200) String medicationName,
            @Size(max = 100) String dosage,
            @Size(max = 100) String frequency,
            DomainEnums.MedicationStatus status,
            @Size(max = 120) String source,
            @Size(max = 1000) String notes
    ) {
    }

    public record MedicationResponse(
            UUID medicationId,
            UUID patientId,
            String medicationName,
            String dosage,
            String frequency,
            DomainEnums.MedicationStatus status,
            String source,
            String notes,
            Instant recordedAt,
            String recordedBySubject,
            Instant updatedAt,
            String updatedBySubject
    ) {
    }

    public record AllergyRequest(
            @NotBlank @Size(max = 200) String substance,
            @Size(max = 300) String reaction,
            DomainEnums.AllergySeverity severity,
            DomainEnums.AllergyVerificationStatus verificationStatus,
            @Size(max = 120) String source,
            @Size(max = 1000) String notes
    ) {
    }

    public record AllergyResponse(
            UUID allergyId,
            UUID patientId,
            String substance,
            String reaction,
            DomainEnums.AllergySeverity severity,
            DomainEnums.AllergyVerificationStatus verificationStatus,
            String source,
            String notes,
            Instant recordedAt,
            String recordedBySubject,
            Instant updatedAt,
            String updatedBySubject
    ) {
    }

    // ---- Medical & sleep clinical context ----

    public record UpsertPatientClinicalContextRequest(
            @Size(max = 2000) String existingConditions,
            @Size(max = 2000) String previousDiagnoses,
            @Size(max = 2000) String previousSurgeries,
            DomainEnums.TriStateHistory cardiovascularHistory,
            DomainEnums.TriStateHistory respiratoryHistory,
            DomainEnums.TriStateHistory diabetesHistory,
            @Size(max = 2000) String familyHistory,
            DomainEnums.SmokingHistory smokingHistory,
            DomainEnums.AlcoholUseHistory alcoholUseHistory,
            @Size(max = 1000) String reasonForStudy,
            @Size(max = 2000) String mainSleepComplaints,
            DomainEnums.TriStateHistory snoringHistory,
            DomainEnums.TriStateHistory breathingInterruptions,
            DomainEnums.TriStateHistory daytimeSleepiness,
            DomainEnums.TriStateHistory previousOsaDiagnosis,
            DomainEnums.TriStateHistory previousSleepStudies,
            @Min(0) @Max(1440) Integer typicalSleepDurationMinutes,
            @Size(max = 300) String usualSleepSchedule,
            DomainEnums.TriStateHistory cpapBipapUse,
            @Size(max = 1000) String sleepMedicationNotes,
            @Size(max = 2000) String referringClinicianNotes,
            @Size(max = 4000) String clinicianNotes
    ) {
    }

    public record PatientClinicalContextResponse(
            UUID patientId,
            UUID tenantId,
            String existingConditions,
            String previousDiagnoses,
            String previousSurgeries,
            DomainEnums.TriStateHistory cardiovascularHistory,
            DomainEnums.TriStateHistory respiratoryHistory,
            DomainEnums.TriStateHistory diabetesHistory,
            String familyHistory,
            DomainEnums.SmokingHistory smokingHistory,
            DomainEnums.AlcoholUseHistory alcoholUseHistory,
            String reasonForStudy,
            String mainSleepComplaints,
            DomainEnums.TriStateHistory snoringHistory,
            DomainEnums.TriStateHistory breathingInterruptions,
            DomainEnums.TriStateHistory daytimeSleepiness,
            DomainEnums.TriStateHistory previousOsaDiagnosis,
            DomainEnums.TriStateHistory previousSleepStudies,
            Integer typicalSleepDurationMinutes,
            String usualSleepSchedule,
            DomainEnums.TriStateHistory cpapBipapUse,
            String sleepMedicationNotes,
            String referringClinicianNotes,
            String clinicianNotes,
            Instant createdAt,
            String createdBySubject,
            Instant updatedAt,
            String updatedBySubject
    ) {
    }

    // ---- Duplicate detection (never auto-merges) ----

    public record DuplicateSearchRequest(
            @Size(max = 120) String firstName,
            @Size(max = 120) String lastName,
            LocalDate dateOfBirth,
            @Size(max = 64) String hospitalMrn,
            @Email @Size(max = 254) String email
    ) {
    }

    public record DuplicateCandidateResponse(
            UUID patientId,
            String hospitalMrn,
            String firstName,
            String lastName,
            LocalDate dateOfBirth,
            DomainEnums.PatientRecordStatus recordStatus,
            List<String> matchedSignals
    ) {
    }

    public record ControlledMergeRequest(
            @NotNull UUID targetPatientId,
            @NotBlank @Size(max = 500) String reason
    ) {
    }

    // ---- Professional profiles & care-team assignments ----

    public record UpsertProfessionalProfileRequest(
            UUID primaryTenantId,
            @NotBlank @Size(max = 160) String displayName,
            @Size(max = 120) String designation,
            @Size(max = 120) String department,
            @Size(max = 120) String specialty,
            @Size(max = 100) String registrationIdentifier
    ) {
    }

    public record VerifyProfessionalCredentialRequest(
            @NotNull DomainEnums.CredentialVerificationStatus status,
            @Size(max = 500) String notes
    ) {
    }

    public record ProfessionalProfileResponse(
            UUID userId,
            UUID primaryTenantId,
            String displayName,
            String designation,
            String department,
            String specialty,
            String registrationIdentifier,
            DomainEnums.CredentialVerificationStatus credentialVerificationStatus,
            String credentialVerifiedBySubject,
            Instant credentialVerifiedAt,
            String credentialVerificationNotes,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CreateCareAssignmentRequest(
            @NotNull UUID clinicianUserId,
            @NotNull DomainEnums.CareAssignmentRole assignmentRole,
            @Size(max = 500) String reason
    ) {
    }

    public record EndCareAssignmentRequest(
            @Size(max = 500) String reason
    ) {
    }

    public record CareAssignmentResponse(
            UUID assignmentId,
            UUID tenantId,
            UUID patientId,
            UUID clinicianUserId,
            DomainEnums.CareAssignmentRole assignmentRole,
            DomainEnums.CareAssignmentStatus assignmentStatus,
            Instant assignedAt,
            String assignedBySubject,
            Instant endedAt,
            String endedBySubject,
            String reason,
            String endReason
    ) {
    }
}
