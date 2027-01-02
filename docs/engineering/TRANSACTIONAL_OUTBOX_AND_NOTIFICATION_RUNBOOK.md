# SOMNISENSE ADVANCED — Transactional Notification Outbox & Delivery Runbook (`V31`)

## 1. Architecture

Introduced in `V31__m3_notification_outbox_and_delivery_queue.sql` to eliminate synchronous email I/O inside clinical/workflow database transactions:

1. **Atomic Enqueue (inside business write tx):** `WorkflowNotificationService.emitIdempotent(...)` writes `workflow_notifications` (returning the real assigned `notificationId`), appends `IN_APP` `SENT` to `notification_delivery_attempts`, and enqueues an `EMAIL` row in `public.notification_outbox` (`status='PENDING'`, `max_attempts=5`) via `ON CONFLICT (tenant_id, channel, idempotency_key) DO NOTHING`.
2. **Short Claim Tx (`ROLE_notification_worker`):** `NotificationOutboxWorker.claimBatch(...)` locks ready rows (`PENDING`/`RETRY_WAIT` with `next_attempt_at <= now()`, or expired-lease `CLAIMED` rows with `lease_expires_at <= now()`) using `FOR UPDATE SKIP LOCKED`, increments `attempt_count`, mints a UUID `lease_token`, and commits immediately (`60s` lease).
3. **External Dispatch (NO DB tx / connection held):** Invokes `EmailDeliveryPort.send(...)` with a strictly static, non-PHI subject and body (`"You have a new update in your SomniSense workspace. Sign in to view details."`).
4. **Short Finalize Tx:** Calls `public.internal_record_outbox_delivery_attempt(...)` (`SECURITY DEFINER`, guarded by active `ROLE_notification_worker` + matching `lease_token` + `status='CLAIMED'`) to append an immutable `notification_delivery_attempts` row and transitions the outbox row to `SENT`, `SKIPPED_UNCONFIGURED`, `RETRY_WAIT` (exponential backoff: `10s * 2^(attempt-1)`, capped at `3600s`), or `DEAD_LETTER` (`attempt_count >= max_attempts`).

## 2. Zero-PHI & Security Controls

- **Never stored in `notification_outbox`:** email bodies, clinical findings, diagnoses, patient names, or study titles.
- **RLS Isolation (`ENABLE + FORCE ROW LEVEL SECURITY`):**
  - Interactive callers (`ROLE_researcher_analyst`, `ROLE_clinician_reviewer`) can only `INSERT` for their active tenant and own newly created notification.
  - `ROLE_system_admin`, `ROLE_patient`, `ROLE_clinician_reviewer`, and `ROLE_researcher_analyst` have **zero** `SELECT` or `UPDATE` access to `notification_outbox`.
  - Only the background `ROLE_notification_worker` context may `SELECT`/`UPDATE` outbox rows. No `DELETE` grant exists.
- **Logging:** Never logs recipient email addresses, message bodies, or identifiers.

## 3. Configuration

| Property / Env Var | Default | Purpose |
|---|---|---|
| `somnisense.email.provider` / `SOMNISENSE_EMAIL_PROVIDER` | `disabled` | Fail-closed default (`SKIPPED_UNCONFIGURED`). Set `test` only for in-memory test adapter. |
| `somnisense.notifications.outbox.scheduler-enabled` | `false` | Opt-in background polling (`OutboxSchedulingConfig` activates `@EnableScheduling` strictly when `true`). |
| `somnisense.notifications.outbox.poll-delay-ms` | `10000` | Poll interval between worker sweeps. |

## 4. Local Mailpit Testing (Optional, Dev Only)

Production SMTP is **not** enabled in Release 1. For local SMTP adapter testing without external mail delivery, start an isolated Mailpit container (never touching existing project containers):

```powershell
docker run --rm --name somnisense-mailpit-dev -p 127.0.0.1:1025:1025 -p 127.0.0.1:8025:8025 axllent/mailpit:latest
```

Inspect captured synthetic messages at `http://127.0.0.1:8025`. Before enabling any real SMTP provider in staging/production, implement an `SmtpEmailDeliveryAdapter` implementing `EmailDeliveryPort` with TLS-only auth, secret-manager credentials, and external deliverability/SPF/DKIM verification.

## 5. Operations & Recovery

- **Dead-letter inspection:** Query `notification_outbox` strictly via restricted migrator role (`somnisense_migrator`) — never print `recipient_address` into logs or tickets.
- **Crash recovery:** Expired `CLAIMED` leases (`lease_expires_at <= now()`) are automatically reclaimed on the next worker sweep and emit `somnisense.outbox.outcomes{outcome="lease_recovered"}`.
- **Monitoring:** See [`../operations/MONITORING_AND_ALERTING.md`](../operations/MONITORING_AND_ALERTING.md).
