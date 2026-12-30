-- P7 Blocker-Closure Least-Privilege Hardening Additive Flyway Migration (V25):
-- Strictly preserves V1-V24 untouched, ENABLE/FORCE ROW LEVEL SECURITY, and least-privilege roles.
--
-- Addresses P7 Security Auditor (L-1, L-2, I-1) and P7 Independent Code Reviewer (W1, N4):
--   1. Tighten users_migrator_release_recipient_select with internal_patient_in_active_tenant(pul.patient_id).
--   2. Add narrow migrator-only SELECT policies on tenants and tenant_memberships for active-status verification.
--   3. Introduce STABLE SECURITY DEFINER overload:
--        internal_resolve_released_patient_recipient(p_patient_id UUID, p_session_id UUID, p_report_id UUID)
--      binding resolution to:
--        - ROLE_clinician_reviewer assigned to p_session_id in active tenant
--        - tenants.tenant_status = 'ACTIVE'
--        - tenant_memberships (tenant_role = 'patient', membership_status = 'ACTIVE')
--        - clinical_reports (report_id, session_id, patient_id, tenant_id, report_status = 'RELEASED', released_at IS NOT NULL)
--        - patient_user_links (link_status = 'ACTIVE') & users (account_status = 'ACTIVE')
--        - deterministic ORDER BY pul.created_at DESC, pul.link_id DESC LIMIT 1
--   4. Revoke EXECUTE on the superseded 1-argument V24 overload from PUBLIC and somnisense_app.

DROP POLICY IF EXISTS users_migrator_release_recipient_select ON public.users;
CREATE POLICY users_migrator_release_recipient_select
    ON public.users AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_clinician_reviewer')
        AND account_status = 'ACTIVE'
        AND EXISTS (
            SELECT 1
            FROM public.patient_user_links pul
            JOIN public.recording_sessions rs ON rs.patient_id = pul.patient_id
            JOIN public.session_reviewer_assignments sra ON sra.session_id = rs.session_id
            WHERE pul.user_id = users.user_id
              AND pul.link_status = 'ACTIVE'
              AND public.internal_patient_in_active_tenant(pul.patient_id)
              AND rs.tenant_id = public.current_somnisense_tenant_id()
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    );

DROP POLICY IF EXISTS tenants_migrator_release_recipient_select ON public.tenants;
CREATE POLICY tenants_migrator_release_recipient_select
    ON public.tenants AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_clinician_reviewer')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND tenant_status = 'ACTIVE'
    );

DROP POLICY IF EXISTS tenant_memberships_migrator_release_recipient_select ON public.tenant_memberships;
CREATE POLICY tenant_memberships_migrator_release_recipient_select
    ON public.tenant_memberships AS PERMISSIVE FOR SELECT
    USING (
        CURRENT_USER = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_clinician_reviewer')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND tenant_role = 'patient'
        AND membership_status = 'ACTIVE'
        AND EXISTS (
            SELECT 1
            FROM public.patient_user_links pul
            JOIN public.recording_sessions rs ON rs.patient_id = pul.patient_id
            JOIN public.session_reviewer_assignments sra ON sra.session_id = rs.session_id
            WHERE pul.user_id = tenant_memberships.user_id
              AND pul.link_status = 'ACTIVE'
              AND public.internal_patient_in_active_tenant(pul.patient_id)
              AND rs.tenant_id = public.current_somnisense_tenant_id()
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    );

CREATE OR REPLACE FUNCTION public.internal_resolve_released_patient_recipient(
    p_patient_id UUID,
    p_session_id UUID,
    p_report_id UUID
)
RETURNS TABLE (user_id UUID, oidc_subject TEXT)
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
    SELECT u.user_id, u.oidc_subject
    FROM public.patient_user_links pul
    JOIN public.users u ON u.user_id = pul.user_id
    JOIN public.tenants t ON t.tenant_id = public.current_somnisense_tenant_id()
    JOIN public.tenant_memberships tm
      ON tm.tenant_id = t.tenant_id
     AND tm.user_id = u.user_id
    JOIN public.recording_sessions rs
      ON rs.session_id = p_session_id
     AND rs.patient_id = p_patient_id
     AND rs.tenant_id = t.tenant_id
    JOIN public.session_reviewer_assignments sra
      ON sra.session_id = rs.session_id
    JOIN public.clinical_reports cr
      ON cr.report_id = p_report_id
     AND cr.session_id = rs.session_id
     AND cr.patient_id = p_patient_id
     AND cr.tenant_id = t.tenant_id
    WHERE public.has_somnisense_role('ROLE_clinician_reviewer')
      AND pul.patient_id = p_patient_id
      AND pul.link_status = 'ACTIVE'
      AND public.internal_patient_in_active_tenant(pul.patient_id)
      AND t.tenant_status = 'ACTIVE'
      AND tm.tenant_role = 'patient'
      AND tm.membership_status = 'ACTIVE'
      AND u.account_status = 'ACTIVE'
      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
      AND cr.report_status = 'RELEASED'
      AND cr.released_at IS NOT NULL
    ORDER BY pul.created_at DESC, pul.link_id DESC
    LIMIT 1;
$$;

REVOKE ALL ON FUNCTION public.internal_resolve_released_patient_recipient(UUID) FROM PUBLIC, somnisense_app;
REVOKE ALL ON FUNCTION public.internal_resolve_released_patient_recipient(UUID, UUID, UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_resolve_released_patient_recipient(UUID, UUID, UUID) TO somnisense_app;
