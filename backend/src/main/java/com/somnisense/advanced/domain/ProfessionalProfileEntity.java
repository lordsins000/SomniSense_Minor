package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "professional_profiles")
public class ProfessionalProfileEntity {

    @Id
    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "primary_tenant_id")
    private UUID primaryTenantId;

    @Column(name = "display_name", nullable = false, length = 160)
    private String displayName;

    @Column(name = "designation", length = 120)
    private String designation;

    @Column(name = "department", length = 120)
    private String department;

    @Column(name = "specialty", length = 120)
    private String specialty;

    @Column(name = "registration_identifier", length = 100)
    private String registrationIdentifier;

    @Enumerated(EnumType.STRING)
    @Column(name = "credential_verification_status", nullable = false)
    private DomainEnums.CredentialVerificationStatus credentialVerificationStatus =
            DomainEnums.CredentialVerificationStatus.UNVERIFIED;

    @Column(name = "credential_verified_by_subject")
    private String credentialVerifiedBySubject;

    @Column(name = "credential_verified_at")
    private Instant credentialVerifiedAt;

    @Column(name = "credential_verification_notes", length = 500)
    private String credentialVerificationNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by_subject", nullable = false, updatable = false)
    private String createdBySubject;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by_subject", nullable = false)
    private String updatedBySubject;

    protected ProfessionalProfileEntity() {
    }

    public ProfessionalProfileEntity(UUID userId, UUID primaryTenantId, String displayName, String actorSubject) {
        Instant now = Instant.now();
        this.userId = userId;
        this.primaryTenantId = primaryTenantId;
        this.displayName = displayName.trim();
        this.credentialVerificationStatus = DomainEnums.CredentialVerificationStatus.UNVERIFIED;
        this.createdAt = now;
        this.createdBySubject = actorSubject;
        this.updatedAt = now;
        this.updatedBySubject = actorSubject;
    }

    public UUID getUserId() { return userId; }
    public UUID getPrimaryTenantId() { return primaryTenantId; }
    public String getDisplayName() { return displayName; }
    public String getDesignation() { return designation; }
    public String getDepartment() { return department; }
    public String getSpecialty() { return specialty; }
    public String getRegistrationIdentifier() { return registrationIdentifier; }
    public DomainEnums.CredentialVerificationStatus getCredentialVerificationStatus() { return credentialVerificationStatus; }
    public String getCredentialVerifiedBySubject() { return credentialVerifiedBySubject; }
    public Instant getCredentialVerifiedAt() { return credentialVerifiedAt; }
    public String getCredentialVerificationNotes() { return credentialVerificationNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBySubject() { return createdBySubject; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }

    public void updateMetadata(
            UUID primaryTenantId,
            String displayName,
            String designation,
            String department,
            String specialty,
            String registrationIdentifier,
            String actorSubject
    ) {
        String cleanDesignation = blankToNull(designation);
        String cleanDepartment = blankToNull(department);
        String cleanSpecialty = blankToNull(specialty);
        String cleanRegId = blankToNull(registrationIdentifier);
        boolean credentialFieldsChanged =
                !java.util.Objects.equals(this.primaryTenantId, primaryTenantId)
                        || !java.util.Objects.equals(this.designation, cleanDesignation)
                        || !java.util.Objects.equals(this.department, cleanDepartment)
                        || !java.util.Objects.equals(this.specialty, cleanSpecialty)
                        || !java.util.Objects.equals(this.registrationIdentifier, cleanRegId);

        this.primaryTenantId = primaryTenantId;
        this.displayName = displayName.trim();
        this.designation = cleanDesignation;
        this.department = cleanDepartment;
        this.specialty = cleanSpecialty;
        this.registrationIdentifier = cleanRegId;
        if (credentialFieldsChanged && this.credentialVerificationStatus != DomainEnums.CredentialVerificationStatus.UNVERIFIED) {
            this.credentialVerificationStatus = DomainEnums.CredentialVerificationStatus.UNVERIFIED;
            this.credentialVerifiedBySubject = null;
            this.credentialVerifiedAt = null;
            this.credentialVerificationNotes = null;
        }
        this.updatedAt = Instant.now();
        this.updatedBySubject = actorSubject;
    }

    public void updateCredentialVerification(
            DomainEnums.CredentialVerificationStatus status,
            String verifiedBySubject,
            String notes
    ) {
        Instant now = Instant.now();
        this.credentialVerificationStatus = status;
        if (status == DomainEnums.CredentialVerificationStatus.UNVERIFIED
                || status == DomainEnums.CredentialVerificationStatus.PENDING_REVIEW) {
            this.credentialVerifiedBySubject = null;
            this.credentialVerifiedAt = null;
        } else {
            this.credentialVerifiedBySubject = verifiedBySubject;
            this.credentialVerifiedAt = now;
        }
        this.credentialVerificationNotes = blankToNull(notes);
        this.updatedAt = now;
        this.updatedBySubject = verifiedBySubject;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
