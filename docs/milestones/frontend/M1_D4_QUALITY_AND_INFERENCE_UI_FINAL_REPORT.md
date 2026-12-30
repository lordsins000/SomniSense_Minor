# SOMNISENSE ADVANCED — M1-D4 Quality Assessment and AI Inference UI Final Report

- **Final Milestone Verdict:** **`PASS WITH CONDITIONS`**
- **Milestone Scope:** Researcher-facing Signal Quality Assessment (`/signal-quality`) and AI Inference Runs & Predictions (`/inference-runs`) modules, cross-linked from finalized recording details (`/recordings/{sessionId}`), extending the completed M1-D0/M1-D1/M1-D2/M1-D3 React 19 + TypeScript + Tailwind CSS 4 + TanStack Query v5 frontend inside `frontend/` without modifying `backend/`, `simulator/`, `simulator_service/`, `inference_service/`, `src/`, `tests/`, `pyproject.toml`, `uv.lock`, root `.gitignore`, or frozen model bundles.
- **Conditions:**
  1. **Mocked HTTP / `jsdom` Verification Scope Only:** All automated frontend tests execute against mocked `globalThis.fetch` and mocked `authAdapterOverride` inside `jsdom`. Live runtime integration against Spring Boot (`:8080`), FastAPI inference service (`:8090`), PostgreSQL, and an interactive Chromium/Playwright browser session was not active during this pass and remains a separate live-stack integration gate.
  2. **Pre-Existing Repo Baseline & Production Chunk Advisory:** Pre-existing uncommitted diffs outside `frontend/` from earlier milestones remain untouched. Vite emits an informational single-chunk advisory on [index-DCq-lHZS.js](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/dist/assets/index-DCq-lHZS.js) (`708.13 kB` raw / `206.89 kB` gzip > `500 kB`).

---

## 1. Inspected Backend & Research Contract Mapping

Verified directly against [SessionController.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/SessionController.java), [RegistryAndAuditController.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java), [ApiDtos.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/ApiDtos.java), [DomainEnums.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/domain/DomainEnums.java), [InferenceOrchestrationService.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java), [FastApiInferenceClient.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiInferenceClient.java), and FastAPI/ML modules (`schemas.py`, `quality_audit.py`, `bundle.py`, `inference_engine.py`):

| Capability | Spring Boot Public Endpoint | Request / Behavior | Response DTO / Semantics | Authorization |
|---|---|---|---|---|
| **Run synchronous signal quality audit** | `POST /api/v1/sessions/{sessionId}/quality-check` | `QualityCheckRequest` (`qcRuleProfile?`, defaults to `R6_Composite_Hardened6B`); `150,000 ms` browser timeout | `200 OK` `QualityAssessmentResponse` (`qcId`, `validAudioPct`, `validSpo2Pct`, `clippedMaskedPct`, `featureQuantiles`, `qcSchemaVersion`, `provenanceLabel`, `researchDisclaimer`); `501 INFERENCE_SERVICE_M1B_PENDING` when disabled | Owning `researcher_analyst` only |
| **List persisted signal quality history** | `GET /api/v1/sessions/{sessionId}/quality` | Ordered newest-first persisted assessments | `200 OK` `QualityAssessmentResponse[]` (`featureQuantiles` is `{}` for SpO2-only recordings) | `researcher_analyst` (owner), `clinician_reviewer`, `system_admin` |
| **Inspect registered model bundles** | `GET /api/v1/models` | Public model registry metadata | `200 OK` `ModelVersionResponse[]` (`modelTag`, `architecture`, `calibrationKind`, `bundleSha256`, `calibratorSha256`, `activeForResearch`) | Authenticated read roles |
| **Enqueue asynchronous AI inference run** | `POST /api/v1/sessions/{sessionId}/runs` | `CreateRunRequest` (`modelTag?`, `operatingRegime?`, `calibrationMode?`, `qcRuleProfile?`, `applyQualitySafetyRules?`); requires explicit UI confirmation & prior QC | `202 Accepted` `PredictionRunResponse` (`QUEUED`); `409 RUN_ALREADY_IN_PROGRESS` or `QUALITY_ASSESSMENT_REQUIRED`; `501 INFERENCE_SERVICE_M1B_PENDING` | Owning `researcher_analyst` only |
| **List / poll session prediction runs** | `GET /api/v1/sessions/{sessionId}/runs` | Bounded `2,500 ms` polling only while any run is in active non-terminal `JobStatus` | `200 OK` `PredictionRunResponse[]` with calibration lineage, gates, masked reasons, rates, `errorCode` | `researcher_analyst` (owner), `clinician_reviewer`, `system_admin` |
| **Fetch single prediction run detail** | `GET /api/v1/sessions/{sessionId}/runs/{runId}` | Session-scoped UUID validation (`ApiClient.getPredictionRun`) | `200 OK` `PredictionRunResponse` | `researcher_analyst` (owner), `clinician_reviewer`, `system_admin` |
| **Fetch detected event intervals** | `GET /api/v1/sessions/{sessionId}/runs/{runId}/events` | Queried strictly when `jobStatus` is `COMPLETED` or `ABSTAINED_FULL` | `200 OK` `PredictedEventResponse[]` (`onsetRelS`, `offsetRelS`, `durationS`, `peakProb`, `meanProb`, `usedAudioBranch`) | `researcher_analyst` (owner), `clinician_reviewer`, `system_admin` |
| **Synchronized `/timeline` inspection** | *(Deferred to M1-D5)* | Never invoked in M1-D4 | `/event-analysis` remains planned (`targetMilestone: 'M1-D5'`) | — |

