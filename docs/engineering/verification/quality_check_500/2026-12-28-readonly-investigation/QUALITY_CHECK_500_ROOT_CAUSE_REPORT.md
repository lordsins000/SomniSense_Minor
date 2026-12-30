# Quality-check HTTP 500 — Read-only root-cause investigation

**Incident:** `smoke-20261228-170334-db74ca`  
**Patient:** `5569709b-b940-4212-91ef-6e0e2ebd1ffc`  
**Session:** `eb65e77e-a328-4a31-9fc9-6a3f837e195c`  
**Verdict: INCONCLUSIVE**

## Executive verdict

The evidence confirms a backend `POST /api/v1/sessions/{sessionId}/quality-check` returned HTTP 500 with `INTERNAL_ERROR`. The retained logs do not contain the request, backend exception, stack trace, or a correlated downstream quality-audit request. The disposable database was removed, so its records cannot now be queried.

The most likely failure region is the backend quality-check path before it received a usable FastAPI response. In particular, the inference service log contains no `POST /internal/v1/quality-audit`; if the retained access log is complete, this places the failure before that request reached FastAPI. This is a stage-level inference, not a confirmed root cause. The exact failing statement and exception are unknown.

## Incident timeline and evidence

The authoritative qualification evidence is in `docs/engineering/verification/multi_patient_concurrency/2026-12-28-run-01/`:

- `MULTI_PATIENT_CONCURRENCY_REPORT.md`, section “T1: one synthetic patient/study,” records the two accepted assets, readiness, finalization and the quality-check 500. The report records finalization as `28-12-2026 17:12:06` without a timezone. It does not record the quality-check request timestamp or correlation ID.
- `concurrency_results.json`, `t1`, records HTTP 500 / `INTERNAL_ERROR`, zero persisted assessments and runs, and `inference_dispatched: false`.
- `FAILURE_AND_LIMITATION_REGISTER.md`, F-01 and F-03, records the failure and that backend logs had no diagnostic.
- The preceding upload returned HTTP 200; both asset hashes matched the generated files. Readiness was `READY_FOR_PROCESSING`. Finalization returned HTTP 200 and a non-null `finalizedAt`.

Preserved runtime log evidence is under `data/smoke_runtime/concurrency-20261228-run-02/logs/smoke-20261228-170334-db74ca/`:

- `backend.stdout.log` lines 1–24 contain application startup through DispatcherServlet initialization, ending `2026-12-28T22:34:01.8606195+05:30`. It contains no quality-check request, exception, stack trace, or transaction error. `backend.stderr.log` is empty. These logs therefore do not supply a timestamp for the failing request.
- `inference.stderr.log` lines 5–22 contain structured inference events: health/readiness successes and one `internal_error` with `INVALID_INTERNAL_TOKEN` (line 9), followed by request completion (line 10). The run report identifies this as an intentional direct health probe; it is not evidence about the quality-check request.
- `inference.stdout.log` contains access entries for health/readiness/CUDA status probes only; no `POST /internal/v1/quality-audit` or `/internal/v1/infer` appears. This supports, but cannot prove, that quality audit did not reach the inference service.
- `frontend.stderr.log` is empty; `frontend.stdout.log` contains Vite startup only. Neither is on the backend quality-check call path.
- `flyway.log` concerns disposable database migration/startup, not the quality-check request. No migration error was correlated to T1.

No exact quality-check request timestamp, request/correlation ID, exception or stack trace can be recovered from the retained material. The backend startup timestamp must not be mistaken for the request time.

## Relevant backend call path

1. `backend/src/main/java/com/somnisense/advanced/web/SessionController.java:147-158` maps `POST /{sessionId}/quality-check`, authorizes with `sessionAccessGuard.canModifySession`, and calls `inferenceService.triggerQualityCheck(...)`.
2. `backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java:608-653` checks inference enablement, normalizes the QC profile, and reads the session/patient and asset snapshot in `readTx`. With the authoritative resolver configured, it resolves the session asset versions and selects `RAW_AUDIO_WAV` and `SPO2_1HZ_CSV` refs (lines 628-641).
3. Lines 655-668 apply session eligibility, require at least one asset, and call `verifyAndEnforceAudioAdmissionBudget`. That method verifies digests and inspects WAV/CSV bytes via `blobStorage.inspectVerifiedAsset` and `streamValidator.inspectForFinalization` (`InferenceOrchestrationService.java:2306-2338`), then enforces calculated duration/memory bounds (2340-2380 and following).
4. Lines 670-681 call `FastApiInferenceClient.qualityAudit`, which posts `/internal/v1/quality-audit`.
5. Only after that call returns a response does lines 683-708 serialize response data and enter `writeTx`; that transaction reloads/locks the session, rechecks eligibility, may change lifecycle to `SYNC_AUDITED`, saves a `SignalQualityAssessmentEntity`, and records the audit event. The entity requires a session and non-null schema version, percentages, and JSON feature quantiles (`backend/src/main/java/com/somnisense/advanced/domain/SignalQualityAssessmentEntity.java:26-47,52-66`).

