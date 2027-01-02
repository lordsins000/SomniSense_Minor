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
@Table(name = "patient_clinical_context")
public class PatientClinicalContextEntity {

    @Id
    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "existing_conditions", length = 2000)
    private String existingConditions;

    @Column(name = "previous_diagnoses", length = 2000)
    private String previousDiagnoses;

    @Column(name = "previous_surgeries", length = 2000)
    private String previousSurgeries;

    @Enumerated(EnumType.STRING)
    @Column(name = "cardiovascular_history", nullable = false)
    private DomainEnums.TriStateHistory cardiovascularHistory = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "respiratory_history", nullable = false)
    private DomainEnums.TriStateHistory respiratoryHistory = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "diabetes_history", nullable = false)
    private DomainEnums.TriStateHistory diabetesHistory = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Column(name = "family_history", length = 2000)
    private String familyHistory;

    @Enumerated(EnumType.STRING)
    @Column(name = "smoking_history", nullable = false)
    private DomainEnums.SmokingHistory smokingHistory = DomainEnums.SmokingHistory.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "alcohol_use_history", nullable = false)
    private DomainEnums.AlcoholUseHistory alcoholUseHistory = DomainEnums.AlcoholUseHistory.NOT_RECORDED;

    @Column(name = "reason_for_study", length = 1000)
    private String reasonForStudy;

    @Column(name = "main_sleep_complaints", length = 2000)
    private String mainSleepComplaints;

    @Enumerated(EnumType.STRING)
    @Column(name = "snoring_history", nullable = false)
    private DomainEnums.TriStateHistory snoringHistory = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "breathing_interruptions", nullable = false)
    private DomainEnums.TriStateHistory breathingInterruptions = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "daytime_sleepiness", nullable = false)
    private DomainEnums.TriStateHistory daytimeSleepiness = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_osa_diagnosis", nullable = false)
    private DomainEnums.TriStateHistory previousOsaDiagnosis = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_sleep_studies", nullable = false)
    private DomainEnums.TriStateHistory previousSleepStudies = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Column(name = "typical_sleep_duration_minutes")
    private Integer typicalSleepDurationMinutes;

    @Column(name = "usual_sleep_schedule", length = 300)
    private String usualSleepSchedule;

    @Enumerated(EnumType.STRING)
    @Column(name = "cpap_bipap_use", nullable = false)
    private DomainEnums.TriStateHistory cpapBipapUse = DomainEnums.TriStateHistory.NOT_RECORDED;

    @Column(name = "sleep_medication_notes", length = 1000)
    private String sleepMedicationNotes;

    @Column(name = "referring_clinician_notes", length = 2000)
    private String referringClinicianNotes;

    @Column(name = "clinician_notes", length = 4000)
    private String clinicianNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by_subject", nullable = false, updatable = false)
    private String createdBySubject;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by_subject", nullable = false)
    private String updatedBySubject;

    protected PatientClinicalContextEntity() {
    }

    public PatientClinicalContextEntity(UUID patientId, UUID tenantId, String actorSubject) {
        Instant now = Instant.now();
        this.patientId = patientId;
        this.tenantId = tenantId;
        this.createdAt = now;
        this.createdBySubject = actorSubject;
        this.updatedAt = now;
        this.updatedBySubject = actorSubject;
    }

    public UUID getPatientId() { return patientId; }
    public UUID getTenantId() { return tenantId; }
    public String getExistingConditions() { return existingConditions; }
    public String getPreviousDiagnoses() { return previousDiagnoses; }
    public String getPreviousSurgeries() { return previousSurgeries; }
    public DomainEnums.TriStateHistory getCardiovascularHistory() { return cardiovascularHistory; }
    public DomainEnums.TriStateHistory getRespiratoryHistory() { return respiratoryHistory; }
    public DomainEnums.TriStateHistory getDiabetesHistory() { return diabetesHistory; }
    public String getFamilyHistory() { return familyHistory; }
    public DomainEnums.SmokingHistory getSmokingHistory() { return smokingHistory; }
    public DomainEnums.AlcoholUseHistory getAlcoholUseHistory() { return alcoholUseHistory; }
    public String getReasonForStudy() { return reasonForStudy; }
    public String getMainSleepComplaints() { return mainSleepComplaints; }
    public DomainEnums.TriStateHistory getSnoringHistory() { return snoringHistory; }
    public DomainEnums.TriStateHistory getBreathingInterruptions() { return breathingInterruptions; }
    public DomainEnums.TriStateHistory getDaytimeSleepiness() { return daytimeSleepiness; }
    public DomainEnums.TriStateHistory getPreviousOsaDiagnosis() { return previousOsaDiagnosis; }
    public DomainEnums.TriStateHistory getPreviousSleepStudies() { return previousSleepStudies; }
    public Integer getTypicalSleepDurationMinutes() { return typicalSleepDurationMinutes; }
    public String getUsualSleepSchedule() { return usualSleepSchedule; }
    public DomainEnums.TriStateHistory getCpapBipapUse() { return cpapBipapUse; }
    public String getSleepMedicationNotes() { return sleepMedicationNotes; }
    public String getReferringClinicianNotes() { return referringClinicianNotes; }
    public String getClinicianNotes() { return clinicianNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBySubject() { return createdBySubject; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBySubject() { return updatedBySubject; }

    public void update(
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
            String actorSubject
    ) {
        this.existingConditions = blankToNull(existingConditions);
        this.previousDiagnoses = blankToNull(previousDiagnoses);
        this.previousSurgeries = blankToNull(previousSurgeries);
        this.cardiovascularHistory = orNotRecorded(cardiovascularHistory);
        this.respiratoryHistory = orNotRecorded(respiratoryHistory);
        this.diabetesHistory = orNotRecorded(diabetesHistory);
        this.familyHistory = blankToNull(familyHistory);
        this.smokingHistory = smokingHistory != null ? smokingHistory : DomainEnums.SmokingHistory.NOT_RECORDED;
        this.alcoholUseHistory = alcoholUseHistory != null ? alcoholUseHistory : DomainEnums.AlcoholUseHistory.NOT_RECORDED;
        this.reasonForStudy = blankToNull(reasonForStudy);
        this.mainSleepComplaints = blankToNull(mainSleepComplaints);
        this.snoringHistory = orNotRecorded(snoringHistory);
        this.breathingInterruptions = orNotRecorded(breathingInterruptions);
        this.daytimeSleepiness = orNotRecorded(daytimeSleepiness);
        this.previousOsaDiagnosis = orNotRecorded(previousOsaDiagnosis);
        this.previousSleepStudies = orNotRecorded(previousSleepStudies);
        this.typicalSleepDurationMinutes = typicalSleepDurationMinutes;
        this.usualSleepSchedule = blankToNull(usualSleepSchedule);
        this.cpapBipapUse = orNotRecorded(cpapBipapUse);
        this.sleepMedicationNotes = blankToNull(sleepMedicationNotes);
        this.referringClinicianNotes = blankToNull(referringClinicianNotes);
        this.clinicianNotes = blankToNull(clinicianNotes);
        this.updatedAt = Instant.now();
        this.updatedBySubject = actorSubject;
    }

    private static DomainEnums.TriStateHistory orNotRecorded(DomainEnums.TriStateHistory v) {
        return v != null ? v : DomainEnums.TriStateHistory.NOT_RECORDED;
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
