package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "patient_profiles")
public class PatientProfileEntity {

    @Id
    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "hospital_mrn")
    private String hospitalMrn;

    @Column(name = "first_name", nullable = false, length = 120)
    private String firstName;

    @Column(name = "middle_name", length = 120)
    private String middleName;

    @Column(name = "last_name", nullable = false, length = 120)
    private String lastName;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @Column(name = "sex", nullable = false)
    private DomainEnums.PatientSex sex = DomainEnums.PatientSex.NOT_RECORDED;

    @Column(name = "gender", length = 64)
    private String gender;

    @Enumerated(EnumType.STRING)
    @Column(name = "blood_group")
    private DomainEnums.BloodGroup bloodGroup;

    @Column(name = "preferred_language", length = 32)
    private String preferredLanguage;

    @Column(name = "profile_photo_object_key", length = 512)
    private String profilePhotoObjectKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "record_status", nullable = false)
    private DomainEnums.PatientRecordStatus recordStatus = DomainEnums.PatientRecordStatus.ACTIVE;

    @Column(name = "merged_into_patient_id")
    private UUID mergedIntoPatientId;

    @Column(name = "merge_reason", length = 500)
    private String mergeReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by_subject", nullable = false, updatable = false)
    private String createdBySubject;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by_subject", nullable = false)
    private String updatedBySubject;

    protected PatientProfileEntity() {
    }

    public PatientProfileEntity(UUID patientId, UUID tenantId, String firstName, String lastName, String actorSubject) {
        Instant now = Instant.now();
        this.patientId = patientId;
        this.tenantId = tenantId;
        this.firstName = firstName.trim();
        this.lastName = lastName.trim();
        this.createdAt = now;
        this.createdBySubject = actorSubject;
        this.updatedAt = now;
        this.updatedBySubject = actorSubject;
    }

    public UUID getPatientId() { return patientId; }
    public UUID getTenantId() { return tenantId; }
    public String getHospitalMrn() { return hospitalMrn; }
    public String getFirstName() { return firstName; }
    public String getMiddleName() { return middleName; }
    public String getLastName() { return lastName; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public DomainEnums.PatientSex getSex() { return sex; }
    public String getGender() { return gender; }
    public DomainEnums.BloodGroup getBloodGroup() { return bloodGroup; }
    public String getPreferredLanguage() { return preferredLanguage; }
    public String getProfilePhotoObjectKey() { return profilePhotoObjectKey; }
    public DomainEnums.PatientRecordStatus getRecordStatus() { return recordStatus; }
    public UUID getMergedIntoPatientId() { return mergedIntoPatientId; }
    public String getMergeReason() { return mergeReason; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBySubject() { return createdBySubject; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }

    public void updateProfile(
            String hospitalMrn,
            String firstName,
            String middleName,
            String lastName,
            LocalDate dateOfBirth,
            DomainEnums.PatientSex sex,
            String gender,
            DomainEnums.BloodGroup bloodGroup,
            String preferredLanguage,
            DomainEnums.PatientRecordStatus recordStatus,
            String actorSubject
    ) {
        this.hospitalMrn = blankToNull(hospitalMrn);
        this.firstName = firstName.trim();
        this.middleName = blankToNull(middleName);
        this.lastName = lastName.trim();
        this.dateOfBirth = dateOfBirth;
        this.sex = sex != null ? sex : DomainEnums.PatientSex.NOT_RECORDED;
        this.gender = blankToNull(gender);
        this.bloodGroup = bloodGroup;
        this.preferredLanguage = blankToNull(preferredLanguage);
        if (this.mergedIntoPatientId == null) {
            this.recordStatus = recordStatus != null ? recordStatus : DomainEnums.PatientRecordStatus.ACTIVE;
        } else {
            this.recordStatus = DomainEnums.PatientRecordStatus.ARCHIVED;
        }
        this.updatedAt = Instant.now();
        this.updatedBySubject = actorSubject;
    }

    public void markMergedInto(UUID targetPatientId, String mergeReason, String actorSubject) {
        this.mergedIntoPatientId = targetPatientId;
        this.mergeReason = blankToNull(mergeReason);
        this.recordStatus = DomainEnums.PatientRecordStatus.ARCHIVED;
        this.updatedAt = Instant.now();
        this.updatedBySubject = actorSubject;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
