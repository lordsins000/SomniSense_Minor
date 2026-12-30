-- P4 Hardening Additive Flyway Migration (V22):
-- Resolves Security Audit H-1, M-2, M-3, M-4 and Code Review E4/I2 without modifying V1-V21:
--   1. Dedicated patient-safe PDF artifact columns on clinical_reports (never exposes clinician notes or AI provenance).
--   2. BEFORE INSERT guard on clinical_reports (initial status must be DRAFT or UNDER_REVIEW).
--   3. Tightened immutability trigger on clinical_reports locking all cross-status, PDF, and attribution columns.
--   4. Column-level BEFORE UPDATE guard for ROLE_clinician_reviewer on recording_sessions + tighter USING/WITH CHECK.
--   5. Tightened workflow_notifications RLS: patient arm uses AND (user_id + subject); wn_insert verifies RELEASED report for patients.

-- =============================================================================
-- 1. Patient-Safe PDF Artifact Columns on clinical_reports (H-1)
-- =============================================================================

ALTER TABLE public.clinical_reports
    ADD COLUMN IF NOT EXISTS patient_pdf_storage_uri TEXT,
    ADD COLUMN IF NOT EXISTS patient_pdf_sha256 CHAR(64),
    ADD COLUMN IF NOT EXISTS patient_pdf_byte_size BIGINT;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.clinical_reports'::regclass AND conname = 'chk_cr_patient_pdf_uri_len') THEN
        ALTER TABLE public.clinical_reports ADD CONSTRAINT chk_cr_patient_pdf_uri_len
            CHECK (patient_pdf_storage_uri IS NULL OR pg_catalog.char_length(patient_pdf_storage_uri) <= 512);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.clinical_reports'::regclass AND conname = 'chk_cr_patient_pdf_sha256') THEN
        ALTER TABLE public.clinical_reports ADD CONSTRAINT chk_cr_patient_pdf_sha256
            CHECK (patient_pdf_sha256 IS NULL OR patient_pdf_sha256 ~ '^[a-f0-9]{64}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.clinical_reports'::regclass AND conname = 'chk_cr_patient_pdf_bytes') THEN
        ALTER TABLE public.clinical_reports ADD CONSTRAINT chk_cr_patient_pdf_bytes
            CHECK (patient_pdf_byte_size IS NULL OR patient_pdf_byte_size > 0);
    END IF;
END $$;

-- =============================================================================
-- 2. BEFORE INSERT Guard on clinical_reports (M-3)
-- =============================================================================

CREATE OR REPLACE FUNCTION public.enforce_clinical_report_initial_status()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    IF NEW.report_status NOT IN ('DRAFT', 'UNDER_REVIEW') THEN
        RAISE EXCEPTION 'New clinical_reports rows must start in DRAFT or UNDER_REVIEW status (got %).', NEW.report_status
            USING ERRCODE = '23514';
    END IF;
    IF NEW.approved_by_subject IS NOT NULL OR NEW.approved_at IS NOT NULL
       OR NEW.released_by_subject IS NOT NULL OR NEW.released_at IS NOT NULL
       OR NEW.rejected_by_subject IS NOT NULL OR NEW.rejected_at IS NOT NULL THEN
        RAISE EXCEPTION 'New clinical_reports rows cannot pre-populate approval, release, or rejection attribution.'
            USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_clinical_report_initial_status() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_clinical_reports_initial_status ON public.clinical_reports;
CREATE TRIGGER trg_clinical_reports_initial_status
    BEFORE INSERT ON public.clinical_reports
    FOR EACH ROW EXECUTE FUNCTION public.enforce_clinical_report_initial_status();

-- =============================================================================
-- 3. Hardened Immutability Trigger on clinical_reports (M-3, I2)
-- =============================================================================

