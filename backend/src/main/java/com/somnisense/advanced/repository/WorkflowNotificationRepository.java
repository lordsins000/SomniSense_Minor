package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.WorkflowNotificationEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
