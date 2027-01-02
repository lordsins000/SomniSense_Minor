-- ============================================================================
-- SOMNISENSE ADVANCED — Authoritative PostgreSQL 19 Schema Export (V1-V31)
-- Schema-only export: ZERO application data, ZERO passwords, ZERO secrets.
-- Prerequisites:
--   1. PostgreSQL 19.0 (postgres:19.0-alpine3.23)
--   2. Pre-create roles: somnisense_migrator, somnisense_app (NOSUPERUSER, NOBYPASSRLS)
--   3. Extension pgcrypto (created below)
--   NOTE: For Flyway-tracked environments, run V1-V31 migrations under somnisense_migrator.
-- ============================================================================

--
-- PostgreSQL database dump
--

\restrict imqKBt1R8vMzSKo0Lv2u6isUn9vTqq0iPxvnhGpmulbFrtT3oj8AA0DnPNHq64R

-- Dumped from database version 19.0
-- Dumped by pg_dump version 19.0

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: public; Type: SCHEMA; Schema: -; Owner: -
--

-- *not* creating schema, since initdb creates it


--
-- Name: pgcrypto; Type: EXTENSION; Schema: -; Owner: -
--

CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA public;


--
-- Name: EXTENSION pgcrypto; Type: COMMENT; Schema: -; Owner: -
--

COMMENT ON EXTENSION pgcrypto IS 'cryptographic functions';


