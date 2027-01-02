package com.somnisense.advanced.web;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.TenantEntity;
import com.somnisense.advanced.domain.UserEntity;
import com.somnisense.advanced.service.IdentityLifecycleService;
import com.somnisense.advanced.service.IdentityProvisioningService;
import com.somnisense.advanced.service.SessionService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class GovernanceAdminController {

    private final IdentityLifecycleService identityLifecycleService;
    private final SessionService sessionService;
    private final IdentityProvisioningService identityProvisioningService;

    @org.springframework.beans.factory.annotation.Autowired
    public GovernanceAdminController(
            IdentityLifecycleService identityLifecycleService,
            SessionService sessionService,
            IdentityProvisioningService identityProvisioningService
    ) {
        this.identityLifecycleService = identityLifecycleService;
        this.sessionService = sessionService;
        this.identityProvisioningService = identityProvisioningService;
    }

    public GovernanceAdminController(
            IdentityLifecycleService identityLifecycleService,
            SessionService sessionService
    ) {
        this(identityLifecycleService, sessionService, null);
    }

    @GetMapping("/auth/me")
    @PreAuthorize("isAuthenticated()")
    public ApiDtos.UserAccountDetailResponse getCurrentAccount(Authentication auth) {
        return identityLifecycleService.getCurrentUserDetailDto(auth);
    }

    @GetMapping("/admin/users")
    @PreAuthorize("hasRole('system_admin')")
    public List<ApiDtos.UserAccountResponse> listUsers(Authentication auth) {
        return identityLifecycleService.listUsers(auth).stream()
                .map(GovernanceAdminController::toUserResponse)
                .toList();
    }

    @PostMapping("/admin/users")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<ApiDtos.UserAccountDetailResponse> provisionUser(
            @Valid @RequestBody ApiDtos.ProvisionUserRequest request,
            Authentication auth
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                identityLifecycleService.provisionUserDto(
                        request.oidcIssuer(),
                        request.oidcSubject(),
                        request.displayName(),
                        auth
                )
        );
    }

    @PostMapping("/admin/users/invite")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<M1Dtos.InviteUserResponse> inviteUser(
            @Valid @RequestBody M1Dtos.InviteUserRequest request,
            Authentication auth
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(identityProvisioningService.inviteUser(request, auth));
    }

    @PostMapping("/admin/users/{userId}/password-reset")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<Void> triggerPasswordReset(
            @PathVariable UUID userId,
            Authentication auth
    ) {
        identityProvisioningService.triggerPasswordReset(userId, auth);
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/admin/users/{userId}/verify-email")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<Void> triggerEmailVerification(
            @PathVariable UUID userId,
            Authentication auth
    ) {
        identityProvisioningService.triggerEmailVerification(userId, auth);
        return ResponseEntity.accepted().build();
    }

    @GetMapping("/admin/assignments")
    @PreAuthorize("hasRole('system_admin')")
    public List<ApiDtos.AdminReviewerAssignmentResponse> listTenantAssignments(
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return sessionService.listReviewerAssignmentsForAdmin(auth);
    }

    @GetMapping("/admin/users/{userId}")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.UserAccountDetailResponse getUser(@PathVariable UUID userId, Authentication auth) {
        return identityLifecycleService.getUserDetailDto(userId, auth);
    }

    @PatchMapping("/admin/users/{userId}/status")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.UserAccountResponse updateAccountStatus(
            @PathVariable UUID userId,
            @Valid @RequestBody ApiDtos.AccountStatusUpdateRequest request,
            Authentication auth
    ) {
        return toUserResponse(identityLifecycleService.updateAccountStatus(userId, request.accountStatus(), auth));
    }

    @PostMapping("/admin/users/{userId}/sessions/revoke")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<java.util.Map<String, Object>> revokeUserSessions(
            @PathVariable UUID userId,
            Authentication auth
    ) {
        int revoked = identityLifecycleService.revokeUserSessionsForAdmin(userId, auth);
        return ResponseEntity.ok(java.util.Map.of("userId", userId, "revokedSessions", revoked));
    }

    @GetMapping("/admin/users/{userId}/memberships")
    @PreAuthorize("hasRole('system_admin')")
    public List<ApiDtos.TenantMembershipResponse> listUserMemberships(@PathVariable UUID userId, Authentication auth) {
        return identityLifecycleService.getUserMembershipsForAdminDto(userId, auth);
    }

    @GetMapping("/admin/tenants")
    @PreAuthorize("hasRole('system_admin')")
    public List<ApiDtos.TenantResponse> listTenants(Authentication auth) {
        return identityLifecycleService.listTenants(auth).stream()
                .map(GovernanceAdminController::toTenantResponse)
                .toList();
    }

    @PostMapping("/admin/tenants")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<ApiDtos.TenantResponse> createTenant(
            @Valid @RequestBody ApiDtos.CreateTenantRequest request,
            Authentication auth
    ) {
        TenantEntity created = identityLifecycleService.createTenant(request.tenantSlug(), request.displayName(), auth);
        return ResponseEntity.status(HttpStatus.CREATED).body(toTenantResponse(created));
    }

    @PatchMapping("/admin/tenants/{tenantId}/status")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.TenantResponse updateTenantStatus(
            @PathVariable UUID tenantId,
            @Valid @RequestBody ApiDtos.TenantStatusUpdateRequest request,
            Authentication auth
    ) {
        return toTenantResponse(identityLifecycleService.updateTenantStatus(tenantId, request.tenantStatus(), auth));
    }

    @PutMapping("/admin/tenants/{tenantId}/memberships")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.TenantMembershipResponse grantTenantMembership(
            @PathVariable UUID tenantId,
            @Valid @RequestBody ApiDtos.GrantTenantMembershipRequest request,
            Authentication auth
    ) {
        return identityLifecycleService.grantTenantMembershipDto(
                tenantId, request.userId(), request.tenantRole(), auth);
    }

    @PatchMapping("/admin/tenants/{tenantId}/memberships/{userId}/{tenantRole}/status")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.TenantMembershipResponse updateTenantMembershipStatus(
            @PathVariable UUID tenantId,
            @PathVariable UUID userId,
            @PathVariable DomainEnums.TenantRole tenantRole,
            @Valid @RequestBody ApiDtos.MembershipStatusUpdateRequest request,
            Authentication auth
    ) {
        return identityLifecycleService.updateTenantMembershipStatusDto(
                tenantId, userId, tenantRole, request.membershipStatus(), auth);
    }

    @DeleteMapping("/admin/tenants/{tenantId}/memberships/{userId}/{tenantRole}")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<Void> revokeTenantMembership(
            @PathVariable UUID tenantId,
            @PathVariable UUID userId,
            @PathVariable DomainEnums.TenantRole tenantRole,
            Authentication auth
    ) {
        identityLifecycleService.revokeTenantMembership(tenantId, userId, tenantRole, auth);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/admin/users/{userId}/platform-roles/{roleName}")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.UserAccountDetailResponse grantPlatformRole(
            @PathVariable UUID userId,
            @PathVariable DomainEnums.PlatformRoleName roleName,
            Authentication auth
    ) {
        return identityLifecycleService.grantPlatformRoleDto(userId, roleName, auth);
    }

    @DeleteMapping("/admin/users/{userId}/platform-roles/{roleName}")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.UserAccountDetailResponse revokePlatformRole(
            @PathVariable UUID userId,
            @PathVariable DomainEnums.PlatformRoleName roleName,
            Authentication auth
    ) {
        return identityLifecycleService.revokePlatformRoleDto(userId, roleName, auth);
    }

    @GetMapping("/admin/patient-links")
    @PreAuthorize("hasRole('system_admin')")
    public List<ApiDtos.AdminPatientUserLinkDetailResponse> listAllPatientLinks(
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return identityLifecycleService.listAllPatientLinksForAdmin(auth);
    }

    @GetMapping("/admin/patients/{patientId}/user-links")
    @PreAuthorize("hasRole('system_admin')")
    public List<ApiDtos.AdminPatientUserLinkDetailResponse> listPatientLinks(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return identityLifecycleService.listPatientLinksForAdmin(patientId, auth);
    }

    @PutMapping("/admin/patients/{patientId}/user-links/{userId}")
    @PreAuthorize("hasRole('system_admin')")
    public ApiDtos.PatientUserLinkResponse linkPatientUser(
            @PathVariable UUID patientId,
            @PathVariable UUID userId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        throw new ApiExceptions.ApiProblemException(
                HttpStatus.GONE,
                "VERIFICATION_REQUIRED",
                "Unverified patient-user linking is disabled. Use POST /api/v1/admin/patients/{patientId}/user-links/{userId}/verify with institutional verification metadata."
        );
    }

    @PostMapping("/admin/patients/{patientId}/user-links/{userId}/verify")
    @PreAuthorize("hasRole('system_admin')")
    public M1Dtos.VerifiedPatientLinkResponse linkVerifiedPatientUser(
            @PathVariable UUID patientId,
            @PathVariable UUID userId,
            @Valid @RequestBody M1Dtos.VerifiedPatientLinkRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return identityProvisioningService.linkVerifiedPatientPortalUser(patientId, userId, request, auth);
    }

    @DeleteMapping("/admin/patients/{patientId}/user-links/{userId}")
    @PreAuthorize("hasRole('system_admin')")
    public ResponseEntity<Void> revokePatientUserLink(
            @PathVariable UUID patientId,
            @PathVariable UUID userId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        identityLifecycleService.revokePatientPortalUser(patientId, userId, auth);
        return ResponseEntity.noContent().build();
    }

    private static ApiDtos.UserAccountResponse toUserResponse(UserEntity u) {
        return new ApiDtos.UserAccountResponse(
                u.getUserId(),
                u.getOidcIssuer(),
                u.getOidcSubject(),
                u.getDisplayName(),
                u.getAccountStatus(),
                u.getActivatedAt(),
                u.getSuspendedAt(),
                u.getCreatedAt()
        );
    }

    private static ApiDtos.TenantResponse toTenantResponse(TenantEntity t) {
        return new ApiDtos.TenantResponse(
                t.getTenantId(),
                t.getTenantSlug(),
                t.getDisplayName(),
                t.getTenantStatus(),
                t.getCreatedAt()
        );
    }
}
