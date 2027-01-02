-- M1 Review Remediation — Forward-Only Flyway Migration (V28):
-- Closes Critical, High, and Medium database security findings from independent
-- Security Auditor (OPEN_THREATS) and Independent Code Reviewer (REQUEST CHANGES) reviews.
-- Strictly preserves V1-V27 untouched, ENABLE/FORCE ROW LEVEL SECURITY, and NOBYPASSRLS roles.
--
-- Changes:
--   1. Add narrow SECURITY DEFINER internal_sync_oidc_email_verification() so
--      ROLE_auth_resolver can sync IdP email / email_verified without broad users_update.
--   2. Add narrow SECURITY DEFINER internal_clinician_eligible_in_tenant() so
--      ROLE_researcher_analyst can verify clinician eligibility without broad users_select.
--   3. Scope ROLE_clinician_reviewer RLS on all 6 V27 patient/care tables to assigned patients
--      (active patient_care_assignments OR session_reviewer_assignments) with zero recursion.
--      Restrict patient_care_assignments writes to ROLE_researcher_analyst.
--   4. Protect professional_profiles credential verification fields with a BEFORE trigger
--      blocking non-admin edits, blocking self-verification (even for system_admin), and
--      auto-resetting verification status when credential-bearing fields change.
--   5. Backfill legacy active patient_user_links NULL rows to LEGACY_UNRECORDED and add
--      trg_z_patient_user_links_require_verification (runs after V13 non-synthetic trigger)
--      requiring explicit non-legacy provenance and forbidding self-linking.
--   6. Harden patient_profiles merge invariants (merge_reason, ARCHIVED check, same-tenant &
--      2-node cycle guard trigger) and add patient_care_assignments.end_reason.
--   7. Add actor-subject WITH CHECK enforcement on M1 clinical/care write policies.

-- =============================================================================
-- 1. Narrow OIDC email verification sync (ROLE_auth_resolver only)
-- =============================================================================

DROP POLICY IF EXISTS users_migrator_oidc_email_sync_select ON public.users;
CREATE POLICY users_migrator_oidc_email_sync_select
    ON public.users AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_auth_resolver')
        AND oidc_issuer = public.current_somnisense_auth_issuer()
        AND oidc_subject = public.current_somnisense_auth_subject()
    );

DROP POLICY IF EXISTS users_migrator_oidc_email_sync_update ON public.users;
CREATE POLICY users_migrator_oidc_email_sync_update
    ON public.users AS PERMISSIVE FOR UPDATE
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_auth_resolver')
        AND oidc_issuer = public.current_somnisense_auth_issuer()
        AND oidc_subject = public.current_somnisense_auth_subject()
    )
    WITH CHECK (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_auth_resolver')
        AND oidc_issuer = public.current_somnisense_auth_issuer()
        AND oidc_subject = public.current_somnisense_auth_subject()
    );

CREATE OR REPLACE FUNCTION public.internal_sync_oidc_email_verification(
    p_issuer TEXT,
    p_subject TEXT,
    p_email TEXT,
    p_email_verified BOOLEAN
)
RETURNS BOOLEAN
LANGUAGE plpgsql
VOLATILE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
DECLARE
    v_clean_issuer TEXT := NULLIF(pg_catalog.btrim(COALESCE(p_issuer, '')), '');
    v_clean_subject TEXT := NULLIF(pg_catalog.btrim(COALESCE(p_subject, '')), '');
    v_clean_email TEXT := NULLIF(pg_catalog.btrim(COALESCE(p_email, '')), '');
    v_verified BOOLEAN := COALESCE(p_email_verified, false);
    v_existing_email TEXT;
    v_existing_verified BOOLEAN;
    v_existing_prov TEXT;
    v_new_email TEXT;
    v_new_verified BOOLEAN;
    v_new_verified_at TIMESTAMPTZ;
    v_new_prov TEXT;
