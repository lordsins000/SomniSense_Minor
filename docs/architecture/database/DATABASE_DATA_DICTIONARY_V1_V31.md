# SOMNISENSE ADVANCED — Complete Database Data Dictionary (`V1`–`V31`)

- **Tables:** `38` | **Columns:** `500` | **RLS Forced:** `38/38` | **Indexes:** `131` | **Triggers:** `30`
- Auto-generated directly from live PostgreSQL 19.0 catalog after sequential `V1`–`V31` migration.

## `asset_mapping_decisions`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `decision_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `session_id` | `uuid` | NO | — |
| 4 | `asset_version_id` | `uuid` | NO | — |
| 5 | `prior_stream_kind` | `text` | YES | — |
| 6 | `assigned_stream_kind` | `text` | NO | — |
| 7 | `timestamp_column` | `text` | YES | — |
| 8 | `measurement_column` | `text` | YES | — |
| 9 | `timezone_override` | `text` | YES | — |
| 10 | `decision_source` | `text` | NO | — |
| 11 | `rationale` | `text` | YES | — |
| 12 | `decided_by_subject` | `text` | NO | — |
| 13 | `decided_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `asset_mapping_decisions_assigned_stream_kind_check` (`c`): `CHECK ((assigned_stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))`
- `asset_mapping_decisions_decided_by_subject_check` (`c`): `CHECK (((char_length(decided_by_subject) >= 1) AND (char_length(decided_by_subject) <= 255)))`
- `asset_mapping_decisions_decision_source_check` (`c`): `CHECK ((decision_source = ANY (ARRAY['AUTO_DETECTED'::text, 'USER_CONFIRMED'::text, 'USER_CORRECTED'::text])))`
- `asset_mapping_decisions_measurement_column_check` (`c`): `CHECK (((measurement_column IS NULL) OR (char_length(measurement_column) <= 128)))`
- `asset_mapping_decisions_rationale_check` (`c`): `CHECK (((rationale IS NULL) OR (char_length(rationale) <= 500)))`
- `asset_mapping_decisions_timestamp_column_check` (`c`): `CHECK (((timestamp_column IS NULL) OR (char_length(timestamp_column) <= 128)))`
- `asset_mapping_decisions_timezone_override_check` (`c`): `CHECK (((timezone_override IS NULL) OR (char_length(timezone_override) <= 64)))`
- `asset_mapping_decisions_asset_version_id_fkey` (`f`): `FOREIGN KEY (asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT`
- `asset_mapping_decisions_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `asset_mapping_decisions_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `fk_amd_session_asset_version` (`f`): `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT`
- `asset_mapping_decisions_asset_version_id_not_null` (`n`): `NOT NULL asset_version_id`
- `asset_mapping_decisions_assigned_stream_kind_not_null` (`n`): `NOT NULL assigned_stream_kind`
- `asset_mapping_decisions_decided_at_not_null` (`n`): `NOT NULL decided_at`
- `asset_mapping_decisions_decided_by_subject_not_null` (`n`): `NOT NULL decided_by_subject`
- `asset_mapping_decisions_decision_id_not_null` (`n`): `NOT NULL decision_id`
- `asset_mapping_decisions_decision_source_not_null` (`n`): `NOT NULL decision_source`
- `asset_mapping_decisions_session_id_not_null` (`n`): `NOT NULL session_id`
- `asset_mapping_decisions_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `asset_mapping_decisions_pkey` (`p`): `PRIMARY KEY (decision_id)`

**Indexes:**

- `asset_mapping_decisions_pkey`: `CREATE UNIQUE INDEX asset_mapping_decisions_pkey ON public.asset_mapping_decisions USING btree (decision_id)`
- `idx_amd_asset_version`: `CREATE INDEX idx_amd_asset_version ON public.asset_mapping_decisions USING btree (asset_version_id, decided_at DESC)`
- `idx_amd_session`: `CREATE INDEX idx_amd_session ON public.asset_mapping_decisions USING btree (session_id, decided_at DESC)`

## `audit_logs`

- **Sensitivity:** Immutable Audit Ledger
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Append-only ledger (UPDATE/DELETE blocked by trigger)

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `audit_id` | `bigint` | NO | `nextval('audit_logs_audit_id_seq'::regclass)` |
| 2 | `actor_subject` | `text` | NO | — |
| 3 | `actor_role` | `text` | NO | — |
| 4 | `action_type` | `text` | NO | — |
| 5 | `target_resource` | `text` | NO | — |
| 6 | `request_id` | `uuid` | NO | — |
| 7 | `outcome` | `text` | NO | — |
| 8 | `occurred_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `audit_logs_outcome_check` (`c`): `CHECK ((outcome = ANY (ARRAY['ALLOW'::text, 'DENY'::text, 'ERROR'::text])))`
- `audit_logs_action_type_not_null` (`n`): `NOT NULL action_type`
- `audit_logs_actor_role_not_null` (`n`): `NOT NULL actor_role`
- `audit_logs_actor_subject_not_null` (`n`): `NOT NULL actor_subject`
- `audit_logs_audit_id_not_null` (`n`): `NOT NULL audit_id`
- `audit_logs_occurred_at_not_null` (`n`): `NOT NULL occurred_at`
- `audit_logs_outcome_not_null` (`n`): `NOT NULL outcome`
- `audit_logs_request_id_not_null` (`n`): `NOT NULL request_id`
- `audit_logs_target_resource_not_null` (`n`): `NOT NULL target_resource`
- `audit_logs_pkey` (`p`): `PRIMARY KEY (audit_id)`

**Indexes:**

- `audit_logs_pkey`: `CREATE UNIQUE INDEX audit_logs_pkey ON public.audit_logs USING btree (audit_id)`
- `idx_audit_logs_actor_action`: `CREATE INDEX idx_audit_logs_actor_action ON public.audit_logs USING btree (actor_subject, action_type)`
- `idx_audit_logs_occurred`: `CREATE INDEX idx_audit_logs_occurred ON public.audit_logs USING btree (occurred_at DESC)`

## `clinical_reports`

- **Sensitivity:** Clinical Workflow / Restricted Comms
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Immutable after approval/creation (trigger enforced); access audited

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `report_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `session_id` | `uuid` | NO | — |
| 4 | `patient_id` | `uuid` | NO | — |
| 5 | `prediction_run_id` | `uuid` | YES | — |
| 6 | `version_number` | `integer` | NO | — |
| 7 | `supersedes_report_id` | `uuid` | YES | — |
| 8 | `report_status` | `text` | NO | `'DRAFT'::text` |
| 9 | `is_current_version` | `boolean` | NO | `true` |
| 10 | `version_lock` | `integer` | NO | `0` |
| 11 | `model_tag` | `text` | YES | — |
| 12 | `model_bundle_sha256` | `character(64)` | YES | — |
| 13 | `input_snapshot_sha256` | `character(64)` | YES | — |
| 14 | `asset_snapshot_json` | `jsonb` | NO | `'[]'::jsonb` |
| 15 | `ai_output_snapshot_json` | `jsonb` | YES | — |
| 16 | `report_title` | `text` | NO | — |
| 17 | `clinical_indication` | `text` | YES | — |
| 18 | `study_findings_notes` | `text` | YES | — |
| 19 | `clinician_conclusion` | `text` | YES | — |
| 20 | `recommendations` | `text` | YES | — |
| 21 | `patient_facing_summary` | `text` | YES | — |
| 22 | `ai_review_disposition` | `text` | YES | — |
| 23 | `created_by_subject` | `text` | NO | — |
| 24 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 25 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 26 | `updated_by_subject` | `text` | YES | — |
| 27 | `approved_by_subject` | `text` | YES | — |
| 28 | `approved_at` | `timestamp with time zone` | YES | — |
| 29 | `approval_attestation` | `text` | YES | — |
| 30 | `rejected_by_subject` | `text` | YES | — |
| 31 | `rejected_at` | `timestamp with time zone` | YES | — |
| 32 | `rejection_reason` | `text` | YES | — |
| 33 | `released_by_subject` | `text` | YES | — |
| 34 | `released_at` | `timestamp with time zone` | YES | — |
| 35 | `report_sha256` | `character(64)` | YES | — |
| 36 | `pdf_storage_uri` | `text` | YES | — |
| 37 | `pdf_sha256` | `character(64)` | YES | — |
| 38 | `pdf_byte_size` | `bigint` | YES | — |
| 39 | `patient_pdf_storage_uri` | `text` | YES | — |
| 40 | `patient_pdf_sha256` | `character(64)` | YES | — |
| 41 | `patient_pdf_byte_size` | `bigint` | YES | — |

**Constraints:**

- `chk_cr_approved_fields` (`c`): `CHECK (((report_status <> ALL (ARRAY['APPROVED'::text, 'RELEASED'::text])) OR ((approved_by_subject IS NOT NULL) AND (approved_at IS NOT NULL) AND (report_sha256 IS NOT NULL) AND (clinician_conclusion IS NOT NULL))))`
- `chk_cr_patient_pdf_bytes` (`c`): `CHECK (((patient_pdf_byte_size IS NULL) OR (patient_pdf_byte_size > 0)))`
- `chk_cr_patient_pdf_sha256` (`c`): `CHECK (((patient_pdf_sha256 IS NULL) OR (patient_pdf_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `chk_cr_patient_pdf_uri_len` (`c`): `CHECK (((patient_pdf_storage_uri IS NULL) OR (char_length(patient_pdf_storage_uri) <= 512)))`
- `chk_cr_rejected_fields` (`c`): `CHECK (((report_status <> 'REJECTED'::text) OR ((rejected_by_subject IS NOT NULL) AND (rejected_at IS NOT NULL) AND (rejection_reason IS NOT NULL))))`
- `chk_cr_released_fields` (`c`): `CHECK (((report_status <> 'RELEASED'::text) OR ((released_by_subject IS NOT NULL) AND (released_at IS NOT NULL) AND (approved_at IS NOT NULL))))`
- `clinical_reports_ai_review_disposition_check` (`c`): `CHECK (((ai_review_disposition IS NULL) OR (ai_review_disposition = ANY (ARRAY['NO_AI_RUN_AVAILABLE'::text, 'REVIEWED_AGREED'::text, 'REVIEWED_MODIFIED'::text, 'REVIEWED_OVERRIDDEN'::text, 'REVIEWED_INSUFFICIENT_QUALITY'::text]))))`
- `clinical_reports_approval_attestation_check` (`c`): `CHECK (((approval_attestation IS NULL) OR (char_length(approval_attestation) <= 1000)))`
- `clinical_reports_approved_by_subject_check` (`c`): `CHECK (((approved_by_subject IS NULL) OR (char_length(approved_by_subject) <= 255)))`
- `clinical_reports_clinical_indication_check` (`c`): `CHECK (((clinical_indication IS NULL) OR (char_length(clinical_indication) <= 2000)))`
- `clinical_reports_clinician_conclusion_check` (`c`): `CHECK (((clinician_conclusion IS NULL) OR (char_length(clinician_conclusion) <= 4000)))`
- `clinical_reports_created_by_subject_check` (`c`): `CHECK (((char_length(created_by_subject) >= 1) AND (char_length(created_by_subject) <= 255)))`
- `clinical_reports_input_snapshot_sha256_check` (`c`): `CHECK (((input_snapshot_sha256 IS NULL) OR (input_snapshot_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `clinical_reports_model_bundle_sha256_check` (`c`): `CHECK (((model_bundle_sha256 IS NULL) OR (model_bundle_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `clinical_reports_model_tag_check` (`c`): `CHECK (((model_tag IS NULL) OR (char_length(model_tag) <= 128)))`
- `clinical_reports_patient_facing_summary_check` (`c`): `CHECK (((patient_facing_summary IS NULL) OR (char_length(patient_facing_summary) <= 4000)))`
- `clinical_reports_pdf_byte_size_check` (`c`): `CHECK (((pdf_byte_size IS NULL) OR (pdf_byte_size > 0)))`
- `clinical_reports_pdf_sha256_check` (`c`): `CHECK (((pdf_sha256 IS NULL) OR (pdf_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `clinical_reports_pdf_storage_uri_check` (`c`): `CHECK (((pdf_storage_uri IS NULL) OR (char_length(pdf_storage_uri) <= 512)))`
- `clinical_reports_recommendations_check` (`c`): `CHECK (((recommendations IS NULL) OR (char_length(recommendations) <= 4000)))`
- `clinical_reports_rejected_by_subject_check` (`c`): `CHECK (((rejected_by_subject IS NULL) OR (char_length(rejected_by_subject) <= 255)))`
- `clinical_reports_rejection_reason_check` (`c`): `CHECK (((rejection_reason IS NULL) OR (char_length(rejection_reason) <= 2000)))`
- `clinical_reports_released_by_subject_check` (`c`): `CHECK (((released_by_subject IS NULL) OR (char_length(released_by_subject) <= 255)))`
- `clinical_reports_report_sha256_check` (`c`): `CHECK (((report_sha256 IS NULL) OR (report_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `clinical_reports_report_status_check` (`c`): `CHECK ((report_status = ANY (ARRAY['DRAFT'::text, 'UNDER_REVIEW'::text, 'APPROVED'::text, 'REJECTED'::text, 'RELEASED'::text])))`
- `clinical_reports_report_title_check` (`c`): `CHECK (((char_length(report_title) >= 1) AND (char_length(report_title) <= 200)))`
- `clinical_reports_study_findings_notes_check` (`c`): `CHECK (((study_findings_notes IS NULL) OR (char_length(study_findings_notes) <= 8000)))`
- `clinical_reports_updated_by_subject_check` (`c`): `CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255)))`
- `clinical_reports_version_lock_check` (`c`): `CHECK ((version_lock >= 0))`
- `clinical_reports_version_number_check` (`c`): `CHECK ((version_number >= 1))`
- `clinical_reports_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT`
- `clinical_reports_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `clinical_reports_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `fk_cr_session_patient` (`f`): `FOREIGN KEY (session_id, patient_id) REFERENCES recording_sessions(session_id, patient_id) ON DELETE RESTRICT`
- `fk_cr_session_run` (`f`): `FOREIGN KEY (session_id, prediction_run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE RESTRICT`
- `fk_cr_session_supersedes` (`f`): `FOREIGN KEY (session_id, supersedes_report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT`
- `clinical_reports_asset_snapshot_json_not_null` (`n`): `NOT NULL asset_snapshot_json`
- `clinical_reports_created_at_not_null` (`n`): `NOT NULL created_at`
- `clinical_reports_created_by_subject_not_null` (`n`): `NOT NULL created_by_subject`
- `clinical_reports_is_current_version_not_null` (`n`): `NOT NULL is_current_version`
- `clinical_reports_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `clinical_reports_report_id_not_null` (`n`): `NOT NULL report_id`
- `clinical_reports_report_status_not_null` (`n`): `NOT NULL report_status`
- `clinical_reports_report_title_not_null` (`n`): `NOT NULL report_title`
- `clinical_reports_session_id_not_null` (`n`): `NOT NULL session_id`
- `clinical_reports_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `clinical_reports_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `clinical_reports_version_lock_not_null` (`n`): `NOT NULL version_lock`
- `clinical_reports_version_number_not_null` (`n`): `NOT NULL version_number`
- `clinical_reports_pkey` (`p`): `PRIMARY KEY (report_id)`
- `clinical_reports_session_id_report_id_key` (`u`): `UNIQUE (session_id, report_id)`
- `clinical_reports_session_id_version_number_key` (`u`): `UNIQUE (session_id, version_number)`

**Indexes:**

- `clinical_reports_pkey`: `CREATE UNIQUE INDEX clinical_reports_pkey ON public.clinical_reports USING btree (report_id)`
- `clinical_reports_session_id_report_id_key`: `CREATE UNIQUE INDEX clinical_reports_session_id_report_id_key ON public.clinical_reports USING btree (session_id, report_id)`
- `clinical_reports_session_id_version_number_key`: `CREATE UNIQUE INDEX clinical_reports_session_id_version_number_key ON public.clinical_reports USING btree (session_id, version_number)`
- `idx_cr_patient_released`: `CREATE INDEX idx_cr_patient_released ON public.clinical_reports USING btree (tenant_id, patient_id, released_at DESC) WHERE ((report_status = 'RELEASED'::text) AND (released_at IS NOT NULL))`
- `idx_cr_tenant_session`: `CREATE INDEX idx_cr_tenant_session ON public.clinical_reports USING btree (tenant_id, session_id, version_number DESC)`
- `uq_clinical_reports_session_current`: `CREATE UNIQUE INDEX uq_clinical_reports_session_current ON public.clinical_reports USING btree (session_id) WHERE (is_current_version = true)`

## `clinical_review_events`

- **Sensitivity:** Clinical Workflow / Restricted Comms
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Append-only ledger (UPDATE/DELETE blocked by trigger)

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `event_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `session_id` | `uuid` | NO | — |
| 4 | `report_id` | `uuid` | YES | — |
| 5 | `event_type` | `text` | NO | — |
| 6 | `from_status` | `text` | YES | — |
| 7 | `to_status` | `text` | YES | — |
| 8 | `clinical_note` | `text` | YES | — |
| 9 | `actor_subject` | `text` | NO | — |
| 10 | `actor_role` | `text` | NO | — |
| 11 | `request_id` | `uuid` | NO | — |
| 12 | `created_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `clinical_review_events_actor_role_check` (`c`): `CHECK (((char_length(actor_role) >= 1) AND (char_length(actor_role) <= 64)))`
- `clinical_review_events_actor_subject_check` (`c`): `CHECK (((char_length(actor_subject) >= 1) AND (char_length(actor_subject) <= 255)))`
- `clinical_review_events_clinical_note_check` (`c`): `CHECK (((clinical_note IS NULL) OR (char_length(clinical_note) <= 4000)))`
- `clinical_review_events_event_type_check` (`c`): `CHECK ((event_type = ANY (ARRAY['SUBMITTED_FOR_REVIEW'::text, 'REVIEW_STARTED'::text, 'CLINICAL_NOTE'::text, 'RETURNED_FOR_CORRECTION'::text, 'RESUBMITTED'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text, 'REPORT_VERSION_CREATED'::text, 'REPORT_RELEASED'::text, 'REVISION_REQUESTED'::text])))`
- `clinical_review_events_from_status_check` (`c`): `CHECK (((from_status IS NULL) OR (char_length(from_status) <= 64)))`
- `clinical_review_events_to_status_check` (`c`): `CHECK (((to_status IS NULL) OR (char_length(to_status) <= 64)))`
- `clinical_review_events_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `clinical_review_events_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `fk_cre_session_report` (`f`): `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT`
- `clinical_review_events_actor_role_not_null` (`n`): `NOT NULL actor_role`
- `clinical_review_events_actor_subject_not_null` (`n`): `NOT NULL actor_subject`
- `clinical_review_events_created_at_not_null` (`n`): `NOT NULL created_at`
- `clinical_review_events_event_id_not_null` (`n`): `NOT NULL event_id`
- `clinical_review_events_event_type_not_null` (`n`): `NOT NULL event_type`
- `clinical_review_events_request_id_not_null` (`n`): `NOT NULL request_id`
- `clinical_review_events_session_id_not_null` (`n`): `NOT NULL session_id`
- `clinical_review_events_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `clinical_review_events_pkey` (`p`): `PRIMARY KEY (event_id)`

**Indexes:**

- `clinical_review_events_pkey`: `CREATE UNIQUE INDEX clinical_review_events_pkey ON public.clinical_review_events USING btree (event_id)`
- `idx_cre_tenant_session_time`: `CREATE INDEX idx_cre_tenant_session_time ON public.clinical_review_events USING btree (tenant_id, session_id, created_at DESC)`

## `inference_resource_leases`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `resource_key` | `text` | NO | — |
| 2 | `owner_id` | `text` | YES | — |
| 3 | `lease_token` | `uuid` | YES | — |
| 4 | `fencing_generation` | `bigint` | NO | `0` |
| 5 | `acquired_at` | `timestamp with time zone` | YES | — |
| 6 | `heartbeat_at` | `timestamp with time zone` | YES | — |
| 7 | `expires_at` | `timestamp with time zone` | YES | — |

**Constraints:**

- `chk_inference_resource_lease_state` (`c`): `CHECK ((((owner_id IS NULL) AND (lease_token IS NULL) AND (acquired_at IS NULL) AND (heartbeat_at IS NULL) AND (expires_at IS NULL)) OR ((owner_id IS NOT NULL) AND (length(btrim(owner_id)) > 0) AND (lease_token IS NOT NULL) AND (acquired_at IS NOT NULL) AND (heartbeat_at IS NOT NULL) AND (expires_at IS NOT NULL) AND (expires_at >= acquired_at) AND (heartbeat_at >= acquired_at))))`
- `inference_resource_leases_fencing_generation_check` (`c`): `CHECK ((fencing_generation >= 0))`
- `inference_resource_leases_resource_key_check` (`c`): `CHECK ((resource_key = 'primary_cuda_gpu'::text))`
- `inference_resource_leases_fencing_generation_not_null` (`n`): `NOT NULL fencing_generation`
- `inference_resource_leases_resource_key_not_null` (`n`): `NOT NULL resource_key`
- `inference_resource_leases_pkey` (`p`): `PRIMARY KEY (resource_key)`

**Indexes:**

- `inference_resource_leases_pkey`: `CREATE UNIQUE INDEX inference_resource_leases_pkey ON public.inference_resource_leases USING btree (resource_key)`

## `model_versions`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `model_version_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `model_tag` | `text` | NO | — |
| 3 | `architecture` | `text` | NO | — |
| 4 | `calibration_kind` | `text` | NO | — |
| 5 | `bundle_sha256` | `character(64)` | NO | — |
| 6 | `calibrator_sha256` | `character(64)` | YES | — |
| 7 | `manifest_uri` | `text` | NO | — |
| 8 | `active_for_research` | `boolean` | NO | `true` |
| 9 | `created_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `chk_model_versions_logical_manifest_key_only` (`c`): `CHECK (((manifest_uri !~ '^(/|[A-Za-z]:|\\\\|file:|https?:|s3:)'::text) AND (manifest_uri !~ '\.\.'::text)))`
- `model_versions_bundle_sha256_check` (`c`): `CHECK ((bundle_sha256 ~ '^[a-f0-9]{64}$'::text))`
- `model_versions_calibration_kind_check` (`c`): `CHECK ((calibration_kind = ANY (ARRAY['none'::text, 'temperature_only'::text, 'platt'::text, 'isotonic'::text, 'cubic_logit'::text])))`
- `model_versions_calibrator_sha256_check` (`c`): `CHECK (((calibrator_sha256 IS NULL) OR (calibrator_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `model_versions_active_for_research_not_null` (`n`): `NOT NULL active_for_research`
- `model_versions_architecture_not_null` (`n`): `NOT NULL architecture`
- `model_versions_bundle_sha256_not_null` (`n`): `NOT NULL bundle_sha256`
- `model_versions_calibration_kind_not_null` (`n`): `NOT NULL calibration_kind`
- `model_versions_created_at_not_null` (`n`): `NOT NULL created_at`
- `model_versions_manifest_uri_not_null` (`n`): `NOT NULL manifest_uri`
- `model_versions_model_tag_not_null` (`n`): `NOT NULL model_tag`
- `model_versions_model_version_id_not_null` (`n`): `NOT NULL model_version_id`
- `model_versions_pkey` (`p`): `PRIMARY KEY (model_version_id)`
- `model_versions_model_tag_key` (`u`): `UNIQUE (model_tag)`

**Indexes:**

- `model_versions_model_tag_key`: `CREATE UNIQUE INDEX model_versions_model_tag_key ON public.model_versions USING btree (model_tag)`
- `model_versions_pkey`: `CREATE UNIQUE INDEX model_versions_pkey ON public.model_versions USING btree (model_version_id)`

## `notification_delivery_attempts`

- **Sensitivity:** Clinical Workflow / Restricted Comms
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Append-only ledger (UPDATE/DELETE blocked by trigger)

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `attempt_id` | `uuid` | NO | — |
| 2 | `notification_id` | `uuid` | NO | — |
| 3 | `tenant_id` | `uuid` | NO | — |
| 4 | `channel` | `text` | NO | — |
| 5 | `delivery_status` | `text` | NO | — |
| 6 | `provider` | `text` | YES | — |
| 7 | `provider_message_ref` | `text` | YES | — |
| 8 | `error_code` | `text` | YES | — |
| 9 | `idempotency_key` | `text` | YES | — |
| 10 | `attempted_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `notification_delivery_attempts_channel_check` (`c`): `CHECK ((channel = ANY (ARRAY['IN_APP'::text, 'EMAIL'::text])))`
- `notification_delivery_attempts_delivery_status_check` (`c`): `CHECK ((delivery_status = ANY (ARRAY['QUEUED'::text, 'SENT'::text, 'SKIPPED_UNCONFIGURED'::text, 'FAILED'::text, 'BOUNCED'::text])))`
- `notification_delivery_attempts_error_code_check` (`c`): `CHECK (((error_code IS NULL) OR (char_length(error_code) <= 80)))`
- `notification_delivery_attempts_idempotency_key_check` (`c`): `CHECK (((idempotency_key IS NULL) OR ((btrim(idempotency_key) <> ''::text) AND (char_length(idempotency_key) <= 160))))`
- `notification_delivery_attempts_provider_check` (`c`): `CHECK (((provider IS NULL) OR (char_length(provider) <= 64)))`
- `notification_delivery_attempts_provider_message_ref_check` (`c`): `CHECK (((provider_message_ref IS NULL) OR (char_length(provider_message_ref) <= 255)))`
- `fk_nda_tenant_notification` (`f`): `FOREIGN KEY (tenant_id, notification_id) REFERENCES workflow_notifications(tenant_id, notification_id) ON DELETE RESTRICT`
- `notification_delivery_attempts_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `notification_delivery_attempts_attempt_id_not_null` (`n`): `NOT NULL attempt_id`
- `notification_delivery_attempts_attempted_at_not_null` (`n`): `NOT NULL attempted_at`
- `notification_delivery_attempts_channel_not_null` (`n`): `NOT NULL channel`
- `notification_delivery_attempts_delivery_status_not_null` (`n`): `NOT NULL delivery_status`
- `notification_delivery_attempts_notification_id_not_null` (`n`): `NOT NULL notification_id`
- `notification_delivery_attempts_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `notification_delivery_attempts_pkey` (`p`): `PRIMARY KEY (attempt_id)`

**Indexes:**

- `idx_notif_delivery_tenant_notif`: `CREATE INDEX idx_notif_delivery_tenant_notif ON public.notification_delivery_attempts USING btree (tenant_id, notification_id, attempted_at DESC)`
- `notification_delivery_attempts_pkey`: `CREATE UNIQUE INDEX notification_delivery_attempts_pkey ON public.notification_delivery_attempts USING btree (attempt_id)`
- `uq_notif_delivery_tenant_channel_idem`: `CREATE UNIQUE INDEX uq_notif_delivery_tenant_channel_idem ON public.notification_delivery_attempts USING btree (tenant_id, channel, idempotency_key) WHERE (idempotency_key IS NOT NULL)`

## `notification_outbox`

- **Sensitivity:** Clinical Workflow / Restricted Comms
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Worker lease transitions logged without email/PHI; immutable routing trigger

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `outbox_id` | `uuid` | NO | — |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `notification_id` | `uuid` | NO | — |
| 4 | `channel` | `text` | NO | — |
| 5 | `template_code` | `text` | NO | — |
| 6 | `recipient_user_id` | `uuid` | YES | — |
| 7 | `recipient_address` | `text` | YES | — |
| 8 | `idempotency_key` | `text` | YES | — |
| 9 | `status` | `text` | NO | — |
| 10 | `attempt_count` | `integer` | NO | `0` |
| 11 | `max_attempts` | `integer` | NO | `5` |
| 12 | `next_attempt_at` | `timestamp with time zone` | NO | `now()` |
| 13 | `lease_token` | `uuid` | YES | — |
| 14 | `lease_expires_at` | `timestamp with time zone` | YES | — |
| 15 | `last_error_code` | `text` | YES | — |
| 16 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 17 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 18 | `completed_at` | `timestamp with time zone` | YES | — |

**Constraints:**

- `notification_outbox_attempt_count_check` (`c`): `CHECK ((attempt_count >= 0))`
- `notification_outbox_channel_check` (`c`): `CHECK ((channel = 'EMAIL'::text))`
- `notification_outbox_idempotency_key_check` (`c`): `CHECK (((idempotency_key IS NULL) OR ((btrim(idempotency_key) <> ''::text) AND (char_length(idempotency_key) <= 160))))`
- `notification_outbox_last_error_code_check` (`c`): `CHECK (((last_error_code IS NULL) OR (char_length(last_error_code) <= 80)))`
- `notification_outbox_max_attempts_check` (`c`): `CHECK (((max_attempts >= 1) AND (max_attempts <= 20)))`
- `notification_outbox_recipient_address_check` (`c`): `CHECK (((recipient_address IS NULL) OR ((btrim(recipient_address) <> ''::text) AND (char_length(recipient_address) <= 320))))`
- `notification_outbox_status_check` (`c`): `CHECK ((status = ANY (ARRAY['PENDING'::text, 'CLAIMED'::text, 'SENT'::text, 'SKIPPED_UNCONFIGURED'::text, 'RETRY_WAIT'::text, 'DEAD_LETTER'::text])))`
- `notification_outbox_template_code_check` (`c`): `CHECK ((template_code = 'GENERIC_WORKFLOW_UPDATE'::text))`
- `fk_outbox_tenant_notification` (`f`): `FOREIGN KEY (tenant_id, notification_id) REFERENCES workflow_notifications(tenant_id, notification_id) ON DELETE RESTRICT`
- `notification_outbox_recipient_user_id_fkey` (`f`): `FOREIGN KEY (recipient_user_id) REFERENCES users(user_id) ON DELETE SET NULL`
- `notification_outbox_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `notification_outbox_attempt_count_not_null` (`n`): `NOT NULL attempt_count`
- `notification_outbox_channel_not_null` (`n`): `NOT NULL channel`
- `notification_outbox_created_at_not_null` (`n`): `NOT NULL created_at`
- `notification_outbox_max_attempts_not_null` (`n`): `NOT NULL max_attempts`
- `notification_outbox_next_attempt_at_not_null` (`n`): `NOT NULL next_attempt_at`
- `notification_outbox_notification_id_not_null` (`n`): `NOT NULL notification_id`
- `notification_outbox_outbox_id_not_null` (`n`): `NOT NULL outbox_id`
- `notification_outbox_status_not_null` (`n`): `NOT NULL status`
- `notification_outbox_template_code_not_null` (`n`): `NOT NULL template_code`
- `notification_outbox_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `notification_outbox_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `notification_outbox_pkey` (`p`): `PRIMARY KEY (outbox_id)`

**Indexes:**

- `idx_notification_outbox_claimable`: `CREATE INDEX idx_notification_outbox_claimable ON public.notification_outbox USING btree (status, next_attempt_at) WHERE (status = ANY (ARRAY['PENDING'::text, 'RETRY_WAIT'::text]))`
- `idx_notification_outbox_expired_claimed`: `CREATE INDEX idx_notification_outbox_expired_claimed ON public.notification_outbox USING btree (lease_expires_at) WHERE (status = 'CLAIMED'::text)`
- `idx_notification_outbox_tenant_status`: `CREATE INDEX idx_notification_outbox_tenant_status ON public.notification_outbox USING btree (tenant_id, status, created_at DESC)`
- `notification_outbox_pkey`: `CREATE UNIQUE INDEX notification_outbox_pkey ON public.notification_outbox USING btree (outbox_id)`
- `uq_notification_outbox_tenant_channel_idem`: `CREATE UNIQUE INDEX uq_notification_outbox_tenant_channel_idem ON public.notification_outbox USING btree (tenant_id, channel, idempotency_key) WHERE (idempotency_key IS NOT NULL)`

## `oauth2_authorized_client`

- **Sensitivity:** Auth / Session / Identity PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `client_registration_id` | `character varying(100)` | NO | — |
| 2 | `principal_name` | `character varying(512)` | NO | — |
| 3 | `access_token_type` | `character varying(100)` | NO | — |
| 4 | `access_token_value` | `bytea` | NO | — |
| 5 | `access_token_issued_at` | `timestamp with time zone` | NO | — |
| 6 | `access_token_expires_at` | `timestamp with time zone` | NO | — |
| 7 | `access_token_scopes` | `character varying(1000)` | YES | `NULL::character varying` |
| 8 | `refresh_token_value` | `bytea` | YES | — |
| 9 | `refresh_token_issued_at` | `timestamp with time zone` | YES | — |
| 10 | `created_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `oauth2_authorized_client_access_token_expires_at_not_null` (`n`): `NOT NULL access_token_expires_at`
- `oauth2_authorized_client_access_token_issued_at_not_null` (`n`): `NOT NULL access_token_issued_at`
- `oauth2_authorized_client_access_token_type_not_null` (`n`): `NOT NULL access_token_type`
- `oauth2_authorized_client_access_token_value_not_null` (`n`): `NOT NULL access_token_value`
- `oauth2_authorized_client_client_registration_id_not_null` (`n`): `NOT NULL client_registration_id`
- `oauth2_authorized_client_created_at_not_null` (`n`): `NOT NULL created_at`
- `oauth2_authorized_client_principal_name_not_null` (`n`): `NOT NULL principal_name`
- `oauth2_authorized_client_pk` (`p`): `PRIMARY KEY (client_registration_id, principal_name)`

**Indexes:**

- `oauth2_authorized_client_pk`: `CREATE UNIQUE INDEX oauth2_authorized_client_pk ON public.oauth2_authorized_client USING btree (client_registration_id, principal_name)`

## `oidc_provider_sessions`

- **Sensitivity:** Auth / Session / Identity PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `client_session_id` | `character varying(255)` | NO | — |
| 2 | `oidc_issuer` | `character varying(512)` | NO | — |
| 3 | `oidc_subject` | `character varying(255)` | NO | — |
| 4 | `oidc_session_id` | `character varying(255)` | YES | — |
| 5 | `oidc_audiences_json` | `text` | NO | — |
| 6 | `principal_name` | `character varying(512)` | NO | — |
| 7 | `authorities_json` | `text` | NO | — |
| 8 | `id_token_value` | `text` | NO | — |
| 9 | `id_token_issued_at` | `timestamp with time zone` | NO | — |
| 10 | `id_token_expires_at` | `timestamp with time zone` | YES | — |
| 11 | `id_token_claims_json` | `text` | NO | — |
| 12 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 13 | `expires_at` | `timestamp with time zone` | YES | — |

**Constraints:**

- `oidc_provider_sessions_authorities_json_not_null` (`n`): `NOT NULL authorities_json`
- `oidc_provider_sessions_client_session_id_not_null` (`n`): `NOT NULL client_session_id`
- `oidc_provider_sessions_created_at_not_null` (`n`): `NOT NULL created_at`
- `oidc_provider_sessions_id_token_claims_json_not_null` (`n`): `NOT NULL id_token_claims_json`
- `oidc_provider_sessions_id_token_issued_at_not_null` (`n`): `NOT NULL id_token_issued_at`
- `oidc_provider_sessions_id_token_value_not_null` (`n`): `NOT NULL id_token_value`
- `oidc_provider_sessions_oidc_audiences_json_not_null` (`n`): `NOT NULL oidc_audiences_json`
- `oidc_provider_sessions_oidc_issuer_not_null` (`n`): `NOT NULL oidc_issuer`
- `oidc_provider_sessions_oidc_subject_not_null` (`n`): `NOT NULL oidc_subject`
- `oidc_provider_sessions_principal_name_not_null` (`n`): `NOT NULL principal_name`
- `oidc_provider_sessions_pkey` (`p`): `PRIMARY KEY (client_session_id)`

**Indexes:**

- `idx_oidc_provider_sessions_expires_at`: `CREATE INDEX idx_oidc_provider_sessions_expires_at ON public.oidc_provider_sessions USING btree (expires_at)`
- `idx_oidc_provider_sessions_iss_sid`: `CREATE INDEX idx_oidc_provider_sessions_iss_sid ON public.oidc_provider_sessions USING btree (oidc_issuer, oidc_session_id)`
- `idx_oidc_provider_sessions_iss_sub`: `CREATE INDEX idx_oidc_provider_sessions_iss_sub ON public.oidc_provider_sessions USING btree (oidc_issuer, oidc_subject)`
- `idx_oidc_provider_sessions_principal`: `CREATE INDEX idx_oidc_provider_sessions_principal ON public.oidc_provider_sessions USING btree (principal_name)`
- `oidc_provider_sessions_pkey`: `CREATE UNIQUE INDEX oidc_provider_sessions_pkey ON public.oidc_provider_sessions USING btree (client_session_id)`

## `patient_allergies`

- **Sensitivity:** PHI / Restricted PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** All reads/mutations audited via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `allergy_id` | `uuid` | NO | — |
| 2 | `patient_id` | `uuid` | NO | — |
| 3 | `tenant_id` | `uuid` | NO | — |
| 4 | `substance` | `text` | NO | — |
| 5 | `reaction` | `text` | YES | — |
| 6 | `severity` | `text` | NO | `'NOT_RECORDED'::text` |
| 7 | `verification_status` | `text` | NO | `'UNKNOWN'::text` |
| 8 | `source` | `text` | YES | — |
| 9 | `notes` | `text` | YES | — |
| 10 | `recorded_at` | `timestamp with time zone` | NO | `now()` |
| 11 | `recorded_by_subject` | `text` | NO | — |
| 12 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 13 | `updated_by_subject` | `text` | NO | — |

**Constraints:**

- `patient_allergies_notes_check` (`c`): `CHECK (((notes IS NULL) OR (char_length(notes) <= 1000)))`
- `patient_allergies_reaction_check` (`c`): `CHECK (((reaction IS NULL) OR (char_length(reaction) <= 300)))`
- `patient_allergies_severity_check` (`c`): `CHECK ((severity = ANY (ARRAY['MILD'::text, 'MODERATE'::text, 'SEVERE'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_allergies_source_check` (`c`): `CHECK (((source IS NULL) OR (char_length(source) <= 120)))`
- `patient_allergies_substance_check` (`c`): `CHECK (((btrim(substance) <> ''::text) AND (char_length(substance) <= 200)))`
- `patient_allergies_verification_status_check` (`c`): `CHECK ((verification_status = ANY (ARRAY['CONFIRMED'::text, 'SUSPECTED'::text, 'NEGATED'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_allergies_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)`
- `patient_allergies_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `patient_allergies_allergy_id_not_null` (`n`): `NOT NULL allergy_id`
- `patient_allergies_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_allergies_recorded_at_not_null` (`n`): `NOT NULL recorded_at`
- `patient_allergies_recorded_by_subject_not_null` (`n`): `NOT NULL recorded_by_subject`
- `patient_allergies_severity_not_null` (`n`): `NOT NULL severity`
- `patient_allergies_substance_not_null` (`n`): `NOT NULL substance`
- `patient_allergies_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `patient_allergies_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `patient_allergies_updated_by_subject_not_null` (`n`): `NOT NULL updated_by_subject`
- `patient_allergies_verification_status_not_null` (`n`): `NOT NULL verification_status`
- `patient_allergies_pkey` (`p`): `PRIMARY KEY (allergy_id)`

**Indexes:**

- `idx_patient_allergies_tenant_patient`: `CREATE INDEX idx_patient_allergies_tenant_patient ON public.patient_allergies USING btree (tenant_id, patient_id, recorded_at DESC)`
- `patient_allergies_pkey`: `CREATE UNIQUE INDEX patient_allergies_pkey ON public.patient_allergies USING btree (allergy_id)`

## `patient_care_assignments`

- **Sensitivity:** Pseudonymous / Patient Linkage
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `assignment_id` | `uuid` | NO | — |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `patient_id` | `uuid` | NO | — |
| 4 | `clinician_user_id` | `uuid` | NO | — |
| 5 | `assignment_role` | `text` | NO | — |
| 6 | `assignment_status` | `text` | NO | `'ACTIVE'::text` |
| 7 | `assigned_at` | `timestamp with time zone` | NO | `now()` |
| 8 | `assigned_by_subject` | `text` | NO | — |
| 9 | `ended_at` | `timestamp with time zone` | YES | — |
| 10 | `ended_by_subject` | `text` | YES | — |
| 11 | `reason` | `text` | YES | — |
| 12 | `end_reason` | `text` | YES | — |

**Constraints:**

- `chk_patient_care_end_reason_len` (`c`): `CHECK (((end_reason IS NULL) OR (char_length(end_reason) <= 500)))`
- `chk_patient_care_ended_at` (`c`): `CHECK ((((assignment_status = 'ACTIVE'::text) AND (ended_at IS NULL)) OR ((assignment_status = 'ENDED'::text) AND (ended_at IS NOT NULL))))`
- `patient_care_assignments_assignment_role_check` (`c`): `CHECK ((assignment_role = ANY (ARRAY['PRIMARY_DOCTOR'::text, 'ASSIGNED_CLINICIAN'::text, 'REVIEWER'::text, 'CARE_TEAM'::text])))`
- `patient_care_assignments_assignment_status_check` (`c`): `CHECK ((assignment_status = ANY (ARRAY['ACTIVE'::text, 'ENDED'::text])))`
- `patient_care_assignments_reason_check` (`c`): `CHECK (((reason IS NULL) OR (char_length(reason) <= 500)))`
- `patient_care_assignments_clinician_user_id_fkey` (`f`): `FOREIGN KEY (clinician_user_id) REFERENCES users(user_id)`
- `patient_care_assignments_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)`
- `patient_care_assignments_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `patient_care_assignments_assigned_at_not_null` (`n`): `NOT NULL assigned_at`
- `patient_care_assignments_assigned_by_subject_not_null` (`n`): `NOT NULL assigned_by_subject`
- `patient_care_assignments_assignment_id_not_null` (`n`): `NOT NULL assignment_id`
- `patient_care_assignments_assignment_role_not_null` (`n`): `NOT NULL assignment_role`
- `patient_care_assignments_assignment_status_not_null` (`n`): `NOT NULL assignment_status`
- `patient_care_assignments_clinician_user_id_not_null` (`n`): `NOT NULL clinician_user_id`
- `patient_care_assignments_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_care_assignments_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `patient_care_assignments_pkey` (`p`): `PRIMARY KEY (assignment_id)`

**Indexes:**

- `idx_patient_care_tenant_clinician`: `CREATE INDEX idx_patient_care_tenant_clinician ON public.patient_care_assignments USING btree (tenant_id, clinician_user_id, assignment_status)`
- `idx_patient_care_tenant_patient`: `CREATE INDEX idx_patient_care_tenant_patient ON public.patient_care_assignments USING btree (tenant_id, patient_id, assigned_at DESC)`
- `patient_care_assignments_pkey`: `CREATE UNIQUE INDEX patient_care_assignments_pkey ON public.patient_care_assignments USING btree (assignment_id)`
- `uq_patient_care_active_assignment`: `CREATE UNIQUE INDEX uq_patient_care_active_assignment ON public.patient_care_assignments USING btree (tenant_id, patient_id, clinician_user_id, assignment_role) WHERE (assignment_status = 'ACTIVE'::text)`

## `patient_clinical_context`

- **Sensitivity:** PHI / Restricted PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** All reads/mutations audited via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `patient_id` | `uuid` | NO | — |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `existing_conditions` | `text` | YES | — |
| 4 | `previous_diagnoses` | `text` | YES | — |
| 5 | `previous_surgeries` | `text` | YES | — |
| 6 | `cardiovascular_history` | `text` | NO | `'NOT_RECORDED'::text` |
| 7 | `respiratory_history` | `text` | NO | `'NOT_RECORDED'::text` |
| 8 | `diabetes_history` | `text` | NO | `'NOT_RECORDED'::text` |
| 9 | `family_history` | `text` | YES | — |
| 10 | `smoking_history` | `text` | NO | `'NOT_RECORDED'::text` |
| 11 | `alcohol_use_history` | `text` | NO | `'NOT_RECORDED'::text` |
| 12 | `reason_for_study` | `text` | YES | — |
| 13 | `main_sleep_complaints` | `text` | YES | — |
| 14 | `snoring_history` | `text` | NO | `'NOT_RECORDED'::text` |
| 15 | `breathing_interruptions` | `text` | NO | `'NOT_RECORDED'::text` |
| 16 | `daytime_sleepiness` | `text` | NO | `'NOT_RECORDED'::text` |
| 17 | `previous_osa_diagnosis` | `text` | NO | `'NOT_RECORDED'::text` |
| 18 | `previous_sleep_studies` | `text` | NO | `'NOT_RECORDED'::text` |
| 19 | `typical_sleep_duration_minutes` | `integer` | YES | — |
| 20 | `usual_sleep_schedule` | `text` | YES | — |
| 21 | `cpap_bipap_use` | `text` | NO | `'NOT_RECORDED'::text` |
| 22 | `sleep_medication_notes` | `text` | YES | — |
| 23 | `referring_clinician_notes` | `text` | YES | — |
| 24 | `clinician_notes` | `text` | YES | — |
| 25 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 26 | `created_by_subject` | `text` | NO | — |
| 27 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 28 | `updated_by_subject` | `text` | NO | — |

**Constraints:**

- `patient_clinical_context_alcohol_use_history_check` (`c`): `CHECK ((alcohol_use_history = ANY (ARRAY['NONE'::text, 'OCCASIONAL'::text, 'REGULAR'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_breathing_interruptions_check` (`c`): `CHECK ((breathing_interruptions = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_cardiovascular_history_check` (`c`): `CHECK ((cardiovascular_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_clinician_notes_check` (`c`): `CHECK (((clinician_notes IS NULL) OR (char_length(clinician_notes) <= 4000)))`
- `patient_clinical_context_cpap_bipap_use_check` (`c`): `CHECK ((cpap_bipap_use = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_daytime_sleepiness_check` (`c`): `CHECK ((daytime_sleepiness = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_diabetes_history_check` (`c`): `CHECK ((diabetes_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_existing_conditions_check` (`c`): `CHECK (((existing_conditions IS NULL) OR (char_length(existing_conditions) <= 2000)))`
- `patient_clinical_context_family_history_check` (`c`): `CHECK (((family_history IS NULL) OR (char_length(family_history) <= 2000)))`
- `patient_clinical_context_main_sleep_complaints_check` (`c`): `CHECK (((main_sleep_complaints IS NULL) OR (char_length(main_sleep_complaints) <= 2000)))`
- `patient_clinical_context_previous_diagnoses_check` (`c`): `CHECK (((previous_diagnoses IS NULL) OR (char_length(previous_diagnoses) <= 2000)))`
- `patient_clinical_context_previous_osa_diagnosis_check` (`c`): `CHECK ((previous_osa_diagnosis = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_previous_sleep_studies_check` (`c`): `CHECK ((previous_sleep_studies = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_previous_surgeries_check` (`c`): `CHECK (((previous_surgeries IS NULL) OR (char_length(previous_surgeries) <= 2000)))`
- `patient_clinical_context_reason_for_study_check` (`c`): `CHECK (((reason_for_study IS NULL) OR (char_length(reason_for_study) <= 1000)))`
- `patient_clinical_context_referring_clinician_notes_check` (`c`): `CHECK (((referring_clinician_notes IS NULL) OR (char_length(referring_clinician_notes) <= 2000)))`
- `patient_clinical_context_respiratory_history_check` (`c`): `CHECK ((respiratory_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_sleep_medication_notes_check` (`c`): `CHECK (((sleep_medication_notes IS NULL) OR (char_length(sleep_medication_notes) <= 1000)))`
- `patient_clinical_context_smoking_history_check` (`c`): `CHECK ((smoking_history = ANY (ARRAY['NEVER'::text, 'FORMER'::text, 'CURRENT'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_snoring_history_check` (`c`): `CHECK ((snoring_history = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_clinical_context_typical_sleep_duration_minutes_check` (`c`): `CHECK (((typical_sleep_duration_minutes IS NULL) OR ((typical_sleep_duration_minutes >= 0) AND (typical_sleep_duration_minutes <= 1440))))`
- `patient_clinical_context_usual_sleep_schedule_check` (`c`): `CHECK (((usual_sleep_schedule IS NULL) OR (char_length(usual_sleep_schedule) <= 300)))`
- `patient_clinical_context_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)`
- `patient_clinical_context_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `patient_clinical_context_alcohol_use_history_not_null` (`n`): `NOT NULL alcohol_use_history`
- `patient_clinical_context_breathing_interruptions_not_null` (`n`): `NOT NULL breathing_interruptions`
- `patient_clinical_context_cardiovascular_history_not_null` (`n`): `NOT NULL cardiovascular_history`
- `patient_clinical_context_cpap_bipap_use_not_null` (`n`): `NOT NULL cpap_bipap_use`
- `patient_clinical_context_created_at_not_null` (`n`): `NOT NULL created_at`
- `patient_clinical_context_created_by_subject_not_null` (`n`): `NOT NULL created_by_subject`
- `patient_clinical_context_daytime_sleepiness_not_null` (`n`): `NOT NULL daytime_sleepiness`
- `patient_clinical_context_diabetes_history_not_null` (`n`): `NOT NULL diabetes_history`
- `patient_clinical_context_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_clinical_context_previous_osa_diagnosis_not_null` (`n`): `NOT NULL previous_osa_diagnosis`
- `patient_clinical_context_previous_sleep_studies_not_null` (`n`): `NOT NULL previous_sleep_studies`
- `patient_clinical_context_respiratory_history_not_null` (`n`): `NOT NULL respiratory_history`
- `patient_clinical_context_smoking_history_not_null` (`n`): `NOT NULL smoking_history`
- `patient_clinical_context_snoring_history_not_null` (`n`): `NOT NULL snoring_history`
- `patient_clinical_context_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `patient_clinical_context_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `patient_clinical_context_updated_by_subject_not_null` (`n`): `NOT NULL updated_by_subject`
- `patient_clinical_context_pkey` (`p`): `PRIMARY KEY (patient_id)`

**Indexes:**

- `patient_clinical_context_pkey`: `CREATE UNIQUE INDEX patient_clinical_context_pkey ON public.patient_clinical_context USING btree (patient_id)`

## `patient_consent_events`

- **Sensitivity:** Pseudonymous / Patient Linkage
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Append-only ledger (UPDATE/DELETE blocked by trigger)

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `consent_event_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `patient_id` | `uuid` | NO | — |
| 4 | `user_id` | `uuid` | NO | — |
| 5 | `consent_scope` | `text` | NO | — |
| 6 | `event_type` | `text` | NO | — |
| 7 | `policy_version` | `text` | NO | — |
| 8 | `actor_subject` | `text` | NO | — |
| 9 | `request_id` | `uuid` | YES | — |
| 10 | `occurred_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `patient_consent_events_actor_subject_check` (`c`): `CHECK ((length(btrim(actor_subject)) > 0))`
- `patient_consent_events_consent_scope_check` (`c`): `CHECK ((consent_scope = 'PORTAL_SUMMARY_READ'::text))`
- `patient_consent_events_event_type_check` (`c`): `CHECK ((event_type = ANY (ARRAY['GRANTED'::text, 'WITHDRAWN'::text])))`
- `patient_consent_events_policy_version_check` (`c`): `CHECK ((length(btrim(policy_version)) > 0))`
- `patient_consent_events_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT`
- `patient_consent_events_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `patient_consent_events_user_id_fkey` (`f`): `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE RESTRICT`
- `patient_consent_events_actor_subject_not_null` (`n`): `NOT NULL actor_subject`
- `patient_consent_events_consent_event_id_not_null` (`n`): `NOT NULL consent_event_id`
- `patient_consent_events_consent_scope_not_null` (`n`): `NOT NULL consent_scope`
- `patient_consent_events_event_type_not_null` (`n`): `NOT NULL event_type`
- `patient_consent_events_occurred_at_not_null` (`n`): `NOT NULL occurred_at`
- `patient_consent_events_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_consent_events_policy_version_not_null` (`n`): `NOT NULL policy_version`
- `patient_consent_events_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `patient_consent_events_user_id_not_null` (`n`): `NOT NULL user_id`
- `patient_consent_events_pkey` (`p`): `PRIMARY KEY (consent_event_id)`

**Indexes:**

- `idx_patient_consent_events_lookup`: `CREATE INDEX idx_patient_consent_events_lookup ON public.patient_consent_events USING btree (tenant_id, patient_id, user_id, consent_scope, occurred_at DESC, consent_event_id DESC)`
- `idx_patient_consent_events_user`: `CREATE INDEX idx_patient_consent_events_user ON public.patient_consent_events USING btree (user_id, occurred_at DESC)`
- `patient_consent_events_pkey`: `CREATE UNIQUE INDEX patient_consent_events_pkey ON public.patient_consent_events USING btree (consent_event_id)`

## `patient_contacts`

- **Sensitivity:** PHI / Restricted PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** All reads/mutations audited via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `patient_id` | `uuid` | NO | — |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `primary_phone` | `text` | YES | — |
| 4 | `secondary_phone` | `text` | YES | — |
| 5 | `email` | `text` | YES | — |
| 6 | `address_line` | `text` | YES | — |
| 7 | `city` | `text` | YES | — |
| 8 | `state_region` | `text` | YES | — |
| 9 | `postal_code` | `text` | YES | — |
| 10 | `country` | `text` | YES | — |
| 11 | `emergency_contact_name` | `text` | YES | — |
| 12 | `emergency_contact_relationship` | `text` | YES | — |
| 13 | `emergency_contact_phone` | `text` | YES | — |
| 14 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 15 | `created_by_subject` | `text` | NO | — |
| 16 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 17 | `updated_by_subject` | `text` | NO | — |

**Constraints:**

- `patient_contacts_address_line_check` (`c`): `CHECK (((address_line IS NULL) OR (char_length(address_line) <= 255)))`
- `patient_contacts_city_check` (`c`): `CHECK (((city IS NULL) OR (char_length(city) <= 100)))`
- `patient_contacts_country_check` (`c`): `CHECK (((country IS NULL) OR (char_length(country) <= 100)))`
- `patient_contacts_email_check` (`c`): `CHECK (((email IS NULL) OR (char_length(email) <= 254)))`
- `patient_contacts_emergency_contact_name_check` (`c`): `CHECK (((emergency_contact_name IS NULL) OR (char_length(emergency_contact_name) <= 160)))`
- `patient_contacts_emergency_contact_phone_check` (`c`): `CHECK (((emergency_contact_phone IS NULL) OR (char_length(emergency_contact_phone) <= 40)))`
- `patient_contacts_emergency_contact_relationship_check` (`c`): `CHECK (((emergency_contact_relationship IS NULL) OR (char_length(emergency_contact_relationship) <= 80)))`
- `patient_contacts_postal_code_check` (`c`): `CHECK (((postal_code IS NULL) OR (char_length(postal_code) <= 32)))`
- `patient_contacts_primary_phone_check` (`c`): `CHECK (((primary_phone IS NULL) OR (char_length(primary_phone) <= 40)))`
- `patient_contacts_secondary_phone_check` (`c`): `CHECK (((secondary_phone IS NULL) OR (char_length(secondary_phone) <= 40)))`
- `patient_contacts_state_region_check` (`c`): `CHECK (((state_region IS NULL) OR (char_length(state_region) <= 100)))`
- `patient_contacts_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)`
- `patient_contacts_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `patient_contacts_created_at_not_null` (`n`): `NOT NULL created_at`
- `patient_contacts_created_by_subject_not_null` (`n`): `NOT NULL created_by_subject`
- `patient_contacts_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_contacts_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `patient_contacts_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `patient_contacts_updated_by_subject_not_null` (`n`): `NOT NULL updated_by_subject`
- `patient_contacts_pkey` (`p`): `PRIMARY KEY (patient_id)`

**Indexes:**

- `idx_patient_contacts_tenant_email`: `CREATE INDEX idx_patient_contacts_tenant_email ON public.patient_contacts USING btree (tenant_id, lower(email)) WHERE ((email IS NOT NULL) AND (btrim(email) <> ''::text))`
- `patient_contacts_pkey`: `CREATE UNIQUE INDEX patient_contacts_pkey ON public.patient_contacts USING btree (patient_id)`

## `patient_medications`

- **Sensitivity:** PHI / Restricted PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** All reads/mutations audited via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `medication_id` | `uuid` | NO | — |
| 2 | `patient_id` | `uuid` | NO | — |
| 3 | `tenant_id` | `uuid` | NO | — |
| 4 | `medication_name` | `text` | NO | — |
| 5 | `dosage` | `text` | YES | — |
| 6 | `frequency` | `text` | YES | — |
| 7 | `status` | `text` | NO | `'UNKNOWN'::text` |
| 8 | `source` | `text` | YES | — |
| 9 | `notes` | `text` | YES | — |
| 10 | `recorded_at` | `timestamp with time zone` | NO | `now()` |
| 11 | `recorded_by_subject` | `text` | NO | — |
| 12 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 13 | `updated_by_subject` | `text` | NO | — |

**Constraints:**

- `patient_medications_dosage_check` (`c`): `CHECK (((dosage IS NULL) OR (char_length(dosage) <= 100)))`
- `patient_medications_frequency_check` (`c`): `CHECK (((frequency IS NULL) OR (char_length(frequency) <= 100)))`
- `patient_medications_medication_name_check` (`c`): `CHECK (((btrim(medication_name) <> ''::text) AND (char_length(medication_name) <= 200)))`
- `patient_medications_notes_check` (`c`): `CHECK (((notes IS NULL) OR (char_length(notes) <= 1000)))`
- `patient_medications_source_check` (`c`): `CHECK (((source IS NULL) OR (char_length(source) <= 120)))`
- `patient_medications_status_check` (`c`): `CHECK ((status = ANY (ARRAY['ACTIVE'::text, 'STOPPED'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_medications_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)`
- `patient_medications_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `patient_medications_medication_id_not_null` (`n`): `NOT NULL medication_id`
- `patient_medications_medication_name_not_null` (`n`): `NOT NULL medication_name`
- `patient_medications_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_medications_recorded_at_not_null` (`n`): `NOT NULL recorded_at`
- `patient_medications_recorded_by_subject_not_null` (`n`): `NOT NULL recorded_by_subject`
- `patient_medications_status_not_null` (`n`): `NOT NULL status`
- `patient_medications_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `patient_medications_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `patient_medications_updated_by_subject_not_null` (`n`): `NOT NULL updated_by_subject`
- `patient_medications_pkey` (`p`): `PRIMARY KEY (medication_id)`

**Indexes:**

- `idx_patient_medications_tenant_patient`: `CREATE INDEX idx_patient_medications_tenant_patient ON public.patient_medications USING btree (tenant_id, patient_id, recorded_at DESC)`
- `patient_medications_pkey`: `CREATE UNIQUE INDEX patient_medications_pkey ON public.patient_medications USING btree (medication_id)`

## `patient_profiles`

- **Sensitivity:** PHI / Restricted PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** All reads/mutations audited via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `patient_id` | `uuid` | NO | — |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `hospital_mrn` | `text` | YES | — |
| 4 | `first_name` | `text` | NO | — |
| 5 | `middle_name` | `text` | YES | — |
| 6 | `last_name` | `text` | NO | — |
| 7 | `date_of_birth` | `date` | YES | — |
| 8 | `sex` | `text` | NO | `'NOT_RECORDED'::text` |
| 9 | `gender` | `text` | YES | — |
| 10 | `blood_group` | `text` | YES | — |
| 11 | `preferred_language` | `text` | YES | — |
| 12 | `profile_photo_object_key` | `text` | YES | — |
| 13 | `record_status` | `text` | NO | `'ACTIVE'::text` |
| 14 | `merged_into_patient_id` | `uuid` | YES | — |
| 15 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 16 | `created_by_subject` | `text` | NO | — |
| 17 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 18 | `updated_by_subject` | `text` | NO | — |
| 19 | `merge_reason` | `text` | YES | — |

**Constraints:**

- `chk_patient_profiles_merge_reason_len` (`c`): `CHECK (((merge_reason IS NULL) OR (char_length(merge_reason) <= 500)))`
- `chk_patient_profiles_merged_is_archived` (`c`): `CHECK (((merged_into_patient_id IS NULL) OR (record_status = 'ARCHIVED'::text)))`
- `chk_patient_profiles_no_self_merge` (`c`): `CHECK (((merged_into_patient_id IS NULL) OR (merged_into_patient_id <> patient_id)))`
- `patient_profiles_blood_group_check` (`c`): `CHECK (((blood_group IS NULL) OR (blood_group = ANY (ARRAY['A_POS'::text, 'A_NEG'::text, 'B_POS'::text, 'B_NEG'::text, 'AB_POS'::text, 'AB_NEG'::text, 'O_POS'::text, 'O_NEG'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text]))))`
- `patient_profiles_first_name_check` (`c`): `CHECK (((btrim(first_name) <> ''::text) AND (char_length(first_name) <= 120)))`
- `patient_profiles_gender_check` (`c`): `CHECK (((gender IS NULL) OR (char_length(gender) <= 64)))`
- `patient_profiles_last_name_check` (`c`): `CHECK (((btrim(last_name) <> ''::text) AND (char_length(last_name) <= 120)))`
- `patient_profiles_middle_name_check` (`c`): `CHECK (((middle_name IS NULL) OR (char_length(middle_name) <= 120)))`
- `patient_profiles_preferred_language_check` (`c`): `CHECK (((preferred_language IS NULL) OR (char_length(preferred_language) <= 32)))`
- `patient_profiles_profile_photo_object_key_check` (`c`): `CHECK (((profile_photo_object_key IS NULL) OR (char_length(profile_photo_object_key) <= 512)))`
- `patient_profiles_record_status_check` (`c`): `CHECK ((record_status = ANY (ARRAY['ACTIVE'::text, 'INACTIVE'::text, 'ARCHIVED'::text])))`
- `patient_profiles_sex_check` (`c`): `CHECK ((sex = ANY (ARRAY['FEMALE'::text, 'MALE'::text, 'INTERSEX'::text, 'OTHER'::text, 'UNKNOWN'::text, 'NOT_RECORDED'::text])))`
- `patient_profiles_merged_into_patient_id_fkey` (`f`): `FOREIGN KEY (merged_into_patient_id) REFERENCES patients(patient_id)`
- `patient_profiles_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)`
- `patient_profiles_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)`
- `patient_profiles_created_at_not_null` (`n`): `NOT NULL created_at`
- `patient_profiles_created_by_subject_not_null` (`n`): `NOT NULL created_by_subject`
- `patient_profiles_first_name_not_null` (`n`): `NOT NULL first_name`
- `patient_profiles_last_name_not_null` (`n`): `NOT NULL last_name`
- `patient_profiles_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_profiles_record_status_not_null` (`n`): `NOT NULL record_status`
- `patient_profiles_sex_not_null` (`n`): `NOT NULL sex`
- `patient_profiles_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `patient_profiles_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `patient_profiles_updated_by_subject_not_null` (`n`): `NOT NULL updated_by_subject`
- `patient_profiles_pkey` (`p`): `PRIMARY KEY (patient_id)`

**Indexes:**

- `idx_patient_profiles_tenant_name_dob`: `CREATE INDEX idx_patient_profiles_tenant_name_dob ON public.patient_profiles USING btree (tenant_id, lower(last_name), lower(first_name), date_of_birth)`
- `idx_patient_profiles_tenant_status`: `CREATE INDEX idx_patient_profiles_tenant_status ON public.patient_profiles USING btree (tenant_id, record_status)`
- `patient_profiles_pkey`: `CREATE UNIQUE INDEX patient_profiles_pkey ON public.patient_profiles USING btree (patient_id)`
- `uq_patient_profiles_tenant_mrn`: `CREATE UNIQUE INDEX uq_patient_profiles_tenant_mrn ON public.patient_profiles USING btree (tenant_id, lower(btrim(hospital_mrn))) WHERE ((hospital_mrn IS NOT NULL) AND (btrim(hospital_mrn) <> ''::text))`

## `patient_user_links`

- **Sensitivity:** Pseudonymous / Patient Linkage
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** All reads/mutations audited via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `link_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `patient_id` | `uuid` | NO | — |
| 3 | `user_id` | `uuid` | NO | — |
| 4 | `link_status` | `text` | NO | `'ACTIVE'::text` |
| 5 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 6 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 7 | `verified_by_user_id` | `uuid` | YES | — |
| 8 | `verified_by_subject` | `text` | YES | — |
| 9 | `verification_method` | `text` | YES | — |
| 10 | `verified_at` | `timestamp with time zone` | YES | — |
| 11 | `verification_notes_summary` | `text` | YES | — |

**Constraints:**

- `chk_patient_user_links_verification_method` (`c`): `CHECK (((verification_method IS NULL) OR (verification_method = ANY (ARRAY['IN_PERSON_ID_CHECK'::text, 'INSTITUTIONAL_RECORD_MATCH'::text, 'SIGNED_REQUEST_FORM'::text, 'APPROVED_ADMIN_VERIFICATION'::text, 'LEGACY_UNRECORDED'::text]))))`
- `chk_patient_user_links_verification_notes_len` (`c`): `CHECK (((verification_notes_summary IS NULL) OR (char_length(verification_notes_summary) <= 500)))`
- `patient_user_links_link_status_check` (`c`): `CHECK ((link_status = ANY (ARRAY['ACTIVE'::text, 'REVOKED'::text])))`
- `patient_user_links_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT`
- `patient_user_links_user_id_fkey` (`f`): `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE`
- `patient_user_links_verified_by_user_id_fkey` (`f`): `FOREIGN KEY (verified_by_user_id) REFERENCES users(user_id)`
- `patient_user_links_created_at_not_null` (`n`): `NOT NULL created_at`
- `patient_user_links_link_id_not_null` (`n`): `NOT NULL link_id`
- `patient_user_links_link_status_not_null` (`n`): `NOT NULL link_status`
- `patient_user_links_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patient_user_links_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `patient_user_links_user_id_not_null` (`n`): `NOT NULL user_id`
- `patient_user_links_pkey` (`p`): `PRIMARY KEY (link_id)`
- `patient_user_links_patient_id_user_id_key` (`u`): `UNIQUE (patient_id, user_id)`

**Indexes:**

- `idx_patient_user_links_user`: `CREATE INDEX idx_patient_user_links_user ON public.patient_user_links USING btree (user_id, link_status)`
- `patient_user_links_patient_id_user_id_key`: `CREATE UNIQUE INDEX patient_user_links_patient_id_user_id_key ON public.patient_user_links USING btree (patient_id, user_id)`
- `patient_user_links_pkey`: `CREATE UNIQUE INDEX patient_user_links_pkey ON public.patient_user_links USING btree (link_id)`
- `uq_patient_user_links_one_active_per_patient`: `CREATE UNIQUE INDEX uq_patient_user_links_one_active_per_patient ON public.patient_user_links USING btree (patient_id) WHERE (link_status = 'ACTIVE'::text)`
- `uq_patient_user_links_one_active_per_user`: `CREATE UNIQUE INDEX uq_patient_user_links_one_active_per_user ON public.patient_user_links USING btree (user_id) WHERE (link_status = 'ACTIVE'::text)`

## `patients`

- **Sensitivity:** Pseudonymous / Patient Linkage
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `patient_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `patient_pseudonym` | `text` | NO | — |
| 3 | `cohort_origin` | `text` | NO | — |
| 4 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 5 | `tenant_id` | `uuid` | YES | — |
| 6 | `display_label` | `text` | YES | — |
| 7 | `external_mrn` | `text` | YES | — |
| 8 | `notes_summary` | `text` | YES | — |
| 9 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 10 | `updated_by_subject` | `text` | YES | — |

**Constraints:**

- `chk_patients_cohort_origin` (`c`): `CHECK ((cohort_origin = ANY (ARRAY['APSAA_V2'::text, 'SCIENCEDB_19070'::text, 'MESA'::text, 'UCDDB'::text, 'OSASUD'::text, 'SYNTHETIC_SIM'::text])))`
- `chk_patients_display_label_len` (`c`): `CHECK (((display_label IS NULL) OR (char_length(display_label) <= 160)))`
- `chk_patients_external_mrn_len` (`c`): `CHECK (((external_mrn IS NULL) OR (char_length(external_mrn) <= 64)))`
- `chk_patients_notes_summary_len` (`c`): `CHECK (((notes_summary IS NULL) OR (char_length(notes_summary) <= 1000)))`
- `chk_patients_synthetic_pseudonym_binding` (`c`): `CHECK (((cohort_origin = 'SYNTHETIC_SIM'::text) = (patient_pseudonym ~ '^ADV_SIM_[0-9]{4,}$'::text)))`
- `chk_patients_updated_by_subject_len` (`c`): `CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255)))`
- `patients_patient_pseudonym_check` (`c`): `CHECK ((patient_pseudonym ~ '^ADV_[A-Z]+_[0-9]{4,}$'::text))`
- `patients_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `patients_cohort_origin_not_null` (`n`): `NOT NULL cohort_origin`
- `patients_created_at_not_null` (`n`): `NOT NULL created_at`
- `patients_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `patients_patient_pseudonym_not_null` (`n`): `NOT NULL patient_pseudonym`
- `patients_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `patients_pkey` (`p`): `PRIMARY KEY (patient_id)`

**Indexes:**

- `idx_patients_tenant`: `CREATE INDEX idx_patients_tenant ON public.patients USING btree (tenant_id)`
- `idx_patients_tenant_created_at`: `CREATE INDEX idx_patients_tenant_created_at ON public.patients USING btree (tenant_id, created_at DESC)`
- `patients_pkey`: `CREATE UNIQUE INDEX patients_pkey ON public.patients USING btree (patient_id)`
- `uq_patients_null_tenant_pseudonym`: `CREATE UNIQUE INDEX uq_patients_null_tenant_pseudonym ON public.patients USING btree (patient_pseudonym) WHERE (tenant_id IS NULL)`
- `uq_patients_tenant_external_mrn`: `CREATE UNIQUE INDEX uq_patients_tenant_external_mrn ON public.patients USING btree (tenant_id, external_mrn) WHERE ((tenant_id IS NOT NULL) AND (external_mrn IS NOT NULL))`
- `uq_patients_tenant_pseudonym`: `CREATE UNIQUE INDEX uq_patients_tenant_pseudonym ON public.patients USING btree (tenant_id, patient_pseudonym) WHERE (tenant_id IS NOT NULL)`

## `platform_roles`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `platform_role_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `user_id` | `uuid` | NO | — |
| 3 | `role_name` | `text` | NO | — |
| 4 | `granted_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `platform_roles_role_name_check` (`c`): `CHECK ((role_name = 'system_admin'::text))`
- `platform_roles_user_id_fkey` (`f`): `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE`
- `platform_roles_granted_at_not_null` (`n`): `NOT NULL granted_at`
- `platform_roles_platform_role_id_not_null` (`n`): `NOT NULL platform_role_id`
- `platform_roles_role_name_not_null` (`n`): `NOT NULL role_name`
- `platform_roles_user_id_not_null` (`n`): `NOT NULL user_id`
- `platform_roles_pkey` (`p`): `PRIMARY KEY (platform_role_id)`
- `platform_roles_user_id_role_name_key` (`u`): `UNIQUE (user_id, role_name)`

**Indexes:**

- `platform_roles_pkey`: `CREATE UNIQUE INDEX platform_roles_pkey ON public.platform_roles USING btree (platform_role_id)`
- `platform_roles_user_id_role_name_key`: `CREATE UNIQUE INDEX platform_roles_user_id_role_name_key ON public.platform_roles USING btree (user_id, role_name)`

## `predicted_event_intervals`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `interval_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `run_id` | `uuid` | NO | — |
| 3 | `onset_rel_s` | `double precision` | NO | — |
| 4 | `offset_rel_s` | `double precision` | NO | — |
| 5 | `peak_prob` | `real` | NO | — |
| 6 | `mean_prob` | `real` | NO | — |
| 7 | `used_audio_branch` | `boolean` | NO | — |

**Constraints:**

- `predicted_event_intervals_check` (`c`): `CHECK ((offset_rel_s > onset_rel_s))`
- `predicted_event_intervals_mean_prob_check` (`c`): `CHECK (((mean_prob >= (0.0)::double precision) AND (mean_prob <= (1.0)::double precision)))`
- `predicted_event_intervals_onset_rel_s_check` (`c`): `CHECK ((onset_rel_s >= (0.0)::double precision))`
- `predicted_event_intervals_peak_prob_check` (`c`): `CHECK (((peak_prob >= (0.0)::double precision) AND (peak_prob <= (1.0)::double precision)))`
- `predicted_event_intervals_run_id_fkey` (`f`): `FOREIGN KEY (run_id) REFERENCES prediction_runs(run_id) ON DELETE CASCADE`
- `predicted_event_intervals_interval_id_not_null` (`n`): `NOT NULL interval_id`
- `predicted_event_intervals_mean_prob_not_null` (`n`): `NOT NULL mean_prob`
- `predicted_event_intervals_offset_rel_s_not_null` (`n`): `NOT NULL offset_rel_s`
- `predicted_event_intervals_onset_rel_s_not_null` (`n`): `NOT NULL onset_rel_s`
- `predicted_event_intervals_peak_prob_not_null` (`n`): `NOT NULL peak_prob`
- `predicted_event_intervals_run_id_not_null` (`n`): `NOT NULL run_id`
- `predicted_event_intervals_used_audio_branch_not_null` (`n`): `NOT NULL used_audio_branch`
- `predicted_event_intervals_pkey` (`p`): `PRIMARY KEY (interval_id)`

**Indexes:**

- `idx_predicted_events_run_onset`: `CREATE INDEX idx_predicted_events_run_onset ON public.predicted_event_intervals USING btree (run_id, onset_rel_s)`
- `predicted_event_intervals_pkey`: `CREATE UNIQUE INDEX predicted_event_intervals_pkey ON public.predicted_event_intervals USING btree (interval_id)`

## `prediction_run_asset_inputs`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Append-only ledger (UPDATE/DELETE blocked by trigger)

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `input_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `session_id` | `uuid` | NO | — |
| 4 | `run_id` | `uuid` | NO | — |
| 5 | `stream_kind` | `text` | NO | — |
| 6 | `asset_source` | `text` | NO | — |
| 7 | `asset_version_id` | `uuid` | YES | — |
| 8 | `legacy_stream_asset_id` | `uuid` | YES | — |
| 9 | `version_number` | `integer` | YES | — |
| 10 | `storage_uri` | `text` | NO | — |
| 11 | `sha256_hex` | `character(64)` | NO | — |
| 12 | `byte_size` | `bigint` | NO | — |
| 13 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 14 | `timestamp_column` | `text` | YES | — |
| 15 | `measurement_column` | `text` | YES | — |
| 16 | `timezone_override` | `text` | YES | — |

**Constraints:**

- `chk_prai_measurement_col_len` (`c`): `CHECK (((measurement_column IS NULL) OR ((btrim(measurement_column) <> ''::text) AND (char_length(measurement_column) <= 255))))`
- `chk_prai_source_binding` (`c`): `CHECK ((((asset_source = 'STUDY_ASSET_VERSIONS'::text) AND (asset_version_id IS NOT NULL) AND (legacy_stream_asset_id IS NULL)) OR ((asset_source = 'LEGACY_STREAM_ASSETS'::text) AND (legacy_stream_asset_id IS NOT NULL) AND (asset_version_id IS NULL))))`
- `chk_prai_timestamp_col_len` (`c`): `CHECK (((timestamp_column IS NULL) OR ((btrim(timestamp_column) <> ''::text) AND (char_length(timestamp_column) <= 255))))`
- `chk_prai_timezone_override_len` (`c`): `CHECK (((timezone_override IS NULL) OR ((btrim(timezone_override) <> ''::text) AND (char_length(timezone_override) <= 64))))`
- `prediction_run_asset_inputs_asset_source_check` (`c`): `CHECK ((asset_source = ANY (ARRAY['STUDY_ASSET_VERSIONS'::text, 'LEGACY_STREAM_ASSETS'::text])))`
- `prediction_run_asset_inputs_byte_size_check` (`c`): `CHECK ((byte_size > 0))`
- `prediction_run_asset_inputs_sha256_hex_check` (`c`): `CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text))`
- `prediction_run_asset_inputs_storage_uri_check` (`c`): `CHECK (((char_length(storage_uri) >= 1) AND (char_length(storage_uri) <= 512)))`
- `prediction_run_asset_inputs_stream_kind_check` (`c`): `CHECK ((stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))`
- `prediction_run_asset_inputs_version_number_check` (`c`): `CHECK (((version_number IS NULL) OR (version_number >= 1)))`
- `fk_prai_session_asset_version` (`f`): `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT`
- `fk_prai_session_run` (`f`): `FOREIGN KEY (session_id, run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE CASCADE`
- `prediction_run_asset_inputs_legacy_stream_asset_id_fkey` (`f`): `FOREIGN KEY (legacy_stream_asset_id) REFERENCES stream_assets(asset_id) ON DELETE RESTRICT`
- `prediction_run_asset_inputs_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `prediction_run_asset_inputs_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `prediction_run_asset_inputs_asset_source_not_null` (`n`): `NOT NULL asset_source`
- `prediction_run_asset_inputs_byte_size_not_null` (`n`): `NOT NULL byte_size`
- `prediction_run_asset_inputs_created_at_not_null` (`n`): `NOT NULL created_at`
- `prediction_run_asset_inputs_input_id_not_null` (`n`): `NOT NULL input_id`
- `prediction_run_asset_inputs_run_id_not_null` (`n`): `NOT NULL run_id`
- `prediction_run_asset_inputs_session_id_not_null` (`n`): `NOT NULL session_id`
- `prediction_run_asset_inputs_sha256_hex_not_null` (`n`): `NOT NULL sha256_hex`
- `prediction_run_asset_inputs_storage_uri_not_null` (`n`): `NOT NULL storage_uri`
- `prediction_run_asset_inputs_stream_kind_not_null` (`n`): `NOT NULL stream_kind`
- `prediction_run_asset_inputs_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `prediction_run_asset_inputs_pkey` (`p`): `PRIMARY KEY (input_id)`
- `prediction_run_asset_inputs_run_id_stream_kind_key` (`u`): `UNIQUE (run_id, stream_kind)`

**Indexes:**

- `idx_prai_asset_version_id`: `CREATE INDEX idx_prai_asset_version_id ON public.prediction_run_asset_inputs USING btree (asset_version_id) WHERE (asset_version_id IS NOT NULL)`
- `idx_prai_run_id`: `CREATE INDEX idx_prai_run_id ON public.prediction_run_asset_inputs USING btree (run_id)`
- `idx_prai_session_id`: `CREATE INDEX idx_prai_session_id ON public.prediction_run_asset_inputs USING btree (session_id)`
- `prediction_run_asset_inputs_pkey`: `CREATE UNIQUE INDEX prediction_run_asset_inputs_pkey ON public.prediction_run_asset_inputs USING btree (input_id)`
- `prediction_run_asset_inputs_run_id_stream_kind_key`: `CREATE UNIQUE INDEX prediction_run_asset_inputs_run_id_stream_kind_key ON public.prediction_run_asset_inputs USING btree (run_id, stream_kind)`

## `prediction_runs`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `run_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NO | — |
| 3 | `model_version_id` | `uuid` | NO | — |
| 4 | `job_status` | `text` | NO | — |
| 5 | `calibration_status` | `text` | NO | — |
| 6 | `sync_contract_used` | `text` | NO | — |
| 7 | `operating_regime` | `text` | NO | — |
| 8 | `qc_rule_profile` | `text` | NO | `'R6_Composite_Hardened6B'::text` |
| 9 | `apply_quality_safety_rules` | `boolean` | NO | `true` |
| 10 | `calibrator_sha256` | `character(64)` | YES | — |
| 11 | `hysteresis_config` | `jsonb` | NO | — |
| 12 | `hard_quality_masked_reasons` | `jsonb` | NO | `'[]'::jsonb` |
| 13 | `output_npz_uri` | `text` | YES | — |
| 14 | `output_npz_sha256` | `character(64)` | YES | — |
| 15 | `abstain_pct` | `real` | YES | — |
| 16 | `audio_active_pct` | `real` | YES | — |
| 17 | `spo2_active_pct` | `real` | YES | — |
| 18 | `mean_gate_phys` | `real` | YES | — |
| 19 | `mean_gate_audio` | `real` | YES | — |
| 20 | `max_gate_audio_observed` | `real` | YES | — |
| 21 | `event_rate_per_valid_hour` | `real` | YES | — |
| 22 | `error_code` | `text` | YES | — |
| 23 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 24 | `completed_at` | `timestamp with time zone` | YES | — |
| 25 | `quality_assessment_id` | `uuid` | YES | — |
| 26 | `worker_id` | `text` | YES | — |
| 27 | `worker_lease_token` | `uuid` | YES | — |
| 28 | `claimed_at` | `timestamp with time zone` | YES | — |
| 29 | `lease_expires_at` | `timestamp with time zone` | YES | — |
| 30 | `heartbeat_at` | `timestamp with time zone` | YES | — |
| 31 | `attempt_count` | `integer` | NO | `0` |
| 32 | `max_attempts` | `integer` | NO | `1` |
| 33 | `fencing_generation` | `bigint` | YES | — |
| 34 | `next_attempt_at` | `timestamp with time zone` | YES | — |
| 35 | `asset_source` | `text` | YES | — |
| 36 | `input_contract_version` | `text` | YES | — |
| 37 | `input_snapshot_sha256` | `character(64)` | YES | — |
| 38 | `model_bundle_sha256` | `character(64)` | YES | — |
| 39 | `model_manifest_uri` | `text` | YES | — |
| 40 | `preprocessing_digest` | `character(64)` | YES | — |
| 41 | `runtime_version` | `text` | YES | — |
| 42 | `idempotency_key` | `text` | YES | — |
| 43 | `started_at` | `timestamp with time zone` | YES | — |

**Constraints:**

- `chk_pr_asset_source` (`c`): `CHECK (((asset_source IS NULL) OR (asset_source = ANY (ARRAY['STUDY_ASSET_VERSIONS'::text, 'LEGACY_STREAM_ASSETS'::text]))))`
- `chk_pr_idempotency_key_len` (`c`): `CHECK (((idempotency_key IS NULL) OR (char_length(idempotency_key) <= 128)))`
- `chk_pr_input_contract_len` (`c`): `CHECK (((input_contract_version IS NULL) OR (char_length(input_contract_version) <= 64)))`
- `chk_pr_input_snapshot_sha256` (`c`): `CHECK (((input_snapshot_sha256 IS NULL) OR (input_snapshot_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `chk_pr_model_bundle_sha256` (`c`): `CHECK (((model_bundle_sha256 IS NULL) OR (model_bundle_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `chk_pr_model_manifest_len` (`c`): `CHECK (((model_manifest_uri IS NULL) OR (char_length(model_manifest_uri) <= 512)))`
- `chk_pr_preprocessing_digest` (`c`): `CHECK (((preprocessing_digest IS NULL) OR (preprocessing_digest ~ '^[a-f0-9]{64}$'::text)))`
- `chk_pr_runtime_version_len` (`c`): `CHECK (((runtime_version IS NULL) OR (char_length(runtime_version) <= 64)))`
- `chk_prediction_runs_attempt_counts` (`c`): `CHECK (((attempt_count >= 0) AND (max_attempts >= 1) AND (attempt_count <= max_attempts)))`
- `chk_prediction_runs_fencing_generation` (`c`): `CHECK (((fencing_generation IS NULL) OR (fencing_generation >= 0)))`
- `chk_prediction_runs_lease_window` (`c`): `CHECK ((((worker_id IS NULL) AND (worker_lease_token IS NULL) AND (claimed_at IS NULL) AND (lease_expires_at IS NULL) AND (heartbeat_at IS NULL)) OR ((worker_id IS NOT NULL) AND (length(btrim(worker_id)) > 0) AND (worker_lease_token IS NOT NULL) AND (claimed_at IS NOT NULL) AND (lease_expires_at IS NOT NULL) AND (lease_expires_at >= claimed_at) AND ((heartbeat_at IS NULL) OR (heartbeat_at >= claimed_at)))))`
- `chk_prediction_runs_logical_npz_key_only` (`c`): `CHECK (((output_npz_uri IS NULL) OR ((output_npz_uri !~ '^(/|[A-Za-z]:|\\\\|file:|https?:|s3:)'::text) AND (output_npz_uri !~ '\.\.'::text))))`
- `chk_prediction_runs_retry_eligibility` (`c`): `CHECK (((next_attempt_at IS NULL) OR ((job_status = 'QUEUED'::text) AND (worker_lease_token IS NULL))))`
- `prediction_runs_abstain_pct_check` (`c`): `CHECK (((abstain_pct >= (0.0)::double precision) AND (abstain_pct <= (100.0)::double precision)))`
- `prediction_runs_audio_active_pct_check` (`c`): `CHECK (((audio_active_pct >= (0.0)::double precision) AND (audio_active_pct <= (100.0)::double precision)))`
- `prediction_runs_calibration_status_check` (`c`): `CHECK ((calibration_status = ANY (ARRAY['CALIBRATED_TRAIN_ONLY'::text, 'UNCALIBRATED_RAW'::text])))`
- `prediction_runs_calibrator_sha256_check` (`c`): `CHECK (((calibrator_sha256 IS NULL) OR (calibrator_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `prediction_runs_event_rate_per_valid_hour_check` (`c`): `CHECK ((event_rate_per_valid_hour >= (0.0)::double precision))`
- `prediction_runs_job_status_check` (`c`): `CHECK ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text, 'COMPLETED'::text, 'ABSTAINED_FULL'::text, 'FAILED'::text])))`
- `prediction_runs_operating_regime_check` (`c`): `CHECK ((operating_regime = ANY (ARRAY['MAXF1'::text, 'FA_LE_10'::text, 'FA_LE_5'::text, 'FA_LE_5_CONSERVATIVE'::text])))`
- `prediction_runs_output_npz_sha256_check` (`c`): `CHECK (((output_npz_sha256 IS NULL) OR (output_npz_sha256 ~ '^[a-f0-9]{64}$'::text)))`
- `prediction_runs_spo2_active_pct_check` (`c`): `CHECK (((spo2_active_pct >= (0.0)::double precision) AND (spo2_active_pct <= (100.0)::double precision)))`
- `prediction_runs_sync_contract_used_check` (`c`): `CHECK ((sync_contract_used = ANY (ARRAY['CONTRACT_A_RETROSPECTIVE'::text, 'CONTRACT_B_STREAMING'::text, 'UNSYNCHRONIZED'::text])))`
- `fk_prediction_runs_session_quality` (`f`): `FOREIGN KEY (session_id, quality_assessment_id) REFERENCES signal_quality_assessments(session_id, qc_id) ON DELETE CASCADE`
- `prediction_runs_model_version_id_fkey` (`f`): `FOREIGN KEY (model_version_id) REFERENCES model_versions(model_version_id)`
- `prediction_runs_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `prediction_runs_apply_quality_safety_rules_not_null` (`n`): `NOT NULL apply_quality_safety_rules`
- `prediction_runs_attempt_count_not_null` (`n`): `NOT NULL attempt_count`
- `prediction_runs_calibration_status_not_null` (`n`): `NOT NULL calibration_status`
- `prediction_runs_created_at_not_null` (`n`): `NOT NULL created_at`
- `prediction_runs_hard_quality_masked_reasons_not_null` (`n`): `NOT NULL hard_quality_masked_reasons`
- `prediction_runs_hysteresis_config_not_null` (`n`): `NOT NULL hysteresis_config`
- `prediction_runs_job_status_not_null` (`n`): `NOT NULL job_status`
- `prediction_runs_max_attempts_not_null` (`n`): `NOT NULL max_attempts`
- `prediction_runs_model_version_id_not_null` (`n`): `NOT NULL model_version_id`
- `prediction_runs_operating_regime_not_null` (`n`): `NOT NULL operating_regime`
- `prediction_runs_qc_rule_profile_not_null` (`n`): `NOT NULL qc_rule_profile`
- `prediction_runs_run_id_not_null` (`n`): `NOT NULL run_id`
- `prediction_runs_session_id_not_null` (`n`): `NOT NULL session_id`
- `prediction_runs_sync_contract_used_not_null` (`n`): `NOT NULL sync_contract_used`
- `prediction_runs_pkey` (`p`): `PRIMARY KEY (run_id)`

**Indexes:**

- `idx_prediction_runs_active_lease_expiry`: `CREATE INDEX idx_prediction_runs_active_lease_expiry ON public.prediction_runs USING btree (lease_expires_at) WHERE ((job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text])) AND (lease_expires_at IS NOT NULL))`
- `idx_prediction_runs_qc_id`: `CREATE INDEX idx_prediction_runs_qc_id ON public.prediction_runs USING btree (quality_assessment_id) WHERE (quality_assessment_id IS NOT NULL)`
- `idx_prediction_runs_queued_created`: `CREATE INDEX idx_prediction_runs_queued_created ON public.prediction_runs USING btree (created_at, run_id) WHERE (job_status = 'QUEUED'::text)`
- `idx_prediction_runs_queued_retry_eligibility`: `CREATE INDEX idx_prediction_runs_queued_retry_eligibility ON public.prediction_runs USING btree (COALESCE(next_attempt_at, created_at), created_at, run_id) WHERE (job_status = 'QUEUED'::text)`
- `idx_prediction_runs_session_created`: `CREATE INDEX idx_prediction_runs_session_created ON public.prediction_runs USING btree (session_id, created_at DESC)`
- `idx_prediction_runs_worker_ownership`: `CREATE INDEX idx_prediction_runs_worker_ownership ON public.prediction_runs USING btree (worker_id, worker_lease_token, fencing_generation) WHERE (worker_lease_token IS NOT NULL)`
- `prediction_runs_pkey`: `CREATE UNIQUE INDEX prediction_runs_pkey ON public.prediction_runs USING btree (run_id)`
- `uq_prediction_runs_session_idem`: `CREATE UNIQUE INDEX uq_prediction_runs_session_idem ON public.prediction_runs USING btree (session_id, idempotency_key) WHERE (idempotency_key IS NOT NULL)`
- `uq_prediction_runs_session_run`: `CREATE UNIQUE INDEX uq_prediction_runs_session_run ON public.prediction_runs USING btree (session_id, run_id)`
- `uq_prediction_runs_single_active_per_session`: `CREATE UNIQUE INDEX uq_prediction_runs_single_active_per_session ON public.prediction_runs USING btree (session_id) WHERE (job_status = ANY (ARRAY['QUEUED'::text, 'LOADING_CHECKPOINTS'::text, 'EXTRACTING_FEATURES'::text, 'INFERRING'::text, 'CALIBRATING'::text, 'POSTPROCESSING'::text]))`

## `professional_profiles`

- **Sensitivity:** Auth / Session / Identity PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `user_id` | `uuid` | NO | — |
| 2 | `primary_tenant_id` | `uuid` | YES | — |
| 3 | `display_name` | `text` | NO | — |
| 4 | `designation` | `text` | YES | — |
| 5 | `department` | `text` | YES | — |
| 6 | `specialty` | `text` | YES | — |
| 7 | `registration_identifier` | `text` | YES | — |
| 8 | `credential_verification_status` | `text` | NO | `'UNVERIFIED'::text` |
| 9 | `credential_verified_by_subject` | `text` | YES | — |
| 10 | `credential_verified_at` | `timestamp with time zone` | YES | — |
| 11 | `credential_verification_notes` | `text` | YES | — |
| 12 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 13 | `created_by_subject` | `text` | NO | — |
| 14 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 15 | `updated_by_subject` | `text` | NO | — |

**Constraints:**

- `professional_profiles_credential_verification_notes_check` (`c`): `CHECK (((credential_verification_notes IS NULL) OR (char_length(credential_verification_notes) <= 500)))`
- `professional_profiles_credential_verification_status_check` (`c`): `CHECK ((credential_verification_status = ANY (ARRAY['UNVERIFIED'::text, 'PENDING_REVIEW'::text, 'VERIFIED'::text, 'REJECTED'::text, 'SUSPENDED'::text])))`
- `professional_profiles_department_check` (`c`): `CHECK (((department IS NULL) OR (char_length(department) <= 120)))`
- `professional_profiles_designation_check` (`c`): `CHECK (((designation IS NULL) OR (char_length(designation) <= 120)))`
- `professional_profiles_display_name_check` (`c`): `CHECK (((btrim(display_name) <> ''::text) AND (char_length(display_name) <= 160)))`
- `professional_profiles_registration_identifier_check` (`c`): `CHECK (((registration_identifier IS NULL) OR (char_length(registration_identifier) <= 100)))`
- `professional_profiles_specialty_check` (`c`): `CHECK (((specialty IS NULL) OR (char_length(specialty) <= 120)))`
- `professional_profiles_primary_tenant_id_fkey` (`f`): `FOREIGN KEY (primary_tenant_id) REFERENCES tenants(tenant_id)`
- `professional_profiles_user_id_fkey` (`f`): `FOREIGN KEY (user_id) REFERENCES users(user_id)`
- `professional_profiles_created_at_not_null` (`n`): `NOT NULL created_at`
- `professional_profiles_created_by_subject_not_null` (`n`): `NOT NULL created_by_subject`
- `professional_profiles_credential_verification_status_not_null` (`n`): `NOT NULL credential_verification_status`
- `professional_profiles_display_name_not_null` (`n`): `NOT NULL display_name`
- `professional_profiles_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `professional_profiles_updated_by_subject_not_null` (`n`): `NOT NULL updated_by_subject`
- `professional_profiles_user_id_not_null` (`n`): `NOT NULL user_id`
- `professional_profiles_pkey` (`p`): `PRIMARY KEY (user_id)`

**Indexes:**

- `idx_professional_profiles_tenant`: `CREATE INDEX idx_professional_profiles_tenant ON public.professional_profiles USING btree (primary_tenant_id)`
- `professional_profiles_pkey`: `CREATE UNIQUE INDEX professional_profiles_pkey ON public.professional_profiles USING btree (user_id)`

## `recording_sessions`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `patient_id` | `uuid` | NO | — |
| 3 | `owner_subject` | `text` | NO | — |
| 4 | `lifecycle_status` | `text` | NO | — |
| 5 | `sync_contract` | `text` | NO | — |
| 6 | `sync_slope` | `double precision` | YES | — |
| 7 | `sync_intercept_s` | `double precision` | YES | — |
| 8 | `duration_seconds` | `double precision` | NO | — |
| 9 | `purge_due_at` | `timestamp with time zone` | YES | — |
| 10 | `purged_at` | `timestamp with time zone` | YES | — |
| 11 | `ingested_at` | `timestamp with time zone` | NO | `now()` |
| 12 | `finalized_at` | `timestamp with time zone` | YES | — |
| 13 | `tenant_id` | `uuid` | YES | — |
| 14 | `study_title` | `text` | YES | — |
| 15 | `study_type` | `text` | NO | `'OVERNIGHT_PSG'::text` |
| 16 | `recording_started_at` | `timestamp with time zone` | YES | — |
| 17 | `recording_ended_at` | `timestamp with time zone` | YES | — |
| 18 | `recording_timezone` | `text` | YES | — |
| 19 | `device_metadata_json` | `jsonb` | NO | `'{}'::jsonb` |
| 20 | `study_notes` | `text` | YES | — |
| 21 | `clinical_workflow_status` | `text` | NO | `'DRAFT'::text` |
| 22 | `idempotency_key` | `text` | YES | — |
| 23 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 24 | `updated_by_subject` | `text` | YES | — |
| 25 | `workflow_version` | `integer` | NO | `0` |
| 26 | `clinical_review_submitted_at` | `timestamp with time zone` | YES | — |
| 27 | `clinical_review_submitted_by` | `text` | YES | — |
| 28 | `clinical_assigned_doctor_subject` | `text` | YES | — |
| 29 | `clinical_status_updated_at` | `timestamp with time zone` | YES | — |
| 30 | `clinical_status_updated_by` | `text` | YES | — |

**Constraints:**

- `chk_recording_sessions_finalized_after_ingested` (`c`): `CHECK (((finalized_at IS NULL) OR (finalized_at >= ingested_at)))`
- `chk_recording_sessions_purge_after_ingest` (`c`): `CHECK (((purged_at IS NULL) OR (purged_at >= ingested_at)))`
- `chk_rs_clin_doctor_len` (`c`): `CHECK (((clinical_assigned_doctor_subject IS NULL) OR (char_length(clinical_assigned_doctor_subject) <= 255)))`
- `chk_rs_clin_submitted_by_len` (`c`): `CHECK (((clinical_review_submitted_by IS NULL) OR (char_length(clinical_review_submitted_by) <= 255)))`
- `chk_rs_clin_updated_by_len` (`c`): `CHECK (((clinical_status_updated_by IS NULL) OR (char_length(clinical_status_updated_by) <= 255)))`
- `chk_rs_clinical_workflow_status` (`c`): `CHECK ((clinical_workflow_status = ANY (ARRAY['DRAFT'::text, 'UPLOADED'::text, 'SUBMITTED_FOR_PROCESSING'::text, 'AWAITING_DOCTOR_REVIEW'::text, 'UNDER_REVIEW'::text, 'IN_REVIEW'::text, 'RETURNED_FOR_CORRECTION'::text, 'RESUBMITTED'::text, 'APPROVED'::text, 'REJECTED'::text, 'CANCELLED'::text, 'RELEASED'::text])))`
- `chk_rs_idempotency_key_len` (`c`): `CHECK (((idempotency_key IS NULL) OR (char_length(idempotency_key) <= 128)))`
- `chk_rs_recording_range` (`c`): `CHECK (((recording_ended_at IS NULL) OR (recording_started_at IS NULL) OR (recording_ended_at >= recording_started_at)))`
- `chk_rs_recording_tz_len` (`c`): `CHECK (((recording_timezone IS NULL) OR (char_length(recording_timezone) <= 64)))`
- `chk_rs_study_notes_len` (`c`): `CHECK (((study_notes IS NULL) OR (char_length(study_notes) <= 2000)))`
- `chk_rs_study_title_len` (`c`): `CHECK (((study_title IS NULL) OR (char_length(study_title) <= 160)))`
- `chk_rs_study_type` (`c`): `CHECK ((study_type = ANY (ARRAY['OVERNIGHT_PSG'::text, 'HOME_SLEEP_TEST'::text, 'RESPIRATORY_AUDIO_SCREEN'::text, 'RESEARCH_PROTOCOL'::text])))`
- `chk_rs_updated_by_len` (`c`): `CHECK (((updated_by_subject IS NULL) OR (char_length(updated_by_subject) <= 255)))`
- `chk_rs_workflow_version_nonneg` (`c`): `CHECK ((workflow_version >= 0))`
- `recording_sessions_duration_seconds_check` (`c`): `CHECK ((duration_seconds >= (0.0)::double precision))`
- `recording_sessions_lifecycle_status_check` (`c`): `CHECK ((lifecycle_status = ANY (ARRAY['CREATED'::text, 'UPLOADING'::text, 'STREAM_VALIDATED'::text, 'SYNC_AUDITED'::text, 'READY'::text, 'FAILED'::text, 'ARCHIVED'::text])))`
- `recording_sessions_sync_contract_check` (`c`): `CHECK ((sync_contract = ANY (ARRAY['CONTRACT_A_RETROSPECTIVE'::text, 'CONTRACT_B_STREAMING'::text, 'UNSYNCHRONIZED'::text])))`
- `recording_sessions_sync_slope_check` (`c`): `CHECK (((sync_slope IS NULL) OR (sync_slope > (0.0)::double precision)))`
- `recording_sessions_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT`
- `recording_sessions_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `recording_sessions_clinical_workflow_status_not_null` (`n`): `NOT NULL clinical_workflow_status`
- `recording_sessions_device_metadata_json_not_null` (`n`): `NOT NULL device_metadata_json`
- `recording_sessions_duration_seconds_not_null` (`n`): `NOT NULL duration_seconds`
- `recording_sessions_ingested_at_not_null` (`n`): `NOT NULL ingested_at`
- `recording_sessions_lifecycle_status_not_null` (`n`): `NOT NULL lifecycle_status`
- `recording_sessions_owner_subject_not_null` (`n`): `NOT NULL owner_subject`
- `recording_sessions_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `recording_sessions_session_id_not_null` (`n`): `NOT NULL session_id`
- `recording_sessions_study_type_not_null` (`n`): `NOT NULL study_type`
- `recording_sessions_sync_contract_not_null` (`n`): `NOT NULL sync_contract`
- `recording_sessions_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `recording_sessions_workflow_version_not_null` (`n`): `NOT NULL workflow_version`
- `recording_sessions_pkey` (`p`): `PRIMARY KEY (session_id)`
- `uq_recording_sessions_session_patient` (`u`): `UNIQUE (session_id, patient_id)`

**Indexes:**

- `idx_recording_sessions_finalized_at`: `CREATE INDEX idx_recording_sessions_finalized_at ON public.recording_sessions USING btree (finalized_at) WHERE (finalized_at IS NOT NULL)`
- `idx_recording_sessions_owner_status`: `CREATE INDEX idx_recording_sessions_owner_status ON public.recording_sessions USING btree (owner_subject, lifecycle_status)`
- `idx_recording_sessions_patient`: `CREATE INDEX idx_recording_sessions_patient ON public.recording_sessions USING btree (patient_id)`
- `idx_recording_sessions_purge_due`: `CREATE INDEX idx_recording_sessions_purge_due ON public.recording_sessions USING btree (purge_due_at) WHERE (purged_at IS NULL)`
- `idx_recording_sessions_tenant`: `CREATE INDEX idx_recording_sessions_tenant ON public.recording_sessions USING btree (tenant_id)`
- `idx_rs_clinical_workflow_status`: `CREATE INDEX idx_rs_clinical_workflow_status ON public.recording_sessions USING btree (tenant_id, clinical_workflow_status, clinical_status_updated_at DESC)`
- `recording_sessions_pkey`: `CREATE UNIQUE INDEX recording_sessions_pkey ON public.recording_sessions USING btree (session_id)`
- `uq_recording_sessions_session_patient`: `CREATE UNIQUE INDEX uq_recording_sessions_session_patient ON public.recording_sessions USING btree (session_id, patient_id)`
- `uq_recording_sessions_tenant_owner_idem`: `CREATE UNIQUE INDEX uq_recording_sessions_tenant_owner_idem ON public.recording_sessions USING btree (tenant_id, owner_subject, idempotency_key) WHERE ((tenant_id IS NOT NULL) AND (idempotency_key IS NOT NULL))`

## `session_owner_user_map`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_id` | `uuid` | NO | — |
| 2 | `owner_user_id` | `uuid` | NO | — |
| 3 | `mapped_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `session_owner_user_map_owner_user_id_fkey` (`f`): `FOREIGN KEY (owner_user_id) REFERENCES users(user_id) ON DELETE RESTRICT`
- `session_owner_user_map_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `session_owner_user_map_mapped_at_not_null` (`n`): `NOT NULL mapped_at`
- `session_owner_user_map_owner_user_id_not_null` (`n`): `NOT NULL owner_user_id`
- `session_owner_user_map_session_id_not_null` (`n`): `NOT NULL session_id`
- `session_owner_user_map_pkey` (`p`): `PRIMARY KEY (session_id)`

**Indexes:**

- `idx_session_owner_user_map_owner`: `CREATE INDEX idx_session_owner_user_map_owner ON public.session_owner_user_map USING btree (owner_user_id)`
- `session_owner_user_map_pkey`: `CREATE UNIQUE INDEX session_owner_user_map_pkey ON public.session_owner_user_map USING btree (session_id)`

## `session_reviewer_assignments`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `assignment_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NO | — |
| 3 | `reviewer_subject` | `text` | NO | — |
| 4 | `assigned_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `session_reviewer_assignments_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `session_reviewer_assignments_assigned_at_not_null` (`n`): `NOT NULL assigned_at`
- `session_reviewer_assignments_assignment_id_not_null` (`n`): `NOT NULL assignment_id`
- `session_reviewer_assignments_reviewer_subject_not_null` (`n`): `NOT NULL reviewer_subject`
- `session_reviewer_assignments_session_id_not_null` (`n`): `NOT NULL session_id`
- `session_reviewer_assignments_pkey` (`p`): `PRIMARY KEY (assignment_id)`
- `session_reviewer_assignments_session_id_reviewer_subject_key` (`u`): `UNIQUE (session_id, reviewer_subject)`

**Indexes:**

- `idx_session_reviewer_subject`: `CREATE INDEX idx_session_reviewer_subject ON public.session_reviewer_assignments USING btree (reviewer_subject)`
- `session_reviewer_assignments_pkey`: `CREATE UNIQUE INDEX session_reviewer_assignments_pkey ON public.session_reviewer_assignments USING btree (assignment_id)`
- `session_reviewer_assignments_session_id_reviewer_subject_key`: `CREATE UNIQUE INDEX session_reviewer_assignments_session_id_reviewer_subject_key ON public.session_reviewer_assignments USING btree (session_id, reviewer_subject)`

## `session_tenant_map`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_id` | `uuid` | NO | — |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `mapped_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `session_tenant_map_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `session_tenant_map_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `session_tenant_map_mapped_at_not_null` (`n`): `NOT NULL mapped_at`
- `session_tenant_map_session_id_not_null` (`n`): `NOT NULL session_id`
- `session_tenant_map_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `session_tenant_map_pkey` (`p`): `PRIMARY KEY (session_id)`

**Indexes:**

- `idx_session_tenant_map_tenant`: `CREATE INDEX idx_session_tenant_map_tenant ON public.session_tenant_map USING btree (tenant_id)`
- `session_tenant_map_pkey`: `CREATE UNIQUE INDEX session_tenant_map_pkey ON public.session_tenant_map USING btree (session_id)`

## `signal_quality_assessments`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `qc_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NO | — |
| 3 | `qc_schema_version` | `text` | NO | — |
| 4 | `valid_audio_pct` | `real` | NO | — |
| 5 | `valid_spo2_pct` | `real` | NO | — |
| 6 | `clipped_masked_pct` | `real` | NO | — |
| 7 | `feature_quantiles` | `jsonb` | NO | — |
| 8 | `assessed_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `signal_quality_assessments_clipped_masked_pct_check` (`c`): `CHECK (((clipped_masked_pct >= (0.0)::double precision) AND (clipped_masked_pct <= (100.0)::double precision)))`
- `signal_quality_assessments_valid_audio_pct_check` (`c`): `CHECK (((valid_audio_pct >= (0.0)::double precision) AND (valid_audio_pct <= (100.0)::double precision)))`
- `signal_quality_assessments_valid_spo2_pct_check` (`c`): `CHECK (((valid_spo2_pct >= (0.0)::double precision) AND (valid_spo2_pct <= (100.0)::double precision)))`
- `signal_quality_assessments_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `signal_quality_assessments_assessed_at_not_null` (`n`): `NOT NULL assessed_at`
- `signal_quality_assessments_clipped_masked_pct_not_null` (`n`): `NOT NULL clipped_masked_pct`
- `signal_quality_assessments_feature_quantiles_not_null` (`n`): `NOT NULL feature_quantiles`
- `signal_quality_assessments_qc_id_not_null` (`n`): `NOT NULL qc_id`
- `signal_quality_assessments_qc_schema_version_not_null` (`n`): `NOT NULL qc_schema_version`
- `signal_quality_assessments_session_id_not_null` (`n`): `NOT NULL session_id`
- `signal_quality_assessments_valid_audio_pct_not_null` (`n`): `NOT NULL valid_audio_pct`
- `signal_quality_assessments_valid_spo2_pct_not_null` (`n`): `NOT NULL valid_spo2_pct`
- `signal_quality_assessments_pkey` (`p`): `PRIMARY KEY (qc_id)`
- `uq_signal_quality_assessments_session_qc` (`u`): `UNIQUE (session_id, qc_id)`

**Indexes:**

- `idx_signal_qc_session_assessed`: `CREATE INDEX idx_signal_qc_session_assessed ON public.signal_quality_assessments USING btree (session_id, assessed_at DESC)`
- `signal_quality_assessments_pkey`: `CREATE UNIQUE INDEX signal_quality_assessments_pkey ON public.signal_quality_assessments USING btree (qc_id)`
- `uq_signal_quality_assessments_session_qc`: `CREATE UNIQUE INDEX uq_signal_quality_assessments_session_qc ON public.signal_quality_assessments USING btree (session_id, qc_id)`

## `spring_session`

- **Sensitivity:** Auth / Session / Identity PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `primary_id` | `character(36)` | NO | — |
| 2 | `session_id` | `character(36)` | NO | — |
| 3 | `creation_time` | `bigint` | NO | — |
| 4 | `last_access_time` | `bigint` | NO | — |
| 5 | `max_inactive_interval` | `integer` | NO | — |
| 6 | `expiry_time` | `bigint` | NO | — |
| 7 | `principal_name` | `character varying(512)` | YES | — |

**Constraints:**

- `spring_session_creation_time_not_null` (`n`): `NOT NULL creation_time`
- `spring_session_expiry_time_not_null` (`n`): `NOT NULL expiry_time`
- `spring_session_last_access_time_not_null` (`n`): `NOT NULL last_access_time`
- `spring_session_max_inactive_interval_not_null` (`n`): `NOT NULL max_inactive_interval`
- `spring_session_primary_id_not_null` (`n`): `NOT NULL primary_id`
- `spring_session_session_id_not_null` (`n`): `NOT NULL session_id`
- `spring_session_pk` (`p`): `PRIMARY KEY (primary_id)`

**Indexes:**

- `spring_session_ix1`: `CREATE UNIQUE INDEX spring_session_ix1 ON public.spring_session USING btree (session_id)`
- `spring_session_ix2`: `CREATE INDEX spring_session_ix2 ON public.spring_session USING btree (expiry_time)`
- `spring_session_ix3`: `CREATE INDEX spring_session_ix3 ON public.spring_session USING btree (principal_name)`
- `spring_session_pk`: `CREATE UNIQUE INDEX spring_session_pk ON public.spring_session USING btree (primary_id)`

## `spring_session_attributes`

- **Sensitivity:** Auth / Session / Identity PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `session_primary_id` | `character(36)` | NO | — |
| 2 | `attribute_name` | `character varying(200)` | NO | — |
| 3 | `attribute_bytes` | `bytea` | NO | — |

**Constraints:**

- `spring_session_attributes_fk` (`f`): `FOREIGN KEY (session_primary_id) REFERENCES spring_session(primary_id) ON DELETE CASCADE`
- `spring_session_attributes_attribute_bytes_not_null` (`n`): `NOT NULL attribute_bytes`
- `spring_session_attributes_attribute_name_not_null` (`n`): `NOT NULL attribute_name`
- `spring_session_attributes_session_primary_id_not_null` (`n`): `NOT NULL session_primary_id`
- `spring_session_attributes_pk` (`p`): `PRIMARY KEY (session_primary_id, attribute_name)`

**Indexes:**

- `spring_session_attributes_ix1`: `CREATE INDEX spring_session_attributes_ix1 ON public.spring_session_attributes USING btree (session_primary_id)`
- `spring_session_attributes_pk`: `CREATE UNIQUE INDEX spring_session_attributes_pk ON public.spring_session_attributes USING btree (session_primary_id, attribute_name)`

## `stream_assets`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `asset_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `session_id` | `uuid` | NO | — |
| 3 | `stream_kind` | `text` | NO | — |
| 4 | `storage_uri` | `text` | NO | — |
| 5 | `sha256_hex` | `character(64)` | NO | — |
| 6 | `byte_size` | `bigint` | NO | — |
| 7 | `sample_rate_hz` | `integer` | NO | — |
| 8 | `created_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `chk_stream_assets_logical_key_only` (`c`): `CHECK (((storage_uri !~ '^(/|[A-Za-z]:|\\\\|file:|https?:|s3:)'::text) AND (storage_uri !~ '\.\.'::text)))`
- `stream_assets_byte_size_check` (`c`): `CHECK ((byte_size > 0))`
- `stream_assets_sample_rate_hz_check` (`c`): `CHECK ((sample_rate_hz > 0))`
- `stream_assets_sha256_hex_check` (`c`): `CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text))`
- `stream_assets_stream_kind_check` (`c`): `CHECK ((stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text])))`
- `stream_assets_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `stream_assets_asset_id_not_null` (`n`): `NOT NULL asset_id`
- `stream_assets_byte_size_not_null` (`n`): `NOT NULL byte_size`
- `stream_assets_created_at_not_null` (`n`): `NOT NULL created_at`
- `stream_assets_sample_rate_hz_not_null` (`n`): `NOT NULL sample_rate_hz`
- `stream_assets_session_id_not_null` (`n`): `NOT NULL session_id`
- `stream_assets_sha256_hex_not_null` (`n`): `NOT NULL sha256_hex`
- `stream_assets_storage_uri_not_null` (`n`): `NOT NULL storage_uri`
- `stream_assets_stream_kind_not_null` (`n`): `NOT NULL stream_kind`
- `stream_assets_pkey` (`p`): `PRIMARY KEY (asset_id)`
- `stream_assets_session_id_stream_kind_key` (`u`): `UNIQUE (session_id, stream_kind)`

**Indexes:**

- `stream_assets_pkey`: `CREATE UNIQUE INDEX stream_assets_pkey ON public.stream_assets USING btree (asset_id)`
- `stream_assets_session_id_stream_kind_key`: `CREATE UNIQUE INDEX stream_assets_session_id_stream_kind_key ON public.stream_assets USING btree (session_id, stream_kind)`

## `study_asset_versions`

- **Sensitivity:** Research Signal / AI Provenance
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `asset_version_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `session_id` | `uuid` | NO | — |
| 4 | `stream_kind` | `text` | YES | — |
| 5 | `logical_channel_key` | `text` | NO | — |
| 6 | `version_number` | `integer` | NO | — |
| 7 | `asset_role` | `text` | NO | `'ORIGINAL'::text` |
| 8 | `source_asset_version_id` | `uuid` | YES | — |
| 9 | `supersedes_version_id` | `uuid` | YES | — |
| 10 | `transformation_provenance_json` | `jsonb` | NO | `'{}'::jsonb` |
| 11 | `original_filename` | `text` | NO | — |
| 12 | `storage_uri` | `text` | NO | — |
| 13 | `sha256_hex` | `character(64)` | NO | — |
| 14 | `byte_size` | `bigint` | NO | — |
| 15 | `detected_format` | `text` | NO | — |
| 16 | `detection_confidence` | `text` | NO | — |
| 17 | `detection_evidence_json` | `jsonb` | NO | `'{}'::jsonb` |
| 18 | `mapping_status` | `text` | NO | — |
| 19 | `sample_rate_hz` | `integer` | YES | — |
| 20 | `duration_seconds` | `double precision` | YES | — |
| 21 | `audio_channels` | `integer` | YES | — |
| 22 | `recording_coverage_start_s` | `double precision` | YES | — |
| 23 | `recording_coverage_end_s` | `double precision` | YES | — |
| 24 | `clock_timezone` | `text` | YES | — |
| 25 | `clock_uncertainty_note` | `text` | YES | — |
| 26 | `validation_status` | `text` | NO | — |
| 27 | `validation_findings_json` | `jsonb` | NO | `'[]'::jsonb` |
| 28 | `upload_idempotency_key` | `text` | YES | — |
| 29 | `uploaded_by_subject` | `text` | NO | — |
| 30 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 31 | `is_current` | `boolean` | NO | `true` |

**Constraints:**

- `chk_sav_coverage_range` (`c`): `CHECK (((recording_coverage_end_s IS NULL) OR (recording_coverage_start_s IS NULL) OR (recording_coverage_end_s >= recording_coverage_start_s)))`
- `chk_sav_derived_requires_source` (`c`): `CHECK (((asset_role <> 'DERIVED'::text) OR (source_asset_version_id IS NOT NULL)))`
- `study_asset_versions_asset_role_check` (`c`): `CHECK ((asset_role = ANY (ARRAY['ORIGINAL'::text, 'DERIVED'::text])))`
- `study_asset_versions_audio_channels_check` (`c`): `CHECK (((audio_channels IS NULL) OR (audio_channels > 0)))`
- `study_asset_versions_byte_size_check` (`c`): `CHECK ((byte_size > 0))`
- `study_asset_versions_clock_timezone_check` (`c`): `CHECK (((clock_timezone IS NULL) OR (char_length(clock_timezone) <= 64)))`
- `study_asset_versions_clock_uncertainty_note_check` (`c`): `CHECK (((clock_uncertainty_note IS NULL) OR (char_length(clock_uncertainty_note) <= 500)))`
- `study_asset_versions_detected_format_check` (`c`): `CHECK ((detected_format = ANY (ARRAY['WAV_PCM16'::text, 'WAV_OTHER'::text, 'CSV'::text, 'JSON'::text, 'UNKNOWN'::text])))`
- `study_asset_versions_detection_confidence_check` (`c`): `CHECK ((detection_confidence = ANY (ARRAY['HIGH'::text, 'MEDIUM'::text, 'LOW'::text, 'AMBIGUOUS'::text, 'MANUAL'::text, 'UNSUPPORTED'::text])))`
- `study_asset_versions_duration_seconds_check` (`c`): `CHECK (((duration_seconds IS NULL) OR (duration_seconds >= (0.0)::double precision)))`
- `study_asset_versions_logical_channel_key_check` (`c`): `CHECK (((char_length(logical_channel_key) >= 1) AND (char_length(logical_channel_key) <= 128)))`
- `study_asset_versions_mapping_status_check` (`c`): `CHECK ((mapping_status = ANY (ARRAY['AUTO_MAPPED'::text, 'NEEDS_MAPPING'::text, 'USER_CONFIRMED'::text, 'REJECTED'::text, 'UNSUPPORTED'::text])))`
- `study_asset_versions_original_filename_check` (`c`): `CHECK (((char_length(original_filename) >= 1) AND (char_length(original_filename) <= 255)))`
- `study_asset_versions_sample_rate_hz_check` (`c`): `CHECK (((sample_rate_hz IS NULL) OR (sample_rate_hz > 0)))`
- `study_asset_versions_sha256_hex_check` (`c`): `CHECK ((sha256_hex ~ '^[a-f0-9]{64}$'::text))`
- `study_asset_versions_storage_uri_check` (`c`): `CHECK (((char_length(storage_uri) >= 1) AND (char_length(storage_uri) <= 512)))`
- `study_asset_versions_stream_kind_check` (`c`): `CHECK (((stream_kind IS NULL) OR (stream_kind = ANY (ARRAY['RAW_AUDIO_WAV'::text, 'SPO2_1HZ_CSV'::text, 'HR_1HZ_CSV'::text, 'ANNOTATIONS_JSON'::text]))))`
- `study_asset_versions_upload_idempotency_key_check` (`c`): `CHECK (((upload_idempotency_key IS NULL) OR (char_length(upload_idempotency_key) <= 128)))`
- `study_asset_versions_uploaded_by_subject_check` (`c`): `CHECK (((char_length(uploaded_by_subject) >= 1) AND (char_length(uploaded_by_subject) <= 255)))`
- `study_asset_versions_validation_status_check` (`c`): `CHECK ((validation_status = ANY (ARRAY['PASS'::text, 'WARNING'::text, 'ERROR'::text, 'UNKNOWN'::text])))`
- `study_asset_versions_version_number_check` (`c`): `CHECK ((version_number >= 1))`
- `fk_sav_session_source_version` (`f`): `FOREIGN KEY (session_id, source_asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT`
- `fk_sav_session_supersedes_version` (`f`): `FOREIGN KEY (session_id, supersedes_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT`
- `study_asset_versions_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `study_asset_versions_source_asset_version_id_fkey` (`f`): `FOREIGN KEY (source_asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT`
- `study_asset_versions_supersedes_version_id_fkey` (`f`): `FOREIGN KEY (supersedes_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT`
- `study_asset_versions_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `study_asset_versions_asset_role_not_null` (`n`): `NOT NULL asset_role`
- `study_asset_versions_asset_version_id_not_null` (`n`): `NOT NULL asset_version_id`
- `study_asset_versions_byte_size_not_null` (`n`): `NOT NULL byte_size`
- `study_asset_versions_created_at_not_null` (`n`): `NOT NULL created_at`
- `study_asset_versions_detected_format_not_null` (`n`): `NOT NULL detected_format`
- `study_asset_versions_detection_confidence_not_null` (`n`): `NOT NULL detection_confidence`
- `study_asset_versions_detection_evidence_json_not_null` (`n`): `NOT NULL detection_evidence_json`
- `study_asset_versions_is_current_not_null` (`n`): `NOT NULL is_current`
- `study_asset_versions_logical_channel_key_not_null` (`n`): `NOT NULL logical_channel_key`
- `study_asset_versions_mapping_status_not_null` (`n`): `NOT NULL mapping_status`
- `study_asset_versions_original_filename_not_null` (`n`): `NOT NULL original_filename`
- `study_asset_versions_session_id_not_null` (`n`): `NOT NULL session_id`
- `study_asset_versions_sha256_hex_not_null` (`n`): `NOT NULL sha256_hex`
- `study_asset_versions_storage_uri_not_null` (`n`): `NOT NULL storage_uri`
- `study_asset_versions_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `study_asset_versions_transformation_provenance_json_not_null` (`n`): `NOT NULL transformation_provenance_json`
- `study_asset_versions_uploaded_by_subject_not_null` (`n`): `NOT NULL uploaded_by_subject`
- `study_asset_versions_validation_findings_json_not_null` (`n`): `NOT NULL validation_findings_json`
- `study_asset_versions_validation_status_not_null` (`n`): `NOT NULL validation_status`
- `study_asset_versions_version_number_not_null` (`n`): `NOT NULL version_number`
- `study_asset_versions_pkey` (`p`): `PRIMARY KEY (asset_version_id)`
- `study_asset_versions_session_id_logical_channel_key_version_key` (`u`): `UNIQUE (session_id, logical_channel_key, version_number)`

**Indexes:**

- `idx_sav_session_current`: `CREATE INDEX idx_sav_session_current ON public.study_asset_versions USING btree (session_id, is_current, created_at DESC)`
- `idx_sav_tenant_session`: `CREATE INDEX idx_sav_tenant_session ON public.study_asset_versions USING btree (tenant_id, session_id)`
- `study_asset_versions_pkey`: `CREATE UNIQUE INDEX study_asset_versions_pkey ON public.study_asset_versions USING btree (asset_version_id)`
- `study_asset_versions_session_id_logical_channel_key_version_key`: `CREATE UNIQUE INDEX study_asset_versions_session_id_logical_channel_key_version_key ON public.study_asset_versions USING btree (session_id, logical_channel_key, version_number)`
- `uq_sav_session_asset_version`: `CREATE UNIQUE INDEX uq_sav_session_asset_version ON public.study_asset_versions USING btree (session_id, asset_version_id)`
- `uq_sav_session_channel_current`: `CREATE UNIQUE INDEX uq_sav_session_channel_current ON public.study_asset_versions USING btree (session_id, logical_channel_key) WHERE (is_current = true)`
- `uq_sav_session_upload_idem`: `CREATE UNIQUE INDEX uq_sav_session_upload_idem ON public.study_asset_versions USING btree (session_id, upload_idempotency_key) WHERE (upload_idempotency_key IS NOT NULL)`

## `tenant_memberships`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `membership_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `user_id` | `uuid` | NO | — |
| 4 | `tenant_role` | `text` | NO | — |
| 5 | `membership_status` | `text` | NO | `'ACTIVE'::text` |
| 6 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 7 | `updated_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `tenant_memberships_membership_status_check` (`c`): `CHECK ((membership_status = ANY (ARRAY['ACTIVE'::text, 'SUSPENDED'::text])))`
- `tenant_memberships_tenant_role_check` (`c`): `CHECK ((tenant_role = ANY (ARRAY['researcher_analyst'::text, 'clinician_reviewer'::text, 'ml_operator'::text, 'patient'::text])))`
- `tenant_memberships_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `tenant_memberships_user_id_fkey` (`f`): `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE`
- `tenant_memberships_created_at_not_null` (`n`): `NOT NULL created_at`
- `tenant_memberships_membership_id_not_null` (`n`): `NOT NULL membership_id`
- `tenant_memberships_membership_status_not_null` (`n`): `NOT NULL membership_status`
- `tenant_memberships_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `tenant_memberships_tenant_role_not_null` (`n`): `NOT NULL tenant_role`
- `tenant_memberships_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `tenant_memberships_user_id_not_null` (`n`): `NOT NULL user_id`
- `tenant_memberships_pkey` (`p`): `PRIMARY KEY (membership_id)`
- `tenant_memberships_tenant_id_user_id_tenant_role_key` (`u`): `UNIQUE (tenant_id, user_id, tenant_role)`

**Indexes:**

- `idx_tenant_memberships_tenant_role`: `CREATE INDEX idx_tenant_memberships_tenant_role ON public.tenant_memberships USING btree (tenant_id, tenant_role, membership_status)`
- `idx_tenant_memberships_user_status`: `CREATE INDEX idx_tenant_memberships_user_status ON public.tenant_memberships USING btree (user_id, membership_status)`
- `tenant_memberships_pkey`: `CREATE UNIQUE INDEX tenant_memberships_pkey ON public.tenant_memberships USING btree (membership_id)`
- `tenant_memberships_tenant_id_user_id_tenant_role_key`: `CREATE UNIQUE INDEX tenant_memberships_tenant_id_user_id_tenant_role_key ON public.tenant_memberships USING btree (tenant_id, user_id, tenant_role)`

## `tenant_patient_links`

- **Sensitivity:** Pseudonymous / Patient Linkage
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `link_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `patient_id` | `uuid` | NO | — |
| 4 | `created_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `tenant_patient_links_patient_id_fkey` (`f`): `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT`
- `tenant_patient_links_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `tenant_patient_links_created_at_not_null` (`n`): `NOT NULL created_at`
- `tenant_patient_links_link_id_not_null` (`n`): `NOT NULL link_id`
- `tenant_patient_links_patient_id_not_null` (`n`): `NOT NULL patient_id`
- `tenant_patient_links_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `tenant_patient_links_pkey` (`p`): `PRIMARY KEY (link_id)`
- `tenant_patient_links_patient_id_key` (`u`): `UNIQUE (patient_id)`

**Indexes:**

- `idx_tenant_patient_links_tenant`: `CREATE INDEX idx_tenant_patient_links_tenant ON public.tenant_patient_links USING btree (tenant_id)`
- `tenant_patient_links_patient_id_key`: `CREATE UNIQUE INDEX tenant_patient_links_patient_id_key ON public.tenant_patient_links USING btree (patient_id)`
- `tenant_patient_links_pkey`: `CREATE UNIQUE INDEX tenant_patient_links_pkey ON public.tenant_patient_links USING btree (link_id)`

## `tenants`

- **Sensitivity:** Platform / Governance Metadata
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `tenant_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_slug` | `text` | NO | — |
| 3 | `display_name` | `text` | NO | — |
| 4 | `tenant_status` | `text` | NO | `'ACTIVE'::text` |
| 5 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 6 | `updated_at` | `timestamp with time zone` | NO | `now()` |

**Constraints:**

- `tenants_tenant_slug_check` (`c`): `CHECK ((tenant_slug ~ '^[a-z0-9][a-z0-9_-]{1,63}$'::text))`
- `tenants_tenant_status_check` (`c`): `CHECK ((tenant_status = ANY (ARRAY['ACTIVE'::text, 'SUSPENDED'::text])))`
- `tenants_created_at_not_null` (`n`): `NOT NULL created_at`
- `tenants_display_name_not_null` (`n`): `NOT NULL display_name`
- `tenants_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `tenants_tenant_slug_not_null` (`n`): `NOT NULL tenant_slug`
- `tenants_tenant_status_not_null` (`n`): `NOT NULL tenant_status`
- `tenants_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `tenants_pkey` (`p`): `PRIMARY KEY (tenant_id)`
- `tenants_tenant_slug_key` (`u`): `UNIQUE (tenant_slug)`

**Indexes:**

- `tenants_pkey`: `CREATE UNIQUE INDEX tenants_pkey ON public.tenants USING btree (tenant_id)`
- `tenants_tenant_slug_key`: `CREATE UNIQUE INDEX tenants_tenant_slug_key ON public.tenants USING btree (tenant_slug)`

## `users`

- **Sensitivity:** Auth / Session / Identity PII
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Standard operational/RLS audit via AuditService

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `user_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `oidc_issuer` | `text` | NO | — |
| 3 | `oidc_subject` | `text` | NO | — |
| 4 | `display_name` | `text` | YES | — |
| 5 | `email` | `text` | YES | — |
| 6 | `account_status` | `text` | NO | — |
| 7 | `activated_at` | `timestamp with time zone` | YES | — |
| 8 | `suspended_at` | `timestamp with time zone` | YES | — |
| 9 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 10 | `updated_at` | `timestamp with time zone` | NO | `now()` |
| 11 | `email_verified` | `boolean` | NO | `false` |
| 12 | `email_verified_at` | `timestamp with time zone` | YES | — |
| 13 | `idp_provisioning_status` | `text` | NO | `'LINKED'::text` |

**Constraints:**

- `chk_users_idp_provisioning_status` (`c`): `CHECK ((idp_provisioning_status = ANY (ARRAY['LINKED'::text, 'INVITED'::text, 'PENDING_VERIFICATION'::text, 'DISABLED'::text])))`
- `users_account_status_check` (`c`): `CHECK ((account_status = ANY (ARRAY['PENDING_ACTIVATION'::text, 'ACTIVE'::text, 'SUSPENDED'::text])))`
- `users_oidc_issuer_check` (`c`): `CHECK ((length(btrim(oidc_issuer)) > 0))`
- `users_oidc_subject_check` (`c`): `CHECK ((length(btrim(oidc_subject)) > 0))`
- `users_account_status_not_null` (`n`): `NOT NULL account_status`
- `users_created_at_not_null` (`n`): `NOT NULL created_at`
- `users_email_verified_not_null` (`n`): `NOT NULL email_verified`
- `users_idp_provisioning_status_not_null` (`n`): `NOT NULL idp_provisioning_status`
- `users_oidc_issuer_not_null` (`n`): `NOT NULL oidc_issuer`
- `users_oidc_subject_not_null` (`n`): `NOT NULL oidc_subject`
- `users_updated_at_not_null` (`n`): `NOT NULL updated_at`
- `users_user_id_not_null` (`n`): `NOT NULL user_id`
- `users_pkey` (`p`): `PRIMARY KEY (user_id)`
- `users_oidc_issuer_oidc_subject_key` (`u`): `UNIQUE (oidc_issuer, oidc_subject)`

**Indexes:**

- `idx_users_account_status`: `CREATE INDEX idx_users_account_status ON public.users USING btree (account_status)`
- `users_oidc_issuer_oidc_subject_key`: `CREATE UNIQUE INDEX users_oidc_issuer_oidc_subject_key ON public.users USING btree (oidc_issuer, oidc_subject)`
- `users_pkey`: `CREATE UNIQUE INDEX users_pkey ON public.users USING btree (user_id)`

## `workflow_notifications`

- **Sensitivity:** Clinical Workflow / Restricted Comms
- **RLS:** `enabled=True`, `forced=True`
- **Audit / Immutability:** Immutable after approval/creation (trigger enforced); access audited

| # | Column | Type | Nullable | Default |
|---:|---|---|---|---|
| 1 | `notification_id` | `uuid` | NO | `gen_random_uuid()` |
| 2 | `tenant_id` | `uuid` | NO | — |
| 3 | `recipient_user_id` | `uuid` | YES | — |
| 4 | `recipient_subject` | `text` | NO | — |
| 5 | `recipient_role` | `text` | NO | — |
| 6 | `notification_type` | `text` | NO | — |
| 7 | `session_id` | `uuid` | NO | — |
| 8 | `report_id` | `uuid` | YES | — |
| 9 | `title` | `text` | NO | — |
| 10 | `message` | `text` | NO | — |
| 11 | `created_by_subject` | `text` | NO | — |
| 12 | `created_at` | `timestamp with time zone` | NO | `now()` |
| 13 | `read_at` | `timestamp with time zone` | YES | — |
| 14 | `idempotency_key` | `text` | YES | — |

**Constraints:**

- `chk_wn_patient_only_released` (`c`): `CHECK (((recipient_role <> 'patient'::text) OR (notification_type = 'REPORT_RELEASED'::text)))`
- `chk_workflow_notifications_idem_len` (`c`): `CHECK (((idempotency_key IS NULL) OR ((btrim(idempotency_key) <> ''::text) AND (char_length(idempotency_key) <= 160))))`
- `workflow_notifications_created_by_subject_check` (`c`): `CHECK (((char_length(created_by_subject) >= 1) AND (char_length(created_by_subject) <= 255)))`
- `workflow_notifications_message_check` (`c`): `CHECK (((char_length(message) >= 1) AND (char_length(message) <= 1000)))`
- `workflow_notifications_notification_type_check` (`c`): `CHECK ((notification_type = ANY (ARRAY['STUDY_SUBMITTED_FOR_REVIEW'::text, 'STUDY_RETURNED_FOR_CORRECTION'::text, 'STUDY_RESUBMITTED'::text, 'STUDY_REJECTED'::text, 'STUDY_CANCELLED'::text, 'REPORT_APPROVED'::text, 'REPORT_RELEASED'::text, 'REVISION_REQUESTED'::text])))`
- `workflow_notifications_recipient_role_check` (`c`): `CHECK ((recipient_role = ANY (ARRAY['researcher_analyst'::text, 'clinician_reviewer'::text, 'patient'::text])))`
- `workflow_notifications_recipient_subject_check` (`c`): `CHECK (((char_length(recipient_subject) >= 1) AND (char_length(recipient_subject) <= 255)))`
- `workflow_notifications_title_check` (`c`): `CHECK (((char_length(title) >= 1) AND (char_length(title) <= 160)))`
- `fk_wn_session_report` (`f`): `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT`
- `workflow_notifications_recipient_user_id_fkey` (`f`): `FOREIGN KEY (recipient_user_id) REFERENCES users(user_id) ON DELETE CASCADE`
- `workflow_notifications_session_id_fkey` (`f`): `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE`
- `workflow_notifications_tenant_id_fkey` (`f`): `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT`
- `workflow_notifications_created_at_not_null` (`n`): `NOT NULL created_at`
- `workflow_notifications_created_by_subject_not_null` (`n`): `NOT NULL created_by_subject`
- `workflow_notifications_message_not_null` (`n`): `NOT NULL message`
- `workflow_notifications_notification_id_not_null` (`n`): `NOT NULL notification_id`
- `workflow_notifications_notification_type_not_null` (`n`): `NOT NULL notification_type`
- `workflow_notifications_recipient_role_not_null` (`n`): `NOT NULL recipient_role`
- `workflow_notifications_recipient_subject_not_null` (`n`): `NOT NULL recipient_subject`
- `workflow_notifications_session_id_not_null` (`n`): `NOT NULL session_id`
- `workflow_notifications_tenant_id_not_null` (`n`): `NOT NULL tenant_id`
- `workflow_notifications_title_not_null` (`n`): `NOT NULL title`
- `workflow_notifications_pkey` (`p`): `PRIMARY KEY (notification_id)`
- `uq_workflow_notifications_tenant_notif` (`u`): `UNIQUE (tenant_id, notification_id)`

**Indexes:**

- `idx_wn_recipient_unread`: `CREATE INDEX idx_wn_recipient_unread ON public.workflow_notifications USING btree (tenant_id, recipient_subject, read_at, created_at DESC)`
- `uq_workflow_notifications_tenant_idem`: `CREATE UNIQUE INDEX uq_workflow_notifications_tenant_idem ON public.workflow_notifications USING btree (tenant_id, idempotency_key) WHERE (idempotency_key IS NOT NULL)`
- `uq_workflow_notifications_tenant_notif`: `CREATE UNIQUE INDEX uq_workflow_notifications_tenant_notif ON public.workflow_notifications USING btree (tenant_id, notification_id)`
- `workflow_notifications_pkey`: `CREATE UNIQUE INDEX workflow_notifications_pkey ON public.workflow_notifications USING btree (notification_id)`
