# SOMNISENSE ADVANCED — Database Relationship Map (`V1`–`V31`)

- **PostgreSQL Version:** `19.0` | **Tables:** `38` | **Foreign Keys:** `75` | **Policies:** `163`
- **Source SQL SHA-256:** `1c92038abdc719db40ed06687cd05d045ad0ccf167f1c2f2c393d11213a0b5cf` (`310,194` bytes)
- **Historical `V1`–`V25` map:** Preserved unchanged at [`DATABASE_RELATIONSHIP_MAP.md`](DATABASE_RELATIONSHIP_MAP.md).

## 1. Institution, Tenancy & Identity

```mermaid
erDiagram
    tenants {
        uuid tenant_id
        text tenant_slug
        text display_name
        text tenant_status
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
    }
    users {
        uuid user_id
        text oidc_issuer
        text oidc_subject
        text display_name
        text email
        text account_status
        timestamp_with_time_zone activated_at
        timestamp_with_time_zone suspended_at
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
        boolean email_verified
        timestamp_with_time_zone email_verified_at
        string _more_1_cols
    }
    platform_roles {
        uuid platform_role_id
        uuid user_id
        text role_name
        timestamp_with_time_zone granted_at
    }
    tenant_memberships {
        uuid membership_id
        uuid tenant_id
        uuid user_id
        text tenant_role
        text membership_status
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
    }
    spring_session {
        character_36 primary_id
        character_36 session_id
        bigint creation_time
        bigint last_access_time
        integer max_inactive_interval
        bigint expiry_time
        character_varying_512 principal_name
    }
    spring_session_attributes {
        character_36 session_primary_id
        character_varying_200 attribute_name
        bytea attribute_bytes
    }
    oauth2_authorized_client {
        character_varying_100 client_registration_id
        character_varying_512 principal_name
        character_varying_100 access_token_type
        bytea access_token_value
        timestamp_with_time_zone access_token_issued_at
        timestamp_with_time_zone access_token_expires_at
        character_varying_1000 access_token_scopes
        bytea refresh_token_value
        timestamp_with_time_zone refresh_token_issued_at
        timestamp_with_time_zone created_at
    }
    oidc_provider_sessions {
        character_varying_255 client_session_id
        character_varying_512 oidc_issuer
        character_varying_255 oidc_subject
        character_varying_255 oidc_session_id
        text oidc_audiences_json
        character_varying_512 principal_name
        text authorities_json
        text id_token_value
        timestamp_with_time_zone id_token_issued_at
        timestamp_with_time_zone id_token_expires_at
        text id_token_claims_json
        timestamp_with_time_zone created_at
        string _more_1_cols
    }
    audit_logs {
        bigint audit_id
        text actor_subject
        text actor_role
        text action_type
        text target_resource
        uuid request_id
        text outcome
        timestamp_with_time_zone occurred_at
    }
    users ||--o{ platform_roles : "platform_roles_user_id_fkey"
    spring_session ||--o{ spring_session_attributes : "spring_session_attributes_fk"
    tenants ||--o{ tenant_memberships : "tenant_memberships_tenant_id_fkey"
    users ||--o{ tenant_memberships : "tenant_memberships_user_id_fkey"
```

## 2. Patient Registry, Demographics & Consent

