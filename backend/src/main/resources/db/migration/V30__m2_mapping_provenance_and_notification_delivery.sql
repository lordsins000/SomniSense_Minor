-- M2 — Forward-Only Flyway Migration (V30):
--   1. Pin exact CSV mapping decision columns (timestamp_column, measurement_column,
--      timezone_override) onto immutable prediction_run_asset_inputs snapshots (BLK-01).
--   2. Add idempotency_key + tenant-scoped unique partial index to workflow_notifications,
--      and update enforce_workflow_notification_immutability() to protect idempotency_key.
--   3. Add append-only notification_delivery_attempts table with ENABLE + FORCE RLS,
--      RESTRICTIVE tenant isolation, composite FK, NO UPDATE/DELETE grants,
--      creator-scoped SECURITY DEFINER insert check (so cross-role emits succeed under
--      somnisense_app NOBYPASSRLS while recipients cannot forge attempts),
--      and ZERO ROLE_system_admin access.
--
-- Strictly preserves V1-V29 migration files untouched and NOBYPASSRLS application roles.

-- =============================================================================
-- 1. prediction_run_asset_inputs — pin mapped column provenance (nullable)
-- =============================================================================

ALTER TABLE public.prediction_run_asset_inputs
    ADD COLUMN IF NOT EXISTS timestamp_column TEXT,
    ADD COLUMN IF NOT EXISTS measurement_column TEXT,
    ADD COLUMN IF NOT EXISTS timezone_override TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_prai_timestamp_col_len'
    ) THEN
        ALTER TABLE public.prediction_run_asset_inputs
            ADD CONSTRAINT chk_prai_timestamp_col_len
            CHECK (timestamp_column IS NULL OR (btrim(timestamp_column) <> '' AND char_length(timestamp_column) <= 255));
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_prai_measurement_col_len'
    ) THEN
        ALTER TABLE public.prediction_run_asset_inputs
            ADD CONSTRAINT chk_prai_measurement_col_len
            CHECK (measurement_column IS NULL OR (btrim(measurement_column) <> '' AND char_length(measurement_column) <= 255));
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_prai_timezone_override_len'
    ) THEN
        ALTER TABLE public.prediction_run_asset_inputs
            ADD CONSTRAINT chk_prai_timezone_override_len
            CHECK (timezone_override IS NULL OR (btrim(timezone_override) <> '' AND char_length(timezone_override) <= 64));
    END IF;
END $$;

-- =============================================================================
-- 2. workflow_notifications — idempotency key + immutability protection
-- =============================================================================

