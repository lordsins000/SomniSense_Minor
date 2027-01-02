-- M1 Workstreams B, C & D — Forward-Only Flyway Migration (V27):
-- 1. Extend users with email verification & IdP provisioning lifecycle metadata
--    (email is NEVER used as immutable identity key; oidc_issuer + oidc_subject remain immutable).
-- 2. Extend patient_user_links with auditable institutional identity-verification provenance.
-- 3. Add 7 real-world patient & professional domain tables (preserving pseudonymous `patients` unchanged):
--      - patient_profiles
--      - patient_contacts
--      - patient_medications
--      - patient_allergies
--      - patient_clinical_context
--      - professional_profiles
--      - patient_care_assignments
-- All new tables enforce ENABLE + FORCE ROW LEVEL SECURITY, RESTRICTIVE tenant scoping,
-- least-privilege grants for somnisense_app (NO DELETE on clinical history), and ZERO
-- direct clinical/medical/contact access for ROLE_system_admin.

-- =============================================================================
-- 1. users — email verification & IdP provisioning state
-- =============================================================================

ALTER TABLE public.users
    ADD COLUMN IF NOT EXISTS email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS email_verified_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS idp_provisioning_status TEXT NOT NULL DEFAULT 'LINKED';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_users_idp_provisioning_status'
    ) THEN
        ALTER TABLE public.users
            ADD CONSTRAINT chk_users_idp_provisioning_status
            CHECK (idp_provisioning_status IN ('LINKED', 'INVITED', 'PENDING_VERIFICATION', 'DISABLED'));
    END IF;
END $$;

-- =============================================================================
-- 2. patient_user_links — institutional identity-verification provenance
-- =============================================================================

ALTER TABLE public.patient_user_links
    ADD COLUMN IF NOT EXISTS verified_by_user_id UUID REFERENCES public.users(user_id),
    ADD COLUMN IF NOT EXISTS verified_by_subject TEXT,
    ADD COLUMN IF NOT EXISTS verification_method TEXT,
    ADD COLUMN IF NOT EXISTS verified_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS verification_notes_summary TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_patient_user_links_verification_method'
    ) THEN
        ALTER TABLE public.patient_user_links
            ADD CONSTRAINT chk_patient_user_links_verification_method
            CHECK (
                verification_method IS NULL OR verification_method IN (
                    'IN_PERSON_ID_CHECK',
                    'INSTITUTIONAL_RECORD_MATCH',
                    'SIGNED_REQUEST_FORM',
                    'APPROVED_ADMIN_VERIFICATION',
                    'LEGACY_UNRECORDED'
                )
            );
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_patient_user_links_verification_notes_len'
    ) THEN
        ALTER TABLE public.patient_user_links
            ADD CONSTRAINT chk_patient_user_links_verification_notes_len
            CHECK (verification_notes_summary IS NULL OR char_length(verification_notes_summary) <= 500);
    END IF;
END $$;

-- =============================================================================
-- 3. patient_profiles — protected real-world identity/demographic profile
--    (age is computed from date_of_birth at API layer, never stored separately)
-- =============================================================================

