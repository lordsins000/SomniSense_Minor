package com.somnisense.advanced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Real PostgreSQL 19 verification for M2 forward-only migration V30:
 *  - Clean V25 -> V30 upgrade path
 *  - 37/37 FORCE RLS tables and NOBYPASSRLS runtime role
 *  - Pinned mapping provenance columns on immutable prediction_run_asset_inputs
 *  - workflow_notifications idempotency_key uniqueness
 *  - Append-only notification_delivery_attempts (no UPDATE/DELETE, zero system_admin, tenant isolation)
 *  - Synthetic data only
 */
class M2SchemaAndNotificationDeliveryIntegrationTest {

    private static final String APP_ROLE = "somnisense_app";
    private static final String APP_PASS = "app_test_pw_m2";
    private static final String MIG_ROLE = "somnisense_migrator";
    private static final String MIG_PASS = "mig_test_pw_m2";

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19.0-alpine3.23")
            .withDatabaseName("somnisense_m2_test")
            .withUsername("postgres")
            .withPassword("postgres_pw_m2");

    @BeforeAll
    static void initRolesAndMigrate() throws Exception {
        POSTGRES.start();
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement st = c.createStatement()) {
            st.execute("CREATE ROLE " + MIG_ROLE + " WITH LOGIN PASSWORD '" + MIG_PASS + "' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS");
            st.execute("CREATE ROLE " + APP_ROLE + " WITH LOGIN PASSWORD '" + APP_PASS + "' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS");
            st.execute("GRANT ALL PRIVILEGES ON DATABASE somnisense_m2_test TO " + MIG_ROLE);
            st.execute("GRANT ALL ON SCHEMA public TO " + MIG_ROLE);
            st.execute("GRANT USAGE ON SCHEMA public TO " + APP_ROLE);
        }

