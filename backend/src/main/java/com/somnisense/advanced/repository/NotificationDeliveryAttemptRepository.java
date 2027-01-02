package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.NotificationDeliveryAttemptEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationDeliveryAttemptRepository extends JpaRepository<NotificationDeliveryAttemptEntity, UUID> {
    List<NotificationDeliveryAttemptEntity> findAllByTenantIdAndNotificationIdOrderByAttemptedAtDesc(
            UUID tenantId, UUID notificationId);

    Optional<NotificationDeliveryAttemptEntity> findByTenantIdAndChannelAndIdempotencyKey(
            UUID tenantId, String channel, String idempotencyKey);

    /**
     * Race-free atomic append-only insert (V30): never throws unique-violation or aborts the
     * enclosing PostgreSQL transaction on duplicate (tenant_id, channel, idempotency_key).
     */
    @Modifying
    @Query(value = """
            INSERT INTO public.notification_delivery_attempts (
                attempt_id, notification_id, tenant_id, channel, delivery_status,
                provider, provider_message_ref, error_code, idempotency_key, attempted_at
            ) VALUES (
                :attemptId, :notificationId, :tenantId, :channel, :deliveryStatus,
                :provider, :providerMessageRef, :errorCode, :idempotencyKey, :attemptedAt
            )
            ON CONFLICT (tenant_id, channel, idempotency_key) WHERE idempotency_key IS NOT NULL
            DO NOTHING
            """, nativeQuery = true)
    int insertAttemptIfAbsent(
            @Param("attemptId") UUID attemptId,
            @Param("notificationId") UUID notificationId,
            @Param("tenantId") UUID tenantId,
            @Param("channel") String channel,
            @Param("deliveryStatus") String deliveryStatus,
            @Param("provider") String provider,
            @Param("providerMessageRef") String providerMessageRef,
            @Param("errorCode") String errorCode,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("attemptedAt") Instant attemptedAt
    );
}
