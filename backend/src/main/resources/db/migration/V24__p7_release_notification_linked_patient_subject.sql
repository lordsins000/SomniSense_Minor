-- P7 Release-Blocker Fix Additive Flyway Migration (V24):
-- Strictly preserves V1-V23 untouched, ENABLE/FORCE ROW LEVEL SECURITY, and least-privilege roles.
--
-- Root cause discovered by live P7 Spring Boot + PostgreSQL 19 E2E verification:
--   ClinicalReportService.releaseReportToPatient runs under ROLE_clinician_reviewer and attempted to
--   hydrate the linked patient's LAZY UserEntity proxy from public.users. V12 users_select denies
--   ROLE_clinician_reviewer access to other users' rows, causing Hibernate EntityNotFoundException
--   (HTTP 500 INTERNAL_ERROR) whenever releasing a report to an actively linked patient.
--
-- Least-privilege fix:
--   Instead of widening users_select directly, expose only (user_id, oidc_subject) through a
--   strictly scoped SECURITY DEFINER function guarded by:
--     1. Caller holds ROLE_clinician_reviewer.
--     2. Patient belongs to current_somnisense_tenant_id().
--     3. Caller is explicitly assigned to a session for that patient in the active tenant.
--     4. Link is ACTIVE and user account_status is ACTIVE.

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
              AND rs.tenant_id = public.current_somnisense_tenant_id()
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    );

CREATE OR REPLACE FUNCTION public.internal_resolve_released_patient_recipient(p_patient_id UUID)
RETURNS TABLE (user_id UUID, oidc_subject TEXT)
LANGUAGE sql
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
    SELECT u.user_id, u.oidc_subject
    FROM public.patient_user_links pul
    JOIN public.users u ON u.user_id = pul.user_id
    WHERE public.has_somnisense_role('ROLE_clinician_reviewer')
      AND pul.patient_id = p_patient_id
      AND pul.link_status = 'ACTIVE'
      AND public.internal_patient_in_active_tenant(pul.patient_id)
      AND u.account_status = 'ACTIVE'
      AND EXISTS (
          SELECT 1
          FROM public.recording_sessions rs
          JOIN public.session_reviewer_assignments sra ON sra.session_id = rs.session_id
          WHERE rs.patient_id = p_patient_id
            AND rs.tenant_id = public.current_somnisense_tenant_id()
            AND sra.reviewer_subject = public.current_somnisense_actor_subject()
      )
    LIMIT 1;
$$;

REVOKE ALL ON FUNCTION public.internal_resolve_released_patient_recipient(UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_resolve_released_patient_recipient(UUID) TO somnisense_app;
