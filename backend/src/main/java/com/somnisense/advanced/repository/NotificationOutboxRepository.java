package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.NotificationOutboxEntity;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutboxEntity, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO public.notification_outbox (
                outbox_id, tenant_id, notification_id, channel, template_code,
                recipient_user_id, recipient_address, idempotency_key,
                status, attempt_count, max_attempts, next_attempt_at, created_at, updated_at
            ) VALUES (
                :outboxId, :tenantId, :notificationId, :channel, :templateCode,
                :recipientUserId, :recipientAddress, :idempotencyKey,
                'PENDING', 0, :maxAttempts, :now, :now, :now
            )
            ON CONFLICT (tenant_id, channel, idempotency_key) WHERE idempotency_key IS NOT NULL
            DO NOTHING
            """, nativeQuery = true)
    int enqueueIfAbsent(
            @Param("outboxId") UUID outboxId,
            @Param("tenantId") UUID tenantId,
            @Param("notificationId") UUID notificationId,
            @Param("channel") String channel,
            @Param("templateCode") String templateCode,
            @Param("recipientUserId") UUID recipientUserId,
            @Param("recipientAddress") String recipientAddress,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("maxAttempts") int maxAttempts,
            @Param("now") Instant now
    );

    @Query(value = """
            SELECT * FROM public.notification_outbox
            WHERE attempt_count < max_attempts
              AND (
                    (status IN ('PENDING', 'RETRY_WAIT') AND next_attempt_at <= :now)
                 OR (status = 'CLAIMED' AND lease_expires_at <= :now)
              )
            ORDER BY next_attempt_at ASC
            LIMIT :batchSize
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<NotificationOutboxEntity> lockNextClaimableBatch(
            @Param("now") Instant now,
            @Param("batchSize") int batchSize
    );

    @Modifying
    @Query(value = """
            UPDATE public.notification_outbox
            SET status = 'DEAD_LETTER',
                last_error_code = 'LEASE_ATTEMPTS_EXHAUSTED',
                lease_token = NULL,
                lease_expires_at = NULL,
                completed_at = :now,
                updated_at = :now
            WHERE status = 'CLAIMED'
              AND lease_expires_at <= :now
              AND attempt_count >= max_attempts
            """, nativeQuery = true)
    int deadLetterExhaustedClaims(@Param("now") Instant now);

    @Modifying
    @Query(value = """
            UPDATE public.notification_outbox
            SET status = 'CLAIMED',
                attempt_count = attempt_count + 1,
                lease_token = :leaseToken,
                lease_expires_at = :leaseExpiresAt,
                updated_at = :now
            WHERE outbox_id = :outboxId
              AND attempt_count < max_attempts
              AND (
                    status IN ('PENDING', 'RETRY_WAIT')
                 OR (status = 'CLAIMED' AND lease_expires_at <= :now)
              )
            """, nativeQuery = true)
    int markClaimed(
            @Param("outboxId") UUID outboxId,
            @Param("leaseToken") UUID leaseToken,
            @Param("leaseExpiresAt") Instant leaseExpiresAt,
            @Param("now") Instant now
    );

    @Modifying
    @Query(value = """
            UPDATE public.notification_outbox
            SET status = :status,
                last_error_code = :lastErrorCode,
                next_attempt_at = :nextAttemptAt,
                lease_token = NULL,
                lease_expires_at = NULL,
                completed_at = :completedAt,
                updated_at = :now
            WHERE outbox_id = :outboxId
              AND lease_token = :leaseToken
              AND status = 'CLAIMED'
            """, nativeQuery = true)
    int completeClaim(
            @Param("outboxId") UUID outboxId,
            @Param("leaseToken") UUID leaseToken,
            @Param("status") String status,
            @Param("lastErrorCode") String lastErrorCode,
            @Param("nextAttemptAt") Instant nextAttemptAt,
            @Param("completedAt") Instant completedAt,
            @Param("now") Instant now
    );

    @Query(value = """
            SELECT public.internal_record_outbox_delivery_attempt(
                :attemptId, :outboxId, :leaseToken, :deliveryStatus,
                :provider, :providerRef, :errorCode, :idempotencyKey
            )
            """, nativeQuery = true)
    boolean recordWorkerDeliveryAttempt(
            @Param("attemptId") UUID attemptId,
            @Param("outboxId") UUID outboxId,
            @Param("leaseToken") UUID leaseToken,
            @Param("deliveryStatus") String deliveryStatus,
            @Param("provider") String provider,
            @Param("providerRef") String providerRef,
            @Param("errorCode") String errorCode,
            @Param("idempotencyKey") String idempotencyKey
    );

    long countByStatus(String status);

    @Query(value = "SELECT MIN(created_at) FROM public.notification_outbox WHERE status IN ('PENDING', 'RETRY_WAIT')", nativeQuery = true)
    Instant findOldestPendingCreatedAt();
}