--
-- Name: clinical_session_readable(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.clinical_session_readable(p_session_id uuid) RETURNS boolean
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: current_somnisense_actor_subject(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_actor_subject() RETURNS text
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT NULLIF(pg_catalog.btrim(pg_catalog.current_setting('somnisense.actor_subject', true)), '');
$$;


--
-- Name: current_somnisense_auth_issuer(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_auth_issuer() RETURNS text
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT NULLIF(pg_catalog.btrim(pg_catalog.current_setting('somnisense.auth_issuer', true)), '');
$$;


--
-- Name: current_somnisense_auth_subject(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_auth_subject() RETURNS text
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT NULLIF(pg_catalog.btrim(pg_catalog.current_setting('somnisense.auth_subject', true)), '');
$$;


--
-- Name: current_somnisense_fencing_generation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_fencing_generation() RETURNS bigint
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $_$
    SELECT CASE
        WHEN pg_catalog.btrim(COALESCE(pg_catalog.current_setting('somnisense.fencing_generation', true), ''))
             ~ '^[0-9]{1,18}$'
        THEN pg_catalog.btrim(pg_catalog.current_setting('somnisense.fencing_generation', true))::bigint
        ELSE NULL::bigint
    END;
$_$;


--
-- Name: current_somnisense_gpu_lease_token(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_gpu_lease_token() RETURNS uuid
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $_$
    SELECT CASE
        WHEN pg_catalog.btrim(COALESCE(pg_catalog.current_setting('somnisense.gpu_lease_token', true), ''))
             ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
        THEN pg_catalog.btrim(pg_catalog.current_setting('somnisense.gpu_lease_token', true))::uuid
        ELSE NULL::uuid
    END;
$_$;


--
-- Name: current_somnisense_tenant_id(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_tenant_id() RETURNS uuid
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $_$
    SELECT CASE
        WHEN pg_catalog.btrim(COALESCE(pg_catalog.current_setting('somnisense.tenant_id', true), ''))
             ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
        THEN pg_catalog.btrim(pg_catalog.current_setting('somnisense.tenant_id', true))::uuid
        ELSE NULL::uuid
    END;
$_$;


--
-- Name: current_somnisense_user_id(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_user_id() RETURNS uuid
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $_$
    SELECT CASE
        WHEN pg_catalog.btrim(COALESCE(pg_catalog.current_setting('somnisense.user_id', true), ''))
             ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
        THEN pg_catalog.btrim(pg_catalog.current_setting('somnisense.user_id', true))::uuid
        ELSE NULL::uuid
    END;
$_$;


--
-- Name: current_somnisense_worker_lease_token(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.current_somnisense_worker_lease_token() RETURNS uuid
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $_$
    SELECT CASE
        WHEN pg_catalog.btrim(COALESCE(pg_catalog.current_setting('somnisense.worker_lease_token', true), ''))
             ~ '^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'
        THEN pg_catalog.btrim(pg_catalog.current_setting('somnisense.worker_lease_token', true))::uuid
        ELSE NULL::uuid
    END;
$_$;


--
-- Name: enforce_clinical_report_immutability(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_clinical_report_immutability() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: enforce_clinical_report_initial_status(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_clinical_report_initial_status() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: enforce_clinician_workflow_column_guards(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_clinician_workflow_column_guards() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: enforce_finalized_recording_immutability(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_finalized_recording_immutability() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    IF OLD.finalized_at IS NOT NULL THEN
        IF NEW.session_id IS DISTINCT FROM OLD.session_id
            OR NEW.patient_id IS DISTINCT FROM OLD.patient_id
            OR NEW.owner_subject IS DISTINCT FROM OLD.owner_subject
            OR NEW.sync_contract IS DISTINCT FROM OLD.sync_contract
            OR NEW.sync_slope IS DISTINCT FROM OLD.sync_slope
            OR NEW.sync_intercept_s IS DISTINCT FROM OLD.sync_intercept_s
            OR NEW.duration_seconds IS DISTINCT FROM OLD.duration_seconds
            OR NEW.ingested_at IS DISTINCT FROM OLD.ingested_at
            OR NEW.finalized_at IS DISTINCT FROM OLD.finalized_at THEN
            RAISE EXCEPTION 'Cannot modify immutable fields on finalized session %', OLD.session_id
                USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: enforce_inference_lease_monotonicity(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_inference_lease_monotonicity() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_ctx_gpu_token UUID;
    v_is_worker     BOOLEAN;
    v_is_recovery   BOOLEAN;
BEGIN
    v_ctx_gpu_token := public.current_somnisense_gpu_lease_token();
    v_is_worker := public.has_somnisense_role('ROLE_system_worker');
    v_is_recovery := public.has_somnisense_role('ROLE_system_recovery');

    IF v_is_worker AND v_is_recovery THEN
        RAISE EXCEPTION 'Combined ROLE_system_worker and ROLE_system_recovery is forbidden on inference_resource_leases'
            USING ERRCODE = '42501';
    END IF;

    IF NEW.resource_key IS DISTINCT FROM OLD.resource_key THEN
        RAISE EXCEPTION 'Cannot change inference resource_key'
            USING ERRCODE = '42501';
    END IF;

    IF NEW.fencing_generation < OLD.fencing_generation THEN
        RAISE EXCEPTION 'fencing_generation cannot decrease (% -> %)', OLD.fencing_generation, NEW.fencing_generation
            USING ERRCODE = '42501';
    END IF;

    IF NEW.lease_token IS NOT NULL AND NEW.lease_token IS DISTINCT FROM OLD.lease_token THEN
        IF OLD.lease_token IS NOT NULL
           AND OLD.expires_at IS NOT NULL
           AND OLD.expires_at >= pg_catalog.clock_timestamp() THEN
            RAISE EXCEPTION 'Active GPU lease for % held until %; preemption forbidden', OLD.owner_id, OLD.expires_at
                USING ERRCODE = '42501';
        END IF;

        IF NEW.fencing_generation <> OLD.fencing_generation + 1 THEN
            RAISE EXCEPTION 'New GPU lease acquisition must increment fencing_generation strictly by +1'
                USING ERRCODE = '42501';
        END IF;
    ELSIF NEW.lease_token IS NOT NULL AND NEW.lease_token = OLD.lease_token THEN
        -- Heartbeat / renewal by current holder only (unconditional expiry & fail-closed token verification)
        IF OLD.expires_at IS NOT NULL AND OLD.expires_at < pg_catalog.clock_timestamp() THEN
            RAISE EXCEPTION 'Cannot renew expired GPU lease without re-acquiring'
                USING ERRCODE = '42501';
        END IF;
        IF NEW.owner_id IS DISTINCT FROM OLD.owner_id
           OR NEW.fencing_generation IS DISTINCT FROM OLD.fencing_generation
           OR NEW.acquired_at IS DISTINCT FROM OLD.acquired_at THEN
            RAISE EXCEPTION 'Cannot mutate owner, generation, or acquired_at on GPU lease renewal'
                USING ERRCODE = '42501';
        END IF;
        IF v_ctx_gpu_token IS NULL OR OLD.lease_token IS DISTINCT FROM v_ctx_gpu_token THEN
            RAISE EXCEPTION 'Missing or stale gpu_lease_token on GPU lease renewal'
                USING ERRCODE = '42501';
        END IF;
    ELSIF NEW.lease_token IS NULL AND OLD.lease_token IS NOT NULL THEN
        IF v_is_recovery AND NOT v_is_worker THEN
            -- Recovery may clean up strictly EXPIRED GPU leases only, preserving monotonic fencing_generation
            IF OLD.expires_at IS NULL OR OLD.expires_at >= pg_catalog.clock_timestamp() THEN
                RAISE EXCEPTION 'Recovery cannot release an active unexpired GPU lease'
                    USING ERRCODE = '42501';
            END IF;
            IF NEW.fencing_generation <> OLD.fencing_generation THEN
                RAISE EXCEPTION 'Recovery GPU cleanup must preserve fencing_generation'
                    USING ERRCODE = '42501';
            END IF;
        ELSE
            IF OLD.expires_at IS NOT NULL AND OLD.expires_at < pg_catalog.clock_timestamp() THEN
                RAISE EXCEPTION 'Expired GPU lease must be cleaned up by recovery or re-acquired with bumped generation'
                    USING ERRCODE = '42501';
            END IF;
            IF v_ctx_gpu_token IS NULL OR OLD.lease_token IS DISTINCT FROM v_ctx_gpu_token THEN
                RAISE EXCEPTION 'Missing or stale gpu_lease_token on GPU lease release'
                    USING ERRCODE = '42501';
            END IF;
            IF NEW.fencing_generation <> OLD.fencing_generation THEN
                RAISE EXCEPTION 'GPU lease release must preserve fencing_generation'
                    USING ERRCODE = '42501';
            END IF;
        END IF;
    ELSIF NEW.lease_token IS NULL AND OLD.lease_token IS NULL THEN
        IF NEW.fencing_generation IS DISTINCT FROM OLD.fencing_generation THEN
            RAISE EXCEPTION 'Cannot mutate fencing_generation while GPU lease is unheld'
                USING ERRCODE = '42501';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_notification_outbox_immutability(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_notification_outbox_immutability() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'notification_outbox rows cannot be deleted.'
            USING ERRCODE = '42501';
    END IF;
    IF NEW.outbox_id IS DISTINCT FROM OLD.outbox_id
       OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id
       OR NEW.notification_id IS DISTINCT FROM OLD.notification_id
       OR NEW.channel IS DISTINCT FROM OLD.channel
       OR NEW.template_code IS DISTINCT FROM OLD.template_code
       OR NEW.recipient_user_id IS DISTINCT FROM OLD.recipient_user_id
       OR NEW.recipient_address IS DISTINCT FROM OLD.recipient_address
       OR NEW.idempotency_key IS DISTINCT FROM OLD.idempotency_key
       OR NEW.max_attempts IS DISTINCT FROM OLD.max_attempts
       OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
        RAISE EXCEPTION 'Immutable routing columns on notification_outbox cannot be modified.'
            USING ERRCODE = '42501';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: enforce_patient_consent_event_invariants(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_patient_consent_event_invariants() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_active_tenant_id    UUID;
    v_cohort_origin       TEXT;
    v_patient_pseudonym   TEXT;
    v_link_exists         BOOLEAN;
    v_membership_active   BOOLEAN;
    v_actor_subj          TEXT;
BEGIN
    v_active_tenant_id := public.current_somnisense_tenant_id();
    IF v_active_tenant_id IS NULL OR NEW.tenant_id IS DISTINCT FROM v_active_tenant_id THEN
        RAISE EXCEPTION 'Consent tenant % does not match active tenant context', NEW.tenant_id
            USING ERRCODE = '42501';
    END IF;

    v_actor_subj := public.current_somnisense_actor_subject();
    IF v_actor_subj IS NULL OR NEW.actor_subject IS DISTINCT FROM v_actor_subj THEN
        RAISE EXCEPTION 'Consent event actor_subject must match authenticated actor subject'
            USING ERRCODE = '42501';
    END IF;

    IF NOT public.internal_patient_in_active_tenant(NEW.patient_id) THEN
        RAISE EXCEPTION 'Consent tenant % does not match patient % active tenant binding', NEW.tenant_id, NEW.patient_id
            USING ERRCODE = '42501';
    END IF;

    -- Unconditional synthetic-patient exclusion across all roles (using trigger-scoped migrator SELECT)
    SELECT p.cohort_origin, p.patient_pseudonym
    INTO v_cohort_origin, v_patient_pseudonym
    FROM public.patients p
    WHERE p.patient_id = NEW.patient_id;

    IF v_cohort_origin IS NULL THEN
        RAISE EXCEPTION 'Patient record % not found in active tenant for consent event', NEW.patient_id
            USING ERRCODE = '23503';
    END IF;

    IF v_cohort_origin = 'SYNTHETIC_SIM' OR v_patient_pseudonym ~ '^ADV_SIM_' THEN
        RAISE EXCEPTION 'Synthetic patient % is ineligible for patient portal linking or consent', NEW.patient_id
            USING ERRCODE = '23514';
    END IF;

    SELECT EXISTS (
        SELECT 1
        FROM public.patient_user_links pul
        WHERE pul.patient_id = NEW.patient_id
          AND pul.user_id = NEW.user_id
          AND pul.link_status = 'ACTIVE'
    )
    INTO v_link_exists;

    IF NOT v_link_exists THEN
        RAISE EXCEPTION 'Consent event requires an ACTIVE patient_user_links binding for patient % and user %',
            NEW.patient_id, NEW.user_id
            USING ERRCODE = '23514';
    END IF;

    SELECT EXISTS (
        SELECT 1
        FROM public.tenant_memberships tm
        JOIN public.tenants t ON t.tenant_id = tm.tenant_id
        JOIN public.users u ON u.user_id = tm.user_id
        WHERE tm.tenant_id = NEW.tenant_id
          AND tm.user_id = NEW.user_id
          AND tm.tenant_role = 'patient'
          AND tm.membership_status = 'ACTIVE'
          AND t.tenant_status = 'ACTIVE'
          AND u.account_status = 'ACTIVE'
    )
    INTO v_membership_active;

    IF NOT v_membership_active THEN
        RAISE EXCEPTION 'Consent event requires an ACTIVE patient user and tenant membership in tenant %', NEW.tenant_id
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_patient_profile_merge_guard(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_patient_profile_merge_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_target_tenant UUID;
    v_target_merged_into UUID;
    v_target_status TEXT;
BEGIN
    IF NEW.merged_into_patient_id IS NULL THEN
        RETURN NEW;
    END IF;

    IF NEW.merged_into_patient_id = NEW.patient_id THEN
        RAISE EXCEPTION 'Patient record cannot be merged into itself'
            USING ERRCODE = '23514';
    END IF;

    SELECT pp.tenant_id, pp.merged_into_patient_id, pp.record_status
      INTO v_target_tenant, v_target_merged_into, v_target_status
      FROM public.patient_profiles pp
     WHERE pp.patient_id = NEW.merged_into_patient_id
     FOR UPDATE;

    IF NOT FOUND OR v_target_tenant <> NEW.tenant_id THEN
        RAISE EXCEPTION 'Merge target patient profile must exist in the same tenant'
            USING ERRCODE = '23514';
    END IF;

    IF v_target_merged_into IS NOT NULL OR v_target_status = 'ARCHIVED' THEN
        RAISE EXCEPTION 'Merge target patient profile cannot be archived or already merged'
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_patient_user_link_non_synthetic(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_patient_user_link_non_synthetic() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_cohort_origin     TEXT;
    v_patient_pseudonym TEXT;
BEGIN
    SELECT p.cohort_origin, p.patient_pseudonym
    INTO v_cohort_origin, v_patient_pseudonym
    FROM public.patients p
    WHERE p.patient_id = NEW.patient_id;

    IF v_cohort_origin IS NULL THEN
        RAISE EXCEPTION 'Patient record % not accessible or missing in active tenant for patient_user_links', NEW.patient_id
            USING ERRCODE = '42501';
    END IF;

    IF v_cohort_origin = 'SYNTHETIC_SIM' OR v_patient_pseudonym ~ '^ADV_SIM_' THEN
        RAISE EXCEPTION 'Synthetic patient % is ineligible for patient portal linking', NEW.patient_id
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_patient_user_link_verification(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_patient_user_link_verification() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_activating BOOLEAN := false;
    v_provenance_changed BOOLEAN := false;
BEGIN
    IF TG_OP = 'UPDATE' THEN
        IF NEW.patient_id IS DISTINCT FROM OLD.patient_id OR NEW.user_id IS DISTINCT FROM OLD.user_id THEN
            RAISE EXCEPTION 'patient_id and user_id are immutable on patient_user_links; revoke and create a new verified link'
                USING ERRCODE = '42501';
        END IF;
        v_activating := (NEW.link_status = 'ACTIVE' AND OLD.link_status IS DISTINCT FROM 'ACTIVE');
        v_provenance_changed := (
            NEW.verified_by_user_id IS DISTINCT FROM OLD.verified_by_user_id
            OR NEW.verified_by_subject IS DISTINCT FROM OLD.verified_by_subject
            OR NEW.verification_method IS DISTINCT FROM OLD.verification_method
            OR NEW.verified_at IS DISTINCT FROM OLD.verified_at
        );
    ELSE
        v_activating := (NEW.link_status = 'ACTIVE');
    END IF;

    IF v_activating OR (NEW.link_status = 'ACTIVE' AND v_provenance_changed) THEN
        IF NEW.verification_method IS NULL OR NEW.verification_method = 'LEGACY_UNRECORDED' THEN
            RAISE EXCEPTION 'Active patient-user links require an explicit non-legacy verification method'
                USING ERRCODE = '23514';
        END IF;
        IF NEW.verified_by_user_id IS NULL
           OR NULLIF(pg_catalog.btrim(COALESCE(NEW.verified_by_subject, '')), '') IS NULL
           OR NEW.verified_at IS NULL THEN
            RAISE EXCEPTION 'Active patient-user links require verified_by_user_id, verified_by_subject, and verified_at'
                USING ERRCODE = '23514';
        END IF;
        IF NEW.verified_by_user_id = NEW.user_id THEN
            RAISE EXCEPTION 'Self-verification of patient-user portal links is forbidden'
                USING ERRCODE = '42501';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_predicted_event_interval_fencing(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_predicted_event_interval_fencing() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_job_status  TEXT;
    v_lease_token UUID;
    v_expires_at  TIMESTAMPTZ;
    v_gen         BIGINT;
    v_ctx_token   UUID;
    v_ctx_gen     BIGINT;
BEGIN
    SELECT pr.job_status, pr.worker_lease_token, pr.lease_expires_at, pr.fencing_generation
    INTO v_job_status, v_lease_token, v_expires_at, v_gen
    FROM public.prediction_runs pr
    WHERE pr.run_id = NEW.run_id;

    IF v_job_status = 'QUEUED' AND v_lease_token IS NULL THEN
        RAISE EXCEPTION 'Cannot persist predicted events for unclaimed QUEUED prediction run %', NEW.run_id
            USING ERRCODE = '42501';
    END IF;

    IF v_lease_token IS NOT NULL THEN
        IF v_expires_at IS NOT NULL AND v_expires_at < pg_catalog.clock_timestamp() THEN
            RAISE EXCEPTION 'Cannot persist predicted events for expired lease on prediction run %', NEW.run_id
                USING ERRCODE = '42501';
        END IF;

        v_ctx_token := public.current_somnisense_worker_lease_token();
        IF v_ctx_token IS NULL OR v_lease_token IS DISTINCT FROM v_ctx_token THEN
            RAISE EXCEPTION 'Missing or stale worker_lease_token on predicted_event_intervals insert for run %', NEW.run_id
                USING ERRCODE = '42501';
        END IF;

        IF v_gen IS NOT NULL THEN
            v_ctx_gen := public.current_somnisense_fencing_generation();
            IF v_ctx_gen IS NULL OR v_gen IS DISTINCT FROM v_ctx_gen THEN
                RAISE EXCEPTION 'Missing or stale fencing_generation on predicted_event_intervals insert for run %', NEW.run_id
                    USING ERRCODE = '42501';
            END IF;
        END IF;
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_prediction_run_lineage_immutability(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_prediction_run_lineage_immutability() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: enforce_prediction_run_worker_fencing(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_prediction_run_worker_fencing() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_ctx_lease_token  UUID;
    v_ctx_gen          BIGINT;
    v_is_recovery      BOOLEAN;
    v_is_admin         BOOLEAN;
    v_is_worker        BOOLEAN;
    v_is_researcher    BOOLEAN;
    v_is_reclaim       BOOLEAN;
    v_is_retry_requeue BOOLEAN;
BEGIN
    v_is_worker     := public.has_somnisense_role('ROLE_system_worker');
    v_is_recovery   := public.has_somnisense_role('ROLE_system_recovery');
    v_is_admin      := public.has_somnisense_role('ROLE_system_admin');
    v_is_researcher := public.has_somnisense_role('ROLE_researcher_analyst');

    IF NOT v_is_admin AND NEW.max_attempts IS DISTINCT FROM OLD.max_attempts THEN
        RAISE EXCEPTION 'Only system_admin may alter max_attempts on prediction run %', OLD.run_id
            USING ERRCODE = '42501';
    END IF;

    IF v_is_worker AND v_is_recovery AND NOT v_is_admin THEN
        RAISE EXCEPTION 'Combined ROLE_system_worker and ROLE_system_recovery is forbidden on prediction_runs'
            USING ERRCODE = '42501';
    END IF;

    IF v_is_researcher AND v_is_recovery AND NOT v_is_admin THEN
        RAISE EXCEPTION 'Combined ROLE_researcher_analyst and ROLE_system_recovery is forbidden on prediction_runs'
            USING ERRCODE = '42501';
    END IF;

    IF v_is_worker AND NOT v_is_admin THEN
        IF OLD.worker_lease_token IS NULL
           AND NEW.worker_lease_token IS NOT NULL
           AND OLD.next_attempt_at IS NOT NULL
           AND OLD.next_attempt_at > pg_catalog.clock_timestamp() THEN
            RAISE EXCEPTION 'Cannot claim prediction run % before next_attempt_at eligibility', OLD.run_id
                USING ERRCODE = '42501';
        END IF;

        v_is_reclaim := (
            OLD.job_status = 'QUEUED'
            AND NEW.job_status = 'QUEUED'
            AND NEW.worker_lease_token IS NOT NULL
            AND NEW.worker_id IS NOT NULL
            AND NEW.next_attempt_at IS NULL
            AND (
                (
                    OLD.worker_lease_token IS NULL
                    AND (OLD.next_attempt_at IS NULL OR OLD.next_attempt_at <= pg_catalog.clock_timestamp())
                )
                OR (
                    OLD.worker_lease_token IS NOT NULL
                    AND OLD.lease_expires_at IS NOT NULL
                    AND OLD.lease_expires_at < pg_catalog.clock_timestamp()
                    AND NEW.worker_lease_token IS DISTINCT FROM OLD.worker_lease_token
                )
            )
        );

        v_is_retry_requeue := (
            OLD.worker_lease_token IS NOT NULL
            AND OLD.attempt_count < OLD.max_attempts
            AND OLD.job_status IN (
                'QUEUED',
                'LOADING_CHECKPOINTS',
                'EXTRACTING_FEATURES',
                'INFERRING',
                'CALIBRATING',
                'POSTPROCESSING'
            )
            AND NEW.job_status = 'QUEUED'
            AND NEW.worker_id IS NULL
            AND NEW.worker_lease_token IS NULL
            AND NEW.claimed_at IS NULL
            AND NEW.lease_expires_at IS NULL
            AND NEW.heartbeat_at IS NULL
            AND NEW.next_attempt_at IS NOT NULL
            AND NEW.next_attempt_at > pg_catalog.clock_timestamp()
            AND NEW.error_code IS NOT NULL
            AND pg_catalog.length(pg_catalog.btrim(NEW.error_code)) > 0
            AND pg_catalog.length(NEW.error_code) <= 128
            AND NEW.attempt_count = OLD.attempt_count
            AND NEW.fencing_generation IS NOT DISTINCT FROM OLD.fencing_generation
            AND NEW.completed_at IS NOT DISTINCT FROM OLD.completed_at
        );

        IF v_is_reclaim THEN
            IF NEW.attempt_count <> OLD.attempt_count + 1 OR NEW.attempt_count > OLD.max_attempts THEN
                RAISE EXCEPTION 'Claim/reclaim on prediction run % must increment attempt_count within max_attempts', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;
            IF NEW.fencing_generation IS NULL
               OR NEW.fencing_generation <> COALESCE(OLD.fencing_generation, 0) + 1 THEN
                RAISE EXCEPTION 'Claim/reclaim on prediction run % must increment fencing_generation by +1', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;
        ELSIF v_is_retry_requeue THEN
            IF OLD.lease_expires_at IS NOT NULL AND OLD.lease_expires_at < pg_catalog.clock_timestamp() THEN
                RAISE EXCEPTION 'Worker lease expired for prediction run %', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;

            v_ctx_lease_token := public.current_somnisense_worker_lease_token();
            IF v_ctx_lease_token IS NULL OR OLD.worker_lease_token IS DISTINCT FROM v_ctx_lease_token THEN
                RAISE EXCEPTION 'Missing or stale worker_lease_token for prediction run %', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;

            IF OLD.fencing_generation IS NOT NULL THEN
                v_ctx_gen := public.current_somnisense_fencing_generation();
                IF v_ctx_gen IS NULL OR OLD.fencing_generation IS DISTINCT FROM v_ctx_gen THEN
                    RAISE EXCEPTION 'Missing or stale fencing_generation for prediction run %', OLD.run_id
                        USING ERRCODE = '42501';
                END IF;
            END IF;

            IF NEW.calibrator_sha256 IS DISTINCT FROM OLD.calibrator_sha256
               OR NEW.hysteresis_config IS DISTINCT FROM OLD.hysteresis_config
               OR NEW.hard_quality_masked_reasons IS DISTINCT FROM OLD.hard_quality_masked_reasons
               OR NEW.output_npz_uri IS DISTINCT FROM OLD.output_npz_uri
               OR NEW.output_npz_sha256 IS DISTINCT FROM OLD.output_npz_sha256
               OR NEW.abstain_pct IS DISTINCT FROM OLD.abstain_pct
               OR NEW.audio_active_pct IS DISTINCT FROM OLD.audio_active_pct
               OR NEW.spo2_active_pct IS DISTINCT FROM OLD.spo2_active_pct
               OR NEW.mean_gate_phys IS DISTINCT FROM OLD.mean_gate_phys
               OR NEW.mean_gate_audio IS DISTINCT FROM OLD.mean_gate_audio
               OR NEW.max_gate_audio_observed IS DISTINCT FROM OLD.max_gate_audio_observed
               OR NEW.event_rate_per_valid_hour IS DISTINCT FROM OLD.event_rate_per_valid_hour THEN
                RAISE EXCEPTION 'Retry requeue cannot modify output or metric columns on prediction run %', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;
        ELSE
            IF OLD.worker_lease_token IS NULL
               AND (OLD.next_attempt_at IS NOT NULL OR OLD.attempt_count > 0) THEN
                RAISE EXCEPTION 'Cannot mutate unleased or retry-scheduled prediction run % without valid claim', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;

            IF NEW.next_attempt_at IS NOT NULL THEN
                RAISE EXCEPTION 'Worker cannot set next_attempt_at outside retry requeue on prediction run %', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;

            IF NEW.attempt_count < OLD.attempt_count THEN
                RAISE EXCEPTION 'Worker cannot decrement attempt_count on prediction run %', OLD.run_id
                    USING ERRCODE = '42501';
            END IF;

            IF OLD.worker_lease_token IS NOT NULL THEN
                IF OLD.lease_expires_at IS NOT NULL AND OLD.lease_expires_at < pg_catalog.clock_timestamp() THEN
                    RAISE EXCEPTION 'Worker lease expired for prediction run %', OLD.run_id
                        USING ERRCODE = '42501';
                END IF;

                IF NEW.worker_lease_token IS DISTINCT FROM OLD.worker_lease_token
                   OR NEW.worker_id IS DISTINCT FROM OLD.worker_id THEN
                    RAISE EXCEPTION 'Worker cannot reassign active lease ownership on prediction run %', OLD.run_id
                        USING ERRCODE = '42501';
                END IF;

                v_ctx_lease_token := public.current_somnisense_worker_lease_token();
                IF v_ctx_lease_token IS NULL OR OLD.worker_lease_token IS DISTINCT FROM v_ctx_lease_token THEN
                    RAISE EXCEPTION 'Missing or stale worker_lease_token for prediction run %', OLD.run_id
                        USING ERRCODE = '42501';
                END IF;

                IF OLD.fencing_generation IS NOT NULL THEN
                    v_ctx_gen := public.current_somnisense_fencing_generation();
                    IF v_ctx_gen IS NULL OR OLD.fencing_generation IS DISTINCT FROM v_ctx_gen THEN
                        RAISE EXCEPTION 'Missing or stale fencing_generation for prediction run %', OLD.run_id
                            USING ERRCODE = '42501';
                    END IF;
                END IF;
            END IF;
        END IF;

        IF OLD.fencing_generation IS NOT NULL
           AND NEW.fencing_generation IS NOT NULL
           AND NEW.fencing_generation < OLD.fencing_generation THEN
            RAISE EXCEPTION 'Fencing generation cannot regress on prediction run %', OLD.run_id
                USING ERRCODE = '42501';
        END IF;
    ELSIF v_is_recovery AND NOT v_is_admin THEN
        IF OLD.worker_lease_token IS NOT NULL
           AND (OLD.lease_expires_at IS NULL OR OLD.lease_expires_at >= pg_catalog.clock_timestamp()) THEN
            RAISE EXCEPTION 'Recovery cannot touch an unexpired leased prediction run %', OLD.run_id
                USING ERRCODE = '42501';
        END IF;

        IF NEW.attempt_count IS DISTINCT FROM OLD.attempt_count
           OR NEW.fencing_generation IS DISTINCT FROM OLD.fencing_generation THEN
            RAISE EXCEPTION 'Recovery cannot alter attempt_count or fencing_generation on prediction run %', OLD.run_id
                USING ERRCODE = '42501';
        END IF;

        IF NEW.session_id IS DISTINCT FROM OLD.session_id
           OR NEW.model_version_id IS DISTINCT FROM OLD.model_version_id
           OR NEW.quality_assessment_id IS DISTINCT FROM OLD.quality_assessment_id
           OR NEW.sync_contract_used IS DISTINCT FROM OLD.sync_contract_used
           OR NEW.operating_regime IS DISTINCT FROM OLD.operating_regime
           OR NEW.qc_rule_profile IS DISTINCT FROM OLD.qc_rule_profile
           OR NEW.apply_quality_safety_rules IS DISTINCT FROM OLD.apply_quality_safety_rules
           OR NEW.calibration_status IS DISTINCT FROM OLD.calibration_status
           OR NEW.calibrator_sha256 IS DISTINCT FROM OLD.calibrator_sha256
           OR NEW.hysteresis_config IS DISTINCT FROM OLD.hysteresis_config
           OR NEW.hard_quality_masked_reasons IS DISTINCT FROM OLD.hard_quality_masked_reasons
           OR NEW.output_npz_uri IS DISTINCT FROM OLD.output_npz_uri
           OR NEW.output_npz_sha256 IS DISTINCT FROM OLD.output_npz_sha256
           OR NEW.abstain_pct IS DISTINCT FROM OLD.abstain_pct
           OR NEW.audio_active_pct IS DISTINCT FROM OLD.audio_active_pct
           OR NEW.spo2_active_pct IS DISTINCT FROM OLD.spo2_active_pct
           OR NEW.mean_gate_phys IS DISTINCT FROM OLD.mean_gate_phys
           OR NEW.mean_gate_audio IS DISTINCT FROM OLD.mean_gate_audio
           OR NEW.max_gate_audio_observed IS DISTINCT FROM OLD.max_gate_audio_observed
           OR NEW.event_rate_per_valid_hour IS DISTINCT FROM OLD.event_rate_per_valid_hour
           OR NEW.next_attempt_at IS DISTINCT FROM OLD.next_attempt_at
           OR NEW.created_at IS DISTINCT FROM OLD.created_at THEN
            RAISE EXCEPTION 'Recovery cannot modify lineage, execution, metric, retry, or artifact columns on prediction run %', OLD.run_id
                USING ERRCODE = '42501';
        END IF;

        IF NOT (
            (
                OLD.worker_lease_token IS NOT NULL
                AND OLD.job_status = 'QUEUED'
                AND NEW.job_status = 'QUEUED'
                AND NEW.worker_id IS NULL
                AND NEW.worker_lease_token IS NULL
                AND NEW.claimed_at IS NULL
                AND NEW.lease_expires_at IS NULL
                AND NEW.heartbeat_at IS NULL
                AND NEW.error_code IS NOT DISTINCT FROM OLD.error_code
                AND NEW.completed_at IS NOT DISTINCT FROM OLD.completed_at
            )
            OR (
                OLD.job_status IN ('QUEUED', 'LOADING_CHECKPOINTS', 'EXTRACTING_FEATURES', 'INFERRING', 'CALIBRATING', 'POSTPROCESSING')
                AND NEW.job_status = 'FAILED'
                AND (
                    (OLD.worker_lease_token IS NOT NULL AND NEW.error_code IN ('ORPHANED_BY_RESTART', 'WORKER_LEASE_EXPIRED'))
                    OR (OLD.worker_lease_token IS NULL AND NEW.error_code = 'ORPHANED_BY_RESTART')
                )
                AND NEW.completed_at IS NOT NULL
            )
        ) THEN
            RAISE EXCEPTION 'Recovery transition not permitted on prediction run %', OLD.run_id
                USING ERRCODE = '42501';
        END IF;
    ELSIF NOT v_is_admin THEN
        IF NEW.worker_id IS DISTINCT FROM OLD.worker_id
           OR NEW.worker_lease_token IS DISTINCT FROM OLD.worker_lease_token
           OR NEW.claimed_at IS DISTINCT FROM OLD.claimed_at
           OR NEW.lease_expires_at IS DISTINCT FROM OLD.lease_expires_at
           OR NEW.heartbeat_at IS DISTINCT FROM OLD.heartbeat_at
           OR NEW.attempt_count IS DISTINCT FROM OLD.attempt_count
           OR NEW.fencing_generation IS DISTINCT FROM OLD.fencing_generation
           OR NEW.next_attempt_at IS DISTINCT FROM OLD.next_attempt_at
           OR NEW.calibrator_sha256 IS DISTINCT FROM OLD.calibrator_sha256
           OR NEW.hysteresis_config IS DISTINCT FROM OLD.hysteresis_config
           OR NEW.hard_quality_masked_reasons IS DISTINCT FROM OLD.hard_quality_masked_reasons
           OR NEW.output_npz_uri IS DISTINCT FROM OLD.output_npz_uri
           OR NEW.output_npz_sha256 IS DISTINCT FROM OLD.output_npz_sha256
           OR NEW.abstain_pct IS DISTINCT FROM OLD.abstain_pct
           OR NEW.audio_active_pct IS DISTINCT FROM OLD.audio_active_pct
           OR NEW.spo2_active_pct IS DISTINCT FROM OLD.spo2_active_pct
           OR NEW.mean_gate_phys IS DISTINCT FROM OLD.mean_gate_phys
           OR NEW.mean_gate_audio IS DISTINCT FROM OLD.mean_gate_audio
           OR NEW.max_gate_audio_observed IS DISTINCT FROM OLD.max_gate_audio_observed
           OR NEW.event_rate_per_valid_hour IS DISTINCT FROM OLD.event_rate_per_valid_hour
           OR NEW.completed_at IS DISTINCT FROM OLD.completed_at THEN
            RAISE EXCEPTION 'Non-worker caller cannot modify worker lease, execution, or output fields on prediction run %', OLD.run_id
                USING ERRCODE = '42501';
        END IF;
        IF NEW.job_status IS DISTINCT FROM OLD.job_status
           AND NOT (
               OLD.job_status = 'QUEUED'
               AND OLD.worker_lease_token IS NULL
               AND NEW.job_status = 'FAILED'
               AND NEW.error_code = 'EXECUTOR_QUEUE_FULL'
           ) THEN
            RAISE EXCEPTION 'Non-worker caller cannot transition job_status on prediction run %', OLD.run_id
                USING ERRCODE = '42501';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_professional_credential_guard(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_professional_credential_guard() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_is_admin BOOLEAN := public.has_somnisense_role('ROLE_system_admin');
    v_actor_user_id UUID := public.current_somnisense_user_id();
    v_cred_fields_changed BOOLEAN := false;
    v_verification_changed BOOLEAN := false;
    v_is_reset_to_unverified BOOLEAN := false;
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NOT v_is_admin THEN
            IF NEW.credential_verification_status <> 'UNVERIFIED'
               OR NEW.credential_verified_by_subject IS NOT NULL
               OR NEW.credential_verified_at IS NOT NULL
               OR NEW.credential_verification_notes IS NOT NULL THEN
                RAISE EXCEPTION 'Only system_admin may set professional credential verification fields'
                    USING ERRCODE = '42501';
            END IF;
        ELSE
            IF NEW.credential_verification_status = 'VERIFIED'
               AND v_actor_user_id IS NOT NULL
               AND NEW.user_id = v_actor_user_id THEN
                RAISE EXCEPTION 'Users cannot verify their own professional credentials'
                    USING ERRCODE = '42501';
            END IF;
            IF NEW.credential_verification_status = 'VERIFIED'
               AND (NULLIF(pg_catalog.btrim(COALESCE(NEW.credential_verified_by_subject, '')), '') IS NULL
                    OR NEW.credential_verified_at IS NULL) THEN
                RAISE EXCEPTION 'Verified credentials require verifier subject and timestamp'
                    USING ERRCODE = '23514';
            END IF;
        END IF;
        RETURN NEW;
    END IF;

    v_cred_fields_changed := (
        NEW.primary_tenant_id IS DISTINCT FROM OLD.primary_tenant_id
        OR NEW.designation IS DISTINCT FROM OLD.designation
        OR NEW.department IS DISTINCT FROM OLD.department
        OR NEW.specialty IS DISTINCT FROM OLD.specialty
        OR NEW.registration_identifier IS DISTINCT FROM OLD.registration_identifier
    );

    v_verification_changed := (
        NEW.credential_verification_status IS DISTINCT FROM OLD.credential_verification_status
        OR NEW.credential_verified_by_subject IS DISTINCT FROM OLD.credential_verified_by_subject
        OR NEW.credential_verified_at IS DISTINCT FROM OLD.credential_verified_at
        OR NEW.credential_verification_notes IS DISTINCT FROM OLD.credential_verification_notes
    );

    v_is_reset_to_unverified := (
        NEW.credential_verification_status = 'UNVERIFIED'
        AND NEW.credential_verified_by_subject IS NULL
        AND NEW.credential_verified_at IS NULL
        AND NEW.credential_verification_notes IS NULL
    );

    IF NOT v_is_admin THEN
        IF v_verification_changed AND NOT (v_cred_fields_changed AND v_is_reset_to_unverified) THEN
            RAISE EXCEPTION 'Only system_admin may modify professional credential verification fields'
                USING ERRCODE = '42501';
        END IF;
        IF v_cred_fields_changed AND OLD.credential_verification_status <> 'UNVERIFIED' THEN
            NEW.credential_verification_status := 'UNVERIFIED';
            NEW.credential_verified_by_subject := NULL;
            NEW.credential_verified_at := NULL;
            NEW.credential_verification_notes := NULL;
        END IF;
    ELSE
        IF v_cred_fields_changed
           AND OLD.credential_verification_status <> 'UNVERIFIED'
           AND NOT v_verification_changed THEN
            NEW.credential_verification_status := 'UNVERIFIED';
            NEW.credential_verified_by_subject := NULL;
            NEW.credential_verified_at := NULL;
            NEW.credential_verification_notes := NULL;
        END IF;
        IF NEW.credential_verification_status = 'VERIFIED'
           AND (OLD.credential_verification_status <> 'VERIFIED' OR v_verification_changed)
           AND v_actor_user_id IS NOT NULL
           AND NEW.user_id = v_actor_user_id THEN
            RAISE EXCEPTION 'Users cannot verify their own professional credentials'
                USING ERRCODE = '42501';
        END IF;
        IF NEW.credential_verification_status = 'VERIFIED'
           AND (NULLIF(pg_catalog.btrim(COALESCE(NEW.credential_verified_by_subject, '')), '') IS NULL
                OR NEW.credential_verified_at IS NULL) THEN
            RAISE EXCEPTION 'Verified credentials require verifier subject and timestamp'
                USING ERRCODE = '23514';
        END IF;
        IF NEW.credential_verification_status IN ('UNVERIFIED', 'PENDING_REVIEW') THEN
            NEW.credential_verified_by_subject := NULL;
            NEW.credential_verified_at := NULL;
        END IF;
    END IF;

    RETURN NEW;
END;
$$;


--
-- Name: enforce_recording_session_role_column_guards(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_recording_session_role_column_guards() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    IF public.has_somnisense_role('ROLE_system_worker')
       AND NOT public.has_somnisense_role('ROLE_system_admin') THEN
        IF NEW.session_id IS DISTINCT FROM OLD.session_id
           OR NEW.patient_id IS DISTINCT FROM OLD.patient_id
           OR NEW.owner_subject IS DISTINCT FROM OLD.owner_subject
           OR NEW.sync_contract IS DISTINCT FROM OLD.sync_contract
           OR NEW.sync_slope IS DISTINCT FROM OLD.sync_slope
           OR NEW.sync_intercept_s IS DISTINCT FROM OLD.sync_intercept_s
           OR NEW.duration_seconds IS DISTINCT FROM OLD.duration_seconds
           OR NEW.ingested_at IS DISTINCT FROM OLD.ingested_at
           OR NEW.finalized_at IS DISTINCT FROM OLD.finalized_at
           OR NEW.purge_due_at IS DISTINCT FROM OLD.purge_due_at
           OR NEW.purged_at IS DISTINCT FROM OLD.purged_at
           OR NEW.tenant_id IS DISTINCT FROM OLD.tenant_id THEN
            RAISE EXCEPTION 'ROLE_system_worker is restricted to lifecycle_status updates on recording_sessions %', OLD.session_id
                USING ERRCODE = '42501';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: enforce_study_asset_version_immutability(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_study_asset_version_immutability() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: enforce_workflow_notification_immutability(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.enforce_workflow_notification_immutability() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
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
       OR NEW.idempotency_key IS DISTINCT FROM OLD.idempotency_key
       OR (OLD.read_at IS NOT NULL AND NEW.read_at IS DISTINCT FROM OLD.read_at) THEN
        RAISE EXCEPTION 'Only setting read_at (once) is permitted on workflow_notifications.'
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: has_somnisense_role(text); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.has_somnisense_role(target_role text) RETURNS boolean
    LANGUAGE sql STABLE
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT COALESCE(
        NULLIF(pg_catalog.btrim(target_role), '') IS NOT NULL
        AND EXISTS (
            SELECT 1
            FROM pg_catalog.unnest(
                pg_catalog.string_to_array(
                    COALESCE(pg_catalog.current_setting('somnisense.actor_roles', true), ''),
                    ','
                )
            ) AS r
            WHERE pg_catalog.btrim(r) = pg_catalog.btrim(target_role)
        ),
        false
    );
$$;


--
-- Name: internal_clinician_assigned_to_patient(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_clinician_assigned_to_patient(p_patient_id uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT COALESCE(
        public.has_somnisense_role('ROLE_clinician_reviewer')
        AND p_patient_id IS NOT NULL
        AND public.current_somnisense_tenant_id() IS NOT NULL
        AND (
            (
                public.current_somnisense_user_id() IS NOT NULL
                AND EXISTS (
                    SELECT 1
                    FROM public.patient_care_assignments pca
                    WHERE pca.tenant_id = public.current_somnisense_tenant_id()
                      AND pca.patient_id = p_patient_id
                      AND pca.clinician_user_id = public.current_somnisense_user_id()
                      AND pca.assignment_status = 'ACTIVE'
                )
            )
            OR (
                public.current_somnisense_actor_subject() IS NOT NULL
                AND EXISTS (
                    SELECT 1
                    FROM public.recording_sessions rs
                    JOIN public.session_reviewer_assignments sra
                      ON sra.session_id = rs.session_id
                    WHERE rs.tenant_id = public.current_somnisense_tenant_id()
                      AND rs.patient_id = p_patient_id
                      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
                )
            )
        ),
        false
    );
$$;


--
-- Name: internal_clinician_eligible_in_tenant(uuid, uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_clinician_eligible_in_tenant(p_tenant_id uuid, p_user_id uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT COALESCE(
        public.has_somnisense_role('ROLE_researcher_analyst')
        AND p_tenant_id IS NOT NULL
        AND p_user_id IS NOT NULL
        AND p_tenant_id = public.current_somnisense_tenant_id()
        AND EXISTS (
            SELECT 1
            FROM public.tenants t
            JOIN public.tenant_memberships tm
              ON tm.tenant_id = t.tenant_id
            JOIN public.users u
              ON u.user_id = tm.user_id
            WHERE t.tenant_id = p_tenant_id
              AND t.tenant_status = 'ACTIVE'
              AND tm.user_id = p_user_id
              AND tm.tenant_role = 'clinician_reviewer'
              AND tm.membership_status = 'ACTIVE'
              AND u.account_status = 'ACTIVE'
        ),
        false
    );
$$;


--
-- Name: internal_find_notification_id_by_idem(text); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_find_notification_id_by_idem(p_idempotency_key text) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT wn.notification_id
    FROM public.workflow_notifications wn
    WHERE wn.tenant_id = public.current_somnisense_tenant_id()
      AND wn.created_by_subject = public.current_somnisense_actor_subject()
      AND wn.idempotency_key = p_idempotency_key
    LIMIT 1;
$$;


--
-- Name: internal_notification_owned_by_actor(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_notification_owned_by_actor(p_notification_id uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.workflow_notifications wn
        WHERE wn.notification_id = p_notification_id
          AND wn.tenant_id = public.current_somnisense_tenant_id()
          AND wn.created_by_subject = public.current_somnisense_actor_subject()
    );
$$;


--
-- Name: internal_patient_in_active_tenant(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_patient_in_active_tenant(p_patient_id uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT COALESCE(
        p_patient_id IS NOT NULL
        AND public.current_somnisense_tenant_id() IS NOT NULL
        AND EXISTS (
            SELECT 1
            FROM public.tenant_patient_links tpl
            WHERE tpl.patient_id = p_patient_id
              AND tpl.tenant_id = public.current_somnisense_tenant_id()
        ),
        false
    );
$$;


--
-- Name: internal_record_outbox_delivery_attempt(uuid, uuid, uuid, text, text, text, text, text); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_record_outbox_delivery_attempt(p_attempt_id uuid, p_outbox_id uuid, p_lease_token uuid, p_delivery_status text, p_provider text, p_provider_ref text, p_error_code text, p_idempotency_key text) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_tenant_id UUID;
    v_notification_id UUID;
    v_channel TEXT;
BEGIN
    IF NOT public.has_somnisense_role('ROLE_notification_worker') THEN
        RAISE EXCEPTION 'Unauthorized notification worker context'
            USING ERRCODE = '42501';
    END IF;

    SELECT o.tenant_id, o.notification_id, o.channel
      INTO v_tenant_id, v_notification_id, v_channel
      FROM public.notification_outbox o
     WHERE o.outbox_id = p_outbox_id
       AND o.lease_token = p_lease_token
       AND o.status = 'CLAIMED'
       AND o.lease_expires_at > now();

    IF NOT FOUND THEN
        RETURN false;
    END IF;

    INSERT INTO public.notification_delivery_attempts (
        attempt_id, notification_id, tenant_id, channel, delivery_status,
        provider, provider_message_ref, error_code, idempotency_key, attempted_at
    ) VALUES (
        p_attempt_id,
        v_notification_id,
        v_tenant_id,
        v_channel,
        p_delivery_status,
        left(p_provider, 64),
        left(p_provider_ref, 255),
        left(p_error_code, 80),
        NULLIF(left(btrim(COALESCE(p_idempotency_key, '')), 160), ''),
        now()
    )
    ON CONFLICT (tenant_id, channel, idempotency_key) WHERE idempotency_key IS NOT NULL
    DO NOTHING;

    RETURN true;
END;
$$;


--
-- Name: internal_resolve_released_patient_recipient(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_resolve_released_patient_recipient(p_patient_id uuid) RETURNS TABLE(user_id uuid, oidc_subject text)
    LANGUAGE sql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: internal_resolve_released_patient_recipient(uuid, uuid, uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_resolve_released_patient_recipient(p_patient_id uuid, p_session_id uuid, p_report_id uuid) RETURNS TABLE(user_id uuid, oidc_subject text)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT u.user_id, u.oidc_subject
    FROM public.patient_user_links pul
    JOIN public.users u ON u.user_id = pul.user_id
    JOIN public.tenants t ON t.tenant_id = public.current_somnisense_tenant_id()
    JOIN public.tenant_memberships tm
      ON tm.tenant_id = t.tenant_id
     AND tm.user_id = u.user_id
    JOIN public.recording_sessions rs
      ON rs.session_id = p_session_id
     AND rs.patient_id = p_patient_id
     AND rs.tenant_id = t.tenant_id
    JOIN public.session_reviewer_assignments sra
      ON sra.session_id = rs.session_id
    JOIN public.clinical_reports cr
      ON cr.report_id = p_report_id
     AND cr.session_id = rs.session_id
     AND cr.patient_id = p_patient_id
     AND cr.tenant_id = t.tenant_id
    WHERE public.has_somnisense_role('ROLE_clinician_reviewer')
      AND pul.patient_id = p_patient_id
      AND pul.link_status = 'ACTIVE'
      AND public.internal_patient_in_active_tenant(pul.patient_id)
      AND t.tenant_status = 'ACTIVE'
      AND tm.tenant_role = 'patient'
      AND tm.membership_status = 'ACTIVE'
      AND u.account_status = 'ACTIVE'
      AND sra.reviewer_subject = public.current_somnisense_actor_subject()
      AND cr.report_status = 'RELEASED'
      AND cr.released_at IS NOT NULL
    ORDER BY pul.created_at DESC, pul.link_id DESC
    LIMIT 1;
$$;


--
-- Name: internal_session_in_active_tenant(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_session_in_active_tenant(p_session_id uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
    SELECT COALESCE(
        p_session_id IS NOT NULL
        AND public.current_somnisense_tenant_id() IS NOT NULL
        AND EXISTS (
            SELECT 1
            FROM public.session_tenant_map stm
            WHERE stm.session_id = p_session_id
              AND stm.tenant_id = public.current_somnisense_tenant_id()
        ),
        false
    );
$$;


--
-- Name: internal_session_owned_by_actor(uuid); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_session_owned_by_actor(p_session_id uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: internal_sync_oidc_email_verification(text, text, text, boolean); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.internal_sync_oidc_email_verification(p_issuer text, p_subject text, p_email text, p_email_verified boolean) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
DECLARE
    v_clean_issuer TEXT := NULLIF(pg_catalog.btrim(COALESCE(p_issuer, '')), '');
    v_clean_subject TEXT := NULLIF(pg_catalog.btrim(COALESCE(p_subject, '')), '');
    v_clean_email TEXT := NULLIF(pg_catalog.btrim(COALESCE(p_email, '')), '');
    v_verified BOOLEAN := COALESCE(p_email_verified, false);
    v_existing_email TEXT;
    v_existing_verified BOOLEAN;
    v_existing_prov TEXT;
    v_new_email TEXT;
    v_email_materially_changed BOOLEAN;
    v_new_verified BOOLEAN;
    v_new_prov TEXT;
BEGIN
    IF NOT public.has_somnisense_role('ROLE_auth_resolver')
       OR v_clean_issuer IS NULL
       OR v_clean_subject IS NULL
       OR v_clean_issuer <> public.current_somnisense_auth_issuer()
       OR v_clean_subject <> public.current_somnisense_auth_subject() THEN
        RAISE EXCEPTION 'Unauthorized OIDC email sync context'
            USING ERRCODE = '42501';
    END IF;

    SELECT u.email, u.email_verified, u.idp_provisioning_status
      INTO v_existing_email, v_existing_verified, v_existing_prov
      FROM public.users u
     WHERE u.oidc_issuer = v_clean_issuer
       AND u.oidc_subject = v_clean_subject
     FOR UPDATE;

    IF NOT FOUND THEN
        RETURN false;
    END IF;

    v_new_email := COALESCE(v_clean_email, v_existing_email);
    v_email_materially_changed := (
        v_clean_email IS NOT NULL
        AND (v_existing_email IS NULL OR pg_catalog.lower(v_clean_email) <> pg_catalog.lower(v_existing_email))
    );

    IF v_email_materially_changed THEN
        v_new_verified := v_verified;
    ELSE
        v_new_verified := v_existing_verified OR v_verified;
    END IF;

    v_new_prov := CASE
        WHEN v_new_verified AND v_existing_prov IN ('INVITED', 'PENDING_VERIFICATION') THEN 'LINKED'
        ELSE v_existing_prov
    END;

    IF v_new_email IS NOT DISTINCT FROM v_existing_email
       AND v_new_verified = v_existing_verified
       AND v_new_prov = v_existing_prov THEN
        RETURN false;
    END IF;

    UPDATE public.users
       SET email = v_new_email,
           email_verified = v_new_verified,
           email_verified_at = CASE
               WHEN v_new_verified AND (NOT v_existing_verified OR v_email_materially_changed) THEN now()
               WHEN v_new_verified THEN email_verified_at
               ELSE NULL
           END,
           idp_provisioning_status = v_new_prov,
           updated_at = now()
     WHERE oidc_issuer = v_clean_issuer
       AND oidc_subject = v_clean_subject;

    RETURN true;
END;
$$;


--
-- Name: reject_asset_mapping_decision_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_asset_mapping_decision_mutation() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    RAISE EXCEPTION 'asset_mapping_decisions rows are append-only and immutable.'
        USING ERRCODE = '55000';
END;
$$;


--
-- Name: reject_audit_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_audit_mutation() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is strictly append-only';
END;
$$;


--
-- Name: reject_clinical_review_event_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_clinical_review_event_mutation() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    RAISE EXCEPTION 'clinical_review_events rows are append-only and immutable.'
        USING ERRCODE = '55000';
END;
$$;


--
-- Name: reject_finalized_p2_asset_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_finalized_p2_asset_mutation() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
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


--
-- Name: reject_finalized_stream_asset_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_finalized_stream_asset_mutation() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    v_finalized_at TIMESTAMPTZ;
BEGIN
    IF TG_OP IN ('INSERT', 'UPDATE') THEN
        SELECT finalized_at INTO v_finalized_at
        FROM recording_sessions
        WHERE session_id = NEW.session_id
        FOR KEY SHARE;
        IF v_finalized_at IS NOT NULL THEN
            RAISE EXCEPTION 'Cannot insert or update stream_assets for finalized session %', NEW.session_id
                USING ERRCODE = '23514';
        END IF;
    END IF;

    IF TG_OP IN ('UPDATE', 'DELETE') THEN
        SELECT finalized_at INTO v_finalized_at
        FROM recording_sessions
        WHERE session_id = OLD.session_id
        FOR KEY SHARE;
        IF v_finalized_at IS NOT NULL THEN
            RAISE EXCEPTION 'Cannot update or delete stream_assets for finalized session %', OLD.session_id
                USING ERRCODE = '23514';
        END IF;
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: reject_notification_delivery_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_notification_delivery_mutation() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    RAISE EXCEPTION 'notification_delivery_attempts rows are append-only and cannot be modified or deleted.'
        USING ERRCODE = '42501';
END;
$$;


--
-- Name: reject_patient_consent_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_patient_consent_mutation() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    RAISE EXCEPTION 'patient_consent_events is strictly append-only'
        USING ERRCODE = '42501';
END;
$$;


--
-- Name: reject_prediction_run_asset_input_mutation(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.reject_prediction_run_asset_input_mutation() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    RAISE EXCEPTION 'prediction_run_asset_inputs rows are append-only and immutable.'
        USING ERRCODE = '55000';
END;
$$;


--
-- Name: sync_patient_tenant_link_after_insert(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.sync_patient_tenant_link_after_insert() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    IF NEW.tenant_id IS NOT NULL THEN
        INSERT INTO public.tenant_patient_links (tenant_id, patient_id)
        VALUES (NEW.tenant_id, NEW.patient_id)
        ON CONFLICT (patient_id) DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;


--
-- Name: sync_recording_session_tenant_map_after_insert(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.sync_recording_session_tenant_map_after_insert() RETURNS trigger
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'public'
    AS $$
BEGIN
    IF NEW.tenant_id IS NOT NULL THEN
        INSERT INTO public.session_tenant_map (session_id, tenant_id)
        VALUES (NEW.session_id, NEW.tenant_id)
        ON CONFLICT (session_id) DO NOTHING;
    END IF;
    RETURN NEW;
END;
$$;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: asset_mapping_decisions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.asset_mapping_decisions (
    decision_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    session_id uuid NOT NULL,
    asset_version_id uuid NOT NULL,
    prior_stream_kind text,
    assigned_stream_kind text NOT NULL,
    timestamp_column text,
    measurement_column text,
    timezone_override text,
    decision_source text NOT NULL,
    rationale text,
    decided_by_subject text NOT NULL,
    decided_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT asset_mapping_decisions_assigned_stream_kind_check CHECK ((assigned_stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text]))),
    CONSTRAINT asset_mapping_decisions_decided_by_subject_check CHECK (((char_length(decided_by_subject) >= 1) AND (char_length(decided_by_subject) <= 255))),
    CONSTRAINT asset_mapping_decisions_decision_source_check CHECK ((decision_source = ANY (ARRAY['AUTO_DETECTED'::text, 'USER_CONFIRMED'::text, 'USER_CORRECTED'::text]))),
    CONSTRAINT asset_mapping_decisions_measurement_column_check CHECK (((measurement_column IS NULL) OR (char_length(measurement_column) <= 128))),
    CONSTRAINT asset_mapping_decisions_rationale_check CHECK (((rationale IS NULL) OR (char_length(rationale) <= 500))),
    CONSTRAINT asset_mapping_decisions_timestamp_column_check CHECK (((timestamp_column IS NULL) OR (char_length(timestamp_column) <= 128))),
    CONSTRAINT asset_mapping_decisions_timezone_override_check CHECK (((timezone_override IS NULL) OR (char_length(timezone_override) <= 64)))
);

ALTER TABLE ONLY public.asset_mapping_decisions FORCE ROW LEVEL SECURITY;


--
-- Name: audit_logs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.audit_logs (
    audit_id bigint NOT NULL,
    actor_subject text NOT NULL,
    actor_role text NOT NULL,
    action_type text NOT NULL,
    target_resource text NOT NULL,
    request_id uuid NOT NULL,
    outcome text NOT NULL,
    occurred_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT audit_logs_outcome_check CHECK ((outcome = ANY (ARRAY['ALLOW'::text, 'DENY'::text, 'ERROR'::text])))
);

ALTER TABLE ONLY public.audit_logs FORCE ROW LEVEL SECURITY;


--
-- Name: audit_logs_audit_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.audit_logs_audit_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: audit_logs_audit_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.audit_logs_audit_id_seq OWNED BY public.audit_logs.audit_id;


--
-- Name: clinical_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.clinical_reports (
    report_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    session_id uuid NOT NULL,
    patient_id uuid NOT NULL,
    prediction_run_id uuid,
    version_number integer NOT NULL,
    supersedes_report_id uuid,
    report_status text DEFAULT 'DRAFT'::text NOT NULL,
    is_current_version boolean DEFAULT true NOT NULL,
    version_lock integer DEFAULT 0 NOT NULL,
    model_tag text,
    model_bundle_sha256 character(64),
    input_snapshot_sha256 character(64),
    asset_snapshot_json jsonb DEFAULT '[]'::jsonb NOT NULL,
    ai_output_snapshot_json jsonb,
    report_title text NOT NULL,
    clinical_indication text,
    study_findings_notes text,
    clinician_conclusion text,
    recommendations text,
    patient_facing_summary text,
    ai_review_disposition text,
    created_by_subject text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text,
    approved_by_subject text,
    approved_at timestamp with time zone,
    approval_attestation text,
    rejected_by_subject text,
    rejected_at timestamp with time zone,
    rejection_reason text,
    released_by_subject text,
    released_at timestamp with time zone,
    report_sha256 character(64),
    pdf_storage_uri text,
    pdf_sha256 character(64),
    pdf_byte_size bigint,
    patient_pdf_storage_uri text,
    patient_pdf_sha256 character(64),
    patient_pdf_byte_size bigint,
    CONSTRAINT chk_cr_approved_fields CHECK (((report_status <> ALL (ARRAY['APPROVED'::text, 'RELEASED'::text])) OR ((approved_by_subject IS NOT NULL) AND (approved_at IS NOT NULL) AND (report_sha256 IS NOT NULL) AND (clinician_conclusion IS NOT NULL)))),
    CONSTRAINT chk_cr_patient_pdf_bytes CHECK (((patient_pdf_byte_size IS NULL) OR (patient_pdf_byte_size > 0))),
    CONSTRAINT chk_cr_patient_pdf_sha256 CHECK (((patient_pdf_sha256 IS NULL) OR (patient_pdf_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT chk_cr_patient_pdf_uri_len CHECK (((patient_pdf_storage_uri IS NULL) OR (char_length(patient_pdf_storage_uri) <= 512))),
    CONSTRAINT chk_cr_rejected_fields CHECK (((report_status <> 'REJECTED'::text) OR ((rejected_by_subject IS NOT NULL) AND (rejected_at IS NOT NULL) AND (rejection_reason IS NOT NULL)))),
    CONSTRAINT chk_cr_released_fields CHECK (((report_status <> 'RELEASED'::text) OR ((released_by_subject IS NOT NULL) AND (released_at IS NOT NULL) AND (approved_at IS NOT NULL)))),
    CONSTRAINT clinical_reports_ai_review_disposition_check CHECK (((ai_review_disposition IS NULL) OR (ai_review_disposition = ANY (ARRAY['NO_AI_RUN_AVAILABLE'::text, 'REVIEWED_AGREED'::text, 'REVIEWED_MODIFIED'::text, 'REVIEWED_OVERRIDDEN'::text, 'REVIEWED_INSUFFICIENT_QUALITY'::text])))),
    CONSTRAINT clinical_reports_approval_attestation_check CHECK (((approval_attestation IS NULL) OR (char_length(approval_attestation) <= 1000))),
    CONSTRAINT clinical_reports_approved_by_subject_check CHECK (((approved_by_subject IS NULL) OR (char_length(approved_by_subject) <= 255))),
    CONSTRAINT clinical_reports_clinical_indication_check CHECK (((clinical_indication IS NULL) OR (char_length(clinical_indication) <= 2000))),
    CONSTRAINT clinical_reports_clinician_conclusion_check CHECK (((clinician_conclusion IS NULL) OR (char_length(clinician_conclusion) <= 4000))),
    CONSTRAINT clinical_reports_created_by_subject_check CHECK (((char_length(created_by_subject) >= 1) AND (char_length(created_by_subject) <= 255))),
    CONSTRAINT clinical_reports_input_snapshot_sha256_check CHECK (((input_snapshot_sha256 IS NULL) OR (input_snapshot_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT clinical_reports_model_bundle_sha256_check CHECK (((model_bundle_sha256 IS NULL) OR (model_bundle_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT clinical_reports_model_tag_check CHECK (((model_tag IS NULL) OR (char_length(model_tag) <= 128))),
    CONSTRAINT clinical_reports_patient_facing_summary_check CHECK (((patient_facing_summary IS NULL) OR (char_length(patient_facing_summary) <= 4000))),
    CONSTRAINT clinical_reports_pdf_byte_size_check CHECK (((pdf_byte_size IS NULL) OR (pdf_byte_size > 0))),
    CONSTRAINT clinical_reports_pdf_sha256_check CHECK (((pdf_sha256 IS NULL) OR (pdf_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT clinical_reports_pdf_storage_uri_check CHECK (((pdf_storage_uri IS NULL) OR (char_length(pdf_storage_uri) <= 512))),
    CONSTRAINT clinical_reports_recommendations_check CHECK (((recommendations IS NULL) OR (char_length(recommendations) <= 4000))),
    CONSTRAINT clinical_reports_rejected_by_subject_check CHECK (((rejected_by_subject IS NULL) OR (char_length(rejected_by_subject) <= 255))),
    CONSTRAINT clinical_reports_rejection_reason_check CHECK (((rejection_reason IS NULL) OR (char_length(rejection_reason) <= 2000))),
    CONSTRAINT clinical_reports_released_by_subject_check CHECK (((released_by_subject IS NULL) OR (char_length(released_by_subject) <= 255))),
    CONSTRAINT clinical_reports_report_sha256_check CHECK (((report_sha256 IS NULL) OR (report_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT clinical_reports_report_status_check CHECK ((report_status = ANY (ARRAY['DRAFT'::text, 'UNDER_REVIEW'::text, 'APPROVED'::text, 'REJECTED'::text, 'RELEASED'::text]))),
    CONSTRAINT clinical_reports_report_title_check CHECK (((char_length(report_title) >= 1) AND (char_length(report_title) <= 200))),
    CONSTRAINT clinical_reports_study_findings_notes_check CHECK (((study_findings_notes IS NULL) OR (char_length(study_findings_notes) <= 8000))),
    CONSTRAINT clinical_reports_updated_by_subject_check CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255))),
    CONSTRAINT clinical_reports_version_lock_check CHECK ((version_lock >= 0)),
    CONSTRAINT clinical_reports_version_number_check CHECK ((version_number >= 1))
);

ALTER TABLE ONLY public.clinical_reports FORCE ROW LEVEL SECURITY;


--
-- Name: clinical_review_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.clinical_review_events (
    event_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    session_id uuid NOT NULL,
    report_id uuid,
    event_type text NOT NULL,
    from_status text,
    to_status text,
    clinical_note text,
    actor_subject text NOT NULL,
    actor_role text NOT NULL,
    request_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT clinical_review_events_actor_role_check CHECK (((char_length(actor_role) >= 1) AND (char_length(actor_role) <= 64))),
    CONSTRAINT clinical_review_events_actor_subject_check CHECK (((char_length(actor_subject) >= 1) AND (char_length(actor_subject) <= 255))),
    CONSTRAINT clinical_review_events_clinical_note_check CHECK (((clinical_note IS NULL) OR (char_length(clinical_note) <= 4000))),
    CONSTRAINT clinical_review_events_event_type_check CHECK ((event_type = ANY (ARRAY['SUBMITTED_FOR_REVIEW'::text, 'REVIEW_STARTED'::text, 'CLINICAL_NOTE'::text, 'RETURNED_FOR_CORRECTION'::text, 'RESUBMITTED'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text, 'REPORT_VERSION_CREATED'::text, 'REPORT_RELEASED'::text, 'REVISION_REQUESTED'::text]))),
    CONSTRAINT clinical_review_events_from_status_check CHECK (((from_status IS NULL) OR (char_length(from_status) <= 64))),
    CONSTRAINT clinical_review_events_to_status_check CHECK (((to_status IS NULL) OR (char_length(to_status) <= 64)))
);

ALTER TABLE ONLY public.clinical_review_events FORCE ROW LEVEL SECURITY;


--
-- Name: inference_resource_leases; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inference_resource_leases (
    resource_key text NOT NULL,
    owner_id text,
    lease_token uuid,
    fencing_generation bigint DEFAULT 0 NOT NULL,
    acquired_at timestamp with time zone,
    heartbeat_at timestamp with time zone,
    expires_at timestamp with time zone,
    CONSTRAINT chk_inference_resource_lease_state CHECK ((((owner_id IS NULL) AND (lease_token IS NULL) AND (acquired_at IS NULL) AND (heartbeat_at IS NULL) AND (expires_at IS NULL)) OR ((owner_id IS NOT NULL) AND (length(btrim(owner_id)) > 0) AND (lease_token IS NOT NULL) AND (acquired_at IS NOT NULL) AND (heartbeat_at IS NOT NULL) AND (expires_at IS NOT NULL) AND (expires_at >= acquired_at) AND (heartbeat_at >= acquired_at)))),
    CONSTRAINT inference_resource_leases_fencing_generation_check CHECK ((fencing_generation >= 0)),
    CONSTRAINT inference_resource_leases_resource_key_check CHECK ((resource_key = 'primary_cuda_gpu'::text))
);

ALTER TABLE ONLY public.inference_resource_leases FORCE ROW LEVEL SECURITY;


--
-- Name: model_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.model_versions (
    model_version_id uuid DEFAULT gen_random_uuid() NOT NULL,
    model_tag text NOT NULL,
    architecture text NOT NULL,
    calibration_kind text NOT NULL,
    bundle_sha256 character(64) NOT NULL,
    calibrator_sha256 character(64),
    manifest_uri text NOT NULL,
    active_for_research boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_model_versions_logical_manifest_key_only CHECK (((manifest_uri !~ '^(/|[A-Za-z]:|\\\\|file:|https?:|s3:)'::text) AND (manifest_uri !~ '\.\.'::text))),
    CONSTRAINT model_versions_bundle_sha256_check CHECK ((bundle_sha256 ~ '^[a-f0-9]{64}$'::text)),
    CONSTRAINT model_versions_calibration_kind_check CHECK ((calibration_kind = ANY (ARRAY['none'::text, 'temperature_only'::text, 'platt'::text, 'isotonic'::text, 'cubic_logit'::text]))),
    CONSTRAINT model_versions_calibrator_sha256_check CHECK (((calibrator_sha256 IS NULL) OR (calibrator_sha256 ~ '^[a-f0-9]{64}$'::text)))
);

ALTER TABLE ONLY public.model_versions FORCE ROW LEVEL SECURITY;


--
-- Name: notification_delivery_attempts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notification_delivery_attempts (
    attempt_id uuid NOT NULL,
    notification_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    channel text NOT NULL,
    delivery_status text NOT NULL,
    provider text,
    provider_message_ref text,
    error_code text,
    idempotency_key text,
    attempted_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT notification_delivery_attempts_channel_check CHECK ((channel = ANY (ARRAY['IN_APP'::text, 'EMAIL'::text]))),
    CONSTRAINT notification_delivery_attempts_delivery_status_check CHECK ((delivery_status = ANY (ARRAY['QUEUED'::text, 'SENT'::text, 'SKIPPED_UNCONFIGURED'::text, 'FAILED'::text, 'BOUNCED'::text]))),
    CONSTRAINT notification_delivery_attempts_error_code_check CHECK (((error_code IS NULL) OR (char_length(error_code) <= 80))),
    CONSTRAINT notification_delivery_attempts_idempotency_key_check CHECK (((idempotency_key IS NULL) OR ((btrim(idempotency_key) <> ''::text) AND (char_length(idempotency_key) <= 160)))),
    CONSTRAINT notification_delivery_attempts_provider_check CHECK (((provider IS NULL) OR (char_length(provider) <= 64))),
    CONSTRAINT notification_delivery_attempts_provider_message_ref_check CHECK (((provider_message_ref IS NULL) OR (char_length(provider_message_ref) <= 255)))
);

ALTER TABLE ONLY public.notification_delivery_attempts FORCE ROW LEVEL SECURITY;


--
-- Name: notification_outbox; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notification_outbox (
    outbox_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    notification_id uuid NOT NULL,
    channel text NOT NULL,
    template_code text NOT NULL,
    recipient_user_id uuid,
    recipient_address text,
    idempotency_key text,
    status text NOT NULL,
    attempt_count integer DEFAULT 0 NOT NULL,
    max_attempts integer DEFAULT 5 NOT NULL,
    next_attempt_at timestamp with time zone DEFAULT now() NOT NULL,
    lease_token uuid,
    lease_expires_at timestamp with time zone,
    last_error_code text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    completed_at timestamp with time zone,
    CONSTRAINT notification_outbox_attempt_count_check CHECK ((attempt_count >= 0)),
    CONSTRAINT notification_outbox_channel_check CHECK ((channel = 'EMAIL'::text)),
    CONSTRAINT notification_outbox_idempotency_key_check CHECK (((idempotency_key IS NULL) OR ((btrim(idempotency_key) <> ''::text) AND (char_length(idempotency_key) <= 160)))),
    CONSTRAINT notification_outbox_last_error_code_check CHECK (((last_error_code IS NULL) OR (char_length(last_error_code) <= 80))),
    CONSTRAINT notification_outbox_max_attempts_check CHECK (((max_attempts >= 1) AND (max_attempts <= 20))),
    CONSTRAINT notification_outbox_recipient_address_check CHECK (((recipient_address IS NULL) OR ((btrim(recipient_address) <> ''::text) AND (char_length(recipient_address) <= 320)))),
    CONSTRAINT notification_outbox_status_check CHECK ((status = ANY (ARRAY['PENDING'::text, 'CLAIMED'::text, 'SENT'::text, 'SKIPPED_UNCONFIGURED'::text, 'RETRY_WAIT'::text, 'DEAD_LETTER'::text]))),
    CONSTRAINT notification_outbox_template_code_check CHECK ((template_code = 'GENERIC_WORKFLOW_UPDATE'::text))
);

ALTER TABLE ONLY public.notification_outbox FORCE ROW LEVEL SECURITY;


--
-- Name: oauth2_authorized_client; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.oauth2_authorized_client (
    client_registration_id character varying(100) NOT NULL,
    principal_name character varying(512) NOT NULL,
    access_token_type character varying(100) NOT NULL,
    access_token_value bytea NOT NULL,
    access_token_issued_at timestamp with time zone NOT NULL,
    access_token_expires_at timestamp with time zone NOT NULL,
    access_token_scopes character varying(1000) DEFAULT NULL::character varying,
    refresh_token_value bytea,
    refresh_token_issued_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.oauth2_authorized_client FORCE ROW LEVEL SECURITY;


--
-- Name: oidc_provider_sessions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.oidc_provider_sessions (
    client_session_id character varying(255) NOT NULL,
    oidc_issuer character varying(512) NOT NULL,
    oidc_subject character varying(255) NOT NULL,
    oidc_session_id character varying(255),
    oidc_audiences_json text NOT NULL,
    principal_name character varying(512) NOT NULL,
    authorities_json text NOT NULL,
    id_token_value text NOT NULL,
    id_token_issued_at timestamp with time zone NOT NULL,
    id_token_expires_at timestamp with time zone,
    id_token_claims_json text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone
);

ALTER TABLE ONLY public.oidc_provider_sessions FORCE ROW LEVEL SECURITY;


--
-- Name: patient_allergies; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_allergies (
    allergy_id uuid NOT NULL,
    patient_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    substance text NOT NULL,
    reaction text,
    severity text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    verification_status text DEFAULT 'UNKNOWN'::text NOT NULL,
    source text,
    notes text,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    recorded_by_subject text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text NOT NULL,
    CONSTRAINT patient_allergies_notes_check CHECK (((notes IS NULL) OR (char_length(notes) <= 1000))),
    CONSTRAINT patient_allergies_reaction_check CHECK (((reaction IS NULL) OR (char_length(reaction) <= 300))),
    CONSTRAINT patient_allergies_severity_check CHECK ((severity = ANY (ARRAY['MILD'::text, 'MODERATE'::text, 'SEVERE'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_allergies_source_check CHECK (((source IS NULL) OR (char_length(source) <= 120))),
    CONSTRAINT patient_allergies_substance_check CHECK (((btrim(substance) <> ''::text) AND (char_length(substance) <= 200))),
    CONSTRAINT patient_allergies_verification_status_check CHECK ((verification_status = ANY (ARRAY['CONFIRMED'::text, 'SUSPECTED'::text, 'NEGATED'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))
);

ALTER TABLE ONLY public.patient_allergies FORCE ROW LEVEL SECURITY;


--
-- Name: patient_care_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_care_assignments (
    assignment_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    patient_id uuid NOT NULL,
    clinician_user_id uuid NOT NULL,
    assignment_role text NOT NULL,
    assignment_status text DEFAULT 'ACTIVE'::text NOT NULL,
    assigned_at timestamp with time zone DEFAULT now() NOT NULL,
    assigned_by_subject text NOT NULL,
    ended_at timestamp with time zone,
    ended_by_subject text,
    reason text,
    end_reason text,
    CONSTRAINT chk_patient_care_end_reason_len CHECK (((end_reason IS NULL) OR (char_length(end_reason) <= 500))),
    CONSTRAINT chk_patient_care_ended_at CHECK ((((assignment_status = 'ACTIVE'::text) AND (ended_at IS NULL)) OR ((assignment_status = 'ENDED'::text) AND (ended_at IS NOT NULL)))),
    CONSTRAINT patient_care_assignments_assignment_role_check CHECK ((assignment_role = ANY (ARRAY['PRIMARY_DOCTOR'::text, 'ASSIGNED_CLINICIAN'::text, 'REVIEWER'::text, 'CARE_TEAM'::text]))),
    CONSTRAINT patient_care_assignments_assignment_status_check CHECK ((assignment_status = ANY (ARRAY['ACTIVE'::text, 'ENDED'::text]))),
    CONSTRAINT patient_care_assignments_reason_check CHECK (((reason IS NULL) OR (char_length(reason) <= 500)))
);

ALTER TABLE ONLY public.patient_care_assignments FORCE ROW LEVEL SECURITY;


--
-- Name: patient_clinical_context; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_clinical_context (
    patient_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    existing_conditions text,
    previous_diagnoses text,
    previous_surgeries text,
    cardiovascular_history text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    respiratory_history text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    diabetes_history text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    family_history text,
    smoking_history text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    alcohol_use_history text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    reason_for_study text,
    main_sleep_complaints text,
    snoring_history text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    breathing_interruptions text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    daytime_sleepiness text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    previous_osa_diagnosis text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    previous_sleep_studies text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    typical_sleep_duration_minutes integer,
    usual_sleep_schedule text,
    cpap_bipap_use text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    sleep_medication_notes text,
    referring_clinician_notes text,
    clinician_notes text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by_subject text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text NOT NULL,
    CONSTRAINT patient_clinical_context_alcohol_use_history_check CHECK ((alcohol_use_history = ANY (ARRAY['NONE'::text, 'OCCASIONAL'::text, 'REGULAR'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_breathing_interruptions_check CHECK ((breathing_interruptions = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_cardiovascular_history_check CHECK ((cardiovascular_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_clinician_notes_check CHECK (((clinician_notes IS NULL) OR (char_length(clinician_notes) <= 4000))),
    CONSTRAINT patient_clinical_context_cpap_bipap_use_check CHECK ((cpap_bipap_use = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_daytime_sleepiness_check CHECK ((daytime_sleepiness = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_diabetes_history_check CHECK ((diabetes_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_existing_conditions_check CHECK (((existing_conditions IS NULL) OR (char_length(existing_conditions) <= 2000))),
    CONSTRAINT patient_clinical_context_family_history_check CHECK (((family_history IS NULL) OR (char_length(family_history) <= 2000))),
    CONSTRAINT patient_clinical_context_main_sleep_complaints_check CHECK (((main_sleep_complaints IS NULL) OR (char_length(main_sleep_complaints) <= 2000))),
    CONSTRAINT patient_clinical_context_previous_diagnoses_check CHECK (((previous_diagnoses IS NULL) OR (char_length(previous_diagnoses) <= 2000))),
    CONSTRAINT patient_clinical_context_previous_osa_diagnosis_check CHECK ((previous_osa_diagnosis = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_previous_sleep_studies_check CHECK ((previous_sleep_studies = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_previous_surgeries_check CHECK (((previous_surgeries IS NULL) OR (char_length(previous_surgeries) <= 2000))),
    CONSTRAINT patient_clinical_context_reason_for_study_check CHECK (((reason_for_study IS NULL) OR (char_length(reason_for_study) <= 1000))),
    CONSTRAINT patient_clinical_context_referring_clinician_notes_check CHECK (((referring_clinician_notes IS NULL) OR (char_length(referring_clinician_notes) <= 2000))),
    CONSTRAINT patient_clinical_context_respiratory_history_check CHECK ((respiratory_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_sleep_medication_notes_check CHECK (((sleep_medication_notes IS NULL) OR (char_length(sleep_medication_notes) <= 1000))),
    CONSTRAINT patient_clinical_context_smoking_history_check CHECK ((smoking_history = ANY (ARRAY['NEVER'::text, 'FORMER'::text, 'CURRENT'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_snoring_history_check CHECK ((snoring_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))),
    CONSTRAINT patient_clinical_context_typical_sleep_duration_minutes_check CHECK (((typical_sleep_duration_minutes IS NULL) OR ((typical_sleep_duration_minutes >= 0) AND (typical_sleep_duration_minutes <= 1440)))),
    CONSTRAINT patient_clinical_context_usual_sleep_schedule_check CHECK (((usual_sleep_schedule IS NULL) OR (char_length(usual_sleep_schedule) <= 300)))
);

ALTER TABLE ONLY public.patient_clinical_context FORCE ROW LEVEL SECURITY;


--
-- Name: patient_consent_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_consent_events (
    consent_event_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    patient_id uuid NOT NULL,
    user_id uuid NOT NULL,
    consent_scope text NOT NULL,
    event_type text NOT NULL,
    policy_version text NOT NULL,
    actor_subject text NOT NULL,
    request_id uuid,
    occurred_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT patient_consent_events_actor_subject_check CHECK ((length(btrim(actor_subject)) > 0)),
    CONSTRAINT patient_consent_events_consent_scope_check CHECK ((consent_scope = 'PORTAL_SUMMARY_READ'::text)),
    CONSTRAINT patient_consent_events_event_type_check CHECK ((event_type = ANY (ARRAY['GRANTED'::text, 'WITHDRAWN'::text]))),
    CONSTRAINT patient_consent_events_policy_version_check CHECK ((length(btrim(policy_version)) > 0))
);

ALTER TABLE ONLY public.patient_consent_events FORCE ROW LEVEL SECURITY;


--
-- Name: patient_contacts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_contacts (
    patient_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    primary_phone text,
    secondary_phone text,
    email text,
    address_line text,
    city text,
    state_region text,
    postal_code text,
    country text,
    emergency_contact_name text,
    emergency_contact_relationship text,
    emergency_contact_phone text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by_subject text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text NOT NULL,
    CONSTRAINT patient_contacts_address_line_check CHECK (((address_line IS NULL) OR (char_length(address_line) <= 255))),
    CONSTRAINT patient_contacts_city_check CHECK (((city IS NULL) OR (char_length(city) <= 100))),
    CONSTRAINT patient_contacts_country_check CHECK (((country IS NULL) OR (char_length(country) <= 100))),
    CONSTRAINT patient_contacts_email_check CHECK (((email IS NULL) OR (char_length(email) <= 254))),
    CONSTRAINT patient_contacts_emergency_contact_name_check CHECK (((emergency_contact_name IS NULL) OR (char_length(emergency_contact_name) <= 160))),
    CONSTRAINT patient_contacts_emergency_contact_phone_check CHECK (((emergency_contact_phone IS NULL) OR (char_length(emergency_contact_phone) <= 40))),
    CONSTRAINT patient_contacts_emergency_contact_relationship_check CHECK (((emergency_contact_relationship IS NULL) OR (char_length(emergency_contact_relationship) <= 80))),
    CONSTRAINT patient_contacts_postal_code_check CHECK (((postal_code IS NULL) OR (char_length(postal_code) <= 32))),
    CONSTRAINT patient_contacts_primary_phone_check CHECK (((primary_phone IS NULL) OR (char_length(primary_phone) <= 40))),
    CONSTRAINT patient_contacts_secondary_phone_check CHECK (((secondary_phone IS NULL) OR (char_length(secondary_phone) <= 40))),
    CONSTRAINT patient_contacts_state_region_check CHECK (((state_region IS NULL) OR (char_length(state_region) <= 100)))
);

ALTER TABLE ONLY public.patient_contacts FORCE ROW LEVEL SECURITY;


--
-- Name: patient_medications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_medications (
    medication_id uuid NOT NULL,
    patient_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    medication_name text NOT NULL,
    dosage text,
    frequency text,
    status text DEFAULT 'UNKNOWN'::text NOT NULL,
    source text,
    notes text,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    recorded_by_subject text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text NOT NULL,
    CONSTRAINT patient_medications_dosage_check CHECK (((dosage IS NULL) OR (char_length(dosage) <= 100))),
    CONSTRAINT patient_medications_frequency_check CHECK (((frequency IS NULL) OR (char_length(frequency) <= 100))),
    CONSTRAINT patient_medications_medication_name_check CHECK (((btrim(medication_name) <> ''::text) AND (char_length(medication_name) <= 200))),
    CONSTRAINT patient_medications_notes_check CHECK (((notes IS NULL) OR (char_length(notes) <= 1000))),
    CONSTRAINT patient_medications_source_check CHECK (((source IS NULL) OR (char_length(source) <= 120))),
    CONSTRAINT patient_medications_status_check CHECK ((status = ANY (ARRAY['ACTIVE'::text, 'STOPPED'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))
);

ALTER TABLE ONLY public.patient_medications FORCE ROW LEVEL SECURITY;


--
-- Name: patient_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_profiles (
    patient_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    hospital_mrn text,
    first_name text NOT NULL,
    middle_name text,
    last_name text NOT NULL,
    date_of_birth date,
    sex text DEFAULT 'NOT_RECORDED'::text NOT NULL,
    gender text,
    blood_group text,
    preferred_language text,
    profile_photo_object_key text,
    record_status text DEFAULT 'ACTIVE'::text NOT NULL,
    merged_into_patient_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by_subject text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text NOT NULL,
    merge_reason text,
    CONSTRAINT chk_patient_profiles_merge_reason_len CHECK (((merge_reason IS NULL) OR (char_length(merge_reason) <= 500))),
    CONSTRAINT chk_patient_profiles_merged_is_archived CHECK (((merged_into_patient_id IS NULL) OR (record_status = 'ARCHIVED'::text))),
    CONSTRAINT chk_patient_profiles_no_self_merge CHECK (((merged_into_patient_id IS NULL) OR (merged_into_patient_id <> patient_id))),
    CONSTRAINT patient_profiles_blood_group_check CHECK (((blood_group IS NULL) OR (blood_group = ANY (ARRAY['A_POS'::text, 'A_NEG'::text, 'B_POS'::text, 'B_NEG'::text, 'AB_POS'::text, 'AB_NEG'::text, 'O_POS'::text, 'O_NEG'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))),
    CONSTRAINT patient_profiles_first_name_check CHECK (((btrim(first_name) <> ''::text) AND (char_length(first_name) <= 120))),
    CONSTRAINT patient_profiles_gender_check CHECK (((gender IS NULL) OR (char_length(gender) <= 64))),
    CONSTRAINT patient_profiles_last_name_check CHECK (((btrim(last_name) <> ''::text) AND (char_length(last_name) <= 120))),
    CONSTRAINT patient_profiles_middle_name_check CHECK (((middle_name IS NULL) OR (char_length(middle_name) <= 120))),
    CONSTRAINT patient_profiles_preferred_language_check CHECK (((preferred_language IS NULL) OR (char_length(preferred_language) <= 32))),
    CONSTRAINT patient_profiles_profile_photo_object_key_check CHECK (((profile_photo_object_key IS NULL) OR (char_length(profile_photo_object_key) <= 512))),
    CONSTRAINT patient_profiles_record_status_check CHECK ((record_status = ANY (ARRAY['ACTIVE'::text, 'INACTIVE'::text, 'ARCHIVED'::text]))),
    CONSTRAINT patient_profiles_sex_check CHECK ((sex = ANY (ARRAY['FEMALE'::text, 'MALE'::text, 'INTERSEX'::text, 'OTHER'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))
);

ALTER TABLE ONLY public.patient_profiles FORCE ROW LEVEL SECURITY;


--
-- Name: patient_user_links; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patient_user_links (
    link_id uuid DEFAULT gen_random_uuid() NOT NULL,
    patient_id uuid NOT NULL,
    user_id uuid NOT NULL,
    link_status text DEFAULT 'ACTIVE'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    verified_by_user_id uuid,
    verified_by_subject text,
    verification_method text,
    verified_at timestamp with time zone,
    verification_notes_summary text,
    CONSTRAINT chk_patient_user_links_verification_method CHECK (((verification_method IS NULL) OR (verification_method = ANY (ARRAY['IN_PERSON_ID_CHECK'::text, 'INSTITUTIONAL_RECORD_MATCH'::text, 'SIGNED_REQUEST_FORM'::text, 'APPROVED_ADMIN_VERIFICATION'::text, 'LEGACY_UNRECORDED'::text])))),
    CONSTRAINT chk_patient_user_links_verification_notes_len CHECK (((verification_notes_summary IS NULL) OR (char_length(verification_notes_summary) <= 500))),
    CONSTRAINT patient_user_links_link_status_check CHECK ((link_status = ANY (ARRAY['ACTIVE'::text, 'REVOKED'::text])))
);

ALTER TABLE ONLY public.patient_user_links FORCE ROW LEVEL SECURITY;


--
-- Name: patients; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.patients (
    patient_id uuid DEFAULT gen_random_uuid() NOT NULL,
    patient_pseudonym text NOT NULL,
    cohort_origin text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    tenant_id uuid,
    display_label text,
    external_mrn text,
    notes_summary text,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text,
    CONSTRAINT chk_patients_cohort_origin CHECK ((cohort_origin = ANY (ARRAY['APSAA_V2'::text, 'SCIENCEDB_19070'::text, 'MESA'::text, 'UCDDB'::text, 'OSASUD'::text, 'SYNTHETIC_SIM'::text]))),
    CONSTRAINT chk_patients_display_label_len CHECK (((display_label IS NULL) OR (char_length(display_label) <= 160))),
    CONSTRAINT chk_patients_external_mrn_len CHECK (((external_mrn IS NULL) OR (char_length(external_mrn) <= 64))),
    CONSTRAINT chk_patients_notes_summary_len CHECK (((notes_summary IS NULL) OR (char_length(notes_summary) <= 1000))),
    CONSTRAINT chk_patients_synthetic_pseudonym_binding CHECK (((cohort_origin = 'SYNTHETIC_SIM'::text) = (patient_pseudonym ~ '^ADV_SIM_[0-9]{4,}$'::text))),
    CONSTRAINT chk_patients_updated_by_subject_len CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255))),
    CONSTRAINT patients_patient_pseudonym_check CHECK ((patient_pseudonym ~ '^ADV_[A-Z]+_[0-9]{4,}$'::text))
);

ALTER TABLE ONLY public.patients FORCE ROW LEVEL SECURITY;


--
-- Name: platform_roles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.platform_roles (
    platform_role_id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    role_name text NOT NULL,
    granted_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT platform_roles_role_name_check CHECK ((role_name = 'system_admin'::text))
);

ALTER TABLE ONLY public.platform_roles FORCE ROW LEVEL SECURITY;


--
-- Name: predicted_event_intervals; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.predicted_event_intervals (
    interval_id uuid DEFAULT gen_random_uuid() NOT NULL,
    run_id uuid NOT NULL,
    onset_rel_s double precision NOT NULL,
    offset_rel_s double precision NOT NULL,
    peak_prob real NOT NULL,
    mean_prob real NOT NULL,
    used_audio_branch boolean NOT NULL,
    CONSTRAINT predicted_event_intervals_check CHECK ((offset_rel_s > onset_rel_s)),
    CONSTRAINT predicted_event_intervals_mean_prob_check CHECK (((mean_prob >= (0.0)::double precision) AND (mean_prob <= (1.0)::double precision))),
    CONSTRAINT predicted_event_intervals_onset_rel_s_check CHECK ((onset_rel_s >= (0.0)::double precision)),
    CONSTRAINT predicted_event_intervals_peak_prob_check CHECK (((peak_prob >= (0.0)::double precision) AND (peak_prob <= (1.0)::double precision)))
);

ALTER TABLE ONLY public.predicted_event_intervals FORCE ROW LEVEL SECURITY;


--
-- Name: prediction_run_asset_inputs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prediction_run_asset_inputs (
    input_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    session_id uuid NOT NULL,
    run_id uuid NOT NULL,
    stream_kind text NOT NULL,
    asset_source text NOT NULL,
    asset_version_id uuid,
    legacy_stream_asset_id uuid,
    version_number integer,
    storage_uri text NOT NULL,
    sha256_hex character(64) NOT NULL,
    byte_size bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    timestamp_column text,
    measurement_column text,
    timezone_override text,
    CONSTRAINT chk_prai_measurement_col_len CHECK (((measurement_column IS NULL) OR ((btrim(measurement_column) <> ''::text) AND (char_length(measurement_column) <= 255)))),
    CONSTRAINT chk_prai_source_binding CHECK ((((asset_source = 'STUDY_ASSET_VERSIONS'::text) AND (asset_version_id IS NOT NULL) AND (legacy_stream_asset_id IS NULL)) OR ((asset_source = 'LEGACY_STREAM_ASSETS'::text) AND (legacy_stream_asset_id IS NOT NULL) AND (asset_version_id IS NULL)))),
    CONSTRAINT chk_prai_timestamp_col_len CHECK (((timestamp_column IS NULL) OR ((btrim(timestamp_column) <> ''::text) AND (char_length(timestamp_column) <= 255)))),
    CONSTRAINT chk_prai_timezone_override_len CHECK (((timezone_override IS NULL) OR ((btrim(timezone_override) <> ''::text) AND (char_length(timezone_override) <= 64)))),
    CONSTRAINT prediction_run_asset_inputs_asset_source_check CHECK ((asset_source = ANY (ARRAY['STUDY_ASSET_VERSIONS'::text, 'LEGACY_STREAM_ASSETS'::text]))),
    CONSTRAINT prediction_run_asset_inputs_byte_size_check CHECK ((byte_size > 0)),
    CONSTRAINT prediction_run_asset_inputs_sha256_hex_check CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text)),
    CONSTRAINT prediction_run_asset_inputs_storage_uri_check CHECK (((char_length(storage_uri) >= 1) AND (char_length(storage_uri) <= 512))),
    CONSTRAINT prediction_run_asset_inputs_stream_kind_check CHECK ((stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text]))),
    CONSTRAINT prediction_run_asset_inputs_version_number_check CHECK (((version_number IS NULL) OR (version_number >= 1)))
);

ALTER TABLE ONLY public.prediction_run_asset_inputs FORCE ROW LEVEL SECURITY;


--
-- Name: prediction_runs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.prediction_runs (
    run_id uuid DEFAULT gen_random_uuid() NOT NULL,
    session_id uuid NOT NULL,
    model_version_id uuid NOT NULL,
    job_status text NOT NULL,
    calibration_status text NOT NULL,
    sync_contract_used text NOT NULL,
    operating_regime text NOT NULL,
    qc_rule_profile text DEFAULT 'R6_Composite_Hardened6B'::text NOT NULL,
    apply_quality_safety_rules boolean DEFAULT true NOT NULL,
    calibrator_sha256 character(64),
    hysteresis_config jsonb NOT NULL,
    hard_quality_masked_reasons jsonb DEFAULT '[]'::jsonb NOT NULL,
    output_npz_uri text,
    output_npz_sha256 character(64),
    abstain_pct real,
    audio_active_pct real,
    spo2_active_pct real,
    mean_gate_phys real,
    mean_gate_audio real,
    max_gate_audio_observed real,
    event_rate_per_valid_hour real,
    error_code text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    completed_at timestamp with time zone,
    quality_assessment_id uuid,
    worker_id text,
    worker_lease_token uuid,
    claimed_at timestamp with time zone,
    lease_expires_at timestamp with time zone,
    heartbeat_at timestamp with time zone,
    attempt_count integer DEFAULT 0 NOT NULL,
    max_attempts integer DEFAULT 1 NOT NULL,
    fencing_generation bigint,
    next_attempt_at timestamp with time zone,
    asset_source text,
    input_contract_version text,
    input_snapshot_sha256 character(64),
    model_bundle_sha256 character(64),
    model_manifest_uri text,
    preprocessing_digest character(64),
    runtime_version text,
    idempotency_key text,
    started_at timestamp with time zone,
    CONSTRAINT chk_pr_asset_source CHECK (((asset_source IS NULL) OR (asset_source = ANY (ARRAY['STUDY_ASSET_VERSIONS'::text, 'LEGACY_STREAM_ASSETS'::text])))),
    CONSTRAINT chk_pr_idempotency_key_len CHECK (((idempotency_key IS NULL) OR (char_length(idempotency_key) <= 128))),
    CONSTRAINT chk_pr_input_contract_len CHECK (((input_contract_version IS NULL) OR (char_length(input_contract_version) <= 64))),
    CONSTRAINT chk_pr_input_snapshot_sha256 CHECK (((input_snapshot_sha256 IS NULL) OR (input_snapshot_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT chk_pr_model_bundle_sha256 CHECK (((model_bundle_sha256 IS NULL) OR (model_bundle_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT chk_pr_model_manifest_len CHECK (((model_manifest_uri IS NULL) OR (char_length(model_manifest_uri) <= 512))),
    CONSTRAINT chk_pr_preprocessing_digest CHECK (((preprocessing_digest IS NULL) OR (preprocessing_digest ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT chk_pr_runtime_version_len CHECK (((runtime_version IS NULL) OR (char_length(runtime_version) <= 64))),
    CONSTRAINT chk_prediction_runs_attempt_counts CHECK (((attempt_count >= 0) AND (max_attempts >= 1) AND (attempt_count <= max_attempts))),
    CONSTRAINT chk_prediction_runs_fencing_generation CHECK (((fencing_generation IS NULL) OR (fencing_generation >= 0))),
    CONSTRAINT chk_prediction_runs_lease_window CHECK ((((worker_id IS NULL) AND (worker_lease_token IS NULL) AND (claimed_at IS NULL) AND (lease_expires_at IS NULL) AND (heartbeat_at IS NULL)) OR ((worker_id IS NOT NULL) AND (length(btrim(worker_id)) > 0) AND (worker_lease_token IS NOT NULL) AND (claimed_at IS NOT NULL) AND (lease_expires_at IS NOT NULL) AND (lease_expires_at >= claimed_at) AND ((heartbeat_at IS NULL) OR (heartbeat_at >= claimed_at))))),
    CONSTRAINT chk_prediction_runs_logical_npz_key_only CHECK (((output_npz_uri IS NULL) OR ((output_npz_uri !~ '^(/|[A-Za-z]:|\\\\|file:|https?:|s3:)'::text) AND (output_npz_uri !~ '\.\.'::text)))),
    CONSTRAINT chk_prediction_runs_retry_eligibility CHECK (((next_attempt_at IS NULL) OR ((job_status = 'QUEUED'::text) AND (worker_lease_token IS NULL)))),
    CONSTRAINT prediction_runs_abstain_pct_check CHECK (((abstain_pct >= (0.0)::double precision) AND (abstain_pct <= (100.0)::double precision))),
    CONSTRAINT prediction_runs_audio_active_pct_check CHECK (((audio_active_pct >= (0.0)::double precision) AND (audio_active_pct <= (100.0)::double precision))),
    CONSTRAINT prediction_runs_calibration_status_check CHECK ((calibration_status = ANY (ARRAY['CALIBRATED_TRAIN_ONLY'::text, 'UNCALIBRATED_RAW'::text]))),
    CONSTRAINT prediction_runs_calibrator_sha256_check CHECK (((calibrator_sha256 IS NULL) OR (calibrator_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT prediction_runs_event_rate_per_valid_hour_check CHECK ((event_rate_per_valid_hour >= (0.0)::double precision)),
    CONSTRAINT prediction_runs_job_status_check CHECK ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text, 'COMPLETED'::text, 'ABSTAINED_FULL'::text, 'FAILED'::text]))),
    CONSTRAINT prediction_runs_operating_regime_check CHECK ((operating_regime = ANY (ARRAY['MAXF1'::text, 'FA_LE_10'::text, 'FA_LE_5'::text, 'FA_LE_5_CONSERVATIVE'::text]))),
    CONSTRAINT prediction_runs_output_npz_sha256_check CHECK (((output_npz_sha256 IS NULL) OR (output_npz_sha256 ~ '^[a-f0-9]{64}$'::text))),
    CONSTRAINT prediction_runs_spo2_active_pct_check CHECK (((spo2_active_pct >= (0.0)::double precision) AND (spo2_active_pct <= (100.0)::double precision))),
    CONSTRAINT prediction_runs_sync_contract_used_check CHECK ((sync_contract_used = ANY (ARRAY['CONTRACT_A_RETROSPECTIVE'::text, 'CONTRACT_B_STREAMING'::text, 'UNSYNCHRONIZED'::text])))
);

ALTER TABLE ONLY public.prediction_runs FORCE ROW LEVEL SECURITY;


--
-- Name: professional_profiles; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.professional_profiles (
    user_id uuid NOT NULL,
    primary_tenant_id uuid,
    display_name text NOT NULL,
    designation text,
    department text,
    specialty text,
    registration_identifier text,
    credential_verification_status text DEFAULT 'UNVERIFIED'::text NOT NULL,
    credential_verified_by_subject text,
    credential_verified_at timestamp with time zone,
    credential_verification_notes text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by_subject text NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text NOT NULL,
    CONSTRAINT professional_profiles_credential_verification_notes_check CHECK (((credential_verification_notes IS NULL) OR (char_length(credential_verification_notes) <= 500))),
    CONSTRAINT professional_profiles_credential_verification_status_check CHECK ((credential_verification_status = ANY (ARRAY['UNVERIFIED'::text, 'PENDING_REVIEW'::text, 'VERIFIED'::text, 'REJECTED'::text, 'SUSPENDED'::text]))),
    CONSTRAINT professional_profiles_department_check CHECK (((department IS NULL) OR (char_length(department) <= 120))),
    CONSTRAINT professional_profiles_designation_check CHECK (((designation IS NULL) OR (char_length(designation) <= 120))),
    CONSTRAINT professional_profiles_display_name_check CHECK (((btrim(display_name) <> ''::text) AND (char_length(display_name) <= 160))),
    CONSTRAINT professional_profiles_registration_identifier_check CHECK (((registration_identifier IS NULL) OR (char_length(registration_identifier) <= 100))),
    CONSTRAINT professional_profiles_specialty_check CHECK (((specialty IS NULL) OR (char_length(specialty) <= 120)))
);

ALTER TABLE ONLY public.professional_profiles FORCE ROW LEVEL SECURITY;


--
-- Name: recording_sessions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.recording_sessions (
    session_id uuid DEFAULT gen_random_uuid() NOT NULL,
    patient_id uuid NOT NULL,
    owner_subject text NOT NULL,
    lifecycle_status text NOT NULL,
    sync_contract text NOT NULL,
    sync_slope double precision,
    sync_intercept_s double precision,
    duration_seconds double precision NOT NULL,
    purge_due_at timestamp with time zone,
    purged_at timestamp with time zone,
    ingested_at timestamp with time zone DEFAULT now() NOT NULL,
    finalized_at timestamp with time zone,
    tenant_id uuid,
    study_title text,
    study_type text DEFAULT 'OVERNIGHT_PSG'::text NOT NULL,
    recording_started_at timestamp with time zone,
    recording_ended_at timestamp with time zone,
    recording_timezone text,
    device_metadata_json jsonb DEFAULT '{}'::jsonb NOT NULL,
    study_notes text,
    clinical_workflow_status text DEFAULT 'DRAFT'::text NOT NULL,
    idempotency_key text,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by_subject text,
    workflow_version integer DEFAULT 0 NOT NULL,
    clinical_review_submitted_at timestamp with time zone,
    clinical_review_submitted_by text,
    clinical_assigned_doctor_subject text,
    clinical_status_updated_at timestamp with time zone,
    clinical_status_updated_by text,
    CONSTRAINT chk_recording_sessions_finalized_after_ingested CHECK (((finalized_at IS NULL) OR (finalized_at >= ingested_at))),
    CONSTRAINT chk_recording_sessions_purge_after_ingest CHECK (((purged_at IS NULL) OR (purged_at >= ingested_at))),
    CONSTRAINT chk_rs_clin_doctor_len CHECK (((clinical_assigned_doctor_subject IS NULL) OR (char_length(clinical_assigned_doctor_subject) <= 255))),
    CONSTRAINT chk_rs_clin_submitted_by_len CHECK (((clinical_review_submitted_by IS NULL) OR (char_length(clinical_review_submitted_by) <= 255))),
    CONSTRAINT chk_rs_clin_updated_by_len CHECK (((clinical_status_updated_by IS NULL) OR (char_length(clinical_status_updated_by) <= 255))),
    CONSTRAINT chk_rs_clinical_workflow_status CHECK ((clinical_workflow_status = ANY (ARRAY['DRAFT'::text, 'UPLOADED'::text, 'SUBMITTED_FOR_PROCESSING'::text, 'AWAITING_DOCTOR_REVIEW'::text, 'UNDER_REVIEW'::text, 'IN_REVIEW'::text, 'RETURNED_FOR_CORRECTION'::text, 'RESUBMITTED'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text, 'RELEASED'::text]))),
    CONSTRAINT chk_rs_idempotency_key_len CHECK (((idempotency_key IS NULL) OR (char_length(idempotency_key) <= 128))),
    CONSTRAINT chk_rs_recording_range CHECK (((recording_ended_at IS NULL) OR (recording_started_at IS NULL) OR (recording_ended_at >= recording_started_at))),
    CONSTRAINT chk_rs_recording_tz_len CHECK (((recording_timezone IS NULL) OR (char_length(recording_timezone) <= 64))),
    CONSTRAINT chk_rs_study_notes_len CHECK (((study_notes IS NULL) OR (char_length(study_notes) <= 2000))),
    CONSTRAINT chk_rs_study_title_len CHECK (((study_title IS NULL) OR (char_length(study_title) <= 160))),
    CONSTRAINT chk_rs_study_type CHECK ((study_type = ANY (ARRAY['OVERNIGHT_PSG'::text, 'HOME_SLEEP_TEST'::text, 'RESPIRATORY_AUDIO_SCREEN'::text, 'RESEARCH_PROTOCOL'::text]))),
    CONSTRAINT chk_rs_updated_by_len CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255))),
    CONSTRAINT chk_rs_workflow_version_nonneg CHECK ((workflow_version >= 0)),
    CONSTRAINT recording_sessions_duration_seconds_check CHECK ((duration_seconds >= (0.0)::double precision)),
    CONSTRAINT recording_sessions_lifecycle_status_check CHECK ((lifecycle_status = ANY (ARRAY['CREATED'::text, 'UPLOADING'::text, 'STREAM_VALIDATED'::text, 'SYNC_AUDITED'::text, 'READY'::text, 'FAILED'::text, 'ARCHIVED'::text]))),
    CONSTRAINT recording_sessions_sync_contract_check CHECK ((sync_contract = ANY (ARRAY['CONTRACT_A_RETROSPECTIVE'::text, 'CONTRACT_B_STREAMING'::text, 'UNSYNCHRONIZED'::text]))),
    CONSTRAINT recording_sessions_sync_slope_check CHECK (((sync_slope IS NULL) OR (sync_slope > (0.0)::double precision)))
);

ALTER TABLE ONLY public.recording_sessions FORCE ROW LEVEL SECURITY;


--
-- Name: session_owner_user_map; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.session_owner_user_map (
    session_id uuid NOT NULL,
    owner_user_id uuid NOT NULL,
    mapped_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.session_owner_user_map FORCE ROW LEVEL SECURITY;


--
-- Name: session_reviewer_assignments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.session_reviewer_assignments (
    assignment_id uuid DEFAULT gen_random_uuid() NOT NULL,
    session_id uuid NOT NULL,
    reviewer_subject text NOT NULL,
    assigned_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.session_reviewer_assignments FORCE ROW LEVEL SECURITY;


--
-- Name: session_tenant_map; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.session_tenant_map (
    session_id uuid NOT NULL,
    tenant_id uuid NOT NULL,
    mapped_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.session_tenant_map FORCE ROW LEVEL SECURITY;


--
-- Name: signal_quality_assessments; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.signal_quality_assessments (
    qc_id uuid DEFAULT gen_random_uuid() NOT NULL,
    session_id uuid NOT NULL,
    qc_schema_version text NOT NULL,
    valid_audio_pct real NOT NULL,
    valid_spo2_pct real NOT NULL,
    clipped_masked_pct real NOT NULL,
    feature_quantiles jsonb NOT NULL,
    assessed_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT signal_quality_assessments_clipped_masked_pct_check CHECK (((clipped_masked_pct >= (0.0)::double precision) AND (clipped_masked_pct <= (100.0)::double precision))),
    CONSTRAINT signal_quality_assessments_valid_audio_pct_check CHECK (((valid_audio_pct >= (0.0)::double precision) AND (valid_audio_pct <= (100.0)::double precision))),
    CONSTRAINT signal_quality_assessments_valid_spo2_pct_check CHECK (((valid_spo2_pct >= (0.0)::double precision) AND (valid_spo2_pct <= (100.0)::double precision)))
);

ALTER TABLE ONLY public.signal_quality_assessments FORCE ROW LEVEL SECURITY;


--
-- Name: spring_session; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.spring_session (
    primary_id character(36) NOT NULL,
    session_id character(36) NOT NULL,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name character varying(512)
);

ALTER TABLE ONLY public.spring_session FORCE ROW LEVEL SECURITY;


--
-- Name: spring_session_attributes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.spring_session_attributes (
    session_primary_id character(36) NOT NULL,
    attribute_name character varying(200) NOT NULL,
    attribute_bytes bytea NOT NULL
);

ALTER TABLE ONLY public.spring_session_attributes FORCE ROW LEVEL SECURITY;


--
-- Name: stream_assets; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.stream_assets (
    asset_id uuid DEFAULT gen_random_uuid() NOT NULL,
    session_id uuid NOT NULL,
    stream_kind text NOT NULL,
    storage_uri text NOT NULL,
    sha256_hex character(64) NOT NULL,
    byte_size bigint NOT NULL,
    sample_rate_hz integer NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT chk_stream_assets_logical_key_only CHECK (((storage_uri !~ '^(/|[A-Za-z]:|\\\\|file:|https?:|s3:)'::text) AND (storage_uri !~ '\.\.'::text))),
    CONSTRAINT stream_assets_byte_size_check CHECK ((byte_size > 0)),
    CONSTRAINT stream_assets_sample_rate_hz_check CHECK ((sample_rate_hz > 0)),
    CONSTRAINT stream_assets_sha256_hex_check CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text)),
    CONSTRAINT stream_assets_stream_kind_check CHECK ((stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))
);

ALTER TABLE ONLY public.stream_assets FORCE ROW LEVEL SECURITY;


--
-- Name: study_asset_versions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.study_asset_versions (
    asset_version_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    session_id uuid NOT NULL,
    stream_kind text,
    logical_channel_key text NOT NULL,
    version_number integer NOT NULL,
    asset_role text DEFAULT 'ORIGINAL'::text NOT NULL,
    source_asset_version_id uuid,
    supersedes_version_id uuid,
    transformation_provenance_json jsonb DEFAULT '{}'::jsonb NOT NULL,
    original_filename text NOT NULL,
    storage_uri text NOT NULL,
    sha256_hex character(64) NOT NULL,
    byte_size bigint NOT NULL,
    detected_format text NOT NULL,
    detection_confidence text NOT NULL,
    detection_evidence_json jsonb DEFAULT '{}'::jsonb NOT NULL,
    mapping_status text NOT NULL,
    sample_rate_hz integer,
    duration_seconds double precision,
    audio_channels integer,
    recording_coverage_start_s double precision,
    recording_coverage_end_s double precision,
    clock_timezone text,
    clock_uncertainty_note text,
    validation_status text NOT NULL,
    validation_findings_json jsonb DEFAULT '[]'::jsonb NOT NULL,
    upload_idempotency_key text,
    uploaded_by_subject text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    is_current boolean DEFAULT true NOT NULL,
    CONSTRAINT chk_sav_coverage_range CHECK (((recording_coverage_end_s IS NULL) OR (recording_coverage_start_s IS NULL) OR (recording_coverage_end_s >= recording_coverage_start_s))),
    CONSTRAINT chk_sav_derived_requires_source CHECK (((asset_role <> 'DERIVED'::text) OR (source_asset_version_id IS NOT NULL))),
    CONSTRAINT study_asset_versions_asset_role_check CHECK ((asset_role = ANY (ARRAY['ORIGINAL'::text, 'DERIVED'::text]))),
    CONSTRAINT study_asset_versions_audio_channels_check CHECK (((audio_channels IS NULL) OR (audio_channels > 0))),
    CONSTRAINT study_asset_versions_byte_size_check CHECK ((byte_size > 0)),
    CONSTRAINT study_asset_versions_clock_timezone_check CHECK (((clock_timezone IS NULL) OR (char_length(clock_timezone) <= 64))),
    CONSTRAINT study_asset_versions_clock_uncertainty_note_check CHECK (((clock_uncertainty_note IS NULL) OR (char_length(clock_uncertainty_note) <= 500))),
    CONSTRAINT study_asset_versions_detected_format_check CHECK ((detected_format = ANY (ARRAY['WAV_PCM16'::text, 'WAV_OTHER'::text, 'CSV'::text, 'JSON'::text, 'UNKNOWN'::text]))),
    CONSTRAINT study_asset_versions_detection_confidence_check CHECK ((detection_confidence = ANY (ARRAY['HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'AMBIGUOUS'::text, 'MANUAL'::text, 'UNSUPPORTED'::text]))),
    CONSTRAINT study_asset_versions_duration_seconds_check CHECK (((duration_seconds IS NULL) OR (duration_seconds >= (0.0)::double precision))),
    CONSTRAINT study_asset_versions_logical_channel_key_check CHECK (((char_length(logical_channel_key) >= 1) AND (char_length(logical_channel_key) <= 128))),
    CONSTRAINT study_asset_versions_mapping_status_check CHECK ((mapping_status = ANY (ARRAY['AUTO_MAPPED'::text, 'NEEDS_MAPPING'::text, 'USER_CONFIRMED'::text, 'REJECTED'::text, 'UNSUPPORTED'::text]))),
    CONSTRAINT study_asset_versions_original_filename_check CHECK (((char_length(original_filename) >= 1) AND (char_length(original_filename) <= 255))),
    CONSTRAINT study_asset_versions_sample_rate_hz_check CHECK (((sample_rate_hz IS NULL) OR (sample_rate_hz > 0))),
    CONSTRAINT study_asset_versions_sha256_hex_check CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text)),
    CONSTRAINT study_asset_versions_storage_uri_check CHECK (((char_length(storage_uri) >= 1) AND (char_length(storage_uri) <= 512))),
    CONSTRAINT study_asset_versions_stream_kind_check CHECK (((stream_kind IS NULL) OR (stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))),
    CONSTRAINT study_asset_versions_upload_idempotency_key_check CHECK (((upload_idempotency_key IS NULL) OR (char_length(upload_idempotency_key) <= 128))),
    CONSTRAINT study_asset_versions_uploaded_by_subject_check CHECK (((char_length(uploaded_by_subject) >= 1) AND (char_length(uploaded_by_subject) <= 255))),
    CONSTRAINT study_asset_versions_validation_status_check CHECK ((validation_status = ANY (ARRAY['PASS'::text, 'WARNING'::text, 'ERROR'::text, 'UNKNOWN'::text]))),
    CONSTRAINT study_asset_versions_version_number_check CHECK ((version_number >= 1))
);

ALTER TABLE ONLY public.study_asset_versions FORCE ROW LEVEL SECURITY;


--
-- Name: tenant_memberships; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tenant_memberships (
    membership_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    user_id uuid NOT NULL,
    tenant_role text NOT NULL,
    membership_status text DEFAULT 'ACTIVE'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT tenant_memberships_membership_status_check CHECK ((membership_status = ANY (ARRAY['ACTIVE'::text, 'SUSPENDED'::text]))),
    CONSTRAINT tenant_memberships_tenant_role_check CHECK ((tenant_role = ANY (ARRAY['researcher_analyst'::text, 'clinician_reviewer'::text, 'ml_operator'::text, 'patient'::text])))
);

ALTER TABLE ONLY public.tenant_memberships FORCE ROW LEVEL SECURITY;


--
-- Name: tenant_patient_links; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tenant_patient_links (
    link_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    patient_id uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);

ALTER TABLE ONLY public.tenant_patient_links FORCE ROW LEVEL SECURITY;


--
-- Name: tenants; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.tenants (
    tenant_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_slug text NOT NULL,
    display_name text NOT NULL,
    tenant_status text DEFAULT 'ACTIVE'::text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT tenants_tenant_slug_check CHECK ((tenant_slug ~ '^[a-z0-9][a-z0-9_-]{1,63}$'::text)),
    CONSTRAINT tenants_tenant_status_check CHECK ((tenant_status = ANY (ARRAY['ACTIVE'::text, 'SUSPENDED'::text])))
);

ALTER TABLE ONLY public.tenants FORCE ROW LEVEL SECURITY;


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    user_id uuid DEFAULT gen_random_uuid() NOT NULL,
    oidc_issuer text NOT NULL,
    oidc_subject text NOT NULL,
    display_name text,
    email text,
    account_status text NOT NULL,
    activated_at timestamp with time zone,
    suspended_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    email_verified boolean DEFAULT false NOT NULL,
    email_verified_at timestamp with time zone,
    idp_provisioning_status text DEFAULT 'LINKED'::text NOT NULL,
    CONSTRAINT chk_users_idp_provisioning_status CHECK ((idp_provisioning_status = ANY (ARRAY['LINKED'::text, 'INVITED'::text, 'PENDING_VERIFICATION'::text, 'DISABLED'::text]))),
    CONSTRAINT users_account_status_check CHECK ((account_status = ANY (ARRAY['PENDING_ACTIVATION'::text, 'ACTIVE'::text, 'SUSPENDED'::text]))),
    CONSTRAINT users_oidc_issuer_check CHECK ((length(btrim(oidc_issuer)) > 0)),
    CONSTRAINT users_oidc_subject_check CHECK ((length(btrim(oidc_subject)) > 0))
);

ALTER TABLE ONLY public.users FORCE ROW LEVEL SECURITY;


--
-- Name: workflow_notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.workflow_notifications (
    notification_id uuid DEFAULT gen_random_uuid() NOT NULL,
    tenant_id uuid NOT NULL,
    recipient_user_id uuid,
    recipient_subject text NOT NULL,
    recipient_role text NOT NULL,
    notification_type text NOT NULL,
    session_id uuid NOT NULL,
    report_id uuid,
    title text NOT NULL,
    message text NOT NULL,
    created_by_subject text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    read_at timestamp with time zone,
    idempotency_key text,
    CONSTRAINT chk_wn_patient_only_released CHECK (((recipient_role <> 'patient'::text) OR (notification_type = 'REPORT_RELEASED'::text))),
    CONSTRAINT chk_workflow_notifications_idem_len CHECK (((idempotency_key IS NULL) OR ((btrim(idempotency_key) <> ''::text) AND (char_length(idempotency_key) <= 160)))),
    CONSTRAINT workflow_notifications_created_by_subject_check CHECK (((char_length(created_by_subject) >= 1) AND (char_length(created_by_subject) <= 255))),
    CONSTRAINT workflow_notifications_message_check CHECK (((char_length(message) >= 1) AND (char_length(message) <= 1000))),
    CONSTRAINT workflow_notifications_notification_type_check CHECK ((notification_type = ANY (ARRAY['STUDY_SUBMITTED_FOR_REVIEW'::text, 'STUDY_RETURNED_FOR_CORRECTION'::text, 'STUDY_RESUBMITTED'::text, 'STUDY_REJECTED'::text, 'STUDY_CANCELLED'::text, 'REPORT_APPROVED'::text, 'REPORT_RELEASED'::text, 'REVISION_REQUESTED'::text]))),
    CONSTRAINT workflow_notifications_recipient_role_check CHECK ((recipient_role = ANY (ARRAY['researcher_analyst'::text, 'clinician_reviewer'::text, 'patient'::text]))),
    CONSTRAINT workflow_notifications_recipient_subject_check CHECK (((char_length(recipient_subject) >= 1) AND (char_length(recipient_subject) <= 255))),
    CONSTRAINT workflow_notifications_title_check CHECK (((char_length(title) >= 1) AND (char_length(title) <= 160)))
);

ALTER TABLE ONLY public.workflow_notifications FORCE ROW LEVEL SECURITY;


--
-- Name: audit_logs audit_id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs ALTER COLUMN audit_id SET DEFAULT nextval('public.audit_logs_audit_id_seq'::regclass);


--
-- Name: asset_mapping_decisions asset_mapping_decisions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset_mapping_decisions
    ADD CONSTRAINT asset_mapping_decisions_pkey PRIMARY KEY (decision_id);


--
-- Name: audit_logs audit_logs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_logs
    ADD CONSTRAINT audit_logs_pkey PRIMARY KEY (audit_id);


--
-- Name: clinical_reports clinical_reports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT clinical_reports_pkey PRIMARY KEY (report_id);


--
-- Name: clinical_reports clinical_reports_session_id_report_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT clinical_reports_session_id_report_id_key UNIQUE (session_id, report_id);


--
-- Name: clinical_reports clinical_reports_session_id_version_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT clinical_reports_session_id_version_number_key UNIQUE (session_id, version_number);


--
-- Name: clinical_review_events clinical_review_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_review_events
    ADD CONSTRAINT clinical_review_events_pkey PRIMARY KEY (event_id);


--
-- Name: inference_resource_leases inference_resource_leases_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inference_resource_leases
    ADD CONSTRAINT inference_resource_leases_pkey PRIMARY KEY (resource_key);


--
-- Name: model_versions model_versions_model_tag_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.model_versions
    ADD CONSTRAINT model_versions_model_tag_key UNIQUE (model_tag);


--
-- Name: model_versions model_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.model_versions
    ADD CONSTRAINT model_versions_pkey PRIMARY KEY (model_version_id);


--
-- Name: notification_delivery_attempts notification_delivery_attempts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_delivery_attempts
    ADD CONSTRAINT notification_delivery_attempts_pkey PRIMARY KEY (attempt_id);


--
-- Name: notification_outbox notification_outbox_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_outbox
    ADD CONSTRAINT notification_outbox_pkey PRIMARY KEY (outbox_id);


--
-- Name: oauth2_authorized_client oauth2_authorized_client_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.oauth2_authorized_client
    ADD CONSTRAINT oauth2_authorized_client_pk PRIMARY KEY (client_registration_id, principal_name);


--
-- Name: oidc_provider_sessions oidc_provider_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.oidc_provider_sessions
    ADD CONSTRAINT oidc_provider_sessions_pkey PRIMARY KEY (client_session_id);


--
-- Name: patient_allergies patient_allergies_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_allergies
    ADD CONSTRAINT patient_allergies_pkey PRIMARY KEY (allergy_id);


--
-- Name: patient_care_assignments patient_care_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_care_assignments
    ADD CONSTRAINT patient_care_assignments_pkey PRIMARY KEY (assignment_id);


--
-- Name: patient_clinical_context patient_clinical_context_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_clinical_context
    ADD CONSTRAINT patient_clinical_context_pkey PRIMARY KEY (patient_id);


--
-- Name: patient_consent_events patient_consent_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_consent_events
    ADD CONSTRAINT patient_consent_events_pkey PRIMARY KEY (consent_event_id);


--
-- Name: patient_contacts patient_contacts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_contacts
    ADD CONSTRAINT patient_contacts_pkey PRIMARY KEY (patient_id);


--
-- Name: patient_medications patient_medications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_medications
    ADD CONSTRAINT patient_medications_pkey PRIMARY KEY (medication_id);


--
-- Name: patient_profiles patient_profiles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_profiles
    ADD CONSTRAINT patient_profiles_pkey PRIMARY KEY (patient_id);


--
-- Name: patient_user_links patient_user_links_patient_id_user_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_user_links
    ADD CONSTRAINT patient_user_links_patient_id_user_id_key UNIQUE (patient_id, user_id);


--
-- Name: patient_user_links patient_user_links_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_user_links
    ADD CONSTRAINT patient_user_links_pkey PRIMARY KEY (link_id);


--
-- Name: patients patients_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patients
    ADD CONSTRAINT patients_pkey PRIMARY KEY (patient_id);


--
-- Name: platform_roles platform_roles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_roles
    ADD CONSTRAINT platform_roles_pkey PRIMARY KEY (platform_role_id);


--
-- Name: platform_roles platform_roles_user_id_role_name_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_roles
    ADD CONSTRAINT platform_roles_user_id_role_name_key UNIQUE (user_id, role_name);


--
-- Name: predicted_event_intervals predicted_event_intervals_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.predicted_event_intervals
    ADD CONSTRAINT predicted_event_intervals_pkey PRIMARY KEY (interval_id);


--
-- Name: prediction_run_asset_inputs prediction_run_asset_inputs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_run_asset_inputs
    ADD CONSTRAINT prediction_run_asset_inputs_pkey PRIMARY KEY (input_id);


--
-- Name: prediction_run_asset_inputs prediction_run_asset_inputs_run_id_stream_kind_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_run_asset_inputs
    ADD CONSTRAINT prediction_run_asset_inputs_run_id_stream_kind_key UNIQUE (run_id, stream_kind);


--
-- Name: prediction_runs prediction_runs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_runs
    ADD CONSTRAINT prediction_runs_pkey PRIMARY KEY (run_id);


--
-- Name: professional_profiles professional_profiles_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_profiles
    ADD CONSTRAINT professional_profiles_pkey PRIMARY KEY (user_id);


--
-- Name: recording_sessions recording_sessions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recording_sessions
    ADD CONSTRAINT recording_sessions_pkey PRIMARY KEY (session_id);


--
-- Name: session_owner_user_map session_owner_user_map_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_owner_user_map
    ADD CONSTRAINT session_owner_user_map_pkey PRIMARY KEY (session_id);


--
-- Name: session_reviewer_assignments session_reviewer_assignments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_reviewer_assignments
    ADD CONSTRAINT session_reviewer_assignments_pkey PRIMARY KEY (assignment_id);


--
-- Name: session_reviewer_assignments session_reviewer_assignments_session_id_reviewer_subject_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_reviewer_assignments
    ADD CONSTRAINT session_reviewer_assignments_session_id_reviewer_subject_key UNIQUE (session_id, reviewer_subject);


--
-- Name: session_tenant_map session_tenant_map_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_tenant_map
    ADD CONSTRAINT session_tenant_map_pkey PRIMARY KEY (session_id);


--
-- Name: signal_quality_assessments signal_quality_assessments_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signal_quality_assessments
    ADD CONSTRAINT signal_quality_assessments_pkey PRIMARY KEY (qc_id);


--
-- Name: spring_session_attributes spring_session_attributes_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.spring_session_attributes
    ADD CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name);


--
-- Name: spring_session spring_session_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.spring_session
    ADD CONSTRAINT spring_session_pk PRIMARY KEY (primary_id);


--
-- Name: stream_assets stream_assets_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stream_assets
    ADD CONSTRAINT stream_assets_pkey PRIMARY KEY (asset_id);


--
-- Name: stream_assets stream_assets_session_id_stream_kind_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stream_assets
    ADD CONSTRAINT stream_assets_session_id_stream_kind_key UNIQUE (session_id, stream_kind);


--
-- Name: study_asset_versions study_asset_versions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT study_asset_versions_pkey PRIMARY KEY (asset_version_id);


--
-- Name: study_asset_versions study_asset_versions_session_id_logical_channel_key_version_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT study_asset_versions_session_id_logical_channel_key_version_key UNIQUE (session_id, logical_channel_key, version_number);


--
-- Name: tenant_memberships tenant_memberships_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_memberships
    ADD CONSTRAINT tenant_memberships_pkey PRIMARY KEY (membership_id);


--
-- Name: tenant_memberships tenant_memberships_tenant_id_user_id_tenant_role_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_memberships
    ADD CONSTRAINT tenant_memberships_tenant_id_user_id_tenant_role_key UNIQUE (tenant_id, user_id, tenant_role);


--
-- Name: tenant_patient_links tenant_patient_links_patient_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_patient_links
    ADD CONSTRAINT tenant_patient_links_patient_id_key UNIQUE (patient_id);


--
-- Name: tenant_patient_links tenant_patient_links_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_patient_links
    ADD CONSTRAINT tenant_patient_links_pkey PRIMARY KEY (link_id);


--
-- Name: tenants tenants_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenants
    ADD CONSTRAINT tenants_pkey PRIMARY KEY (tenant_id);


--
-- Name: tenants tenants_tenant_slug_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenants
    ADD CONSTRAINT tenants_tenant_slug_key UNIQUE (tenant_slug);


--
-- Name: recording_sessions uq_recording_sessions_session_patient; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recording_sessions
    ADD CONSTRAINT uq_recording_sessions_session_patient UNIQUE (session_id, patient_id);


--
-- Name: signal_quality_assessments uq_signal_quality_assessments_session_qc; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signal_quality_assessments
    ADD CONSTRAINT uq_signal_quality_assessments_session_qc UNIQUE (session_id, qc_id);


--
-- Name: workflow_notifications uq_workflow_notifications_tenant_notif; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workflow_notifications
    ADD CONSTRAINT uq_workflow_notifications_tenant_notif UNIQUE (tenant_id, notification_id);


--
-- Name: users users_oidc_issuer_oidc_subject_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_oidc_issuer_oidc_subject_key UNIQUE (oidc_issuer, oidc_subject);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (user_id);


--
-- Name: workflow_notifications workflow_notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workflow_notifications
    ADD CONSTRAINT workflow_notifications_pkey PRIMARY KEY (notification_id);


--
-- Name: idx_amd_asset_version; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_amd_asset_version ON public.asset_mapping_decisions USING btree (asset_version_id, decided_at DESC);


--
-- Name: idx_amd_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_amd_session ON public.asset_mapping_decisions USING btree (session_id, decided_at DESC);


--
-- Name: idx_audit_logs_actor_action; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_actor_action ON public.audit_logs USING btree (actor_subject, action_type);


--
-- Name: idx_audit_logs_occurred; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_audit_logs_occurred ON public.audit_logs USING btree (occurred_at DESC);


--
-- Name: idx_cr_patient_released; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_patient_released ON public.clinical_reports USING btree (tenant_id, patient_id, released_at DESC) WHERE ((report_status = 'RELEASED'::text) AND (released_at IS NOT NULL));


--
-- Name: idx_cr_tenant_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cr_tenant_session ON public.clinical_reports USING btree (tenant_id, session_id, version_number DESC);


--
-- Name: idx_cre_tenant_session_time; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_cre_tenant_session_time ON public.clinical_review_events USING btree (tenant_id, session_id, created_at DESC);


--
-- Name: idx_notif_delivery_tenant_notif; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notif_delivery_tenant_notif ON public.notification_delivery_attempts USING btree (tenant_id, notification_id, attempted_at DESC);


--
-- Name: idx_notification_outbox_claimable; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notification_outbox_claimable ON public.notification_outbox USING btree (status, next_attempt_at) WHERE (status = ANY (ARRAY['PENDING'::text, 'RETRY_WAIT'::text]));


--
-- Name: idx_notification_outbox_expired_claimed; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notification_outbox_expired_claimed ON public.notification_outbox USING btree (lease_expires_at) WHERE (status = 'CLAIMED'::text);


--
-- Name: idx_notification_outbox_tenant_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_notification_outbox_tenant_status ON public.notification_outbox USING btree (tenant_id, status, created_at DESC);


--
-- Name: idx_oidc_provider_sessions_expires_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oidc_provider_sessions_expires_at ON public.oidc_provider_sessions USING btree (expires_at);


--
-- Name: idx_oidc_provider_sessions_iss_sid; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oidc_provider_sessions_iss_sid ON public.oidc_provider_sessions USING btree (oidc_issuer, oidc_session_id);


--
-- Name: idx_oidc_provider_sessions_iss_sub; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oidc_provider_sessions_iss_sub ON public.oidc_provider_sessions USING btree (oidc_issuer, oidc_subject);


--
-- Name: idx_oidc_provider_sessions_principal; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_oidc_provider_sessions_principal ON public.oidc_provider_sessions USING btree (principal_name);


--
-- Name: idx_patient_allergies_tenant_patient; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_allergies_tenant_patient ON public.patient_allergies USING btree (tenant_id, patient_id, recorded_at DESC);


--
-- Name: idx_patient_care_tenant_clinician; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_care_tenant_clinician ON public.patient_care_assignments USING btree (tenant_id, clinician_user_id, assignment_status);


--
-- Name: idx_patient_care_tenant_patient; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_care_tenant_patient ON public.patient_care_assignments USING btree (tenant_id, patient_id, assigned_at DESC);


--
-- Name: idx_patient_consent_events_lookup; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_consent_events_lookup ON public.patient_consent_events USING btree (tenant_id, patient_id, user_id, consent_scope, occurred_at DESC, consent_event_id DESC);


--
-- Name: idx_patient_consent_events_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_consent_events_user ON public.patient_consent_events USING btree (user_id, occurred_at DESC);


--
-- Name: idx_patient_contacts_tenant_email; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_contacts_tenant_email ON public.patient_contacts USING btree (tenant_id, lower(email)) WHERE ((email IS NOT NULL) AND (btrim(email) <> ''::text));


--
-- Name: idx_patient_medications_tenant_patient; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_medications_tenant_patient ON public.patient_medications USING btree (tenant_id, patient_id, recorded_at DESC);


--
-- Name: idx_patient_profiles_tenant_name_dob; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_profiles_tenant_name_dob ON public.patient_profiles USING btree (tenant_id, lower(last_name), lower(first_name), date_of_birth);


--
-- Name: idx_patient_profiles_tenant_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_profiles_tenant_status ON public.patient_profiles USING btree (tenant_id, record_status);


--
-- Name: idx_patient_user_links_user; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patient_user_links_user ON public.patient_user_links USING btree (user_id, link_status);


--
-- Name: idx_patients_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patients_tenant ON public.patients USING btree (tenant_id);


--
-- Name: idx_patients_tenant_created_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_patients_tenant_created_at ON public.patients USING btree (tenant_id, created_at DESC);


--
-- Name: idx_prai_asset_version_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prai_asset_version_id ON public.prediction_run_asset_inputs USING btree (asset_version_id) WHERE (asset_version_id IS NOT NULL);


--
-- Name: idx_prai_run_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prai_run_id ON public.prediction_run_asset_inputs USING btree (run_id);


--
-- Name: idx_prai_session_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prai_session_id ON public.prediction_run_asset_inputs USING btree (session_id);


--
-- Name: idx_predicted_events_run_onset; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_predicted_events_run_onset ON public.predicted_event_intervals USING btree (run_id, onset_rel_s);


--
-- Name: idx_prediction_runs_active_lease_expiry; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prediction_runs_active_lease_expiry ON public.prediction_runs USING btree (lease_expires_at) WHERE ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])) AND (lease_expires_at IS NOT NULL));


--
-- Name: idx_prediction_runs_qc_id; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prediction_runs_qc_id ON public.prediction_runs USING btree (quality_assessment_id) WHERE (quality_assessment_id IS NOT NULL);


--
-- Name: idx_prediction_runs_queued_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prediction_runs_queued_created ON public.prediction_runs USING btree (created_at, run_id) WHERE (job_status = 'QUEUED'::text);


--
-- Name: idx_prediction_runs_queued_retry_eligibility; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prediction_runs_queued_retry_eligibility ON public.prediction_runs USING btree (COALESCE(next_attempt_at, created_at), created_at, run_id) WHERE (job_status = 'QUEUED'::text);


--
-- Name: idx_prediction_runs_session_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prediction_runs_session_created ON public.prediction_runs USING btree (session_id, created_at DESC);


--
-- Name: idx_prediction_runs_worker_ownership; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_prediction_runs_worker_ownership ON public.prediction_runs USING btree (worker_id, worker_lease_token, fencing_generation) WHERE (worker_lease_token IS NOT NULL);


--
-- Name: idx_professional_profiles_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_professional_profiles_tenant ON public.professional_profiles USING btree (primary_tenant_id);


--
-- Name: idx_recording_sessions_finalized_at; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recording_sessions_finalized_at ON public.recording_sessions USING btree (finalized_at) WHERE (finalized_at IS NOT NULL);


--
-- Name: idx_recording_sessions_owner_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recording_sessions_owner_status ON public.recording_sessions USING btree (owner_subject, lifecycle_status);


--
-- Name: idx_recording_sessions_patient; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recording_sessions_patient ON public.recording_sessions USING btree (patient_id);


--
-- Name: idx_recording_sessions_purge_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recording_sessions_purge_due ON public.recording_sessions USING btree (purge_due_at) WHERE (purged_at IS NULL);


--
-- Name: idx_recording_sessions_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_recording_sessions_tenant ON public.recording_sessions USING btree (tenant_id);


--
-- Name: idx_rs_clinical_workflow_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_rs_clinical_workflow_status ON public.recording_sessions USING btree (tenant_id, clinical_workflow_status, clinical_status_updated_at DESC);


--
-- Name: idx_sav_session_current; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sav_session_current ON public.study_asset_versions USING btree (session_id, is_current, created_at DESC);


--
-- Name: idx_sav_tenant_session; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_sav_tenant_session ON public.study_asset_versions USING btree (tenant_id, session_id);


--
-- Name: idx_session_owner_user_map_owner; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_session_owner_user_map_owner ON public.session_owner_user_map USING btree (owner_user_id);


--
-- Name: idx_session_reviewer_subject; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_session_reviewer_subject ON public.session_reviewer_assignments USING btree (reviewer_subject);


--
-- Name: idx_session_tenant_map_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_session_tenant_map_tenant ON public.session_tenant_map USING btree (tenant_id);


--
-- Name: idx_signal_qc_session_assessed; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_signal_qc_session_assessed ON public.signal_quality_assessments USING btree (session_id, assessed_at DESC);


--
-- Name: idx_tenant_memberships_tenant_role; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tenant_memberships_tenant_role ON public.tenant_memberships USING btree (tenant_id, tenant_role, membership_status);


--
-- Name: idx_tenant_memberships_user_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tenant_memberships_user_status ON public.tenant_memberships USING btree (user_id, membership_status);


--
-- Name: idx_tenant_patient_links_tenant; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_tenant_patient_links_tenant ON public.tenant_patient_links USING btree (tenant_id);


--
-- Name: idx_users_account_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_users_account_status ON public.users USING btree (account_status);


--
-- Name: idx_wn_recipient_unread; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_wn_recipient_unread ON public.workflow_notifications USING btree (tenant_id, recipient_subject, read_at, created_at DESC);


--
-- Name: spring_session_attributes_ix1; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX spring_session_attributes_ix1 ON public.spring_session_attributes USING btree (session_primary_id);


--
-- Name: spring_session_ix1; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX spring_session_ix1 ON public.spring_session USING btree (session_id);


--
-- Name: spring_session_ix2; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX spring_session_ix2 ON public.spring_session USING btree (expiry_time);


--
-- Name: spring_session_ix3; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX spring_session_ix3 ON public.spring_session USING btree (principal_name);


--
-- Name: uq_clinical_reports_session_current; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_clinical_reports_session_current ON public.clinical_reports USING btree (session_id) WHERE (is_current_version = true);


--
-- Name: uq_notif_delivery_tenant_channel_idem; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_notif_delivery_tenant_channel_idem ON public.notification_delivery_attempts USING btree (tenant_id, channel, idempotency_key) WHERE (idempotency_key IS NOT NULL);


--
-- Name: uq_notification_outbox_tenant_channel_idem; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_notification_outbox_tenant_channel_idem ON public.notification_outbox USING btree (tenant_id, channel, idempotency_key) WHERE (idempotency_key IS NOT NULL);


--
-- Name: uq_patient_care_active_assignment; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_patient_care_active_assignment ON public.patient_care_assignments USING btree (tenant_id, patient_id, clinician_user_id, assignment_role) WHERE (assignment_status = 'ACTIVE'::text);


--
-- Name: uq_patient_profiles_tenant_mrn; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_patient_profiles_tenant_mrn ON public.patient_profiles USING btree (tenant_id, lower(btrim(hospital_mrn))) WHERE ((hospital_mrn IS NOT NULL) AND (btrim(hospital_mrn) <> ''::text));


--
-- Name: uq_patient_user_links_one_active_per_patient; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_patient_user_links_one_active_per_patient ON public.patient_user_links USING btree (patient_id) WHERE (link_status = 'ACTIVE'::text);


--
-- Name: uq_patient_user_links_one_active_per_user; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_patient_user_links_one_active_per_user ON public.patient_user_links USING btree (user_id) WHERE (link_status = 'ACTIVE'::text);


--
-- Name: uq_patients_null_tenant_pseudonym; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_patients_null_tenant_pseudonym ON public.patients USING btree (patient_pseudonym) WHERE (tenant_id IS NULL);


--
-- Name: uq_patients_tenant_external_mrn; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_patients_tenant_external_mrn ON public.patients USING btree (tenant_id, external_mrn) WHERE ((tenant_id IS NOT NULL) AND (external_mrn IS NOT NULL));


--
-- Name: uq_patients_tenant_pseudonym; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_patients_tenant_pseudonym ON public.patients USING btree (tenant_id, patient_pseudonym) WHERE (tenant_id IS NOT NULL);


--
-- Name: uq_prediction_runs_session_idem; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_prediction_runs_session_idem ON public.prediction_runs USING btree (session_id, idempotency_key) WHERE (idempotency_key IS NOT NULL);


--
-- Name: uq_prediction_runs_session_run; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_prediction_runs_session_run ON public.prediction_runs USING btree (session_id, run_id);


--
-- Name: uq_prediction_runs_single_active_per_session; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_prediction_runs_single_active_per_session ON public.prediction_runs USING btree (session_id) WHERE (job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text]));


--
-- Name: uq_recording_sessions_tenant_owner_idem; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_recording_sessions_tenant_owner_idem ON public.recording_sessions USING btree (tenant_id, owner_subject, idempotency_key) WHERE ((tenant_id IS NOT NULL) AND (idempotency_key IS NOT NULL));


--
-- Name: uq_sav_session_asset_version; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_sav_session_asset_version ON public.study_asset_versions USING btree (session_id, asset_version_id);


--
-- Name: uq_sav_session_channel_current; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_sav_session_channel_current ON public.study_asset_versions USING btree (session_id, logical_channel_key) WHERE (is_current = true);


--
-- Name: uq_sav_session_upload_idem; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_sav_session_upload_idem ON public.study_asset_versions USING btree (session_id, upload_idempotency_key) WHERE (upload_idempotency_key IS NOT NULL);


--
-- Name: uq_workflow_notifications_tenant_idem; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_workflow_notifications_tenant_idem ON public.workflow_notifications USING btree (tenant_id, idempotency_key) WHERE (idempotency_key IS NOT NULL);


--
-- Name: asset_mapping_decisions trg_amd_reject_finalized_session; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_amd_reject_finalized_session BEFORE INSERT ON public.asset_mapping_decisions FOR EACH ROW EXECUTE FUNCTION public.reject_finalized_p2_asset_mutation();


--
-- Name: asset_mapping_decisions trg_asset_mapping_decisions_append_only; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_asset_mapping_decisions_append_only BEFORE DELETE OR UPDATE ON public.asset_mapping_decisions FOR EACH ROW EXECUTE FUNCTION public.reject_asset_mapping_decision_mutation();


--
-- Name: audit_logs trg_audit_logs_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_audit_logs_immutable BEFORE DELETE OR UPDATE ON public.audit_logs FOR EACH ROW EXECUTE FUNCTION public.reject_audit_mutation();


--
-- Name: audit_logs trg_audit_logs_no_truncate; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_audit_logs_no_truncate BEFORE TRUNCATE ON public.audit_logs FOR EACH STATEMENT EXECUTE FUNCTION public.reject_audit_mutation();


--
-- Name: clinical_reports trg_clinical_reports_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_clinical_reports_immutable BEFORE DELETE OR UPDATE ON public.clinical_reports FOR EACH ROW EXECUTE FUNCTION public.enforce_clinical_report_immutability();


--
-- Name: clinical_reports trg_clinical_reports_initial_status; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_clinical_reports_initial_status BEFORE INSERT ON public.clinical_reports FOR EACH ROW EXECUTE FUNCTION public.enforce_clinical_report_initial_status();


--
-- Name: clinical_review_events trg_clinical_review_events_append_only; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_clinical_review_events_append_only BEFORE DELETE OR UPDATE ON public.clinical_review_events FOR EACH ROW EXECUTE FUNCTION public.reject_clinical_review_event_mutation();


--
-- Name: inference_resource_leases trg_inference_resource_leases_monotonicity; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_inference_resource_leases_monotonicity BEFORE UPDATE ON public.inference_resource_leases FOR EACH ROW EXECUTE FUNCTION public.enforce_inference_lease_monotonicity();


--
-- Name: notification_delivery_attempts trg_notification_delivery_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_notification_delivery_immutable BEFORE DELETE OR UPDATE ON public.notification_delivery_attempts FOR EACH ROW EXECUTE FUNCTION public.reject_notification_delivery_mutation();


--
-- Name: notification_outbox trg_notification_outbox_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_notification_outbox_immutable BEFORE DELETE OR UPDATE ON public.notification_outbox FOR EACH ROW EXECUTE FUNCTION public.enforce_notification_outbox_immutability();


--
-- Name: patient_consent_events trg_patient_consent_events_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_patient_consent_events_immutable BEFORE DELETE OR UPDATE ON public.patient_consent_events FOR EACH ROW EXECUTE FUNCTION public.reject_patient_consent_mutation();


--
-- Name: patient_consent_events trg_patient_consent_events_invariants; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_patient_consent_events_invariants BEFORE INSERT ON public.patient_consent_events FOR EACH ROW EXECUTE FUNCTION public.enforce_patient_consent_event_invariants();


--
-- Name: patient_consent_events trg_patient_consent_events_no_truncate; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_patient_consent_events_no_truncate BEFORE TRUNCATE ON public.patient_consent_events FOR EACH STATEMENT EXECUTE FUNCTION public.reject_patient_consent_mutation();


--
-- Name: patient_profiles trg_patient_profiles_merge_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_patient_profiles_merge_guard BEFORE INSERT OR UPDATE ON public.patient_profiles FOR EACH ROW EXECUTE FUNCTION public.enforce_patient_profile_merge_guard();


--
-- Name: patient_user_links trg_patient_user_links_non_synthetic; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_patient_user_links_non_synthetic BEFORE INSERT OR UPDATE ON public.patient_user_links FOR EACH ROW EXECUTE FUNCTION public.enforce_patient_user_link_non_synthetic();


--
-- Name: patients trg_patients_sync_tenant_link; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_patients_sync_tenant_link AFTER INSERT ON public.patients FOR EACH ROW EXECUTE FUNCTION public.sync_patient_tenant_link_after_insert();


--
-- Name: predicted_event_intervals trg_predicted_event_intervals_worker_fencing; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_predicted_event_intervals_worker_fencing BEFORE INSERT ON public.predicted_event_intervals FOR EACH ROW EXECUTE FUNCTION public.enforce_predicted_event_interval_fencing();


--
-- Name: prediction_run_asset_inputs trg_prediction_run_asset_inputs_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_prediction_run_asset_inputs_immutable BEFORE DELETE OR UPDATE ON public.prediction_run_asset_inputs FOR EACH ROW EXECUTE FUNCTION public.reject_prediction_run_asset_input_mutation();


--
-- Name: prediction_runs trg_prediction_runs_lineage_immutability; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_prediction_runs_lineage_immutability BEFORE UPDATE ON public.prediction_runs FOR EACH ROW EXECUTE FUNCTION public.enforce_prediction_run_lineage_immutability();


--
-- Name: prediction_runs trg_prediction_runs_worker_fencing; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_prediction_runs_worker_fencing BEFORE UPDATE ON public.prediction_runs FOR EACH ROW EXECUTE FUNCTION public.enforce_prediction_run_worker_fencing();


--
-- Name: professional_profiles trg_professional_profiles_credential_guard; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_professional_profiles_credential_guard BEFORE INSERT OR UPDATE ON public.professional_profiles FOR EACH ROW EXECUTE FUNCTION public.enforce_professional_credential_guard();


--
-- Name: recording_sessions trg_recording_sessions_immutable_finalized; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_recording_sessions_immutable_finalized BEFORE UPDATE ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION public.enforce_finalized_recording_immutability();


--
-- Name: recording_sessions trg_recording_sessions_sync_tenant_map; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_recording_sessions_sync_tenant_map AFTER INSERT ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION public.sync_recording_session_tenant_map_after_insert();


--
-- Name: recording_sessions trg_recording_sessions_worker_column_guards; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_recording_sessions_worker_column_guards BEFORE UPDATE ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION public.enforce_recording_session_role_column_guards();


--
-- Name: recording_sessions trg_rs_clinician_column_guards; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_rs_clinician_column_guards BEFORE UPDATE ON public.recording_sessions FOR EACH ROW EXECUTE FUNCTION public.enforce_clinician_workflow_column_guards();


--
-- Name: study_asset_versions trg_sav_reject_finalized_session; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_sav_reject_finalized_session BEFORE INSERT OR UPDATE ON public.study_asset_versions FOR EACH ROW EXECUTE FUNCTION public.reject_finalized_p2_asset_mutation();


--
-- Name: stream_assets trg_stream_assets_reject_finalized_session; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_stream_assets_reject_finalized_session BEFORE INSERT OR DELETE OR UPDATE ON public.stream_assets FOR EACH ROW EXECUTE FUNCTION public.reject_finalized_stream_asset_mutation();


--
-- Name: study_asset_versions trg_study_asset_versions_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_study_asset_versions_immutable BEFORE DELETE OR UPDATE ON public.study_asset_versions FOR EACH ROW EXECUTE FUNCTION public.enforce_study_asset_version_immutability();


--
-- Name: workflow_notifications trg_workflow_notifications_immutable; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_workflow_notifications_immutable BEFORE DELETE OR UPDATE ON public.workflow_notifications FOR EACH ROW EXECUTE FUNCTION public.enforce_workflow_notification_immutability();


--
-- Name: patient_user_links trg_z_patient_user_links_require_verification; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER trg_z_patient_user_links_require_verification BEFORE INSERT OR UPDATE ON public.patient_user_links FOR EACH ROW EXECUTE FUNCTION public.enforce_patient_user_link_verification();


--
-- Name: asset_mapping_decisions asset_mapping_decisions_asset_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset_mapping_decisions
    ADD CONSTRAINT asset_mapping_decisions_asset_version_id_fkey FOREIGN KEY (asset_version_id) REFERENCES public.study_asset_versions(asset_version_id) ON DELETE RESTRICT;


--
-- Name: asset_mapping_decisions asset_mapping_decisions_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset_mapping_decisions
    ADD CONSTRAINT asset_mapping_decisions_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: asset_mapping_decisions asset_mapping_decisions_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset_mapping_decisions
    ADD CONSTRAINT asset_mapping_decisions_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: clinical_reports clinical_reports_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT clinical_reports_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id) ON DELETE RESTRICT;


--
-- Name: clinical_reports clinical_reports_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT clinical_reports_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: clinical_reports clinical_reports_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT clinical_reports_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: clinical_review_events clinical_review_events_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_review_events
    ADD CONSTRAINT clinical_review_events_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: clinical_review_events clinical_review_events_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_review_events
    ADD CONSTRAINT clinical_review_events_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: asset_mapping_decisions fk_amd_session_asset_version; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.asset_mapping_decisions
    ADD CONSTRAINT fk_amd_session_asset_version FOREIGN KEY (session_id, asset_version_id) REFERENCES public.study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT;


--
-- Name: clinical_reports fk_cr_session_patient; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT fk_cr_session_patient FOREIGN KEY (session_id, patient_id) REFERENCES public.recording_sessions(session_id, patient_id) ON DELETE RESTRICT;


--
-- Name: clinical_reports fk_cr_session_run; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT fk_cr_session_run FOREIGN KEY (session_id, prediction_run_id) REFERENCES public.prediction_runs(session_id, run_id) ON DELETE RESTRICT;


--
-- Name: clinical_reports fk_cr_session_supersedes; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_reports
    ADD CONSTRAINT fk_cr_session_supersedes FOREIGN KEY (session_id, supersedes_report_id) REFERENCES public.clinical_reports(session_id, report_id) ON DELETE RESTRICT;


--
-- Name: clinical_review_events fk_cre_session_report; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.clinical_review_events
    ADD CONSTRAINT fk_cre_session_report FOREIGN KEY (session_id, report_id) REFERENCES public.clinical_reports(session_id, report_id) ON DELETE RESTRICT;


--
-- Name: notification_delivery_attempts fk_nda_tenant_notification; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_delivery_attempts
    ADD CONSTRAINT fk_nda_tenant_notification FOREIGN KEY (tenant_id, notification_id) REFERENCES public.workflow_notifications(tenant_id, notification_id) ON DELETE RESTRICT;


--
-- Name: notification_outbox fk_outbox_tenant_notification; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_outbox
    ADD CONSTRAINT fk_outbox_tenant_notification FOREIGN KEY (tenant_id, notification_id) REFERENCES public.workflow_notifications(tenant_id, notification_id) ON DELETE RESTRICT;


--
-- Name: prediction_run_asset_inputs fk_prai_session_asset_version; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_run_asset_inputs
    ADD CONSTRAINT fk_prai_session_asset_version FOREIGN KEY (session_id, asset_version_id) REFERENCES public.study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT;


--
-- Name: prediction_run_asset_inputs fk_prai_session_run; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_run_asset_inputs
    ADD CONSTRAINT fk_prai_session_run FOREIGN KEY (session_id, run_id) REFERENCES public.prediction_runs(session_id, run_id) ON DELETE CASCADE;


--
-- Name: prediction_runs fk_prediction_runs_session_quality; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_runs
    ADD CONSTRAINT fk_prediction_runs_session_quality FOREIGN KEY (session_id, quality_assessment_id) REFERENCES public.signal_quality_assessments(session_id, qc_id) ON DELETE CASCADE;


--
-- Name: study_asset_versions fk_sav_session_source_version; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT fk_sav_session_source_version FOREIGN KEY (session_id, source_asset_version_id) REFERENCES public.study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT;


--
-- Name: study_asset_versions fk_sav_session_supersedes_version; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT fk_sav_session_supersedes_version FOREIGN KEY (session_id, supersedes_version_id) REFERENCES public.study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT;


--
-- Name: workflow_notifications fk_wn_session_report; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workflow_notifications
    ADD CONSTRAINT fk_wn_session_report FOREIGN KEY (session_id, report_id) REFERENCES public.clinical_reports(session_id, report_id) ON DELETE RESTRICT;


--
-- Name: notification_delivery_attempts notification_delivery_attempts_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_delivery_attempts
    ADD CONSTRAINT notification_delivery_attempts_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: notification_outbox notification_outbox_recipient_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_outbox
    ADD CONSTRAINT notification_outbox_recipient_user_id_fkey FOREIGN KEY (recipient_user_id) REFERENCES public.users(user_id) ON DELETE SET NULL;


--
-- Name: notification_outbox notification_outbox_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notification_outbox
    ADD CONSTRAINT notification_outbox_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: patient_allergies patient_allergies_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_allergies
    ADD CONSTRAINT patient_allergies_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id);


--
-- Name: patient_allergies patient_allergies_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_allergies
    ADD CONSTRAINT patient_allergies_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: patient_care_assignments patient_care_assignments_clinician_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_care_assignments
    ADD CONSTRAINT patient_care_assignments_clinician_user_id_fkey FOREIGN KEY (clinician_user_id) REFERENCES public.users(user_id);


--
-- Name: patient_care_assignments patient_care_assignments_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_care_assignments
    ADD CONSTRAINT patient_care_assignments_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id);


--
-- Name: patient_care_assignments patient_care_assignments_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_care_assignments
    ADD CONSTRAINT patient_care_assignments_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: patient_clinical_context patient_clinical_context_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_clinical_context
    ADD CONSTRAINT patient_clinical_context_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id);


--
-- Name: patient_clinical_context patient_clinical_context_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_clinical_context
    ADD CONSTRAINT patient_clinical_context_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: patient_consent_events patient_consent_events_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_consent_events
    ADD CONSTRAINT patient_consent_events_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id) ON DELETE RESTRICT;


--
-- Name: patient_consent_events patient_consent_events_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_consent_events
    ADD CONSTRAINT patient_consent_events_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: patient_consent_events patient_consent_events_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_consent_events
    ADD CONSTRAINT patient_consent_events_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(user_id) ON DELETE RESTRICT;


--
-- Name: patient_contacts patient_contacts_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_contacts
    ADD CONSTRAINT patient_contacts_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id);


--
-- Name: patient_contacts patient_contacts_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_contacts
    ADD CONSTRAINT patient_contacts_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: patient_medications patient_medications_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_medications
    ADD CONSTRAINT patient_medications_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id);


--
-- Name: patient_medications patient_medications_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_medications
    ADD CONSTRAINT patient_medications_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: patient_profiles patient_profiles_merged_into_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_profiles
    ADD CONSTRAINT patient_profiles_merged_into_patient_id_fkey FOREIGN KEY (merged_into_patient_id) REFERENCES public.patients(patient_id);


--
-- Name: patient_profiles patient_profiles_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_profiles
    ADD CONSTRAINT patient_profiles_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id);


--
-- Name: patient_profiles patient_profiles_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_profiles
    ADD CONSTRAINT patient_profiles_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: patient_user_links patient_user_links_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_user_links
    ADD CONSTRAINT patient_user_links_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id) ON DELETE RESTRICT;


--
-- Name: patient_user_links patient_user_links_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_user_links
    ADD CONSTRAINT patient_user_links_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(user_id) ON DELETE CASCADE;


--
-- Name: patient_user_links patient_user_links_verified_by_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patient_user_links
    ADD CONSTRAINT patient_user_links_verified_by_user_id_fkey FOREIGN KEY (verified_by_user_id) REFERENCES public.users(user_id);


--
-- Name: patients patients_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.patients
    ADD CONSTRAINT patients_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: platform_roles platform_roles_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.platform_roles
    ADD CONSTRAINT platform_roles_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(user_id) ON DELETE CASCADE;


--
-- Name: predicted_event_intervals predicted_event_intervals_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.predicted_event_intervals
    ADD CONSTRAINT predicted_event_intervals_run_id_fkey FOREIGN KEY (run_id) REFERENCES public.prediction_runs(run_id) ON DELETE CASCADE;


--
-- Name: prediction_run_asset_inputs prediction_run_asset_inputs_legacy_stream_asset_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_run_asset_inputs
    ADD CONSTRAINT prediction_run_asset_inputs_legacy_stream_asset_id_fkey FOREIGN KEY (legacy_stream_asset_id) REFERENCES public.stream_assets(asset_id) ON DELETE RESTRICT;


--
-- Name: prediction_run_asset_inputs prediction_run_asset_inputs_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_run_asset_inputs
    ADD CONSTRAINT prediction_run_asset_inputs_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: prediction_run_asset_inputs prediction_run_asset_inputs_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_run_asset_inputs
    ADD CONSTRAINT prediction_run_asset_inputs_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: prediction_runs prediction_runs_model_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_runs
    ADD CONSTRAINT prediction_runs_model_version_id_fkey FOREIGN KEY (model_version_id) REFERENCES public.model_versions(model_version_id);


--
-- Name: prediction_runs prediction_runs_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.prediction_runs
    ADD CONSTRAINT prediction_runs_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: professional_profiles professional_profiles_primary_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_profiles
    ADD CONSTRAINT professional_profiles_primary_tenant_id_fkey FOREIGN KEY (primary_tenant_id) REFERENCES public.tenants(tenant_id);


--
-- Name: professional_profiles professional_profiles_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.professional_profiles
    ADD CONSTRAINT professional_profiles_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(user_id);


--
-- Name: recording_sessions recording_sessions_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recording_sessions
    ADD CONSTRAINT recording_sessions_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id) ON DELETE RESTRICT;


--
-- Name: recording_sessions recording_sessions_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.recording_sessions
    ADD CONSTRAINT recording_sessions_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: session_owner_user_map session_owner_user_map_owner_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_owner_user_map
    ADD CONSTRAINT session_owner_user_map_owner_user_id_fkey FOREIGN KEY (owner_user_id) REFERENCES public.users(user_id) ON DELETE RESTRICT;


--
-- Name: session_owner_user_map session_owner_user_map_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_owner_user_map
    ADD CONSTRAINT session_owner_user_map_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: session_reviewer_assignments session_reviewer_assignments_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_reviewer_assignments
    ADD CONSTRAINT session_reviewer_assignments_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: session_tenant_map session_tenant_map_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_tenant_map
    ADD CONSTRAINT session_tenant_map_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: session_tenant_map session_tenant_map_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.session_tenant_map
    ADD CONSTRAINT session_tenant_map_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: signal_quality_assessments signal_quality_assessments_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.signal_quality_assessments
    ADD CONSTRAINT signal_quality_assessments_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: spring_session_attributes spring_session_attributes_fk; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.spring_session_attributes
    ADD CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id) REFERENCES public.spring_session(primary_id) ON DELETE CASCADE;


--
-- Name: stream_assets stream_assets_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.stream_assets
    ADD CONSTRAINT stream_assets_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: study_asset_versions study_asset_versions_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT study_asset_versions_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: study_asset_versions study_asset_versions_source_asset_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT study_asset_versions_source_asset_version_id_fkey FOREIGN KEY (source_asset_version_id) REFERENCES public.study_asset_versions(asset_version_id) ON DELETE RESTRICT;


--
-- Name: study_asset_versions study_asset_versions_supersedes_version_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT study_asset_versions_supersedes_version_id_fkey FOREIGN KEY (supersedes_version_id) REFERENCES public.study_asset_versions(asset_version_id) ON DELETE RESTRICT;


--
-- Name: study_asset_versions study_asset_versions_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.study_asset_versions
    ADD CONSTRAINT study_asset_versions_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: tenant_memberships tenant_memberships_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_memberships
    ADD CONSTRAINT tenant_memberships_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: tenant_memberships tenant_memberships_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_memberships
    ADD CONSTRAINT tenant_memberships_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(user_id) ON DELETE CASCADE;


--
-- Name: tenant_patient_links tenant_patient_links_patient_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_patient_links
    ADD CONSTRAINT tenant_patient_links_patient_id_fkey FOREIGN KEY (patient_id) REFERENCES public.patients(patient_id) ON DELETE RESTRICT;


--
-- Name: tenant_patient_links tenant_patient_links_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.tenant_patient_links
    ADD CONSTRAINT tenant_patient_links_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: workflow_notifications workflow_notifications_recipient_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workflow_notifications
    ADD CONSTRAINT workflow_notifications_recipient_user_id_fkey FOREIGN KEY (recipient_user_id) REFERENCES public.users(user_id) ON DELETE CASCADE;


--
-- Name: workflow_notifications workflow_notifications_session_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workflow_notifications
    ADD CONSTRAINT workflow_notifications_session_id_fkey FOREIGN KEY (session_id) REFERENCES public.recording_sessions(session_id) ON DELETE CASCADE;


--
-- Name: workflow_notifications workflow_notifications_tenant_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.workflow_notifications
    ADD CONSTRAINT workflow_notifications_tenant_id_fkey FOREIGN KEY (tenant_id) REFERENCES public.tenants(tenant_id) ON DELETE RESTRICT;


--
-- Name: asset_mapping_decisions amd_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY amd_insert ON public.asset_mapping_decisions FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_in_active_tenant(session_id) AND public.internal_session_owned_by_actor(session_id) AND (decided_by_subject = public.current_somnisense_actor_subject())));


--
-- Name: asset_mapping_decisions amd_restrictive_tenant; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY amd_restrictive_tenant ON public.asset_mapping_decisions AS RESTRICTIVE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: asset_mapping_decisions amd_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY amd_select ON public.asset_mapping_decisions FOR SELECT USING ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = asset_mapping_decisions.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))))));


--
-- Name: asset_mapping_decisions; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.asset_mapping_decisions ENABLE ROW LEVEL SECURITY;

--
-- Name: audit_logs; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.audit_logs ENABLE ROW LEVEL SECURITY;

--
-- Name: audit_logs audit_logs_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY audit_logs_insert ON public.audit_logs FOR INSERT WITH CHECK (((public.current_somnisense_actor_subject() IS NOT NULL) AND (public.has_somnisense_role('ROLE_gateway_anonymous'::text) OR public.has_somnisense_role('ROLE_auth_resolver'::text) OR public.has_somnisense_role('ROLE_local_dev_provisioner'::text) OR public.has_somnisense_role('ROLE_system_worker'::text) OR public.has_somnisense_role('ROLE_system_recovery'::text) OR public.has_somnisense_role('ROLE_bff_session_store'::text) OR public.has_somnisense_role('ROLE_system_admin'::text) OR public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text) OR public.has_somnisense_role('ROLE_ml_operator'::text) OR public.has_somnisense_role('ROLE_patient'::text))));


--
-- Name: audit_logs audit_logs_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY audit_logs_select ON public.audit_logs FOR SELECT USING (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: clinical_reports; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.clinical_reports ENABLE ROW LEVEL SECURITY;

--
-- Name: clinical_review_events; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.clinical_review_events ENABLE ROW LEVEL SECURITY;

--
-- Name: clinical_reports cr_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY cr_insert ON public.clinical_reports FOR INSERT WITH CHECK ((public.internal_session_in_active_tenant(session_id) AND (created_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject())))))));


--
-- Name: clinical_reports cr_restrictive_tenant; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY cr_restrictive_tenant ON public.clinical_reports AS RESTRICTIVE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: clinical_reports cr_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY cr_select ON public.clinical_reports FOR SELECT USING (((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_owned_by_actor(session_id)) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))) OR ((public.has_somnisense_role('ROLE_patient'::text) OR public.has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (report_status = 'RELEASED'::text) AND (released_at IS NOT NULL) AND (EXISTS ( SELECT 1
   FROM public.patient_user_links pul
  WHERE ((pul.patient_id = clinical_reports.patient_id) AND (pul.user_id = public.current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text) AND public.internal_patient_in_active_tenant(pul.patient_id)))))));


--
-- Name: clinical_reports cr_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY cr_update ON public.clinical_reports FOR UPDATE USING ((public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject())))))) WITH CHECK ((public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = clinical_reports.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))));


--
-- Name: clinical_review_events cre_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY cre_insert ON public.clinical_review_events FOR INSERT WITH CHECK (((actor_subject = public.current_somnisense_actor_subject()) AND public.internal_session_in_active_tenant(session_id) AND ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_owned_by_actor(session_id)) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = clinical_review_events.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))))));


--
-- Name: clinical_review_events cre_restrictive_tenant; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY cre_restrictive_tenant ON public.clinical_review_events AS RESTRICTIVE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: clinical_review_events cre_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY cre_select ON public.clinical_review_events FOR SELECT USING (((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_owned_by_actor(session_id)) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = clinical_review_events.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject())))))));


--
-- Name: inference_resource_leases; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.inference_resource_leases ENABLE ROW LEVEL SECURITY;

--
-- Name: inference_resource_leases inference_resource_leases_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY inference_resource_leases_select ON public.inference_resource_leases FOR SELECT USING ((public.has_somnisense_role('ROLE_system_worker'::text) OR public.has_somnisense_role('ROLE_system_recovery'::text) OR public.has_somnisense_role('ROLE_system_admin'::text)));


--
-- Name: inference_resource_leases inference_resource_leases_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY inference_resource_leases_update ON public.inference_resource_leases FOR UPDATE USING ((public.has_somnisense_role('ROLE_system_worker'::text) OR public.has_somnisense_role('ROLE_system_recovery'::text))) WITH CHECK ((public.has_somnisense_role('ROLE_system_worker'::text) OR public.has_somnisense_role('ROLE_system_recovery'::text)));


--
-- Name: model_versions; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.model_versions ENABLE ROW LEVEL SECURITY;

--
-- Name: model_versions model_versions_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY model_versions_select ON public.model_versions FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text) OR public.has_somnisense_role('ROLE_ml_operator'::text) OR public.has_somnisense_role('ROLE_system_admin'::text) OR public.has_somnisense_role('ROLE_worker_input_reader'::text)));


--
-- Name: notification_delivery_attempts nda_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY nda_insert ON public.notification_delivery_attempts FOR INSERT WITH CHECK (((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)) AND public.internal_notification_owned_by_actor(notification_id)));


--
-- Name: notification_delivery_attempts nda_insert_worker_internal; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY nda_insert_worker_internal ON public.notification_delivery_attempts FOR INSERT WITH CHECK (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_notification_worker'::text)));


--
-- Name: notification_delivery_attempts nda_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY nda_restrictive_tenant_insert ON public.notification_delivery_attempts AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) OR ((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_notification_worker'::text))));


--
-- Name: notification_delivery_attempts nda_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY nda_restrictive_tenant_select ON public.notification_delivery_attempts AS RESTRICTIVE FOR SELECT USING (((tenant_id = public.current_somnisense_tenant_id()) OR ((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_notification_worker'::text))));


--
-- Name: notification_delivery_attempts nda_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY nda_select ON public.notification_delivery_attempts FOR SELECT USING (((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text) OR public.has_somnisense_role('ROLE_patient'::text)) AND (EXISTS ( SELECT 1
   FROM public.workflow_notifications wn
  WHERE ((wn.notification_id = notification_delivery_attempts.notification_id) AND (wn.tenant_id = notification_delivery_attempts.tenant_id))))));


--
-- Name: notification_delivery_attempts nda_select_worker_internal; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY nda_select_worker_internal ON public.notification_delivery_attempts FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_notification_worker'::text)));


--
-- Name: notification_delivery_attempts; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.notification_delivery_attempts ENABLE ROW LEVEL SECURITY;

--
-- Name: notification_outbox; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.notification_outbox ENABLE ROW LEVEL SECURITY;

--
-- Name: oauth2_authorized_client; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.oauth2_authorized_client ENABLE ROW LEVEL SECURITY;

--
-- Name: oauth2_authorized_client oauth2_authorized_client_delete; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oauth2_authorized_client_delete ON public.oauth2_authorized_client FOR DELETE USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: oauth2_authorized_client oauth2_authorized_client_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oauth2_authorized_client_insert ON public.oauth2_authorized_client FOR INSERT WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: oauth2_authorized_client oauth2_authorized_client_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oauth2_authorized_client_select ON public.oauth2_authorized_client FOR SELECT USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: oauth2_authorized_client oauth2_authorized_client_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oauth2_authorized_client_update ON public.oauth2_authorized_client FOR UPDATE USING (public.has_somnisense_role('ROLE_bff_session_store'::text)) WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: oidc_provider_sessions; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.oidc_provider_sessions ENABLE ROW LEVEL SECURITY;

--
-- Name: oidc_provider_sessions oidc_provider_sessions_delete; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oidc_provider_sessions_delete ON public.oidc_provider_sessions FOR DELETE USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: oidc_provider_sessions oidc_provider_sessions_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oidc_provider_sessions_insert ON public.oidc_provider_sessions FOR INSERT WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: oidc_provider_sessions oidc_provider_sessions_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oidc_provider_sessions_select ON public.oidc_provider_sessions FOR SELECT USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: oidc_provider_sessions oidc_provider_sessions_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY oidc_provider_sessions_update ON public.oidc_provider_sessions FOR UPDATE USING (public.has_somnisense_role('ROLE_bff_session_store'::text)) WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: notification_outbox outbox_insert_creator; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY outbox_insert_creator ON public.notification_outbox FOR INSERT WITH CHECK (((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)) AND public.internal_notification_owned_by_actor(notification_id)));


--
-- Name: notification_outbox outbox_restrictive_insert_tenant; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY outbox_restrictive_insert_tenant ON public.notification_outbox AS RESTRICTIVE FOR INSERT WITH CHECK ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: notification_outbox outbox_restrictive_select_worker; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY outbox_restrictive_select_worker ON public.notification_outbox AS RESTRICTIVE FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) OR public.has_somnisense_role('ROLE_notification_worker'::text)));


--
-- Name: notification_outbox outbox_restrictive_update_worker; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY outbox_restrictive_update_worker ON public.notification_outbox AS RESTRICTIVE FOR UPDATE USING (public.has_somnisense_role('ROLE_notification_worker'::text)) WITH CHECK (public.has_somnisense_role('ROLE_notification_worker'::text));


--
-- Name: notification_outbox outbox_select_worker; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY outbox_select_worker ON public.notification_outbox FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) OR public.has_somnisense_role('ROLE_notification_worker'::text)));


--
-- Name: notification_outbox outbox_update_worker; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY outbox_update_worker ON public.notification_outbox FOR UPDATE USING (public.has_somnisense_role('ROLE_notification_worker'::text)) WITH CHECK (public.has_somnisense_role('ROLE_notification_worker'::text));


--
-- Name: patient_allergies; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_allergies ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_allergies patient_allergies_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_allergies_insert ON public.patient_allergies FOR INSERT WITH CHECK (((recorded_by_subject = public.current_somnisense_actor_subject()) AND (updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_allergies patient_allergies_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_allergies_restrictive_tenant_insert ON public.patient_allergies AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_allergies patient_allergies_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_allergies_restrictive_tenant_select ON public.patient_allergies AS RESTRICTIVE FOR SELECT USING ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: patient_allergies patient_allergies_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_allergies_restrictive_tenant_update ON public.patient_allergies AS RESTRICTIVE FOR UPDATE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_allergies patient_allergies_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_allergies_select ON public.patient_allergies FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id))));


--
-- Name: patient_allergies patient_allergies_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_allergies_update ON public.patient_allergies FOR UPDATE USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))) WITH CHECK (((updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_care_assignments; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_care_assignments ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_care_assignments patient_care_assignments_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_care_assignments_insert ON public.patient_care_assignments FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (assigned_by_subject = public.current_somnisense_actor_subject())));


--
-- Name: patient_care_assignments patient_care_assignments_migrator_assignment_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_care_assignments_migrator_assignment_select ON public.patient_care_assignments FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = public.current_somnisense_tenant_id()) AND (clinician_user_id = public.current_somnisense_user_id()) AND (assignment_status = 'ACTIVE'::text)));


--
-- Name: patient_care_assignments patient_care_assignments_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_care_assignments_restrictive_tenant_insert ON public.patient_care_assignments AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_care_assignments patient_care_assignments_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_care_assignments_restrictive_tenant_select ON public.patient_care_assignments AS RESTRICTIVE FOR SELECT USING ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: patient_care_assignments patient_care_assignments_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_care_assignments_restrictive_tenant_update ON public.patient_care_assignments AS RESTRICTIVE FOR UPDATE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_care_assignments patient_care_assignments_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_care_assignments_select ON public.patient_care_assignments FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (clinician_user_id = public.current_somnisense_user_id()))));


--
-- Name: patient_care_assignments patient_care_assignments_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_care_assignments_update ON public.patient_care_assignments FOR UPDATE USING (public.has_somnisense_role('ROLE_researcher_analyst'::text)) WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND ((assignment_status <> 'ENDED'::text) OR (ended_by_subject = public.current_somnisense_actor_subject()))));


--
-- Name: patient_clinical_context; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_clinical_context ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_clinical_context patient_clinical_context_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_clinical_context_insert ON public.patient_clinical_context FOR INSERT WITH CHECK (((created_by_subject = public.current_somnisense_actor_subject()) AND (updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_clinical_context patient_clinical_context_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_clinical_context_restrictive_tenant_insert ON public.patient_clinical_context AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_clinical_context patient_clinical_context_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_clinical_context_restrictive_tenant_select ON public.patient_clinical_context AS RESTRICTIVE FOR SELECT USING ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: patient_clinical_context patient_clinical_context_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_clinical_context_restrictive_tenant_update ON public.patient_clinical_context AS RESTRICTIVE FOR UPDATE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_clinical_context patient_clinical_context_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_clinical_context_select ON public.patient_clinical_context FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id))));


--
-- Name: patient_clinical_context patient_clinical_context_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_clinical_context_update ON public.patient_clinical_context FOR UPDATE USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))) WITH CHECK (((updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_consent_events; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_consent_events ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_consent_events patient_consent_events_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_consent_events_insert ON public.patient_consent_events FOR INSERT WITH CHECK ((((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)) AND public.internal_patient_in_active_tenant(patient_id) AND (actor_subject = public.current_somnisense_actor_subject())) OR (public.has_somnisense_role('ROLE_patient'::text) AND (event_type = 'WITHDRAWN'::text) AND (user_id = public.current_somnisense_user_id()) AND (actor_subject = public.current_somnisense_actor_subject()) AND (EXISTS ( SELECT 1
   FROM public.patient_user_links pul
  WHERE ((pul.patient_id = patient_consent_events.patient_id) AND (pul.user_id = public.current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text) AND public.internal_patient_in_active_tenant(pul.patient_id)))))));


--
-- Name: patient_consent_events patient_consent_events_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_consent_events_restrictive_tenant_insert ON public.patient_consent_events AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id IS NOT NULL) AND (tenant_id = public.current_somnisense_tenant_id())));


--
-- Name: patient_consent_events patient_consent_events_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_consent_events_restrictive_tenant_select ON public.patient_consent_events AS RESTRICTIVE FOR SELECT USING ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: patient_consent_events patient_consent_events_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_consent_events_select ON public.patient_consent_events FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text) OR ((public.has_somnisense_role('ROLE_patient'::text) OR public.has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (user_id = public.current_somnisense_user_id()) AND (EXISTS ( SELECT 1
   FROM public.patient_user_links pul
  WHERE ((pul.patient_id = patient_consent_events.patient_id) AND (pul.user_id = public.current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text) AND public.internal_patient_in_active_tenant(pul.patient_id)))))));


--
-- Name: patient_contacts; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_contacts ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_contacts patient_contacts_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_contacts_insert ON public.patient_contacts FOR INSERT WITH CHECK (((created_by_subject = public.current_somnisense_actor_subject()) AND (updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_contacts patient_contacts_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_contacts_restrictive_tenant_insert ON public.patient_contacts AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_contacts patient_contacts_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_contacts_restrictive_tenant_select ON public.patient_contacts AS RESTRICTIVE FOR SELECT USING ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: patient_contacts patient_contacts_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_contacts_restrictive_tenant_update ON public.patient_contacts AS RESTRICTIVE FOR UPDATE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_contacts patient_contacts_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_contacts_select ON public.patient_contacts FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)) OR ((public.has_somnisense_role('ROLE_patient'::text) OR public.has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (EXISTS ( SELECT 1
   FROM public.patient_user_links pul
  WHERE ((pul.patient_id = patient_contacts.patient_id) AND (pul.user_id = public.current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text)))))));


--
-- Name: patient_contacts patient_contacts_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_contacts_update ON public.patient_contacts FOR UPDATE USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))) WITH CHECK (((updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_medications; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_medications ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_medications patient_medications_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_medications_insert ON public.patient_medications FOR INSERT WITH CHECK (((recorded_by_subject = public.current_somnisense_actor_subject()) AND (updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_medications patient_medications_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_medications_restrictive_tenant_insert ON public.patient_medications AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_medications patient_medications_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_medications_restrictive_tenant_select ON public.patient_medications AS RESTRICTIVE FOR SELECT USING ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: patient_medications patient_medications_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_medications_restrictive_tenant_update ON public.patient_medications AS RESTRICTIVE FOR UPDATE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_medications patient_medications_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_medications_select ON public.patient_medications FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id))));


--
-- Name: patient_medications patient_medications_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_medications_update ON public.patient_medications FOR UPDATE USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))) WITH CHECK (((updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_profiles; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_profiles ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_profiles patient_profiles_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_profiles_insert ON public.patient_profiles FOR INSERT WITH CHECK (((created_by_subject = public.current_somnisense_actor_subject()) AND (updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_profiles patient_profiles_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_profiles_restrictive_tenant_insert ON public.patient_profiles AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_profiles patient_profiles_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_profiles_restrictive_tenant_select ON public.patient_profiles AS RESTRICTIVE FOR SELECT USING ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: patient_profiles patient_profiles_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_profiles_restrictive_tenant_update ON public.patient_profiles AS RESTRICTIVE FOR UPDATE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_profiles patient_profiles_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_profiles_select ON public.patient_profiles FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)) OR ((public.has_somnisense_role('ROLE_patient'::text) OR public.has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (EXISTS ( SELECT 1
   FROM public.patient_user_links pul
  WHERE ((pul.patient_id = patient_profiles.patient_id) AND (pul.user_id = public.current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text)))))));


--
-- Name: patient_profiles patient_profiles_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_profiles_update ON public.patient_profiles FOR UPDATE USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))) WITH CHECK (((updated_by_subject = public.current_somnisense_actor_subject()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_clinician_assigned_to_patient(patient_id)))));


--
-- Name: patient_user_links; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patient_user_links ENABLE ROW LEVEL SECURITY;

--
-- Name: patient_user_links patient_user_links_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_user_links_insert ON public.patient_user_links FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_system_admin'::text) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patient_user_links patient_user_links_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_user_links_select ON public.patient_user_links FOR SELECT USING ((((public.has_somnisense_role('ROLE_patient'::text) OR public.has_somnisense_role('ROLE_portal_summary_reader'::text)) AND (user_id = public.current_somnisense_user_id()) AND (link_status = 'ACTIVE'::text) AND public.internal_patient_in_active_tenant(patient_id)) OR (public.internal_patient_in_active_tenant(patient_id) AND (public.has_somnisense_role('ROLE_system_admin'::text) OR public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)))));


--
-- Name: patient_user_links patient_user_links_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patient_user_links_update ON public.patient_user_links FOR UPDATE USING ((public.has_somnisense_role('ROLE_system_admin'::text) AND public.internal_patient_in_active_tenant(patient_id))) WITH CHECK ((public.has_somnisense_role('ROLE_system_admin'::text) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: patients; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.patients ENABLE ROW LEVEL SECURITY;

--
-- Name: patients patients_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patients_insert ON public.patients FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)));


--
-- Name: patients patients_migrator_definer_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patients_migrator_definer_select ON public.patients FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND (pg_trigger_depth() > 0)));


--
-- Name: patients patients_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patients_restrictive_tenant_insert ON public.patients AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id IS NOT NULL) AND (tenant_id = public.current_somnisense_tenant_id())));


--
-- Name: patients patients_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patients_restrictive_tenant_select ON public.patients AS RESTRICTIVE FOR SELECT USING (((tenant_id = public.current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND public.internal_patient_in_active_tenant(patient_id))));


--
-- Name: patients patients_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patients_restrictive_tenant_update ON public.patients AS RESTRICTIVE FOR UPDATE USING (((tenant_id = public.current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND public.internal_patient_in_active_tenant(patient_id)))) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND public.internal_patient_in_active_tenant(patient_id))));


