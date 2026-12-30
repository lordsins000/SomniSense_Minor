package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "patients",
        uniqueConstraints = @UniqueConstraint(name = "uq_patients_tenant_pseudonym", columnNames = {"tenant_id", "patient_pseudonym"})
)
public class PatientEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "patient_pseudonym", nullable = false)
    private String patientPseudonym;

    @Enumerated(EnumType.STRING)
    @Column(name = "cohort_origin", nullable = false)
    private DomainEnums.CohortOrigin cohortOrigin;

    @Column(name = "display_label", length = 160)
    private String displayLabel;

    @Column(name = "external_mrn", length = 64)
    private String externalMrn;

    @Column(name = "notes_summary", length = 1000)
    private String notesSummary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Column(name = "updated_by_subject")
    private String updatedBySubject;

    @Column(name = "tenant_id", updatable = false)
    private UUID tenantId;

    protected PatientEntity() {
    }

    public PatientEntity(String patientPseudonym, DomainEnums.CohortOrigin cohortOrigin) {
        this(patientPseudonym, cohortOrigin, null);
    }

    public PatientEntity(String patientPseudonym, DomainEnums.CohortOrigin cohortOrigin, UUID tenantId) {
        Instant now = Instant.now();
        this.patientPseudonym = patientPseudonym;
        this.cohortOrigin = cohortOrigin;
        this.tenantId = tenantId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateAdministrativeDetails(
            String displayLabel,
            String externalMrn,
            String notesSummary,
            String actorSubject
    ) {
        this.displayLabel = normalizeOptional(displayLabel);
        this.externalMrn = normalizeOptional(externalMrn);
        this.notesSummary = normalizeOptional(notesSummary);
        this.updatedBySubject = normalizeOptional(actorSubject);
        this.updatedAt = Instant.now();
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public UUID getPatientId() { return patientId; }
    public String getPatientPseudonym() { return patientPseudonym; }
    public DomainEnums.CohortOrigin getCohortOrigin() { return cohortOrigin; }
    public String getDisplayLabel() { return displayLabel; }
    public String getExternalMrn() { return externalMrn; }
    public String getNotesSummary() { return notesSummary; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }
    public UUID getTenantId() { return tenantId; }
}
