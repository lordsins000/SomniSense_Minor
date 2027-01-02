package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientUserLinkEntity;
import com.somnisense.advanced.domain.TenantEntity;
import com.somnisense.advanced.domain.TenantMembershipEntity;
import com.somnisense.advanced.domain.UserEntity;
import com.somnisense.advanced.repository.TenantMembershipRepository;
import com.somnisense.advanced.repository.TenantRepository;
import com.somnisense.advanced.repository.UserRepository;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.M1Dtos;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * M1 orchestration service for IdP-backed staff/patient account invitations,
 * IdP-delegated password reset / email verification, and auditable institutional
 * patient identity-verification & portal linking.
 *
 * Keeps external IdP HTTP calls strictly outside database transactions, compensates
 * on DB failure by disabling the newly created IdP account, defers system_admin grants
 * until account activation, and never accepts, generates, or stores passwords.
 */
@Service
public class IdentityProvisioningService {

    private static final Logger log = LoggerFactory.getLogger(IdentityProvisioningService.class);

    private final IdentityProviderAdminPort idpAdminPort;
    private final IdentityLifecycleService identityLifecycleService;
    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TenantMembershipRepository membershipRepository;
    private final AuditService auditService;
    private final String configuredIssuerUri;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;
    private volatile OperationalMetrics operationalMetrics;

    @Autowired(required = false)
    public void setOperationalMetrics(OperationalMetrics operationalMetrics) {
        this.operationalMetrics = operationalMetrics;
    }

    public IdentityProvisioningService(
            IdentityProviderAdminPort idpAdminPort,
            IdentityLifecycleService identityLifecycleService,
            UserRepository userRepository,
            TenantRepository tenantRepository,
            TenantMembershipRepository membershipRepository,
            AuditService auditService
    ) {
        this(idpAdminPort, identityLifecycleService, userRepository, tenantRepository,
                membershipRepository, auditService, "", null);
    }

    @Autowired
    public IdentityProvisioningService(
            IdentityProviderAdminPort idpAdminPort,
            IdentityLifecycleService identityLifecycleService,
            UserRepository userRepository,
            TenantRepository tenantRepository,
            TenantMembershipRepository membershipRepository,
            AuditService auditService,
            @Value("${somnisense.security.oidc.issuer-uri:}") String configuredIssuerUri,
            PlatformTransactionManager transactionManager
    ) {
        this.idpAdminPort = idpAdminPort;
        this.identityLifecycleService = identityLifecycleService;
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.membershipRepository = membershipRepository;
        this.auditService = auditService;
        this.configuredIssuerUri = configuredIssuerUri == null ? "" : configuredIssuerUri.trim();
        if (transactionManager != null) {
            TransactionTemplate r = new TransactionTemplate(transactionManager);
            r.setReadOnly(true);
            this.readTx = r;
            this.writeTx = new TransactionTemplate(transactionManager);
        } else {
            this.readTx = null;
            this.writeTx = null;
        }
    }

    public M1Dtos.InviteUserResponse inviteUser(M1Dtos.InviteUserRequest req, Authentication actorAuth) {
        if (req.grantSystemAdmin()) {
            throw new ApiExceptions.InvalidRequestException(
                    "SYSTEM_ADMIN_DEFERRED_UNTIL_ACTIVATION",
                    "Platform system_admin privileges cannot be pre-granted to PENDING_ACTIVATION invitations. Activate the verified account first, then grant system_admin explicitly."
            );
        }
        if (req.tenantRole() == null || req.tenantId() == null) {
            throw new ApiExceptions.InvalidRequestException(
                    "TENANT_ROLE_REQUIRED",
                    "Both tenantId and tenantRole are required to invite a user."
            );
        }

        // Phase 1: short read-only validation tx (no HTTP inside tx)
        inReadTx(() -> {
            identityLifecycleService.requireActiveAdminActor(actorAuth);
            TenantEntity tenant = tenantRepository.findById(req.tenantId())
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("TENANT_NOT_FOUND", "Target tenant not found."));
            if (tenant.getTenantStatus() != DomainEnums.TenantStatus.ACTIVE) {
                throw new ApiExceptions.ConflictException("TENANT_SUSPENDED", "Target tenant is suspended.");
            }
            return null;
        });

