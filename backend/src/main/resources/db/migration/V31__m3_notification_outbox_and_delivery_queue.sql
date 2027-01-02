-- M3 — Forward-Only Flyway Migration (V31):
--   Transactional Notification Outbox for async, after-commit, lease-protected email delivery.
--   Zero PHI stored: no email bodies, clinical findings, diagnoses, or patient names.
--   Strictly preserves V1-V30 untouched, NOBYPASSRLS runtime roles, and 100% FORCE RLS.

-- =============================================================================
-- 1. notification_outbox — durable transactional email delivery queue
-- =============================================================================

CREATE TABLE public.notification_outbox (
    outbox_id          UUID PRIMARY KEY,
    tenant_id          UUID NOT NULL REFERENCES public.tenants(tenant_id),
    notification_id    UUID NOT NULL,
    channel            TEXT NOT NULL CHECK (channel IN ('EMAIL')),
    template_code      TEXT NOT NULL CHECK (template_code IN ('GENERIC_WORKFLOW_UPDATE')),
    recipient_user_id  UUID REFERENCES public.users(user_id) ON DELETE SET NULL,
    recipient_address  TEXT CHECK (recipient_address IS NULL OR (btrim(recipient_address) <> '' AND char_length(recipient_address) <= 320)),
    idempotency_key    TEXT CHECK (idempotency_key IS NULL OR (btrim(idempotency_key) <> '' AND char_length(idempotency_key) <= 160)),
    status             TEXT NOT NULL CHECK (status IN ('PENDING', 'CLAIMED', 'SENT', 'SKIPPED_UNCONFIGURED', 'RETRY_WAIT', 'DEAD_LETTER')),
    attempt_count      INTEGER NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    max_attempts       INTEGER NOT NULL DEFAULT 5 CHECK (max_attempts BETWEEN 1 AND 20),
    next_attempt_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_token        UUID,
    lease_expires_at   TIMESTAMPTZ,
    last_error_code    TEXT CHECK (last_error_code IS NULL OR char_length(last_error_code) <= 80),
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at       TIMESTAMPTZ,
    CONSTRAINT fk_outbox_tenant_notification
        FOREIGN KEY (tenant_id, notification_id)
        REFERENCES public.workflow_notifications(tenant_id, notification_id)
        ON DELETE RESTRICT
);