--
-- Name: patients patients_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patients_select ON public.patients FOR SELECT USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text) OR public.has_somnisense_role('ROLE_worker_input_reader'::text) OR public.has_somnisense_role('ROLE_patient_link_resolver'::text) OR (public.has_somnisense_role('ROLE_portal_summary_reader'::text) AND (EXISTS ( SELECT 1
   FROM public.patient_user_links pul
  WHERE ((pul.patient_id = patients.patient_id) AND (pul.user_id = public.current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text)))))));


--
-- Name: patients patients_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY patients_update ON public.patients FOR UPDATE USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text))) WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)));


--
-- Name: platform_roles; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.platform_roles ENABLE ROW LEVEL SECURITY;

--
-- Name: platform_roles platform_roles_delete; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY platform_roles_delete ON public.platform_roles FOR DELETE USING (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: platform_roles platform_roles_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY platform_roles_insert ON public.platform_roles FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_system_admin'::text) OR public.has_somnisense_role('ROLE_local_dev_provisioner'::text)));


--
-- Name: platform_roles platform_roles_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY platform_roles_select ON public.platform_roles FOR SELECT USING ((public.has_somnisense_role('ROLE_system_admin'::text) OR (user_id = public.current_somnisense_user_id()) OR (public.has_somnisense_role('ROLE_auth_resolver'::text) AND (EXISTS ( SELECT 1
   FROM public.users u
  WHERE ((u.user_id = platform_roles.user_id) AND (u.oidc_issuer = public.current_somnisense_auth_issuer()) AND (u.oidc_subject = public.current_somnisense_auth_subject())))))));


--
-- Name: platform_roles platform_roles_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY platform_roles_update ON public.platform_roles FOR UPDATE USING (public.has_somnisense_role('ROLE_system_admin'::text)) WITH CHECK (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: prediction_run_asset_inputs prai_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prai_insert ON public.prediction_run_asset_inputs FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_in_active_tenant(session_id) AND public.internal_session_owned_by_actor(session_id)));


