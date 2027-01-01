package com.somnisense.advanced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.config.IdpAdminProperties;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientCareAssignmentEntity;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.PatientUserLinkEntity;
import com.somnisense.advanced.domain.ProfessionalProfileEntity;
import com.somnisense.advanced.domain.UserEntity;
import com.somnisense.advanced.repository.PatientAllergyRepository;
import com.somnisense.advanced.repository.PatientCareAssignmentRepository;
import com.somnisense.advanced.repository.PatientClinicalContextRepository;
import com.somnisense.advanced.repository.PatientContactRepository;
import com.somnisense.advanced.repository.PatientMedicationRepository;
import com.somnisense.advanced.repository.PatientProfileRepository;
import com.somnisense.advanced.repository.PatientRepository;
import com.somnisense.advanced.repository.PatientUserLinkRepository;
import com.somnisense.advanced.repository.ProfessionalProfileRepository;
import com.somnisense.advanced.repository.TenantMembershipRepository;
import com.somnisense.advanced.repository.TenantRepository;
import com.somnisense.advanced.repository.UserRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.security.OidcBffConfiguration;
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.EmailDeliveryPort;
import com.somnisense.advanced.service.IdentityLifecycleService;
import com.somnisense.advanced.service.IdentityProviderAdminPort;
import com.somnisense.advanced.service.IdentityProvisioningService;
import com.somnisense.advanced.service.KeycloakAdminClient;
import com.somnisense.advanced.service.PatientDomainService;
import com.somnisense.advanced.service.TestEmailDeliveryAdapter;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.M1Dtos;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import tools.jackson.databind.ObjectMapper;

/**
 * Fast non-Docker unit tests for M1 identity, email adapter, IdP Admin client hardening,
 * verified patient linking, credential reset invariants, and patient/care domain rules.
 */
class M1IdentityAndPatientDomainUnitTest {

    @Test
    void keycloakAdminClientFailsClosedWhenUnconfigured() {
        IdpAdminProperties props = new IdpAdminProperties(false, "", "somnisense-research", "", "", "", 5, true);
        KeycloakAdminClient client = new KeycloakAdminClient(props, "https://idp.test", new ObjectMapper());
        assertFalse(client.isConfigured());
        ApiExceptions.InvalidRequestException ex = assertThrows(
                ApiExceptions.InvalidRequestException.class,
                () -> client.inviteUser(new IdentityProviderAdminPort.InviteUserCommand(
                        "user@test.invalid", "A", "B", "researcher_analyst", true, List.of("VERIFY_EMAIL")
                ))
        );
        assertEquals("IDP_PROVISIONING_NOT_CONFIGURED", ex.getErrorCode());
    }

    @Test
    void keycloakAdminClientHandlesInviteDuplicateResetVerifyDisableLogoutAndGuardsAgainstLoopbackStub() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        String baseUrl = "http://127.0.0.1:" + port;
        AtomicReference<String> lastTokenForm = new AtomicReference<>("");
        AtomicReference<String> lastAuthHeader = new AtomicReference<>("");
        AtomicReference<String> lastActionPath = new AtomicReference<>("");

