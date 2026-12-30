-- P2 Additive Flyway Migration: Study Metadata Lifecycle (F-027),
-- Immutable Multi-File Asset Versioning (F-025), Original Asset Access Support (F-017a),
-- Append-Only Mapping Decision History, and Model-Aware Validation Persistence.
-- Preserves V1-V16 untouched, ENABLE/FORCE ROW LEVEL SECURITY, least-privilege roles,
-- V7 finalization immutability, durable queue, and GPU lease fencing.

-- =============================================================================
-- 1. Study Metadata & Separate Clinical Workflow Status on recording_sessions
-- =============================================================================

ALTER TABLE public.recording_sessions
    ADD COLUMN IF NOT EXISTS study_title TEXT,
    ADD COLUMN IF NOT EXISTS study_type TEXT NOT NULL DEFAULT 'OVERNIGHT_PSG',
    ADD COLUMN IF NOT EXISTS recording_started_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS recording_ended_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS recording_timezone TEXT,
    ADD COLUMN IF NOT EXISTS device_metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS study_notes TEXT,
    ADD COLUMN IF NOT EXISTS clinical_workflow_status TEXT NOT NULL DEFAULT 'DRAFT',
    ADD COLUMN IF NOT EXISTS idempotency_key TEXT,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS updated_by_subject TEXT;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_study_title_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_study_title_len CHECK (study_title IS NULL OR pg_catalog.char_length(study_title) <= 160);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_study_type') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_study_type CHECK (study_type IN ('OVERNIGHT_PSG','HOME_SLEEP_TEST','RESPIRATORY_AUDIO_SCREEN','RESEARCH_PROTOCOL'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_recording_tz_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_recording_tz_len CHECK (recording_timezone IS NULL OR pg_catalog.char_length(recording_timezone) <= 64);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_recording_range') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_recording_range CHECK (recording_ended_at IS NULL OR recording_started_at IS NULL OR recording_ended_at >= recording_started_at);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_study_notes_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_study_notes_len CHECK (study_notes IS NULL OR pg_catalog.char_length(study_notes) <= 2000);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_clinical_workflow_status') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_clinical_workflow_status CHECK (
            clinical_workflow_status IN ('DRAFT','UPLOADED','SUBMITTED_FOR_PROCESSING','IN_REVIEW','APPROVED','RETURNED_FOR_CORRECTION','RELEASED')
        );
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_updated_by_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_updated_by_len CHECK (updated_by_subject IS NULL OR pg_catalog.char_length(updated_by_subject) <= 255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_idempotency_key_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_idempotency_key_len CHECK (idempotency_key IS NULL OR pg_catalog.char_length(idempotency_key) <= 128);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_recording_sessions_tenant_owner_idem
    ON public.recording_sessions (tenant_id, owner_subject, idempotency_key)
    WHERE tenant_id IS NOT NULL AND idempotency_key IS NOT NULL;

-- =============================================================================
-- 2. Immutable Recording Asset Versions (F-025 / F-017a)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.study_asset_versions (
    asset_version_id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id                     UUID NOT NULL REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT,
    session_id                    UUID NOT NULL REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE,
    stream_kind                   TEXT CHECK (stream_kind IS NULL OR stream_kind IN ('RAW_AUDIO_WAV','SPO2_1HZ_CSV','HR_1HZ_CSV','ANNOTATIONS_JSON')),
    logical_channel_key           TEXT NOT NULL CHECK (pg_catalog.char_length(logical_channel_key) BETWEEN 1 AND 128),
    version_number                INTEGER NOT NULL CHECK (version_number >= 1),
    asset_role                    TEXT NOT NULL DEFAULT 'ORIGINAL' CHECK (asset_role IN ('ORIGINAL','DERIVED')),
    source_asset_version_id       UUID REFERENCES public.study_asset_versions(asset_version_id) ON DELETE RESTRICT,
    supersedes_version_id         UUID REFERENCES public.study_asset_versions(asset_version_id) ON DELETE RESTRICT,
    transformation_provenance_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    original_filename             TEXT NOT NULL CHECK (pg_catalog.char_length(original_filename) BETWEEN 1 AND 255),
    storage_uri                   TEXT NOT NULL CHECK (pg_catalog.char_length(storage_uri) BETWEEN 1 AND 512),
    sha256_hex                    CHAR(64) NOT NULL CHECK (sha256_hex ~ '^[a-f0-9]{64}$'),
    byte_size                     BIGINT NOT NULL CHECK (byte_size > 0),
    detected_format               TEXT NOT NULL CHECK (detected_format IN ('WAV_PCM16','WAV_OTHER','CSV','JSON','UNKNOWN')),
    detection_confidence          TEXT NOT NULL CHECK (detection_confidence IN ('HIGH','MEDIUM','LOW','AMBIGUOUS','MANUAL','UNSUPPORTED')),
    detection_evidence_json       JSONB NOT NULL DEFAULT '{}'::jsonb,
    mapping_status                TEXT NOT NULL CHECK (mapping_status IN ('AUTO_MAPPED','NEEDS_MAPPING','USER_CONFIRMED','REJECTED','UNSUPPORTED')),
    sample_rate_hz                INTEGER CHECK (sample_rate_hz IS NULL OR sample_rate_hz > 0),
    duration_seconds              DOUBLE PRECISION CHECK (duration_seconds IS NULL OR duration_seconds >= 0.0),
    audio_channels                INTEGER CHECK (audio_channels IS NULL OR audio_channels > 0),
    recording_coverage_start_s    DOUBLE PRECISION,
    recording_coverage_end_s      DOUBLE PRECISION,
    clock_timezone                TEXT CHECK (clock_timezone IS NULL OR pg_catalog.char_length(clock_timezone) <= 64),
    clock_uncertainty_note        TEXT CHECK (clock_uncertainty_note IS NULL OR pg_catalog.char_length(clock_uncertainty_note) <= 500),
    validation_status             TEXT NOT NULL CHECK (validation_status IN ('PASS','WARNING','ERROR','UNKNOWN')),
    validation_findings_json      JSONB NOT NULL DEFAULT '[]'::jsonb,
    upload_idempotency_key        TEXT CHECK (upload_idempotency_key IS NULL OR pg_catalog.char_length(upload_idempotency_key) <= 128),
    uploaded_by_subject           TEXT NOT NULL CHECK (pg_catalog.char_length(uploaded_by_subject) BETWEEN 1 AND 255),
    created_at                    TIMESTAMPTZ NOT NULL DEFAULT now(),
    is_current                    BOOLEAN NOT NULL DEFAULT true,
    CONSTRAINT chk_sav_derived_requires_source CHECK (asset_role <> 'DERIVED' OR source_asset_version_id IS NOT NULL),
    CONSTRAINT chk_sav_coverage_range CHECK (recording_coverage_end_s IS NULL OR recording_coverage_start_s IS NULL OR recording_coverage_end_s >= recording_coverage_start_s),
    UNIQUE (session_id, logical_channel_key, version_number)
);

CREATE INDEX IF NOT EXISTS idx_sav_session_current ON public.study_asset_versions (session_id, is_current, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_sav_tenant_session ON public.study_asset_versions (tenant_id, session_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_sav_session_upload_idem
    ON public.study_asset_versions (session_id, upload_idempotency_key)
    WHERE upload_idempotency_key IS NOT NULL;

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
    IF NEW.asset_version_id IS DISTINCT FROM OLD.asset_version_id
       OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
       OR NEW.session_id IS DISTINCT FROM OLD.session_id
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
       OR NEW.upload_idempotency_key IS DISTINCT FROM OLD.upload_idempotency_key
       OR NEW.uploaded_by_subject IS DISTINCT FROM OLD.uploaded_by_subject
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'Immutable provenance/byte fields of study_asset_versions cannot be modified.'
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_study_asset_versions_immutable ON public.study_asset_versions;
CREATE TRIGGER trg_study_asset_versions_immutable
    BEFORE UPDATE OR DELETE ON public.study_asset_versions
    FOR EACH ROW EXECUTE FUNCTION public.enforce_study_asset_version_immutability();

-- =============================================================================
-- 3. Append-Only Mapping Decision Audit History
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.asset_mapping_decisions (
    decision_id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT,
    session_id              UUID NOT NULL REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE,
    asset_version_id        UUID NOT NULL REFERENCES public.study_asset_versions(asset_version_id) ON DELETE RESTRICT,
    prior_stream_kind       TEXT,
    assigned_stream_kind    TEXT NOT NULL CHECK (assigned_stream_kind IN ('RAW_AUDIO_WAV','SPO2_1HZ_CSV','HR_1HZ_CSV','ANNOTATIONS_JSON')),
    timestamp_column        TEXT CHECK (timestamp_column IS NULL OR pg_catalog.char_length(timestamp_column) <= 128),
    measurement_column      TEXT CHECK (measurement_column IS NULL OR pg_catalog.char_length(measurement_column) <= 128),
    timezone_override       TEXT CHECK (timezone_override IS NULL OR pg_catalog.char_length(timezone_override) <= 64),
    decision_source         TEXT NOT NULL CHECK (decision_source IN ('AUTO_DETECTED','USER_CONFIRMED','USER_CORRECTED')),
    rationale               TEXT CHECK (rationale IS NULL OR pg_catalog.char_length(rationale) <= 500),
    decided_by_subject      TEXT NOT NULL CHECK (pg_catalog.char_length(decided_by_subject) BETWEEN 1 AND 255),
    decided_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_amd_asset_version ON public.asset_mapping_decisions (asset_version_id, decided_at DESC);
CREATE INDEX IF NOT EXISTS idx_amd_session ON public.asset_mapping_decisions (session_id, decided_at DESC);

CREATE OR REPLACE FUNCTION public.reject_asset_mapping_decision_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    RAISE EXCEPTION 'asset_mapping_decisions rows are append-only and immutable.'
        USING ERRCODE = '55000';
END;
$$;

DROP TRIGGER IF EXISTS trg_asset_mapping_decisions_append_only ON public.asset_mapping_decisions;
CREATE TRIGGER trg_asset_mapping_decisions_append_only
    BEFORE UPDATE OR DELETE ON public.asset_mapping_decisions
    FOR EACH ROW EXECUTE FUNCTION public.reject_asset_mapping_decision_mutation();

-- =============================================================================
-- 4. Least-Privilege Tenant RLS Policies (No patient, No system_admin)
-- =============================================================================

REVOKE ALL ON public.study_asset_versions FROM PUBLIC;
REVOKE ALL ON public.asset_mapping_decisions FROM PUBLIC;
GRANT SELECT, INSERT, UPDATE ON public.study_asset_versions TO somnisense_app;
GRANT SELECT, INSERT ON public.asset_mapping_decisions TO somnisense_app;

ALTER TABLE public.study_asset_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.study_asset_versions FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS sav_restrictive_tenant ON public.study_asset_versions;
CREATE POLICY sav_restrictive_tenant
    ON public.study_asset_versions AS RESTRICTIVE FOR ALL
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

DROP POLICY IF EXISTS sav_select ON public.study_asset_versions;
CREATE POLICY sav_select
    ON public.study_asset_versions AS PERMISSIVE FOR SELECT
    USING (
        public.internal_session_in_active_tenant(session_id)
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND EXISTS (
                    SELECT 1 FROM public.session_reviewer_assignments sra
                    WHERE sra.session_id = study_asset_versions.session_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
            )
        )
    );

DROP POLICY IF EXISTS sav_insert ON public.study_asset_versions;
CREATE POLICY sav_insert
    ON public.study_asset_versions AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
        AND uploaded_by_subject = public.current_somnisense_actor_subject()
    );

DROP POLICY IF EXISTS sav_update ON public.study_asset_versions;
CREATE POLICY sav_update
    ON public.study_asset_versions AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
    )
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
    );

ALTER TABLE public.asset_mapping_decisions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.asset_mapping_decisions FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS amd_restrictive_tenant ON public.asset_mapping_decisions;
CREATE POLICY amd_restrictive_tenant
    ON public.asset_mapping_decisions AS RESTRICTIVE FOR ALL
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

DROP POLICY IF EXISTS amd_select ON public.asset_mapping_decisions;
CREATE POLICY amd_select
    ON public.asset_mapping_decisions AS PERMISSIVE FOR SELECT
    USING (
        public.internal_session_in_active_tenant(session_id)
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND EXISTS (
                    SELECT 1 FROM public.session_reviewer_assignments sra
                    WHERE sra.session_id = asset_mapping_decisions.session_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
            )
        )
    );

DROP POLICY IF EXISTS amd_insert ON public.asset_mapping_decisions;
CREATE POLICY amd_insert
    ON public.asset_mapping_decisions AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
        AND decided_by_subject = public.current_somnisense_actor_subject()
    );