BEGIN
    IF NOT public.has_somnisense_role('ROLE_auth_resolver')
       OR v_clean_issuer IS NULL
       OR v_clean_subject IS NULL
       OR v_clean_issuer <> public.current_somnisense_auth_issuer()
       OR v_clean_subject <> public.current_somnisense_auth_subject() THEN
        RAISE EXCEPTION 'Unauthorized OIDC email sync context'
            USING ERRCODE = '42501';
    END IF;

    SELECT u.email, u.email_verified, u.idp_provisioning_status
      INTO v_existing_email, v_existing_verified, v_existing_prov
      FROM public.users u
     WHERE u.oidc_issuer = v_clean_issuer
       AND u.oidc_subject = v_clean_subject
     FOR UPDATE;

    IF NOT FOUND THEN
        RETURN false;
    END IF;

    v_new_email := COALESCE(v_clean_email, v_existing_email);

    IF v_clean_email IS NOT NULL
       AND (v_existing_email IS NULL OR pg_catalog.lower(v_clean_email) <> pg_catalog.lower(v_existing_email)) THEN
        -- Email address changed: accept authoritative IdP verification flag for the new address.
        v_new_verified := v_verified;
    ELSE
        -- Same email: never downgrade true -> false on unverified local/dev claim omission.
        v_new_verified := v_existing_verified OR v_verified;
    END IF;

    IF v_new_verified THEN
        v_new_verified_at := now();
    ELSE
        v_new_verified_at := NULL;
    END IF;

    v_new_prov := CASE
        WHEN v_new_verified AND v_existing_prov = 'INVITED' THEN 'LINKED'
        ELSE v_existing_prov
    END;

    IF v_new_email IS NOT DISTINCT FROM v_existing_email
       AND v_new_verified = v_existing_verified
       AND v_new_prov = v_existing_prov THEN
        RETURN false;
    END IF;

    UPDATE public.users
       SET email = v_new_email,
           email_verified = v_new_verified,
           email_verified_at = CASE
               WHEN v_new_verified AND NOT v_existing_verified THEN v_new_verified_at
               WHEN v_new_verified AND v_new_email IS DISTINCT FROM v_existing_email THEN v_new_verified_at
               WHEN v_new_verified THEN email_verified_at
               ELSE NULL
           END,
           idp_provisioning_status = v_new_prov,
           updated_at = now()
     WHERE oidc_issuer = v_clean_issuer
       AND oidc_subject = v_clean_subject;

    RETURN true;
END;
$$;

REVOKE ALL ON FUNCTION public.internal_sync_oidc_email_verification(TEXT, TEXT, TEXT, BOOLEAN) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_sync_oidc_email_verification(TEXT, TEXT, TEXT, BOOLEAN) TO somnisense_app;

-- =============================================================================
-- 2. Narrow clinician eligibility check (ROLE_researcher_analyst only)
-- =============================================================================

DROP POLICY IF EXISTS tenants_migrator_clinician_eligibility_select ON public.tenants;
CREATE POLICY tenants_migrator_clinician_eligibility_select
    ON public.tenants AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_researcher_analyst')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND tenant_status = 'ACTIVE'
    );

DROP POLICY IF EXISTS users_migrator_clinician_eligibility_select ON public.users;
CREATE POLICY users_migrator_clinician_eligibility_select
    ON public.users AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_researcher_analyst')
        AND account_status = 'ACTIVE'
    );

DROP POLICY IF EXISTS tenant_memberships_migrator_clinician_eligibility_select ON public.tenant_memberships;
CREATE POLICY tenant_memberships_migrator_clinician_eligibility_select
    ON public.tenant_memberships AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_researcher_analyst')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND tenant_role = 'clinician_reviewer'
        AND membership_status = 'ACTIVE'
    );