CREATE OR REPLACE FUNCTION public.enforce_clinical_report_immutability()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'clinical_reports rows are immutable audit artifacts and cannot be deleted.'
            USING ERRCODE = '55000';
    END IF;

    -- Identity, lineage & provenance snapshot columns are NEVER mutable.
    IF NEW.report_id IS DISTINCT FROM OLD.report_id
       OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
       OR NEW.session_id IS DISTINCT FROM OLD.session_id
       OR NEW.patient_id IS DISTINCT FROM OLD.patient_id
       OR NEW.prediction_run_id IS DISTINCT FROM OLD.prediction_run_id
       OR NEW.version_number IS DISTINCT FROM OLD.version_number
       OR NEW.supersedes_report_id IS DISTINCT FROM OLD.supersedes_report_id
       OR NEW.model_tag IS DISTINCT FROM OLD.model_tag
       OR NEW.model_bundle_sha256 IS DISTINCT FROM OLD.model_bundle_sha256
       OR NEW.input_snapshot_sha256 IS DISTINCT FROM OLD.input_snapshot_sha256
       OR NEW.asset_snapshot_json IS DISTINCT FROM OLD.asset_snapshot_json
       OR NEW.ai_output_snapshot_json IS DISTINCT FROM OLD.ai_output_snapshot_json
       OR NEW.created_by_subject IS DISTINCT FROM OLD.created_by_subject
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'Identity and provenance fields of clinical_reports are immutable.'
            USING ERRCODE = '55000';
    END IF;

    -- Prevent resurrecting a superseded version back to current.
    IF OLD.is_current_version = false AND NEW.is_current_version = true THEN
        RAISE EXCEPTION 'clinical_reports.is_current_version cannot transition from false back to true.'
            USING ERRCODE = '55000';
    END IF;

    -- Once RELEASED: only is_current_version true -> false (and its updated_at) is permitted.
    IF OLD.report_status = 'RELEASED' THEN
        IF NEW.report_status IS DISTINCT FROM OLD.report_status
           OR NEW.report_title IS DISTINCT FROM OLD.report_title
           OR NEW.clinical_indication IS DISTINCT FROM OLD.clinical_indication
           OR NEW.study_findings_notes IS DISTINCT FROM OLD.study_findings_notes
           OR NEW.clinician_conclusion IS DISTINCT FROM OLD.clinician_conclusion
           OR NEW.recommendations IS DISTINCT FROM OLD.recommendations
           OR NEW.patient_facing_summary IS DISTINCT FROM OLD.patient_facing_summary
           OR NEW.ai_review_disposition IS DISTINCT FROM OLD.ai_review_disposition
           OR NEW.approved_by_subject IS DISTINCT FROM OLD.approved_by_subject
           OR NEW.approved_at IS DISTINCT FROM OLD.approved_at
           OR NEW.approval_attestation IS DISTINCT FROM OLD.approval_attestation
           OR NEW.rejected_by_subject IS DISTINCT FROM OLD.rejected_by_subject
           OR NEW.rejected_at IS DISTINCT FROM OLD.rejected_at
           OR NEW.rejection_reason IS DISTINCT FROM OLD.rejection_reason
           OR NEW.released_by_subject IS DISTINCT FROM OLD.released_by_subject
           OR NEW.released_at IS DISTINCT FROM OLD.released_at
           OR NEW.report_sha256 IS DISTINCT FROM OLD.report_sha256
           OR NEW.pdf_storage_uri IS DISTINCT FROM OLD.pdf_storage_uri
           OR NEW.pdf_sha256 IS DISTINCT FROM OLD.pdf_sha256
           OR NEW.pdf_byte_size IS DISTINCT FROM OLD.pdf_byte_size
           OR NEW.patient_pdf_storage_uri IS DISTINCT FROM OLD.patient_pdf_storage_uri
           OR NEW.patient_pdf_sha256 IS DISTINCT FROM OLD.patient_pdf_sha256
           OR NEW.patient_pdf_byte_size IS DISTINCT FROM OLD.patient_pdf_byte_size
           OR NEW.updated_by_subject IS DISTINCT FROM OLD.updated_by_subject
           OR (NEW.is_current_version IS NOT DISTINCT FROM OLD.is_current_version AND NEW.updated_at IS DISTINCT FROM OLD.updated_at) THEN
            RAISE EXCEPTION 'Released clinical report % is immutable; create a new version for corrections.', OLD.report_id
                USING ERRCODE = '55000';
        END IF;
        RETURN NEW;
    END IF;

    -- Once APPROVED: content, approval, rejection, hash, and PDF metadata are locked;
    -- ONLY release transition (APPROVED -> RELEASED) or is_current_version true->false is allowed.
    IF OLD.report_status = 'APPROVED' THEN
        IF NEW.report_status NOT IN ('APPROVED', 'RELEASED')
           OR NEW.report_title IS DISTINCT FROM OLD.report_title
           OR NEW.clinical_indication IS DISTINCT FROM OLD.clinical_indication
           OR NEW.study_findings_notes IS DISTINCT FROM OLD.study_findings_notes
           OR NEW.clinician_conclusion IS DISTINCT FROM OLD.clinician_conclusion
           OR NEW.recommendations IS DISTINCT FROM OLD.recommendations
           OR NEW.patient_facing_summary IS DISTINCT FROM OLD.patient_facing_summary
           OR NEW.ai_review_disposition IS DISTINCT FROM OLD.ai_review_disposition
           OR NEW.approved_by_subject IS DISTINCT FROM OLD.approved_by_subject
           OR NEW.approved_at IS DISTINCT FROM OLD.approved_at
           OR NEW.approval_attestation IS DISTINCT FROM OLD.approval_attestation
           OR NEW.rejected_by_subject IS DISTINCT FROM OLD.rejected_by_subject
           OR NEW.rejected_at IS DISTINCT FROM OLD.rejected_at
           OR NEW.rejection_reason IS DISTINCT FROM OLD.rejection_reason
           OR NEW.report_sha256 IS DISTINCT FROM OLD.report_sha256
           OR NEW.pdf_storage_uri IS DISTINCT FROM OLD.pdf_storage_uri
           OR NEW.pdf_sha256 IS DISTINCT FROM OLD.pdf_sha256
           OR NEW.pdf_byte_size IS DISTINCT FROM OLD.pdf_byte_size
           OR NEW.patient_pdf_storage_uri IS DISTINCT FROM OLD.patient_pdf_storage_uri
           OR NEW.patient_pdf_sha256 IS DISTINCT FROM OLD.patient_pdf_sha256
           OR NEW.patient_pdf_byte_size IS DISTINCT FROM OLD.patient_pdf_byte_size
           OR (NEW.report_status = 'APPROVED' AND NEW.updated_by_subject IS DISTINCT FROM OLD.updated_by_subject)
           OR (NEW.report_status = 'APPROVED' AND NEW.is_current_version IS NOT DISTINCT FROM OLD.is_current_version AND NEW.updated_at IS DISTINCT FROM OLD.updated_at) THEN
            RAISE EXCEPTION 'Approved clinical report % is immutable; only release or superseding by a new version is permitted.', OLD.report_id
                USING ERRCODE = '55000';
        END IF;
        RETURN NEW;
    END IF;

    -- Once REJECTED: all fields locked except is_current_version true -> false (and its updated_at).
    IF OLD.report_status = 'REJECTED' THEN
        IF NEW.report_status IS DISTINCT FROM OLD.report_status
           OR NEW.report_title IS DISTINCT FROM OLD.report_title
           OR NEW.clinical_indication IS DISTINCT FROM OLD.clinical_indication
           OR NEW.study_findings_notes IS DISTINCT FROM OLD.study_findings_notes
           OR NEW.clinician_conclusion IS DISTINCT FROM OLD.clinician_conclusion
           OR NEW.recommendations IS DISTINCT FROM OLD.recommendations
           OR NEW.patient_facing_summary IS DISTINCT FROM OLD.patient_facing_summary
           OR NEW.ai_review_disposition IS DISTINCT FROM OLD.ai_review_disposition
           OR NEW.approved_by_subject IS DISTINCT FROM OLD.approved_by_subject
           OR NEW.approved_at IS DISTINCT FROM OLD.approved_at
           OR NEW.approval_attestation IS DISTINCT FROM OLD.approval_attestation
           OR NEW.rejected_by_subject IS DISTINCT FROM OLD.rejected_by_subject
           OR NEW.rejected_at IS DISTINCT FROM OLD.rejected_at
           OR NEW.rejection_reason IS DISTINCT FROM OLD.rejection_reason
           OR NEW.released_by_subject IS DISTINCT FROM OLD.released_by_subject
           OR NEW.released_at IS DISTINCT FROM OLD.released_at
           OR NEW.report_sha256 IS DISTINCT FROM OLD.report_sha256
           OR NEW.pdf_storage_uri IS DISTINCT FROM OLD.pdf_storage_uri
           OR NEW.pdf_sha256 IS DISTINCT FROM OLD.pdf_sha256
           OR NEW.pdf_byte_size IS DISTINCT FROM OLD.pdf_byte_size
           OR NEW.patient_pdf_storage_uri IS DISTINCT FROM OLD.patient_pdf_storage_uri
           OR NEW.patient_pdf_sha256 IS DISTINCT FROM OLD.patient_pdf_sha256
           OR NEW.patient_pdf_byte_size IS DISTINCT FROM OLD.patient_pdf_byte_size
           OR NEW.updated_by_subject IS DISTINCT FROM OLD.updated_by_subject
           OR (NEW.is_current_version IS NOT DISTINCT FROM OLD.is_current_version AND NEW.updated_at IS DISTINCT FROM OLD.updated_at) THEN
            RAISE EXCEPTION 'Rejected clinical report % is immutable; create a new version for resubmission.', OLD.report_id
                USING ERRCODE = '55000';
        END IF;
        RETURN NEW;
    END IF;

    RETURN NEW;
