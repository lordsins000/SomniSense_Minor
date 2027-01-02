# SOMNISENSE ADVANCED — M3 Release 1 Backend Acceptance Report

- **Branch:** `feature/backend-m3-release1-acceptance`
- **Base Branch:** `feature/backend-m2-application-workflows` (`1455f36c590206eb31b6a0af357c6338a458a550`, PR #2 open targeting `feature/backend-m1-foundation`, PR #1 open targeting `phase1/p1-foundation-remediation`)
- **Migration Baseline:** `V1`–`V31` (`V1`–`V25` and `V26`–`V30` untouched; forward-only `V31__m3_notification_outbox_and_delivery_queue.sql`)
- **RLS Posture:** `38/38` application tables `ENABLE + FORCE ROW LEVEL SECURITY`; `somnisense_app` `NOSUPERUSER`, `NOBYPASSRLS`
- **Overall M3 Verdict:** **`PASS WITH EXTERNAL CONDITIONS`** (all Release 1 backend, outbox, OpenAPI, observability, CI, and PG19 backup/restore criteria verified; live external SMTP, hosted HTTPS Keycloak, mandatory MFA, and production multi-host storage remain deployment-time external gates)

---

## 1. Delivered Scope

| Workstream | Status | Key Artifacts |
|---|---|---|
| **A — M1/M2 Follow-Up Defects** | **PASS** | `GlobalExceptionHandler.java` (SQLSTATE `42501` → HTTP `403 ACCESS_DENIED`, sanitized), `PatientDomainService.java` (admin-scoped `existsById` → `404 TENANT_NOT_FOUND` + `23503` FK catch, avoiding non-admin RLS false `404`), `IdentityProvisioningService.java` (safe `DENY` audits + `somnisense.auth.idp.failures` metric on IdP HTTP failures), `WorkflowNotificationEntity.assignGeneratedNotificationIdOnce` (`emitIdempotent` returns real `notificationId`), `M3OutboxAndPatientDomainUnitTest` (duplicate search with `dob=null` & populated `dob`). |
| **B — Transactional Notification Outbox (`V31`)** | **PASS** | `V31__m3_notification_outbox_and_delivery_queue.sql` (`notification_outbox`, `38/38 FORCE RLS`, zero interactive `SELECT/UPDATE`, `NO DELETE` grant, composite FK, column-immutability trigger, `lease_expires_at > now()` fencing, `expired_claimed` partial index, `internal_record_outbox_delivery_attempt`), `NotificationOutboxEntity`, `NotificationOutboxRepository` (`attempt_count < max_attempts`, `deadLetterExhaustedClaims`), `NotificationOutboxWorker` (`PROPAGATION_REQUIRES_NEW`, releases DB tx before `EmailDeliveryPort.send`, stale-lease suppression), `OutboxSchedulingConfig` (default `false`). Default `somnisense.email.provider=disabled` preserved. |
| **C — Stable OpenAPI Contract & CI** | **PASS** | Canonical static [`docs/architecture/openapi/somnisense-v1-openapi.json`](../../architecture/openapi/somnisense-v1-openapi.json) (`OpenAPI 3.1.0`, `96` paths, `116` operations, `226,989` bytes, zero secrets/local paths), `M3OpenApiContractExportTest` (deterministic `basedir` resolution), [`FRONTEND_API_INTEGRATION_GUIDE.md`](../../architecture/FRONTEND_API_INTEGRATION_GUIDE.md), [`.github/workflows/m3-backend-pr-validation.yml`](../../../.github/workflows/m3-backend-pr-validation.yml) (`bash ./backend/mvnw`, pinned `uv==0.13.9`, `permissions: contents: read`, OpenAPI drift gate). |
| **D — Observability & Alerting** | **PASS** | Extended `OperationalMetrics.java` (fixed-label bounded tags: queue, GPU, inference/failures/abstentions, QC/failures/abstentions, report workflow, outbox depths/age/outcomes, auth/IdP failures, storage). Documented probes and alert rules in [`docs/operations/MONITORING_AND_ALERTING.md`](../../operations/MONITORING_AND_ALERTING.md). |
| **E — Deployment, Storage & Real PG19 Backup/Restore** | **PASS** | Documented single-node filesystem storage, env vars, DB role separation, HTTPS/Keycloak requirements in [`DEPLOYMENT_AND_ENVIRONMENT_GUIDE.md`](../DEPLOYMENT_AND_ENVIRONMENT_GUIDE.md) and [`TRANSACTIONAL_OUTBOX_AND_NOTIFICATION_RUNBOOK.md`](../TRANSACTIONAL_OUTBOX_AND_NOTIFICATION_RUNBOOK.md). Executed real 2-container PostgreSQL 19 `pg_dump -Fc` → `pg_restore --list` → `pg_restore --exit-on-error` drill in `M3Release1AcceptanceIntegrationTest`, verifying `38/38 FORCE RLS`, exact row counts, and preserved tenant isolation. |
| **F — Institutional Workflow & Frozen P6B** | **PASS** | All M1–M3 workflows, RBAC, IDOR, cross-tenant RLS, patient-report gating, and immutable provenance verified on synthetic data. Frozen `P6B_Hardened6B_DualPath_PlattCal_v1` v1.0.0, `SQE v1.0.1`, `maxAttempts = 1`, and `validated_for_unseen_runtime: false` (all 4 regimes) remain untouched (CUDA & CPU probes verified in M2). |

---

## 2. Fresh M3 Verification Results

| Check | Result | Evidence |
|---|---|---|
| Full M3 CI backend suite (`task-5701`, 13 classes: `M1*`, `M2*`, `M3*`, `P3*`, `P4*`, `P6*`, `SecurityConfigFailClosedTest`, `GlobalExceptionHandlerDiagnosticsTest`, `OperationalMetricsTest`) | **PASS** | **`52/52 PASS`, `0` failures, `0` errors, `0` skipped (`37.891s`)** |
| Real 2-container PostgreSQL 19 `pg_dump -Fc` / `pg_restore` drill (inside `M3Release1AcceptanceIntegrationTest`) | **PASS** | Restored to fresh `postgres:19.0-alpine3.23`; verified `38/38 FORCE RLS`, row counts, and cross-tenant isolation |
| Static OpenAPI v1 contract export & hygiene (`M3OpenApiContractExportTest`) | **PASS** | `OpenAPI 3.1.0`, `96` paths, `116` ops, `226,989` bytes; `POST /api/v1/admin/patients/{patientId}/user-links/{userId}/verify` present; zero secrets/local paths |
| Python inference parity/API/security pytest (unchanged since M2) | **PASS** (prior M2 run) | `17 passed in 6.72s` — no Python files modified in M3 |
| Live Keycloak 26.8.2 browser SSO / backchannel logout / mandatory MFA | **BLOCKED (External)** | Not launched against existing workstation containers in M3; realm template & HTTPS override requirements documented |
| Live external SMTP delivery | **BLOCKED (External)** | Disabled by default (`somnisense.email.provider=disabled`); `V31` outbox + optional Mailpit dev procedure documented and unit/PG19 verified |

---

## 3. Independent Reviews

- **Security Auditor (`M3 Security Auditor`):** **`PASS WITH NOTES`** — `0` Critical, `0` High, `1` Medium (inherited single-DB-role GUC trust model note — consider separate worker DB role post-Release 1), `5` Low (`L-1`–`L-5`, with `L-1`, `L-2`, `L-3`, `L-5` fixed immediately in M3 and `L-4` resolved via admin-scoped `existsById`).
- **Independent Code Reviewer (`M3 Independent Code Reviewer`):** Initial `REQUEST CHANGES` (`3` Blockers, `5` Warnings) → **Re-Review: `APPROVE WITH NOTES`** (all Blockers and Warnings closed; non-blocking notes: commit `somnisense-v1-openapi.json`, verify `uv==0.13.9` on first CI run, optional warn log on `> 320`-char email, live PG19 Spring-bean outbox worker test optional future enhancement).

---

## 4. Preservation & Outstanding External Conditions

- **Untouched:** `V1`–`V25`, `V26`–`V30`, `SOMNISENSE BASIC`, `frontend/`, `simulator/`, `P6B`/`SQE`, `I:\`, existing Docker containers/volumes (`:5434`, `somnisense-*-1`), and the `57` excluded/held files (+ `BACKEND_CURRENT_STATE_AUDIT.md`).
- **External / Post-Release 1 Conditions Register:**
  1. **Frontend migration (`feature/dashboard-ui`):** Migrate `frontend/src/lib/api/client.ts` from deprecated `PUT /api/v1/admin/patients/{patientId}/user-links/{userId}` (`410 GONE`) to `POST .../verify`.
  2. **Production SMTP:** Implement TLS-only `SmtpEmailDeliveryAdapter` using secret-manager credentials, test against Mailpit then staging relay, and set `somnisense.notifications.outbox.scheduler-enabled=true`.
  3. **Keycloak Production Cutover:** Override all loopback URLs in `infra/keycloak/realm-somnisense-research.json` to HTTPS, verify live backchannel logout and mandatory MFA (`CONFIGURE_TOTP` / `webauthn-register`).
  4. **Off-Device Backups & Multi-Node Storage:** Provision off-host encrypted PostgreSQL backups and shared/object storage before multi-replica or clinical-grade deployments.
  5. **Worker DB Role Isolation (Post-R1):** Optional dedicated PostgreSQL role for `NotificationOutboxWorker` instead of shared `somnisense_app` GUC role.
  6. **Outbox Terminal PII Retention (Post-R1):** Consider scrubbing `recipient_address` on terminal `SENT`/`DEAD_LETTER` rows per institutional retention policy.
