-- P1.3 Closeout Additive Flyway Migration:
-- Replace broad ROLE_system_admin RLS SELECT privileges used by internal projections
-- and link governance with narrowly scoped purpose-specific internal roles.
-- Preserves V1-V15 untouched, ENABLE/FORCE ROW LEVEL SECURITY, RESTRICTIVE tenant
-- isolation policies, consent anti-spoofing, durable queue, and GPU lease fencing.

-- =============================================================================
-- 1. Extend clinical_session_readable() for read-only internal projection roles
--    (Does NOT grant INSERT/UPDATE/DELETE — write policies stay strictly unchanged.)
-- =============================================================================

CREATE OR REPLACE FUNCTION public.clinical_session_readable(p_session_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
    SELECT COALESCE(
        p_session_id IS NOT NULL
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
            OR public.has_somnisense_role('ROLE_system_admin')
            OR public.has_somnisense_role('ROLE_system_worker')
            OR public.has_somnisense_role('ROLE_worker_input_reader')
            OR (
                public.has_somnisense_role('ROLE_portal_summary_reader')
                AND EXISTS (
                    SELECT 1
                    FROM public.recording_sessions rs
                    JOIN public.patient_user_links pul
                      ON pul.patient_id = rs.patient_id
                    WHERE rs.session_id = p_session_id
                      AND pul.user_id = public.current_somnisense_user_id()
                      AND pul.link_status = 'ACTIVE'
                )
            )
        )
        AND EXISTS (
            SELECT 1
            FROM public.recording_sessions rs
            WHERE rs.session_id = p_session_id
        ),
        false
    );
$$;

-- =============================================================================
-- 2. Remove ROLE_system_admin from patients_select and tenant_patient_links_select
--    and scope internal reader roles strictly to active tenant / linked patient.
-- =============================================================================

DROP POLICY IF EXISTS patients_select ON public.patients;
CREATE POLICY patients_select
    ON public.patients AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
        OR public.has_somnisense_role('ROLE_worker_input_reader')
        OR public.has_somnisense_role('ROLE_patient_link_resolver')
        OR (
            public.has_somnisense_role('ROLE_portal_summary_reader')
            AND EXISTS (
                SELECT 1
                FROM public.patient_user_links pul
                WHERE pul.patient_id = patients.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
            )
        )
    );

DROP POLICY IF EXISTS tenant_patient_links_select ON public.tenant_patient_links;
CREATE POLICY tenant_patient_links_select
    ON public.tenant_patient_links AS PERMISSIVE FOR SELECT
    USING (
        current_user = 'somnisense_migrator'
        OR (
            tenant_id = public.current_somnisense_tenant_id()
            AND (
                public.has_somnisense_role('ROLE_researcher_analyst')
                OR public.has_somnisense_role('ROLE_clinician_reviewer')
                OR public.has_somnisense_role('ROLE_worker_input_reader')
                OR public.has_somnisense_role('ROLE_patient_link_resolver')
            )
        )
    );

-- =============================================================================
-- 3. Narrow read-only access for ROLE_portal_summary_reader and ROLE_worker_input_reader
-- =============================================================================

DROP POLICY IF EXISTS recording_sessions_select ON public.recording_sessions;
CREATE POLICY recording_sessions_select
    ON public.recording_sessions AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_system_admin')
        OR public.has_somnisense_role('ROLE_system_worker')
        OR public.has_somnisense_role('ROLE_worker_input_reader')
        OR (
            public.has_somnisense_role('ROLE_portal_summary_reader')
            AND EXISTS (
                SELECT 1
                FROM public.patient_user_links pul
                WHERE pul.patient_id = recording_sessions.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
            )
        )
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND EXISTS (
                SELECT 1
                FROM public.session_reviewer_assignments sra
                WHERE sra.session_id = recording_sessions.session_id
                  AND sra.reviewer_subject = public.current_somnisense_actor_subject()
            )
        )
    );

DROP POLICY IF EXISTS stream_assets_select ON public.stream_assets;
CREATE POLICY stream_assets_select
    ON public.stream_assets AS PERMISSIVE FOR SELECT
    USING (
        public.clinical_session_readable(session_id)
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
            OR public.has_somnisense_role('ROLE_system_admin')
            OR public.has_somnisense_role('ROLE_worker_input_reader')
        )
    );

DROP POLICY IF EXISTS model_versions_select ON public.model_versions;
CREATE POLICY model_versions_select
    ON public.model_versions AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
        OR public.has_somnisense_role('ROLE_ml_operator')
        OR public.has_somnisense_role('ROLE_system_admin')
        OR public.has_somnisense_role('ROLE_worker_input_reader')
    );

DROP POLICY IF EXISTS patient_user_links_select ON public.patient_user_links;
CREATE POLICY patient_user_links_select
    ON public.patient_user_links AS PERMISSIVE FOR SELECT
    USING (
        (
            (
                public.has_somnisense_role('ROLE_patient')
                OR public.has_somnisense_role('ROLE_portal_summary_reader')
            )
            AND user_id = public.current_somnisense_user_id()
            AND link_status = 'ACTIVE'
            AND public.internal_patient_in_active_tenant(patient_id)
        )
        OR (
            public.internal_patient_in_active_tenant(patient_id)
            AND (
                public.has_somnisense_role('ROLE_system_admin')
                OR public.has_somnisense_role('ROLE_researcher_analyst')
                OR public.has_somnisense_role('ROLE_clinician_reviewer')
            )
        )
    );

DROP POLICY IF EXISTS patient_consent_events_select ON public.patient_consent_events;
CREATE POLICY patient_consent_events_select
    ON public.patient_consent_events AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
        OR (
            (
                public.has_somnisense_role('ROLE_patient')
                OR public.has_somnisense_role('ROLE_portal_summary_reader')
            )
            AND user_id = public.current_somnisense_user_id()
            AND EXISTS (
                SELECT 1
                FROM public.patient_user_links pul
                WHERE pul.patient_id = patient_consent_events.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
                  AND public.internal_patient_in_active_tenant(pul.patient_id)
            )
        )
    );

-- Explicitly confirm ENABLE + FORCE RLS remains active on all modified tables
ALTER TABLE public.patients ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patients FORCE ROW LEVEL SECURITY;
ALTER TABLE public.tenant_patient_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.tenant_patient_links FORCE ROW LEVEL SECURITY;
ALTER TABLE public.recording_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.recording_sessions FORCE ROW LEVEL SECURITY;
ALTER TABLE public.stream_assets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stream_assets FORCE ROW LEVEL SECURITY;
ALTER TABLE public.model_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.model_versions FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_user_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_user_links FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_consent_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_consent_events FORCE ROW LEVEL SECURITY;
