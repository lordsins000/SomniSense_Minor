-- P4 Additive Flyway Migration (V21):
-- Clinical Workflow State Machine, Doctor Review Audit Trail, Versioned Immutable
-- Clinical Reports, Deterministic PDF Integrity Metadata, and Tenant/Role-Isolated
-- In-App Workflow Notifications.
--
-- Strictly preserves V1-V20 untouched, ENABLE/FORCE ROW LEVEL SECURITY,
-- RESTRICTIVE tenant isolation, least-privilege roles, and separation between
-- technical analysis status (session lifecycle / prediction_runs) and clinical
-- workflow/report approval status.
--
-- ROLE MATRIX SUMMARY:
--   researcher_analyst (Staff) : own-session workflow submit/resubmit/cancel & draft/report read; NO approve/reject/release.
--   clinician_reviewer (Doctor): assigned-session review, clinical notes, report authoring, approve/reject/return/release.
--   system_admin               : ZERO access to clinical_reports, clinical_review_events, workflow_notifications.
--   patient                    : SELECT ONLY own RELEASED clinical_reports (active 1:1 link) & own REPORT_RELEASED notifications.

-- =============================================================================
-- 1. Extend recording_sessions for Separate Clinical Workflow & Optimistic Locking
-- =============================================================================

ALTER TABLE public.recording_sessions
    DROP CONSTRAINT IF EXISTS chk_rs_clinical_workflow_status;

ALTER TABLE public.recording_sessions
    ADD CONSTRAINT chk_rs_clinical_workflow_status CHECK (
        clinical_workflow_status IN (
            'DRAFT',
            'UPLOADED',
            'SUBMITTED_FOR_PROCESSING',
            'AWAITING_DOCTOR_REVIEW',
            'UNDER_REVIEW',
            'IN_REVIEW',
            'RETURNED_FOR_CORRECTION',
            'RESUBMITTED',
            'APPROVED',
            'REJECTED',
            'CANCELLED',
            'RELEASED'
        )
    );

ALTER TABLE public.recording_sessions
    ADD COLUMN IF NOT EXISTS workflow_version INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS clinical_review_submitted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS clinical_review_submitted_by TEXT,
    ADD COLUMN IF NOT EXISTS clinical_assigned_doctor_subject TEXT,
    ADD COLUMN IF NOT EXISTS clinical_status_updated_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS clinical_status_updated_by TEXT;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_workflow_version_nonneg') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_workflow_version_nonneg
            CHECK (workflow_version >= 0);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_clin_submitted_by_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_clin_submitted_by_len
            CHECK (clinical_review_submitted_by IS NULL OR pg_catalog.char_length(clinical_review_submitted_by) <= 255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_clin_doctor_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_clin_doctor_len
            CHECK (clinical_assigned_doctor_subject IS NULL OR pg_catalog.char_length(clinical_assigned_doctor_subject) <= 255);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conrelid = 'public.recording_sessions'::regclass AND conname = 'chk_rs_clin_updated_by_len') THEN
        ALTER TABLE public.recording_sessions ADD CONSTRAINT chk_rs_clin_updated_by_len
            CHECK (clinical_status_updated_by IS NULL OR pg_catalog.char_length(clinical_status_updated_by) <= 255);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_rs_clinical_workflow_status
    ON public.recording_sessions (tenant_id, clinical_workflow_status, clinical_status_updated_at DESC);

