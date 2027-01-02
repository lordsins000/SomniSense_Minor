package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.WorkflowNotificationEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkflowNotificationRepository extends JpaRepository<WorkflowNotificationEntity, UUID> {

    List<WorkflowNotificationEntity> findTop100ByTenantIdAndRecipientSubjectAndRecipientRoleOrderByCreatedAtDesc(
            UUID tenantId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole
    );

    List<WorkflowNotificationEntity> findTop100ByTenantIdAndRecipientUserIdAndRecipientSubjectAndRecipientRoleOrderByCreatedAtDesc(
            UUID tenantId,
            UUID recipientUserId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole
    );

    long countByTenantIdAndRecipientSubjectAndRecipientRoleAndReadAtIsNull(
            UUID tenantId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole
    );

    long countByTenantIdAndRecipientUserIdAndRecipientSubjectAndRecipientRoleAndReadAtIsNull(
            UUID tenantId,
            UUID recipientUserId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole
    );

    Optional<WorkflowNotificationEntity> findByNotificationIdAndTenantIdAndRecipientSubjectAndRecipientRole(
            UUID notificationId,
            UUID tenantId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole
    );

    Optional<WorkflowNotificationEntity> findByNotificationIdAndTenantIdAndRecipientUserIdAndRecipientSubjectAndRecipientRole(
            UUID notificationId,
            UUID tenantId,
            UUID recipientUserId,
            String recipientSubject,
            DomainEnums.NotificationRecipientRole recipientRole
    );

    Optional<WorkflowNotificationEntity> findByTenantIdAndIdempotencyKey(UUID tenantId, String idempotencyKey);

    /**
     * Creator-scoped SECURITY DEFINER lookup (V30) so cross-role idempotency checks work
     * without relaxing recipient-only wn_select RLS.
     */
    @Query(value = "SELECT public.internal_find_notification_id_by_idem(:idempotencyKey)", nativeQuery = true)
    Optional<UUID> findNotificationIdByActorAndIdempotencyKey(@Param("idempotencyKey") String idempotencyKey);

    /**
     * Race-free atomic idempotent insert (V30): never throws unique-violation or aborts the
     * enclosing PostgreSQL transaction on duplicate (tenant_id, idempotency_key).
     */
    @Modifying
    @Query(value = """
            INSERT INTO public.workflow_notifications (
                notification_id, tenant_id, recipient_user_id, recipient_subject,
                recipient_role, notification_type, session_id, report_id,
                title, message, created_by_subject, created_at, idempotency_key
            ) VALUES (
                :notificationId, :tenantId, :recipientUserId, :recipientSubject,
                :recipientRole, :notificationType, :sessionId, :reportId,
                :title, :message, :createdBySubject, :createdAt, :idempotencyKey
            )
            ON CONFLICT (tenant_id, idempotency_key) WHERE idempotency_key IS NOT NULL
            DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("notificationId") UUID notificationId,
            @Param("tenantId") UUID tenantId,
            @Param("recipientUserId") UUID recipientUserId,
            @Param("recipientSubject") String recipientSubject,
            @Param("recipientRole") String recipientRole,
            @Param("notificationType") String notificationType,
            @Param("sessionId") UUID sessionId,
            @Param("reportId") UUID reportId,
            @Param("title") String title,
            @Param("message") String message,
            @Param("createdBySubject") String createdBySubject,
            @Param("createdAt") Instant createdAt,
            @Param("idempotencyKey") String idempotencyKey
    );
}