ALTER TABLE public.workflow_notifications
    ADD COLUMN IF NOT EXISTS idempotency_key TEXT;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_workflow_notifications_idem_len'
    ) THEN
        ALTER TABLE public.workflow_notifications
            ADD CONSTRAINT chk_workflow_notifications_idem_len
            CHECK (idempotency_key IS NULL OR (btrim(idempotency_key) <> '' AND char_length(idempotency_key) <= 160));
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'uq_workflow_notifications_tenant_notif'
    ) THEN
        ALTER TABLE public.workflow_notifications
            ADD CONSTRAINT uq_workflow_notifications_tenant_notif
            UNIQUE (tenant_id, notification_id);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_workflow_notifications_tenant_idem
    ON public.workflow_notifications (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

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
       OR NEW.idempotency_key IS DISTINCT FROM OLD.idempotency_key
       OR (OLD.read_at IS NOT NULL AND NEW.read_at IS DISTINCT FROM OLD.read_at) THEN
        RAISE EXCEPTION 'Only setting read_at (once) is permitted on workflow_notifications.'
            USING ERRCODE = '55000';
    END IF;
    RETURN NEW;
END;
$$;

REVOKE ALL ON FUNCTION public.enforce_workflow_notification_immutability() FROM PUBLIC;

-- Allow the migration role (owning SECURITY DEFINER helpers below) to evaluate tenant-scoped
-- creator predicates under FORCE RLS without relaxing recipient-only wn_select for somnisense_app.
-- wn_restrictive_tenant (V21) still enforces tenant_id = current_somnisense_tenant_id() for all roles.
DROP POLICY IF EXISTS wn_select_migrator_internal ON public.workflow_notifications;
CREATE POLICY wn_select_migrator_internal
    ON public.workflow_notifications AS PERMISSIVE FOR SELECT
    USING (current_user = 'somnisense_migrator');

-- Narrow SECURITY DEFINER helpers owned by migration role:
--   1. Verifies caller created the notification in the active tenant (prevents RLS self-block on
--      cross-role emits AND prevents recipients from forging delivery attempts).
--   2. Allows creator-scoped idempotency lookup without relaxing recipient-only wn_select.
CREATE OR REPLACE FUNCTION public.internal_notification_owned_by_actor(p_notification_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
    SELECT EXISTS (
        SELECT 1
        FROM public.workflow_notifications wn
        WHERE wn.notification_id = p_notification_id
          AND wn.tenant_id = public.current_somnisense_tenant_id()
          AND wn.created_by_subject = public.current_somnisense_actor_subject()
    );
$$;

REVOKE ALL ON FUNCTION public.internal_notification_owned_by_actor(UUID) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_notification_owned_by_actor(UUID) TO somnisense_app;

CREATE OR REPLACE FUNCTION public.internal_find_notification_id_by_idem(p_idempotency_key TEXT)
RETURNS UUID
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public
AS $$
    SELECT wn.notification_id
    FROM public.workflow_notifications wn
    WHERE wn.tenant_id = public.current_somnisense_tenant_id()
      AND wn.created_by_subject = public.current_somnisense_actor_subject()
      AND wn.idempotency_key = p_idempotency_key
    LIMIT 1;
$$;

REVOKE ALL ON FUNCTION public.internal_find_notification_id_by_idem(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_find_notification_id_by_idem(TEXT) TO somnisense_app;

-- =============================================================================
-- 3. notification_delivery_attempts — append-only delivery & tracking ledger
-- =============================================================================

CREATE TABLE public.notification_delivery_attempts (
    attempt_id UUID PRIMARY KEY,
    notification_id UUID NOT NULL,
    tenant_id UUID NOT NULL REFERENCES public.tenants(tenant_id),
    channel TEXT NOT NULL CHECK (channel IN ('IN_APP', 'EMAIL')),
    delivery_status TEXT NOT NULL CHECK (delivery_status IN ('QUEUED', 'SENT', 'SKIPPED_UNCONFIGURED', 'FAILED', 'BOUNCED')),
    provider TEXT CHECK (provider IS NULL OR char_length(provider) <= 64),
    provider_message_ref TEXT CHECK (provider_message_ref IS NULL OR char_length(provider_message_ref) <= 255),
    error_code TEXT CHECK (error_code IS NULL OR char_length(error_code) <= 80),
    idempotency_key TEXT CHECK (idempotency_key IS NULL OR (btrim(idempotency_key) <> '' AND char_length(idempotency_key) <= 160)),
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_nda_tenant_notification
        FOREIGN KEY (tenant_id, notification_id)
        REFERENCES public.workflow_notifications(tenant_id, notification_id)
        ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_notif_delivery_tenant_channel_idem
    ON public.notification_delivery_attempts (tenant_id, channel, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_notif_delivery_tenant_notif
    ON public.notification_delivery_attempts (tenant_id, notification_id, attempted_at DESC);

CREATE OR REPLACE FUNCTION public.reject_notification_delivery_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
AS $$
BEGIN
    RAISE EXCEPTION 'notification_delivery_attempts rows are append-only and cannot be modified or deleted.'
        USING ERRCODE = '42501';
END;
$$;

REVOKE ALL ON FUNCTION public.reject_notification_delivery_mutation() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_notification_delivery_immutable ON public.notification_delivery_attempts;
CREATE TRIGGER trg_notification_delivery_immutable
    BEFORE UPDATE OR DELETE ON public.notification_delivery_attempts
    FOR EACH ROW EXECUTE FUNCTION public.reject_notification_delivery_mutation();

REVOKE ALL ON public.notification_delivery_attempts FROM PUBLIC;
GRANT SELECT, INSERT ON public.notification_delivery_attempts TO somnisense_app;

ALTER TABLE public.notification_delivery_attempts ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_delivery_attempts FORCE ROW LEVEL SECURITY;

CREATE POLICY nda_restrictive_tenant_select
    ON public.notification_delivery_attempts AS RESTRICTIVE FOR SELECT
    USING (tenant_id = public.current_somnisense_tenant_id());

CREATE POLICY nda_restrictive_tenant_insert
    ON public.notification_delivery_attempts AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

CREATE POLICY nda_select
    ON public.notification_delivery_attempts AS PERMISSIVE FOR SELECT
    USING (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
            OR public.has_somnisense_role('ROLE_patient')
        )
        AND EXISTS (
            SELECT 1
            FROM public.workflow_notifications wn
            WHERE wn.notification_id = notification_delivery_attempts.notification_id
              AND wn.tenant_id = notification_delivery_attempts.tenant_id
        )
    );

CREATE POLICY nda_insert
    ON public.notification_delivery_attempts AS PERMISSIVE FOR INSERT
    WITH CHECK (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
        )
        AND public.internal_notification_owned_by_actor(notification_delivery_attempts.notification_id)
    );
