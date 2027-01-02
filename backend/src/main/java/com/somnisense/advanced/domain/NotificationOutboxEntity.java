package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Durable transactional notification outbox row (V31).
 * Never stores email bodies, clinical findings, diagnoses, or patient names.
 */
@Entity
@Table(name = "notification_outbox")
public class NotificationOutboxEntity {

    @Id
    @Column(name = "outbox_id", nullable = false, updatable = false)
    private UUID outboxId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "notification_id", nullable = false, updatable = false)
    private UUID notificationId;

    @Column(name = "channel", nullable = false, updatable = false, length = 20)
    private String channel;

    @Column(name = "template_code", nullable = false, updatable = false, length = 64)
    private String templateCode;

    @Column(name = "recipient_user_id", updatable = false)
    private UUID recipientUserId;

    @Column(name = "recipient_address", updatable = false, length = 320)
    private String recipientAddress;

    @Column(name = "idempotency_key", updatable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false, updatable = false)
    private int maxAttempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "lease_token")
    private UUID leaseToken;

    @Column(name = "lease_expires_at")
    private Instant leaseExpiresAt;

    @Column(name = "last_error_code", length = 80)
    private String lastErrorCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected NotificationOutboxEntity() {
    }

    public NotificationOutboxEntity(
            UUID tenantId,
            UUID notificationId,
            String channel,
            String templateCode,
            UUID recipientUserId,
            String recipientAddress,
            String idempotencyKey,
            int maxAttempts
    ) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.outboxId = UUID.randomUUID();
        this.tenantId = tenantId;
        this.notificationId = notificationId;
        this.channel = channel;
        this.templateCode = templateCode;
        this.recipientUserId = recipientUserId;
        this.recipientAddress = recipientAddress;
        this.idempotencyKey = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.trim();
        this.status = "PENDING";
        this.attemptCount = 0;
        this.maxAttempts = maxAttempts;
        this.nextAttemptAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getOutboxId() { return outboxId; }
    public UUID getTenantId() { return tenantId; }
    public UUID getNotificationId() { return notificationId; }
    public String getChannel() { return channel; }
    public String getTemplateCode() { return templateCode; }
    public UUID getRecipientUserId() { return recipientUserId; }
    public String getRecipientAddress() { return recipientAddress; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public String getStatus() { return status; }
    public int getAttemptCount() { return attemptCount; }
    public int getMaxAttempts() { return maxAttempts; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public UUID getLeaseToken() { return leaseToken; }
    public Instant getLeaseExpiresAt() { return leaseExpiresAt; }
    public String getLastErrorCode() { return lastErrorCode; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