--
-- Name: prediction_run_asset_inputs prai_restrictive_tenant; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prai_restrictive_tenant ON public.prediction_run_asset_inputs AS RESTRICTIVE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: prediction_run_asset_inputs prai_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prai_select ON public.prediction_run_asset_inputs FOR SELECT USING ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_worker'::text) OR public.has_somnisense_role('ROLE_worker_input_reader'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = prediction_run_asset_inputs.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))))));


--
-- Name: predicted_event_intervals; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.predicted_event_intervals ENABLE ROW LEVEL SECURITY;

--
-- Name: predicted_event_intervals predicted_event_intervals_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY predicted_event_intervals_insert ON public.predicted_event_intervals FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_system_worker'::text) AND (EXISTS ( SELECT 1
   FROM public.prediction_runs pr
  WHERE ((pr.run_id = predicted_event_intervals.run_id) AND (pr.job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])))))));


--
-- Name: predicted_event_intervals predicted_event_intervals_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY predicted_event_intervals_select ON public.predicted_event_intervals FOR SELECT USING (((public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)) AND (EXISTS ( SELECT 1
   FROM public.prediction_runs pr
  WHERE (pr.run_id = predicted_event_intervals.run_id)))));


--
-- Name: prediction_run_asset_inputs; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.prediction_run_asset_inputs ENABLE ROW LEVEL SECURITY;

