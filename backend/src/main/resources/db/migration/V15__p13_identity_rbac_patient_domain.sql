-- P1.3 Additive Flyway Migration: Tenant-Scoped Patient Domain Foundation,
-- Minimal Auditable Administrative Metadata, and Clinician/Role RLS Alignment.
-- Preserves V1-V14 untouched, ENABLE/FORCE ROW LEVEL SECURITY, existing DB roles,
-- consent immutability, durable queue, and GPU lease fencing.
-- Note on F-012 / Phase 4: ROLE_system_admin remains permitted in internal RLS SELECT
-- policies temporarily ONLY because PatientPortalSummaryService and DurableInferenceQueueService
-- bind narrow tenant-scoped ROLE_system_admin contexts internally; HTTP/service layers
-- strictly block system_admin from clinical patient/session/consent APIs (F-015a).

-- =============================================================================
-- 1. Minimal Auditable Patient Administrative Columns (No Invented Clinical Data)
-- =============================================================================

ALTER TABLE public.patients
    ADD COLUMN IF NOT EXISTS display_label TEXT,
    ADD COLUMN IF NOT EXISTS external_mrn TEXT,
    ADD COLUMN IF NOT EXISTS notes_summary TEXT,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN IF NOT EXISTS updated_by_subject TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.patients'::regclass
          AND conname = 'chk_patients_display_label_len'
    ) THEN
        ALTER TABLE public.patients
            ADD CONSTRAINT chk_patients_display_label_len
            CHECK (display_label IS NULL OR pg_catalog.char_length(display_label) <= 160);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.patients'::regclass
          AND conname = 'chk_patients_external_mrn_len'
    ) THEN
        ALTER TABLE public.patients
            ADD CONSTRAINT chk_patients_external_mrn_len
            CHECK (external_mrn IS NULL OR pg_catalog.char_length(external_mrn) <= 64);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.patients'::regclass
          AND conname = 'chk_patients_notes_summary_len'
    ) THEN
        ALTER TABLE public.patients
            ADD CONSTRAINT chk_patients_notes_summary_len
            CHECK (notes_summary IS NULL OR pg_catalog.char_length(notes_summary) <= 1000);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.patients'::regclass
          AND conname = 'chk_patients_updated_by_subject_len'
    ) THEN
        ALTER TABLE public.patients
            ADD CONSTRAINT chk_patients_updated_by_subject_len
            CHECK (updated_by_subject IS NULL OR pg_catalog.char_length(updated_by_subject) <= 255);
    END IF;
END $$;

-- =============================================================================
-- 2. Tenant-Scoped Patient Identifier Uniqueness (F-006 / F-014)
--    Replaces V1 global UNIQUE (patient_pseudonym) with tenant-scoped uniqueness.
-- =============================================================================

DO $$
DECLARE
    v_con_name TEXT;
BEGIN
    FOR v_con_name IN
        SELECT c.conname
        FROM pg_constraint c
        JOIN pg_attribute a
          ON a.attrelid = c.conrelid
         AND a.attnum = ANY (c.conkey)
        WHERE c.conrelid = 'public.patients'::regclass
          AND c.contype = 'u'
          AND array_length(c.conkey, 1) = 1
          AND a.attname = 'patient_pseudonym'
    LOOP
        EXECUTE format('ALTER TABLE public.patients DROP CONSTRAINT %I', v_con_name);
    END LOOP;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_patients_tenant_pseudonym
    ON public.patients (tenant_id, patient_pseudonym)
    WHERE tenant_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_patients_null_tenant_pseudonym
    ON public.patients (patient_pseudonym)
    WHERE tenant_id IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_patients_tenant_external_mrn
    ON public.patients (tenant_id, external_mrn)
    WHERE tenant_id IS NOT NULL AND external_mrn IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_patients_tenant_created_at
    ON public.patients (tenant_id, created_at DESC);

-- =============================================================================
-- 3. Align RLS Policies for Doctor (clinician_reviewer) Tenant-Scoped Patient
--    Management (F-005 / F-006) — RESTRICTIVE tenant policies remain intact.
-- =============================================================================