CREATE TABLE public.patient_profiles (
    patient_id UUID PRIMARY KEY REFERENCES public.patients(patient_id),
    tenant_id UUID NOT NULL REFERENCES public.tenants(tenant_id),
    hospital_mrn TEXT,
    first_name TEXT NOT NULL CHECK (btrim(first_name) <> '' AND char_length(first_name) <= 120),
    middle_name TEXT CHECK (middle_name IS NULL OR char_length(middle_name) <= 120),
    last_name TEXT NOT NULL CHECK (btrim(last_name) <> '' AND char_length(last_name) <= 120),
    date_of_birth DATE,
    sex TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (sex IN ('FEMALE', 'MALE', 'INTERSEX', 'OTHER', 'UNKNOWN', 'NOT_RECORDED')),
    gender TEXT CHECK (gender IS NULL OR char_length(gender) <= 64),
    blood_group TEXT CHECK (blood_group IS NULL OR blood_group IN ('A_POS', 'A_NEG', 'B_POS', 'B_NEG', 'AB_POS', 'AB_NEG', 'O_POS', 'O_NEG', 'UNKNOWN', 'NOT_RECORDED')),
    preferred_language TEXT CHECK (preferred_language IS NULL OR char_length(preferred_language) <= 32),
    profile_photo_object_key TEXT CHECK (profile_photo_object_key IS NULL OR char_length(profile_photo_object_key) <= 512),
    record_status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (record_status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED')),
    merged_into_patient_id UUID REFERENCES public.patients(patient_id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by_subject TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by_subject TEXT NOT NULL,
    CONSTRAINT chk_patient_profiles_no_self_merge CHECK (merged_into_patient_id IS NULL OR merged_into_patient_id <> patient_id)
);

CREATE UNIQUE INDEX uq_patient_profiles_tenant_mrn
    ON public.patient_profiles (tenant_id, lower(btrim(hospital_mrn)))
    WHERE hospital_mrn IS NOT NULL AND btrim(hospital_mrn) <> '';

CREATE INDEX idx_patient_profiles_tenant_status
    ON public.patient_profiles (tenant_id, record_status);

CREATE INDEX idx_patient_profiles_tenant_name_dob
    ON public.patient_profiles (tenant_id, lower(last_name), lower(first_name), date_of_birth);

-- =============================================================================
-- 4. patient_contacts — protected contact & emergency contact data
-- =============================================================================

CREATE TABLE public.patient_contacts (
    patient_id UUID PRIMARY KEY REFERENCES public.patients(patient_id),
    tenant_id UUID NOT NULL REFERENCES public.tenants(tenant_id),
    primary_phone TEXT CHECK (primary_phone IS NULL OR char_length(primary_phone) <= 40),
    secondary_phone TEXT CHECK (secondary_phone IS NULL OR char_length(secondary_phone) <= 40),
    email TEXT CHECK (email IS NULL OR char_length(email) <= 254),
    address_line TEXT CHECK (address_line IS NULL OR char_length(address_line) <= 255),
    city TEXT CHECK (city IS NULL OR char_length(city) <= 100),
    state_region TEXT CHECK (state_region IS NULL OR char_length(state_region) <= 100),
    postal_code TEXT CHECK (postal_code IS NULL OR char_length(postal_code) <= 32),
    country TEXT CHECK (country IS NULL OR char_length(country) <= 100),
    emergency_contact_name TEXT CHECK (emergency_contact_name IS NULL OR char_length(emergency_contact_name) <= 160),
    emergency_contact_relationship TEXT CHECK (emergency_contact_relationship IS NULL OR char_length(emergency_contact_relationship) <= 80),
    emergency_contact_phone TEXT CHECK (emergency_contact_phone IS NULL OR char_length(emergency_contact_phone) <= 40),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by_subject TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by_subject TEXT NOT NULL
);

CREATE INDEX idx_patient_contacts_tenant_email
    ON public.patient_contacts (tenant_id, lower(email))
    WHERE email IS NOT NULL AND btrim(email) <> '';

-- =============================================================================
-- 5. patient_medications — structured medication history
-- =============================================================================

CREATE TABLE public.patient_medications (
    medication_id UUID PRIMARY KEY,
    patient_id UUID NOT NULL REFERENCES public.patients(patient_id),
    tenant_id UUID NOT NULL REFERENCES public.tenants(tenant_id),
    medication_name TEXT NOT NULL CHECK (btrim(medication_name) <> '' AND char_length(medication_name) <= 200),
    dosage TEXT CHECK (dosage IS NULL OR char_length(dosage) <= 100),
    frequency TEXT CHECK (frequency IS NULL OR char_length(frequency) <= 100),
    status TEXT NOT NULL DEFAULT 'UNKNOWN' CHECK (status IN ('ACTIVE', 'STOPPED', 'UNKNOWN', 'NOT_RECORDED')),
    source TEXT CHECK (source IS NULL OR char_length(source) <= 120),
    notes TEXT CHECK (notes IS NULL OR char_length(notes) <= 1000),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    recorded_by_subject TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by_subject TEXT NOT NULL
);

CREATE INDEX idx_patient_medications_tenant_patient
    ON public.patient_medications (tenant_id, patient_id, recorded_at DESC);

-- =============================================================================
-- 6. patient_allergies — structured allergy history
-- =============================================================================

CREATE TABLE public.patient_allergies (
    allergy_id UUID PRIMARY KEY,
    patient_id UUID NOT NULL REFERENCES public.patients(patient_id),
    tenant_id UUID NOT NULL REFERENCES public.tenants(tenant_id),
    substance TEXT NOT NULL CHECK (btrim(substance) <> '' AND char_length(substance) <= 200),
    reaction TEXT CHECK (reaction IS NULL OR char_length(reaction) <= 300),
    severity TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (severity IN ('MILD', 'MODERATE', 'SEVERE', 'UNKNOWN', 'NOT_RECORDED')),
    verification_status TEXT NOT NULL DEFAULT 'UNKNOWN' CHECK (verification_status IN ('CONFIRMED', 'SUSPECTED', 'NEGATED', 'UNKNOWN', 'NOT_RECORDED')),
    source TEXT CHECK (source IS NULL OR char_length(source) <= 120),
    notes TEXT CHECK (notes IS NULL OR char_length(notes) <= 1000),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    recorded_by_subject TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by_subject TEXT NOT NULL
);

CREATE INDEX idx_patient_allergies_tenant_patient
    ON public.patient_allergies (tenant_id, patient_id, recorded_at DESC);

-- =============================================================================
-- 7. patient_clinical_context — relevant medical & sleep history
--    Uses explicit tri-state enums so missing data is never misread as negative.
-- =============================================================================

CREATE TABLE public.patient_clinical_context (
    patient_id UUID PRIMARY KEY REFERENCES public.patients(patient_id),
    tenant_id UUID NOT NULL REFERENCES public.tenants(tenant_id),
    existing_conditions TEXT CHECK (existing_conditions IS NULL OR char_length(existing_conditions) <= 2000),
    previous_diagnoses TEXT CHECK (previous_diagnoses IS NULL OR char_length(previous_diagnoses) <= 2000),
    previous_surgeries TEXT CHECK (previous_surgeries IS NULL OR char_length(previous_surgeries) <= 2000),
    cardiovascular_history TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (cardiovascular_history IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    respiratory_history TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (respiratory_history IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    diabetes_history TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (diabetes_history IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    family_history TEXT CHECK (family_history IS NULL OR char_length(family_history) <= 2000),
    smoking_history TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (smoking_history IN ('NEVER', 'FORMER', 'CURRENT', 'UNKNOWN', 'NOT_RECORDED')),
    alcohol_use_history TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (alcohol_use_history IN ('NONE', 'OCCASIONAL', 'REGULAR', 'UNKNOWN', 'NOT_RECORDED')),
    reason_for_study TEXT CHECK (reason_for_study IS NULL OR char_length(reason_for_study) <= 1000),
    main_sleep_complaints TEXT CHECK (main_sleep_complaints IS NULL OR char_length(main_sleep_complaints) <= 2000),
    snoring_history TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (snoring_history IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    breathing_interruptions TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (breathing_interruptions IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    daytime_sleepiness TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (daytime_sleepiness IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    previous_osa_diagnosis TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (previous_osa_diagnosis IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    previous_sleep_studies TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (previous_sleep_studies IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    typical_sleep_duration_minutes INTEGER CHECK (typical_sleep_duration_minutes IS NULL OR (typical_sleep_duration_minutes >= 0 AND typical_sleep_duration_minutes <= 1440)),
    usual_sleep_schedule TEXT CHECK (usual_sleep_schedule IS NULL OR char_length(usual_sleep_schedule) <= 300),
    cpap_bipap_use TEXT NOT NULL DEFAULT 'NOT_RECORDED' CHECK (cpap_bipap_use IN ('YES', 'NO', 'UNKNOWN', 'NOT_RECORDED')),
    sleep_medication_notes TEXT CHECK (sleep_medication_notes IS NULL OR char_length(sleep_medication_notes) <= 1000),
    referring_clinician_notes TEXT CHECK (referring_clinician_notes IS NULL OR char_length(referring_clinician_notes) <= 2000),
    clinician_notes TEXT CHECK (clinician_notes IS NULL OR char_length(clinician_notes) <= 4000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by_subject TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by_subject TEXT NOT NULL
);

-- =============================================================================
-- 8. professional_profiles — clinician & staff professional metadata
--    credential_verification_status defaults to UNVERIFIED (never auto-verified).
-- =============================================================================

CREATE TABLE public.professional_profiles (
    user_id UUID PRIMARY KEY REFERENCES public.users(user_id),
    primary_tenant_id UUID REFERENCES public.tenants(tenant_id),
    display_name TEXT NOT NULL CHECK (btrim(display_name) <> '' AND char_length(display_name) <= 160),
    designation TEXT CHECK (designation IS NULL OR char_length(designation) <= 120),
    department TEXT CHECK (department IS NULL OR char_length(department) <= 120),
    specialty TEXT CHECK (specialty IS NULL OR char_length(specialty) <= 120),
    registration_identifier TEXT CHECK (registration_identifier IS NULL OR char_length(registration_identifier) <= 100),
    credential_verification_status TEXT NOT NULL DEFAULT 'UNVERIFIED' CHECK (credential_verification_status IN ('UNVERIFIED', 'PENDING_REVIEW', 'VERIFIED', 'REJECTED', 'SUSPENDED')),
    credential_verified_by_subject TEXT,
    credential_verified_at TIMESTAMPTZ,
    credential_verification_notes TEXT CHECK (credential_verification_notes IS NULL OR char_length(credential_verification_notes) <= 500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by_subject TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by_subject TEXT NOT NULL
);

CREATE INDEX idx_professional_profiles_tenant
    ON public.professional_profiles (primary_tenant_id);

-- =============================================================================
-- 9. patient_care_assignments — time-aware doctor / care-team assignments
-- =============================================================================

CREATE TABLE public.patient_care_assignments (
    assignment_id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES public.tenants(tenant_id),
    patient_id UUID NOT NULL REFERENCES public.patients(patient_id),
    clinician_user_id UUID NOT NULL REFERENCES public.users(user_id),
    assignment_role TEXT NOT NULL CHECK (assignment_role IN ('PRIMARY_DOCTOR', 'ASSIGNED_CLINICIAN', 'REVIEWER', 'CARE_TEAM')),
    assignment_status TEXT NOT NULL DEFAULT 'ACTIVE' CHECK (assignment_status IN ('ACTIVE', 'ENDED')),
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    assigned_by_subject TEXT NOT NULL,
    ended_at TIMESTAMPTZ,
    ended_by_subject TEXT,
    reason TEXT CHECK (reason IS NULL OR char_length(reason) <= 500),
    CONSTRAINT chk_patient_care_ended_at CHECK (
        (assignment_status = 'ACTIVE' AND ended_at IS NULL)
        OR (assignment_status = 'ENDED' AND ended_at IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_patient_care_active_assignment
    ON public.patient_care_assignments (tenant_id, patient_id, clinician_user_id, assignment_role)
    WHERE assignment_status = 'ACTIVE';

CREATE INDEX idx_patient_care_tenant_patient
    ON public.patient_care_assignments (tenant_id, patient_id, assigned_at DESC);

CREATE INDEX idx_patient_care_tenant_clinician
    ON public.patient_care_assignments (tenant_id, clinician_user_id, assignment_status);

-- =============================================================================
-- 10. Least-privilege grants to somnisense_app (NO DELETE on clinical history)
-- =============================================================================

GRANT SELECT, INSERT, UPDATE ON public.patient_profiles TO somnisense_app;
GRANT SELECT, INSERT, UPDATE ON public.patient_contacts TO somnisense_app;
GRANT SELECT, INSERT, UPDATE ON public.patient_medications TO somnisense_app;
GRANT SELECT, INSERT, UPDATE ON public.patient_allergies TO somnisense_app;
GRANT SELECT, INSERT, UPDATE ON public.patient_clinical_context TO somnisense_app;
GRANT SELECT, INSERT, UPDATE ON public.professional_profiles TO somnisense_app;
GRANT SELECT, INSERT, UPDATE ON public.patient_care_assignments TO somnisense_app;

-- =============================================================================
-- 11. ENABLE + FORCE ROW LEVEL SECURITY & RESTRICTIVE tenant isolation
--     (ROLE_system_admin explicitly EXCLUDED from patient PHI & clinical data)
-- =============================================================================

-- patient_profiles
ALTER TABLE public.patient_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_profiles FORCE ROW LEVEL SECURITY;
CREATE POLICY patient_profiles_restrictive_tenant_select ON public.patient_profiles AS RESTRICTIVE FOR SELECT
    USING (tenant_id = public.current_somnisense_tenant_id());
CREATE POLICY patient_profiles_restrictive_tenant_insert ON public.patient_profiles AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_profiles_restrictive_tenant_update ON public.patient_profiles AS RESTRICTIVE FOR UPDATE
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_profiles_select ON public.patient_profiles AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
        OR (
            (public.has_somnisense_role('ROLE_patient') OR public.has_somnisense_role('ROLE_portal_summary_reader'))
            AND EXISTS (
                SELECT 1 FROM public.patient_user_links pul
                WHERE pul.patient_id = patient_profiles.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
            )
        )
    );
CREATE POLICY patient_profiles_insert ON public.patient_profiles AS PERMISSIVE FOR INSERT
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_profiles_update ON public.patient_profiles AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'))
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));

-- patient_contacts
ALTER TABLE public.patient_contacts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_contacts FORCE ROW LEVEL SECURITY;
CREATE POLICY patient_contacts_restrictive_tenant_select ON public.patient_contacts AS RESTRICTIVE FOR SELECT
    USING (tenant_id = public.current_somnisense_tenant_id());
CREATE POLICY patient_contacts_restrictive_tenant_insert ON public.patient_contacts AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_contacts_restrictive_tenant_update ON public.patient_contacts AS RESTRICTIVE FOR UPDATE
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_contacts_select ON public.patient_contacts AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
        OR (
            (public.has_somnisense_role('ROLE_patient') OR public.has_somnisense_role('ROLE_portal_summary_reader'))
            AND EXISTS (
                SELECT 1 FROM public.patient_user_links pul
                WHERE pul.patient_id = patient_contacts.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
            )
        )
    );
CREATE POLICY patient_contacts_insert ON public.patient_contacts AS PERMISSIVE FOR INSERT
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_contacts_update ON public.patient_contacts AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'))
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));

-- patient_medications (staff-only clinical records; no ROLE_system_admin, no direct patient table access)
ALTER TABLE public.patient_medications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_medications FORCE ROW LEVEL SECURITY;
CREATE POLICY patient_medications_restrictive_tenant_select ON public.patient_medications AS RESTRICTIVE FOR SELECT
    USING (tenant_id = public.current_somnisense_tenant_id());
CREATE POLICY patient_medications_restrictive_tenant_insert ON public.patient_medications AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_medications_restrictive_tenant_update ON public.patient_medications AS RESTRICTIVE FOR UPDATE
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_medications_select ON public.patient_medications AS PERMISSIVE FOR SELECT
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_medications_insert ON public.patient_medications AS PERMISSIVE FOR INSERT
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_medications_update ON public.patient_medications AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'))
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));

-- patient_allergies (staff-only clinical records; no ROLE_system_admin)
ALTER TABLE public.patient_allergies ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_allergies FORCE ROW LEVEL SECURITY;
CREATE POLICY patient_allergies_restrictive_tenant_select ON public.patient_allergies AS RESTRICTIVE FOR SELECT
    USING (tenant_id = public.current_somnisense_tenant_id());
CREATE POLICY patient_allergies_restrictive_tenant_insert ON public.patient_allergies AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_allergies_restrictive_tenant_update ON public.patient_allergies AS RESTRICTIVE FOR UPDATE
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_allergies_select ON public.patient_allergies AS PERMISSIVE FOR SELECT
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_allergies_insert ON public.patient_allergies AS PERMISSIVE FOR INSERT
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_allergies_update ON public.patient_allergies AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'))
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));

-- patient_clinical_context (staff-only clinical records; no ROLE_system_admin)
ALTER TABLE public.patient_clinical_context ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_clinical_context FORCE ROW LEVEL SECURITY;
CREATE POLICY patient_clinical_context_restrictive_tenant_select ON public.patient_clinical_context AS RESTRICTIVE FOR SELECT
    USING (tenant_id = public.current_somnisense_tenant_id());
CREATE POLICY patient_clinical_context_restrictive_tenant_insert ON public.patient_clinical_context AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_clinical_context_restrictive_tenant_update ON public.patient_clinical_context AS RESTRICTIVE FOR UPDATE
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_clinical_context_select ON public.patient_clinical_context AS PERMISSIVE FOR SELECT
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_clinical_context_insert ON public.patient_clinical_context AS PERMISSIVE FOR INSERT
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_clinical_context_update ON public.patient_clinical_context AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'))
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));

-- professional_profiles (self, tenant peers, and system_admin for credential verification)
ALTER TABLE public.professional_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.professional_profiles FORCE ROW LEVEL SECURITY;
CREATE POLICY professional_profiles_select ON public.professional_profiles AS PERMISSIVE FOR SELECT
    USING (
        user_id = public.current_somnisense_user_id()
        OR public.has_somnisense_role('ROLE_system_admin')
        OR (
            primary_tenant_id = public.current_somnisense_tenant_id()
            AND (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'))
        )
    );
CREATE POLICY professional_profiles_insert ON public.professional_profiles AS PERMISSIVE FOR INSERT
    WITH CHECK (user_id = public.current_somnisense_user_id() OR public.has_somnisense_role('ROLE_system_admin'));
CREATE POLICY professional_profiles_update ON public.professional_profiles AS PERMISSIVE FOR UPDATE
    USING (user_id = public.current_somnisense_user_id() OR public.has_somnisense_role('ROLE_system_admin'))
    WITH CHECK (user_id = public.current_somnisense_user_id() OR public.has_somnisense_role('ROLE_system_admin'));

-- patient_care_assignments (staff in active tenant; no ROLE_system_admin)
ALTER TABLE public.patient_care_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_care_assignments FORCE ROW LEVEL SECURITY;
CREATE POLICY patient_care_assignments_restrictive_tenant_select ON public.patient_care_assignments AS RESTRICTIVE FOR SELECT
    USING (tenant_id = public.current_somnisense_tenant_id());
CREATE POLICY patient_care_assignments_restrictive_tenant_insert ON public.patient_care_assignments AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_care_assignments_restrictive_tenant_update ON public.patient_care_assignments AS RESTRICTIVE FOR UPDATE
    USING (tenant_id = public.current_somnisense_tenant_id())
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id() AND public.internal_patient_in_active_tenant(patient_id));
CREATE POLICY patient_care_assignments_select ON public.patient_care_assignments AS PERMISSIVE FOR SELECT
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_care_assignments_insert ON public.patient_care_assignments AS PERMISSIVE FOR INSERT
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
CREATE POLICY patient_care_assignments_update ON public.patient_care_assignments AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'))
    WITH CHECK (public.has_somnisense_role('ROLE_researcher_analyst') OR public.has_somnisense_role('ROLE_clinician_reviewer'));