-- Allow assigned clinician_reviewer to update workflow columns ONLY on assigned sessions
-- (Service layer enforces exact state transitions; V12 policy allowed only researcher_analyst.)
DROP POLICY IF EXISTS recording_sessions_update_clinician_workflow ON public.recording_sessions;
CREATE POLICY recording_sessions_update_clinician_workflow
    ON public.recording_sessions AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND EXISTS (
            SELECT 1 FROM public.session_reviewer_assignments sra
            WHERE sra.session_id = recording_sessions.session_id
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    )
    WITH CHECK (
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND tenant_id = public.current_somnisense_tenant_id()
        AND EXISTS (
            SELECT 1 FROM public.session_reviewer_assignments sra
            WHERE sra.session_id = recording_sessions.session_id
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    );

-- =============================================================================
-- 2. Versioned Clinical Reports (Immutable Once APPROVED / RELEASED)
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.clinical_reports (
    report_id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id                UUID NOT NULL REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT,
    session_id               UUID NOT NULL REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE,
    patient_id               UUID NOT NULL REFERENCES public.patients(patient_id) ON DELETE RESTRICT,
    prediction_run_id        UUID,
    version_number           INTEGER NOT NULL CHECK (version_number >= 1),
    supersedes_report_id     UUID,
    report_status            TEXT NOT NULL DEFAULT 'DRAFT'
        CHECK (report_status IN ('DRAFT','UNDER_REVIEW','APPROVED','REJECTED','RELEASED')),
    is_current_version       BOOLEAN NOT NULL DEFAULT true,
    version_lock             INTEGER NOT NULL DEFAULT 0 CHECK (version_lock >= 0),

    -- Immutable analysis & asset provenance snapshot (AI data kept separate from clinician notes)
    model_tag                TEXT CHECK (model_tag IS NULL OR pg_catalog.char_length(model_tag) <= 128),
    model_bundle_sha256      CHAR(64) CHECK (model_bundle_sha256 IS NULL OR model_bundle_sha256 ~ '^[a-f0-9]{64}$'),
    input_snapshot_sha256    CHAR(64) CHECK (input_snapshot_sha256 IS NULL OR input_snapshot_sha256 ~ '^[a-f0-9]{64}$'),
    asset_snapshot_json      JSONB NOT NULL DEFAULT '[]'::jsonb,
    ai_output_snapshot_json  JSONB,

    -- Clinician-entered content
    report_title             TEXT NOT NULL CHECK (pg_catalog.char_length(report_title) BETWEEN 1 AND 200),
    clinical_indication      TEXT CHECK (clinical_indication IS NULL OR pg_catalog.char_length(clinical_indication) <= 2000),
    study_findings_notes     TEXT CHECK (study_findings_notes IS NULL OR pg_catalog.char_length(study_findings_notes) <= 8000),
    clinician_conclusion     TEXT CHECK (clinician_conclusion IS NULL OR pg_catalog.char_length(clinician_conclusion) <= 4000),
    recommendations          TEXT CHECK (recommendations IS NULL OR pg_catalog.char_length(recommendations) <= 4000),
    patient_facing_summary   TEXT CHECK (patient_facing_summary IS NULL OR pg_catalog.char_length(patient_facing_summary) <= 4000),
    ai_review_disposition    TEXT CHECK (ai_review_disposition IS NULL OR ai_review_disposition IN (
        'NO_AI_RUN_AVAILABLE',
        'REVIEWED_AGREED',
        'REVIEWED_MODIFIED',
        'REVIEWED_OVERRIDDEN',
        'REVIEWED_INSUFFICIENT_QUALITY'
    )),

    -- Creation, approval, rejection, release & integrity metadata
    created_by_subject       TEXT NOT NULL CHECK (pg_catalog.char_length(created_by_subject) BETWEEN 1 AND 255),
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by_subject       TEXT CHECK (updated_by_subject IS NULL OR pg_catalog.char_length(updated_by_subject) <= 255),
    approved_by_subject      TEXT CHECK (approved_by_subject IS NULL OR pg_catalog.char_length(approved_by_subject) <= 255),
    approved_at              TIMESTAMPTZ,
    approval_attestation     TEXT CHECK (approval_attestation IS NULL OR pg_catalog.char_length(approval_attestation) <= 1000),
    rejected_by_subject      TEXT CHECK (rejected_by_subject IS NULL OR pg_catalog.char_length(rejected_by_subject) <= 255),
    rejected_at              TIMESTAMPTZ,
    rejection_reason         TEXT CHECK (rejection_reason IS NULL OR pg_catalog.char_length(rejection_reason) <= 2000),
    released_by_subject      TEXT CHECK (released_by_subject IS NULL OR pg_catalog.char_length(released_by_subject) <= 255),
    released_at              TIMESTAMPTZ,
    report_sha256            CHAR(64) CHECK (report_sha256 IS NULL OR report_sha256 ~ '^[a-f0-9]{64}$'),
    pdf_storage_uri          TEXT CHECK (pdf_storage_uri IS NULL OR pg_catalog.char_length(pdf_storage_uri) <= 512),
    pdf_sha256               CHAR(64) CHECK (pdf_sha256 IS NULL OR pdf_sha256 ~ '^[a-f0-9]{64}$'),
    pdf_byte_size            BIGINT CHECK (pdf_byte_size IS NULL OR pdf_byte_size > 0),

    UNIQUE (session_id, version_number),
    UNIQUE (session_id, report_id),
    CONSTRAINT fk_cr_session_run
        FOREIGN KEY (session_id, prediction_run_id)
        REFERENCES public.prediction_runs (session_id, run_id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_cr_session_supersedes
        FOREIGN KEY (session_id, supersedes_report_id)
        REFERENCES public.clinical_reports (session_id, report_id)
        ON DELETE RESTRICT,
    CONSTRAINT chk_cr_approved_fields CHECK (
        report_status NOT IN ('APPROVED','RELEASED')
        OR (approved_by_subject IS NOT NULL AND approved_at IS NOT NULL AND report_sha256 IS NOT NULL AND clinician_conclusion IS NOT NULL)
    ),
    CONSTRAINT chk_cr_released_fields CHECK (
        report_status <> 'RELEASED'
        OR (released_by_subject IS NOT NULL AND released_at IS NOT NULL AND approved_at IS NOT NULL)
    ),
    CONSTRAINT chk_cr_rejected_fields CHECK (
        report_status <> 'REJECTED'
        OR (rejected_by_subject IS NOT NULL AND rejected_at IS NOT NULL AND rejection_reason IS NOT NULL)
    )
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_clinical_reports_session_current
    ON public.clinical_reports (session_id)
    WHERE is_current_version = true;

CREATE INDEX IF NOT EXISTS idx_cr_tenant_session ON public.clinical_reports (tenant_id, session_id, version_number DESC);
CREATE INDEX IF NOT EXISTS idx_cr_patient_released ON public.clinical_reports (tenant_id, patient_id, released_at DESC)
    WHERE report_status = 'RELEASED' AND released_at IS NOT NULL;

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

    -- Once RELEASED: only is_current_version true -> false is permitted (for a new revision version).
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
           OR NEW.pdf_byte_size IS DISTINCT FROM OLD.pdf_byte_size THEN
            RAISE EXCEPTION 'Released clinical report % is immutable; create a new version for corrections.', OLD.report_id
                USING ERRCODE = '55000';
        END IF;
        RETURN NEW;
    END IF;

    -- Once APPROVED: content, approval, and hash are locked; ONLY release fields or is_current_version true->false may update.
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
           OR NEW.report_sha256 IS DISTINCT FROM OLD.report_sha256
           OR (OLD.pdf_storage_uri IS NOT NULL AND NEW.pdf_storage_uri IS DISTINCT FROM OLD.pdf_storage_uri)
           OR (OLD.pdf_sha256 IS NOT NULL AND NEW.pdf_sha256 IS DISTINCT FROM OLD.pdf_sha256)
           OR (OLD.pdf_byte_size IS NOT NULL AND NEW.pdf_byte_size IS DISTINCT FROM OLD.pdf_byte_size) THEN
            RAISE EXCEPTION 'Approved clinical report % is immutable; only release or superseding by a new version is permitted.', OLD.report_id
                USING ERRCODE = '55000';
        END IF;
        RETURN NEW;
    END IF;

    -- Once REJECTED: only is_current_version true -> false is permitted.
    IF OLD.report_status = 'REJECTED' THEN
        IF NEW.report_status IS DISTINCT FROM OLD.report_status
           OR NEW.report_title IS DISTINCT FROM OLD.report_title
           OR NEW.clinical_indication IS DISTINCT FROM OLD.clinical_indication
           OR NEW.study_findings_notes IS DISTINCT FROM OLD.study_findings_notes
           OR NEW.clinician_conclusion IS DISTINCT FROM OLD.clinician_conclusion
           OR NEW.recommendations IS DISTINCT FROM OLD.recommendations
           OR NEW.patient_facing_summary IS DISTINCT FROM OLD.patient_facing_summary
           OR NEW.ai_review_disposition IS DISTINCT FROM OLD.ai_review_disposition
           OR NEW.rejected_by_subject IS DISTINCT FROM OLD.rejected_by_subject
           OR NEW.rejected_at IS DISTINCT FROM OLD.rejected_at
           OR NEW.rejection_reason IS DISTINCT FROM OLD.rejection_reason THEN
            RAISE EXCEPTION 'Rejected clinical report % is immutable; create a new version for resubmission.', OLD.report_id
                USING ERRCODE = '55000';
        END IF;
        RETURN NEW;
    END IF;

    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_clinical_report_immutability() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_clinical_reports_immutable ON public.clinical_reports;
CREATE TRIGGER trg_clinical_reports_immutable
    BEFORE UPDATE OR DELETE ON public.clinical_reports
    FOR EACH ROW EXECUTE FUNCTION public.enforce_clinical_report_immutability();

-- =============================================================================
-- 3. Append-Only Clinical Review Events & Notes Audit Trail
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.clinical_review_events (
    event_id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT,
    session_id      UUID NOT NULL REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE,
    report_id       UUID,
    event_type      TEXT NOT NULL CHECK (event_type IN (
        'SUBMITTED_FOR_REVIEW',
        'REVIEW_STARTED',
        'CLINICAL_NOTE',
        'RETURNED_FOR_CORRECTION',
        'RESUBMITTED',
        'APPROVED',
        'REJECTED',
        'CANCELLED',
        'REPORT_VERSION_CREATED',
        'REPORT_RELEASED',
        'REVISION_REQUESTED'
    )),
    from_status     TEXT CHECK (from_status IS NULL OR pg_catalog.char_length(from_status) <= 64),
    to_status       TEXT CHECK (to_status IS NULL OR pg_catalog.char_length(to_status) <= 64),
    clinical_note   TEXT CHECK (clinical_note IS NULL OR pg_catalog.char_length(clinical_note) <= 4000),
    actor_subject   TEXT NOT NULL CHECK (pg_catalog.char_length(actor_subject) BETWEEN 1 AND 255),
    actor_role      TEXT NOT NULL CHECK (pg_catalog.char_length(actor_role) BETWEEN 1 AND 64),
    request_id      UUID NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_cre_session_report
        FOREIGN KEY (session_id, report_id)
        REFERENCES public.clinical_reports (session_id, report_id)
        ON DELETE RESTRICT
);

CREATE INDEX IF NOT EXISTS idx_cre_tenant_session_time
    ON public.clinical_review_events (tenant_id, session_id, created_at DESC);

CREATE OR REPLACE FUNCTION public.reject_clinical_review_event_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    RAISE EXCEPTION 'clinical_review_events rows are append-only and immutable.'
        USING ERRCODE = '55000';
END;
$$;

REVOKE ALL ON FUNCTION public.reject_clinical_review_event_mutation() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_clinical_review_events_append_only ON public.clinical_review_events;
CREATE TRIGGER trg_clinical_review_events_append_only
    BEFORE UPDATE OR DELETE ON public.clinical_review_events
    FOR EACH ROW EXECUTE FUNCTION public.reject_clinical_review_event_mutation();

-- =============================================================================
-- 4. Tenant-Scoped, Role/Recipient-Isolated In-App Workflow Notifications
-- =============================================================================

CREATE TABLE IF NOT EXISTS public.workflow_notifications (
    notification_id     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT,
    recipient_user_id   UUID REFERENCES public.users(user_id) ON DELETE CASCADE,
    recipient_subject   TEXT NOT NULL CHECK (pg_catalog.char_length(recipient_subject) BETWEEN 1 AND 255),
    recipient_role      TEXT NOT NULL CHECK (recipient_role IN ('researcher_analyst','clinician_reviewer','patient')),
    notification_type   TEXT NOT NULL CHECK (notification_type IN (
        'STUDY_SUBMITTED_FOR_REVIEW',
        'STUDY_RETURNED_FOR_CORRECTION',
        'STUDY_RESUBMITTED',
        'STUDY_REJECTED',
        'STUDY_CANCELLED',
        'REPORT_APPROVED',
        'REPORT_RELEASED',
        'REVISION_REQUESTED'
    )),
    session_id          UUID NOT NULL REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE,
    report_id           UUID,
    title               TEXT NOT NULL CHECK (pg_catalog.char_length(title) BETWEEN 1 AND 160),
    message             TEXT NOT NULL CHECK (pg_catalog.char_length(message) BETWEEN 1 AND 1000),
    created_by_subject  TEXT NOT NULL CHECK (pg_catalog.char_length(created_by_subject) BETWEEN 1 AND 255),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    read_at             TIMESTAMPTZ,
    CONSTRAINT fk_wn_session_report
        FOREIGN KEY (session_id, report_id)
        REFERENCES public.clinical_reports (session_id, report_id)
        ON DELETE RESTRICT,
    -- Hard defense-in-depth invariant: patients may ONLY ever receive REPORT_RELEASED notices.
    CONSTRAINT chk_wn_patient_only_released CHECK (
        recipient_role <> 'patient' OR notification_type = 'REPORT_RELEASED'
    )
);

CREATE INDEX IF NOT EXISTS idx_wn_recipient_unread
    ON public.workflow_notifications (tenant_id, recipient_subject, read_at, created_at DESC);

CREATE OR REPLACE FUNCTION public.enforce_workflow_notification_immutability()
RETURNS TRIGGER
LANGUAGE plpgsql
SET search_path = pg_catalog, public
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'workflow_notifications rows cannot be deleted.'
            USING ERRCODE = '55000';
    END IF;
    IF NEW.notification_id IS DISTINCT FROM OLD.notification_id
       OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
       OR NEW.recipient_user_id IS DISTINCT FROM OLD.recipient_user_id
       OR NEW.recipient_subject IS DISTINCT FROM OLD.recipient_subject
       OR NEW.recipient_role IS DISTINCT FROM OLD.recipient_role
       OR NEW.notification_type IS DISTINCT FROM OLD.notification_type
       OR NEW.session_id IS DISTINCT FROM OLD.session_id
       OR NEW.report_id IS DISTINCT FROM OLD.report_id
       OR NEW.title IS DISTINCT FROM OLD.title
       OR NEW.message IS DISTINCT FROM OLD.message
       OR NEW.created_by_subject IS DISTINCT FROM OLD.created_by_subject
       OR NEW.created_at IS DISTINCT FROM OLD.created_at
       OR (OLD.read_at IS NOT NULL AND NEW.read_at IS DISTINCT FROM OLD.read_at) THEN
        RAISE EXCEPTION 'Only setting read_at (once) is permitted on workflow_notifications.'
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_workflow_notification_immutability() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_workflow_notifications_immutable ON public.workflow_notifications;
CREATE TRIGGER trg_workflow_notifications_immutable
    BEFORE UPDATE OR DELETE ON public.workflow_notifications
    FOR EACH ROW EXECUTE FUNCTION public.enforce_workflow_notification_immutability();

-- =============================================================================
-- 5. Least-Privilege Grants & ENABLE / FORCE ROW LEVEL SECURITY
-- =============================================================================

REVOKE ALL ON public.clinical_reports FROM PUBLIC;
REVOKE ALL ON public.clinical_review_events FROM PUBLIC;
REVOKE ALL ON public.workflow_notifications FROM PUBLIC;

GRANT SELECT, INSERT, UPDATE ON public.clinical_reports TO somnisense_app;
GRANT SELECT, INSERT ON public.clinical_review_events TO somnisense_app;
GRANT SELECT, INSERT, UPDATE ON public.workflow_notifications TO somnisense_app;

-- clinical_reports RLS (NO system_admin; patient SELECT ONLY own RELEASED rows)
ALTER TABLE public.clinical_reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.clinical_reports FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS cr_restrictive_tenant ON public.clinical_reports;
CREATE POLICY cr_restrictive_tenant
    ON public.clinical_reports AS RESTRICTIVE FOR ALL
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

DROP POLICY IF EXISTS cr_select ON public.clinical_reports;
CREATE POLICY cr_select
    ON public.clinical_reports AS PERMISSIVE FOR SELECT
    USING (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            AND public.internal_session_owned_by_actor(session_id)
        )
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_session_in_active_tenant(session_id)
            AND EXISTS (
                SELECT 1 FROM public.session_reviewer_assignments sra
                WHERE sra.session_id = clinical_reports.session_id
                  AND sra.reviewer_subject = public.current_somnisense_actor_subject()
            )
        )
        OR (
            (
                public.has_somnisense_role('ROLE_patient')
                OR public.has_somnisense_role('ROLE_portal_summary_reader')
            )
            AND report_status = 'RELEASED'
            AND released_at IS NOT NULL
            AND EXISTS (
                SELECT 1 FROM public.patient_user_links pul
                WHERE pul.patient_id = clinical_reports.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
                  AND public.internal_patient_in_active_tenant(pul.patient_id)
            )
        )
    );

DROP POLICY IF EXISTS cr_insert ON public.clinical_reports;
CREATE POLICY cr_insert
    ON public.clinical_reports AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.internal_session_in_active_tenant(session_id)
        AND created_by_subject = public.current_somnisense_actor_subject()
        AND (
            (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND EXISTS (
                    SELECT 1 FROM public.session_reviewer_assignments sra
                    WHERE sra.session_id = clinical_reports.session_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
            )
        )
    );

DROP POLICY IF EXISTS cr_update ON public.clinical_reports;
CREATE POLICY cr_update
    ON public.clinical_reports AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND public.internal_session_in_active_tenant(session_id)
        AND EXISTS (
            SELECT 1 FROM public.session_reviewer_assignments sra
            WHERE sra.session_id = clinical_reports.session_id
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    )
    WITH CHECK (
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND public.internal_session_in_active_tenant(session_id)
        AND EXISTS (
            SELECT 1 FROM public.session_reviewer_assignments sra
            WHERE sra.session_id = clinical_reports.session_id
              AND sra.reviewer_subject = public.current_somnisense_actor_subject()
        )
    );

-- clinical_review_events RLS (NO patient, NO system_admin)
ALTER TABLE public.clinical_review_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.clinical_review_events FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS cre_restrictive_tenant ON public.clinical_review_events;
CREATE POLICY cre_restrictive_tenant
    ON public.clinical_review_events AS RESTRICTIVE FOR ALL
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

DROP POLICY IF EXISTS cre_select ON public.clinical_review_events;
CREATE POLICY cre_select
    ON public.clinical_review_events AS PERMISSIVE FOR SELECT
    USING (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            AND public.internal_session_owned_by_actor(session_id)
        )
        OR (
            public.has_somnisense_role('ROLE_clinician_reviewer')
            AND public.internal_session_in_active_tenant(session_id)
            AND EXISTS (
                SELECT 1 FROM public.session_reviewer_assignments sra
                WHERE sra.session_id = clinical_review_events.session_id
                  AND sra.reviewer_subject = public.current_somnisense_actor_subject()
            )
        )
    );

