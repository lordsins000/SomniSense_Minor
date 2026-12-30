# SOMNISENSE ADVANCED — Database Relationship Map (`V1`–`V25`)

All relationships shown in the Mermaid ER diagrams below are **database-enforced foreign key constraints** verified directly from `pg_constraint` on a fresh PostgreSQL 19.0 `V1`–`V25` database (**53 FK constraints** across **29 tables**). Logical relationships that have **no** FK constraint are separated explicitly in Section 6.

Companion docs: [`../DATABASE_SCHEMA_REFERENCE.md`](../DATABASE_SCHEMA_REFERENCE.md) | [`SOMNISENSE_SCHEMA_V1_V25.sql`](SOMNISENSE_SCHEMA_V1_V25.sql) | [`schema_inventory_v1_v25.json`](schema_inventory_v1_v25.json)

---

## 1. Multi-Tenancy, Identity & OIDC BFF Sessions

```mermaid
erDiagram
    tenants ||--o{ tenant_memberships : "has members"
    users ||--o{ tenant_memberships : "holds role in"
    users ||--o{ platform_roles : "holds platform role"
    spring_session ||--o{ spring_session_attributes : "stores attrs"
    tenants ||--o{ tenant_patient_links : "scopes patient"
    tenants ||--o{ session_tenant_map : "scopes session"
    users ||--o{ session_owner_user_map : "owns session"
    oidc_provider_sessions {
        uuid oidc_session_record_id PK
        varchar client_session_id "logical -> spring_session"
        varchar oidc_subject "logical -> users.oidc_subject"
    }
    oauth2_authorized_client {
        varchar client_registration_id PK
        varchar principal_name PK "logical -> users.oidc_subject"
    }
```

---

## 2. Patient Registry, Account Linking & Consent

```mermaid
erDiagram
    tenants ||--o{ patients : "owns (RESTRICT)"
    tenants ||--o{ tenant_patient_links : "maps (RESTRICT)"
    patients ||--o| tenant_patient_links : "RLS projection (RESTRICT)"
    patients ||--o{ patient_user_links : "portal link (RESTRICT)"
    users ||--o{ patient_user_links : "linked account (CASCADE)"
    patients ||--o{ patient_consent_events : "consent history (RESTRICT)"
    tenants ||--o{ patient_consent_events : "tenant scope (RESTRICT)"
    users ||--o{ patient_consent_events : "subject user (RESTRICT)"
```

> **1:1 Active Portal Link Rule (V13):** Partial unique indexes restrict active `patient_user_links` to at most one active user per patient and one active patient per user. Trigger `trg_patient_user_links_non_synthetic` forbids linking `SYNTHETIC_SIM` / `ADV_SIM_*` records.

---

## 3. Studies / Recording Sessions, Assets & Immutable Versioning

```mermaid
erDiagram
    tenants ||--o{ recording_sessions : "scopes (RESTRICT)"
    patients ||--o{ recording_sessions : "studies (RESTRICT)"
    recording_sessions ||--o| session_tenant_map : "RLS map (CASCADE)"
    recording_sessions ||--o| session_owner_user_map : "owner map (CASCADE)"
    recording_sessions ||--o{ session_reviewer_assignments : "assigned reviewers (CASCADE)"
    recording_sessions ||--o{ stream_assets : "legacy assets (CASCADE)"
    recording_sessions ||--o{ study_asset_versions : "P2 assets (CASCADE)"
    tenants ||--o{ study_asset_versions : "tenant scope (RESTRICT)"
    study_asset_versions ||--o{ study_asset_versions : "supersedes / source version"
    recording_sessions ||--o{ asset_mapping_decisions : "mapping audit (CASCADE)"
    tenants ||--o{ asset_mapping_decisions : "tenant scope (RESTRICT)"
    study_asset_versions ||--o{ asset_mapping_decisions : "decides channel (composite FK)"
```

---

## 4. Signal Quality, Model Registry & Durable Inference

```mermaid
erDiagram
    recording_sessions ||--o{ signal_quality_assessments : "QC runs (CASCADE)"
    recording_sessions ||--o{ prediction_runs : "inference runs (CASCADE)"
    model_versions ||--o{ prediction_runs : "model used (NO ACTION)"
    signal_quality_assessments ||--o{ prediction_runs : "authorizes (composite FK)"
    prediction_runs ||--o{ predicted_event_intervals : "events (CASCADE)"
    prediction_runs ||--o{ prediction_run_asset_inputs : "pinned inputs (composite FK)"
    recording_sessions ||--o{ prediction_run_asset_inputs : "session scope (CASCADE)"
    tenants ||--o{ prediction_run_asset_inputs : "tenant scope (RESTRICT)"
    study_asset_versions ||--o{ prediction_run_asset_inputs : "source version (composite FK)"
    stream_assets ||--o{ prediction_run_asset_inputs : "optional legacy asset (RESTRICT)"
    inference_resource_leases {
        text resource_name PK
        text owner_id "logical worker instance"
        bigint fencing_token
    }
```

---

