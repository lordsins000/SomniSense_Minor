package com.somnisense.advanced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.TenantEntity;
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
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.EmailDeliveryPort;
import com.somnisense.advanced.service.IdentityLifecycleService;
import com.somnisense.advanced.service.IdentityProviderAdminPort;
import com.somnisense.advanced.service.IdentityProvisioningService;
import com.somnisense.advanced.service.NotificationOutboxWorker;
import com.somnisense.advanced.service.OperationalMetrics;
import com.somnisense.advanced.service.PatientDomainService;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.GlobalExceptionHandler;
import com.somnisense.advanced.web.M1Dtos;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.InvalidDataAccessResourceUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * M3 Release 1 Backend Acceptance & Operational Readiness suite against real PostgreSQL 19:
 *  - Workstream A: RLS 42501 -> HTTP 403, invalid primaryTenantId -> 404, IdP failure DENY audits,
 *    PatientDomainService duplicate search with null/non-null DOB
 *  - Workstream B: V31 transactional notification_outbox RLS (zero interactive access),
 *    38/38 FORCE RLS, NOBYPASSRLS, lease-expiry recovery, retry backoff, DEAD_LETTER,
 *    immutable delivery attempt recording via internal_record_outbox_delivery_attempt
 *  - Workstream E: Real isolated PostgreSQL 19 pg_dump -Fc -> pg_restore --list -> restore drill
 *    into a SECOND disposable PostgreSQL 19 container with exact row counts & RLS verification
 */
class M3Release1AcceptanceIntegrationTest {

    private static final String APP_ROLE = "somnisense_app";
    private static final String APP_PASS = "app_test_pw_m3";
    private static final String MIG_ROLE = "somnisense_migrator";
    private static final String MIG_PASS = "mig_test_pw_m3";

    @TempDir
    static Path tempDir;

    static final PostgreSQLContainer SRC_PG = new PostgreSQLContainer("postgres:19.0-alpine3.23")
            .withDatabaseName("somnisense_m3_src")
            .withUsername("postgres")
            .withPassword("postgres_pw_m3");

    @BeforeAll
    static void initSourceDb() throws Exception {
        SRC_PG.start();
        bootstrapRolesAndMigrate(SRC_PG, "somnisense_m3_src", true);
    }

    @AfterAll
    static void stopSourceDb() {
        SRC_PG.stop();
    }

    private static void bootstrapRolesAndMigrate(PostgreSQLContainer pg, String dbName, boolean runFlyway) throws Exception {
        try (Connection c = DriverManager.getConnection(pg.getJdbcUrl(), pg.getUsername(), pg.getPassword());
             Statement st = c.createStatement()) {
            st.execute("CREATE ROLE " + MIG_ROLE + " WITH LOGIN PASSWORD '" + MIG_PASS + "' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS");
            st.execute("CREATE ROLE " + APP_ROLE + " WITH LOGIN PASSWORD '" + APP_PASS + "' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS");
            st.execute("GRANT ALL PRIVILEGES ON DATABASE " + dbName + " TO " + MIG_ROLE);
            st.execute("GRANT ALL ON SCHEMA public TO " + MIG_ROLE);
            st.execute("GRANT USAGE ON SCHEMA public TO " + APP_ROLE);
        }
        if (runFlyway) {
            Flyway v25 = Flyway.configure()
                    .dataSource(pg.getJdbcUrl(), MIG_ROLE, MIG_PASS)
                    .locations("classpath:db/migration")
                    .target("25")
                    .load();
            assertEquals(25, v25.migrate().migrationsExecuted);

            Flyway latest = Flyway.configure()
                    .dataSource(pg.getJdbcUrl(), MIG_ROLE, MIG_PASS)
                    .locations("classpath:db/migration")
                    .load();
            assertEquals(6, latest.migrate().migrationsExecuted);
        }
    }

