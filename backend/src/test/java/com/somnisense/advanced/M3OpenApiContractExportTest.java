package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Generates and validates the static versioned OpenAPI v1 contract from live Spring MVC controllers.
 * Production keeps springdoc.api-docs.enabled=false.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class M3OpenApiContractExportTest {

    @TempDir
    static Path tempStorageRoot;

    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:19.0-alpine3.23")
            .withDatabaseName("somnisense_openapi_test")
            .withUsername("somnisense_pg_admin")
            .withPassword("m3_openapi_admin_pwd");

    @BeforeAll
    static void startPostgres() throws Exception {
        postgres.start();
        try (Connection conn = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             Statement st = conn.createStatement()) {
            st.execute("CREATE ROLE somnisense_migrator WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT PASSWORD 'm3_oa_mig_pwd'");
            st.execute("CREATE ROLE somnisense_app WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT PASSWORD 'm3_oa_app_pwd'");
            st.execute("REVOKE CREATE ON SCHEMA public FROM PUBLIC");
            st.execute("REVOKE ALL ON DATABASE somnisense_openapi_test FROM PUBLIC");
            st.execute("ALTER DATABASE somnisense_openapi_test OWNER TO somnisense_migrator");
            st.execute("ALTER SCHEMA public OWNER TO somnisense_migrator");
            st.execute("GRANT CONNECT ON DATABASE somnisense_openapi_test TO somnisense_migrator, somnisense_app");
            st.execute("GRANT USAGE, CREATE ON SCHEMA public TO somnisense_migrator");
            st.execute("GRANT USAGE ON SCHEMA public TO somnisense_app");
        }
    }

    @AfterAll
    static void stopPostgres() {
        postgres.stop();
    }

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry reg) {
        reg.add("spring.datasource.url", postgres::getJdbcUrl);
        reg.add("spring.datasource.username", () -> "somnisense_app");
        reg.add("spring.datasource.password", () -> "m3_oa_app_pwd");
        reg.add("spring.flyway.enabled", () -> "true");
        reg.add("spring.flyway.user", () -> "somnisense_migrator");
        reg.add("spring.flyway.password", () -> "m3_oa_mig_pwd");
        reg.add("springdoc.api-docs.enabled", () -> "true");
        reg.add("springdoc.swagger-ui.enabled", () -> "false");
        reg.add("somnisense.storage.root", () -> tempStorageRoot.toAbsolutePath().toString());
        reg.add("somnisense.security.local-dev-auth-enabled", () -> "false");
        reg.add("somnisense.security.local-jwt-secret", () -> "m3-openapi-local-jwt-secret-0123456789abcdef0123456789");
        reg.add("somnisense.inference.enabled", () -> "false");
        reg.add("somnisense.simulator.enabled", () -> "false");
        reg.add("somnisense.email.provider", () -> "disabled");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void exportsAndValidatesCanonicalV1OpenApiContract() throws Exception {
        MvcResult res = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        String rawJson = res.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(rawJson);

        assertThat(root.path("openapi").asString()).startsWith("3.");
        assertThat(root.path("info").path("version").asString()).isEqualTo("v1");
        assertThat(root.path("info").path("description").asString())
                .contains("NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY")
                .contains("__Host-SOMNISENSE_SESSION")
                .contains("X-XSRF-TOKEN");

        JsonNode paths = root.path("paths");
        assertThat(paths.has("/api/v1/admin/patients/{patientId}/user-links/{userId}/verify")).isTrue();
        assertThat(paths.path("/api/v1/admin/patients/{patientId}/user-links/{userId}/verify").has("post")).isTrue();
        assertThat(paths.has("/api/v1/notifications/{notificationId}/deliveries")).isTrue();
        assertThat(paths.has("/api/v1/patients/duplicates/search")).isTrue();
        assertThat(paths.has("/api/v1/clinical/queue")).isTrue();
        assertThat(paths.has("/api/v1/patient/reports")).isTrue();
        assertThat(paths.size()).isGreaterThanOrEqualTo(40);

        // Security hygiene: never emit secrets, local drive paths, or raw tokens in the static contract
        assertThat(rawJson)
                .doesNotContain("m3_oa_app_pwd")
                .doesNotContain("m3_oa_mig_pwd")
                .doesNotContain("m3-openapi-local-jwt-secret")
                .doesNotContain("I:\\")
                .doesNotContain("C:\\Users\\");

        // Resolve deterministically from Maven basedir (backend/) -> repo root docs/architecture/openapi
        Path baseDir = Path.of(System.getProperty("basedir", ".")).toAbsolutePath().normalize();
        Path repoDocs = baseDir.getParent().resolve("docs");
        assertThat(Files.isDirectory(repoDocs)).as("Expected repo docs/ directory at %s", repoDocs).isTrue();
        Path outDir = repoDocs.resolve("architecture").resolve("openapi");
        Files.createDirectories(outDir);
        Path outFile = outDir.resolve("somnisense-v1-openapi.json");
        String pretty = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(root) + "\n";
        Files.writeString(outFile, pretty, StandardCharsets.UTF_8);
        assertThat(Files.size(outFile)).isGreaterThan(10_000L);
    }
}