CREATE OR REPLACE FUNCTION public.internal_clinician_eligible_in_tenant(
    p_tenant_id UUID,
    p_user_id UUID
)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
    SELECT COALESCE(
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND p_tenant_id IS NOT NULL
        AND p_user_id IS NOT NULL
        AND p_tenant_id = public.current_somnisense_tenant_id()
        AND EXISTS (
            SELECT 1
            FROM public.tenants t
            JOIN public.tenant_memberships tm
              ON tm.tenant_id = t.tenant_id
            JOIN public.users u
              ON u.user_id = tm.user_id
            WHERE t.tenant_id = p_tenant_id
              AND t.tenant_status = 'ACTIVE'
              AND tm.user_id = p_user_id
              AND tm.tenant_role = 'clinician_reviewer'
              AND tm.membership_status = 'ACTIVE'
              AND u.account_status = 'ACTIVE'
        ),
        false
    );
$$;

REVOKE ALL ON FUNCTION public.internal_clinician_eligible_in_tenant(UUID, UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_clinician_eligible_in_tenant(UUID, UUID) TO somnisense_app;

-- =============================================================================
-- 3. Assignment-scoped clinician access helper & RLS hardening (zero recursion)
-- =============================================================================

DROP POLICY IF EXISTS patient_care_assignments_migrator_assignment_select ON public.patient_care_assignments;
CREATE POLICY patient_care_assignments_migrator_assignment_select
    ON public.patient_care_assignments AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_clinician_reviewer')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND clinician_user_id = public.current_somnisense_user_id()
        AND assignment_status = 'ACTIVE'
    );

DROP POLICY IF EXISTS recording_sessions_migrator_assignment_select ON public.recording_sessions;
CREATE POLICY recording_sessions_migrator_assignment_select
    ON public.recording_sessions AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_clinician_reviewer')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND EXISTS (
            SELECT 1
            FROM public.session_reviewer_assignments sra
            WHERE sra.session_id = recording_sessions.session_id
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    );

DROP POLICY IF EXISTS session_reviewer_assignments_migrator_assignment_select ON public.session_reviewer_assignments;
CREATE POLICY session_reviewer_assignments_migrator_assignment_select
    ON public.session_reviewer_assignments AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_clinician_reviewer')
        AND reviewer_subject = public.current_somnisense_actor_subject()
        AND public.internal_session_in_active_tenant(session_id)
    );

CREATE OR REPLACE FUNCTION public.internal_clinician_assigned_to_patient(p_patient_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
    SELECT COALESCE(
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND p_patient_id IS NOT NULL
        AND public.current_somnisense_tenant_id() IS NOT NULL
        AND (
            (
                public.current_somnisense_user_id() IS NOT NULL
                AND EXISTS (
                    SELECT 1
                    FROM public.patient_care_assignments pca
                    WHERE pca.tenant_id = public.current_somnisense_tenant_id()
                      AND pca.patient_id = p_patient_id
                      AND pca.clinician_user_id = public.current_somnisense_user_id()
                      AND pca.assignment_status = 'ACTIVE'
                )
            )
            OR (
                public.current_somnisense_actor_subject() IS NOT NULL
                AND EXISTS (
                    SELECT 1
                    FROM public.recording_sessions rs
                    JOIN public.session_reviewer_assignments sra
                      ON sra.session_id = rs.session_id
                    WHERE rs.tenant_id = public.current_somnisense_tenant_id()
                      AND rs.patient_id = p_patient_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
            )
        ),
        false
    );
$$;

REVOKE ALL ON FUNCTION public.internal_clinician_assigned_to_patient(UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_clinician_assigned_to_patient(UUID) TO somnisense_app;

-- patient_profiles: assignment-scoped clinician + actor-subject checks
DROP POLICY IF EXISTS patient_profiles_select ON public.patient_profiles;
CREATE POLICY patient_profiles_select ON public.patient_profiles AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
        OR (
            (public.has_somnisense_role('ROLE_patient') OR public.has_somnisense_role('ROLE_portal_summary_reader'))
            AND EXISTS (
                SELECT 1 FROM public.patient_user_links pul
                WHERE pul.patient_id = patient_profiles.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
            )
        )
    );
DROP POLICY IF EXISTS patient_profiles_insert ON public.patient_profiles;
CREATE POLICY patient_profiles_insert ON public.patient_profiles AS PERMISSIVE FOR INSERT
    WITH CHECK (
        created_by_subject = public.current_somnisense_actor_subject()
        AND updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );
DROP POLICY IF EXISTS patient_profiles_update ON public.patient_profiles;
CREATE POLICY patient_profiles_update ON public.patient_profiles AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    )
    WITH CHECK (
        updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );

-- patient_contacts: assignment-scoped clinician + actor-subject checks
DROP POLICY IF EXISTS patient_contacts_select ON public.patient_contacts;
CREATE POLICY patient_contacts_select ON public.patient_contacts AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
        OR (
            (public.has_somnisense_role('ROLE_patient') OR public.has_somnisense_role('ROLE_portal_summary_reader'))
            AND EXISTS (
                SELECT 1 FROM public.patient_user_links pul
                WHERE pul.patient_id = patient_contacts.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
            )
        )
    );