END;
$$;

-- =============================================================================
-- 4. Column-Level Guard & Tightened RLS for ROLE_clinician_reviewer on recording_sessions (M-2 / E4)
-- =============================================================================

CREATE OR REPLACE FUNCTION public.enforce_clinician_workflow_column_guards()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    IF public.has_somnisense_role('ROLE_clinician_reviewer')
       AND NOT public.has_somnisense_role('ROLE_researcher_analyst')
       AND NOT public.has_somnisense_role('ROLE_system_admin') THEN
        IF NEW.session_id IS DISTINCT FROM OLD.session_id
           OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
           OR NEW.patient_id IS DISTINCT FROM OLD.patient_id
           OR NEW.owner_subject IS DISTINCT FROM OLD.owner_subject
           OR NEW.lifecycle_status IS DISTINCT FROM OLD.lifecycle_status
           OR NEW.sync_contract IS DISTINCT FROM OLD.sync_contract
           OR NEW.sync_slope IS DISTINCT FROM OLD.sync_slope
           OR NEW.sync_intercept_s IS DISTINCT FROM OLD.sync_intercept_s
           OR NEW.duration_seconds IS DISTINCT FROM OLD.duration_seconds
           OR NEW.purge_due_at IS DISTINCT FROM OLD.purge_due_at
           OR NEW.purged_at IS DISTINCT FROM OLD.purged_at
           OR NEW.ingested_at IS DISTINCT FROM OLD.ingested_at
           OR NEW.finalized_at IS DISTINCT FROM OLD.finalized_at
           OR NEW.study_title IS DISTINCT FROM OLD.study_title
           OR NEW.study_type IS DISTINCT FROM OLD.study_type
           OR NEW.recording_started_at IS DISTINCT FROM OLD.recording_started_at
           OR NEW.recording_ended_at IS DISTINCT FROM OLD.recording_ended_at
           OR NEW.recording_timezone IS DISTINCT FROM OLD.recording_timezone
           OR NEW.device_metadata_json IS DISTINCT FROM OLD.device_metadata_json
           OR NEW.study_notes IS DISTINCT FROM OLD.study_notes
           OR NEW.idempotency_key IS DISTINCT FROM OLD.idempotency_key THEN
            RAISE EXCEPTION 'clinician_reviewer may only update clinical workflow columns on recording_sessions.'
                USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_clinician_workflow_column_guards() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_rs_clinician_column_guards ON public.recording_sessions;