--
-- Name: prediction_runs; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.prediction_runs ENABLE ROW LEVEL SECURITY;

--
-- Name: prediction_runs prediction_runs_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prediction_runs_insert ON public.prediction_runs FOR INSERT WITH CHECK ((public.clinical_session_readable(session_id) AND public.has_somnisense_role('ROLE_researcher_analyst'::text)));


--
-- Name: prediction_runs prediction_runs_recovery_lease_reconcile; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prediction_runs_recovery_lease_reconcile ON public.prediction_runs FOR UPDATE USING ((public.has_somnisense_role('ROLE_system_recovery'::text) AND public.internal_session_in_active_tenant(session_id) AND (lease_expires_at IS NOT NULL) AND (lease_expires_at < clock_timestamp()) AND (job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])))) WITH CHECK ((public.has_somnisense_role('ROLE_system_recovery'::text) AND public.internal_session_in_active_tenant(session_id) AND (((job_status = 'QUEUED'::text) AND (worker_id IS NULL) AND (worker_lease_token IS NULL) AND (claimed_at IS NULL) AND (lease_expires_at IS NULL) AND (heartbeat_at IS NULL)) OR ((job_status = 'FAILED'::text) AND (error_code = ANY (ARRAY['ORPHANED_BY_RESTART'::text, 'WORKER_LEASE_EXPIRED'::text]))))));