`FastApiInferenceClient.java:376-443` sends the token-authenticated request and maps downstream HTTP errors to typed `UpstreamInferenceException`s, connection failures to `InferenceConnectException`, and read failures to `InferenceReadTimeoutException`. Those typed API exceptions normally retain their own error codes/statuses. In contrast, `GlobalExceptionHandler.java:64-74` converts an otherwise unhandled exception to HTTP 500 `INTERNAL_ERROR`; it does not log the exception or stack trace. This explains the generic response and the diagnostic gap, but does not identify the throw site.

### Exact exception and persistence ordering

**Exact exception/stack trace: not present in retained evidence.** The request’s generic error code is not the Java exception class. The response alone cannot distinguish a null/serialization/runtime defect, an unanticipated storage/validation exception, a JPA/transaction exception, or another unhandled failure.

The quality assessment save is after the FastAPI quality-audit call and within the write transaction. Therefore, zero assessments is consistent with an exception before the save, a failure during/after save causing transaction rollback, or a successful save followed by rollback from a later operation in that transaction. The subsequent readback in the qualification report found zero. It does not distinguish those cases. The quality-check endpoint itself does not create a `PredictionRunEntity` or dispatch `/infer`; run creation is a separate endpoint/path. Thus zero prediction runs is expected if T1 stopped at quality assessment and is not an independent clue to the throw site.

## Incident-specific observations

- **Finalization and lifecycle status:** `RecordingFinalizationService.java:232-237` sets and flushes `finalizedAt`; it does not set lifecycle status there. In the quality eligibility logic, `InferenceOrchestrationService.java:2548-2612`, CREATED is not rejected by lifecycle status; FAILED, ARCHIVED and purged sessions are rejected. The actual precondition is non-null `finalizedAt` at lines 2602-2609. The later quality transaction changes CREATED/UPLOADING/STREAM_VALIDATED to SYNC_AUDITED at lines 692-697. The observed CREATED status after finalization is therefore not, by itself, an explanation for this 500. A missing/unreadable finalizedAt in the QC read snapshot could reject the call, but would produce the explicit `SESSION_NOT_FINALIZED` conflict, not the reported generic code.
- **Asset validation and alignment UNKNOWN:** `triggerQualityCheck` selects assets and hashes, checks their bytes and resource budget, and sends storage keys, digests and numeric sync slope/intercept to the quality-audit service. The inspected QC method does not branch on an asset `validationStatus` or a cross-file wall-clock alignment status. Relative CSV time may affect byte-level CSV inspection or the downstream quality-audit implementation, but no trace shows that it did; the absence of a FastAPI quality POST argues against a downstream alignment rejection if the access log is complete. The report’s “UNKNOWN” findings must not be treated as the cause.
- **Hash matching and readiness:** Matching hashes and `READY_FOR_PROCESSING` establish upload/readiness evidence only. The QC path independently resolves and rechecks stored asset bytes, so those earlier results do not prove that this later operation passed every check.

## Confidence and alternatives

- **Confirmed:** HTTP 500 `INTERNAL_ERROR`; no quality assessment or prediction run in the qualification’s post-request checks; T2/T3 not run; no retained backend diagnostic; disposable database subsequently removed.
- **Probable:** failure in the backend quality-check path before a usable quality-audit result, and likely before a request reached FastAPI given the absence of a logged quality POST and generic backend error handling.
- **Unknown:** exact throw site and cause. Candidates left open by evidence include asset resolution/read transaction, digest/inspection/budget handling, request construction/serialization, transport, or write-transaction/save/commit. The retained logs do not discriminate these. A downstream service failure remains possible if its access/event logs are incomplete.
- **Not supported:** attributing the error to lifecycle status CREATED, UNKNOWN validation/alignment, the unrelated invalid-token health probe, or a specific database constraint.

## Smallest justified corrective action

No functional code correction is justified from this evidence. The smallest justified diagnostic correction is to make the generic backend exception handler emit a sanitized server-side exception class/stack trace and request correlation ID, while keeping response details and sensitive values private. Preserve or correlate the FastAPI access/event logs using the same request ID. This is an observability recommendation only; it is not implemented here.

## Evidence required to resolve the root cause

A future separately authorized disposable smoke run would need, at minimum:

1. The quality-check request’s exact timestamp with timezone, HTTP response body, and request/correlation ID.
2. A backend exception stack trace correlated to that ID, including causal chain and transaction completion/rollback outcome; no credentials, tokens, or patient payloads in logs.
3. A matching FastAPI access/event record proving whether `/internal/v1/quality-audit` was reached and, if so, its status, sanitized error code/type and duration.
4. Stage markers or sanitized diagnostics around asset resolution, digest/inspection/budget completion, downstream response, and QC transaction/save/commit.
5. Before cleanup, read-only verification of QC rows and session status, plus a clearly captured request result. The removed T1 database cannot provide these records now.

No additional concurrency run is authorized by this report. The above evidence requirements do not initiate or approve one.

## Read-only integrity confirmation

No source, configuration, database, service, container, or persistent runtime state was modified for this investigation. No database was recreated or queried; the T1 disposable database was already removed. No tests, migrations, API calls, or inference dispatch were performed. The only project artifact produced is this report.