        // Phase 2: external IdP HTTP call strictly outside database transaction
        IdentityProviderAdminPort.IdpUserResult idpUser;
        try {
            idpUser = idpAdminPort.inviteUser(
                    new IdentityProviderAdminPort.InviteUserCommand(
                            req.email(),
                            req.firstName(),
                            req.lastName(),
                            req.tenantRole().name(),
                            req.sendInvitationEmail(),
                            List.of("VERIFY_EMAIL", "UPDATE_PASSWORD")
                    )
            );
        } catch (RuntimeException ex) {
            recordFailureAuditSafe(actorAuth, "ADMIN_USER_INVITE", "tenant:" + req.tenantId(), "invite");
            throw ex;
        }

        // Phase 3: short write tx; compensate by disabling IdP account if DB persistence fails
        try {
            return inWriteTx(() -> {
                identityLifecycleService.requireActiveAdminActor(actorAuth);
                TenantEntity tenant = tenantRepository.findById(req.tenantId())
                        .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("TENANT_NOT_FOUND", "Target tenant not found."));
                if (tenant.getTenantStatus() != DomainEnums.TenantStatus.ACTIVE) {
                    throw new ApiExceptions.ConflictException("TENANT_SUSPENDED", "Target tenant is suspended.");
                }

                String displayName = (req.firstName().trim() + " " + req.lastName().trim()).trim();
                UserEntity user = new UserEntity(
                        idpUser.issuer(),
                        idpUser.subject(),
                        displayName,
                        DomainEnums.AccountStatus.PENDING_ACTIVATION
                );
                user.updateEmailFromIdp(idpUser.email(), idpUser.emailVerified());
                user.markIdpProvisioningStatus(idpUser.invitationEmailTriggered()
                        ? DomainEnums.IdpProvisioningStatus.INVITED
                        : DomainEnums.IdpProvisioningStatus.PENDING_VERIFICATION);
                UserEntity saved = userRepository.saveAndFlush(user);

                membershipRepository.saveAndFlush(new TenantMembershipEntity(tenant, saved, req.tenantRole()));
                auditService.record(actorAuth, "ADMIN_USER_INVITE", "user:" + saved.getUserId(), DomainEnums.AuditOutcome.ALLOW);
                return new M1Dtos.InviteUserResponse(
                        saved.getUserId(),
                        saved.getOidcIssuer(),
                        saved.getOidcSubject(),
                        saved.getEmail(),
                        saved.isEmailVerified(),
                        idpUser.invitationEmailTriggered(),
                        saved.getAccountStatus(),
                        saved.getIdpProvisioningStatus()
                );
            });
        } catch (RuntimeException ex) {
            try {
                idpAdminPort.setUserEnabled(idpUser.subject(), false);
            } catch (RuntimeException compEx) {
                log.warn("Failed to compensate IdP account disable after DB error: {}", compEx.getClass().getSimpleName());
            }
            throw ex;
        }
    }

    public void triggerPasswordReset(UUID userId, Authentication actorAuth) {
        UserEntity user = inReadTx(() -> {
            identityLifecycleService.requireActiveAdminActor(actorAuth);
            UserEntity found = userRepository.findById(userId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("USER_NOT_FOUND", "User account not found."));
            requireManagedIssuerAndNotSuspended(found);
            return found;
        });

        try {
            idpAdminPort.triggerPasswordResetEmail(user.getOidcSubject());
        } catch (RuntimeException ex) {
            recordFailureAuditSafe(actorAuth, "ADMIN_USER_PASSWORD_RESET", "user:" + userId, "password_reset");
            throw ex;
        }
        auditService.recordIndependent(actorAuth, "ADMIN_USER_PASSWORD_RESET", "user:" + userId, DomainEnums.AuditOutcome.ALLOW);
    }

    public void triggerEmailVerification(UUID userId, Authentication actorAuth) {
        UserEntity user = inReadTx(() -> {
            identityLifecycleService.requireActiveAdminActor(actorAuth);
            UserEntity found = userRepository.findById(userId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("USER_NOT_FOUND", "User account not found."));
            requireManagedIssuerAndNotSuspended(found);
            return found;
        });

        try {
            idpAdminPort.triggerEmailVerification(user.getOidcSubject());
        } catch (RuntimeException ex) {
            recordFailureAuditSafe(actorAuth, "ADMIN_USER_VERIFY_EMAIL", "user:" + userId, "email_verification");
            throw ex;
        }

        inWriteTx(() -> {
            identityLifecycleService.requireActiveAdminActor(actorAuth);
            UserEntity managed = userRepository.findById(userId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("USER_NOT_FOUND", "User account not found."));
            if (!managed.isEmailVerified()) {
                managed.markIdpProvisioningStatus(DomainEnums.IdpProvisioningStatus.PENDING_VERIFICATION);
                userRepository.saveAndFlush(managed);
            }
            auditService.record(actorAuth, "ADMIN_USER_VERIFY_EMAIL", "user:" + userId, DomainEnums.AuditOutcome.ALLOW);
            return null;
        });
    }

    /**
     * Links a patient record to an ACTIVE portal account atomically with explicit institutional
     * identity-verification metadata. Never links by email or name alone, never allows self-linking.
     */
    public M1Dtos.VerifiedPatientLinkResponse linkVerifiedPatientPortalUser(
            UUID patientId,
            UUID userId,
            M1Dtos.VerifiedPatientLinkRequest req,
            Authentication actorAuth
    ) {
        if (req == null || req.verificationMethod() == null) {
            throw new ApiExceptions.InvalidRequestException(
                    "VERIFICATION_METHOD_REQUIRED",
                    "An explicit institutional identity-verification method is required before linking a patient portal account.");
        }
        if (req.verificationMethod() == DomainEnums.PatientVerificationMethod.LEGACY_UNRECORDED) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_VERIFICATION_METHOD",
                    "LEGACY_UNRECORDED cannot be used for new patient-account verification.");
        }

        PatientUserLinkEntity saved = identityLifecycleService.linkPatientPortalUserVerified(
                patientId, userId, req.verificationMethod(), req.verificationNotesSummary(), actorAuth
        );
        return new M1Dtos.VerifiedPatientLinkResponse(
                saved.getLinkId(),
                saved.getPatient().getPatientId(),
                saved.getUser().getUserId(),
                saved.getLinkStatus(),
                saved.getVerifiedByUserId(),
                saved.getVerifiedBySubject(),
                saved.getVerificationMethod(),
                saved.getVerifiedAt(),
                saved.getVerificationNotesSummary(),
                saved.getCreatedAt(),
                saved.getUpdatedAt()
        );
    }

    private void recordFailureAuditSafe(Authentication actorAuth, String action, String resource, String metricOp) {
        if (operationalMetrics != null) {
            operationalMetrics.authIdpFailure(metricOp);
        }
        try {
            auditService.recordIndependent(actorAuth, action, resource, DomainEnums.AuditOutcome.DENY);
        } catch (RuntimeException auditEx) {
            log.warn("Failed to record DENY audit for {}: {}", action, auditEx.getClass().getSimpleName());
        }
    }

    private void requireManagedIssuerAndNotSuspended(UserEntity user) {
        if (user.getAccountStatus() == DomainEnums.AccountStatus.SUSPENDED) {
            throw new ApiExceptions.ConflictException(
                    "USER_SUSPENDED", "Cannot trigger credential or verification email for a suspended account.");
        }
        if (!configuredIssuerUri.isEmpty() && !configuredIssuerUri.equals(user.getOidcIssuer())) {
            throw new ApiExceptions.ConflictException(
                    "IDP_ISSUER_MISMATCH", "User does not belong to the configured identity provider issuer.");
        }
    }

    private <T> T inReadTx(java.util.function.Supplier<T> action) {
        return readTx != null ? readTx.execute(status -> action.get()) : action.get();
    }

    private <T> T inWriteTx(java.util.function.Supplier<T> action) {
        return writeTx != null ? writeTx.execute(status -> action.get()) : action.get();
    }
}
