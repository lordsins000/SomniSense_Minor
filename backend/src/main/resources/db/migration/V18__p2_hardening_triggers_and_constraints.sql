-- P2 Hardening Additive Flyway Migration:
-- 1. Finalized-session DB immutability triggers on study_asset_versions & asset_mapping_decisions.
-- 2. Partial unique index enforcing at most one current version per (session_id, logical_channel_key).
-- 3. Composite FK preventing cross-session mapping-decision references.
-- 4. Intra-tenant researcher ownership checks on write RLS policies.
-- Preserves V1-V17 untouched.

-- =============================================================================
-- 1. Finalized-Session Rejection Triggers (matches V7 stream_assets guard)
-- =============================================================================

CREATE OR REPLACE FUNCTION public.reject_finalized_p2_asset_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
DECLARE
    v_finalized_at TIMESTAMPTZ;
BEGIN
    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        SELECT rs.finalized_at
          INTO v_finalized_at
          FROM public.recording_sessions rs
         WHERE rs.session_id = NEW.session_id
           FOR KEY SHARE;
        IF v_finalized_at IS NOT NULL THEN
            RAISE EXCEPTION 'Cannot mutate P2 asset versions or mapping decisions on a finalized study session.'
                USING ERRCODE = '55000';
        END IF;
    END IF;

    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        SELECT rs.finalized_at
          INTO v_finalized_at
          FROM public.recording_sessions rs
         WHERE rs.session_id = OLD.session_id
           FOR KEY SHARE;
        IF v_finalized_at IS NOT NULL THEN
            RAISE EXCEPTION 'Cannot mutate P2 asset versions or mapping decisions on a finalized study session.'
                USING ERRCODE = '55000';
        END IF;
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.reject_finalized_p2_asset_mutation() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_sav_reject_finalized_session ON public.study_asset_versions;
CREATE TRIGGER trg_sav_reject_finalized_session
    BEFORE INSERT OR UPDATE ON public.study_asset_versions
    FOR EACH ROW EXECUTE FUNCTION public.reject_finalized_p2_asset_mutation();

DROP TRIGGER IF EXISTS trg_amd_reject_finalized_session ON public.asset_mapping_decisions;
CREATE TRIGGER trg_amd_reject_finalized_session
    BEFORE INSERT ON public.asset_mapping_decisions
    FOR EACH ROW EXECUTE FUNCTION public.reject_finalized_p2_asset_mutation();

-- =============================================================================
-- 2. Single-Current-Version Invariant & Cross-Session FK Integrity
-- =============================================================================

CREATE UNIQUE INDEX IF NOT EXISTS uq_sav_session_channel_current
    ON public.study_asset_versions (session_id, logical_channel_key)
    WHERE is_current = true;

CREATE UNIQUE INDEX IF NOT EXISTS uq_sav_session_asset_version
    ON public.study_asset_versions (session_id, asset_version_id);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.asset_mapping_decisions'::regclass
          AND conname = 'fk_amd_session_asset_version'
    ) THEN
        ALTER TABLE public.asset_mapping_decisions
            ADD CONSTRAINT fk_amd_session_asset_version
            FOREIGN KEY (session_id, asset_version_id)
            REFERENCES public.study_asset_versions (session_id, asset_version_id)
            ON DELETE RESTRICT;
    END IF;
END $$;

-- =============================================================================
-- 3. Intra-Tenant Owner Isolation on Write RLS Policies
--    (Matches V12 recording_sessions_update ownership discipline.)
-- =============================================================================

CREATE OR REPLACE FUNCTION public.internal_session_owned_by_actor(p_session_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
    SELECT COALESCE(
        p_session_id IS NOT NULL
        AND public.current_somnisense_actor_subject() IS NOT NULL
        AND EXISTS (
            SELECT 1
            FROM public.recording_sessions rs
            WHERE rs.session_id = p_session_id
              AND rs.owner_subject = public.current_somnisense_actor_subject()
        ),
        false
    );
$$;

REVOKE ALL ON FUNCTION public.internal_session_owned_by_actor(UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_session_owned_by_actor(UUID) TO somnisense_app;

DROP POLICY IF EXISTS sav_insert ON public.study_asset_versions;
CREATE POLICY sav_insert
    ON public.study_asset_versions AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
        AND public.internal_session_owned_by_actor(session_id)
        AND uploaded_by_subject = public.current_somnisense_actor_subject()
    );

DROP POLICY IF EXISTS sav_update ON public.study_asset_versions;
CREATE POLICY sav_update
    ON public.study_asset_versions AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
        AND public.internal_session_owned_by_actor(session_id)
    )
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
        AND public.internal_session_owned_by_actor(session_id)
    );

DROP POLICY IF EXISTS amd_insert ON public.asset_mapping_decisions;
CREATE POLICY amd_insert
    ON public.asset_mapping_decisions AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
        AND public.internal_session_owned_by_actor(session_id)
        AND decided_by_subject = public.current_somnisense_actor_subject()
    );

ALTER TABLE public.study_asset_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.study_asset_versions FORCE ROW LEVEL SECURITY;
ALTER TABLE public.asset_mapping_decisions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.asset_mapping_decisions FORCE ROW LEVEL SECURITY;
