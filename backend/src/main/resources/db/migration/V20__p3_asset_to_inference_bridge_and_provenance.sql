-- P3 Additive Flyway Migration (V20):
-- Asset-to-Inference Bridge, Immutable Prediction Run Input Provenance,
-- Run Submission Idempotency, and Worker Read Access for study_asset_versions.
-- Preserves V1-V19 untouched, ENABLE/FORCE ROW LEVEL SECURITY, least-privilege roles,
-- worker/GPU fencing, and V9/V13/V14 durable queue invariants.

-- =============================================================================
-- 1. Immutable Provenance Columns & Idempotency Index on prediction_runs
-- =============================================================================

ALTER TABLE public.prediction_runs
    ADD COLUMN IF NOT EXISTS asset_source TEXT,
    ADD COLUMN IF NOT EXISTS input_contract_version TEXT,
    ADD COLUMN IF NOT EXISTS input_snapshot_sha256 CHAR(64),
    ADD COLUMN IF NOT EXISTS model_bundle_sha256 CHAR(64),
    ADD COLUMN IF NOT EXISTS model_manifest_uri TEXT,
    ADD COLUMN IF NOT EXISTS preprocessing_digest CHAR(64),
    ADD COLUMN IF NOT EXISTS runtime_version TEXT,
    ADD COLUMN IF NOT EXISTS idempotency_key TEXT,
    ADD COLUMN IF NOT EXISTS started_at TIMESTAMPTZ;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_asset_source') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_asset_source
            CHECK (asset_source IS NULL OR asset_source IN ('STUDY_ASSET_VERSIONS','LEGACY_STREAM_ASSETS'));
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_input_contract_len') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_input_contract_len
            CHECK (input_contract_version IS NULL OR pg_catalog.char_length(input_contract_version) <= 64);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_input_snapshot_sha256') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_input_snapshot_sha256
            CHECK (input_snapshot_sha256 IS NULL OR input_snapshot_sha256 ~ '^[a-f0-9]{64}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_model_bundle_sha256') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_model_bundle_sha256
            CHECK (model_bundle_sha256 IS NULL OR model_bundle_sha256 ~ '^[a-f0-9]{64}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_model_manifest_len') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_model_manifest_len
            CHECK (model_manifest_uri IS NULL OR pg_catalog.char_length(model_manifest_uri) <= 512);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_preprocessing_digest') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_preprocessing_digest
            CHECK (preprocessing_digest IS NULL OR preprocessing_digest ~ '^[a-f0-9]{64}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_runtime_version_len') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_runtime_version_len
            CHECK (runtime_version IS NULL OR pg_catalog.char_length(runtime_version) <= 64);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.prediction_runs'::regclass AND conname = 'chk_pr_idempotency_key_len') THEN
        ALTER TABLE public.prediction_runs ADD CONSTRAINT chk_pr_idempotency_key_len
            CHECK (idempotency_key IS NULL OR pg_catalog.char_length(idempotency_key) <= 128);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_prediction_runs_session_run
    ON public.prediction_runs (session_id, run_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_prediction_runs_session_idem
    ON public.prediction_runs (session_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

-- Extend V9 prediction_runs lineage immutability trigger (preserving all V9 checks)
CREATE OR REPLACE FUNCTION public.enforce_prediction_run_lineage_immutability()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    IF NEW.run_id IS DISTINCT FROM OLD.run_id
        OR NEW.session_id IS DISTINCT FROM OLD.session_id
        OR NEW.model_version_id IS DISTINCT FROM OLD.model_version_id
        OR NEW.sync_contract_used IS DISTINCT FROM OLD.sync_contract_used
        OR NEW.operating_regime IS DISTINCT FROM OLD.operating_regime
        OR NEW.qc_rule_profile IS DISTINCT FROM OLD.qc_rule_profile
        OR NEW.calibration_status IS DISTINCT FROM OLD.calibration_status
        OR NEW.apply_quality_safety_rules IS DISTINCT FROM OLD.apply_quality_safety_rules
        OR NEW.created_at IS DISTINCT FROM OLD.created_at
        OR NEW.quality_assessment_id IS DISTINCT FROM OLD.quality_assessment_id
        OR NEW.asset_source IS DISTINCT FROM OLD.asset_source
        OR NEW.input_contract_version IS DISTINCT FROM OLD.input_contract_version
        OR NEW.input_snapshot_sha256 IS DISTINCT FROM OLD.input_snapshot_sha256
        OR NEW.model_bundle_sha256 IS DISTINCT FROM OLD.model_bundle_sha256
        OR NEW.model_manifest_uri IS DISTINCT FROM OLD.model_manifest_uri
        OR NEW.idempotency_key IS DISTINCT FROM OLD.idempotency_key
        OR (OLD.preprocessing_digest IS NOT NULL AND NEW.preprocessing_digest IS DISTINCT FROM OLD.preprocessing_digest)
        OR (OLD.runtime_version IS NOT NULL AND NEW.runtime_version IS DISTINCT FROM OLD.runtime_version)
        OR (OLD.started_at IS NOT NULL AND NEW.started_at IS DISTINCT FROM OLD.started_at) THEN
        RAISE EXCEPTION 'Cannot modify immutable configuration, asset snapshot, or quality lineage on prediction run %', OLD.run_id
            USING ERRCODE = '23514';
    END IF;

    IF OLD.job_status IN ('COMPLETED', 'ABSTAINED_FULL', 'FAILED') THEN
        RAISE EXCEPTION 'Cannot update terminal prediction run % (status=%)', OLD.run_id, OLD.job_status
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;

-- =============================================================================
-- 2. Immutable Pinned Input Snapshot Table: prediction_run_asset_inputs
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.prediction_run_asset_inputs (
    input_id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id              UUID NOT NULL REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT,
    session_id             UUID NOT NULL REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE,
    run_id                 UUID NOT NULL,
    stream_kind            TEXT NOT NULL CHECK (stream_kind IN ('RAW_AUDIO_WAV','SPO2_1HZ_CSV','HR_1HZ_CSV','ANNOTATIONS_JSON')),
    asset_source           TEXT NOT NULL CHECK (asset_source IN ('STUDY_ASSET_VERSIONS','LEGACY_STREAM_ASSETS')),
    asset_version_id       UUID,
    legacy_stream_asset_id UUID REFERENCES public.stream_assets(asset_id) ON DELETE RESTRICT,
    version_number         INTEGER CHECK (version_number IS NULL OR version_number >= 1),
    storage_uri            TEXT NOT NULL CHECK (pg_catalog.char_length(storage_uri) BETWEEN 1 AND 512),
    sha256_hex             CHAR(64) NOT NULL CHECK (sha256_hex ~ '^[a-f0-9]{64}$'),
    byte_size              BIGINT NOT NULL CHECK (byte_size > 0),
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (run_id, stream_kind),
    CONSTRAINT fk_prai_session_run
        FOREIGN KEY (session_id, run_id)
        REFERENCES public.prediction_runs (session_id, run_id)
        ON DELETE CASCADE,
    CONSTRAINT fk_prai_session_asset_version
        FOREIGN KEY (session_id, asset_version_id)
        REFERENCES public.study_asset_versions (session_id, asset_version_id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_prai_source_binding CHECK (
        (asset_source = 'STUDY_ASSET_VERSIONS' AND asset_version_id IS NOT NULL AND legacy_stream_asset_id IS NULL)
        OR (asset_source = 'LEGACY_STREAM_ASSETS' AND legacy_stream_asset_id IS NOT NULL AND asset_version_id IS NULL)
    )
);

CREATE INDEX IF NOT EXISTS idx_prai_run_id ON public.prediction_run_asset_inputs (run_id);
CREATE INDEX IF NOT EXISTS idx_prai_session_id ON public.prediction_run_asset_inputs (session_id);
CREATE INDEX IF NOT EXISTS idx_prai_asset_version_id ON public.prediction_run_asset_inputs (asset_version_id)
    WHERE asset_version_id IS NOT NULL;

CREATE OR REPLACE FUNCTION public.reject_prediction_run_asset_input_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    RAISE EXCEPTION 'prediction_run_asset_inputs rows are append-only and immutable.'
        USING ERRCODE = '55000';
END;
$$;

REVOKE ALL ON FUNCTION public.reject_prediction_run_asset_input_mutation() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_prediction_run_asset_inputs_immutable ON public.prediction_run_asset_inputs;
CREATE TRIGGER trg_prediction_run_asset_inputs_immutable
    BEFORE UPDATE OR DELETE ON public.prediction_run_asset_inputs
    FOR EACH ROW EXECUTE FUNCTION public.reject_prediction_run_asset_input_mutation();

-- =============================================================================
-- 3. Least-Privilege Tenant RLS on prediction_run_asset_inputs
--    (No patient, No system_admin; worker_input_reader & system_worker read-only.)
-- =============================================================================

REVOKE ALL ON public.prediction_run_asset_inputs FROM PUBLIC;
GRANT SELECT, INSERT ON public.prediction_run_asset_inputs TO somnisense_app;

ALTER TABLE public.prediction_run_asset_inputs ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.prediction_run_asset_inputs FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS prai_restrictive_tenant ON public.prediction_run_asset_inputs;
CREATE POLICY prai_restrictive_tenant
    ON public.prediction_run_asset_inputs AS RESTRICTIVE FOR ALL
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

DROP POLICY IF EXISTS prai_select ON public.prediction_run_asset_inputs;
CREATE POLICY prai_select
    ON public.prediction_run_asset_inputs AS PERMISSIVE FOR SELECT
    USING (
        public.internal_session_in_active_tenant(session_id)
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_system_worker')
            OR public.has_somnisense_role('ROLE_worker_input_reader')
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND EXISTS (
                    SELECT 1 FROM public.session_reviewer_assignments sra
                    WHERE sra.session_id = prediction_run_asset_inputs.session_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
            )
        )
    );

DROP POLICY IF EXISTS prai_insert ON public.prediction_run_asset_inputs;
CREATE POLICY prai_insert
    ON public.prediction_run_asset_inputs AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND public.internal_session_in_active_tenant(session_id)
        AND public.internal_session_owned_by_actor(session_id)
    );

-- =============================================================================
-- 4. Grant ROLE_worker_input_reader Read-Only Access to study_asset_versions
--    (Scoped strictly to active tenant; preserves V17/V18/V19 write protections.)
-- =============================================================================

DROP POLICY IF EXISTS sav_select ON public.study_asset_versions;
CREATE POLICY sav_select
    ON public.study_asset_versions AS PERMISSIVE FOR SELECT
    USING (
        public.internal_session_in_active_tenant(session_id)
        AND (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_worker_input_reader')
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

ALTER TABLE public.study_asset_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.study_asset_versions FORCE ROW LEVEL SECURITY;
