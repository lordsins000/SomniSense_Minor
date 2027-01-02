package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.NotificationDeliveryAttemptEntity;
import com.somnisense.advanced.domain.WorkflowNotificationEntity;
import com.somnisense.advanced.repository.NotificationDeliveryAttemptRepository;
import com.somnisense.advanced.repository.NotificationOutboxRepository;
import com.somnisense.advanced.repository.WorkflowNotificationRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P4Dtos;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tenant-scoped, recipient- and role-isolated in-app workflow notification service.
 * Patients may only ever receive and read {@code REPORT_RELEASED} notifications.
 * System administrators have zero notification access to clinical workflow events.
 */
@Service
public class WorkflowNotificationService {

    public record DeliveryAttemptResponse(
            UUID attemptId,
            UUID notificationId,
            String channel,
            String deliveryStatus,
            String provider,
            String providerMessageRef,
            String errorCode,
            Instant attemptedAt
    ) {
    }

    private final WorkflowNotificationRepository notificationRepository;
    private final AuditService auditService;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;
    private volatile NotificationDeliveryAttemptRepository deliveryAttemptRepository;
    private volatile NotificationOutboxRepository outboxRepository;
    private volatile OperationalMetrics operationalMetrics;
    private volatile EmailDeliveryPort emailDeliveryPort;

    public WorkflowNotificationService(
            WorkflowNotificationRepository notificationRepository,
            AuditService auditService,
            PlatformTransactionManager txManager
    ) {
        this.notificationRepository = notificationRepository;
        this.auditService = auditService;
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(txManager);
    }

    @Autowired(required = false)
    public void setDeliveryAttemptRepository(NotificationDeliveryAttemptRepository deliveryAttemptRepository) {
        this.deliveryAttemptRepository = deliveryAttemptRepository;
    }

    @Autowired(required = false)
    public void setEmailDeliveryPort(EmailDeliveryPort emailDeliveryPort) {
        this.emailDeliveryPort = emailDeliveryPort;
    }

    @Autowired(required = false)
    public void setOutboxRepository(NotificationOutboxRepository outboxRepository) {
        this.outboxRepository = outboxRepository;
    }

    @Autowired(required = false)
    public void setOperationalMetrics(OperationalMetrics operationalMetrics) {
        this.operationalMetrics = operationalMetrics;
    }

    /**
     * Participates in caller's active write transaction so workflow transition + notification are atomic.
     */
    public void emit(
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
        emitIdempotent(
                tenantId, recipientUserId, recipientSubject, recipientRole,
                notificationType, sessionId, reportId, title, message,
                createdBySubject, null, null
        );
    }

    /**
     * Idempotent notification emit with append-only IN_APP and optional generic non-PHI EMAIL
     * delivery tracking (V30). Never sends clinical content in email bodies and never fails the
     * clinical workflow transaction when email delivery is unconfigured or transiently unavailable.
     */
    public WorkflowNotificationEntity emitIdempotent(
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
            String idempotencyKey,
            String optionalGenericEmailRecipient
    ) {
        if (recipientSubject == null || recipientSubject.isBlank()) {
            return null;
        }
        String cleanKey = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : truncate(idempotencyKey.trim(), 140);
        String cleanTitle = truncate(title, 160);
        String cleanMessage = truncate(message, 1000);
        String cleanActor = createdBySubject != null && !createdBySubject.isBlank() ? createdBySubject : "system";
        String cleanRecipient = recipientSubject.trim();

        WorkflowNotificationEntity entity = new WorkflowNotificationEntity(
                tenantId,
                recipientUserId,
                cleanRecipient,
                recipientRole,
                notificationType,
                sessionId,
                reportId,
                cleanTitle,
                cleanMessage,
                cleanActor,
                cleanKey
        );

        UUID notificationId;
        WorkflowNotificationEntity saved;
        if (cleanKey != null) {
            Optional<UUID> existingId = notificationRepository.findNotificationIdByActorAndIdempotencyKey(cleanKey);
            if (existingId.isPresent()) {
                return null;
            }
            notificationId = UUID.randomUUID();
            int inserted = notificationRepository.insertIfAbsent(
                    notificationId,
                    tenantId,
                    recipientUserId,
                    cleanRecipient,
                    recipientRole.name(),
                    notificationType.name(),
                    sessionId,
                    reportId,
                    cleanTitle,
                    cleanMessage,
                    cleanActor,
                    entity.getCreatedAt(),
                    cleanKey
            );
            if (inserted == 0) {
                return null;
            }
            entity.assignGeneratedNotificationIdOnce(notificationId);
            saved = entity;
        } else {
            saved = notificationRepository.saveAndFlush(entity);
            notificationId = saved.getNotificationId();
        }

        if (deliveryAttemptRepository != null && notificationId != null) {
            String inAppKey = cleanKey != null ? cleanKey + ":in_app" : null;
            recordDeliveryAttemptSafe(
                    notificationId, tenantId, "IN_APP", "SENT", "in_app",
                    notificationId.toString(), null, inAppKey
            );
        }
        if (notificationId != null && optionalGenericEmailRecipient != null && !optionalGenericEmailRecipient.isBlank()) {
            String cleanEmail = optionalGenericEmailRecipient.trim();
            if (cleanEmail.length() <= 320) {
                String emailKey = cleanKey != null ? cleanKey + ":email" : null;
                if (outboxRepository != null) {
                    int enq = outboxRepository.enqueueIfAbsent(
                            UUID.randomUUID(),
                            tenantId,
                            notificationId,
                            "EMAIL",
                            "GENERIC_WORKFLOW_UPDATE",
                            recipientUserId,
                            cleanEmail,
                            emailKey,
                            5,
                            Instant.now()
                    );
                    if (enq > 0 && operationalMetrics != null) {
                        operationalMetrics.outboxOutcome("enqueued");
                    }
                } else if (deliveryAttemptRepository != null) {
                    recordGenericEmailAttempt(notificationId, tenantId, cleanEmail, emailKey);
                }
            }
        }
        return saved;
    }