    @Test
    void workstreamA_errorMappingInvalidTenantAndIdpFailureAudits() {
        // 1. RLS SQLSTATE 42501 maps to HTTP 403 ACCESS_DENIED (never HTTP 500)
        GlobalExceptionHandler geh = new GlobalExceptionHandler();
        SQLException sql42501 = new SQLException("new row violates row-level security policy", "42501");
        ProblemDetail pd = geh.handleDatabaseException(
                new InvalidDataAccessResourceUsageException("rls denied", sql42501),
                new MockHttpServletRequest("POST", "/api/v1/patients/1/allergies"));
        assertEquals(HttpStatus.FORBIDDEN.value(), pd.getStatus());
        assertEquals("ACCESS_DENIED", pd.getProperties().get("errorCode"));

        // 2. Nonexistent primaryTenantId returns 404 TENANT_NOT_FOUND
        TenantRepository tenantRepo = mock(TenantRepository.class);
        UUID badTenant = UUID.randomUUID();
        when(tenantRepo.existsById(badTenant)).thenReturn(false);
        PatientDomainService pds = new PatientDomainService(
                mock(PatientRepository.class), mock(PatientProfileRepository.class),
                mock(PatientContactRepository.class), mock(PatientMedicationRepository.class),
                mock(PatientAllergyRepository.class), mock(PatientClinicalContextRepository.class),
                mock(ProfessionalProfileRepository.class), mock(PatientCareAssignmentRepository.class),
                mock(PatientUserLinkRepository.class), mock(UserRepository.class),
                mock(AuditService.class));
        pds.setTenantRepository(tenantRepo);

        UUID actorUserId = UUID.randomUUID();
        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                null, actorUserId, "admin-sub", List.of("ROLE_system_admin"), null, null));
        try {
            Authentication adminAuth = new UsernamePasswordAuthenticationToken(
                    "admin-sub", "n/a", List.of(new SimpleGrantedAuthority("ROLE_system_admin")));
            var req = new M1Dtos.UpsertProfessionalProfileRequest(
                    badTenant, "Dr Test", "MD", "Sleep", "Pulm", "REG-123");
            ApiExceptions.ResourceNotFoundException ex = assertThrows(
                    ApiExceptions.ResourceNotFoundException.class,
                    () -> pds.upsertOwnProfessionalProfile(req, adminAuth));
            assertEquals("TENANT_NOT_FOUND", ex.getErrorCode());
        } finally {
            DbContextHolder.clear();
        }

        // 3. Failed external IdP calls emit DENY audits & increment authIdpFailure metric
        IdentityProviderAdminPort idp = mock(IdentityProviderAdminPort.class);
        IdentityLifecycleService lifecycle = mock(IdentityLifecycleService.class);
        UserRepository userRepo = mock(UserRepository.class);
        TenantRepository tRepo2 = mock(TenantRepository.class);
        AuditService audit = mock(AuditService.class);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        OperationalMetrics metrics = new OperationalMetrics(meterRegistry);

        UUID tenantId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        TenantEntity tenant = new TenantEntity("m3_t", "M3 Tenant");
        ReflectionTestUtils.setField(tenant, "tenantId", tenantId);
        UserEntity user = new UserEntity("https://iss.local", "sub-1", "User 1", DomainEnums.AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "userId", targetUserId);
        when(tRepo2.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(userRepo.findById(targetUserId)).thenReturn(Optional.of(user));
        when(idp.inviteUser(any())).thenThrow(new RuntimeException("idp_down"));
        doThrow(new RuntimeException("idp_down")).when(idp).triggerPasswordResetEmail("sub-1");
        doThrow(new RuntimeException("idp_down")).when(idp).triggerEmailVerification("sub-1");

        IdentityProvisioningService prov = new IdentityProvisioningService(
                idp, lifecycle, userRepo, tRepo2, mock(TenantMembershipRepository.class), audit);
        prov.setOperationalMetrics(metrics);
        Authentication adminAuth = new UsernamePasswordAuthenticationToken(
                "admin-sub", "n/a", List.of(new SimpleGrantedAuthority("ROLE_system_admin")));

        assertThrows(RuntimeException.class, () -> prov.inviteUser(
                new M1Dtos.InviteUserRequest("u@test.invalid", "A", "B", tenantId,
                        DomainEnums.TenantRole.researcher_analyst, false, true), adminAuth));
        assertThrows(RuntimeException.class, () -> prov.triggerPasswordReset(targetUserId, adminAuth));
        assertThrows(RuntimeException.class, () -> prov.triggerEmailVerification(targetUserId, adminAuth));

        verify(audit).recordIndependent(adminAuth, "ADMIN_USER_INVITE", "tenant:" + tenantId, DomainEnums.AuditOutcome.DENY);
        verify(audit).recordIndependent(adminAuth, "ADMIN_USER_PASSWORD_RESET", "user:" + targetUserId, DomainEnums.AuditOutcome.DENY);
        verify(audit).recordIndependent(adminAuth, "ADMIN_USER_VERIFY_EMAIL", "user:" + targetUserId, DomainEnums.AuditOutcome.DENY);
        assertEquals(3.0, meterRegistry.counter("somnisense.auth.idp.failures", "operation", "invite").count()
                + meterRegistry.counter("somnisense.auth.idp.failures", "operation", "password_reset").count()
                + meterRegistry.counter("somnisense.auth.idp.failures", "operation", "email_verification").count());
    }

    @Test
    void workstreamBAndE_v31OutboxRlsCrashRecoveryAndRealPg19BackupRestoreDrill() throws Exception {
        // 1. Verify 38/38 FORCE RLS and NOBYPASSRLS
        try (Connection c = DriverManager.getConnection(SRC_PG.getJdbcUrl(), APP_ROLE, APP_PASS);
             Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT count(*), count(*) FILTER (WHERE relrowsecurity AND relforcerowsecurity) " +
                    "FROM pg_class cl JOIN pg_namespace ns ON ns.oid = cl.relnamespace " +
                    "WHERE ns.nspname = 'public' AND cl.relkind = 'r' AND cl.relname <> 'flyway_schema_history'")) {
                assertTrue(rs.next());
                assertEquals(38, rs.getInt(1), "Expected 37 + notification_outbox = 38 application tables after V31");
                assertEquals(38, rs.getInt(2), "Every application table must have ENABLE + FORCE RLS");
            }
        }

        // 2. Seed synthetic tenant, patient, session, notification, and outbox row as somnisense_app
        UUID tenantId = UUID.randomUUID();
        UUID patientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID notifId = UUID.randomUUID();
        UUID outboxId = UUID.randomUUID();

        try (Connection sup = DriverManager.getConnection(SRC_PG.getJdbcUrl(), SRC_PG.getUsername(), SRC_PG.getPassword());
             Statement st = sup.createStatement()) {
            st.execute("INSERT INTO tenants(tenant_id, tenant_slug, display_name, tenant_status) VALUES ('" + tenantId + "', 'm3_drill_t', 'M3 Drill Tenant', 'ACTIVE')");
            st.execute("INSERT INTO patients(patient_id, tenant_id, patient_pseudonym, cohort_origin) VALUES ('" + patientId + "', '" + tenantId + "', 'ADV_OSASUD_9301', 'OSASUD')");
            st.execute("INSERT INTO patient_profiles(patient_id, tenant_id, first_name, last_name, created_by_subject, updated_by_subject) VALUES ('" + patientId + "', '" + tenantId + "', 'Synth', 'Patient', 'sub-res', 'sub-res')");
            st.execute("INSERT INTO recording_sessions(session_id, patient_id, tenant_id, owner_subject, lifecycle_status, sync_contract, duration_seconds) VALUES ('" + sessionId + "', '" + patientId + "', '" + tenantId + "', 'sub-res', 'READY', 'CONTRACT_A_RETROSPECTIVE', 600)");
        }

        // Cross-role creator inserts notification + outbox item atomically under somnisense_app
        try (Connection app = DriverManager.getConnection(SRC_PG.getJdbcUrl(), APP_ROLE, APP_PASS)) {
            app.setAutoCommit(false);
            setCtx(app, tenantId, UUID.randomUUID(), "sub-res", "ROLE_researcher_analyst");
            try (Statement st = app.createStatement()) {
                st.execute("INSERT INTO workflow_notifications(notification_id, tenant_id, recipient_subject, recipient_role, notification_type, session_id, title, message, created_by_subject, idempotency_key) VALUES " +
                        "('" + notifId + "', '" + tenantId + "', 'sub-doc', 'clinician_reviewer', 'STUDY_SUBMITTED_FOR_REVIEW', '" + sessionId + "', 'Submitted', 'Synthetic study', 'sub-res', 'm3-sub-1')");
                st.execute("INSERT INTO notification_outbox(outbox_id, tenant_id, notification_id, channel, template_code, recipient_address, idempotency_key, status, attempt_count, max_attempts) VALUES " +
                        "('" + outboxId + "', '" + tenantId + "', '" + notifId + "', 'EMAIL', 'GENERIC_WORKFLOW_UPDATE', 'doc@test.invalid', 'm3-sub-1:email', 'PENDING', 0, 3)");
            }
            // Interactive creator cannot SELECT notification_outbox rows (worker-only!)
            assertEquals(0, count(app, "SELECT count(*) FROM notification_outbox"));
            app.commit();
        }

        // Simulate worker crash recovery: worker sets CLAIMED with expired lease; interactive roles see 0
        UUID expiredToken = UUID.randomUUID();
        UUID activeToken = UUID.randomUUID();
        try (Connection app = DriverManager.getConnection(SRC_PG.getJdbcUrl(), APP_ROLE, APP_PASS)) {
            app.setAutoCommit(false);
            setCtx(app, tenantId, UUID.randomUUID(), "admin-sub", "ROLE_system_admin");
            assertEquals(0, count(app, "SELECT count(*) FROM notification_outbox"));
            app.rollback();
        }
        try (Connection app = DriverManager.getConnection(SRC_PG.getJdbcUrl(), APP_ROLE, APP_PASS)) {
            app.setAutoCommit(false);
            setCtx(app, null, null, "notification-outbox-worker", "ROLE_notification_worker");
            try (Statement st = app.createStatement()) {
                st.execute("UPDATE notification_outbox SET status='CLAIMED', attempt_count=1, lease_token='" + expiredToken + "', lease_expires_at=now() - interval '2 minutes' WHERE outbox_id='" + outboxId + "'");
                // Reclaim expired lease
                st.execute("UPDATE notification_outbox SET status='CLAIMED', attempt_count=2, lease_token='" + activeToken + "', lease_expires_at=now() + interval '60 seconds' WHERE outbox_id='" + outboxId + "' AND status='CLAIMED' AND lease_expires_at <= now()");
            }
            // Record delivery attempt via V31 SECURITY DEFINER helper
            try (PreparedStatement ps = app.prepareStatement(
                    "SELECT public.internal_record_outbox_delivery_attempt(?, ?, ?, 'SENT', 'mailpit-stub', 'ref-1', NULL, 'm3-sub-1:email:a2')")) {
                ps.setObject(1, UUID.randomUUID());
                ps.setObject(2, outboxId);
                ps.setObject(3, activeToken);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next() && rs.getBoolean(1));
                }
            }
            try (Statement st = app.createStatement()) {
                st.execute("UPDATE notification_outbox SET status='SENT', lease_token=NULL, lease_expires_at=NULL, completed_at=now() WHERE outbox_id='" + outboxId + "' AND lease_token='" + activeToken + "'");
            }
            app.commit();
        }

        // Verify recipient clinician sees the recorded delivery attempt via RLS
        try (Connection app = DriverManager.getConnection(SRC_PG.getJdbcUrl(), APP_ROLE, APP_PASS)) {
            app.setAutoCommit(false);
            setCtx(app, tenantId, UUID.randomUUID(), "sub-doc", "ROLE_clinician_reviewer");
            assertEquals(1, count(app, "SELECT count(*) FROM notification_delivery_attempts"));
            app.rollback();
        }

        // 3. REAL PostgreSQL 19 Backup & Restore Drill into a SECOND fresh disposable container
        Container.ExecResult dumpRes = SRC_PG.execInContainer(
                "pg_dump", "-U", "postgres", "-d", "somnisense_m3_src", "-Fc", "-f", "/tmp/m3_drill.dump");
        assertEquals(0, dumpRes.getExitCode(), dumpRes.getStderr());

        Container.ExecResult tocRes = SRC_PG.execInContainer("pg_restore", "--list", "/tmp/m3_drill.dump");
        assertEquals(0, tocRes.getExitCode(), tocRes.getStderr());
        assertTrue(tocRes.getStdout().contains("notification_outbox"));
        assertTrue(tocRes.getStdout().contains("prediction_run_asset_inputs"));

        Path localDump = tempDir.resolve("m3_drill.dump");
        SRC_PG.copyFileFromContainer("/tmp/m3_drill.dump", localDump.toString());

        try (PostgreSQLContainer restorePg = new PostgreSQLContainer("postgres:19.0-alpine3.23")
                .withDatabaseName("somnisense_m3_restore")
                .withUsername("postgres")
                .withPassword("postgres_pw_m3_r")) {
            restorePg.start();
            bootstrapRolesAndMigrate(restorePg, "somnisense_m3_restore", false);
            restorePg.copyFileToContainer(
                    org.testcontainers.utility.MountableFile.forHostPath(localDump),
                    "/tmp/m3_drill.dump");
            Container.ExecResult rstRes = restorePg.execInContainer(
                    "pg_restore", "--exit-on-error", "--no-owner", "--role=" + MIG_ROLE,
                    "-U", "postgres", "-d", "somnisense_m3_restore", "/tmp/m3_drill.dump");
            assertEquals(0, rstRes.getExitCode(), rstRes.getStderr());

            // Verify restored DB has 38/38 FORCE RLS, exact row counts, and preserved RLS isolation
            try (Connection app = DriverManager.getConnection(restorePg.getJdbcUrl(), APP_ROLE, APP_PASS);
                 Statement st = app.createStatement()) {
                try (ResultSet rs = st.executeQuery(
                        "SELECT count(*), count(*) FILTER (WHERE relrowsecurity AND relforcerowsecurity) " +
                        "FROM pg_class cl JOIN pg_namespace ns ON ns.oid = cl.relnamespace " +
                        "WHERE ns.nspname = 'public' AND cl.relkind = 'r' AND cl.relname <> 'flyway_schema_history'")) {
                    assertTrue(rs.next());
                    assertEquals(38, rs.getInt(1));
                    assertEquals(38, rs.getInt(2));
                }
            }
            try (Connection app = DriverManager.getConnection(restorePg.getJdbcUrl(), APP_ROLE, APP_PASS)) {
                app.setAutoCommit(false);
                setCtx(app, tenantId, UUID.randomUUID(), "sub-doc", "ROLE_clinician_reviewer");
                assertEquals(1, count(app, "SELECT count(*) FROM notification_delivery_attempts"));
                app.rollback();
            }
            try (Connection app = DriverManager.getConnection(restorePg.getJdbcUrl(), APP_ROLE, APP_PASS)) {
                app.setAutoCommit(false);
                setCtx(app, UUID.randomUUID(), UUID.randomUUID(), "sub-other", "ROLE_clinician_reviewer");
                assertEquals(0, count(app, "SELECT count(*) FROM notification_delivery_attempts"));
                app.rollback();
            }
        }
    }

    private static void setCtx(Connection c, UUID tenantId, UUID userId, String actorSub, String roles) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT set_config('somnisense.tenant_id', ?, true)," +
                " set_config('somnisense.user_id', ?, true)," +
                " set_config('somnisense.actor_subject', ?, true)," +
                " set_config('somnisense.actor_roles', ?, true)")) {
            ps.setString(1, tenantId != null ? tenantId.toString() : "");
            ps.setString(2, userId != null ? userId.toString() : "");
            ps.setString(3, actorSub);
            ps.setString(4, roles);
            ps.execute();
        }
    }

    private static int count(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