        Flyway v25 = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), MIG_ROLE, MIG_PASS)
                .locations("classpath:db/migration")
                .target("25")
                .load();
        assertEquals(25, v25.migrate().migrationsExecuted);

        Flyway latest = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), MIG_ROLE, MIG_PASS)
                .locations("classpath:db/migration")
                .target("30")
                .load();
        assertEquals(5, latest.migrate().migrationsExecuted);
    }

    @AfterAll
    static void cleanup() {
        POSTGRES.stop();
    }

    @Test
    void schemaHas37ForceRlsTablesAndNonBypassAppRole() throws Exception {
        try (Connection c = appConn(); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT count(*), count(*) FILTER (WHERE relrowsecurity AND relforcerowsecurity) " +
                    "FROM pg_class cl JOIN pg_namespace ns ON ns.oid = cl.relnamespace " +
                    "WHERE ns.nspname = 'public' AND cl.relkind = 'r' AND cl.relname <> 'flyway_schema_history'")) {
                assertTrue(rs.next());
                assertEquals(37, rs.getInt(1), "Expected 36 + 1 = 37 application tables after V30");
                assertEquals(37, rs.getInt(2), "Every application table must have ENABLE + FORCE RLS");
            }
            try (ResultSet rs = st.executeQuery(
                    "SELECT rolsuper, rolbypassrls FROM pg_roles WHERE rolname = 'somnisense_app'")) {
                assertTrue(rs.next());
                assertFalse(rs.getBoolean(1));
                assertFalse(rs.getBoolean(2));
            }
        }
    }

    @Test
    void v30PinsMappingProvenanceAndEnforcesNotificationDeliveryRlsAndIdempotency() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID patientA = UUID.randomUUID();
        UUID sessionA = UUID.randomUUID();
        UUID runA = UUID.randomUUID();
        UUID modelId = null;
        UUID notifA = UUID.randomUUID();
        UUID attemptA = UUID.randomUUID();

        try (Connection sup = superConn()) {
            sup.setAutoCommit(false);
            try (Statement st = sup.createStatement()) {
                st.execute("INSERT INTO tenants(tenant_id, tenant_slug, display_name, tenant_status) VALUES " +
                        "('" + tenantA + "', 'm2_t_a', 'Tenant A', 'ACTIVE')," +
                        "('" + tenantB + "', 'm2_t_b', 'Tenant B', 'ACTIVE')");
                st.execute("INSERT INTO patients(patient_id, tenant_id, patient_pseudonym, cohort_origin) VALUES " +
                        "('" + patientA + "', '" + tenantA + "', 'ADV_OSASUD_9201', 'OSASUD')");
                st.execute("INSERT INTO recording_sessions(session_id, patient_id, tenant_id, owner_subject, lifecycle_status, sync_contract, duration_seconds) VALUES " +
                        "('" + sessionA + "', '" + patientA + "', '" + tenantA + "', 'sub-res-a', 'READY', 'CONTRACT_A_RETROSPECTIVE', 600)");
                st.execute("SELECT model_version_id FROM model_versions LIMIT 1");
                try (ResultSet rs = st.getResultSet()) {
                    assertTrue(rs.next());
                    modelId = (UUID) rs.getObject(1);
                }
                st.execute("INSERT INTO prediction_runs(run_id, session_id, model_version_id, job_status, calibration_status, sync_contract_used, operating_regime, qc_rule_profile, apply_quality_safety_rules, hysteresis_config, hard_quality_masked_reasons, idempotency_key) VALUES " +
                        "('" + runA + "', '" + sessionA + "', '" + modelId + "', 'QUEUED', 'CALIBRATED_TRAIN_ONLY', 'CONTRACT_A_RETROSPECTIVE', 'FA_LE_10', 'R6_Composite_Hardened6B', true, '{}'::jsonb, '[]'::jsonb, 'm2-idem-run-a')");
                UUID verId = UUID.randomUUID();
                st.execute("INSERT INTO study_asset_versions(asset_version_id, logical_channel_key, tenant_id, session_id, version_number, is_current, original_filename, detected_format, stream_kind, detection_confidence, mapping_status, validation_status, storage_uri, sha256_hex, byte_size, uploaded_by_subject) VALUES " +
                        "('" + verId + "', 'SPO2_1HZ_CSV', '" + tenantA + "', '" + sessionA + "', 1, true, 'spo2.csv', 'CSV', 'SPO2_1HZ_CSV', 'MANUAL', 'USER_CONFIRMED', 'PASS', 'synthetic/spo2.csv', '" + "a".repeat(64) + "', 120, 'sub-res-a')");
                st.execute("INSERT INTO prediction_run_asset_inputs(input_id, tenant_id, session_id, run_id, stream_kind, asset_source, asset_version_id, version_number, storage_uri, sha256_hex, byte_size, timestamp_column, measurement_column, timezone_override) VALUES " +
                        "('" + UUID.randomUUID() + "', '" + tenantA + "', '" + sessionA + "', '" + runA + "', 'SPO2_1HZ_CSV', 'STUDY_ASSET_VERSIONS', '" + verId + "', 1, 'synthetic/spo2.csv', '" + "a".repeat(64) + "', 120, 'elapsed_s', 'sat_pct', 'UTC')");
                st.execute("INSERT INTO workflow_notifications(notification_id, tenant_id, recipient_subject, recipient_role, notification_type, session_id, title, message, created_by_subject, idempotency_key) VALUES " +
                        "('" + notifA + "', '" + tenantA + "', 'sub-doc-a', 'clinician_reviewer', 'STUDY_SUBMITTED_FOR_REVIEW', '" + sessionA + "', 'Submitted', 'Synthetic study ready', 'sub-res-a', 'idem-sub-1')");
                st.execute("INSERT INTO notification_delivery_attempts(attempt_id, notification_id, tenant_id, channel, delivery_status, provider, provider_message_ref, idempotency_key) VALUES " +
                        "('" + attemptA + "', '" + notifA + "', '" + tenantA + "', 'IN_APP', 'SENT', 'in_app', '" + notifA + "', 'idem-sub-1:in_app')");
            }
            sup.commit();
        }

        // Cross-role emit & delivery attempt INSERT as somnisense_app (NOT superConn!) must succeed (B-1 / High #1)
        UUID crossRoleNotif = UUID.randomUUID();
        UUID crossRoleAttempt = UUID.randomUUID();
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, UUID.randomUUID(), "sub-res-a", "ROLE_researcher_analyst");
            try (Statement st = app.createStatement()) {
                st.execute("INSERT INTO workflow_notifications(notification_id, tenant_id, recipient_subject, recipient_role, notification_type, session_id, title, message, created_by_subject, idempotency_key) VALUES " +
                        "('" + crossRoleNotif + "', '" + tenantA + "', 'sub-doc-a', 'clinician_reviewer', 'STUDY_SUBMITTED_FOR_REVIEW', '" + sessionA + "', 'Cross', 'Cross role', 'sub-res-a', 'idem-cross-1')");
                st.execute("INSERT INTO notification_delivery_attempts(attempt_id, notification_id, tenant_id, channel, delivery_status, provider, provider_message_ref, idempotency_key) VALUES " +
                        "('" + crossRoleAttempt + "', '" + crossRoleNotif + "', '" + tenantA + "', 'IN_APP', 'SENT', 'in_app', '" + crossRoleNotif + "', 'idem-cross-1:in_app')");
            }
            // Creator-scoped SECURITY DEFINER idempotency lookup returns the created notification UUID
            try (PreparedStatement ps = app.prepareStatement(
                    "SELECT public.internal_find_notification_id_by_idem('idem-cross-1')")) {
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(crossRoleNotif, rs.getObject(1));
                }
            }
            app.commit();
        }

        // Duplicate idempotency_key within same tenant fails
        try (Connection sup = superConn()) {
            assertThrows(SQLException.class, () -> {
                try (Statement st = sup.createStatement()) {
                    st.execute("INSERT INTO workflow_notifications(notification_id, tenant_id, recipient_subject, recipient_role, notification_type, session_id, title, message, created_by_subject, idempotency_key) VALUES " +
                            "('" + UUID.randomUUID() + "', '" + tenantA + "', 'sub-doc-a', 'clinician_reviewer', 'STUDY_SUBMITTED_FOR_REVIEW', '" + sessionA + "', 'Dup', 'Dup', 'sub-res-a', 'idem-sub-1')");
                }
            });
            // workflow_notifications.idempotency_key is protected by immutability trigger (Med #2)
            assertThrows(SQLException.class, () -> {
                try (Statement st = sup.createStatement()) {
                    st.execute("UPDATE workflow_notifications SET idempotency_key = 'tampered' WHERE notification_id = '" + notifA + "'");
                }
            });
            // Duplicate (tenant_id, channel, idempotency_key) fails on notification_delivery_attempts
            assertThrows(SQLException.class, () -> {
                try (Statement st = sup.createStatement()) {
                    st.execute("INSERT INTO notification_delivery_attempts(attempt_id, notification_id, tenant_id, channel, delivery_status, provider, idempotency_key) VALUES " +
                            "('" + UUID.randomUUID() + "', '" + notifA + "', '" + tenantA + "', 'IN_APP', 'SENT', 'in_app', 'idem-sub-1:in_app')");
                }
            });
            // Append-only trigger blocks UPDATE and DELETE on notification_delivery_attempts
            assertThrows(SQLException.class, () -> {
                try (Statement st = sup.createStatement()) {
                    st.execute("UPDATE notification_delivery_attempts SET delivery_status = 'FAILED' WHERE attempt_id = '" + attemptA + "'");
                }
            });
            assertThrows(SQLException.class, () -> {
                try (Statement st = sup.createStatement()) {
                    st.execute("DELETE FROM notification_delivery_attempts WHERE attempt_id = '" + attemptA + "'");
                }
            });
        }

        // system_admin sees 0 rows on notification_delivery_attempts
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, UUID.randomUUID(), "sub-admin-1", "ROLE_system_admin");
            assertEquals(0, count(app, "SELECT count(*) FROM notification_delivery_attempts"));
            app.rollback();
        }

        // Tenant B researcher sees 0 rows
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantB, UUID.randomUUID(), "sub-res-b", "ROLE_researcher_analyst");
            assertEquals(0, count(app, "SELECT count(*) FROM notification_delivery_attempts"));
            app.rollback();
        }

        // Tenant A clinician sees both recipient notifications, cannot DELETE, and cannot forge a delivery attempt (B-1 / High #1)
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, UUID.randomUUID(), "sub-doc-a", "ROLE_clinician_reviewer");
            assertEquals(2, count(app, "SELECT count(*) FROM notification_delivery_attempts"));
            try (PreparedStatement ps = app.prepareStatement(
                    "SELECT public.internal_find_notification_id_by_idem('idem-cross-1')")) {
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertEquals(null, rs.getObject(1), "Recipient must not resolve creator's idempotency key");
                }
            }
            assertThrows(SQLException.class, () -> {
                try (Statement st = app.createStatement()) {
                    st.execute("INSERT INTO notification_delivery_attempts(attempt_id, notification_id, tenant_id, channel, delivery_status, provider, idempotency_key) VALUES " +
                            "('" + UUID.randomUUID() + "', '" + crossRoleNotif + "', '" + tenantA + "', 'EMAIL', 'SENT', 'forged', 'forged-1')");
                }
            });
            app.rollback();
        }
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, UUID.randomUUID(), "sub-doc-a", "ROLE_clinician_reviewer");
            assertThrows(SQLException.class, () -> {
                try (Statement st = app.createStatement()) {
                    st.execute("DELETE FROM notification_delivery_attempts WHERE attempt_id = '" + attemptA + "'");
                }
            });
            app.rollback();
        }
    }

    private static Connection appConn() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), APP_ROLE, APP_PASS);
    }

    private static Connection superConn() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static void setCtx(Connection c, UUID tenantId, UUID userId, String actorSub, String roles) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT set_config('somnisense.tenant_id', ?, true)," +
                " set_config('somnisense.user_id', ?, true)," +
                " set_config('somnisense.actor_subject', ?, true)," +
                " set_config('somnisense.actor_roles', ?, true)")) {
            ps.setString(1, tenantId.toString());
            ps.setString(2, userId.toString());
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