    private void recordDeliveryAttemptSafe(
            UUID notificationId,
            UUID tenantId,
            String channel,
            String status,
            String provider,
            String providerRef,
            String errorCode,
            String idempotencyKey
    ) {
        String safeProvider = provider != null ? truncate(provider, 64) : null;
        String safeRef = providerRef != null ? truncate(providerRef, 255) : null;
        String safeErr = errorCode != null ? truncate(errorCode, 80) : null;
        String safeKey = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : truncate(idempotencyKey.trim(), 160);
        NotificationDeliveryAttemptEntity attempt = new NotificationDeliveryAttemptEntity(
                notificationId, tenantId, channel, status, safeProvider, safeRef, safeErr, safeKey
        );
        if (safeKey != null) {
            deliveryAttemptRepository.insertAttemptIfAbsent(
                    attempt.getAttemptId(), notificationId, tenantId, channel, status,
                    safeProvider, safeRef, safeErr, safeKey, attempt.getAttemptedAt()
            );
        } else {
            deliveryAttemptRepository.save(attempt);
        }
    }

    private void recordGenericEmailAttempt(
            UUID notificationId,
            UUID tenantId,
            String recipientEmail,
            String emailIdemKey
    ) {
        EmailDeliveryPort port = this.emailDeliveryPort;
        if (port == null || !port.isConfigured()) {
            try {
                recordDeliveryAttemptSafe(
                        notificationId, tenantId, "EMAIL", "SKIPPED_UNCONFIGURED",
                        "disabled", null, "EMAIL_PROVIDER_NOT_CONFIGURED", emailIdemKey
                );
            } catch (RuntimeException ignored) {
                // Never fail the enclosing clinical workflow transaction on email tracking errors.
            }
            return;
        }
        try {
            // Strictly generic, non-PHI notification body (never include findings, names, or report text).
            EmailDeliveryPort.DeliveryResult result = port.send(new EmailDeliveryPort.EmailMessage(
                    recipientEmail,
                    "SomniSense workflow notification",
                    "You have a new update in your SomniSense workspace. Sign in to view details.",
                    emailIdemKey
            ));
            recordDeliveryAttemptSafe(
                    notificationId,
                    tenantId,
                    "EMAIL",
                    result.delivered() ? "SENT" : "FAILED",
                    result.provider(),
                    result.messageReference(),
                    result.delivered() ? null : "EMAIL_DELIVERY_REJECTED",
                    emailIdemKey
            );
        } catch (RuntimeException ex) {
            try {
                recordDeliveryAttemptSafe(
                        notificationId, tenantId, "EMAIL", "FAILED",
                        "configured", null, "EMAIL_DELIVERY_EXCEPTION", emailIdemKey
                );
            } catch (RuntimeException ignored) {
                // Never fail the enclosing clinical workflow transaction on email tracking errors.
            }
        }
    }

