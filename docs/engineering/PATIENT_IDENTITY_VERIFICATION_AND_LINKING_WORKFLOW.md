# Patient Identity Verification and Linking Workflow (M1)

**Scope:** Non-clinical academic research prototype (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`). Synthetic data only in development and testing.

---

## 1. Separation of Research Pseudonyms & Real-World Identity

| Layer | Table | Purpose | Who Can Read |
|---|---|---|---|
| **Research Registry (unchanged)** | `patients` | Pseudonymous participant record (`patient_id`, `tenant_id`, `patient_pseudonym`, `cohort_origin`, `display_label`, `external_mrn`) | `researcher_analyst`, `clinician_reviewer`, internal narrowly scoped roles |
| **Real-World Identity & Demographics (`V27`–`V29`)** | `patient_profiles` | Hospital MRN (unique per tenant when supplied), name, DOB (`ageYears` computed in API), sex, gender, blood group, language, record status, `merged_into_patient_id`, `merge_reason` | `researcher_analyst`, **assigned** `clinician_reviewer`, linked `patient` (own record only) — **NO `system_admin`** |
| **Protected Contact (`V27`–`V29`)** | `patient_contacts` | Phones, email, address, emergency contact | `researcher_analyst`, **assigned** `clinician_reviewer`, linked `patient` (own record only) — **NO `system_admin`** |
| **Portal Account Link (`V10` + `V27`–`V29`)** | `patient_user_links` | Immutable 1:1 link (`patient_id`, `user_id` immutable) between `patients` and `users` with explicit identity-verification provenance | `system_admin` (tenant-scoped), `researcher_analyst`, `clinician_reviewer`, linked `patient` (own active link) |

**Hospital-managed patients without portal accounts:** A patient record, profile, contact, study session, QC, inference run, clinician review, and offline PDF report can all be completed **without** any email address or portal account.

---

## 2. Explicit Institutional Verification & Linking Workflow

1. **Register patient record** (`POST /api/v1/patients`, optional `PUT /api/v1/patients/{patientId}/profile` and `PUT /api/v1/patients/{patientId}/contacts`). Check duplicates first via `POST /api/v1/patients/duplicates/search` (JSON body — no PHI in query strings; signals: `EXACT_MRN`, `NAME_AND_DOB`, `NAME`, `MATCHING_EMAIL`).
2. **Optional portal account invitation:** When the patient requests online access and institutional policy permits, `system_admin` calls `POST /api/v1/admin/users/invite` (with `tenantRole: "patient"`). The patient verifies email and sets credentials strictly at Keycloak.
3. **Institutional identity verification (mandatory — email/name match alone is NOT accepted):** Authorized administrator verifies the real-world person against the target patient record using an approved method:
   - `IN_PERSON_ID_CHECK`
   - `INSTITUTIONAL_RECORD_MATCH`
   - `SIGNED_REQUEST_FORM`
   - `APPROVED_ADMIN_VERIFICATION`
   *(Value `LEGACY_UNRECORDED` is rejected on new verifications.)*
4. **Create verified link (atomic single transaction):** `POST /api/v1/admin/patients/{patientId}/user-links/{userId}/verify` records:
   - `verified_by_user_id` (self-linking forbidden both in Java and by DB trigger `trg_z_patient_user_links_require_verification`)
   - `verified_by_subject`
   - `verification_method`
   - `verified_at`
   - `verification_notes_summary` (non-sensitive max 500 chars; **never** store government ID numbers or document scans)
   - Immutable audit event `ADMIN_PATIENT_USER_LINK_VERIFIED`
   - Legacy unverified `PUT /api/v1/admin/patients/{patientId}/user-links/{userId}` fails closed with **`410 GONE` (`VERIFICATION_REQUIRED`)**. Frontend migration to `POST .../verify` is tracked as a follow-up on `feature/dashboard-ui`.
   - Existing `patient_id` and `user_id` columns on `patient_user_links` are immutable (`V29`); re-linking requires revoking the old link and creating a new verified link.
5. **Enforcement on portal access:** Patient endpoints (`/api/v1/patient/{summary,reports,profile,contacts}`) derive `patientId` strictly from the authenticated user's **active** `patient_user_links` row — never from a browser-supplied `patientId`.
6. **Revocation:** `DELETE /api/v1/admin/patients/{patientId}/user-links/{userId}` sets `link_status = 'REVOKED'`, records audit event `ADMIN_PATIENT_USER_REVOKE`, and immediately revokes active sessions for the unlinked user.

---

## 3. Duplicate Detection & Controlled Manual Merge

- **Never auto-merge:** Matching names, DOB, or email only return candidate warnings from `POST /api/v1/patients/duplicates/search`.
- **Unique MRN per tenant:** Partial unique index `uq_patient_profiles_tenant_mrn` rejects duplicate case/whitespace-normalized `hospital_mrn` values within the same tenant (allowed across different tenants).
- **Controlled merge:** `POST /api/v1/patients/{sourcePatientId}/merge` (strictly `researcher_analyst`) records `merged_into_patient_id` and `merge_reason` on the source profile, sets `record_status = 'ARCHIVED'` (enforced by CHECK constraint `chk_patient_profiles_merged_is_archived`), locks the target row `FOR UPDATE`, rejects cross-tenant, self-merge, already-merged, and `ARCHIVED` targets (preventing concurrent and N-node cycles), preserves study/report history intact, and writes audit event `PATIENT_RECORD_CONTROLLED_MERGE`.
