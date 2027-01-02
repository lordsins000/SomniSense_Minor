-- M1 Workstream A — Forward-Only Flyway Migration (V26):
-- Resolve BLK-05-RLS least-privilege defects identified in Phase 0 backend audit.
-- Strictly preserves V1-V25 untouched, ENABLE/FORCE ROW LEVEL SECURITY,
-- RESTRICTIVE tenant isolation policies, and legitimate governance access.
--
-- Changes:
--   1. Remove ROLE_system_admin from clinical_session_readable().
--   2. Remove ROLE_system_admin from recording_sessions_{select,insert,update}
--      and add explicit active-tenant scoping directly in recording_sessions_select.
--   3. Remove ROLE_system_admin from:
--        - stream_assets_{select,insert}
--        - signal_quality_assessments_{select,insert}
--        - prediction_runs_{insert,update}
--        - predicted_event_intervals_select
--   4. Re-assert ENABLE + FORCE ROW LEVEL SECURITY on all 5 clinical tables.
--
-- Preserves legitimate admin governance access on users, tenants, platform_roles,
-- tenant_memberships, audit_logs, model_versions, patient_user_links,
-- session_reviewer_assignments, session_tenant_map, and session_owner_user_map.

-- =============================================================================
-- 1. Tighten clinical_session_readable() (remove ROLE_system_admin)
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
-- 2. recording_sessions — remove ROLE_system_admin & add direct tenant scope
-- =============================================================================

DROP POLICY IF EXISTS recording_sessions_select ON public.recording_sessions;
CREATE POLICY recording_sessions_select
    ON public.recording_sessions AS PERMISSIVE FOR SELECT
    USING (
        (
            tenant_id = public.current_somnisense_tenant_id()
            OR (tenant_id IS NULL AND public.internal_session_in_active_tenant(session_id))
        )
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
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
        )
    );

DROP POLICY IF EXISTS recording_sessions_insert ON public.recording_sessions;
CREATE POLICY recording_sessions_insert
    ON public.recording_sessions AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND owner_subject = public.current_somnisense_actor_subject()
        AND public.internal_patient_in_active_tenant(patient_id)
    );

DROP POLICY IF EXISTS recording_sessions_update ON public.recording_sessions;
CREATE POLICY recording_sessions_update
    ON public.recording_sessions AS PERMISSIVE FOR UPDATE
    USING (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            AND owner_subject = public.current_somnisense_actor_subject()
        )
        OR public.has_somnisense_role('ROLE_system_worker')
    )
    WITH CHECK (
        (
            (
                public.has_somnisense_role('ROLE_researcher_analyst')
                AND owner_subject = public.current_somnisense_actor_subject()
            )
            OR public.has_somnisense_role('ROLE_system_worker')
        )
        AND public.internal_patient_in_active_tenant(patient_id)
    );

-- =============================================================================
-- 3. stream_assets — remove ROLE_system_admin
-- =============================================================================

DROP POLICY IF EXISTS stream_assets_select ON public.stream_assets;
CREATE POLICY stream_assets_select
    ON public.stream_assets AS PERMISSIVE FOR SELECT
    USING (
        public.clinical_session_readable(session_id)
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
            OR public.has_somnisense_role('ROLE_worker_input_reader')
        )
    );

DROP POLICY IF EXISTS stream_assets_insert ON public.stream_assets;
CREATE POLICY stream_assets_insert
    ON public.stream_assets AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.clinical_session_readable(session_id)
        AND public.has_somnisense_role('ROLE_researcher_analyst')
    );

-- =============================================================================
-- 4. signal_quality_assessments — remove ROLE_system_admin
-- =============================================================================

DROP POLICY IF EXISTS signal_quality_assessments_select ON public.signal_quality_assessments;
CREATE POLICY signal_quality_assessments_select
    ON public.signal_quality_assessments AS PERMISSIVE FOR SELECT
    USING (
        public.clinical_session_readable(session_id)
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
        )
    );

DROP POLICY IF EXISTS signal_quality_assessments_insert ON public.signal_quality_assessments;
CREATE POLICY signal_quality_assessments_insert
    ON public.signal_quality_assessments AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.clinical_session_readable(session_id)
        AND public.has_somnisense_role('ROLE_researcher_analyst')
    );

-- =============================================================================
-- 5. prediction_runs — remove ROLE_system_admin
-- =============================================================================

DROP POLICY IF EXISTS prediction_runs_insert ON public.prediction_runs;
CREATE POLICY prediction_runs_insert
    ON public.prediction_runs AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.clinical_session_readable(session_id)
        AND public.has_somnisense_role('ROLE_researcher_analyst')
    );

DROP POLICY IF EXISTS prediction_runs_update ON public.prediction_runs;
CREATE POLICY prediction_runs_update
    ON public.prediction_runs AS PERMISSIVE FOR UPDATE
    USING (
        (
            public.clinical_session_readable(session_id)
            AND (
                public.has_somnisense_role('ROLE_researcher_analyst')
                OR public.has_somnisense_role('ROLE_system_worker')
            )
        )
        OR (
            public.has_somnisense_role('ROLE_system_recovery')
            AND public.internal_session_in_active_tenant(session_id)
            AND job_status IN (
                'QUEUED', 'LOADING_CHECKPOINTS', 'EXTRACTING_FEATURES',
                'INFERRING', 'CALIBRATING', 'POSTPROCESSING'
            )
        )
    )
    WITH CHECK (
        (
            public.clinical_session_readable(session_id)
            AND (
                public.has_somnisense_role('ROLE_researcher_analyst')
                OR public.has_somnisense_role('ROLE_system_worker')
            )
        )
        OR (
            public.has_somnisense_role('ROLE_system_recovery')
            AND public.internal_session_in_active_tenant(session_id)
            AND job_status = 'FAILED'
            AND error_code = 'ORPHANED_BY_RESTART'
        )
    );

-- =============================================================================
-- 6. predicted_event_intervals — remove ROLE_system_admin
-- =============================================================================

DROP POLICY IF EXISTS predicted_event_intervals_select ON public.predicted_event_intervals;
CREATE POLICY predicted_event_intervals_select
    ON public.predicted_event_intervals AS PERMISSIVE FOR SELECT
    USING (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
        )
        AND EXISTS (
            SELECT 1
            FROM public.prediction_runs pr
            WHERE pr.run_id = predicted_event_intervals.run_id
        )
    );

-- =============================================================================
-- 7. Re-assert ENABLE + FORCE ROW LEVEL SECURITY on all 5 tables
-- =============================================================================

ALTER TABLE public.recording_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.recording_sessions FORCE ROW LEVEL SECURITY;
ALTER TABLE public.stream_assets ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stream_assets FORCE ROW LEVEL SECURITY;
ALTER TABLE public.signal_quality_assessments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.signal_quality_assessments FORCE ROW LEVEL SECURITY;
ALTER TABLE public.prediction_runs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.prediction_runs FORCE ROW LEVEL SECURITY;
ALTER TABLE public.predicted_event_intervals ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.predicted_event_intervals FORCE ROW LEVEL SECURITY;
