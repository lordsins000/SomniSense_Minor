package com.somnisense.advanced.service;

import java.util.List;

/**
 * Abstraction over identity-provider administrative operations (e.g. Keycloak Admin REST API).
 * Passwords are NEVER generated, accepted, or stored by SomniSense.
 */
public interface IdentityProviderAdminPort {

    record InviteUserCommand(
            String email,
            String firstName,
            String lastName,
            String roleName,
            boolean sendInvitationEmail,
            List<String> requiredActions
    ) {
    }

    record IdpUserResult(
            String issuer,
            String subject,
            String email,
            boolean emailVerified,
            boolean enabled,
            boolean invitationEmailTriggered
    ) {
    }

    boolean isConfigured();

    IdpUserResult inviteUser(InviteUserCommand command);

    void triggerPasswordResetEmail(String oidcSubject);

    void triggerEmailVerification(String oidcSubject);

    void setUserEnabled(String oidcSubject, boolean enabled);

    void logoutUserSessions(String oidcSubject);

    IdpUserResult fetchUserState(String oidcSubject);
}