CREATE TRIGGER trg_rs_clinician_column_guards
    BEFORE UPDATE ON public.recording_sessions
    FOR EACH ROW EXECUTE FUNCTION public.enforce_clinician_workflow_column_guards();

DROP POLICY IF EXISTS recording_sessions_update_clinician_workflow ON public.recording_sessions;
CREATE POLICY recording_sessions_update_clinician_workflow
    ON public.recording_sessions AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND public.internal_session_in_active_tenant(session_id)
        AND EXISTS (
            SELECT 1 FROM public.session_reviewer_assignments sra
            WHERE sra.session_id = recording_sessions.session_id
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    )
    WITH CHECK (
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND public.internal_patient_in_active_tenant(patient_id)
        AND EXISTS (
            SELECT 1 FROM public.session_reviewer_assignments sra
            WHERE sra.session_id = recording_sessions.session_id
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    );

-- =============================================================================
-- 5. Tightened workflow_notifications RLS (M-4: AND instead of OR, RELEASED check on insert)
-- =============================================================================

DROP POLICY IF EXISTS wn_select ON public.workflow_notifications;
CREATE POLICY wn_select
    ON public.workflow_notifications AS PERMISSIVE FOR SELECT
    USING (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            AND recipient_role = 'researcher_analyst'
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND recipient_role = 'clinician_reviewer'
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
        OR (
            public.has_somnisense_role('ROLE_patient')
            AND recipient_role = 'patient'
            AND notification_type = 'REPORT_RELEASED'
            AND recipient_user_id = public.current_somnisense_user_id()
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
    );

DROP POLICY IF EXISTS wn_insert ON public.workflow_notifications;
CREATE POLICY wn_insert
    ON public.workflow_notifications AS PERMISSIVE FOR INSERT
    WITH CHECK (
        created_by_subject = public.current_somnisense_actor_subject()
        AND public.internal_session_in_active_tenant(session_id)
        AND (
            (
                public.has_somnisense_role('ROLE_researcher_analyst')
                AND public.internal_session_owned_by_actor(session_id)
                AND recipient_role = 'clinician_reviewer'
            )
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND EXISTS (
                    SELECT 1 FROM public.session_reviewer_assignments sra
                    WHERE sra.session_id = workflow_notifications.session_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
                AND (
                    recipient_role <> 'patient'
                    OR (
                        recipient_role = 'patient'
                        AND notification_type = 'REPORT_RELEASED'
                        AND recipient_user_id IS NOT NULL
                        AND report_id IS NOT NULL
                        AND EXISTS (
                            SELECT 1 FROM public.clinical_reports cr
                            WHERE cr.report_id = workflow_notifications.report_id
                              AND cr.session_id = workflow_notifications.session_id
                              AND cr.report_status = 'RELEASED'
                              AND cr.released_at IS NOT NULL
                        )
                    )
                )
            )
        )
    );

DROP POLICY IF EXISTS wn_update ON public.workflow_notifications;
CREATE POLICY wn_update
    ON public.workflow_notifications AS PERMISSIVE FOR UPDATE
    USING (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            AND recipient_role = 'researcher_analyst'
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND recipient_role = 'clinician_reviewer'
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
        OR (
            public.has_somnisense_role('ROLE_patient')
            AND recipient_role = 'patient'
            AND notification_type = 'REPORT_RELEASED'
            AND recipient_user_id = public.current_somnisense_user_id()
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
    )
    WITH CHECK (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            AND recipient_role = 'researcher_analyst'
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND recipient_role = 'clinician_reviewer'
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
        OR (
            public.has_somnisense_role('ROLE_patient')
            AND recipient_role = 'patient'
            AND notification_type = 'REPORT_RELEASED'
            AND recipient_user_id = public.current_somnisense_user_id()
            AND recipient_subject = public.current_somnisense_actor_subject()
        )
    );
