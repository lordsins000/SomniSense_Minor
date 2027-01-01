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
@Table(name = "patient_medications")
public class PatientMedicationEntity {

    @Id
    @Column(name = "medication_id", nullable = false, updatable = false)
    private UUID medicationId;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "medication_name", nullable = false, length = 200)
    private String medicationName;

    @Column(name = "dosage", length = 100)
    private String dosage;

    @Column(name = "frequency", length = 100)
    private String frequency;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private DomainEnums.MedicationStatus status = DomainEnums.MedicationStatus.UNKNOWN;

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

    protected PatientMedicationEntity() {
    }

    public PatientMedicationEntity(
            UUID patientId,
            UUID tenantId,
            String medicationName,
            String dosage,
            String frequency,
            DomainEnums.MedicationStatus status,
            String source,
            String notes,
            String actorSubject
    ) {
        Instant now = Instant.now();
        this.medicationId = UUID.randomUUID();
        this.patientId = patientId;
        this.tenantId = tenantId;
        this.medicationName = medicationName.trim();
        this.dosage = blankToNull(dosage);
        this.frequency = blankToNull(frequency);
        this.status = status != null ? status : DomainEnums.MedicationStatus.UNKNOWN;
        this.source = blankToNull(source);
        this.notes = blankToNull(notes);
        this.recordedAt = now;
        this.recordedBySubject = actorSubject;
        this.updatedAt = now;
        this.updatedBySubject = actorSubject;
    }

    public UUID getMedicationId() { return medicationId; }
    public UUID getPatientId() { return patientId; }
    public UUID getTenantId() { return tenantId; }
    public String getMedicationName() { return medicationName; }
    public String getDosage() { return dosage; }
    public String getFrequency() { return frequency; }
    public DomainEnums.MedicationStatus getStatus() { return status; }
    public String getSource() { return source; }
    public String getNotes() { return notes; }
    public Instant getRecordedAt() { return recordedAt; }
    public String getRecordedBySubject() { return recordedBySubject; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }

    public void update(
            String medicationName,
            String dosage,
            String frequency,
            DomainEnums.MedicationStatus status,
            String source,
            String notes,
            String actorSubject
    ) {
        this.medicationName = medicationName.trim();
        this.dosage = blankToNull(dosage);
        this.frequency = blankToNull(frequency);
        this.status = status != null ? status : DomainEnums.MedicationStatus.UNKNOWN;
        this.source = blankToNull(source);
        this.notes = blankToNull(notes);
        this.updatedAt = Instant.now();
        this.updatedBySubject = actorSubject;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
