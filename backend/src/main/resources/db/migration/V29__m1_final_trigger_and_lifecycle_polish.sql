-- M1 Final Review Polish — Forward-Only Flyway Migration (V29):
-- Closes residual Medium DB-trigger findings from Security Re-Audit (M-1, M-2)
-- and Independent Code Review (W-1, W-2, W-3, W-5).
-- Strictly preserves V1-V28 untouched, ENABLE/FORCE ROW LEVEL SECURITY, and NOBYPASSRLS roles.

-- =============================================================================
-- 1. internal_sync_oidc_email_verification: transition PENDING_VERIFICATION -> LINKED
--    and avoid bumping email_verified_at on case-only email changes.
-- =============================================================================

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
    v_email_materially_changed BOOLEAN;
    v_new_verified BOOLEAN;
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
    v_email_materially_changed := (
        v_clean_email IS NOT NULL
        AND (v_existing_email IS NULL OR pg_catalog.lower(v_clean_email) <> pg_catalog.lower(v_existing_email))
    );

    IF v_email_materially_changed THEN
        v_new_verified := v_verified;
    ELSE
        v_new_verified := v_existing_verified OR v_verified;
    END IF;

    v_new_prov := CASE
        WHEN v_new_verified AND v_existing_prov IN ('INVITED', 'PENDING_VERIFICATION') THEN 'LINKED'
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
               WHEN v_new_verified AND (NOT v_existing_verified OR v_email_materially_changed) THEN now()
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

-- =============================================================================
-- 2. patient_user_links: make patient_id & user_id immutable (revoke + insert new)
-- =============================================================================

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
    IF TG_OP = 'UPDATE' THEN
        IF NEW.patient_id IS DISTINCT FROM OLD.patient_id OR NEW.user_id IS DISTINCT FROM OLD.user_id THEN
            RAISE EXCEPTION 'patient_id and user_id are immutable on patient_user_links; revoke and create a new verified link'
                USING ERRCODE = '42501';
        END IF;
        v_activating := (NEW.link_status = 'ACTIVE' AND OLD.link_status IS DISTINCT FROM 'ACTIVE');
        v_provenance_changed := (
            NEW.verified_by_user_id IS DISTINCT FROM OLD.verified_by_user_id
            OR NEW.verified_by_subject IS DISTINCT FROM OLD.verified_by_subject
            OR NEW.verification_method IS DISTINCT FROM OLD.verification_method
            OR NEW.verified_at IS DISTINCT FROM OLD.verified_at
        );
    ELSE
        v_activating := (NEW.link_status = 'ACTIVE');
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

-- =============================================================================
-- 3. professional_profiles: auto-reset verification on admin credential edits too,
--    and clear verifier fields on PENDING_REVIEW as well as UNVERIFIED.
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
        IF v_cred_fields_changed
           AND OLD.credential_verification_status <> 'UNVERIFIED'
           AND NOT v_verification_changed THEN
            NEW.credential_verification_status := 'UNVERIFIED';
            NEW.credential_verified_by_subject := NULL;
            NEW.credential_verified_at := NULL;
            NEW.credential_verification_notes := NULL;
        END IF;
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
        IF NEW.credential_verification_status IN ('UNVERIFIED', 'PENDING_REVIEW') THEN
            NEW.credential_verified_by_subject := NULL;
            NEW.credential_verified_at := NULL;
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

-- =============================================================================
-- 4. patient_profiles merge guard: lock target row FOR UPDATE and forbid merging
--    into an ARCHIVED or already-merged target (blocks concurrent & N-node cycles).
-- =============================================================================

CREATE OR REPLACE FUNCTION public.enforce_patient_profile_merge_guard()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
DECLARE
    v_target_tenant UUID;
    v_target_merged_into UUID;
    v_target_status TEXT;
BEGIN
    IF NEW.merged_into_patient_id IS NULL THEN
        RETURN NEW;
    END IF;

    IF NEW.merged_into_patient_id = NEW.patient_id THEN
        RAISE EXCEPTION 'Patient record cannot be merged into itself'
            USING ERRCODE = '23514';
    END IF;

    SELECT pp.tenant_id, pp.merged_into_patient_id, pp.record_status
      INTO v_target_tenant, v_target_merged_into, v_target_status
      FROM public.patient_profiles pp
     WHERE pp.patient_id = NEW.merged_into_patient_id
     FOR UPDATE;

    IF NOT FOUND OR v_target_tenant <> NEW.tenant_id THEN
        RAISE EXCEPTION 'Merge target patient profile must exist in the same tenant'
            USING ERRCODE = '23514';
    END IF;

    IF v_target_merged_into IS NOT NULL OR v_target_status = 'ARCHIVED' THEN
        RAISE EXCEPTION 'Merge target patient profile cannot be archived or already merged'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;