```mermaid
erDiagram
    patients {
        uuid patient_id
        text patient_pseudonym
        text cohort_origin
        timestamp_with_time_zone created_at
        uuid tenant_id
        text display_label
        text external_mrn
        text notes_summary
        timestamp_with_time_zone updated_at
        text updated_by_subject
    }
    tenant_patient_links {
        uuid link_id
        uuid tenant_id
        uuid patient_id
        timestamp_with_time_zone created_at
    }
    patient_user_links {
        uuid link_id
        uuid patient_id
        uuid user_id
        text link_status
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
        uuid verified_by_user_id
        text verified_by_subject
        text verification_method
        timestamp_with_time_zone verified_at
        text verification_notes_summary
    }
    patient_consent_events {
        uuid consent_event_id
        uuid tenant_id
        uuid patient_id
        uuid user_id
        text consent_scope
        text event_type
        text policy_version
        text actor_subject
        uuid request_id
        timestamp_with_time_zone occurred_at
    }
    patient_profiles {
        uuid patient_id
        uuid tenant_id
        text hospital_mrn
        text first_name
        text middle_name
        text last_name
        date date_of_birth
        text sex
        text gender
        text blood_group
        text preferred_language
        text profile_photo_object_key
        string _more_7_cols
    }
    patient_contacts {
        uuid patient_id
        uuid tenant_id
        text primary_phone
        text secondary_phone
        text email
        text address_line
        text city
        text state_region
        text postal_code
        text country
        text emergency_contact_name
        text emergency_contact_relationship
        string _more_5_cols
    }
    patient_medications {
        uuid medication_id
        uuid patient_id
        uuid tenant_id
        text medication_name
        text dosage
        text frequency
        text status
        text source
        text notes
        timestamp_with_time_zone recorded_at
        text recorded_by_subject
        timestamp_with_time_zone updated_at
        string _more_1_cols
    }
    patient_allergies {
        uuid allergy_id
        uuid patient_id
        uuid tenant_id
        text substance
        text reaction
        text severity
        text verification_status
        text source
        text notes
        timestamp_with_time_zone recorded_at
        text recorded_by_subject
        timestamp_with_time_zone updated_at
        string _more_1_cols
    }
    patient_clinical_context {
        uuid patient_id
        uuid tenant_id
        text existing_conditions
        text previous_diagnoses
        text previous_surgeries
        text cardiovascular_history
        text respiratory_history
        text diabetes_history
        text family_history
        text smoking_history
        text alcohol_use_history
        text reason_for_study
        string _more_16_cols
    }
    patients ||--o{ patient_allergies : "patient_allergies_patient_id_fkey"
    patients ||--o{ patient_clinical_context : "patient_clinical_context_patient_id_fkey"
    patients ||--o{ patient_consent_events : "patient_consent_events_patient_id_fkey"
    patients ||--o{ patient_contacts : "patient_contacts_patient_id_fkey"
    patients ||--o{ patient_medications : "patient_medications_patient_id_fkey"
    patients ||--o{ patient_profiles : "patient_profiles_merged_into_patient_id_fkey"
    patients ||--o{ patient_profiles : "patient_profiles_patient_id_fkey"
    patients ||--o{ patient_user_links : "patient_user_links_patient_id_fkey"
    patients ||--o{ tenant_patient_links : "tenant_patient_links_patient_id_fkey"
```

## 3. Professional Profiles & Care Assignments

```mermaid
erDiagram
    users {
        uuid user_id
        text oidc_issuer
        text oidc_subject
        text display_name
        text email
        text account_status
        timestamp_with_time_zone activated_at
        timestamp_with_time_zone suspended_at
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
        boolean email_verified
        timestamp_with_time_zone email_verified_at
        string _more_1_cols
    }
    tenants {
        uuid tenant_id
        text tenant_slug
        text display_name
        text tenant_status
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
    }
    professional_profiles {
        uuid user_id
        uuid primary_tenant_id
        text display_name
        text designation
        text department
        text specialty
        text registration_identifier
        text credential_verification_status
        text credential_verified_by_subject
        timestamp_with_time_zone credential_verified_at
        text credential_verification_notes
        timestamp_with_time_zone created_at
        string _more_3_cols
    }
    patient_care_assignments {
        uuid assignment_id
        uuid tenant_id
        uuid patient_id
        uuid clinician_user_id
        text assignment_role
        text assignment_status
        timestamp_with_time_zone assigned_at
        text assigned_by_subject
        timestamp_with_time_zone ended_at
        text ended_by_subject
        text reason
        text end_reason
    }
    session_reviewer_assignments {
        uuid assignment_id
        uuid session_id
        text reviewer_subject
        timestamp_with_time_zone assigned_at
    }
    users ||--o{ patient_care_assignments : "patient_care_assignments_clinician_user_id_fkey"
    tenants ||--o{ patient_care_assignments : "patient_care_assignments_tenant_id_fkey"
    tenants ||--o{ professional_profiles : "professional_profiles_primary_tenant_id_fkey"
    users ||--o{ professional_profiles : "professional_profiles_user_id_fkey"
```

## 4. Sleep Studies, Sessions & Immutable Assets

