-- P6 Security & Reliability Additive Flyway Migration (V23):
-- Strictly preserves V1-V22 untouched, ENABLE/FORCE ROW LEVEL SECURITY, and least-privilege roles.
--   1. Lock released_by_subject & released_at while clinical_reports.report_status = 'APPROVED'.
--   2. Lock clinical_review_submitted_at & clinical_review_submitted_by for ROLE_clinician_reviewer.
--   3. Composite FOREIGN KEY (session_id, patient_id) on clinical_reports referencing recording_sessions.

-- =============================================================================
-- 1. Lock released_* columns while report_status = 'APPROVED'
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
    -- released_by_subject / released_at CANNOT be populated unless transitioning to RELEASED.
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
           OR (NEW.report_status = 'APPROVED' AND (
                   NEW.released_by_subject IS DISTINCT FROM OLD.released_by_subject
                   OR NEW.released_at IS DISTINCT FROM OLD.released_at
                   OR NEW.updated_by_subject IS DISTINCT FROM OLD.updated_by_subject
               ))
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

REVOKE ALL ON FUNCTION public.enforce_clinical_report_immutability() FROM PUBLIC;

-- =============================================================================
-- 2. Lock clinical_review_submitted_* for ROLE_clinician_reviewer
-- =============================================================================

CREATE OR REPLACE FUNCTION public.enforce_clinician_workflow_column_guards()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    IF public.has_somnisense_role('ROLE_clinician_reviewer')
       AND OLD.owner_subject IS DISTINCT FROM public.current_somnisense_actor_subject()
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
           OR NEW.idempotency_key IS DISTINCT FROM OLD.idempotency_key
           OR (
               NOT (
                   OLD.clinical_workflow_status IN ('APPROVED', 'RELEASED')
                   AND NEW.clinical_workflow_status = 'AWAITING_DOCTOR_REVIEW'
                   AND NEW.clinical_review_submitted_by IS NOT DISTINCT FROM public.current_somnisense_actor_subject()
               )
               AND (
                   NEW.clinical_review_submitted_at IS DISTINCT FROM OLD.clinical_review_submitted_at
                   OR NEW.clinical_review_submitted_by IS DISTINCT FROM OLD.clinical_review_submitted_by
               )
           ) THEN
            RAISE EXCEPTION 'clinician_reviewer may only update permitted clinical workflow columns on recording_sessions.'
                USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_clinician_workflow_column_guards() FROM PUBLIC;

-- =============================================================================
-- 3. Composite FK (session_id, patient_id) on clinical_reports
-- =============================================================================

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.recording_sessions'::regclass
          AND conname = 'uq_recording_sessions_session_patient'
    ) THEN
        ALTER TABLE public.recording_sessions
            ADD CONSTRAINT uq_recording_sessions_session_patient UNIQUE (session_id, patient_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.clinical_reports'::regclass
          AND conname = 'fk_cr_session_patient'
    ) THEN
        ALTER TABLE public.clinical_reports
            ADD CONSTRAINT fk_cr_session_patient
            FOREIGN KEY (session_id, patient_id)
            REFERENCES public.recording_sessions (session_id, patient_id)
            ON DELETE RESTRICT;
    END IF;
END $$;
