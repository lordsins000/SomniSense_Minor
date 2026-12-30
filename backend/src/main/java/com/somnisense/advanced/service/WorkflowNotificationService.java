package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.WorkflowNotificationEntity;
import com.somnisense.advanced.repository.WorkflowNotificationRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P4Dtos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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

    private final WorkflowNotificationRepository notificationRepository;
    private final AuditService auditService;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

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
        if (recipientSubject == null || recipientSubject.isBlank()) {
            return;
        }
        WorkflowNotificationEntity entity = new WorkflowNotificationEntity(
                tenantId,
                recipientUserId,
                recipientSubject.trim(),
                recipientRole,
                notificationType,
                sessionId,
                reportId,
                truncate(title, 160),
                truncate(message, 1000),
                createdBySubject != null && !createdBySubject.isBlank() ? createdBySubject : "system"
        );
        notificationRepository.save(entity);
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
