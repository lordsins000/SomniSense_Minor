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
 * Tenant-scoped, role- and recipient-isolated in-app workflow notification.
 * Only {@code readAt} may be set once by the recipient.
 */
@Entity
@Table(name = "workflow_notifications")
public class WorkflowNotificationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "notification_id", nullable = false, updatable = false)
    private UUID notificationId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "recipient_user_id", updatable = false)
    private UUID recipientUserId;

    @Column(name = "recipient_subject", nullable = false, updatable = false)
    private String recipientSubject;

    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_role", nullable = false, updatable = false)
    private DomainEnums.NotificationRecipientRole recipientRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", nullable = false, updatable = false)
    private DomainEnums.WorkflowNotificationType notificationType;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "report_id", updatable = false)
    private UUID reportId;

    @Column(name = "title", nullable = false, updatable = false)
    private String title;

    @Column(name = "message", nullable = false, updatable = false)
    private String message;

    @Column(name = "created_by_subject", nullable = false, updatable = false)
    private String createdBySubject;

    @Column(name = "idempotency_key", updatable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);

    @Column(name = "read_at")
    private Instant readAt;

    protected WorkflowNotificationEntity() {
    }

    public WorkflowNotificationEntity(
            UUID tenantId,
            UUID recipientUserId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole,
            DomainEnums.WorkflowNotificationType notificationType,
            UUID sessionId,
            UUID reportId,
            String title,
            String message,
            String createdBySubject
    ) {
        this(tenantId, recipientUserId, recipientSubject, recipientRole, notificationType,
                sessionId, reportId, title, message, createdBySubject, null);
    }

    public WorkflowNotificationEntity(
            UUID tenantId,
            UUID recipientUserId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole,
            DomainEnums.WorkflowNotificationType notificationType,
            UUID sessionId,
            UUID reportId,
            String title,
            String message,
            String createdBySubject,
            String idempotencyKey
    ) {
        if (recipientRole == DomainEnums.NotificationRecipientRole.patient
                && notificationType != DomainEnums.WorkflowNotificationType.REPORT_RELEASED) {
            throw new IllegalArgumentException("Patients may only receive REPORT_RELEASED notifications.");
        }
        this.tenantId = tenantId;
        this.recipientUserId = recipientUserId;
        this.recipientSubject = recipientSubject;
        this.recipientRole = recipientRole;
        this.notificationType = notificationType;
        this.sessionId = sessionId;
        this.reportId = reportId;
        this.title = title;
        this.message = message;
        this.createdBySubject = createdBySubject;
        this.idempotencyKey = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.trim();
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void markRead() {
        if (this.readAt == null) {
            this.readAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        }
    }

    public UUID getNotificationId() { return notificationId; }

    /** Assigns the UUID generated prior to an atomic native INSERT ... ON CONFLICT DO NOTHING. */
    public void assignGeneratedNotificationIdOnce(UUID notificationId) {
        if (notificationId == null) {
            throw new IllegalArgumentException("notificationId must not be null");
        }
        if (this.notificationId != null && !this.notificationId.equals(notificationId)) {
            throw new IllegalStateException("notificationId is already assigned and immutable");
        }
        this.notificationId = notificationId;
    }
    public UUID getTenantId() { return tenantId; }
    public UUID getRecipientUserId() { return recipientUserId; }
    public String getRecipientSubject() { return recipientSubject; }
    public DomainEnums.NotificationRecipientRole getRecipientRole() { return recipientRole; }
    public DomainEnums.WorkflowNotificationType getNotificationType() { return notificationType; }
    public UUID getSessionId() { return sessionId; }
    public UUID getReportId() { return reportId; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getCreatedBySubject() { return createdBySubject; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
}
