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
 * Real PostgreSQL 19 verification for M1 forward-only migrations V26, V27 & V28:
 *  - Clean V1-V28 migration install & V25->V28 upgrade path
 *  - 36/36 FORCE RLS and NOBYPASSRLS runtime role verification
 *  - BLK-05-RLS closure: ROLE_system_admin denied clinical read/write on all 5 clinical tables
 *  - V28 review remediations: ROLE_auth_resolver email sync, clinician eligibility check,
 *    assignment-scoped ROLE_clinician_reviewer RLS, professional credential self-verification block,
 *    patient_user_links explicit provenance & self-link block, NO DELETE grants, merge invariants.
 *  - Synthetic test data only
 */
class M1SecurePlatformFoundationIntegrationTest {

    private static final String APP_ROLE = "somnisense_app";
    private static final String APP_PASS = "app_test_pw_m1";
    private static final String MIG_ROLE = "somnisense_migrator";
    private static final String MIG_PASS = "mig_test_pw_m1";

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19.0-alpine3.23")
            .withDatabaseName("somnisense_m1_test")
            .withUsername("postgres")
            .withPassword("postgres_pw_m1");

    @BeforeAll
    static void initRolesAndMigrate() throws Exception {
        POSTGRES.start();
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement st = c.createStatement()) {
            st.execute("CREATE ROLE " + MIG_ROLE + " WITH LOGIN PASSWORD '" + MIG_PASS + "' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS");
            st.execute("CREATE ROLE " + APP_ROLE + " WITH LOGIN PASSWORD '" + APP_PASS + "' NOSUPERUSER NOCREATEDB NOCREATEROLE NOINHERIT NOBYPASSRLS");
            st.execute("GRANT ALL PRIVILEGES ON DATABASE somnisense_m1_test TO " + MIG_ROLE);
            st.execute("GRANT ALL ON SCHEMA public TO " + MIG_ROLE);
            st.execute("GRANT USAGE ON SCHEMA public TO " + APP_ROLE);
        }