--
-- Name: prediction_runs prediction_runs_recovery_lease_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prediction_runs_recovery_lease_select ON public.prediction_runs FOR SELECT USING ((public.has_somnisense_role('ROLE_system_recovery'::text) AND public.internal_session_in_active_tenant(session_id) AND (job_status = 'FAILED'::text) AND (error_code = 'WORKER_LEASE_EXPIRED'::text)));


--
-- Name: prediction_runs prediction_runs_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prediction_runs_select ON public.prediction_runs FOR SELECT USING ((public.clinical_session_readable(session_id) OR (public.has_somnisense_role('ROLE_system_recovery'::text) AND public.internal_session_in_active_tenant(session_id) AND ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])) OR ((job_status = 'FAILED'::text) AND (error_code = 'ORPHANED_BY_RESTART'::text))))));


--
-- Name: prediction_runs prediction_runs_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY prediction_runs_update ON public.prediction_runs FOR UPDATE USING (((public.clinical_session_readable(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_worker'::text))) OR (public.has_somnisense_role('ROLE_system_recovery'::text) AND public.internal_session_in_active_tenant(session_id) AND (job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text]))))) WITH CHECK (((public.clinical_session_readable(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_worker'::text))) OR (public.has_somnisense_role('ROLE_system_recovery'::text) AND public.internal_session_in_active_tenant(session_id) AND (job_status = 'FAILED'::text) AND (error_code = 'ORPHANED_BY_RESTART'::text))));