DROP POLICY IF EXISTS patient_contacts_insert ON public.patient_contacts;
CREATE POLICY patient_contacts_insert ON public.patient_contacts AS PERMISSIVE FOR INSERT
    WITH CHECK (
        created_by_subject = public.current_somnisense_actor_subject()
        AND updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );
DROP POLICY IF EXISTS patient_contacts_update ON public.patient_contacts;
CREATE POLICY patient_contacts_update ON public.patient_contacts AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    )
    WITH CHECK (
        updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );

-- patient_medications: assignment-scoped clinician + actor-subject checks
DROP POLICY IF EXISTS patient_medications_select ON public.patient_medications;
CREATE POLICY patient_medications_select ON public.patient_medications AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    );
DROP POLICY IF EXISTS patient_medications_insert ON public.patient_medications;
CREATE POLICY patient_medications_insert ON public.patient_medications AS PERMISSIVE FOR INSERT
    WITH CHECK (
        recorded_by_subject = public.current_somnisense_actor_subject()
        AND updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );
DROP POLICY IF EXISTS patient_medications_update ON public.patient_medications;
CREATE POLICY patient_medications_update ON public.patient_medications AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    )
    WITH CHECK (
        updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );

-- patient_allergies: assignment-scoped clinician + actor-subject checks
DROP POLICY IF EXISTS patient_allergies_select ON public.patient_allergies;
CREATE POLICY patient_allergies_select ON public.patient_allergies AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    );
DROP POLICY IF EXISTS patient_allergies_insert ON public.patient_allergies;
CREATE POLICY patient_allergies_insert ON public.patient_allergies AS PERMISSIVE FOR INSERT
    WITH CHECK (
        recorded_by_subject = public.current_somnisense_actor_subject()
        AND updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );
DROP POLICY IF EXISTS patient_allergies_update ON public.patient_allergies;
CREATE POLICY patient_allergies_update ON public.patient_allergies AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    )
    WITH CHECK (
        updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );

-- patient_clinical_context: assignment-scoped clinician + actor-subject checks
DROP POLICY IF EXISTS patient_clinical_context_select ON public.patient_clinical_context;
CREATE POLICY patient_clinical_context_select ON public.patient_clinical_context AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    );
DROP POLICY IF EXISTS patient_clinical_context_insert ON public.patient_clinical_context;
CREATE POLICY patient_clinical_context_insert ON public.patient_clinical_context AS PERMISSIVE FOR INSERT
    WITH CHECK (
        created_by_subject = public.current_somnisense_actor_subject()
        AND updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );
DROP POLICY IF EXISTS patient_clinical_context_update ON public.patient_clinical_context;
CREATE POLICY patient_clinical_context_update ON public.patient_clinical_context AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_clinician_assigned_to_patient(patient_id)
        )
    )
    WITH CHECK (
        updated_by_subject = public.current_somnisense_actor_subject()
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND public.internal_clinician_assigned_to_patient(patient_id)
            )
        )
    );

-- patient_care_assignments: clinicians read own assignments only; writes restricted to researcher_analyst
DROP POLICY IF EXISTS patient_care_assignments_select ON public.patient_care_assignments;
CREATE POLICY patient_care_assignments_select ON public.patient_care_assignments AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND clinician_user_id = public.current_somnisense_user_id()
        )
    );
DROP POLICY IF EXISTS patient_care_assignments_insert ON public.patient_care_assignments;
CREATE POLICY patient_care_assignments_insert ON public.patient_care_assignments AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND assigned_by_subject = public.current_somnisense_actor_subject()
    );
DROP POLICY IF EXISTS patient_care_assignments_update ON public.patient_care_assignments;
CREATE POLICY patient_care_assignments_update ON public.patient_care_assignments AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_researcher_analyst'))
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND (assignment_status <> 'ENDED' OR ended_by_subject = public.current_somnisense_actor_subject())
    );

-- =============================================================================
-- 4. professional_profiles credential verification guard trigger
-- =============================================================================

CREATE OR REPLACE FUNCTION public.enforce_professional_credential_guard()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
    v_is_admin BOOLEAN := public.has_somnisense_role('ROLE_system_admin');
    v_actor_user_id UUID := public.current_somnisense_user_id();
    v_cred_fields_changed BOOLEAN := false;
    v_verification_changed BOOLEAN := false;
    v_is_reset_to_unverified BOOLEAN := false;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NOT v_is_admin THEN
            IF NEW.credential_verification_status <> 'UNVERIFIED'
               OR NEW.credential_verified_by_subject IS NOT NULL
               OR NEW.credential_verified_at IS NOT NULL
               OR NEW.credential_verification_notes IS NOT NULL THEN
                RAISE EXCEPTION 'Only system_admin may set professional credential verification fields'
                    USING ERRCODE = '42501';
            END IF;
        ELSE
            IF NEW.credential_verification_status = 'VERIFIED'
               AND v_actor_user_id IS NOT NULL
               AND NEW.user_id = v_actor_user_id THEN
                RAISE EXCEPTION 'Users cannot verify their own professional credentials'
                    USING ERRCODE = '42501';
            END IF;
            IF NEW.credential_verification_status = 'VERIFIED'
               AND (NULLIF(pg_catalog.btrim(COALESCE(NEW.credential_verified_by_subject, '')), '') IS NULL
                    OR NEW.credential_verified_at IS NULL) THEN
                RAISE EXCEPTION 'Verified credentials require verifier subject and timestamp'
                    USING ERRCODE = '23514';
            END IF;
        END IF;
        RETURN NEW;
    END IF;

    v_cred_fields_changed := (
        NEW.primary_tenant_id IS DISTINCT FROM OLD.primary_tenant_id
        OR NEW.designation IS DISTINCT FROM OLD.designation
        OR NEW.department IS DISTINCT FROM OLD.department
        OR NEW.specialty IS DISTINCT FROM OLD.specialty
        OR NEW.registration_identifier IS DISTINCT FROM OLD.registration_identifier
    );

    v_verification_changed := (
        NEW.credential_verification_status IS DISTINCT FROM OLD.credential_verification_status
        OR NEW.credential_verified_by_subject IS DISTINCT FROM OLD.credential_verified_by_subject
        OR NEW.credential_verified_at IS DISTINCT FROM OLD.credential_verified_at
        OR NEW.credential_verification_notes IS DISTINCT FROM OLD.credential_verification_notes
    );

    v_is_reset_to_unverified := (
        NEW.credential_verification_status = 'UNVERIFIED'
        AND NEW.credential_verified_by_subject IS NULL
        AND NEW.credential_verified_at IS NULL
        AND NEW.credential_verification_notes IS NULL
    );

    IF NOT v_is_admin THEN
        IF v_verification_changed AND NOT (v_cred_fields_changed AND v_is_reset_to_unverified) THEN
            RAISE EXCEPTION 'Only system_admin may modify professional credential verification fields'
                USING ERRCODE = '42501';
        END IF;
        IF v_cred_fields_changed AND OLD.credential_verification_status <> 'UNVERIFIED' THEN
            NEW.credential_verification_status := 'UNVERIFIED';
            NEW.credential_verified_by_subject := NULL;
            NEW.credential_verified_at := NULL;
            NEW.credential_verification_notes := NULL;
        END IF;
    ELSE
        IF NEW.credential_verification_status = 'VERIFIED'
           AND (OLD.credential_verification_status <> 'VERIFIED' OR v_verification_changed)
           AND v_actor_user_id IS NOT NULL
           AND NEW.user_id = v_actor_user_id THEN
            RAISE EXCEPTION 'Users cannot verify their own professional credentials'
                USING ERRCODE = '42501';
        END IF;
        IF NEW.credential_verification_status = 'VERIFIED'
           AND (NULLIF(pg_catalog.btrim(COALESCE(NEW.credential_verified_by_subject, '')), '') IS NULL
                OR NEW.credential_verified_at IS NULL) THEN
            RAISE EXCEPTION 'Verified credentials require verifier subject and timestamp'
                USING ERRCODE = '23514';
        END IF;
        IF NEW.credential_verification_status = 'UNVERIFIED' THEN
            NEW.credential_verified_by_subject := NULL;
            NEW.credential_verified_at := NULL;
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_professional_profiles_credential_guard ON public.professional_profiles;
CREATE TRIGGER trg_professional_profiles_credential_guard
    BEFORE INSERT OR UPDATE ON public.professional_profiles
    FOR EACH ROW EXECUTE FUNCTION public.enforce_professional_credential_guard();

