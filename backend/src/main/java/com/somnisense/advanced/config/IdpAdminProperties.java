package com.somnisense.advanced.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * External configuration for identity-provider administrative provisioning (Keycloak Admin REST)
 * and email-verification enforcement. Secrets must come from environment variables or a secret store.
 */
@ConfigurationProperties(prefix = "somnisense.security.idp-admin")
public record IdpAdminProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String adminBaseUrl,
        @DefaultValue("") String realm,
        @DefaultValue("") String tokenUri,
        @DefaultValue("") String clientId,
        @DefaultValue("") String clientSecret,
        @DefaultValue("5") int timeoutSeconds,
        @DefaultValue("true") boolean requireEmailVerified
) {
    public boolean isConfigured() {
        return enabled
                && !isBlank(adminBaseUrl)
                && !isBlank(realm)
                && !isBlank(tokenUri)
                && !isBlank(clientId)
                && clientSecret != null
                && clientSecret.trim().length() >= 16;
    }

    public int effectiveTimeoutSeconds() {
        return Math.max(1, Math.min(timeoutSeconds, 30));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