## 5. Clinical Workflow, Reporting, Notifications & Audit

```mermaid
erDiagram
    tenants ||--o{ clinical_reports : "tenant scope (RESTRICT)"
    patients ||--o{ clinical_reports : "subject patient (RESTRICT)"
    recording_sessions ||--o{ clinical_reports : "study (composite session+patient FK)"
    prediction_runs ||--o{ clinical_reports : "optional AI run (composite FK)"
    clinical_reports ||--o{ clinical_reports : "supersedes (composite FK)"
    recording_sessions ||--o{ clinical_review_events : "workflow audit (CASCADE)"
    tenants ||--o{ clinical_review_events : "tenant scope (RESTRICT)"
    clinical_reports ||--o{ clinical_review_events : "optional report (composite FK)"
    tenants ||--o{ workflow_notifications : "tenant scope (RESTRICT)"
    recording_sessions ||--o{ workflow_notifications : "study (CASCADE)"
    users ||--o{ workflow_notifications : "recipient user (CASCADE)"
    clinical_reports ||--o{ workflow_notifications : "optional report (composite FK)"
    audit_logs {
        bigint audit_id PK
        text actor_subject "logical actor string"
        text target_resource "logical target ref"
    }
```

---

## 6. Logical Relationships Without Foreign-Key Constraints

These columns intentionally avoid FK constraints (preserving append-only history, OIDC decoupling, or external object-store references):

| Table | Column(s) | Logical Target | Rationale |
|---|---|---|---|
| `recording_sessions` | `owner_subject`, `updated_by_subject`, `clinical_review_submitted_by`, `clinical_assigned_doctor_subject`, `clinical_status_updated_by` | `users.oidc_subject` | Decouples immutable history from user deletions; `session_owner_user_map.owner_user_id` enforces FK ownership. |
| `session_reviewer_assignments` | `reviewer_subject` | `users.oidc_subject` | Matches `current_somnisense_actor_subject()` in RLS policies without querying `users`. |
| `clinical_reports` | `created_by_subject`, `updated_by_subject`, `approved_by_subject`, `rejected_by_subject`, `released_by_subject` | `users.oidc_subject` | Preserves immutable clinical attribution across user lifecycle changes. |
| `clinical_review_events` | `actor_subject`, `request_id` | `users.oidc_subject` / HTTP trace UUID | Append-only audit attribution. |
| `study_asset_versions` | `uploaded_by_subject`, `logical_channel_key`, `upload_idempotency_key` | `users.oidc_subject` / logical channel & idempotency keys | Immutable provenance; idempotency enforced via index/constraints. |
| `asset_mapping_decisions` | `decided_by_subject` | `users.oidc_subject` | Append-only mapping audit attribution. |
| `patients` | `updated_by_subject` | `users.oidc_subject` | Lightweight update attribution. |
| `patient_consent_events` | `actor_subject`, `request_id` | `users.oidc_subject` / HTTP trace UUID | Append-only consent audit attribution. |
| `workflow_notifications` | `recipient_subject`, `created_by_subject` | `users.oidc_subject` | Note: `recipient_user_id` **does** have an FK to `users.user_id`. |
| `audit_logs` | `actor_subject`, `target_resource`, `request_id` | Actor string / entity identifier / HTTP trace UUID | Append-only security ledger; never cascaded or constrained to mutable rows. |
| `oidc_provider_sessions` | `client_session_id`, `oidc_subject`, `oidc_session_id` | `spring_session.session_id` / `users.oidc_subject` / IdP `sid` | Allows independent cleanup and back-channel logout lookup. |
| `oauth2_authorized_client` | `principal_name` | `users.oidc_subject` | Standard Spring Security JDBC table schema. |
| `spring_session` | `principal_name` | Authenticated principal string | Standard Spring Session JDBC schema. |
| `prediction_runs` | `worker_id`, `output_npz_uri`, `model_manifest_uri`, `idempotency_key` | Worker ID / blob files under `SOMNISENSE_STORAGE_ROOT` | External immutable file artifacts verified via SHA-256 columns. |
| `inference_resource_leases` | `owner_id` | Worker instance identifier | Ephemeral runtime lease ownership string. |
| `stream_assets`, `study_asset_versions`, `prediction_run_asset_inputs` | `storage_uri` | Immutable blob under `SOMNISENSE_STORAGE_ROOT` | Filesystem/object-store path verified by SHA-256. |
| `clinical_reports` | `pdf_storage_uri`, `patient_pdf_storage_uri` | Generated PDF artifacts | Deterministic clinician & redacted patient-safe PDFs. |
| `model_versions` | `manifest_uri` | External model bundle manifest | Points to P6B runtime bundle manifest (currently unprovisioned). |

---

## 7. Complete Foreign-Key Constraint Inventory (53 Constraints)