        // Upgrade path verification: migrate to V25 first, then upgrade through V26, V27, V28, V29.
        Flyway v25 = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), MIG_ROLE, MIG_PASS)
                .locations("classpath:db/migration")
                .target("25")
                .load();
        assertEquals(25, v25.migrate().migrationsExecuted);

        Flyway latest = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), MIG_ROLE, MIG_PASS)
                .locations("classpath:db/migration")
                .target("29")
                .load();
        assertEquals(4, latest.migrate().migrationsExecuted);
    }

    @AfterAll
    static void cleanup() {
        POSTGRES.stop();
    }

    @Test
    void schemaHas36ForceRlsTablesAndNonBypassAppRole() throws Exception {
        try (Connection c = appConn(); Statement st = c.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "SELECT count(*), count(*) FILTER (WHERE relrowsecurity AND relforcerowsecurity) " +
                    "FROM pg_class cl JOIN pg_namespace ns ON ns.oid = cl.relnamespace " +
                    "WHERE ns.nspname = 'public' AND cl.relkind = 'r' AND cl.relname <> 'flyway_schema_history'")) {
                assertTrue(rs.next());
                assertEquals(36, rs.getInt(1), "Expected 29 + 7 = 36 application tables after V28");
                assertEquals(36, rs.getInt(2), "Every application table must have ENABLE + FORCE RLS");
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
    void blk05RlsAndV28HardeningEnforceLeastPrivilegeAndInvariants() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID patientA1 = UUID.randomUUID();
        UUID patientA2 = UUID.randomUUID();
        UUID patientB = UUID.randomUUID();
        UUID sessionA1 = UUID.randomUUID();
        UUID sessionB = UUID.randomUUID();
        UUID assetA = UUID.randomUUID();
        UUID qcA = UUID.randomUUID();
        UUID modelId = UUID.randomUUID();
        UUID runA = UUID.randomUUID();
        UUID eventA = UUID.randomUUID();
        UUID adminUser = UUID.randomUUID();
        UUID invitedUser = UUID.randomUUID();
        UUID assignedDoc = UUID.randomUUID();
        UUID unassignedDoc = UUID.randomUUID();
        UUID patientUser = UUID.randomUUID();

        // Seed synthetic fixtures as container superuser (migrator/app are NOBYPASSRLS)
        try (Connection mig = superConn()) {
            mig.setAutoCommit(false);
            try (Statement st = mig.createStatement()) {
                st.execute("INSERT INTO tenants(tenant_id, tenant_slug, display_name, tenant_status) VALUES " +
                        "('" + tenantA + "', 'm1_tenant_a', 'Tenant A', 'ACTIVE')," +
                        "('" + tenantB + "', 'm1_tenant_b', 'Tenant B', 'ACTIVE')");
                st.execute("INSERT INTO users(user_id, oidc_issuer, oidc_subject, display_name, email, email_verified, account_status, idp_provisioning_status) VALUES " +
                        "('" + adminUser + "', 'https://idp.test', 'sub-admin-1', 'Admin One', 'admin1@test.invalid', true, 'ACTIVE', 'LINKED')," +
                        "('" + invitedUser + "', 'https://idp.test', 'sub-invited-1', 'Invited User', 'invited@test.invalid', false, 'PENDING_ACTIVATION', 'INVITED')," +
                        "('" + assignedDoc + "', 'https://idp.test', 'sub-doc-assigned', 'Doc Assigned', 'doc1@test.invalid', true, 'ACTIVE', 'LINKED')," +
                        "('" + unassignedDoc + "', 'https://idp.test', 'sub-doc-unassigned', 'Doc Unassigned', 'doc2@test.invalid', true, 'ACTIVE', 'LINKED')," +
                        "('" + patientUser + "', 'https://idp.test', 'sub-patient-1', 'Patient One', 'p1@test.invalid', true, 'ACTIVE', 'LINKED')");
                st.execute("INSERT INTO tenant_memberships(membership_id, tenant_id, user_id, tenant_role, membership_status) VALUES " +
                        "('" + UUID.randomUUID() + "', '" + tenantA + "', '" + assignedDoc + "', 'clinician_reviewer', 'ACTIVE')," +
                        "('" + UUID.randomUUID() + "', '" + tenantA + "', '" + unassignedDoc + "', 'clinician_reviewer', 'ACTIVE')," +
                        "('" + UUID.randomUUID() + "', '" + tenantA + "', '" + patientUser + "', 'patient', 'ACTIVE')");
                st.execute("INSERT INTO patients(patient_id, tenant_id, patient_pseudonym, cohort_origin) VALUES " +
                        "('" + patientA1 + "', '" + tenantA + "', 'ADV_OSASUD_9001', 'OSASUD')," +
                        "('" + patientA2 + "', '" + tenantA + "', 'ADV_OSASUD_9003', 'OSASUD')," +
                        "('" + patientB + "', '" + tenantB + "', 'ADV_OSASUD_9002', 'OSASUD')");
                st.execute("INSERT INTO patient_user_links(link_id, patient_id, user_id, link_status, verified_by_user_id, verified_by_subject, verification_method, verified_at, verification_notes_summary) VALUES " +
                        "('" + UUID.randomUUID() + "', '" + patientA1 + "', '" + patientUser + "', 'ACTIVE', '" + adminUser + "', 'sub-admin-1', 'IN_PERSON_ID_CHECK', now(), 'Synthetic test verification')");
                st.execute("INSERT INTO recording_sessions(session_id, patient_id, tenant_id, owner_subject, lifecycle_status, sync_contract, duration_seconds) VALUES " +
                        "('" + sessionA1 + "', '" + patientA1 + "', '" + tenantA + "', 'sub-res-a', 'READY', 'CONTRACT_A_RETROSPECTIVE', 600)," +
                        "('" + sessionB + "', '" + patientB + "', '" + tenantB + "', 'sub-res-b', 'READY', 'CONTRACT_A_RETROSPECTIVE', 600)");
                st.execute("INSERT INTO stream_assets(asset_id, session_id, stream_kind, storage_uri, sha256_hex, byte_size, sample_rate_hz) VALUES " +
                        "('" + assetA + "', '" + sessionA1 + "', 'SPO2_1HZ_CSV', 'synthetic/a.csv', '" + "a".repeat(64) + "', 100, 1.0)");
                st.execute("INSERT INTO signal_quality_assessments(qc_id, session_id, qc_schema_version, valid_audio_pct, valid_spo2_pct, clipped_masked_pct, feature_quantiles) VALUES " +
                        "('" + qcA + "', '" + sessionA1 + "', 'phase6b_qc_24_v1', 100.0, 100.0, 0.0, '{}'::jsonb)");
                st.execute("SELECT model_version_id FROM model_versions LIMIT 1");
                try (ResultSet rs = st.getResultSet()) {
                    if (rs.next()) {
                        modelId = (UUID) rs.getObject(1);
                    }
                }
                st.execute("INSERT INTO prediction_runs(run_id, session_id, model_version_id, job_status, calibration_status, sync_contract_used, operating_regime, qc_rule_profile, apply_quality_safety_rules, hysteresis_config, hard_quality_masked_reasons, output_npz_uri, output_npz_sha256, idempotency_key) VALUES " +
                        "('" + runA + "', '" + sessionA1 + "', '" + modelId + "', 'COMPLETED', 'CALIBRATED_TRAIN_ONLY', 'CONTRACT_A_RETROSPECTIVE', 'FA_LE_10', 'R6_Composite_Hardened6B', true, '{}'::jsonb, '[]'::jsonb, 'synthetic/out.npz', '" + "b".repeat(64) + "', 'm1-idem-a')");
                st.execute("INSERT INTO predicted_event_intervals(interval_id, run_id, onset_rel_s, offset_rel_s, peak_prob, mean_prob, used_audio_branch) VALUES " +
                        "('" + eventA + "', '" + runA + "', 10.0, 25.0, 0.9, 0.8, false)");
                st.execute("INSERT INTO patient_profiles(patient_id, tenant_id, hospital_mrn, first_name, last_name, sex, record_status, created_by_subject, updated_by_subject) VALUES " +
                        "('" + patientA1 + "', '" + tenantA + "', 'MRN-1001', 'Alice', 'Synth', 'FEMALE', 'ACTIVE', 'sub-res-a', 'sub-res-a')," +
                        "('" + patientA2 + "', '" + tenantA + "', 'MRN-1002', 'Carol', 'Synth', 'FEMALE', 'ACTIVE', 'sub-res-a', 'sub-res-a')," +
                        "('" + patientB + "', '" + tenantB + "', 'MRN-1001', 'Bob', 'Synth', 'MALE', 'ACTIVE', 'sub-res-b', 'sub-res-b')");
                st.execute("INSERT INTO patient_contacts(patient_id, tenant_id, primary_phone, email, created_by_subject, updated_by_subject) VALUES " +
                        "('" + patientA1 + "', '" + tenantA + "', '+10000000001', 'alice@test.invalid', 'sub-res-a', 'sub-res-a')," +
                        "('" + patientA2 + "', '" + tenantA + "', '+10000000002', 'carol@test.invalid', 'sub-res-a', 'sub-res-a')");
                st.execute("INSERT INTO patient_medications(medication_id, patient_id, tenant_id, medication_name, status, recorded_by_subject, updated_by_subject) VALUES " +
                        "('" + UUID.randomUUID() + "', '" + patientA1 + "', '" + tenantA + "', 'SyntheticMed1', 'ACTIVE', 'sub-res-a', 'sub-res-a')," +
                        "('" + UUID.randomUUID() + "', '" + patientA2 + "', '" + tenantA + "', 'SyntheticMed2', 'ACTIVE', 'sub-res-a', 'sub-res-a')");
                st.execute("INSERT INTO patient_allergies(allergy_id, patient_id, tenant_id, substance, severity, verification_status, recorded_by_subject, updated_by_subject) VALUES " +
                        "('" + UUID.randomUUID() + "', '" + patientA1 + "', '" + tenantA + "', 'SyntheticAllergen1', 'UNKNOWN', 'UNKNOWN', 'sub-res-a', 'sub-res-a')," +
                        "('" + UUID.randomUUID() + "', '" + patientA2 + "', '" + tenantA + "', 'SyntheticAllergen2', 'UNKNOWN', 'UNKNOWN', 'sub-res-a', 'sub-res-a')");
                st.execute("INSERT INTO patient_clinical_context(patient_id, tenant_id, snoring_history, created_by_subject, updated_by_subject) VALUES " +
                        "('" + patientA1 + "', '" + tenantA + "', 'NOT_RECORDED', 'sub-res-a', 'sub-res-a')," +
                        "('" + patientA2 + "', '" + tenantA + "', 'NOT_RECORDED', 'sub-res-a', 'sub-res-a')");
                st.execute("INSERT INTO professional_profiles(user_id, primary_tenant_id, display_name, created_by_subject, updated_by_subject) VALUES " +
                        "('" + adminUser + "', '" + tenantA + "', 'Admin Profile', 'sub-admin-1', 'sub-admin-1')," +
                        "('" + assignedDoc + "', '" + tenantA + "', 'Doc Assigned', 'sub-doc-assigned', 'sub-doc-assigned')");
                st.execute("INSERT INTO patient_care_assignments(assignment_id, tenant_id, patient_id, clinician_user_id, assignment_role, assignment_status, assigned_by_subject) VALUES " +
                        "('" + UUID.randomUUID() + "', '" + tenantA + "', '" + patientA1 + "', '" + assignedDoc + "', 'PRIMARY_DOCTOR', 'ACTIVE', 'sub-res-a')");
            }
            mig.commit();
        }

        // 1. system_admin MUST see 0 rows on ALL 5 BLK-05-RLS clinical tables & ALL 6 patient/care tables
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, adminUser, "sub-admin-1", "ROLE_system_admin");
            for (String tbl : new String[]{
                    "recording_sessions", "stream_assets", "signal_quality_assessments",
                    "prediction_runs", "predicted_event_intervals",
                    "patient_profiles", "patient_contacts", "patient_medications",
                    "patient_allergies", "patient_clinical_context", "patient_care_assignments"
            }) {
                assertEquals(0, count(app, "SELECT count(*) FROM " + tbl),
                        "ROLE_system_admin must see 0 rows in " + tbl);
            }
            assertTrue(count(app, "SELECT count(*) FROM tenants") >= 2);
            assertTrue(count(app, "SELECT count(*) FROM users") >= 5);
            assertTrue(count(app, "SELECT count(*) FROM professional_profiles") >= 2);
            assertEquals(1, count(app, "SELECT count(*) FROM patient_user_links"));

            // Self-verification of professional_profiles blocked EVEN for ROLE_system_admin
            assertThrows(SQLException.class, () -> {
                try (Statement st = app.createStatement()) {
                    st.execute("UPDATE professional_profiles SET credential_verification_status = 'VERIFIED', " +
                            "credential_verified_by_subject = 'sub-admin-1', credential_verified_at = now() " +
                            "WHERE user_id = '" + adminUser + "'");
                }
            });
            app.rollback();
        }

        // 2. Researcher in Tenant A sees Tenant A data ONLY, can check clinician eligibility, cannot DELETE any V27 table
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, UUID.randomUUID(), "sub-res-a", "ROLE_researcher_analyst");
            assertEquals(1, count(app, "SELECT count(*) FROM recording_sessions"));
            assertEquals(0, count(app, "SELECT count(*) FROM recording_sessions WHERE session_id = '" + sessionB + "'"));
            assertEquals(2, count(app, "SELECT count(*) FROM patient_profiles"));
            assertEquals(0, count(app, "SELECT count(*) FROM patient_profiles WHERE patient_id = '" + patientB + "'"));

            try (PreparedStatement ps = app.prepareStatement("SELECT public.internal_clinician_eligible_in_tenant(?, ?)")) {
                ps.setObject(1, tenantA);
                ps.setObject(2, assignedDoc);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertTrue(rs.getBoolean(1));
                }
                ps.setObject(1, tenantA);
                ps.setObject(2, patientUser);
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertFalse(rs.getBoolean(1));
                }
            }

            // NO DELETE on all 7 V27 tables
            for (String tbl : new String[]{
                    "patient_profiles", "patient_contacts", "patient_medications",
                    "patient_allergies", "patient_clinical_context", "professional_profiles",
                    "patient_care_assignments"
            }) {
                java.sql.Savepoint sp = app.setSavepoint("sp_" + tbl);
                assertThrows(SQLException.class, () -> {
                    try (Statement st = app.createStatement()) {
                        st.execute("DELETE FROM " + tbl);
                    }
                }, "somnisense_app must NOT hold DELETE on " + tbl);
                app.rollback(sp);
            }
            app.rollback();
        }

        // 3. V28: Assignment-scoped ROLE_clinician_reviewer (assigned sees patientA1 only; unassigned sees 0)
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, assignedDoc, "sub-doc-assigned", "ROLE_clinician_reviewer");
            for (String tbl : new String[]{
                    "patient_profiles", "patient_contacts", "patient_medications",
                    "patient_allergies", "patient_clinical_context", "patient_care_assignments"
            }) {
                assertEquals(1, count(app, "SELECT count(*) FROM " + tbl),
                        "Assigned clinician must see exactly 1 assigned row in " + tbl);
            }
            assertEquals(0, count(app, "SELECT count(*) FROM patient_profiles WHERE patient_id = '" + patientA2 + "'"));
            // Non-admin clinician cannot self-verify own professional_profiles
            assertThrows(SQLException.class, () -> {
                try (Statement st = app.createStatement()) {
                    st.execute("UPDATE professional_profiles SET credential_verification_status = 'VERIFIED', " +
                            "credential_verified_by_subject = 'sub-doc-assigned', credential_verified_at = now() " +
                            "WHERE user_id = '" + assignedDoc + "'");
                }
            });
            app.rollback();
        }

        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, unassignedDoc, "sub-doc-unassigned", "ROLE_clinician_reviewer");
            for (String tbl : new String[]{
                    "patient_profiles", "patient_contacts", "patient_medications",
                    "patient_allergies", "patient_clinical_context", "patient_care_assignments"
            }) {
                assertEquals(0, count(app, "SELECT count(*) FROM " + tbl),
                        "Unassigned clinician must see 0 rows in " + tbl);
            }
            app.rollback();
        }

        // 4. V28: ml_operator sees 0 rows in all patient PHI/clinical tables
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, UUID.randomUUID(), "sub-ml-op", "ROLE_ml_operator");
            for (String tbl : new String[]{
                    "patient_profiles", "patient_contacts", "patient_medications",
                    "patient_allergies", "patient_clinical_context", "patient_care_assignments"
            }) {
                assertEquals(0, count(app, "SELECT count(*) FROM " + tbl),
                        "ROLE_ml_operator must see 0 rows in " + tbl);
            }
            app.rollback();
        }

        // 5. V28: ROLE_auth_resolver email verification sync works cleanly without broad users_update
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            try (PreparedStatement ps = app.prepareStatement(
                    "SELECT set_config('somnisense.actor_roles', 'ROLE_auth_resolver', true)," +
                    " set_config('somnisense.auth_issuer', 'https://idp.test', true)," +
                    " set_config('somnisense.auth_subject', 'sub-invited-1', true)")) {
                ps.execute();
            }
            try (PreparedStatement ps = app.prepareStatement(
                    "SELECT public.internal_sync_oidc_email_verification('https://idp.test', 'sub-invited-1', 'invited@test.invalid', true)")) {
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertTrue(rs.getBoolean(1));
                }
            }
            // Same email with verified=false must NOT downgrade true -> false
            try (PreparedStatement ps = app.prepareStatement(
                    "SELECT public.internal_sync_oidc_email_verification('https://idp.test', 'sub-invited-1', 'invited@test.invalid', false)")) {
                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());
                    assertFalse(rs.getBoolean(1));
                }
            }
            app.commit();
        }

        // 6. Linked Patient sees own profile & contact ONLY; 0 rows for other patients/meds/allergies/clinical context
        try (Connection app = appConn()) {
            app.setAutoCommit(false);
            setCtx(app, tenantA, patientUser, "sub-patient-1", "ROLE_patient");
            assertEquals(1, count(app, "SELECT count(*) FROM patient_profiles"));
            assertEquals(1, count(app, "SELECT count(*) FROM patient_contacts"));
            assertEquals(0, count(app, "SELECT count(*) FROM patient_profiles WHERE patient_id = '" + patientA2 + "'"));
            assertEquals(0, count(app, "SELECT count(*) FROM patient_profiles WHERE patient_id = '" + patientB + "'"));
            assertEquals(0, count(app, "SELECT count(*) FROM patient_medications"));
            assertEquals(0, count(app, "SELECT count(*) FROM patient_allergies"));
            assertEquals(0, count(app, "SELECT count(*) FROM patient_clinical_context"));
            app.rollback();
        }

        // 7. DB triggers & constraints: email sync persisted, duplicate MRN fails, unverified/self link fails, merge rules hold
        try (Connection mig = superConn()) {
            try (Statement st = mig.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT email_verified, idp_provisioning_status FROM users WHERE user_id = '" + invitedUser + "'")) {
                assertTrue(rs.next());
                assertTrue(rs.getBoolean(1));
                assertEquals("LINKED", rs.getString(2));
            }
            assertThrows(SQLException.class, () -> {
                try (Statement st = mig.createStatement()) {
                    st.execute("INSERT INTO patient_profiles(patient_id, tenant_id, hospital_mrn, first_name, last_name, created_by_subject, updated_by_subject) VALUES ('"
                            + UUID.randomUUID() + "', '" + tenantA + "', ' mrn-1001 ', 'Dup', 'Synth', 's', 's')");
                }
            });
            // Merge without ARCHIVED status fails
            assertThrows(SQLException.class, () -> {
                try (Statement st = mig.createStatement()) {
                    st.execute("UPDATE patient_profiles SET merged_into_patient_id = '" + patientA2 + "', record_status = 'ACTIVE' WHERE patient_id = '" + patientA1 + "'");
                }
            });
            // Cross-tenant merge fails
            assertThrows(SQLException.class, () -> {
                try (Statement st = mig.createStatement()) {
                    st.execute("UPDATE patient_profiles SET merged_into_patient_id = '" + patientB + "', record_status = 'ARCHIVED' WHERE patient_id = '" + patientA1 + "'");
                }
            });
            // Unverified ACTIVE patient_user_links insert fails
            assertThrows(SQLException.class, () -> {
                try (Statement st = mig.createStatement()) {
                    st.execute("INSERT INTO patient_user_links(link_id, patient_id, user_id, link_status) VALUES ('"
                            + UUID.randomUUID() + "', '" + patientA2 + "', '" + unassignedDoc + "', 'ACTIVE')");
                }
            });
            // Self-verified patient_user_links insert fails
            assertThrows(SQLException.class, () -> {
                try (Statement st = mig.createStatement()) {
                    st.execute("INSERT INTO patient_user_links(link_id, patient_id, user_id, link_status, verified_by_user_id, verified_by_subject, verification_method, verified_at) VALUES ('"
                            + UUID.randomUUID() + "', '" + patientA2 + "', '" + unassignedDoc + "', 'ACTIVE', '" + unassignedDoc + "', 'sub-doc-unassigned', 'IN_PERSON_ID_CHECK', now())");
                }
            });
            // V29: updating user_id on an existing ACTIVE patient_user_links row fails (immutable binding)
            assertThrows(SQLException.class, () -> {
                try (Statement st = mig.createStatement()) {
                    st.execute("UPDATE patient_user_links SET user_id = '" + unassignedDoc + "' WHERE patient_id = '" + patientA1 + "'");
                }
            });
            // V29: admin editing credential-bearing field on VERIFIED profile without verification fields auto-resets to UNVERIFIED
            try (Connection app = appConn()) {
                app.setAutoCommit(false);
                setCtx(app, tenantA, adminUser, "sub-admin-1", "ROLE_system_admin");
                try (Statement st = app.createStatement()) {
                    st.execute("UPDATE professional_profiles SET credential_verification_status = 'VERIFIED', " +
                            "credential_verified_by_subject = 'sub-admin-1', credential_verified_at = now() " +
                            "WHERE user_id = '" + assignedDoc + "'");
                    st.execute("UPDATE professional_profiles SET registration_identifier = 'NEW-REG-42' " +
                            "WHERE user_id = '" + assignedDoc + "'");
                    try (ResultSet rs = st.executeQuery(
                            "SELECT credential_verification_status, credential_verified_by_subject, credential_verified_at " +
                            "FROM professional_profiles WHERE user_id = '" + assignedDoc + "'")) {
                        assertTrue(rs.next());
                        assertEquals("UNVERIFIED", rs.getString(1));
                        assertTrue(rs.getString(2) == null);
                        assertTrue(rs.getTimestamp(3) == null);
                    }
                }
                app.rollback();
            }
            // V29: PENDING_VERIFICATION transitions to LINKED on verified sync
            try (Statement st = mig.createStatement()) {
                st.execute("UPDATE users SET email_verified = false, email_verified_at = NULL, idp_provisioning_status = 'PENDING_VERIFICATION' " +
                        "WHERE user_id = '" + invitedUser + "'");
            }
            try (Connection app = appConn()) {
                app.setAutoCommit(false);
                try (PreparedStatement ps = app.prepareStatement(
                        "SELECT set_config('somnisense.actor_roles', 'ROLE_auth_resolver', true)," +
                        " set_config('somnisense.auth_issuer', 'https://idp.test', true)," +
                        " set_config('somnisense.auth_subject', 'sub-invited-1', true)")) {
                    ps.execute();
                }
                try (PreparedStatement ps = app.prepareStatement(
                        "SELECT public.internal_sync_oidc_email_verification('https://idp.test', 'sub-invited-1', 'invited@test.invalid', true)")) {
                    try (ResultSet rs = ps.executeQuery()) {
                        assertTrue(rs.next());
                        assertTrue(rs.getBoolean(1));
                    }
                }
                app.commit();
            }
            try (Statement st = mig.createStatement();
                 ResultSet rs = st.executeQuery("SELECT idp_provisioning_status FROM users WHERE user_id = '" + invitedUser + "'")) {
                assertTrue(rs.next());
                assertEquals("LINKED", rs.getString(1));
            }
            // V29: merging into an ARCHIVED target fails
            try (Statement st = mig.createStatement()) {
                st.execute("UPDATE patient_profiles SET record_status = 'ARCHIVED' WHERE patient_id = '" + patientA2 + "'");
            }
            assertThrows(SQLException.class, () -> {
                try (Statement st = mig.createStatement()) {
                    st.execute("UPDATE patient_profiles SET merged_into_patient_id = '" + patientA2 + "', record_status = 'ARCHIVED' WHERE patient_id = '" + patientA1 + "'");
                }
            });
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
