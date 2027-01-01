# M1 Patient & Professional Data Dictionary, ERD & Role Matrix

**Migrations Covered:** `V26__m1_blk05_rls_least_privilege_hardening.sql`, `V27__m1_patient_professional_domain_and_link_verification.sql`, `V28__m1_review_remediation_security_hardening.sql`, and `V29__m1_final_trigger_and_lifecycle_polish.sql` (append-only after `V1`–`V25`).  
**Total Application Tables After `V29`:** **`36`** (`29` existing + `7` new), **`36 / 36` `FORCE ROW LEVEL SECURITY`**, runtime role `somnisense_app` (`NOBYPASSRLS`, non-superuser).

---

## 1. M1 Domain ERD

```mermaid
erDiagram
    TENANTS ||--o{ PATIENTS : scopes
    TENANTS ||--o{ PATIENT_PROFILES : isolates
    TENANTS ||--o{ PATIENT_CONTACTS : isolates
    TENANTS ||--o{ PATIENT_MEDICATIONS : isolates
    TENANTS ||--o{ PATIENT_ALLERGIES : isolates
    TENANTS ||--o{ PATIENT_CLINICAL_CONTEXT : isolates
    TENANTS ||--o{ PATIENT_CARE_ASSIGNMENTS : isolates
    PATIENTS ||--o| PATIENT_PROFILES : "real-world identity"
    PATIENTS ||--o| PATIENT_CONTACTS : "protected contact"
    PATIENTS ||--o{ PATIENT_MEDICATIONS : has
    PATIENTS ||--o{ PATIENT_ALLERGIES : has
    PATIENTS ||--o| PATIENT_CLINICAL_CONTEXT : "medical/sleep history"
    PATIENTS ||--o{ PATIENT_CARE_ASSIGNMENTS : "assigned care team"
    PATIENTS ||--o{ PATIENT_USER_LINKS : "verified portal link"
    USERS ||--o{ PATIENT_USER_LINKS : "OIDC account"
    USERS ||--o| PROFESSIONAL_PROFILES : "staff metadata"
    USERS ||--o{ PATIENT_CARE_ASSIGNMENTS : "clinician"
```

---

## 2. M1 Field Inventory

### Existing Table Extensions (`V27`)

| Table | Column | Type | Required / Default | Classification & Notes |
|---|---|---|---|---|
| `users` | `email_verified` | `BOOLEAN` | `NOT NULL DEFAULT FALSE` | Identity lifecycle; synced from OIDC claim |
| `users` | `email_verified_at` | `TIMESTAMPTZ` | Nullable | Cleared when email changes |
| `users` | `idp_provisioning_status` | `TEXT` | `NOT NULL DEFAULT 'LINKED'` | `LINKED`, `INVITED`, `PENDING_VERIFICATION`, `DISABLED` |
| `patient_user_links` | `verified_by_user_id` | `UUID` (FK `users`) | Nullable | Verifying actor UUID |
| `patient_user_links` | `verified_by_subject` | `TEXT` | Nullable | Verifying actor subject |
| `patient_user_links` | `verification_method` | `TEXT` | Nullable | Enum check (`IN_PERSON_ID_CHECK`, `INSTITUTIONAL_RECORD_MATCH`, `SIGNED_REQUEST_FORM`, `APPROVED_ADMIN_VERIFICATION`, `LEGACY_UNRECORDED`) |
| `patient_user_links` | `verified_at` | `TIMESTAMPTZ` | Nullable | Verification timestamp |
| `patient_user_links` | `verification_notes_summary` | `TEXT` (`<=500`) | Nullable | Non-sensitive summary (no government IDs) |

### New Structured Tables (`V27` — All PostgreSQL Metadata, Zero Raw Files)

1. **`patient_profiles`** *(identifying; `SELECT/INSERT/UPDATE` only, no `DELETE`)*
   - `patient_id` (PK/FK `patients`), `tenant_id` (NOT NULL FK `tenants`), `hospital_mrn` (optional, case/trim-unique per tenant), `first_name` (required `<=120`), `middle_name` (`<=120`), `last_name` (required `<=120`), `date_of_birth` (`DATE`, optional; **`ageYears` computed in DTO, not stored**), `sex` (`NOT_RECORDED` default: `FEMALE|MALE|INTERSEX|OTHER|UNKNOWN|NOT_RECORDED`), `gender` (`<=64`), `blood_group` (optional enum), `preferred_language` (`<=32`), `profile_photo_object_key` (`<=512`, private object storage key only), `record_status` (`ACTIVE|INACTIVE|ARCHIVED`), `merged_into_patient_id` (FK `patients`, no self-merge, must be `ARCHIVED`, same-tenant non-archived target locked `FOR UPDATE`), `merge_reason` (`TEXT <=500`, `V28`), actor/timestamp provenance (`created_at`, `created_by_subject`, `updated_at`, `updated_by_subject`).
   - *Audited reads/writes:* `PATIENT_PROFILE_READ`, `PATIENT_PROFILE_UPDATE`, `PATIENT_PORTAL_PROFILE_READ`, `PATIENT_RECORD_CONTROLLED_MERGE`.