-- =============================================================================
-- 5. patient_user_links verification provenance guard & legacy backfill
--    Trigger named trg_z_* so V13 trg_patient_user_links_non_synthetic fires first.
-- =============================================================================

UPDATE public.patient_user_links
   SET verification_method = 'LEGACY_UNRECORDED',
       verified_by_subject = COALESCE(NULLIF(pg_catalog.btrim(verified_by_subject), ''), 'legacy_migration_v28'),
       verified_at = COALESCE(verified_at, updated_at, created_at, now())
 WHERE link_status = 'ACTIVE'
   AND verification_method IS NULL;

CREATE OR REPLACE FUNCTION public.enforce_patient_user_link_verification()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
    v_activating BOOLEAN := false;
    v_provenance_changed BOOLEAN := false;
BEGIN
    IF TG_OP = 'INSERT' THEN
        v_activating := (NEW.link_status = 'ACTIVE');
    ELSE
        v_activating := (NEW.link_status = 'ACTIVE' AND OLD.link_status IS DISTINCT FROM 'ACTIVE');
        v_provenance_changed := (
            NEW.verified_by_user_id IS DISTINCT FROM OLD.verified_by_user_id
            OR NEW.verified_by_subject IS DISTINCT FROM OLD.verified_by_subject
            OR NEW.verification_method IS DISTINCT FROM OLD.verification_method
            OR NEW.verified_at IS DISTINCT FROM OLD.verified_at
        );
    END IF;

    IF v_activating OR (NEW.link_status = 'ACTIVE' AND v_provenance_changed) THEN
        IF NEW.verification_method IS NULL OR NEW.verification_method = 'LEGACY_UNRECORDED' THEN
            RAISE EXCEPTION 'Active patient-user links require an explicit non-legacy verification method'
                USING ERRCODE = '23514';
        END IF;
        IF NEW.verified_by_user_id IS NULL
           OR NULLIF(pg_catalog.btrim(COALESCE(NEW.verified_by_subject, '')), '') IS NULL
           OR NEW.verified_at IS NULL THEN
            RAISE EXCEPTION 'Active patient-user links require verified_by_user_id, verified_by_subject, and verified_at'
                USING ERRCODE = '23514';
        END IF;
        IF NEW.verified_by_user_id = NEW.user_id THEN
            RAISE EXCEPTION 'Self-verification of patient-user portal links is forbidden'
                USING ERRCODE = '42501';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_z_patient_user_links_require_verification ON public.patient_user_links;
