package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Append-only immutable audit event for clinical workflow transitions and doctor review notes.
 */
@Entity
@Table(name = "clinical_review_events")
public class ClinicalReviewEventEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "event_id", nullable = false, updatable = false)
    private UUID eventId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "report_id", updatable = false)
    private UUID reportId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false)
    private DomainEnums.ClinicalReviewEventType eventType;

    @Column(name = "from_status", updatable = false)
    private String fromStatus;

    @Column(name = "to_status", updatable = false)
    private String toStatus;

    @Column(name = "clinical_note", updatable = false)
    private String clinicalNote;

    @Column(name = "actor_subject", nullable = false, updatable = false)
    private String actorSubject;

    @Column(name = "actor_role", nullable = false, updatable = false)
    private String actorRole;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    protected ClinicalReviewEventEntity() {
    }

    public ClinicalReviewEventEntity(
            UUID tenantId,
            UUID sessionId,
            UUID reportId,
            DomainEnums.ClinicalReviewEventType eventType,
            String fromStatus,
            String toStatus,
            String clinicalNote,
            String actorSubject,
            String actorRole,
            UUID requestId
    ) {
        this.tenantId = tenantId;
        this.sessionId = sessionId;
        this.reportId = reportId;
        this.eventType = eventType;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.clinicalNote = clinicalNote != null && !clinicalNote.isBlank() ? clinicalNote.trim() : null;
        this.actorSubject = actorSubject;
        this.actorRole = actorRole;
        this.requestId = requestId != null ? requestId : UUID.randomUUID();
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getEventId() { return eventId; }
    public UUID getTenantId() { return tenantId; }
    public UUID getSessionId() { return sessionId; }
    public UUID getReportId() { return reportId; }
    public DomainEnums.ClinicalReviewEventType getEventType() { return eventType; }
    public String getFromStatus() { return fromStatus; }
    public String getToStatus() { return toStatus; }
    public String getClinicalNote() { return clinicalNote; }
    public String getActorSubject() { return actorSubject; }
    public String getActorRole() { return actorRole; }
    public UUID getRequestId() { return requestId; }
    public Instant getCreatedAt() { return createdAt; }
}
