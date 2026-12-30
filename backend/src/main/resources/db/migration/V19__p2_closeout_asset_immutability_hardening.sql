-- P2 Closeout Additive Flyway Migration (V19):
-- 1. Lock logical_channel_key, stream_kind, detection/mapping/validation/extracted-metadata
--    fields on study_asset_versions so UPDATE may ONLY perform is_current: true -> false.
-- 2. Prevent is_current: false -> true resurrection transitions.
-- 3. Add explicit tenant check inside internal_session_owned_by_actor(UUID) for defense-in-depth.
-- 4. Add composite session-scoped FKs for source_asset_version_id and supersedes_version_id.
-- Preserves V1-V18 untouched.

-- =============================================================================
-- 1. Strict Immutable Row Trigger on study_asset_versions
--    Only allows transitioning is_current from true -> false (superseding).
--    Legitimate replacement and remapping insert NEW immutable asset version rows.
-- =============================================================================

CREATE OR REPLACE FUNCTION public.enforce_study_asset_version_immutability()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'study_asset_versions rows are immutable and cannot be deleted.'
            USING ERRCODE = '55000';
    END IF;

    IF OLD.is_current = false AND NEW.is_current = true THEN
        RAISE EXCEPTION 'study_asset_versions.is_current cannot transition from false back to true.'
            USING ERRCODE = '55000';
    END IF;

    IF NEW.asset_version_id IS DISTINCT FROM OLD.asset_version_id
       OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
       OR NEW.session_id IS DISTINCT FROM OLD.session_id
       OR NEW.stream_kind IS DISTINCT FROM OLD.stream_kind
       OR NEW.logical_channel_key IS DISTINCT FROM OLD.logical_channel_key
       OR NEW.version_number IS DISTINCT FROM OLD.version_number
       OR NEW.asset_role IS DISTINCT FROM OLD.asset_role
       OR NEW.source_asset_version_id IS DISTINCT FROM OLD.source_asset_version_id
       OR NEW.supersedes_version_id IS DISTINCT FROM OLD.supersedes_version_id
       OR NEW.transformation_provenance_json IS DISTINCT FROM OLD.transformation_provenance_json
       OR NEW.original_filename IS DISTINCT FROM OLD.original_filename
       OR NEW.storage_uri IS DISTINCT FROM OLD.storage_uri
       OR NEW.sha256_hex IS DISTINCT FROM OLD.sha256_hex
       OR NEW.byte_size IS DISTINCT FROM OLD.byte_size
       OR NEW.detected_format IS DISTINCT FROM OLD.detected_format
       OR NEW.detection_confidence IS DISTINCT FROM OLD.detection_confidence
       OR NEW.detection_evidence_json IS DISTINCT FROM OLD.detection_evidence_json
       OR NEW.mapping_status IS DISTINCT FROM OLD.mapping_status
       OR NEW.sample_rate_hz IS DISTINCT FROM OLD.sample_rate_hz
       OR NEW.duration_seconds IS DISTINCT FROM OLD.duration_seconds
       OR NEW.audio_channels IS DISTINCT FROM OLD.audio_channels
       OR NEW.recording_coverage_start_s IS DISTINCT FROM OLD.recording_coverage_start_s
       OR NEW.recording_coverage_end_s IS DISTINCT FROM OLD.recording_coverage_end_s
       OR NEW.clock_timezone IS DISTINCT FROM OLD.clock_timezone
       OR NEW.clock_uncertainty_note IS DISTINCT FROM OLD.clock_uncertainty_note
       OR NEW.validation_status IS DISTINCT FROM OLD.validation_status
       OR NEW.validation_findings_json IS DISTINCT FROM OLD.validation_findings_json
       OR NEW.upload_idempotency_key IS DISTINCT FROM OLD.upload_idempotency_key
       OR NEW.uploaded_by_subject IS DISTINCT FROM OLD.uploaded_by_subject
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'study_asset_versions fields are immutable; only is_current true -> false is permitted.'
            USING ERRCODE = '55000';
    END IF;

    RETURN NEW;
END;
$$;

-- =============================================================================
-- 2. Defense-in-Depth: Explicit Tenant Predicate in internal_session_owned_by_actor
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
        AND public.internal_session_in_active_tenant(p_session_id)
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

-- =============================================================================
-- 3. Composite Session-Scoped Lineage FKs on study_asset_versions
-- =============================================================================

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.study_asset_versions'::regclass
          AND conname = 'fk_sav_session_source_version'
    ) THEN
        ALTER TABLE public.study_asset_versions
            ADD CONSTRAINT fk_sav_session_source_version
            FOREIGN KEY (session_id, source_asset_version_id)
            REFERENCES public.study_asset_versions (session_id, asset_version_id)
            ON DELETE RESTRICT;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.study_asset_versions'::regclass
          AND conname = 'fk_sav_session_supersedes_version'
    ) THEN
        ALTER TABLE public.study_asset_versions
            ADD CONSTRAINT fk_sav_session_supersedes_version
            FOREIGN KEY (session_id, supersedes_version_id)
            REFERENCES public.study_asset_versions (session_id, asset_version_id)
            ON DELETE RESTRICT;
    END IF;
END $$;

ALTER TABLE public.study_asset_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.study_asset_versions FORCE ROW LEVEL SECURITY;
ALTER TABLE public.asset_mapping_decisions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.asset_mapping_decisions FORCE ROW LEVEL SECURITY;
