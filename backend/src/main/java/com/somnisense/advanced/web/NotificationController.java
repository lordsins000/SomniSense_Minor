package com.somnisense.advanced.web;

import com.somnisense.advanced.service.WorkflowNotificationService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Tenant-scoped, recipient-isolated in-app workflow notification endpoints.
 * System administrators have zero access.
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final WorkflowNotificationService notificationService;

    public NotificationController(WorkflowNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','patient')")
    public List<P4Dtos.WorkflowNotificationResponse> listMyNotifications(Authentication authentication) {
        return notificationService.listMyNotifications(authentication);
    }

    @GetMapping("/unread-count")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','patient')")
    public P4Dtos.NotificationUnreadCountResponse getUnreadCount(Authentication authentication) {
        return notificationService.getMyUnreadCount(authentication);
    }

    @PostMapping("/{notificationId}/read")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','patient')")
    public P4Dtos.WorkflowNotificationResponse markRead(
            @PathVariable UUID notificationId,
            Authentication authentication
    ) {
        return notificationService.markRead(notificationId, authentication);
    }

    @GetMapping("/{notificationId}/deliveries")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','patient')")
    public List<WorkflowNotificationService.DeliveryAttemptResponse> listDeliveries(
            @PathVariable UUID notificationId,
            Authentication authentication
    ) {
        return notificationService.listDeliveryAttempts(notificationId, authentication);
    }
}
