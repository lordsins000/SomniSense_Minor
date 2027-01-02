package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Append-only notification delivery and tracking ledger (V30).
 * Never stores PHI, message bodies, or recipient email addresses.
 */
@Entity
@Table(name = "notification_delivery_attempts")
public class NotificationDeliveryAttemptEntity {

    @Id
    @Column(name = "attempt_id", nullable = false, updatable = false)
    private UUID attemptId;

    @Column(name = "notification_id", nullable = false, updatable = false)
    private UUID notificationId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "channel", nullable = false, updatable = false, length = 20)
    private String channel;

    @Column(name = "delivery_status", nullable = false, updatable = false, length = 32)
    private String deliveryStatus;

    @Column(name = "provider", updatable = false, length = 64)
    private String provider;

    @Column(name = "provider_message_ref", updatable = false, length = 255)
    private String providerMessageRef;

    @Column(name = "error_code", updatable = false, length = 80)
    private String errorCode;

    @Column(name = "idempotency_key", updatable = false, length = 160)
    private String idempotencyKey;

    @Column(name = "attempted_at", nullable = false, updatable = false)
    private Instant attemptedAt;

    protected NotificationDeliveryAttemptEntity() {
    }

    public NotificationDeliveryAttemptEntity(
            UUID notificationId,
            UUID tenantId,
            String channel,
            String deliveryStatus,
            String provider,
            String providerMessageRef,
            String errorCode,
            String idempotencyKey
    ) {
        this.attemptId = UUID.randomUUID();
        this.notificationId = notificationId;
        this.tenantId = tenantId;
        this.channel = channel;
        this.deliveryStatus = deliveryStatus;
        this.provider = provider;
        this.providerMessageRef = providerMessageRef;
        this.errorCode = errorCode;
        this.idempotencyKey = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.trim();
        this.attemptedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getAttemptId() { return attemptId; }
    public UUID getNotificationId() { return notificationId; }
    public UUID getTenantId() { return tenantId; }
    public String getChannel() { return channel; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public String getProvider() { return provider; }
    public String getProviderMessageRef() { return providerMessageRef; }
    public String getErrorCode() { return errorCode; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getAttemptedAt() { return attemptedAt; }
}
