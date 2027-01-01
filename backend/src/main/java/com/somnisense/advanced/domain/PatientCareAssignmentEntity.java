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
@Table(name = "patient_care_assignments")
public class PatientCareAssignmentEntity {

    @Id
    @Column(name = "assignment_id", nullable = false, updatable = false)
    private UUID assignmentId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "patient_id", nullable = false, updatable = false)
    private UUID patientId;

    @Column(name = "clinician_user_id", nullable = false, updatable = false)
    private UUID clinicianUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_role", nullable = false, updatable = false)
    private DomainEnums.CareAssignmentRole assignmentRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_status", nullable = false)
    private DomainEnums.CareAssignmentStatus assignmentStatus = DomainEnums.CareAssignmentStatus.ACTIVE;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @Column(name = "assigned_by_subject", nullable = false, updatable = false)
    private String assignedBySubject;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "ended_by_subject")
    private String endedBySubject;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "end_reason", length = 500)
    private String endReason;

    protected PatientCareAssignmentEntity() {
    }

    public PatientCareAssignmentEntity(
            UUID tenantId,
            UUID patientId,
            UUID clinicianUserId,
            DomainEnums.CareAssignmentRole assignmentRole,
            String reason,
            String actorSubject
    ) {
        this.assignmentId = UUID.randomUUID();
        this.tenantId = tenantId;
        this.patientId = patientId;
        this.clinicianUserId = clinicianUserId;
        this.assignmentRole = assignmentRole;
        this.assignmentStatus = DomainEnums.CareAssignmentStatus.ACTIVE;
        this.assignedAt = Instant.now();
        this.assignedBySubject = actorSubject;
        this.reason = (reason == null || reason.isBlank()) ? null : reason.trim();
    }

    public UUID getAssignmentId() { return assignmentId; }
    public UUID getTenantId() { return tenantId; }
    public UUID getPatientId() { return patientId; }
    public UUID getClinicianUserId() { return clinicianUserId; }
    public DomainEnums.CareAssignmentRole getAssignmentRole() { return assignmentRole; }
    public DomainEnums.CareAssignmentStatus getAssignmentStatus() { return assignmentStatus; }
    public Instant getAssignedAt() { return assignedAt; }
    public String getAssignedBySubject() { return assignedBySubject; }
    public Instant getEndedAt() { return endedAt; }
    public String getEndedBySubject() { return endedBySubject; }
    public String getReason() { return reason; }
    public String getEndReason() { return endReason; }

    public void end(String actorSubject, String endReason) {
        this.assignmentStatus = DomainEnums.CareAssignmentStatus.ENDED;
        this.endedAt = Instant.now();
        this.endedBySubject = actorSubject;
        if (endReason != null && !endReason.isBlank()) {
            this.endReason = endReason.trim();
        }
    }
}