```mermaid
erDiagram
    patients {
        uuid patient_id
        text patient_pseudonym
        text cohort_origin
        timestamp_with_time_zone created_at
        uuid tenant_id
        text display_label
        text external_mrn
        text notes_summary
        timestamp_with_time_zone updated_at
        text updated_by_subject
    }
    recording_sessions {
        uuid session_id
        uuid patient_id
        text owner_subject
        text lifecycle_status
        text sync_contract
        double_precision sync_slope
        double_precision sync_intercept_s
        double_precision duration_seconds
        timestamp_with_time_zone purge_due_at
        timestamp_with_time_zone purged_at
        timestamp_with_time_zone ingested_at
        timestamp_with_time_zone finalized_at
        string _more_18_cols
    }
    session_tenant_map {
        uuid session_id
        uuid tenant_id
        timestamp_with_time_zone mapped_at
    }
    session_owner_user_map {
        uuid session_id
        uuid owner_user_id
        timestamp_with_time_zone mapped_at
    }
    stream_assets {
        uuid asset_id
        uuid session_id
        text stream_kind
        text storage_uri
        character_64 sha256_hex
        bigint byte_size
        integer sample_rate_hz
        timestamp_with_time_zone created_at
    }
    study_asset_versions {
        uuid asset_version_id
        uuid tenant_id
        uuid session_id
        text stream_kind
        text logical_channel_key
        integer version_number
        text asset_role
        uuid source_asset_version_id
        uuid supersedes_version_id
        jsonb transformation_provenance_json
        text original_filename
        text storage_uri
        string _more_19_cols
    }
    asset_mapping_decisions {
        uuid decision_id
        uuid tenant_id
        uuid session_id
        uuid asset_version_id
        text prior_stream_kind
        text assigned_stream_kind
        text timestamp_column
        text measurement_column
        text timezone_override
        text decision_source
        text rationale
        text decided_by_subject
        string _more_1_cols
    }
    study_asset_versions ||--o{ asset_mapping_decisions : "asset_mapping_decisions_asset_version_id_fkey"
    recording_sessions ||--o{ asset_mapping_decisions : "asset_mapping_decisions_session_id_fkey"
    study_asset_versions ||--o{ asset_mapping_decisions : "fk_amd_session_asset_version"
    patients ||--o{ recording_sessions : "recording_sessions_patient_id_fkey"
    recording_sessions ||--o{ session_owner_user_map : "session_owner_user_map_session_id_fkey"
    recording_sessions ||--o{ session_tenant_map : "session_tenant_map_session_id_fkey"
    recording_sessions ||--o{ stream_assets : "stream_assets_session_id_fkey"
    study_asset_versions ||--o{ study_asset_versions : "fk_sav_session_source_version"
    study_asset_versions ||--o{ study_asset_versions : "fk_sav_session_supersedes_version"
    recording_sessions ||--o{ study_asset_versions : "study_asset_versions_session_id_fkey"
    study_asset_versions ||--o{ study_asset_versions : "study_asset_versions_source_asset_version_id_fkey"
    study_asset_versions ||--o{ study_asset_versions : "study_asset_versions_supersedes_version_id_fkey"
```

## 5. Quality Assessment & Inference Queue

```mermaid
erDiagram
    recording_sessions {
        uuid session_id
        uuid patient_id
        text owner_subject
        text lifecycle_status
        text sync_contract
        double_precision sync_slope
        double_precision sync_intercept_s
        double_precision duration_seconds
        timestamp_with_time_zone purge_due_at
        timestamp_with_time_zone purged_at
        timestamp_with_time_zone ingested_at
        timestamp_with_time_zone finalized_at
        string _more_18_cols
    }
    signal_quality_assessments {
        uuid qc_id
        uuid session_id
        text qc_schema_version
        real valid_audio_pct
        real valid_spo2_pct
        real clipped_masked_pct
        jsonb feature_quantiles
        timestamp_with_time_zone assessed_at
    }
    prediction_runs {
        uuid run_id
        uuid session_id
        uuid model_version_id
        text job_status
        text calibration_status
        text sync_contract_used
        text operating_regime
        text qc_rule_profile
        boolean apply_quality_safety_rules
        character_64 calibrator_sha256
        jsonb hysteresis_config
        jsonb hard_quality_masked_reasons
        string _more_31_cols
    }
    signal_quality_assessments ||--o{ prediction_runs : "fk_prediction_runs_session_quality"
    recording_sessions ||--o{ prediction_runs : "prediction_runs_session_id_fkey"
    recording_sessions ||--o{ signal_quality_assessments : "signal_quality_assessments_session_id_fkey"
```

