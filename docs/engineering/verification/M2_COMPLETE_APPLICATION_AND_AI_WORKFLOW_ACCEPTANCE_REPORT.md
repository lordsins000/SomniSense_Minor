# SOMNISENSE ADVANCED — M2 Complete Application & AI Workflow Acceptance Report

- **Branch:** `feature/backend-m2-application-workflows`
- **Parent Commit:** `3422006acb6c710a01cdd4dbc311dae4569e23ac` (`feature/backend-m1-foundation`, PR #1 open targeting `phase1/p1-foundation-remediation`)
- **Migration Baseline:** `V1`–`V30` (`V1`–`V25` and `V26`–`V29` untouched; forward-only `V30__m2_mapping_provenance_and_notification_delivery.sql`)
- **RLS Posture:** `37/37` application tables `ENABLE + FORCE ROW LEVEL SECURITY`; `somnisense_app` `NOSUPERUSER`, `NOBYPASSRLS`
- **Overall M2 Verdict:** **ACCEPTED (with documented pre-SMTP / external-UAT conditions)**

---

## 1. Executive Summary

Milestone M2 closes the ingestion/QC parity blockers (`BLK-01`, `BLK-02`, `BLK-03`), pins CSV column-mapping provenance immutably into inference run snapshots, adds database-backed notification idempotency and append-only delivery tracking (`V30`), and verifies the frozen `P6B_Hardened6B_DualPath_PlattCal_v1` runtime bundle on both **CUDA** and **CPU** using C-drive-local assets only.

Both independent reviews cleared the final M2 state:
- **Security Auditor:** **`PASS`** (zero remaining High, Medium, or in-scope Low issues; prior High #1 and Medium #2–#4 remediated and re-verified)
- **Independent Code Reviewer:** **`APPROVE WITH NOTES`** (zero remaining Blockers or Warnings; prior B-1 and W-1–W-5 remediated and re-verified)

---

## 2. Scope & Key Changes

### 2.1 Forward-Only Database Migration (`V30`)
File: [`backend/src/main/resources/db/migration/V30__m2_mapping_provenance_and_notification_delivery.sql`](../../../backend/src/main/resources/db/migration/V30__m2_mapping_provenance_and_notification_delivery.sql)

1. **`prediction_run_asset_inputs` provenance columns (BLK-01):** Added nullable `timestamp_column`, `measurement_column`, and `timezone_override` with `btrim(...) <> ''` and length `CHECK` constraints (`<= 255` / `<= 255` / `<= 64`). Existing `V20` immutability trigger (`trg_prediction_run_asset_inputs_immutable`) continues blocking all `UPDATE`/`DELETE`.
2. **`workflow_notifications.idempotency_key`:** Added nullable `idempotency_key` (`<= 160`, non-blank), partial unique index `uq_workflow_notifications_tenant_idem (tenant_id, idempotency_key)`, composite unique key `uq_workflow_notifications_tenant_notif (tenant_id, notification_id)`, and updated `enforce_workflow_notification_immutability()` to prevent modifying `idempotency_key`.
3. **Creator-scoped RLS helpers (remediating cross-role `FORCE RLS`):**
   - `wn_select_migrator_internal` on `workflow_notifications` (`current_user = 'somnisense_migrator'`, still constrained by `V21`'s `wn_restrictive_tenant`).
   - `internal_notification_owned_by_actor(UUID)` (`STABLE SECURITY DEFINER`, `SET search_path = pg_catalog, public`, `REVOKE ALL FROM PUBLIC`, `GRANT EXECUTE TO somnisense_app`).
   - `internal_find_notification_id_by_idem(TEXT)` (same least-privilege scoping; allows creator-scoped idempotency lookup without relaxing recipient-only `wn_select`).
4. **`notification_delivery_attempts` append-only ledger:** `ENABLE + FORCE RLS`, `RESTRICTIVE` tenant policies, composite FK `fk_nda_tenant_notification (tenant_id, notification_id) ON DELETE RESTRICT`, `BEFORE UPDATE OR DELETE` trigger raising `42501` (`REVOKE ALL FROM PUBLIC`), `SELECT, INSERT` grants only to `somnisense_app`, zero `ROLE_system_admin` access, and `nda_insert` enforcing `internal_notification_owned_by_actor(notification_id)` so cross-role senders succeed while recipients cannot forge attempts.

### 2.2 Ingestion, Mapping Propagation & Validation Parity (`BLK-01`–`BLK-03`)
- **`BLK-01` — End-to-end mapping propagation & immutable pinning:**
  - `AuthoritativeAssetResolver` queries `asset_mapping_decisions` only for `*_CSV` streams using deterministic `findAllByAssetVersionIdOrderByDecidedAtDescDecisionIdDesc`, propagates `timestampColumn` / `measurementColumn` / `timezoneOverride`, and binds them into `computeSnapshotSha256`.
  - `RecordingFinalizationService`, `InferenceOrchestrationService`, `DurableInferenceQueueService` (claim replay from pinned `prediction_run_asset_inputs`), `FastApiInferenceClient`, `schemas.py` (`max_length=255/64`), `quality_audit.py`, and `inference_engine.py` carry mapped columns end-to-end.
  - `spo2_timezone_override` is explicitly treated as **provenance-only metadata** on the frozen P6B runtime (P6B SpO₂ expects relative seconds).
- **`BLK-02` — Java/Python CSV & JSON validation parity:**
  - `StreamValidator` enforces strict RFC-4180 CSV parsing, `MAX_CSV_LINE_CHARS = 65_536`, `MAX_CSV_COLUMNS = 128`, `MAX_CSV_ROWS = 500_000`, `MAX_TOTAL_CSV_LINES = 510_000`, underscore numeric rejection, exact-case-first header lookup, truncated reflected column names (`<= 64` chars), heap `ArrayDeque<JsonFrame>` container stack, `MAX_JSON_TOKENS = 1_000_000L` (counting root token), and `MAX_JSON_DEPTH = 128`.
  - `RecordingInspectorService` allows explicit non-positional SpO₂ mapping, checks column `0` when `tsIdx > 0`, validates `cleanCols[tsIdx]` for numeric-header warnings, skips all-blank-cell rows in both passes, matches exact-case first, uses RFC-4180 `splitCsvRecord` for comma-delimited CSVs, and enforces `MAX_TOTAL_CSV_LINES`.
  - `quality_audit.py` reads header **and** every data row via bounded `_read_bounded_csv_line(fh)` *before* invoking `csv.reader([raw_line.rstrip("\r\n")], strict=True)`, resolving the header-with-newline bypass, data-row pre-parse bounding, bare-`\r` handling, exact `65_536` row boundary, and `MAX_TOTAL_CSV_LINES`.
- **`BLK-03` — QC HTTP 500 status:**
  - The historical `2026-12-28` T1 QC HTTP `500` did **not** reproduce on the current codebase. Malformed CSVs and missing/duplicate mapped columns return structured HTTP `400 INVALID_CSV_FORMAT`; mapped non-positional CSV + WAV returns `200 OK`.

### 2.3 Idempotent Notifications & Delivery Tracking
- `WorkflowNotificationRepository.insertIfAbsent` and `NotificationDeliveryAttemptRepository.insertAttemptIfAbsent` use atomic `INSERT ... ON CONFLICT ... DO NOTHING` matching `V30`'s partial unique indexes (eliminating RLS self-blindness and concurrent race aborts).
- `WorkflowNotificationService.emitIdempotent` assigns `UUID.randomUUID()` explicitly before `insertIfAbsent`, truncates `provider` (64), `providerMessageRef` (255), `errorCode` (80), and `idempotencyKey` (160), guards email attempt persistence inside `try/catch`, and never includes clinical findings/PHI in generic email bodies.
- `ClinicalWorkflowService` and `ClinicalReportService` pass deterministic idempotency keys (`submit:<session>:v<n>`, `return-correction:...`, `resubmit:...`, `cancel-review:...`, `revision-requested:...`, `revision-started:...`, `report-approved:<id>`, `report-rejected:<id>`, `report-released:<id>:staff`, `report-released:<id>:patient:<uid>`).
- `NotificationController` exposes `GET /api/v1/notifications/{notificationId}/deliveries` with recipient-isolated lookup (uniform `404` on mismatch) and `WORKFLOW_NOTIFICATION_DELIVERIES_READ` audit logging (`ALLOW` / `DENY`).

---

## 3. Verification Evidence

### 3.1 Live Frozen `P6B` Runtime Probes (`data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1`)
- **CUDA probe** (prior turn, `task-5354`, `X-Internal-Service-Token` enforced):
  - Unauthenticated `GET /internal/v1/health` → `401`; unauthenticated `POST /internal/v1/quality-audit` → `401`
  - Authenticated health → `UP`, `device=cuda`, `manifest_verified=True`, `artifact_count=27`, `bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
  - Authenticated quality-audit (90s 4 kHz PCM16 WAV + non-positional mapped SpO₂ CSV `aux_idx,sat_pct,elapsed_s`) → `200 OK` (`47ms`, `n_sec_audio=90`, `n_sec_spo2=90`, `valid_spo2_pct=100.0`, `valid_audio_pct=100.0`)
  - Authenticated infer (frozen P6B weights + calibrator `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`) → `200 OK` (`13297ms`, `folds=[0,1,2,3]`, `abstain_pct=0.0`, `events=0`, `npz_sha_prefix=0c2ffc4391464850`, `research_disclaimer=NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`)
- **CPU, tamper, bad-SHA, and abstention probe** (`CUDA_VISIBLE_DEVICES="-1"`):
  - `CUDA_AVAILABLE_ENV_MINUS_1: False`
  - `CPU_HEALTH: UP device=cpu manifest_verified=True artifact_count=27 bundle_sha=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
  - `CPU_QA_200: audio_s=90 spo2_s=90 valid_spo2=100.0`
  - `BAD_BUNDLE_SHA: 409 BUNDLE_SHA256_MISMATCH`
  - `TAMPER_ASSET_SHA: 500 ARTIFACT_CHECKSUM_MISMATCH` (fail-closed; status code `500` preserved per existing contract in `test_api_and_quality_audit.py:290`)
  - `CPU_INFER_200: 245ms device=cpu folds=[0,1,2,3] abstain_pct=0.0 events=0 npz_sha=fafbc756e850ea3b cal_sha=30c8c8a2d3e16862 disclaimer=NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`
  - `ABSTAIN_RESULT: 200 abstained_full=True abstain_pct=100.0 reasons=['spo2_unavailable_or_all_missing', 'R6_Composite_Hardened6B:spec_flatness_30s_max']`
- **Frozen operating regimes:** `test_frozen_p6b_manifest_preserves_unseen_runtime_flag` verified `validated_for_unseen_runtime: false` on all 4 regimes (`MAXF1`, `FA_LE_10`, `FA_LE_5`, `FA_LE_5_CONSERVATIVE`).

### 3.2 Automated Test Results
| Suite / Command | Result |
|---|---|
| Python targeted pytest (`test_m2_mapping_and_parity.py`, `test_api_and_quality_audit.py`, `test_security_and_bundle.py`) — post-fix | **`17 passed, 1 warning in 6.72s`** |
| Maven PG19 19-suite regression (`task-5414`) — pre-review | **`77/77 PASS`, `0` failures, `0` errors, `0` skipped (`1m32s`)** |
| Maven PG19 10-suite regression (`task-5504`) — post-fix | **`43/43 PASS`, `0` failures, `0` errors, `0` skipped (`35.45s`)** |

Suites verified in `task-5504`: `M2ApplicationAndAiWorkflowUnitTest`, `M2SchemaAndNotificationDeliveryIntegrationTest` (including real `somnisense_app` cross-role `INSERT`, recipient forgery rejection, `idempotency_key` immutability, `internal_find_notification_id_by_idem` creator vs recipient check, `37/37 FORCE RLS`, `NOBYPASSRLS`), `M1SecurePlatformFoundationIntegrationTest` (pinned `V29`), `P3AssetToInferenceBridgeTest`, `P4ClinicalWorkflowAndReportingTest`, `P6SecurityReliabilityHardeningTest`, `P2StudyUploadAndVersioningTest`, `P2V14MigrationAndUpgradeTest`, `M5PatientPortalBackendIntegrationTest`, `CsvAndReadinessReconciliationTest`.

*(Note: `task-5414` also passed `M3AIdentityTenantLifecycleIntegrationTest`, `M4AdminGovernanceIntegrationTest`, `M5PatientPortalAdversarialIntegrationTest`, `M5PatientBackendUnitTest`, `M5Stage3BDurableQueueIntegrationTest`, `M5Stage3CGpuLeaseIntegrationTest`, `P1ContractRemediationIntegrationTest`, `P1ContractRemediationUnitTest`, and `P2QdReadinessAndRecoveryUnitTest`.)*

### 3.3 Independent Reviews
- **Security Auditor (`M2 Security Auditor`):** Initial `FAIL` (High #1 `nda_insert` cross-role self-block / recipient forgery, Med #2–#4) → **Re-Audit: `PASS`** (all High, Medium, and in-scope Low findings closed).
- **Independent Code Reviewer (`M2 Independent Code Reviewer`):** Initial `REQUEST CHANGES` (B-1, W-1–W-5) → **Re-Review: `APPROVE WITH NOTES`** (all Blockers and Warnings closed).

---

## 4. Preservation Checks & Explicit Non-Claims

- **`V1`–`V25` and `V26`–`V29` untouched:** Verified via `git diff --name-only 94f6c7227d964553500cce60c2bbd9c3d238dea7..HEAD -- backend/src/main/resources/db/migration/` (only `V26`–`V29`) and `git diff --name-only -- backend/src/main/resources/db/migration/` (empty).
- **Protected components untouched:** Zero modifications to `SOMNISENSE BASIC`, `frontend/`, `simulator/`, `P6B` weights/calibration, `SQE`, `I:\`, or the `57` excluded/held files (+ `BACKEND_CURRENT_STATE_AUDIT.md`).
- **Deferred / external items (explicitly NOT claimed complete):**
  1. **Pre-SMTP async outbox:** `EmailDeliveryPort.send(...)` executes synchronously inside the caller's write transaction; safe today because only disabled/in-memory adapters exist. Move to `AFTER_COMMIT` / transactional outbox before enabling any real SMTP provider.
  2. **Live external integrations:** Live SMTP delivery, MFA, and Keycloak authenticated browser E2E were not executed in M2.
  3. **Deployment role name coupling:** `V30`'s `wn_select_migrator_internal` matches repository convention (`current_user = 'somnisense_migrator'`); staging/production Flyway migrations must run under `somnisense_migrator`.
  4. **Non-blocking code note:** `WorkflowNotificationService.emitIdempotent` returns a transient entity (`getNotificationId() == null`) on the `insertIfAbsent` path (and `null` on duplicates); no current caller inspects the returned entity's ID.
  5. **Provenance-only timezone field:** `spo2_timezone_override` is persisted and propagated as provenance metadata; P6B SpO₂ processing continues to require relative seconds.
  6. **Minor defense-in-depth note:** `MAX_TOTAL_CSV_LINES` is enforced in `RecordingInspectorService` and `quality_audit.py` and in `StreamValidator.validateSpo2Csv`; optional future parity mirroring in legacy `StreamValidator.validatePhysCsv1Hz`.