--
-- Name: professional_profiles; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.professional_profiles ENABLE ROW LEVEL SECURITY;

--
-- Name: professional_profiles professional_profiles_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY professional_profiles_insert ON public.professional_profiles FOR INSERT WITH CHECK (((user_id = public.current_somnisense_user_id()) OR public.has_somnisense_role('ROLE_system_admin'::text)));


--
-- Name: professional_profiles professional_profiles_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY professional_profiles_select ON public.professional_profiles FOR SELECT USING (((user_id = public.current_somnisense_user_id()) OR public.has_somnisense_role('ROLE_system_admin'::text) OR ((primary_tenant_id = public.current_somnisense_tenant_id()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text)))));


--
-- Name: professional_profiles professional_profiles_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY professional_profiles_update ON public.professional_profiles FOR UPDATE USING (((user_id = public.current_somnisense_user_id()) OR public.has_somnisense_role('ROLE_system_admin'::text))) WITH CHECK (((user_id = public.current_somnisense_user_id()) OR public.has_somnisense_role('ROLE_system_admin'::text)));


--
-- Name: recording_sessions; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.recording_sessions ENABLE ROW LEVEL SECURITY;

--
-- Name: recording_sessions recording_sessions_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_insert ON public.recording_sessions FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (owner_subject = public.current_somnisense_actor_subject()) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: recording_sessions recording_sessions_migrator_assignment_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_migrator_assignment_select ON public.recording_sessions FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = public.current_somnisense_tenant_id()) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = recording_sessions.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))));


--
-- Name: recording_sessions recording_sessions_restrictive_tenant_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_restrictive_tenant_insert ON public.recording_sessions AS RESTRICTIVE FOR INSERT WITH CHECK (((tenant_id IS NOT NULL) AND (tenant_id = public.current_somnisense_tenant_id())));


--
-- Name: recording_sessions recording_sessions_restrictive_tenant_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_restrictive_tenant_select ON public.recording_sessions AS RESTRICTIVE FOR SELECT USING (((tenant_id = public.current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND public.internal_session_in_active_tenant(session_id))));


--
-- Name: recording_sessions recording_sessions_restrictive_tenant_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_restrictive_tenant_update ON public.recording_sessions AS RESTRICTIVE FOR UPDATE USING (((tenant_id = public.current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND public.internal_session_in_active_tenant(session_id)))) WITH CHECK (((tenant_id = public.current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND public.internal_session_in_active_tenant(session_id))));


--
-- Name: recording_sessions recording_sessions_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_select ON public.recording_sessions FOR SELECT USING ((((tenant_id = public.current_somnisense_tenant_id()) OR ((tenant_id IS NULL) AND public.internal_session_in_active_tenant(session_id))) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_worker'::text) OR public.has_somnisense_role('ROLE_worker_input_reader'::text) OR (public.has_somnisense_role('ROLE_portal_summary_reader'::text) AND (EXISTS ( SELECT 1
   FROM public.patient_user_links pul
  WHERE ((pul.patient_id = recording_sessions.patient_id) AND (pul.user_id = public.current_somnisense_user_id()) AND (pul.link_status = 'ACTIVE'::text))))) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = recording_sessions.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))))));


--
-- Name: recording_sessions recording_sessions_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_update ON public.recording_sessions FOR UPDATE USING (((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (owner_subject = public.current_somnisense_actor_subject())) OR public.has_somnisense_role('ROLE_system_worker'::text))) WITH CHECK ((((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (owner_subject = public.current_somnisense_actor_subject())) OR public.has_somnisense_role('ROLE_system_worker'::text)) AND public.internal_patient_in_active_tenant(patient_id)));


--
-- Name: recording_sessions recording_sessions_update_clinician_workflow; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY recording_sessions_update_clinician_workflow ON public.recording_sessions FOR UPDATE USING ((public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND public.internal_session_in_active_tenant(session_id) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = recording_sessions.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject())))))) WITH CHECK ((public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = public.current_somnisense_tenant_id()) AND public.internal_patient_in_active_tenant(patient_id) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = recording_sessions.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))));


--
-- Name: study_asset_versions sav_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY sav_insert ON public.study_asset_versions FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_in_active_tenant(session_id) AND public.internal_session_owned_by_actor(session_id) AND (uploaded_by_subject = public.current_somnisense_actor_subject())));


--
-- Name: study_asset_versions sav_restrictive_tenant; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY sav_restrictive_tenant ON public.study_asset_versions AS RESTRICTIVE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: study_asset_versions sav_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY sav_select ON public.study_asset_versions FOR SELECT USING ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_worker_input_reader'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = study_asset_versions.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))))));


--
-- Name: study_asset_versions sav_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY sav_update ON public.study_asset_versions FOR UPDATE USING ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_in_active_tenant(session_id) AND public.internal_session_owned_by_actor(session_id))) WITH CHECK ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_in_active_tenant(session_id) AND public.internal_session_owned_by_actor(session_id)));