## 6. Model Provenance & Prediction Results

```mermaid
erDiagram
    model_versions {
        uuid model_version_id
        text model_tag
        text architecture
        text calibration_kind
        character_64 bundle_sha256
        character_64 calibrator_sha256
        text manifest_uri
        boolean active_for_research
        timestamp_with_time_zone created_at
    }
    prediction_runs {
        uuid run_id
        uuid session_id
        uuid model_version_id
        text job_status
        text calibration_status
        text sync_contract_used
        text operating_regime
        text qc_rule_profile
        boolean apply_quality_safety_rules
        character_64 calibrator_sha256
        jsonb hysteresis_config
        jsonb hard_quality_masked_reasons
        string _more_31_cols
    }
    prediction_run_asset_inputs {
        uuid input_id
        uuid tenant_id
        uuid session_id
        uuid run_id
        text stream_kind
        text asset_source
        uuid asset_version_id
        uuid legacy_stream_asset_id
        integer version_number
        text storage_uri
        character_64 sha256_hex
        bigint byte_size
        string _more_4_cols
    }
    study_asset_versions {
        uuid asset_version_id
        uuid tenant_id
        uuid session_id
        text stream_kind
        text logical_channel_key
        integer version_number
        text asset_role
        uuid source_asset_version_id
        uuid supersedes_version_id
        jsonb transformation_provenance_json
        text original_filename
        text storage_uri
        string _more_19_cols
    }
    predicted_event_intervals {
        uuid interval_id
        uuid run_id
        double_precision onset_rel_s
        double_precision offset_rel_s
        real peak_prob
        real mean_prob
        boolean used_audio_branch
    }
    prediction_runs ||--o{ predicted_event_intervals : "predicted_event_intervals_run_id_fkey"
    study_asset_versions ||--o{ prediction_run_asset_inputs : "fk_prai_session_asset_version"
    prediction_runs ||--o{ prediction_run_asset_inputs : "fk_prai_session_run"
    model_versions ||--o{ prediction_runs : "prediction_runs_model_version_id_fkey"
    study_asset_versions ||--o{ study_asset_versions : "fk_sav_session_source_version"
    study_asset_versions ||--o{ study_asset_versions : "fk_sav_session_supersedes_version"
    study_asset_versions ||--o{ study_asset_versions : "study_asset_versions_source_asset_version_id_fkey"
    study_asset_versions ||--o{ study_asset_versions : "study_asset_versions_supersedes_version_id_fkey"
```

## 7. Clinical Review & Versioned Reports

```mermaid
erDiagram
    recording_sessions {
        uuid session_id
        uuid patient_id
        text owner_subject
        text lifecycle_status
        text sync_contract
        double_precision sync_slope
        double_precision sync_intercept_s
        double_precision duration_seconds
        timestamp_with_time_zone purge_due_at
        timestamp_with_time_zone purged_at
        timestamp_with_time_zone ingested_at
        timestamp_with_time_zone finalized_at
        string _more_18_cols
    }
    patients {
        uuid patient_id
        text patient_pseudonym
        text cohort_origin
        timestamp_with_time_zone created_at
        uuid tenant_id
        text display_label
        text external_mrn
        text notes_summary
        timestamp_with_time_zone updated_at
        text updated_by_subject
    }
    clinical_reports {
        uuid report_id
        uuid tenant_id
        uuid session_id
        uuid patient_id
        uuid prediction_run_id
        integer version_number
        uuid supersedes_report_id
        text report_status
        boolean is_current_version
        integer version_lock
        text model_tag
        character_64 model_bundle_sha256
        string _more_29_cols
    }
    clinical_review_events {
        uuid event_id
        uuid tenant_id
        uuid session_id
        uuid report_id
        text event_type
        text from_status
        text to_status
        text clinical_note
        text actor_subject
        text actor_role
        uuid request_id
        timestamp_with_time_zone created_at
    }
    patients ||--o{ clinical_reports : "clinical_reports_patient_id_fkey"
    recording_sessions ||--o{ clinical_reports : "clinical_reports_session_id_fkey"
    recording_sessions ||--o{ clinical_reports : "fk_cr_session_patient"
    clinical_reports ||--o{ clinical_reports : "fk_cr_session_supersedes"
    recording_sessions ||--o{ clinical_review_events : "clinical_review_events_session_id_fkey"
    clinical_reports ||--o{ clinical_review_events : "fk_cre_session_report"
    patients ||--o{ recording_sessions : "recording_sessions_patient_id_fkey"
```