DROP POLICY IF EXISTS patients_select ON public.patients;
CREATE POLICY patients_select
    ON public.patients AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
        OR public.has_somnisense_role('ROLE_system_admin')
    );

DROP POLICY IF EXISTS patients_insert ON public.patients;
CREATE POLICY patients_insert
    ON public.patients AS PERMISSIVE FOR INSERT
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
    );

DROP POLICY IF EXISTS patients_update ON public.patients;
CREATE POLICY patients_update
    ON public.patients AS PERMISSIVE FOR UPDATE
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
    )
    WITH CHECK (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
    );

DROP POLICY IF EXISTS tenant_patient_links_select ON public.tenant_patient_links;
CREATE POLICY tenant_patient_links_select
    ON public.tenant_patient_links AS PERMISSIVE FOR SELECT
    USING (
        current_user = 'somnisense_migrator'
        OR (
            tenant_id = public.current_somnisense_tenant_id()
            AND (
                public.has_somnisense_role('ROLE_researcher_analyst')
                OR public.has_somnisense_role('ROLE_clinician_reviewer')
                OR public.has_somnisense_role('ROLE_system_admin')
            )
        )
    );

DROP POLICY IF EXISTS patient_consent_events_select ON public.patient_consent_events;
CREATE POLICY patient_consent_events_select
    ON public.patient_consent_events AS PERMISSIVE FOR SELECT
    USING (
        public.has_somnisense_role('ROLE_researcher_analyst')
        OR public.has_somnisense_role('ROLE_clinician_reviewer')
        OR (
            public.has_somnisense_role('ROLE_patient')
            AND user_id = public.current_somnisense_user_id()
            AND EXISTS (
                SELECT 1
                FROM public.patient_user_links pul
                WHERE pul.patient_id = patient_consent_events.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
                  AND public.internal_patient_in_active_tenant(pul.patient_id)
            )
        )
    );

DROP POLICY IF EXISTS patient_consent_events_insert ON public.patient_consent_events;
CREATE POLICY patient_consent_events_insert
    ON public.patient_consent_events AS PERMISSIVE FOR INSERT
    WITH CHECK (
        (
            (
                public.has_somnisense_role('ROLE_researcher_analyst')
                OR public.has_somnisense_role('ROLE_clinician_reviewer')
            )
            AND public.internal_patient_in_active_tenant(patient_id)
            AND actor_subject = public.current_somnisense_actor_subject()
        )
        OR (
            public.has_somnisense_role('ROLE_patient')
            AND event_type = 'WITHDRAWN'
            AND user_id = public.current_somnisense_user_id()
            AND actor_subject = public.current_somnisense_actor_subject()
            AND EXISTS (
                SELECT 1
                FROM public.patient_user_links pul
                WHERE pul.patient_id = patient_consent_events.patient_id
                  AND pul.user_id = public.current_somnisense_user_id()
                  AND pul.link_status = 'ACTIVE'
                  AND public.internal_patient_in_active_tenant(pul.patient_id)
            )
        )
    );

DROP POLICY IF EXISTS patient_user_links_select ON public.patient_user_links;
CREATE POLICY patient_user_links_select
    ON public.patient_user_links AS PERMISSIVE FOR SELECT
    USING (
        (
            public.has_somnisense_role('ROLE_patient')
            AND user_id = public.current_somnisense_user_id()
            AND link_status = 'ACTIVE'
            AND public.internal_patient_in_active_tenant(patient_id)
        )
        OR (
            public.internal_patient_in_active_tenant(patient_id)
            AND (
                public.has_somnisense_role('ROLE_system_admin')
                OR public.has_somnisense_role('ROLE_researcher_analyst')
                OR public.has_somnisense_role('ROLE_clinician_reviewer')
            )
        )
    );

-- Keep ENABLE + FORCE RLS active explicitly
ALTER TABLE public.patients ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patients FORCE ROW LEVEL SECURITY;
ALTER TABLE public.tenant_patient_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.tenant_patient_links FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_user_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_user_links FORCE ROW LEVEL SECURITY;
ALTER TABLE public.patient_consent_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.patient_consent_events FORCE ROW LEVEL SECURITY;