CREATE UNIQUE INDEX uq_notification_outbox_tenant_channel_idem
    ON public.notification_outbox (tenant_id, channel, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_notification_outbox_claimable
    ON public.notification_outbox (status, next_attempt_at)
    WHERE status IN ('PENDING', 'RETRY_WAIT');

CREATE INDEX idx_notification_outbox_expired_claimed
    ON public.notification_outbox (lease_expires_at)
    WHERE status = 'CLAIMED';

CREATE INDEX idx_notification_outbox_tenant_status
    ON public.notification_outbox (tenant_id, status, created_at DESC);

CREATE OR REPLACE FUNCTION public.enforce_notification_outbox_immutability()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY INVOKER
SET search_path = pg_catalog, public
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

REVOKE ALL ON FUNCTION public.enforce_notification_outbox_immutability() FROM PUBLIC;

DROP TRIGGER IF EXISTS trg_notification_outbox_immutable ON public.notification_outbox;
CREATE TRIGGER trg_notification_outbox_immutable
    BEFORE UPDATE OR DELETE ON public.notification_outbox
    FOR EACH ROW EXECUTE FUNCTION public.enforce_notification_outbox_immutability();

REVOKE ALL ON public.notification_outbox FROM PUBLIC;
GRANT SELECT, INSERT, UPDATE ON public.notification_outbox TO somnisense_app;

ALTER TABLE public.notification_outbox ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_outbox FORCE ROW LEVEL SECURITY;

-- Interactive callers can only INSERT for their active tenant & own newly created notification.
CREATE POLICY outbox_restrictive_insert_tenant
    ON public.notification_outbox AS RESTRICTIVE FOR INSERT
    WITH CHECK (tenant_id = public.current_somnisense_tenant_id());

-- Only the dedicated background ROLE_notification_worker context may SELECT or UPDATE outbox rows.
-- Interactive roles (system_admin, researcher_analyst, clinician_reviewer, patient) have zero read/write access.
CREATE POLICY outbox_restrictive_select_worker
    ON public.notification_outbox AS RESTRICTIVE FOR SELECT
    USING (
        current_user = 'somnisense_migrator'
        OR public.has_somnisense_role('ROLE_notification_worker')
    );

CREATE POLICY outbox_restrictive_update_worker
    ON public.notification_outbox AS RESTRICTIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_notification_worker'))
    WITH CHECK (public.has_somnisense_role('ROLE_notification_worker'));

CREATE POLICY outbox_insert_creator
    ON public.notification_outbox AS PERMISSIVE FOR INSERT
    WITH CHECK (
        (
            public.has_somnisense_role('ROLE_researcher_analyst')
            OR public.has_somnisense_role('ROLE_clinician_reviewer')
        )
        AND public.internal_notification_owned_by_actor(notification_id)
    );

CREATE POLICY outbox_select_worker
    ON public.notification_outbox AS PERMISSIVE FOR SELECT
    USING (
        current_user = 'somnisense_migrator'
        OR public.has_somnisense_role('ROLE_notification_worker')
    );

CREATE POLICY outbox_update_worker
    ON public.notification_outbox AS PERMISSIVE FOR UPDATE
    USING (public.has_somnisense_role('ROLE_notification_worker'))
    WITH CHECK (public.has_somnisense_role('ROLE_notification_worker'));

-- =============================================================================
-- 2. Narrow SECURITY DEFINER helper for worker delivery-attempt recording
-- =============================================================================

CREATE OR REPLACE FUNCTION public.internal_record_outbox_delivery_attempt(
    p_attempt_id          UUID,
    p_outbox_id           UUID,
    p_lease_token         UUID,
    p_delivery_status     TEXT,
    p_provider            TEXT,
    p_provider_ref        TEXT,
    p_error_code          TEXT,
    p_idempotency_key     TEXT
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public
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

REVOKE ALL ON FUNCTION public.internal_record_outbox_delivery_attempt(UUID, UUID, UUID, TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.internal_record_outbox_delivery_attempt(UUID, UUID, UUID, TEXT, TEXT, TEXT, TEXT, TEXT) TO somnisense_app;

-- Allow worker helper (executed as somnisense_migrator) to insert/deduplicate into notification_delivery_attempts
-- strictly under active ROLE_notification_worker check enforced inside the function.
DROP POLICY IF EXISTS nda_restrictive_tenant_select ON public.notification_delivery_attempts;
CREATE POLICY nda_restrictive_tenant_select
    ON public.notification_delivery_attempts AS RESTRICTIVE FOR SELECT
    USING (
        tenant_id = public.current_somnisense_tenant_id()
        OR (current_user = 'somnisense_migrator' AND public.has_somnisense_role('ROLE_notification_worker'))
    );

DROP POLICY IF EXISTS nda_select_worker_internal ON public.notification_delivery_attempts;
CREATE POLICY nda_select_worker_internal
    ON public.notification_delivery_attempts AS PERMISSIVE FOR SELECT
    USING (
        current_user = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_notification_worker')
    );

DROP POLICY IF EXISTS nda_restrictive_tenant_insert ON public.notification_delivery_attempts;
CREATE POLICY nda_restrictive_tenant_insert
    ON public.notification_delivery_attempts AS RESTRICTIVE FOR INSERT
    WITH CHECK (
        tenant_id = public.current_somnisense_tenant_id()
        OR (current_user = 'somnisense_migrator' AND public.has_somnisense_role('ROLE_notification_worker'))
    );

DROP POLICY IF EXISTS nda_insert_worker_internal ON public.notification_delivery_attempts;
CREATE POLICY nda_insert_worker_internal
    ON public.notification_delivery_attempts AS PERMISSIVE FOR INSERT
    WITH CHECK (
        current_user = 'somnisense_migrator'
        AND public.has_somnisense_role('ROLE_notification_worker')
    );