## 8. Notifications, Delivery Attempts & Transactional Outbox

```mermaid
erDiagram
    tenants {
        uuid tenant_id
        text tenant_slug
        text display_name
        text tenant_status
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
    }
    users {
        uuid user_id
        text oidc_issuer
        text oidc_subject
        text display_name
        text email
        text account_status
        timestamp_with_time_zone activated_at
        timestamp_with_time_zone suspended_at
        timestamp_with_time_zone created_at
        timestamp_with_time_zone updated_at
        boolean email_verified
        timestamp_with_time_zone email_verified_at
        string _more_1_cols
    }
    recording_sessions {
        uuid session_id
        uuid patient_id
        text owner_subject
        text lifecycle_status
        text sync_contract
        double_precision sync_slope
        double_precision sync_intercept_s
        double_precision duration_seconds
        timestamp_with_time_zone purge_due_at
        timestamp_with_time_zone purged_at
        timestamp_with_time_zone ingested_at
        timestamp_with_time_zone finalized_at
        string _more_18_cols
    }
    clinical_reports {
        uuid report_id
        uuid tenant_id
        uuid session_id
        uuid patient_id
        uuid prediction_run_id
        integer version_number
        uuid supersedes_report_id
        text report_status
        boolean is_current_version
        integer version_lock
        text model_tag
        character_64 model_bundle_sha256
        string _more_29_cols
    }
    workflow_notifications {
        uuid notification_id
        uuid tenant_id
        uuid recipient_user_id
        text recipient_subject
        text recipient_role
        text notification_type
        uuid session_id
        uuid report_id
        text title
        text message
        text created_by_subject
        timestamp_with_time_zone created_at
        string _more_2_cols
    }
    notification_delivery_attempts {
        uuid attempt_id
        uuid notification_id
        uuid tenant_id
        text channel
        text delivery_status
        text provider
        text provider_message_ref
        text error_code
        text idempotency_key
        timestamp_with_time_zone attempted_at
    }
    notification_outbox {
        uuid outbox_id
        uuid tenant_id
        uuid notification_id
        text channel
        text template_code
        uuid recipient_user_id
        text recipient_address
        text idempotency_key
        text status
        integer attempt_count
        integer max_attempts
        timestamp_with_time_zone next_attempt_at
        string _more_6_cols
    }
    recording_sessions ||--o{ clinical_reports : "clinical_reports_session_id_fkey"
    tenants ||--o{ clinical_reports : "clinical_reports_tenant_id_fkey"
    recording_sessions ||--o{ clinical_reports : "fk_cr_session_patient"
    clinical_reports ||--o{ clinical_reports : "fk_cr_session_supersedes"
    workflow_notifications ||--o{ notification_delivery_attempts : "fk_nda_tenant_notification"
    tenants ||--o{ notification_delivery_attempts : "notification_delivery_attempts_tenant_id_fkey"
    workflow_notifications ||--o{ notification_outbox : "fk_outbox_tenant_notification"
    users ||--o{ notification_outbox : "notification_outbox_recipient_user_id_fkey"
    tenants ||--o{ notification_outbox : "notification_outbox_tenant_id_fkey"
    tenants ||--o{ recording_sessions : "recording_sessions_tenant_id_fkey"
    clinical_reports ||--o{ workflow_notifications : "fk_wn_session_report"
    users ||--o{ workflow_notifications : "workflow_notifications_recipient_user_id_fkey"
    recording_sessions ||--o{ workflow_notifications : "workflow_notifications_session_id_fkey"
    tenants ||--o{ workflow_notifications : "workflow_notifications_tenant_id_fkey"
```

## Complete Database-Enforced Foreign Key Catalog

