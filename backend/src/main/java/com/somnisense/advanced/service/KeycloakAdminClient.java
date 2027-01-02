package com.somnisense.advanced.service;

import com.somnisense.advanced.config.IdpAdminProperties;
import com.somnisense.advanced.web.ApiExceptions;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Least-privileged Keycloak Admin REST client using OAuth2 client_credentials.
 * Never handles passwords, never logs tokens or response bodies, and fails closed
 * when unconfigured.
 */
@Service
public class KeycloakAdminClient implements IdentityProviderAdminPort {

    private static final Logger log = LoggerFactory.getLogger(KeycloakAdminClient.class);
    private static final Set<String> ALLOWED_REQUIRED_ACTIONS = Set.of(
            "VERIFY_EMAIL", "UPDATE_PASSWORD", "CONFIGURE_TOTP", "webauthn-register"
    );

    private final IdpAdminProperties properties;
    private final String issuerUri;
    private final ObjectMapper objectMapper;
    private final Environment environment;
    private final HttpClient httpClient;

    public KeycloakAdminClient(
            IdpAdminProperties properties,
            String issuerUri,
            ObjectMapper objectMapper
    ) {
        this(properties, issuerUri, objectMapper, null);
    }

    @Autowired
    public KeycloakAdminClient(
            IdpAdminProperties properties,
            @Value("${somnisense.security.oidc.issuer-uri:}") String issuerUri,
            ObjectMapper objectMapper,
            Environment environment
    ) {
        this.properties = properties;
        this.issuerUri = issuerUri == null ? "" : issuerUri.trim();
        this.objectMapper = objectMapper;
        this.environment = environment;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(properties.effectiveTimeoutSeconds()))
                .build();
    }

    @PostConstruct
    void validateConfiguration() {
        if (!isConfigured()) {
            return;
        }
        boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));
        URI base = validateEndpointUri(properties.adminBaseUrl().trim(), isProd, "adminBaseUrl");
        URI token = validateEndpointUri(properties.tokenUri().trim(), isProd, "tokenUri");
        if (!base.getScheme().equalsIgnoreCase(token.getScheme())
                || !base.getHost().equalsIgnoreCase(token.getHost())
                || effectivePort(base) != effectivePort(token)) {
            throw new IllegalStateException(
                    "FAIL-CLOSED: Keycloak adminBaseUrl and tokenUri must share the exact same origin.");
        }
        validatePathSegment(properties.realm(), "realm");
        if (isProd && issuerUri.isEmpty()) {
            throw new IllegalStateException(
                    "FAIL-CLOSED: Production Keycloak admin provisioning requires non-blank OIDC issuer URI.");
        }
    }

    @Override
    public boolean isConfigured() {
        return properties.isConfigured();
    }

    @Override
    public IdpUserResult inviteUser(InviteUserCommand command) {
        ensureConfigured();
        if (command == null || command.email() == null || command.email().isBlank()) {
            throw new ApiExceptions.InvalidRequestException("EMAIL_REQUIRED", "A valid email address is required to invite a user.");
        }
        String email = command.email().trim().toLowerCase();
        String token = fetchAdminAccessToken();
        String base = usersEndpoint();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("username", email);
        body.put("email", email);
        body.put("emailVerified", false);
        body.put("enabled", true);
        if (command.firstName() != null && !command.firstName().isBlank()) {
            body.put("firstName", command.firstName().trim());
        }
        if (command.lastName() != null && !command.lastName().isBlank()) {
            body.put("lastName", command.lastName().trim());
        }
        List<String> actions = (command.requiredActions() == null || command.requiredActions().isEmpty())
                ? List.of("VERIFY_EMAIL", "UPDATE_PASSWORD")
                : command.requiredActions().stream().map(KeycloakAdminClient::validateRequiredAction).toList();
        body.put("requiredActions", actions);

        HttpResponse<String> created = sendJson("POST", base, token, body);
        if (created.statusCode() == 409) {
            throw new ApiExceptions.ConflictException(
                    "IDP_USER_ALREADY_EXISTS",
                    "An identity-provider account already exists for that email address."
            );
        }
        if (created.statusCode() != 201 && created.statusCode() != 204) {
            log.warn("Keycloak user creation failed status={}", created.statusCode());
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_PROVISIONING_FAILED", "Identity provider rejected user invitation.");
        }

        String subject = extractIdFromLocation(created.headers().firstValue("Location").orElse(null), base);
        if (subject == null || subject.isBlank()) {
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_PROVISIONING_FAILED", "Identity provider did not return a user identifier.");
        }

        boolean emailSent = false;
        if (command.sendInvitationEmail()) {
            emailSent = executeActionsEmail(subject, actions, token);
        }

        return new IdpUserResult(issuerUri, subject, email, false, true, emailSent);
    }

    @Override
    public void triggerPasswordResetEmail(String oidcSubject) {
        ensureConfigured();
        String token = fetchAdminAccessToken();
        if (!executeActionsEmail(requireSubject(oidcSubject), List.of("UPDATE_PASSWORD"), token)) {
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_EMAIL_ACTION_FAILED", "Identity provider could not send password-reset email.");
        }
    }

    @Override
    public void triggerEmailVerification(String oidcSubject) {
        ensureConfigured();
        String token = fetchAdminAccessToken();
        if (!executeActionsEmail(requireSubject(oidcSubject), List.of("VERIFY_EMAIL"), token)) {
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_EMAIL_ACTION_FAILED", "Identity provider could not send email-verification message.");
        }
    }

    @Override
    public void setUserEnabled(String oidcSubject, boolean enabled) {
        ensureConfigured();
        String token = fetchAdminAccessToken();
        String url = usersEndpoint() + "/" + encodePath(requireSubject(oidcSubject));
        HttpResponse<String> resp = sendJson("PUT", url, token, Map.of("enabled", enabled));
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            log.warn("Keycloak setUserEnabled failed status={} enabled={}", resp.statusCode(), enabled);
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_UPDATE_FAILED", "Identity provider failed to update account enabled state.");
        }
    }

    @Override
    public void logoutUserSessions(String oidcSubject) {
        ensureConfigured();
        String token = fetchAdminAccessToken();
        String url = usersEndpoint() + "/" + encodePath(requireSubject(oidcSubject)) + "/logout";
        HttpResponse<String> resp = sendNoBody("POST", url, token);
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            log.warn("Keycloak user logout failed status={}", resp.statusCode());
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_LOGOUT_FAILED", "Identity provider failed to revoke user sessions.");
        }
    }

    @Override
    public IdpUserResult fetchUserState(String oidcSubject) {
        ensureConfigured();
        String token = fetchAdminAccessToken();
        String url = usersEndpoint() + "/" + encodePath(requireSubject(oidcSubject));
        HttpResponse<String> resp = sendNoBody("GET", url, token);
        if (resp.statusCode() == 404) {
            throw new ApiExceptions.ResourceNotFoundException("IDP_USER_NOT_FOUND", "User not found in identity provider.");
        }
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_READ_FAILED", "Identity provider failed to return user state.");
        }
        JsonNode node = objectMapper.readTree(resp.body());
        return new IdpUserResult(
                issuerUri,
                node.path("id").asText(""),
                node.path("email").asText(""),
                node.path("emailVerified").asBoolean(false),
                node.path("enabled").asBoolean(false),
                false
        );
    }

    private boolean executeActionsEmail(String subject, List<String> actions, String token) {
        String url = usersEndpoint() + "/" + encodePath(subject) + "/execute-actions-email";
        HttpResponse<String> resp = sendJson("PUT", url, token, actions);
        if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
            return true;
        }
        log.warn("Keycloak execute-actions-email failed status={}", resp.statusCode());
        return false;
    }

    private String fetchAdminAccessToken() {
        String form = "grant_type=client_credentials"
                + "&client_id=" + urlEncode(properties.clientId().trim())
                + "&client_secret=" + urlEncode(properties.clientSecret().trim());
        HttpRequest req = HttpRequest.newBuilder(URI.create(properties.tokenUri().trim()))
                .timeout(Duration.ofSeconds(properties.effectiveTimeoutSeconds()))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        try {
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) {
                log.warn("Keycloak admin token exchange failed status={}", resp.statusCode());
                throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_AUTH_FAILED", "Identity provider rejected admin service credentials.");
            }
            JsonNode node = objectMapper.readTree(resp.body());
            String accessToken = node.path("access_token").asText("");
            if (accessToken.isBlank()) {
                throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.BAD_GATEWAY, "IDP_AUTH_FAILED", "Identity provider returned an empty admin access token.");
            }
            return accessToken;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "IDP_UNAVAILABLE", "Interrupted while contacting identity provider.");
        } catch (IOException ex) {
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "IDP_UNAVAILABLE", "Unable to reach identity provider token endpoint.");
        }
    }

    private HttpResponse<String> sendJson(String method, String url, String bearerToken, Object payload) {
        String json = objectMapper.writeValueAsString(payload);
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(properties.effectiveTimeoutSeconds()))
                .header("Authorization", "Bearer " + bearerToken)
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json))
                .build();
        return execute(req);
    }

    private HttpResponse<String> sendNoBody(String method, String url, String bearerToken) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(properties.effectiveTimeoutSeconds()))
                .header("Authorization", "Bearer " + bearerToken)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return execute(req);
    }

    private HttpResponse<String> execute(HttpRequest req) {
        try {
            return httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "IDP_UNAVAILABLE", "Interrupted while contacting identity provider.");
        } catch (IOException ex) {
            throw new ApiExceptions.ApiProblemException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "IDP_UNAVAILABLE", "Unable to reach identity provider admin endpoint.");
        }
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new ApiExceptions.InvalidRequestException(
                    "IDP_PROVISIONING_NOT_CONFIGURED",
                    "Identity-provider admin API provisioning is not configured in this environment."
            );
        }
    }

    private String usersEndpoint() {
        String base = properties.adminBaseUrl().trim().replaceAll("/+$", "");
        String realm = encodePath(validatePathSegment(properties.realm().trim(), "realm"));
        return base + "/admin/realms/" + realm + "/users";
    }

    private static String requireSubject(String subject) {
        return validatePathSegment(subject, "OIDC subject");
    }

    private static String validatePathSegment(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ApiExceptions.InvalidRequestException("OIDC_SUBJECT_REQUIRED", label + " is required.");
        }
        String trimmed = value.trim();
        if (".".equals(trimmed) || "..".equals(trimmed)
                || trimmed.indexOf('/') >= 0
                || trimmed.indexOf('\\') >= 0
                || trimmed.indexOf('%') >= 0
                || trimmed.indexOf('?') >= 0
                || trimmed.indexOf('#') >= 0
                || trimmed.chars().anyMatch(ch -> ch < 0x20 || ch == 0x7f)) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_IDP_IDENTIFIER", label + " contains forbidden path characters.");
        }
        return trimmed;
    }

    private static String validateRequiredAction(String action) {
        if (action == null || action.isBlank() || !ALLOWED_REQUIRED_ACTIONS.contains(action.trim())) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_REQUIRED_ACTION", "Unsupported identity-provider required action.");
        }
        return action.trim();
    }

    private static URI validateEndpointUri(String rawUri, boolean requireHttps, String label) {
        URI parsed;
        try {
            parsed = URI.create(rawUri);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("FAIL-CLOSED: Invalid Keycloak " + label + " URI.");
        }
        String scheme = parsed.getScheme();
        if (scheme == null || parsed.getHost() == null || parsed.getHost().isBlank()) {
            throw new IllegalStateException("FAIL-CLOSED: Keycloak " + label + " must specify scheme and host.");
        }
        if (requireHttps && !"https".equalsIgnoreCase(scheme)) {
            throw new IllegalStateException("FAIL-CLOSED: Production Keycloak " + label + " must use HTTPS.");
        }
        if (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme)) {
            throw new IllegalStateException("FAIL-CLOSED: Keycloak " + label + " must use HTTP or HTTPS.");
        }
        if (parsed.getUserInfo() != null || parsed.getQuery() != null || parsed.getFragment() != null) {
            throw new IllegalStateException("FAIL-CLOSED: Keycloak " + label + " must not contain userinfo, query, or fragment.");
        }
        return parsed;
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static String extractIdFromLocation(String location, String expectedUsersEndpoint) {
        if (location == null || location.isBlank()) {
            return null;
        }
        String prefix = expectedUsersEndpoint.replaceAll("/+$", "") + "/";
        String trimmed = location.trim();
        if (!trimmed.startsWith(prefix) || trimmed.length() <= prefix.length()) {
            log.warn("Keycloak Location header did not match expected users endpoint prefix");
            return null;
        }
        String id = trimmed.substring(prefix.length());
        return validatePathSegment(id, "OIDC subject");
    }

    private static String encodePath(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