--
-- Name: session_owner_user_map; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.session_owner_user_map ENABLE ROW LEVEL SECURITY;

--
-- Name: session_owner_user_map session_owner_user_map_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_owner_user_map_insert ON public.session_owner_user_map FOR INSERT WITH CHECK ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text))));


--
-- Name: session_owner_user_map session_owner_user_map_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_owner_user_map_select ON public.session_owner_user_map FOR SELECT USING ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text))));


--
-- Name: session_reviewer_assignments; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.session_reviewer_assignments ENABLE ROW LEVEL SECURITY;

--
-- Name: session_reviewer_assignments session_reviewer_assignments_delete; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_reviewer_assignments_delete ON public.session_reviewer_assignments FOR DELETE USING ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text))));


--
-- Name: session_reviewer_assignments session_reviewer_assignments_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_reviewer_assignments_insert ON public.session_reviewer_assignments FOR INSERT WITH CHECK ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text))));


--
-- Name: session_reviewer_assignments session_reviewer_assignments_migrator_assignment_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_reviewer_assignments_migrator_assignment_select ON public.session_reviewer_assignments FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (reviewer_subject = public.current_somnisense_actor_subject()) AND public.internal_session_in_active_tenant(session_id)));


--
-- Name: session_reviewer_assignments session_reviewer_assignments_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_reviewer_assignments_select ON public.session_reviewer_assignments FOR SELECT USING ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (reviewer_subject = public.current_somnisense_actor_subject())))));


--
-- Name: session_reviewer_assignments session_reviewer_assignments_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_reviewer_assignments_update ON public.session_reviewer_assignments FOR UPDATE USING ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text)))) WITH CHECK ((public.internal_session_in_active_tenant(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text))));


--
-- Name: session_tenant_map; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.session_tenant_map ENABLE ROW LEVEL SECURITY;

--
-- Name: session_tenant_map session_tenant_map_insert_trigger_only; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_tenant_map_insert_trigger_only ON public.session_tenant_map FOR INSERT WITH CHECK ((CURRENT_USER = 'somnisense_migrator'::name));


--
-- Name: session_tenant_map session_tenant_map_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY session_tenant_map_select ON public.session_tenant_map FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) OR ((tenant_id = public.current_somnisense_tenant_id()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_system_admin'::text)))));


--
-- Name: signal_quality_assessments; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.signal_quality_assessments ENABLE ROW LEVEL SECURITY;

--
-- Name: signal_quality_assessments signal_quality_assessments_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY signal_quality_assessments_insert ON public.signal_quality_assessments FOR INSERT WITH CHECK ((public.clinical_session_readable(session_id) AND public.has_somnisense_role('ROLE_researcher_analyst'::text)));


--
-- Name: signal_quality_assessments signal_quality_assessments_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY signal_quality_assessments_select ON public.signal_quality_assessments FOR SELECT USING ((public.clinical_session_readable(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text))));


--
-- Name: spring_session; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.spring_session ENABLE ROW LEVEL SECURITY;

--
-- Name: spring_session_attributes; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.spring_session_attributes ENABLE ROW LEVEL SECURITY;

--
-- Name: spring_session_attributes spring_session_attributes_delete; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_attributes_delete ON public.spring_session_attributes FOR DELETE USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: spring_session_attributes spring_session_attributes_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_attributes_insert ON public.spring_session_attributes FOR INSERT WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: spring_session_attributes spring_session_attributes_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_attributes_select ON public.spring_session_attributes FOR SELECT USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: spring_session_attributes spring_session_attributes_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_attributes_update ON public.spring_session_attributes FOR UPDATE USING (public.has_somnisense_role('ROLE_bff_session_store'::text)) WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: spring_session spring_session_delete; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_delete ON public.spring_session FOR DELETE USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: spring_session spring_session_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_insert ON public.spring_session FOR INSERT WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: spring_session spring_session_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_select ON public.spring_session FOR SELECT USING (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: spring_session spring_session_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY spring_session_update ON public.spring_session FOR UPDATE USING (public.has_somnisense_role('ROLE_bff_session_store'::text)) WITH CHECK (public.has_somnisense_role('ROLE_bff_session_store'::text));


--
-- Name: stream_assets; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.stream_assets ENABLE ROW LEVEL SECURITY;

--
-- Name: stream_assets stream_assets_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY stream_assets_insert ON public.stream_assets FOR INSERT WITH CHECK ((public.clinical_session_readable(session_id) AND public.has_somnisense_role('ROLE_researcher_analyst'::text)));


--
-- Name: stream_assets stream_assets_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY stream_assets_select ON public.stream_assets FOR SELECT USING ((public.clinical_session_readable(session_id) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text) OR public.has_somnisense_role('ROLE_worker_input_reader'::text))));


--
-- Name: study_asset_versions; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.study_asset_versions ENABLE ROW LEVEL SECURITY;

--
-- Name: tenant_memberships; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.tenant_memberships ENABLE ROW LEVEL SECURITY;

--
-- Name: tenant_memberships tenant_memberships_delete; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_memberships_delete ON public.tenant_memberships FOR DELETE USING (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: tenant_memberships tenant_memberships_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_memberships_insert ON public.tenant_memberships FOR INSERT WITH CHECK ((public.has_somnisense_role('ROLE_system_admin'::text) OR (public.has_somnisense_role('ROLE_local_dev_provisioner'::text) AND (tenant_id = public.current_somnisense_tenant_id()))));


--
-- Name: tenant_memberships tenant_memberships_migrator_clinician_eligibility_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_memberships_migrator_clinician_eligibility_select ON public.tenant_memberships FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (tenant_id = public.current_somnisense_tenant_id()) AND (tenant_role = 'clinician_reviewer'::text) AND (membership_status = 'ACTIVE'::text)));


--
-- Name: tenant_memberships tenant_memberships_migrator_definer_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_memberships_migrator_definer_select ON public.tenant_memberships FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND (pg_trigger_depth() > 0)));


--
-- Name: tenant_memberships tenant_memberships_migrator_release_recipient_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_memberships_migrator_release_recipient_select ON public.tenant_memberships FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = public.current_somnisense_tenant_id()) AND (tenant_role = 'patient'::text) AND (membership_status = 'ACTIVE'::text) AND (EXISTS ( SELECT 1
   FROM ((public.patient_user_links pul
     JOIN public.recording_sessions rs ON ((rs.patient_id = pul.patient_id)))
     JOIN public.session_reviewer_assignments sra ON ((sra.session_id = rs.session_id)))
  WHERE ((pul.user_id = tenant_memberships.user_id) AND (pul.link_status = 'ACTIVE'::text) AND public.internal_patient_in_active_tenant(pul.patient_id) AND (rs.tenant_id = public.current_somnisense_tenant_id()) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))));


--
-- Name: tenant_memberships tenant_memberships_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_memberships_select ON public.tenant_memberships FOR SELECT USING ((public.has_somnisense_role('ROLE_system_admin'::text) OR (user_id = public.current_somnisense_user_id()) OR (public.has_somnisense_role('ROLE_auth_resolver'::text) AND (EXISTS ( SELECT 1
   FROM public.users u
  WHERE ((u.user_id = tenant_memberships.user_id) AND (u.oidc_issuer = public.current_somnisense_auth_issuer()) AND (u.oidc_subject = public.current_somnisense_auth_subject()))))) OR (public.has_somnisense_role('ROLE_local_dev_provisioner'::text) AND (tenant_id = public.current_somnisense_tenant_id()))));


--
-- Name: tenant_memberships tenant_memberships_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_memberships_update ON public.tenant_memberships FOR UPDATE USING (public.has_somnisense_role('ROLE_system_admin'::text)) WITH CHECK (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: tenant_patient_links; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.tenant_patient_links ENABLE ROW LEVEL SECURITY;

--
-- Name: tenant_patient_links tenant_patient_links_insert_trigger_only; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_patient_links_insert_trigger_only ON public.tenant_patient_links FOR INSERT WITH CHECK ((CURRENT_USER = 'somnisense_migrator'::name));


--
-- Name: tenant_patient_links tenant_patient_links_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenant_patient_links_select ON public.tenant_patient_links FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) OR ((tenant_id = public.current_somnisense_tenant_id()) AND (public.has_somnisense_role('ROLE_researcher_analyst'::text) OR public.has_somnisense_role('ROLE_clinician_reviewer'::text) OR public.has_somnisense_role('ROLE_worker_input_reader'::text) OR public.has_somnisense_role('ROLE_patient_link_resolver'::text)))));


--
-- Name: tenants; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.tenants ENABLE ROW LEVEL SECURITY;

--
-- Name: tenants tenants_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenants_insert ON public.tenants FOR INSERT WITH CHECK (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: tenants tenants_migrator_clinician_eligibility_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenants_migrator_clinician_eligibility_select ON public.tenants FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (tenant_id = public.current_somnisense_tenant_id()) AND (tenant_status = 'ACTIVE'::text)));


--
-- Name: tenants tenants_migrator_release_recipient_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenants_migrator_release_recipient_select ON public.tenants FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (tenant_id = public.current_somnisense_tenant_id()) AND (tenant_status = 'ACTIVE'::text)));


--
-- Name: tenants tenants_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenants_select ON public.tenants FOR SELECT USING ((public.has_somnisense_role('ROLE_system_admin'::text) OR (tenant_id = public.current_somnisense_tenant_id()) OR (public.has_somnisense_role('ROLE_system_recovery'::text) AND (tenant_status = 'ACTIVE'::text)) OR (public.has_somnisense_role('ROLE_auth_resolver'::text) AND (EXISTS ( SELECT 1
   FROM (public.tenant_memberships tm
     JOIN public.users u ON ((u.user_id = tm.user_id)))
  WHERE ((tm.tenant_id = tenants.tenant_id) AND (u.oidc_issuer = public.current_somnisense_auth_issuer()) AND (u.oidc_subject = public.current_somnisense_auth_subject())))))));


--
-- Name: tenants tenants_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY tenants_update ON public.tenants FOR UPDATE USING (public.has_somnisense_role('ROLE_system_admin'::text)) WITH CHECK (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: users; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;

--
-- Name: users users_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_insert ON public.users FOR INSERT WITH CHECK (((public.has_somnisense_role('ROLE_auth_resolver'::text) AND (oidc_issuer = public.current_somnisense_auth_issuer()) AND (oidc_subject = public.current_somnisense_auth_subject()) AND (account_status = 'PENDING_ACTIVATION'::text) AND (activated_at IS NULL) AND (suspended_at IS NULL)) OR (public.has_somnisense_role('ROLE_local_dev_provisioner'::text) AND (oidc_issuer = 'somnisense-local-dev'::text) AND (oidc_subject = public.current_somnisense_auth_subject())) OR public.has_somnisense_role('ROLE_system_admin'::text)));


--
-- Name: users users_migrator_clinician_eligibility_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_migrator_clinician_eligibility_select ON public.users FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (account_status = 'ACTIVE'::text)));


--
-- Name: users users_migrator_definer_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_migrator_definer_select ON public.users FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND (pg_trigger_depth() > 0)));


--
-- Name: users users_migrator_oidc_email_sync_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_migrator_oidc_email_sync_select ON public.users FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_auth_resolver'::text) AND (oidc_issuer = public.current_somnisense_auth_issuer()) AND (oidc_subject = public.current_somnisense_auth_subject())));


--
-- Name: users users_migrator_oidc_email_sync_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_migrator_oidc_email_sync_update ON public.users FOR UPDATE USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_auth_resolver'::text) AND (oidc_issuer = public.current_somnisense_auth_issuer()) AND (oidc_subject = public.current_somnisense_auth_subject()))) WITH CHECK (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_auth_resolver'::text) AND (oidc_issuer = public.current_somnisense_auth_issuer()) AND (oidc_subject = public.current_somnisense_auth_subject())));


--
-- Name: users users_migrator_release_recipient_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_migrator_release_recipient_select ON public.users FOR SELECT USING (((CURRENT_USER = 'somnisense_migrator'::name) AND public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (account_status = 'ACTIVE'::text) AND (EXISTS ( SELECT 1
   FROM ((public.patient_user_links pul
     JOIN public.recording_sessions rs ON ((rs.patient_id = pul.patient_id)))
     JOIN public.session_reviewer_assignments sra ON ((sra.session_id = rs.session_id)))
  WHERE ((pul.user_id = users.user_id) AND (pul.link_status = 'ACTIVE'::text) AND public.internal_patient_in_active_tenant(pul.patient_id) AND (rs.tenant_id = public.current_somnisense_tenant_id()) AND (sra.reviewer_subject = public.current_somnisense_actor_subject()))))));


--
-- Name: users users_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_select ON public.users FOR SELECT USING ((public.has_somnisense_role('ROLE_system_admin'::text) OR (user_id = public.current_somnisense_user_id()) OR ((public.has_somnisense_role('ROLE_auth_resolver'::text) OR public.has_somnisense_role('ROLE_local_dev_provisioner'::text)) AND (oidc_issuer = public.current_somnisense_auth_issuer()) AND (oidc_subject = public.current_somnisense_auth_subject()))));


--
-- Name: users users_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY users_update ON public.users FOR UPDATE USING (public.has_somnisense_role('ROLE_system_admin'::text)) WITH CHECK (public.has_somnisense_role('ROLE_system_admin'::text));


--
-- Name: workflow_notifications wn_insert; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY wn_insert ON public.workflow_notifications FOR INSERT WITH CHECK (((created_by_subject = public.current_somnisense_actor_subject()) AND public.internal_session_in_active_tenant(session_id) AND ((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND public.internal_session_owned_by_actor(session_id) AND (recipient_role = 'clinician_reviewer'::text)) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (EXISTS ( SELECT 1
   FROM public.session_reviewer_assignments sra
  WHERE ((sra.session_id = workflow_notifications.session_id) AND (sra.reviewer_subject = public.current_somnisense_actor_subject())))) AND ((recipient_role <> 'patient'::text) OR ((recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id IS NOT NULL) AND (report_id IS NOT NULL) AND (EXISTS ( SELECT 1
   FROM public.clinical_reports cr
  WHERE ((cr.report_id = workflow_notifications.report_id) AND (cr.session_id = workflow_notifications.session_id) AND (cr.report_status = 'RELEASED'::text) AND (cr.released_at IS NOT NULL))))))))));


--
-- Name: workflow_notifications wn_restrictive_tenant; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY wn_restrictive_tenant ON public.workflow_notifications AS RESTRICTIVE USING ((tenant_id = public.current_somnisense_tenant_id())) WITH CHECK ((tenant_id = public.current_somnisense_tenant_id()));


--
-- Name: workflow_notifications wn_select; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY wn_select ON public.workflow_notifications FOR SELECT USING (((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (recipient_role = 'researcher_analyst'::text) AND (recipient_subject = public.current_somnisense_actor_subject())) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (recipient_role = 'clinician_reviewer'::text) AND (recipient_subject = public.current_somnisense_actor_subject())) OR (public.has_somnisense_role('ROLE_patient'::text) AND (recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id = public.current_somnisense_user_id()) AND (recipient_subject = public.current_somnisense_actor_subject()))));


--
-- Name: workflow_notifications wn_select_migrator_internal; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY wn_select_migrator_internal ON public.workflow_notifications FOR SELECT USING ((CURRENT_USER = 'somnisense_migrator'::name));


--
-- Name: workflow_notifications wn_update; Type: POLICY; Schema: public; Owner: -
--

CREATE POLICY wn_update ON public.workflow_notifications FOR UPDATE USING (((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (recipient_role = 'researcher_analyst'::text) AND (recipient_subject = public.current_somnisense_actor_subject())) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (recipient_role = 'clinician_reviewer'::text) AND (recipient_subject = public.current_somnisense_actor_subject())) OR (public.has_somnisense_role('ROLE_patient'::text) AND (recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id = public.current_somnisense_user_id()) AND (recipient_subject = public.current_somnisense_actor_subject())))) WITH CHECK (((public.has_somnisense_role('ROLE_researcher_analyst'::text) AND (recipient_role = 'researcher_analyst'::text) AND (recipient_subject = public.current_somnisense_actor_subject())) OR (public.has_somnisense_role('ROLE_clinician_reviewer'::text) AND (recipient_role = 'clinician_reviewer'::text) AND (recipient_subject = public.current_somnisense_actor_subject())) OR (public.has_somnisense_role('ROLE_patient'::text) AND (recipient_role = 'patient'::text) AND (notification_type = 'REPORT_RELEASED'::text) AND (recipient_user_id = public.current_somnisense_user_id()) AND (recipient_subject = public.current_somnisense_actor_subject()))));


--
-- Name: workflow_notifications; Type: ROW SECURITY; Schema: public; Owner: -
--

ALTER TABLE public.workflow_notifications ENABLE ROW LEVEL SECURITY;

--
-- Name: SCHEMA public; Type: ACL; Schema: -; Owner: -
--

GRANT USAGE ON SCHEMA public TO somnisense_app;


--
-- Name: FUNCTION clinical_session_readable(p_session_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.clinical_session_readable(p_session_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.clinical_session_readable(p_session_id uuid) TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_actor_subject(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_actor_subject() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_actor_subject() TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_auth_issuer(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_auth_issuer() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_auth_issuer() TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_auth_subject(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_auth_subject() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_auth_subject() TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_fencing_generation(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_fencing_generation() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_fencing_generation() TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_gpu_lease_token(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_gpu_lease_token() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_gpu_lease_token() TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_tenant_id(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_tenant_id() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_tenant_id() TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_user_id(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_user_id() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_user_id() TO somnisense_app;


--
-- Name: FUNCTION current_somnisense_worker_lease_token(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.current_somnisense_worker_lease_token() FROM PUBLIC;
GRANT ALL ON FUNCTION public.current_somnisense_worker_lease_token() TO somnisense_app;


--
-- Name: FUNCTION enforce_clinical_report_immutability(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_clinical_report_immutability() FROM PUBLIC;


--
-- Name: FUNCTION enforce_clinical_report_initial_status(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_clinical_report_initial_status() FROM PUBLIC;


--
-- Name: FUNCTION enforce_clinician_workflow_column_guards(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_clinician_workflow_column_guards() FROM PUBLIC;


--
-- Name: FUNCTION enforce_inference_lease_monotonicity(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_inference_lease_monotonicity() FROM PUBLIC;


--
-- Name: FUNCTION enforce_notification_outbox_immutability(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_notification_outbox_immutability() FROM PUBLIC;


--
-- Name: FUNCTION enforce_patient_consent_event_invariants(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_patient_consent_event_invariants() FROM PUBLIC;


--
-- Name: FUNCTION enforce_patient_user_link_non_synthetic(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_patient_user_link_non_synthetic() FROM PUBLIC;


--
-- Name: FUNCTION enforce_predicted_event_interval_fencing(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_predicted_event_interval_fencing() FROM PUBLIC;


--
-- Name: FUNCTION enforce_prediction_run_worker_fencing(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_prediction_run_worker_fencing() FROM PUBLIC;


--
-- Name: FUNCTION enforce_recording_session_role_column_guards(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_recording_session_role_column_guards() FROM PUBLIC;


--
-- Name: FUNCTION enforce_workflow_notification_immutability(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.enforce_workflow_notification_immutability() FROM PUBLIC;


--
-- Name: FUNCTION has_somnisense_role(target_role text); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.has_somnisense_role(target_role text) FROM PUBLIC;
GRANT ALL ON FUNCTION public.has_somnisense_role(target_role text) TO somnisense_app;


--
-- Name: FUNCTION internal_clinician_assigned_to_patient(p_patient_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_clinician_assigned_to_patient(p_patient_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_clinician_assigned_to_patient(p_patient_id uuid) TO somnisense_app;


--
-- Name: FUNCTION internal_clinician_eligible_in_tenant(p_tenant_id uuid, p_user_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_clinician_eligible_in_tenant(p_tenant_id uuid, p_user_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_clinician_eligible_in_tenant(p_tenant_id uuid, p_user_id uuid) TO somnisense_app;


--
-- Name: FUNCTION internal_find_notification_id_by_idem(p_idempotency_key text); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_find_notification_id_by_idem(p_idempotency_key text) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_find_notification_id_by_idem(p_idempotency_key text) TO somnisense_app;


--
-- Name: FUNCTION internal_notification_owned_by_actor(p_notification_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_notification_owned_by_actor(p_notification_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_notification_owned_by_actor(p_notification_id uuid) TO somnisense_app;


--
-- Name: FUNCTION internal_patient_in_active_tenant(p_patient_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_patient_in_active_tenant(p_patient_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_patient_in_active_tenant(p_patient_id uuid) TO somnisense_app;


--
-- Name: FUNCTION internal_record_outbox_delivery_attempt(p_attempt_id uuid, p_outbox_id uuid, p_lease_token uuid, p_delivery_status text, p_provider text, p_provider_ref text, p_error_code text, p_idempotency_key text); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_record_outbox_delivery_attempt(p_attempt_id uuid, p_outbox_id uuid, p_lease_token uuid, p_delivery_status text, p_provider text, p_provider_ref text, p_error_code text, p_idempotency_key text) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_record_outbox_delivery_attempt(p_attempt_id uuid, p_outbox_id uuid, p_lease_token uuid, p_delivery_status text, p_provider text, p_provider_ref text, p_error_code text, p_idempotency_key text) TO somnisense_app;


--
-- Name: FUNCTION internal_resolve_released_patient_recipient(p_patient_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_resolve_released_patient_recipient(p_patient_id uuid) FROM PUBLIC;


--
-- Name: FUNCTION internal_resolve_released_patient_recipient(p_patient_id uuid, p_session_id uuid, p_report_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_resolve_released_patient_recipient(p_patient_id uuid, p_session_id uuid, p_report_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_resolve_released_patient_recipient(p_patient_id uuid, p_session_id uuid, p_report_id uuid) TO somnisense_app;


--
-- Name: FUNCTION internal_session_in_active_tenant(p_session_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_session_in_active_tenant(p_session_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_session_in_active_tenant(p_session_id uuid) TO somnisense_app;


--
-- Name: FUNCTION internal_session_owned_by_actor(p_session_id uuid); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_session_owned_by_actor(p_session_id uuid) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_session_owned_by_actor(p_session_id uuid) TO somnisense_app;


--
-- Name: FUNCTION internal_sync_oidc_email_verification(p_issuer text, p_subject text, p_email text, p_email_verified boolean); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.internal_sync_oidc_email_verification(p_issuer text, p_subject text, p_email text, p_email_verified boolean) FROM PUBLIC;
GRANT ALL ON FUNCTION public.internal_sync_oidc_email_verification(p_issuer text, p_subject text, p_email text, p_email_verified boolean) TO somnisense_app;


--
-- Name: FUNCTION reject_clinical_review_event_mutation(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.reject_clinical_review_event_mutation() FROM PUBLIC;


--
-- Name: FUNCTION reject_finalized_p2_asset_mutation(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.reject_finalized_p2_asset_mutation() FROM PUBLIC;


--
-- Name: FUNCTION reject_notification_delivery_mutation(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.reject_notification_delivery_mutation() FROM PUBLIC;


--
-- Name: FUNCTION reject_patient_consent_mutation(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.reject_patient_consent_mutation() FROM PUBLIC;


--
-- Name: FUNCTION reject_prediction_run_asset_input_mutation(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.reject_prediction_run_asset_input_mutation() FROM PUBLIC;


--
-- Name: FUNCTION sync_patient_tenant_link_after_insert(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.sync_patient_tenant_link_after_insert() FROM PUBLIC;


--
-- Name: FUNCTION sync_recording_session_tenant_map_after_insert(); Type: ACL; Schema: public; Owner: -
--

REVOKE ALL ON FUNCTION public.sync_recording_session_tenant_map_after_insert() FROM PUBLIC;


--
-- Name: TABLE asset_mapping_decisions; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.asset_mapping_decisions TO somnisense_app;


--
-- Name: TABLE audit_logs; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.audit_logs TO somnisense_app;


--
-- Name: SEQUENCE audit_logs_audit_id_seq; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,USAGE ON SEQUENCE public.audit_logs_audit_id_seq TO somnisense_app;


--
-- Name: TABLE clinical_reports; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.clinical_reports TO somnisense_app;


--
-- Name: TABLE clinical_review_events; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.clinical_review_events TO somnisense_app;


--
-- Name: TABLE inference_resource_leases; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,UPDATE ON TABLE public.inference_resource_leases TO somnisense_app;


--
-- Name: TABLE model_versions; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT ON TABLE public.model_versions TO somnisense_app;


--
-- Name: TABLE notification_delivery_attempts; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.notification_delivery_attempts TO somnisense_app;


--
-- Name: TABLE notification_outbox; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.notification_outbox TO somnisense_app;


--
-- Name: TABLE oauth2_authorized_client; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE public.oauth2_authorized_client TO somnisense_app;


--
-- Name: TABLE oidc_provider_sessions; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE public.oidc_provider_sessions TO somnisense_app;


--
-- Name: TABLE patient_allergies; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patient_allergies TO somnisense_app;


--
-- Name: TABLE patient_care_assignments; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patient_care_assignments TO somnisense_app;


--
-- Name: TABLE patient_clinical_context; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patient_clinical_context TO somnisense_app;


--
-- Name: TABLE patient_consent_events; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.patient_consent_events TO somnisense_app;


--
-- Name: TABLE patient_contacts; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patient_contacts TO somnisense_app;


--
-- Name: TABLE patient_medications; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patient_medications TO somnisense_app;


--
-- Name: TABLE patient_profiles; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patient_profiles TO somnisense_app;


--
-- Name: TABLE patient_user_links; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patient_user_links TO somnisense_app;


--
-- Name: TABLE patients; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.patients TO somnisense_app;


--
-- Name: TABLE platform_roles; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE public.platform_roles TO somnisense_app;


--
-- Name: TABLE predicted_event_intervals; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.predicted_event_intervals TO somnisense_app;


--
-- Name: TABLE prediction_run_asset_inputs; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.prediction_run_asset_inputs TO somnisense_app;


--
-- Name: TABLE prediction_runs; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.prediction_runs TO somnisense_app;


--
-- Name: TABLE professional_profiles; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.professional_profiles TO somnisense_app;


--
-- Name: TABLE recording_sessions; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.recording_sessions TO somnisense_app;


--
-- Name: TABLE session_owner_user_map; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.session_owner_user_map TO somnisense_app;


--
-- Name: TABLE session_reviewer_assignments; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE public.session_reviewer_assignments TO somnisense_app;


--
-- Name: TABLE session_tenant_map; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT ON TABLE public.session_tenant_map TO somnisense_app;


--
-- Name: TABLE signal_quality_assessments; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.signal_quality_assessments TO somnisense_app;


--
-- Name: TABLE spring_session; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE public.spring_session TO somnisense_app;


--
-- Name: TABLE spring_session_attributes; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE public.spring_session_attributes TO somnisense_app;


--
-- Name: TABLE stream_assets; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT ON TABLE public.stream_assets TO somnisense_app;


--
-- Name: TABLE study_asset_versions; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.study_asset_versions TO somnisense_app;


--
-- Name: TABLE tenant_memberships; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE public.tenant_memberships TO somnisense_app;


--
-- Name: TABLE tenant_patient_links; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT ON TABLE public.tenant_patient_links TO somnisense_app;


--
-- Name: TABLE tenants; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.tenants TO somnisense_app;


--
-- Name: TABLE users; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.users TO somnisense_app;


--
-- Name: TABLE workflow_notifications; Type: ACL; Schema: public; Owner: -
--

GRANT SELECT,INSERT,UPDATE ON TABLE public.workflow_notifications TO somnisense_app;


--
-- PostgreSQL database dump complete
--

\unrestrict imqKBt1R8vMzSKo0Lv2u6isUn9vTqq0iPxvnhGpmulbFrtT3oj8AA0DnPNHq64R