CREATE TRIGGER trg_z_patient_user_links_require_verification
    BEFORE INSERT OR UPDATE ON public.patient_user_links
    FOR EACH ROW EXECUTE FUNCTION public.enforce_patient_user_link_verification();

-- =============================================================================
-- 6. patient_profiles merge invariants & patient_care_assignments.end_reason
-- =============================================================================

ALTER TABLE public.patient_profiles
    ADD COLUMN IF NOT EXISTS merge_reason TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_patient_profiles_merge_reason_len'
    ) THEN
        ALTER TABLE public.patient_profiles
            ADD CONSTRAINT chk_patient_profiles_merge_reason_len
            CHECK (merge_reason IS NULL OR char_length(merge_reason) <= 500);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_patient_profiles_merged_is_archived'
    ) THEN
        ALTER TABLE public.patient_profiles
            ADD CONSTRAINT chk_patient_profiles_merged_is_archived
            CHECK (merged_into_patient_id IS NULL OR record_status = 'ARCHIVED');
    END IF;
END $$;

CREATE OR REPLACE FUNCTION public.enforce_patient_profile_merge_guard()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
    v_target_tenant UUID;
    v_target_merged_into UUID;
BEGIN
    IF NEW.merged_into_patient_id IS NULL THEN
        RETURN NEW;
    END IF;

    IF NEW.merged_into_patient_id = NEW.patient_id THEN
        RAISE EXCEPTION 'Patient record cannot be merged into itself'
            USING ERRCODE = '23514';
    END IF;

    SELECT pp.tenant_id, pp.merged_into_patient_id
      INTO v_target_tenant, v_target_merged_into
      FROM public.patient_profiles pp
     WHERE pp.patient_id = NEW.merged_into_patient_id;

    IF NOT FOUND OR v_target_tenant <> NEW.tenant_id THEN
        RAISE EXCEPTION 'Merge target patient profile must exist in the same tenant'
            USING ERRCODE = '23514';
    END IF;

    IF v_target_merged_into = NEW.patient_id THEN
        RAISE EXCEPTION 'Circular patient merge is forbidden'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_patient_profiles_merge_guard ON public.patient_profiles;
CREATE TRIGGER trg_patient_profiles_merge_guard
    BEFORE INSERT OR UPDATE ON public.patient_profiles
    FOR EACH ROW EXECUTE FUNCTION public.enforce_patient_profile_merge_guard();

ALTER TABLE public.patient_care_assignments
    ADD COLUMN IF NOT EXISTS end_reason TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_patient_care_end_reason_len'
    ) THEN
        ALTER TABLE public.patient_care_assignments
            ADD CONSTRAINT chk_patient_care_end_reason_len
            CHECK (end_reason IS NULL OR char_length(end_reason) <= 500);
    END IF;
END $$;

-- =============================================================================
-- 7. Re-assert ENABLE + FORCE RLS on all V27 tables
-- =============================================================================

ALTER TABLE public.patient_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_profiles FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_contacts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_contacts FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_medications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_medications FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_allergies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_allergies FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_clinical_context ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_clinical_context FORCE ROW LEVEL SECURITY;
ALTER TABLE public.professional_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.professional_profiles FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_care_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_care_assignments FORCE ROW LEVEL SECURITY;