---

## 2. Implemented M1-D4 Frontend Modules & Scientific Safeguards

### API Client, Types & Query Caching
- **[types/api/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/types/api/index.ts):** Added `QcRuleProfile`, `FeatureQuantileSummaryDto`, `QualityCheckRequest`, `CreateRunRequest`, `HysteresisConfigDto`, `PredictedEventResponse`, `ACTIVE_NON_TERMINAL_JOB_STATUSES`, and `TERMINAL_JOB_STATUSES` matching `ApiDtos.java` and `DomainEnums.java`.
- **[client.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts) & [index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/index.ts):** Added `DEFAULT_QUALITY_CHECK_TIMEOUT_MS = 150_000`, `DEFAULT_INFERENCE_OP_TIMEOUT_MS = 30_000`, `validateRunUuid`, `listQualityAssessments`, `runQualityCheck`, `listPredictionRuns`, `enqueuePredictionRun`, `getPredictionRun`, and `getPredictionRunEvents` targeting strictly relative `/api/v1/sessions/...` routes.
- **[queryKeys.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/query/queryKeys.ts):** Added `quality` and `runs` cache key namespaces cleared cleanly on Sign Out, expiry, or `401`.

### Domain Helpers & Scientific Honesty
- **[qualityDomain.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/quality/qualityDomain.ts):**
  - Defines `QC_RULE_PROFILES` (`R6_Composite_Hardened6B`, `R7_Composite_Plus_FloorJump120s`, `R0_Phase6A_Rail01`) and `evaluateQualityEligibility`.
  - Parses all 24 `phase6b_qc_24_v1` `qc6b_*` quantile summaries with units/descriptions while safely returning `[]` for SpO2-only `{}` maps and ignoring non-finite values.
  - Detects server-side feature-flag/credential blocks (`501 INFERENCE_SERVICE_M1B_PENDING`, `503 INFERENCE_TOKEN_UNCONFIGURED`).
- **[inferenceDomain.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/inference/inferenceDomain.ts):**
  - Defines `OPERATING_REGIMES` (`MAXF1`, `FA_LE_10`, `FA_LE_5`, `FA_LE_5_CONSERVATIVE` labeled as 4-fold inner-CV estimates), `CALIBRATION_MODES` (`CALIBRATED_TRAIN_ONLY`, `UNCALIBRATED_RAW`), `evaluateInferenceEligibility` (all 5 prerequisites), `canFetchRunEvents`, `parseHardQualityMaskedReasons`, `parseHysteresisConfig`, and `describeRunFailureCode` (separating infrastructure vs. resource/execution failures).

### Hooks, Pages & UI Components
- **Hooks (`frontend/src/hooks/`):**
  - [useQualityAssessmentsQuery.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useQualityAssessmentsQuery.ts) & [useRunQualityCheckMutation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useRunQualityCheckMutation.ts) (abortable `AbortController` flight handle + `cancelQualityCheck`, auto-aborts on unmount or `!authenticated`).
  - [useRunsQuery.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useRunsQuery.ts) (`2,500 ms` bounded polling active only when non-terminal runs exist and halted immediately on `q.state.status === 'error' || q.state.error !== null`; invalidates `sessions.all` and transitioned `runs.detail` on active -> terminal transitions without redundant `runs.list` refetches).
  - [useRunEventsQuery.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useRunEventsQuery.ts) (strictly enabled only for `COMPLETED | ABSTAINED_FULL`).
  - [useEnqueueRunMutation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useEnqueueRunMutation.ts) (`retry: false`, abortable on unmount/`!authenticated`, invalidates session runs on `202` and `409 RUN_ALREADY_IN_PROGRESS`).
  - [useSessionSelection.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useSessionSelection.ts) (shared session sorting, `?sessionId=` / `?runId=` UUID validation, and URL sync).
