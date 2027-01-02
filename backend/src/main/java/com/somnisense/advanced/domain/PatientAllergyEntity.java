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
@Table(name = "patient_allergies")
public class PatientAllergyEntity {

    @Id
    @Column(name = "allergy_id", nullable = false, updatable = false)
    private UUID allergyId;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "substance", nullable = false, length = 200)
    private String substance;

    @Column(name = "reaction", length = 300)
    private String reaction;

    @Enumerated(EnumType.STRING)
    @Column(name = "severity", nullable = false)
    private DomainEnums.AllergySeverity severity = DomainEnums.AllergySeverity.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false)
    private DomainEnums.AllergyVerificationStatus verificationStatus = DomainEnums.AllergyVerificationStatus.UNKNOWN;

    @Column(name = "source", length = 120)
    private String source;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    @Column(name = "recorded_by_subject", nullable = false, updatable = false)
    private String recordedBySubject;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by_subject", nullable = false)
    private String updatedBySubject;

    protected PatientAllergyEntity() {
    }

    public PatientAllergyEntity(
            UUID patientId,
            UUID tenantId,
            String substance,
            String reaction,
            DomainEnums.AllergySeverity severity,
            DomainEnums.AllergyVerificationStatus verificationStatus,
            String source,
            String notes,
            String actorSubject
    ) {
        Instant now = Instant.now();
        this.allergyId = UUID.randomUUID();
        this.patientId = patientId;
        this.tenantId = tenantId;
        this.substance = substance.trim();
        this.reaction = blankToNull(reaction);
        this.severity = severity != null ? severity : DomainEnums.AllergySeverity.NOT_RECORDED;
        this.verificationStatus = verificationStatus != null ? verificationStatus : DomainEnums.AllergyVerificationStatus.UNKNOWN;
        this.source = blankToNull(source);
        this.notes = blankToNull(notes);
        this.recordedAt = now;
        this.recordedBySubject = actorSubject;
        this.updatedAt = now;
        this.updatedBySubject = actorSubject;
    }

    public UUID getAllergyId() { return allergyId; }
    public UUID getPatientId() { return patientId; }
    public UUID getTenantId() { return tenantId; }
    public String getSubstance() { return substance; }
    public String getReaction() { return reaction; }
    public DomainEnums.AllergySeverity getSeverity() { return severity; }
    public DomainEnums.AllergyVerificationStatus getVerificationStatus() { return verificationStatus; }
    public String getSource() { return source; }
    public String getNotes() { return notes; }
    public Instant getRecordedAt() { return recordedAt; }
    public String getRecordedBySubject() { return recordedBySubject; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }

    public void update(
            String substance,
            String reaction,
            DomainEnums.AllergySeverity severity,
            DomainEnums.AllergyVerificationStatus verificationStatus,
            String source,
            String notes,
            String actorSubject
    ) {
        this.substance = substance.trim();
        this.reaction = blankToNull(reaction);
        this.severity = severity != null ? severity : DomainEnums.AllergySeverity.NOT_RECORDED;
        this.verificationStatus = verificationStatus != null ? verificationStatus : DomainEnums.AllergyVerificationStatus.UNKNOWN;
        this.source = blankToNull(source);
        this.notes = blankToNull(notes);
        this.updatedAt = Instant.now();
        this.updatedBySubject = actorSubject;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