2. **`patient_contacts`** *(identifying)*
   - `patient_id` (PK/FK `patients`), `tenant_id`, `primary_phone`, `secondary_phone`, `email` (`<=254`, indexed per tenant), `address_line`, `city`, `state_region`, `postal_code`, `country`, `emergency_contact_name`, `emergency_contact_relationship`, `emergency_contact_phone`, actor/timestamp provenance.
   - *Audited reads/writes:* `PATIENT_CONTACT_READ`, `PATIENT_CONTACT_UPDATE`, `PATIENT_PORTAL_CONTACT_READ`.
3. **`patient_medications`** *(clinical; staff-only)*
   - `medication_id` (PK), `patient_id`, `tenant_id`, `medication_name` (required `<=200`), `dosage`, `frequency`, `status` (`ACTIVE|STOPPED|UNKNOWN|NOT_RECORDED`), `source`, `notes`, recorded/updated actor & timestamp.
4. **`patient_allergies`** *(clinical; staff-only)*
   - `allergy_id` (PK), `patient_id`, `tenant_id`, `substance` (required `<=200`), `reaction`, `severity` (`MILD|MODERATE|SEVERE|UNKNOWN|NOT_RECORDED`), `verification_status` (`CONFIRMED|SUSPECTED|NEGATED|UNKNOWN|NOT_RECORDED`), `source`, `notes`, recorded/updated actor & timestamp.
5. **`patient_clinical_context`** *(clinical/sleep history; staff-only; explicit tri-state enums — missing never means negative)*
   - `patient_id` (PK/FK `patients`), `tenant_id`, `existing_conditions`, `previous_diagnoses`, `previous_surgeries`, `cardiovascular_history`/`respiratory_history`/`diabetes_history` (`YES|NO|UNKNOWN|NOT_RECORDED`), `family_history`, `smoking_history` (`NEVER|FORMER|CURRENT|UNKNOWN|NOT_RECORDED`), `alcohol_use_history` (`NONE|OCCASIONAL|REGULAR|UNKNOWN|NOT_RECORDED`), `reason_for_study`, `main_sleep_complaints`, `snoring_history`/`breathing_interruptions`/`daytime_sleepiness`/`previous_osa_diagnosis`/`previous_sleep_studies`/`cpap_bipap_use` (`YES|NO|UNKNOWN|NOT_RECORDED`), `typical_sleep_duration_minutes` (`0..1440`), `usual_sleep_schedule`, `sleep_medication_notes`, `referring_clinician_notes`, `clinician_notes`, actor/timestamp provenance.
6. **`professional_profiles`** *(staff metadata; never auto-verified)*
   - `user_id` (PK/FK `users`), `primary_tenant_id`, `display_name`, `designation`, `department`, `specialty`, `registration_identifier`, `credential_verification_status` (`DEFAULT 'UNVERIFIED'`: `UNVERIFIED|PENDING_REVIEW|VERIFIED|REJECTED|SUSPENDED`), `credential_verified_by_subject`, `credential_verified_at`, `credential_verification_notes`, actor/timestamp provenance. Self-verification is forbidden (`SELF_CREDENTIAL_VERIFICATION_FORBIDDEN`).
7. **`patient_care_assignments`** *(care-team history; tenant-scoped)*
   - `assignment_id` (PK), `tenant_id`, `patient_id`, `clinician_user_id`, `assignment_role` (`PRIMARY_DOCTOR|ASSIGNED_CLINICIAN|REVIEWER|CARE_TEAM`), `assignment_status` (`ACTIVE|ENDED`), `assigned_at`, `assigned_by_subject`, `ended_at`, `ended_by_subject`, `reason` (creation reason, preserved on end), `end_reason` (`TEXT <=500`, `V28`). Partial unique index prevents duplicate active assignments per `(tenant, patient, clinician, role)`.

---

## 3. Effective Role & Permission Matrix (`V26`–`V29`)

| Resource / Table | `system_admin` | `researcher_analyst` (tenant) | `clinician_reviewer` (**assigned only**) | `ml_operator` | `patient` (own active link) |
|---|---|---|---|---|---|
| `recording_sessions` (`V26`) | **DENY** | R/W (own writes) | R/workflow-U (assigned) | **DENY** | Internal summary projection only |
| `stream_assets`, `signal_quality_assessments`, `prediction_runs`, `predicted_event_intervals` (`V26`) | **DENY** | R/W (scoped) | R (assigned) | **DENY** | **DENY** |
| `patient_profiles`, `patient_contacts` (`V27`–`V29`) | **DENY** | R/W (actor-checked) | R/W (**assigned only**) | **DENY** | **R (own only)** |
| `patient_medications`, `patient_allergies`, `patient_clinical_context` (`V27`–`V29`) | **DENY** | R/W (actor-checked) | R/W (**assigned only**) | **DENY** | **DENY** |
| `patient_care_assignments` (`V27`–`V29`) | **DENY** | R/W (actor-checked) | **R (own assignments only)** | **DENY** | **DENY** |
| `professional_profiles` (`V27`–`V29`) | R + credential verify (no self-verify; credential edits reset `VERIFIED`) | Self R/W + tenant R | Self R/W + tenant R | Self R/W | **DENY** |
| `users`, `tenants`, `tenant_memberships`, `platform_roles`, `audit_logs`, `patient_user_links` | Governance R/W (`patient_id`/`user_id` immutable on links) | Scoped R (no admin) | Scoped R (no admin) | **DENY** | Own active link R |
| `model_versions` | R | R | R | R | **DENY** |