- **Quality & Inference UI (`frontend/src/components/{quality,inference,recordings}/`, `frontend/src/pages/{quality,inference,recordings}/`):**
  - [SessionSelectorCard.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/SessionSelectorCard.tsx): Shared selector supporting unknown direct URL UUID fallback `<option>`.
  - [SignalQualityPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/quality/SignalQualityPage.tsx), [QualityEligibilityCard.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/quality/QualityEligibilityCard.tsx), [QualityAssessmentInspector.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/quality/QualityAssessmentInspector.tsx): Never synthesize `PASS`/`FAIL` grades or `stream_quality_flag`; clarify `validAudioPct` covers temporal alignment/finiteness; show neutral cancellation notice on user abort; keep historical QC readable on `501`.
  - [InferenceRunsPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/inference/InferenceRunsPage.tsx), [InferenceLaunchPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/inference/InferenceLaunchPanel.tsx), [InitiateInferenceDialog.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/inference/InitiateInferenceDialog.tsx), [PredictionRunDetailPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/inference/PredictionRunDetailPanel.tsx): Require explicit confirmation dialog + async lock (`enqueueLock`), gate launch form on `modelsQuery.isSuccess`, clearly separate `audioActivePct` / `usedAudioBranch` / `maxGateAudioObserved` / `ABSTAINED_FULL` ("not a negative/normal finding") / non-AHI disclaimer (`eventRatePerValidHour`), explain `APSAA_V2` OOF fold `calibratorSha256` vs 4-fold ensemble digest, warn on `UNCALIBRATED_RAW`, reflect bypassed safety rules, and surface paused-polling status on poll error.
  - [navigation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts), [routes.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx), and [RecordingDetailPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx): Promoted `/signal-quality` and `/inference-runs` (`researcher_analyst`, `clinician_reviewer`, `system_admin`), kept `/event-analysis` planned for `M1-D5`, and added finalized session cross-links.

---

## 3. Multi-Agent Review & Verification Summary

1. **Principal AI Architect & Research Scientist Reviews:** Completed prior to final integration/test verification; enforced `150 s` QC timeout, error-stopped bounded `2.5 s` polling, `/events` terminal gating, duplicate-submit locking, SQE coverage semantics, `APSAA_V2` OOF `calibratorSha256` explanation, `ABSTAINED_FULL` non-negative disclosure, and non-AHI caveats.
2. **Independent Code Review (`independent-code-reviewer`):** Reported `0` Critical, `0` High, `3` Medium, `5` Low findings. All `3` Medium and all `5` Low findings were resolved (async `.finally()` locks `qcLock`/`enqueueLock` moved to pages; `modelsQuery` state gated in `InferenceSessionWorkspace`; `isPollingPaused` banner wired to `PredictionRunDetailPanel`; `?runId=` URL single-source-of-truth + fallback `<option>` in `SessionSelectorCard`; neutral abort notice in `QualityEligibilityCard`; `calibratorSha256`/`applyQualitySafetyRules` captions & `canInitiateInference` modal guard; removed unused `useRunDetailQuery` & redundant `runs.bySession` refetch; extracted shared `useSessionSelection` + `SessionSelectorCard`).
3. **Security Audit (`security-auditor`):** Reported `0` Critical, `0` High, `0` Medium, `3` Low findings. Applied abort-on-unmount/`!authenticated` `AbortController` handling in `useEnqueueRunMutation`, UUID validation in `handleSyncRunId`, and consistent `encodeURIComponent` across all `/recordings/...` links; confirmed zero `localStorage`, zero internal host/port/token exposure in bundle or source, zero `npm audit` vulnerabilities, and intact RBAC.
4. **Final Read-Only QA Verification (`qa-verification-engineer`, post-final-edit):**

| Check | Command (`frontend/`) | Exit Code | Duration / Counts |
|---|---|---|---|
| TypeScript | `npm run typecheck` (`tsc -b --noEmit`) | `0` | `3.005 s`, `0` errors |
| ESLint | `npm run lint` (`eslint .`) | `0` | `7.454 s`, `0` errors / `0` warnings |
| Unit & Workflow Tests (Mocked HTTP / `jsdom`) | `npm test` (`vitest run`) | `0` | `28.13 s` Vitest; **11/11 test files passed**, **56/56 tests passed** (`0` failed, `0` skipped) |
| Production Bundle Build | `npm run build` (`tsc -b && vite build`) | `0` | `3.842 s` wall (`597 ms` Vite); `dist/index.html` (`0.44 kB`), `index-D5sA6Hd5.css` (`32.46 kB`), `index-DCq-lHZS.js` (`708.13 kB`) |
| Production JS Leak Scan | Scanned `index-DCq-lHZS.js` | Clean | `0` matches for `8090`, `8091`, `5432`, `5434`, `X-Internal`, `SOMNISENSE_INTERNAL`, `localStorage`, `/dev-auth/token`; `2` static metadata/UI notice mentions of `/timeline` only |
| Non-M1-D4 Isolation | Checked `backend/`, `simulator/`, `simulator_service/`, `inference_service/`, `src/`, `tests/`, `pyproject.toml`, `uv.lock`, `.gitignore` | Clean | `0` files modified during M1-D4 (`2026-12-07`) |

---

## 4. Residual Scope & Next Steps

- **Live Runtime Integration Test (External to Mocked Frontend QA):** Start PostgreSQL, Spring Boot (`:8080`), FastAPI (`:8090`), and the Vite dev/preview server (`SOMNISENSE_INFERENCE_ENABLED=true`) to verify real cookie/OIDC or dev-token exchange, multi-minute `POST /quality-check`, asynchronous `POST /runs` polling to `COMPLETED`/`ABSTAINED_FULL`, and UI rendering in Chromium.
- **Next Frontend Milestone (`M1-D5`):** Event Analysis & Synchronized Timeline Visualization (`GET /api/v1/sessions/{sessionId}/runs/{runId}/timeline` at `/event-analysis`).