    public List<DeliveryAttemptResponse> listDeliveryAttempts(UUID notificationId, Authentication auth) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        List<DomainEnums.NotificationRecipientRole> roles = resolveEligibleRecipientRoles(auth);
        String subject = requireSubject(auth);
        UUID userId = requirePatientUserIdIfNeeded(roles);
        List<DeliveryAttemptResponse> attempts = readTx.execute(status -> {
            Optional<WorkflowNotificationEntity> found = Optional.empty();
            for (DomainEnums.NotificationRecipientRole role : roles) {
                found = role == DomainEnums.NotificationRecipientRole.patient
                        ? notificationRepository
                        .findByNotificationIdAndTenantIdAndRecipientUserIdAndRecipientSubjectAndRecipientRole(
                                notificationId, tenantId, userId, subject, role)
                        : notificationRepository
                        .findByNotificationIdAndTenantIdAndRecipientSubjectAndRecipientRole(
                                notificationId, tenantId, subject, role);
                if (found.isPresent()) {
                    break;
                }
            }
            if (found.isEmpty()) {
                return null;
            }
            if (deliveryAttemptRepository == null) {
                return List.of();
            }
            return deliveryAttemptRepository
                    .findAllByTenantIdAndNotificationIdOrderByAttemptedAtDesc(tenantId, notificationId)
                    .stream()
                    .map(a -> new DeliveryAttemptResponse(
                            a.getAttemptId(), a.getNotificationId(), a.getChannel(),
                            a.getDeliveryStatus(), a.getProvider(), a.getProviderMessageRef(),
                            a.getErrorCode(), a.getAttemptedAt()
                    ))
                    .toList();
        });
        if (attempts == null) {
            auditService.recordIndependent(auth, "WORKFLOW_NOTIFICATION_DELIVERIES_READ", "notification:" + notificationId, DomainEnums.AuditOutcome.DENY);
            throw new ApiExceptions.ResourceNotFoundException("NOTIFICATION_NOT_FOUND", "Notification not found.");
        }
        auditService.recordIndependent(auth, "WORKFLOW_NOTIFICATION_DELIVERIES_READ", "notification:" + notificationId, DomainEnums.AuditOutcome.ALLOW);
        return attempts;
    }

    public List<P4Dtos.WorkflowNotificationResponse> listMyNotifications(Authentication auth) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        List<DomainEnums.NotificationRecipientRole> roles = resolveEligibleRecipientRoles(auth);
        String subject = requireSubject(auth);
        UUID userId = requirePatientUserIdIfNeeded(roles);
        return readTx.execute(status -> {
            Map<UUID, WorkflowNotificationEntity> combined = new LinkedHashMap<>();
            for (DomainEnums.NotificationRecipientRole role : roles) {
                List<WorkflowNotificationEntity> items = role == DomainEnums.NotificationRecipientRole.patient
                        ? notificationRepository
                        .findTop100ByTenantIdAndRecipientUserIdAndRecipientSubjectAndRecipientRoleOrderByCreatedAtDesc(
                                tenantId, userId, subject, role)
                        : notificationRepository
                        .findTop100ByTenantIdAndRecipientSubjectAndRecipientRoleOrderByCreatedAtDesc(
                                tenantId, subject, role);
                for (WorkflowNotificationEntity item : items) {
                    combined.put(item.getNotificationId(), item);
                }
            }
            return combined.values().stream()
                    .sorted(Comparator.comparing(
                            WorkflowNotificationEntity::getCreatedAt,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .limit(100)
                    .map(WorkflowNotificationService::toResponse)
                    .toList();
        });
    }

    public P4Dtos.NotificationUnreadCountResponse getMyUnreadCount(Authentication auth) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        List<DomainEnums.NotificationRecipientRole> roles = resolveEligibleRecipientRoles(auth);
        String subject = requireSubject(auth);
        UUID userId = requirePatientUserIdIfNeeded(roles);
        Long count = readTx.execute(status -> {
            long total = 0L;
            for (DomainEnums.NotificationRecipientRole role : roles) {
                total += role == DomainEnums.NotificationRecipientRole.patient
                        ? notificationRepository
                        .countByTenantIdAndRecipientUserIdAndRecipientSubjectAndRecipientRoleAndReadAtIsNull(
                                tenantId, userId, subject, role)
                        : notificationRepository
                        .countByTenantIdAndRecipientSubjectAndRecipientRoleAndReadAtIsNull(
                                tenantId, subject, role);
            }
            return total;
        });
        return new P4Dtos.NotificationUnreadCountResponse(count != null ? count : 0L);
    }

    public P4Dtos.WorkflowNotificationResponse markRead(UUID notificationId, Authentication auth) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        List<DomainEnums.NotificationRecipientRole> roles = resolveEligibleRecipientRoles(auth);
        String subject = requireSubject(auth);
        UUID userId = requirePatientUserIdIfNeeded(roles);
        return writeTx.execute(status -> {
            Optional<WorkflowNotificationEntity> found = Optional.empty();
            for (DomainEnums.NotificationRecipientRole role : roles) {
                found = role == DomainEnums.NotificationRecipientRole.patient
                        ? notificationRepository
                        .findByNotificationIdAndTenantIdAndRecipientUserIdAndRecipientSubjectAndRecipientRole(
                                notificationId, tenantId, userId, subject, role)
                        : notificationRepository
                        .findByNotificationIdAndTenantIdAndRecipientSubjectAndRecipientRole(
                                notificationId, tenantId, subject, role);
                if (found.isPresent()) {
                    break;
                }
            }
            WorkflowNotificationEntity entity = found.orElseThrow(() ->
                    new ApiExceptions.ResourceNotFoundException("NOTIFICATION_NOT_FOUND", "Notification not found."));
            entity.markRead();
            WorkflowNotificationEntity saved = notificationRepository.saveAndFlush(entity);
            auditService.record(auth, "WORKFLOW_NOTIFICATION_READ", "notification:" + notificationId, DomainEnums.AuditOutcome.ALLOW);
            return toResponse(saved);
        });
    }

    private static UUID currentUserIdOrNull() {
        DbExecutionContext ctx = DbContextHolder.get();
        if (ctx == null || ctx.userId() == null || ctx.userId().isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(ctx.userId().trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static UUID requirePatientUserIdIfNeeded(List<DomainEnums.NotificationRecipientRole> roles) {
        UUID userId = currentUserIdOrNull();
        if (roles.contains(DomainEnums.NotificationRecipientRole.patient) && userId == null) {
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "PATIENT_USER_ID_REQUIRED",
                    "Authenticated patient user identifier is required for notification access."
            );
        }
        return userId;
    }

    static List<DomainEnums.NotificationRecipientRole> resolveEligibleRecipientRoles(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) {
            throw new ApiExceptions.ApiProblemException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required.");
        }
        List<DomainEnums.NotificationRecipientRole> roles = new ArrayList<>(3);
        if (hasAuthority(auth, "ROLE_clinician_reviewer")) {
            roles.add(DomainEnums.NotificationRecipientRole.clinician_reviewer);
        }
        if (hasAuthority(auth, "ROLE_researcher_analyst")) {
            roles.add(DomainEnums.NotificationRecipientRole.researcher_analyst);
        }
        if (hasAuthority(auth, "ROLE_patient")) {
            roles.add(DomainEnums.NotificationRecipientRole.patient);
        }
        if (roles.isEmpty()) {
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "NOTIFICATIONS_FORBIDDEN",
                    "Current role does not have access to clinical workflow notifications."
            );
        }
        return List.copyOf(roles);
    }

    static DomainEnums.NotificationRecipientRole resolveRecipientRole(Authentication auth) {
        return resolveEligibleRecipientRoles(auth).get(0);
    }

    private static boolean hasAuthority(Authentication auth, String expected) {
        return auth.getAuthorities().stream().anyMatch(ga -> expected.equals(ga.getAuthority()));
    }

    private static String requireSubject(Authentication auth) {
        DbExecutionContext ctx = DbContextHolder.get();
        if (ctx != null && ctx.actorSubject() != null && !ctx.actorSubject().isBlank()) {
            return ctx.actorSubject();
        }
        if (auth != null && auth.getName() != null && !auth.getName().isBlank()) {
            return auth.getName().trim();
        }
        throw new ApiExceptions.ApiProblemException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Actor subject missing.");
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    private static P4Dtos.WorkflowNotificationResponse toResponse(WorkflowNotificationEntity e) {
        return new P4Dtos.WorkflowNotificationResponse(
                e.getNotificationId(),
                e.getRecipientRole(),
                e.getNotificationType(),
                e.getSessionId(),
                e.getReportId(),
                e.getTitle(),
                e.getMessage(),
                e.getCreatedBySubject(),
                e.getCreatedAt(),
                e.getReadAt()
        );
    }
}