DROP POLICY IF EXISTS cre_insert ON public.clinical_review_events;
CREATE POLICY cre_insert
    ON public.clinical_review_events AS PERMISSIVE FOR INSERT
    WITH CHECK (
        actor_subject = public.current_somnisense_actor_subject()
        AND public.internal_session_in_active_tenant(session_id)
        AND (
            (
                public.has_somnisense_role('ROLE_researcher_analyst')
                AND public.internal_session_owned_by_actor(session_id)
            )
            OR (
                public.has_somnisense_role('ROLE_clinician_reviewer')
                AND EXISTS (
                    SELECT 1 FROM public.session_reviewer_assignments sra
                    WHERE sra.session_id = clinical_review_events.session_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
            )
        )
    );

-- workflow_notifications RLS (strict recipient isolation, NO system_admin)
ALTER TABLE public.workflow_notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.workflow_notifications FORCE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS wn_restrictive_tenant ON public.workflow_notifications;
CREATE POLICY wn_restrictive_tenant
    ON public.workflow_notifications AS RESTRICTIVE FOR ALL
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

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
            AND (
                recipient_user_id = public.current_somnisense_user_id()
                OR recipient_subject = public.current_somnisense_actor_subject()
            )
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
            AND (
                recipient_user_id = public.current_somnisense_user_id()
                OR recipient_subject = public.current_somnisense_actor_subject()
            )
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
            AND (
                recipient_user_id = public.current_somnisense_user_id()
                OR recipient_subject = public.current_somnisense_actor_subject()
            )
        )
    );
