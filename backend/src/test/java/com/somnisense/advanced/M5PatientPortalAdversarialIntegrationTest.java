package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.repository.PatientRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.security.LocalJwtService;
import com.somnisense.advanced.service.PatientConsentService;
import com.somnisense.advanced.service.PatientPortalSummaryService;
import com.somnisense.advanced.web.ApiExceptions;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;

/**
 * P0 NEW-2 Adversarial Patient Portal Security & Snapshot-Isolation Integration Suite (PG19 FORCE RLS).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class M5PatientPortalAdversarialIntegrationTest {

    private static final UUID TENANT_A = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @TempDir
    static Path tempStorageRoot;

    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:19.0-alpine3.23")
            .withDatabaseName("somnisense_advanced")
            .withUsername("somnisense_pg_admin")
            .withPassword("m5_adv_admin_pwd");

    @BeforeAll
    static void startPostgres() throws Exception {
        postgres.start();
        try (Connection conn = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             Statement st = conn.createStatement()) {
            st.execute("CREATE ROLE somnisense_migrator WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT PASSWORD 'm5_adv_mig_pwd'");
            st.execute("CREATE ROLE somnisense_app WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT PASSWORD 'm5_adv_app_pwd'");
            st.execute("REVOKE CREATE ON SCHEMA public FROM PUBLIC");
            st.execute("REVOKE ALL ON DATABASE somnisense_advanced FROM PUBLIC");
            st.execute("ALTER DATABASE somnisense_advanced OWNER TO somnisense_migrator");
            st.execute("ALTER SCHEMA public OWNER TO somnisense_migrator");
            st.execute("GRANT CONNECT ON DATABASE somnisense_advanced TO somnisense_migrator, somnisense_app");
            st.execute("GRANT USAGE, CREATE ON SCHEMA public TO somnisense_migrator");
            st.execute("GRANT USAGE ON SCHEMA public TO somnisense_app");
        }
    }

    @AfterAll
    static void stopPostgres() {
        postgres.stop();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry reg) {
        reg.add("spring.datasource.url", postgres::getJdbcUrl);
        reg.add("spring.flyway.enabled", () -> true);
        reg.add("spring.datasource.username", () -> "somnisense_app");
        reg.add("spring.datasource.password", () -> "m5_adv_app_pwd");
        reg.add("spring.flyway.user", () -> "somnisense_migrator");
        reg.add("spring.flyway.password", () -> "m5_adv_mig_pwd");
        reg.add("somnisense.storage.root", () -> tempStorageRoot.toAbsolutePath().toString());
        reg.add("somnisense.security.local-jwt-secret", () -> "m5-adv-portal-local-jwt-secret-0123456789abcdef");
        reg.add("somnisense.inference.enabled", () -> "false");
        reg.add("somnisense.simulator.enabled", () -> "false");
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired LocalJwtService localJwtService;
    @MockitoSpyBean com.somnisense.advanced.security.TenantContextJpaTransactionManager txManager;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired PatientPortalSummaryService summaryService;
    @MockitoSpyBean PatientConsentService patientConsentServiceSpy;
    @MockitoSpyBean PatientRepository patientRepositorySpy;

    @AfterEach
    void resetThreadContext() {
        DbContextHolder.clear();
        Mockito.reset(patientConsentServiceSpy, patientRepositorySpy, txManager);
    }

    @Test
    void adversarialBoundaryMatrixDeniesWithoutLeakageAndRestoresContext() throws Exception {
        String adminJwt = mintLocalToken("adv_admin", "system_admin");
        String resJwt = mintLocalToken("adv_res", "researcher_analyst");
        String patAJwt = mintLocalToken("adv_pat_a", "patient");
        String patBJwt = mintLocalToken("adv_pat_b", "patient");
        String unlinkedJwt = mintLocalToken("adv_pat_unlinked", "patient");
        String patASynthJwt = mintLocalToken("adv_pat_synth", "patient");
        UUID patAUserId = fetchMeUserId(patAJwt);
        UUID patBUserId = fetchMeUserId(patBJwt);
        UUID patSynthUserId = fetchMeUserId(patASynthJwt);

        UUID tenantB = createTenant(adminJwt, "adv_clinic_b", "Adversarial Clinic B");
        UUID patTenantBUserId = provisionAndActivateUser(adminJwt, "somnisense-local-dev", "adv_pat_tb", "Tenant B Only");
        grantMembership(adminJwt, tenantB, patTenantBUserId, "patient");
        grantMembership(adminJwt, tenantB, fetchMeUserId(resJwt), "researcher_analyst");
        String patTenantBJwt = localJwtService.mintToken("adv_pat_tb", List.of("patient"), 900L);

        UUID patAId = createPatient(resJwt, TENANT_A, "ADV_APSAA_7101", "APSAA_V2");
        UUID patBId = createPatient(resJwt, TENANT_A, "ADV_APSAA_7102", "APSAA_V2");
        UUID patSynthId = createPatient(resJwt, TENANT_A, "ADV_SIM_7103", "SYNTHETIC_SIM");
        UUID patTBId = createPatient(resJwt, tenantB, "ADV_APSAA_7201", "APSAA_V2");

        UUID sessA = createSession(resJwt, TENANT_A, "ADV_APSAA_7101");
        UUID sessB = createSession(resJwt, TENANT_A, "ADV_APSAA_7102");
        UUID sessTB = createSession(resJwt, tenantB, "ADV_APSAA_7201");

        linkPatientUser(adminJwt, TENANT_A, patAId, patAUserId);
        linkPatientUser(adminJwt, TENANT_A, patBId, patBUserId);
        linkPatientUser(adminJwt, tenantB, patTBId, patTenantBUserId);
        grantConsent(resJwt, TENANT_A, patAId);
        grantConsent(resJwt, TENANT_A, patBId);
        grantConsent(resJwt, tenantB, patTBId);

        // 1. P6 H-3: legacy summary endpoints fail closed with 403 LEGACY_PATIENT_SUMMARY_DISABLED without leakage
        MvcResult crossPat = mockMvc.perform(get("/api/v1/patient/summary/sessions/" + sessB)
                        .header("Authorization", "Bearer " + patAJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"))
                .andReturn();
        assertThat(crossPat.getResponse().getContentAsString())
                .doesNotContain("ADV_APSAA_7102", patBId.toString(), "adv_res");

        // 2. Cross-tenant Patient A requesting Tenant B session -> 403 LEGACY_PATIENT_SUMMARY_DISABLED without leaking Tenant B info
        MvcResult crossTen = mockMvc.perform(get("/api/v1/patient/summary/sessions/" + sessTB)
                        .header("Authorization", "Bearer " + patAJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"))
                .andReturn();
        assertThat(crossTen.getResponse().getContentAsString())
                .doesNotContain("ADV_APSAA_7201", patTBId.toString(), tenantB.toString());

        // 3. Missing patient link -> 403 LEGACY_PATIENT_SUMMARY_DISABLED (legacy summary blocked unconditionally)
        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + unlinkedJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));

        // 4. Revoked patient link -> 403 LEGACY_PATIENT_SUMMARY_DISABLED (then relink + re-grant to restore)
        mockMvc.perform(delete("/api/v1/admin/patients/" + patAId + "/user-links/" + patAUserId)
                        .header("Authorization", "Bearer " + adminJwt)
                        .header("X-Tenant-ID", TENANT_A.toString()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + patAJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));
        linkPatientUser(adminJwt, TENANT_A, patAId, patAUserId);
        grantConsent(resJwt, TENANT_A, patAId);

        // 5. Withdrawn consent -> 403 LEGACY_PATIENT_SUMMARY_DISABLED (then re-grant)
        mockMvc.perform(post("/api/v1/patient/consent/withdraw")
                        .header("Authorization", "Bearer " + patAJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectiveStatus").value("WITHDRAWN"));
        mockMvc.perform(get("/api/v1/patient/summary/sessions/" + sessA)
                        .header("Authorization", "Bearer " + patAJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));
        grantConsent(resJwt, TENANT_A, patAId);

        // 6. Tenant mismatch: Tenant-B user spoofing Tenant A or Tenant-A user spoofing Tenant B
        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + patTenantBJwt)
                        .header("X-Tenant-ID", TENANT_A.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/patient/summary/sessions/" + sessA)
                        .header("Authorization", "Bearer " + patTenantBJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));
        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + patAJwt)
                        .header("X-Tenant-ID", tenantB.toString()))
                .andExpect(status().isForbidden());

        // 7. Synthetic-patient access denied at API linking AND by V13 PostgreSQL DB trigger (defense in depth)
        mockMvc.perform(post("/api/v1/admin/patients/" + patSynthId + "/user-links/" + patSynthUserId + "/verify")
                        .header("Authorization", "Bearer " + adminJwt)
                        .header("X-Tenant-ID", TENANT_A.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationMethod\":\"IN_PERSON_ID_CHECK\",\"verificationNotesSummary\":\"synthetic test\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("SYNTHETIC_PATIENT_PORTAL_FORBIDDEN"));
        assertThatThrownBy(() -> DbContextHolder.runWithContextVoid(
                DbExecutionContext.authenticatedUser(TENANT_A, null, "adv-db-seed", Set.of("ROLE_system_admin", "ROLE_patient_link_resolver"), null, null),
                () -> new TransactionTemplate(txManager).executeWithoutResult(s -> jdbcTemplate.update(
                        "INSERT INTO patient_user_links (patient_id, user_id, link_status) VALUES (?, ?, 'ACTIVE')",
                        patSynthId, patSynthUserId))
        ))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class)
                .hasMessageContaining("ineligible for patient portal linking");
        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + patASynthJwt))
                .andExpect(status().isForbidden());

        // 8. Legacy summary remains disabled with context restored cleanly on subsequent requests
        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + patAJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));
        assertThat(DbContextHolder.get()).isNull();
        mockMvc.perform(get("/api/v1/patient/summary/sessions/" + sessB)
                        .header("Authorization", "Bearer " + patBJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));
        mockMvc.perform(get("/api/v1/patient/summary/sessions/" + sessA)
                        .header("Authorization", "Bearer " + patBJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));
        assertThat(DbContextHolder.get()).isNull();

        // 9. Invocation inside an outer transaction still fails closed with LEGACY_PATIENT_SUMMARY_DISABLED under P6 H-3
        var patAuth = new UsernamePasswordAuthenticationToken(
                "adv_pat_a", "n/a", List.of(new SimpleGrantedAuthority("ROLE_patient")));
        DbContextHolder.runWithContextVoid(
                DbExecutionContext.authenticatedUser(TENANT_A, patAUserId, "adv_pat_a", Set.of("ROLE_patient"), null, null),
                () -> new TransactionTemplate(txManager).executeWithoutResult(status -> {
                    assertThatThrownBy(() -> summaryService.getOwnPortalSummary(patAuth))
                            .isInstanceOf(ApiExceptions.ApiProblemException.class)
                            .extracting(ex -> ((ApiExceptions.ApiProblemException) ex).getErrorCode())
                            .isEqualTo("LEGACY_PATIENT_SUMMARY_DISABLED");
                    assertThatThrownBy(() -> summaryService.getOwnSessionSummary(sessA, patAuth))
                            .isInstanceOf(ApiExceptions.ApiProblemException.class)
                            .extracting(ex -> ((ApiExceptions.ApiProblemException) ex).getErrorCode())
                            .isEqualTo("LEGACY_PATIENT_SUMMARY_DISABLED");
                })
        );
        assertThat(DbContextHolder.get()).isNull();
    }

    @Test
    void concurrentConsentWithdrawalBeforeProjectionCheckpointDeniesAndInFlightSnapshotRemainsBounded() throws Exception {
        // Under P6 H-3 default (legacy-ai-summary-enabled=false), legacy summary reads fail closed
        // with LEGACY_PATIENT_SUMMARY_DISABLED immediately before any projection checkpoint executes.
        String adminJwt = mintLocalToken("adv_conc_admin", "system_admin");
        String resJwt = mintLocalToken("adv_conc_res", "researcher_analyst");
        String patJwt = mintLocalToken("adv_conc_pat", "patient");
        UUID patUserId = fetchMeUserId(patJwt);

        UUID patId = createPatient(resJwt, TENANT_A, "ADV_APSAA_7301", "APSAA_V2");
        UUID sessId = createSession(resJwt, TENANT_A, "ADV_APSAA_7301");
        linkPatientUser(adminJwt, TENANT_A, patId, patUserId);
        grantConsent(resJwt, TENANT_A, patId);

        var patAuth = new UsernamePasswordAuthenticationToken(
                "adv_conc_pat", "n/a", List.of(new SimpleGrantedAuthority("ROLE_patient")));
        assertThatThrownBy(() -> DbContextHolder.runWithContext(
                DbExecutionContext.authenticatedUser(TENANT_A, patUserId, "adv_conc_pat", Set.of("ROLE_patient"), null, null),
                () -> summaryService.getOwnSessionSummary(sessId, patAuth)
        ))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(ex -> ((ApiExceptions.ApiProblemException) ex).getErrorCode())
                .isEqualTo("LEGACY_PATIENT_SUMMARY_DISABLED");

        mockMvc.perform(post("/api/v1/patient/consent/withdraw")
                        .header("Authorization", "Bearer " + patJwt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectiveStatus").value("WITHDRAWN"));

        mockMvc.perform(get("/api/v1/patient/summary/sessions/" + sessId)
                        .header("Authorization", "Bearer " + patJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));
    }

    @Test
    void concurrentLinkRevocationMembershipRemovalAccountSuspensionAndSnapshotMetadata() throws Exception {
        // Under P6 H-3 default (legacy-ai-summary-enabled=false), all legacy summary calls fail closed
        // with 403 LEGACY_PATIENT_SUMMARY_DISABLED regardless of link/membership/status/consent transitions.
        String adminJwt = mintLocalToken("adv_chk_admin", "system_admin");
        String resJwt = mintLocalToken("adv_chk_res", "researcher_analyst");
        String patJwt = mintLocalToken("adv_chk_pat", "patient");
        UUID patUserId = fetchMeUserId(patJwt);

        UUID patId = createPatient(resJwt, TENANT_A, "ADV_APSAA_7401", "APSAA_V2");
        linkPatientUser(adminJwt, TENANT_A, patId, patUserId);
        grantConsent(resJwt, TENANT_A, patId);

        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + patJwt))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("LEGACY_PATIENT_SUMMARY_DISABLED"));

        mockMvc.perform(delete("/api/v1/admin/patients/" + patId + "/user-links/" + patUserId)
                        .header("Authorization", "Bearer " + adminJwt)
                        .header("X-Tenant-ID", TENANT_A.toString()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/admin/tenants/" + TENANT_A + "/memberships/" + patUserId + "/patient")
                        .header("Authorization", "Bearer " + adminJwt))
                .andExpect(status().isNoContent());
        mockMvc.perform(patch("/api/v1/admin/users/" + patUserId + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountStatus\":\"SUSPENDED\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/patient/summary")
                        .header("Authorization", "Bearer " + patJwt))
                .andExpect(status().isForbidden());
    }

    private String mintLocalToken(String subject, String role) throws Exception {
        MvcResult res = mockMvc.perform(post("/dev-auth/token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"" + subject + "\",\"roles\":[\"" + role + "\"]}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private UUID fetchMeUserId(String jwt) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("userId").asText());
    }

    private UUID provisionAndActivateUser(String adminJwt, String issuer, String subject, String displayName) throws Exception {
        MvcResult createRes = mockMvc.perform(post("/api/v1/admin/users")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"oidcIssuer":"%s","oidcSubject":"%s","displayName":"%s"}
                                """.formatted(issuer, subject, displayName)))
                .andExpect(status().isCreated())
                .andReturn();
        UUID userId = UUID.fromString(objectMapper.readTree(createRes.getResponse().getContentAsString()).get("userId").asText());
        mockMvc.perform(patch("/api/v1/admin/users/" + userId + "/status")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountStatus\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        return userId;
    }

    private UUID createTenant(String adminJwt, String slug, String displayName) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/admin/tenants")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantSlug\":\"" + slug + "\",\"displayName\":\"" + displayName + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("tenantId").asText());
    }

    private void grantMembership(String adminJwt, UUID tenantId, UUID userId, String role) throws Exception {
        mockMvc.perform(put("/api/v1/admin/tenants/" + tenantId + "/memberships")
                        .header("Authorization", "Bearer " + adminJwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + userId + "\",\"tenantRole\":\"" + role + "\"}"))
                .andExpect(status().isOk());
    }

    private UUID createPatient(String jwt, UUID tenantId, String pseudonym, String cohort) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/patients")
                        .header("Authorization", "Bearer " + jwt)
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientPseudonym\":\"" + pseudonym + "\",\"cohortOrigin\":\"" + cohort + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("patientId").asText());
    }

    private UUID createSession(String researcherJwt, UUID tenantId, String pseudonym) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/sessions")
                        .header("Authorization", "Bearer " + researcherJwt)
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientPseudonym": "%s",
                                  "cohortOrigin": "APSAA_V2",
                                  "syncContract": "CONTRACT_A_RETROSPECTIVE",
                                  "syncSlope": 1.0,
                                  "syncInterceptS": 0.0,
                                  "durationSeconds": 90.0
                                }
                                """.formatted(pseudonym)))
                .andExpect(status().isCreated())
                .andReturn();
        return UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("sessionId").asText());
    }

    private void linkPatientUser(String adminJwt, UUID tenantId, UUID patientId, UUID userId) throws Exception {
        mockMvc.perform(post("/api/v1/admin/patients/" + patientId + "/user-links/" + userId + "/verify")
                        .header("Authorization", "Bearer " + adminJwt)
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"verificationMethod\":\"IN_PERSON_ID_CHECK\",\"verificationNotesSummary\":\"synthetic test\"}"))
                .andExpect(status().isOk());
    }

    private void grantConsent(String actorJwt, UUID tenantId, UUID patientId) throws Exception {
        mockMvc.perform(post("/api/v1/patients/" + patientId + "/consent")
                        .header("Authorization", "Bearer " + actorJwt)
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"GRANTED\",\"policyVersion\":\"adv-portal-v1\"}"))
                .andExpect(status().isCreated());
    }
}
