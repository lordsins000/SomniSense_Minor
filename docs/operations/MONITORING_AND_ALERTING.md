# SOMNISENSE ADVANCED — Monitoring, Health Probes & Alerting

Uses existing Spring Boot Actuator + Micrometer foundation (no redundant monitoring stack added). Logs emit structured JSON (`logging.structured.format.console: logstash`) with `correlation_id` MDC binding.

**Strict Privacy Rule:** Never attach `tenant_id`, `patient_id`, `session_id`, `user_id`, email addresses, tokens, passwords, signed URLs, or raw recordings as metric tags or log fields.

## 1. Health Probes

| Endpoint | Exposure | Auth | Contents |
|---|---|---|---|
| `GET /actuator/health/liveness` | Public probe | `permitAll()` | `livenessState` (`show-details: never`) |
| `GET /actuator/health/readiness` | Public probe | `permitAll()` | `readinessState,db` (`show-details: never`, `503` when DB unavailable) |
| `GET /actuator/metrics` | Restricted | `ROLE_system_admin` | Fixed-label Micrometer metrics |

## 2. Fixed-Label Micrometer Metric Catalog (`OperationalMetrics`)

| Metric Name | Type | Bounded Tags | Meaning |
|---|---|---|---|
| `somnisense.queue.depth` | Gauge | *(none)* | Current durable inference queue depth |
| `somnisense.queue.oldest.age` | Gauge | *(none)* | Age (seconds) of oldest pending inference job |
| `somnisense.gpu.execution.active` | Gauge | *(none)* | `1` when GPU lease active, `0` otherwise |
| `somnisense.gpu.execution.max` | Gauge | *(none)* | Constant `1.0` single-GPU concurrency bound |
| `somnisense.gpu.lease.outcomes` | Counter | `outcome` (`acquired`,`busy`,`expired`,`recovered`,`recovery_empty`,`failed`) | GPU lease lifecycle events |
| `somnisense.inference.duration` | Timer | `outcome` (`success`,`error`) | End-to-end P6B inference latency |
| `somnisense.inference.failures` | Counter | *(none)* | Failed inference executions |
| `somnisense.inference.abstentions` | Counter | *(none)* | Full/safety-rule abstentions |
| `somnisense.qc.duration` | Timer | `outcome` (`success`,`error`) | Technical QC execution latency |
| `somnisense.qc.failures` | Counter | *(none)* | Failed QC requests |
| `somnisense.qc.abstentions` | Counter | *(none)* | QC-triggered abstentions |
| `somnisense.report.workflow.duration` | Timer | `action` (`submitted`,`started`,`returned`,`resubmitted`,`cancelled`,`created`,`approved`,`rejected`,`released`) | Clinical workflow transition latency |
| `somnisense.outbox.pending.depth` | Gauge | *(none)* | Pending notification outbox items |
| `somnisense.outbox.retry.depth` | Gauge | *(none)* | Outbox items in `RETRY_WAIT` |
| `somnisense.outbox.dead_letter.depth` | Gauge | *(none)* | Outbox items in `DEAD_LETTER` |
| `somnisense.outbox.oldest.age` | Gauge | *(none)* | Age (seconds) of oldest pending outbox row |
| `somnisense.outbox.outcomes` | Counter | `outcome` (`enqueued`,`sent`,`skipped_unconfigured`,`retry_scheduled`,`dead_letter`,`lease_recovered`,`failed`) | Outbox worker outcomes |
| `somnisense.auth.idp.failures` | Counter | `operation` (`invite`,`password_reset`,`email_verification`,`oidc_login`,`backchannel_logout`,`token_refresh`,`other`) | External IdP / auth failure count |
| `somnisense.storage.operation.duration` | Timer | `operation`, `outcome` | Local filesystem blob latency |
| `somnisense.storage.bytes` / `failures` | Counter | `operation` | Throughput and storage failures |

Built-in Spring metrics also cover HTTP latency/errors (`http.server.requests`), HikariCP pool pressure (`hikaricp.connections.active`, `hikaricp.connections.pending`), and JVM health.

## 3. Recommended Actionable Alert Rules

| Alert | Threshold / Condition | Action |
|---|---|---|
| Readiness Down | `/actuator/health/readiness != 200` for `2m` | Page on-call; check PostgreSQL 19 connectivity and pool exhaustion. |
| Hikari Pool Starvation | `hikaricp.connections.pending > 0` for `1m` | Inspect slow queries or accidental HTTP I/O inside DB tx. |
| HTTP 5xx Spike | `http.server.requests{status=~"5.."}` > `1%` over `5m` | Check `UNEXPECTED_HTTP_500` structured logs by `correlation_id`. |
| Inference Queue Stalled | `somnisense.queue.oldest.age > 600` (10m) | Verify FastAPI `:8090`, GPU lease expiry, and P6B bundle health. |
| Outbox Backlog / Dead-Letter | `somnisense.outbox.dead_letter.depth > 0` OR `somnisense.outbox.oldest.age > 300` | Check `OUTBOX_DEAD_LETTER` logs and email provider status (once enabled). |
| IdP Failure Spike | `rate(somnisense.auth.idp.failures[5m]) > 0.1/s` | Check Keycloak availability, admin client secret rotation, and TLS cert validity. |
| Storage Failure | `increase(somnisense.storage.failures[5m]) > 0` | Check disk space, NTFS/POSIX ACLs, and `check-storage-integrity.ps1`. |