        server.createContext("/token", exchange -> {
            lastTokenForm.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"access_token\":\"stub-token-value\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });
        server.createContext("/admin/realms/somnisense-research/users", exchange -> {
            lastAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            if (path.endsWith("/execute-actions-email") || path.endsWith("/logout")) {
                lastActionPath.set(method + " " + path);
                exchange.sendResponseHeaders(204, -1);
                return;
            }
            if ("PUT".equals(method)) {
                lastActionPath.set(method + " " + path);
                exchange.sendResponseHeaders(204, -1);
                return;
            }
            byte[] reqBytes = exchange.getRequestBody().readAllBytes();
            String body = new String(reqBytes, StandardCharsets.UTF_8);
            if (body.contains("dup@test.invalid")) {
                exchange.sendResponseHeaders(409, -1);
                return;
            }
            if (body.contains("badloc@test.invalid")) {
                exchange.getResponseHeaders().add("Location", "https://evil.example/users/kc-sub-bad");
                exchange.sendResponseHeaders(201, -1);
                return;
            }
            exchange.getResponseHeaders().add("Location", baseUrl + "/admin/realms/somnisense-research/users/kc-sub-123");
            exchange.sendResponseHeaders(201, -1);
        });
        server.start();
        try {
            IdpAdminProperties props = new IdpAdminProperties(
                    true, baseUrl, "somnisense-research", baseUrl + "/token",
                    "somnisense-admin-cli", "0123456789abcdef-secret", 5, true
            );
            KeycloakAdminClient client = new KeycloakAdminClient(props, baseUrl + "/realms/somnisense-research", new ObjectMapper());
            assertTrue(client.isConfigured());

            IdentityProviderAdminPort.IdpUserResult invited = client.inviteUser(
                    new IdentityProviderAdminPort.InviteUserCommand(
                            "new@test.invalid", "Jane", "Doe", "clinician_reviewer", true, List.of("VERIFY_EMAIL", "UPDATE_PASSWORD")
                    )
            );
            assertEquals("kc-sub-123", invited.subject());
            assertFalse(invited.emailVerified());
            assertTrue(invited.invitationEmailTriggered());
            assertTrue(lastTokenForm.get().contains("grant_type=client_credentials"));
            assertTrue(lastTokenForm.get().contains("client_id=somnisense-admin-cli"));
            assertEquals("Bearer stub-token-value", lastAuthHeader.get());

            client.triggerPasswordResetEmail("kc-sub-123");
            assertTrue(lastActionPath.get().startsWith("PUT ") && lastActionPath.get().endsWith("/kc-sub-123/execute-actions-email"));
            client.triggerEmailVerification("kc-sub-123");
            assertTrue(lastActionPath.get().startsWith("PUT ") && lastActionPath.get().endsWith("/kc-sub-123/execute-actions-email"));
            client.setUserEnabled("kc-sub-123", false);
            assertEquals("PUT /admin/realms/somnisense-research/users/kc-sub-123", lastActionPath.get());
            client.logoutUserSessions("kc-sub-123");
            assertEquals("POST /admin/realms/somnisense-research/users/kc-sub-123/logout", lastActionPath.get());

            // Reject disallowed requiredActions & path-traversal subjects & spoofed Location prefix
            assertThrows(ApiExceptions.InvalidRequestException.class,
                    () -> client.inviteUser(new IdentityProviderAdminPort.InviteUserCommand(
                            "bad@test.invalid", "X", "Y", "patient", false, List.of("ARBITRARY_ACTION")
                    )));
            assertThrows(ApiExceptions.InvalidRequestException.class,
                    () -> client.setUserEnabled("../other", false));
            assertThrows(ApiExceptions.ApiProblemException.class,
                    () -> client.inviteUser(new IdentityProviderAdminPort.InviteUserCommand(
                            "badloc@test.invalid", "X", "Y", "patient", false, List.of("VERIFY_EMAIL")
                    )));

            ApiExceptions.ConflictException dup = assertThrows(
                    ApiExceptions.ConflictException.class,
                    () -> client.inviteUser(new IdentityProviderAdminPort.InviteUserCommand(
                            "dup@test.invalid", "Dup", "User", "patient", false, List.of("VERIFY_EMAIL")
                    ))
            );
            assertEquals("IDP_USER_ALREADY_EXISTS", dup.getErrorCode());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void resourceServerValidatorEnforcesEmailVerifiedWhenEnabled() {
        var validator = OidcBffConfiguration.buildStrictResourceServerValidator(
                "https://idp.test", "somnisense-advanced-api", true);
        Jwt unverified = new Jwt(
                "tok-1", Instant.now().minusSeconds(5), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"),
                Map.of("iss", "https://idp.test", "sub", "user-1", "aud", List.of("somnisense-advanced-api"), "email_verified", false)
        );
        assertTrue(validator.validate(unverified).hasErrors());

        Jwt verified = new Jwt(
                "tok-2", Instant.now().minusSeconds(5), Instant.now().plusSeconds(60),
                Map.of("alg", "RS256"),
                Map.of("iss", "https://idp.test", "sub", "user-1", "aud", List.of("somnisense-advanced-api"), "email_verified", true)
        );
        assertFalse(validator.validate(verified).hasErrors());
    }

    @Test
    void testEmailDeliveryAdapterIsDisabledByDefaultAndIdempotentInTestMode() {
        TestEmailDeliveryAdapter disabled = new TestEmailDeliveryAdapter("disabled");
        assertFalse(disabled.isConfigured());
        assertThrows(IllegalStateException.class, () -> disabled.send(
                new EmailDeliveryPort.EmailMessage("a@test.invalid", "Generic", "Check portal", "k1")
        ));

        TestEmailDeliveryAdapter enabled = new TestEmailDeliveryAdapter("test");
        assertTrue(enabled.isConfigured());
        EmailDeliveryPort.DeliveryResult r1 = enabled.send(
                new EmailDeliveryPort.EmailMessage("a@test.invalid", "Generic", "Check portal", "idem-1")
        );
        EmailDeliveryPort.DeliveryResult r2 = enabled.send(
                new EmailDeliveryPort.EmailMessage("a@test.invalid", "Generic", "Check portal", "idem-1")
        );
        assertEquals(r1.messageReference(), r2.messageReference());
        assertEquals(1, enabled.getCapturedForTest().size());
    }

    @Test
    void userEmailChangeResetsVerificationWhileKeepingIssuerAndSubjectImmutable() {
        UserEntity user = new UserEntity("https://idp.test", "immutable-sub-1", "Dr Test", DomainEnums.AccountStatus.ACTIVE);
        user.updateEmailFromIdp("first@test.invalid", true);
        assertTrue(user.isEmailVerified());
        assertNotNull(user.getEmailVerifiedAt());

        user.updateEmailFromIdp("second@test.invalid", false);
        assertEquals("second@test.invalid", user.getEmail());
        assertFalse(user.isEmailVerified());
        assertNull(user.getEmailVerifiedAt());
        assertEquals("https://idp.test", user.getOidcIssuer());
        assertEquals("immutable-sub-1", user.getOidcSubject());
    }

    @Test
    void provisioningServiceRejectsMissingLegacyMethodSystemAdminPreGrantSuspendedAndIssuerMismatch() {
        UserRepository userRepo = mock(UserRepository.class);
        UUID suspendedId = UUID.randomUUID();
        UserEntity suspended = new UserEntity("https://idp.test", "sub-susp", "Susp", DomainEnums.AccountStatus.SUSPENDED);
        when(userRepo.findById(suspendedId)).thenReturn(Optional.of(suspended));

        UUID wrongIssuerId = UUID.randomUUID();
        UserEntity wrongIssuer = new UserEntity("https://other-idp.test", "sub-other", "Other", DomainEnums.AccountStatus.ACTIVE);
        when(userRepo.findById(wrongIssuerId)).thenReturn(Optional.of(wrongIssuer));

        IdentityProvisioningService svc = new IdentityProvisioningService(
                mock(IdentityProviderAdminPort.class),
                mock(IdentityLifecycleService.class),
                userRepo,
                mock(TenantRepository.class),
                mock(TenantMembershipRepository.class),
                mock(AuditService.class),
                "https://idp.test",
                null
        );
        UUID pid = UUID.randomUUID();
        UUID uid = UUID.randomUUID();
        Authentication auth = mock(Authentication.class);

        assertThrows(ApiExceptions.InvalidRequestException.class,
                () -> svc.linkVerifiedPatientPortalUser(pid, uid, null, auth));
        assertThrows(ApiExceptions.InvalidRequestException.class,
                () -> svc.linkVerifiedPatientPortalUser(pid, uid,
                        new M1Dtos.VerifiedPatientLinkRequest(DomainEnums.PatientVerificationMethod.LEGACY_UNRECORDED, "bad"),
                        auth));

        ApiExceptions.InvalidRequestException adminEx = assertThrows(
                ApiExceptions.InvalidRequestException.class,
                () -> svc.inviteUser(new M1Dtos.InviteUserRequest(
                        "a@test.invalid", "A", "B", UUID.randomUUID(), DomainEnums.TenantRole.researcher_analyst, true, true
                ), auth)
        );
        assertEquals("SYSTEM_ADMIN_DEFERRED_UNTIL_ACTIVATION", adminEx.getErrorCode());

        assertThrows(ApiExceptions.ConflictException.class, () -> svc.triggerPasswordReset(suspendedId, auth));
        assertThrows(ApiExceptions.ConflictException.class, () -> svc.triggerEmailVerification(wrongIssuerId, auth));
    }

    @Test
    void patientDomainRejectsFutureDobSelfMergeAndSelfCredentialVerification() {
        UUID tenantId = UUID.randomUUID();
        UUID actorUserId = UUID.randomUUID();
        UUID patientId = UUID.randomUUID();
        PatientRepository patientRepo = mock(PatientRepository.class);
        PatientEntity patient = mock(PatientEntity.class);
        when(patient.getTenantId()).thenReturn(tenantId);
        when(patientRepo.findById(patientId)).thenReturn(Optional.of(patient));

        PatientDomainService svc = new PatientDomainService(
                patientRepo,
                mock(PatientProfileRepository.class),
                mock(PatientContactRepository.class),
                mock(PatientMedicationRepository.class),
                mock(PatientAllergyRepository.class),
                mock(PatientClinicalContextRepository.class),
                mock(ProfessionalProfileRepository.class),
                mock(PatientCareAssignmentRepository.class),
                mock(PatientUserLinkRepository.class),
                mock(UserRepository.class),
                mock(AuditService.class)
        );

        DbExecutionContext ctx = new DbExecutionContext(
                tenantId.toString(),
                actorUserId.toString(),
                "sub-actor-1",
                "ROLE_researcher_analyst",
                "https://idp.test",
                "sub-actor-1"
        );
        Authentication auth = mock(Authentication.class);
        DbContextHolder.runWithContext(ctx, () -> {
            assertThrows(ApiExceptions.InvalidRequestException.class, () -> svc.upsertProfile(
                    patientId,
                    new M1Dtos.UpsertPatientProfileRequest(
                            "MRN-1", "A", null, "B", LocalDate.now().plusDays(1),
                            DomainEnums.PatientSex.NOT_RECORDED, null, null, null, null
                    ), auth));
            assertThrows(ApiExceptions.InvalidRequestException.class, () -> svc.markControlledMerge(
                    patientId, new M1Dtos.ControlledMergeRequest(patientId, "invalid self merge"), auth));
            assertThrows(ApiExceptions.ConflictException.class, () -> svc.verifyProfessionalCredential(
                    actorUserId,
                    new M1Dtos.VerifyProfessionalCredentialRequest(DomainEnums.CredentialVerificationStatus.VERIFIED, "self"),
                    auth));
            return null;
        });
    }

    @Test
    void professionalCredentialResetsOnMetadataEditAndCareAssignmentPreservesOriginalReason() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        ProfessionalProfileEntity prof = new ProfessionalProfileEntity(userId, tenantId, "Dr Synth", "sub-doc");
        prof.updateCredentialVerification(DomainEnums.CredentialVerificationStatus.VERIFIED, "sub-admin", "Checked");
        assertEquals(DomainEnums.CredentialVerificationStatus.VERIFIED, prof.getCredentialVerificationStatus());
        assertNotNull(prof.getCredentialVerifiedAt());

        prof.updateMetadata(tenantId, "Dr Synth", "Senior Pulmonologist", "Sleep", "OSA", "REG-99", "sub-doc");
        assertEquals(DomainEnums.CredentialVerificationStatus.UNVERIFIED, prof.getCredentialVerificationStatus());
        assertNull(prof.getCredentialVerifiedBySubject());
        assertNull(prof.getCredentialVerifiedAt());

        PatientCareAssignmentEntity assign = new PatientCareAssignmentEntity(
                tenantId, UUID.randomUUID(), userId, DomainEnums.CareAssignmentRole.PRIMARY_DOCTOR,
                "Initial intake assignment", "sub-res"
        );
        assign.end("sub-res", "Transferred to colleague");
        assertEquals(DomainEnums.CareAssignmentStatus.ENDED, assign.getAssignmentStatus());
        assertEquals("Initial intake assignment", assign.getReason());
        assertEquals("Transferred to colleague", assign.getEndReason());
    }

    @Test
    void patientLinkRecordsExplicitVerificationProvenance() {
        PatientEntity patient = mock(PatientEntity.class);
        UserEntity user = mock(UserEntity.class);
        UUID verifier = UUID.randomUUID();
        PatientUserLinkEntity link = new PatientUserLinkEntity(patient, user);
        assertNull(link.getVerifiedAt());
        link.recordVerification(verifier, "sub-admin", DomainEnums.PatientVerificationMethod.IN_PERSON_ID_CHECK, "Verified photo ID in clinic");
        assertEquals(verifier, link.getVerifiedByUserId());
        assertEquals("sub-admin", link.getVerifiedBySubject());
        assertEquals(DomainEnums.PatientVerificationMethod.IN_PERSON_ID_CHECK, link.getVerificationMethod());
        assertNotNull(link.getVerifiedAt());
    }
}