| Table | Constraint | Referenced Table | Definition |
|---|---|---|---|
| `asset_mapping_decisions` | `asset_mapping_decisions_asset_version_id_fkey` | `study_asset_versions` | `FOREIGN KEY (asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` |
| `asset_mapping_decisions` | `asset_mapping_decisions_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `asset_mapping_decisions` | `asset_mapping_decisions_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `asset_mapping_decisions` | `fk_amd_session_asset_version` | `study_asset_versions` | `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` |
| `clinical_reports` | `clinical_reports_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` |
| `clinical_reports` | `clinical_reports_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `clinical_reports` | `clinical_reports_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `clinical_reports` | `fk_cr_session_patient` | `recording_sessions` | `FOREIGN KEY (session_id, patient_id) REFERENCES recording_sessions(session_id, patient_id) ON DELETE RESTRICT` |
| `clinical_reports` | `fk_cr_session_run` | `prediction_runs` | `FOREIGN KEY (session_id, prediction_run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE RESTRICT` |
| `clinical_reports` | `fk_cr_session_supersedes` | `clinical_reports` | `FOREIGN KEY (session_id, supersedes_report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` |
| `clinical_review_events` | `clinical_review_events_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `clinical_review_events` | `clinical_review_events_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `clinical_review_events` | `fk_cre_session_report` | `clinical_reports` | `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` |
| `notification_delivery_attempts` | `fk_nda_tenant_notification` | `workflow_notifications` | `FOREIGN KEY (tenant_id, notification_id) REFERENCES workflow_notifications(tenant_id, notification_id) ON DELETE RESTRICT` |
| `notification_delivery_attempts` | `notification_delivery_attempts_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `notification_outbox` | `fk_outbox_tenant_notification` | `workflow_notifications` | `FOREIGN KEY (tenant_id, notification_id) REFERENCES workflow_notifications(tenant_id, notification_id) ON DELETE RESTRICT` |
| `notification_outbox` | `notification_outbox_recipient_user_id_fkey` | `users` | `FOREIGN KEY (recipient_user_id) REFERENCES users(user_id) ON DELETE SET NULL` |
| `notification_outbox` | `notification_outbox_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `patient_allergies` | `patient_allergies_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)` |
| `patient_allergies` | `patient_allergies_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `patient_care_assignments` | `patient_care_assignments_clinician_user_id_fkey` | `users` | `FOREIGN KEY (clinician_user_id) REFERENCES users(user_id)` |
| `patient_care_assignments` | `patient_care_assignments_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)` |
| `patient_care_assignments` | `patient_care_assignments_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `patient_clinical_context` | `patient_clinical_context_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)` |
| `patient_clinical_context` | `patient_clinical_context_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `patient_consent_events` | `patient_consent_events_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` |
| `patient_consent_events` | `patient_consent_events_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `patient_consent_events` | `patient_consent_events_user_id_fkey` | `users` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE RESTRICT` |
| `patient_contacts` | `patient_contacts_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)` |
| `patient_contacts` | `patient_contacts_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `patient_medications` | `patient_medications_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)` |
| `patient_medications` | `patient_medications_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `patient_profiles` | `patient_profiles_merged_into_patient_id_fkey` | `patients` | `FOREIGN KEY (merged_into_patient_id) REFERENCES patients(patient_id)` |
| `patient_profiles` | `patient_profiles_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id)` |
| `patient_profiles` | `patient_profiles_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)` |
| `patient_user_links` | `patient_user_links_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` |
| `patient_user_links` | `patient_user_links_user_id_fkey` | `users` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` |
| `patient_user_links` | `patient_user_links_verified_by_user_id_fkey` | `users` | `FOREIGN KEY (verified_by_user_id) REFERENCES users(user_id)` |
| `patients` | `patients_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `platform_roles` | `platform_roles_user_id_fkey` | `users` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` |
| `predicted_event_intervals` | `predicted_event_intervals_run_id_fkey` | `prediction_runs` | `FOREIGN KEY (run_id) REFERENCES prediction_runs(run_id) ON DELETE CASCADE` |
| `prediction_run_asset_inputs` | `fk_prai_session_asset_version` | `study_asset_versions` | `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` |
| `prediction_run_asset_inputs` | `fk_prai_session_run` | `prediction_runs` | `FOREIGN KEY (session_id, run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE CASCADE` |
| `prediction_run_asset_inputs` | `prediction_run_asset_inputs_legacy_stream_asset_id_fkey` | `stream_assets` | `FOREIGN KEY (legacy_stream_asset_id) REFERENCES stream_assets(asset_id) ON DELETE RESTRICT` |
| `prediction_run_asset_inputs` | `prediction_run_asset_inputs_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `prediction_run_asset_inputs` | `prediction_run_asset_inputs_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `prediction_runs` | `fk_prediction_runs_session_quality` | `signal_quality_assessments` | `FOREIGN KEY (session_id, quality_assessment_id) REFERENCES signal_quality_assessments(session_id, qc_id) ON DELETE CASCADE` |
| `prediction_runs` | `prediction_runs_model_version_id_fkey` | `model_versions` | `FOREIGN KEY (model_version_id) REFERENCES model_versions(model_version_id)` |
| `prediction_runs` | `prediction_runs_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `professional_profiles` | `professional_profiles_primary_tenant_id_fkey` | `tenants` | `FOREIGN KEY (primary_tenant_id) REFERENCES tenants(tenant_id)` |
| `professional_profiles` | `professional_profiles_user_id_fkey` | `users` | `FOREIGN KEY (user_id) REFERENCES users(user_id)` |
| `recording_sessions` | `recording_sessions_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` |
| `recording_sessions` | `recording_sessions_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `session_owner_user_map` | `session_owner_user_map_owner_user_id_fkey` | `users` | `FOREIGN KEY (owner_user_id) REFERENCES users(user_id) ON DELETE RESTRICT` |
| `session_owner_user_map` | `session_owner_user_map_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `session_reviewer_assignments` | `session_reviewer_assignments_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `session_tenant_map` | `session_tenant_map_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `session_tenant_map` | `session_tenant_map_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `signal_quality_assessments` | `signal_quality_assessments_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `spring_session_attributes` | `spring_session_attributes_fk` | `spring_session` | `FOREIGN KEY (session_primary_id) REFERENCES spring_session(primary_id) ON DELETE CASCADE` |
| `stream_assets` | `stream_assets_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `study_asset_versions` | `fk_sav_session_source_version` | `study_asset_versions` | `FOREIGN KEY (session_id, source_asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` |
| `study_asset_versions` | `fk_sav_session_supersedes_version` | `study_asset_versions` | `FOREIGN KEY (session_id, supersedes_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` |
| `study_asset_versions` | `study_asset_versions_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `study_asset_versions` | `study_asset_versions_source_asset_version_id_fkey` | `study_asset_versions` | `FOREIGN KEY (source_asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` |
| `study_asset_versions` | `study_asset_versions_supersedes_version_id_fkey` | `study_asset_versions` | `FOREIGN KEY (supersedes_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` |
| `study_asset_versions` | `study_asset_versions_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `tenant_memberships` | `tenant_memberships_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `tenant_memberships` | `tenant_memberships_user_id_fkey` | `users` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` |
| `tenant_patient_links` | `tenant_patient_links_patient_id_fkey` | `patients` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` |
| `tenant_patient_links` | `tenant_patient_links_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |
| `workflow_notifications` | `fk_wn_session_report` | `clinical_reports` | `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` |
| `workflow_notifications` | `workflow_notifications_recipient_user_id_fkey` | `users` | `FOREIGN KEY (recipient_user_id) REFERENCES users(user_id) ON DELETE CASCADE` |
| `workflow_notifications` | `workflow_notifications_session_id_fkey` | `recording_sessions` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` |
| `workflow_notifications` | `workflow_notifications_tenant_id_fkey` | `tenants` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` |

## Explicit Non-FK Logical Relationships

| Source Table.Column | Logical Target | Rationale |
|---|---|---|
| `recording_sessions.owner_subject` | `users.oidc_subject` | Decouples OIDC subject ownership from mutable user metadata. |
| `session_reviewer_assignments.reviewer_subject` | `users.oidc_subject` | Subject-based reviewer scoping for RLS predicates. |
| `clinical_reports.prediction_run_id` | `prediction_runs.run_id` | Optional snapshot link (manual reviews may have no AI run). |
| `workflow_notifications.recipient_subject` | `users.oidc_subject` | Recipient-isolated RLS matching without exposing `users` table. |
| `audit_logs.actor_subject` | `users.oidc_subject` | Preserves immutable audit trail even if user records change. |