| Source Table | Constraint Name | Definition | ON UPDATE | ON DELETE |
|---|---|---|---|---|
| `asset_mapping_decisions` | `asset_mapping_decisions_asset_version_id_fkey` | `FOREIGN KEY (asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `asset_mapping_decisions` | `asset_mapping_decisions_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `asset_mapping_decisions` | `asset_mapping_decisions_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `asset_mapping_decisions` | `fk_amd_session_asset_version` | `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `clinical_reports` | `clinical_reports_patient_id_fkey` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `clinical_reports` | `clinical_reports_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `clinical_reports` | `clinical_reports_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `clinical_reports` | `fk_cr_session_patient` | `FOREIGN KEY (session_id, patient_id) REFERENCES recording_sessions(session_id, patient_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `clinical_reports` | `fk_cr_session_run` | `FOREIGN KEY (session_id, prediction_run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `clinical_reports` | `fk_cr_session_supersedes` | `FOREIGN KEY (session_id, supersedes_report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `clinical_review_events` | `clinical_review_events_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `clinical_review_events` | `clinical_review_events_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `clinical_review_events` | `fk_cre_session_report` | `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `patient_consent_events` | `patient_consent_events_patient_id_fkey` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `patient_consent_events` | `patient_consent_events_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `patient_consent_events` | `patient_consent_events_user_id_fkey` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `patient_user_links` | `patient_user_links_patient_id_fkey` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `patient_user_links` | `patient_user_links_user_id_fkey` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `patients` | `patients_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `platform_roles` | `platform_roles_user_id_fkey` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `predicted_event_intervals` | `predicted_event_intervals_run_id_fkey` | `FOREIGN KEY (run_id) REFERENCES prediction_runs(run_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `prediction_run_asset_inputs` | `fk_prai_session_asset_version` | `FOREIGN KEY (session_id, asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `prediction_run_asset_inputs` | `fk_prai_session_run` | `FOREIGN KEY (session_id, run_id) REFERENCES prediction_runs(session_id, run_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `prediction_run_asset_inputs` | `prediction_run_asset_inputs_legacy_stream_asset_id_fkey` | `FOREIGN KEY (legacy_stream_asset_id) REFERENCES stream_assets(asset_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `prediction_run_asset_inputs` | `prediction_run_asset_inputs_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `prediction_run_asset_inputs` | `prediction_run_asset_inputs_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `prediction_runs` | `fk_prediction_runs_session_quality` | `FOREIGN KEY (session_id, quality_assessment_id) REFERENCES signal_quality_assessments(session_id, qc_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `prediction_runs` | `prediction_runs_model_version_id_fkey` | `FOREIGN KEY (model_version_id) REFERENCES model_versions(model_version_id)` | `NO ACTION` | `NO ACTION` |
| `prediction_runs` | `prediction_runs_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `recording_sessions` | `recording_sessions_patient_id_fkey` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `recording_sessions` | `recording_sessions_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `session_owner_user_map` | `session_owner_user_map_owner_user_id_fkey` | `FOREIGN KEY (owner_user_id) REFERENCES users(user_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `session_owner_user_map` | `session_owner_user_map_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `session_reviewer_assignments` | `session_reviewer_assignments_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `session_tenant_map` | `session_tenant_map_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `session_tenant_map` | `session_tenant_map_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `signal_quality_assessments` | `signal_quality_assessments_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `spring_session_attributes` | `spring_session_attributes_fk` | `FOREIGN KEY (session_primary_id) REFERENCES spring_session(primary_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `stream_assets` | `stream_assets_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `study_asset_versions` | `fk_sav_session_source_version` | `FOREIGN KEY (session_id, source_asset_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `study_asset_versions` | `fk_sav_session_supersedes_version` | `FOREIGN KEY (session_id, supersedes_version_id) REFERENCES study_asset_versions(session_id, asset_version_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `study_asset_versions` | `study_asset_versions_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `study_asset_versions` | `study_asset_versions_source_asset_version_id_fkey` | `FOREIGN KEY (source_asset_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `study_asset_versions` | `study_asset_versions_supersedes_version_id_fkey` | `FOREIGN KEY (supersedes_version_id) REFERENCES study_asset_versions(asset_version_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `study_asset_versions` | `study_asset_versions_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `tenant_memberships` | `tenant_memberships_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `tenant_memberships` | `tenant_memberships_user_id_fkey` | `FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `tenant_patient_links` | `tenant_patient_links_patient_id_fkey` | `FOREIGN KEY (patient_id) REFERENCES patients(patient_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `tenant_patient_links` | `tenant_patient_links_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `workflow_notifications` | `fk_wn_session_report` | `FOREIGN KEY (session_id, report_id) REFERENCES clinical_reports(session_id, report_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
| `workflow_notifications` | `workflow_notifications_recipient_user_id_fkey` | `FOREIGN KEY (recipient_user_id) REFERENCES users(user_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `workflow_notifications` | `workflow_notifications_session_id_fkey` | `FOREIGN KEY (session_id) REFERENCES recording_sessions(session_id) ON DELETE CASCADE` | `NO ACTION` | `CASCADE` |
| `workflow_notifications` | `workflow_notifications_tenant_id_fkey` | `FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id) ON DELETE RESTRICT` | `NO ACTION` | `RESTRICT` |
