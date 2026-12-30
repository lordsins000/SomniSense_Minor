# SOMNISENSE ADVANCED — M1-D5 Event Analysis and Synchronized Timeline Visualization Final Report

- **Final Milestone Verdict:** **`PASS WITH CONDITIONS`**
- **Milestone Scope:** Researcher-facing **Event Analysis & Synchronized Timeline Visualization** (`/event-analysis`), code-split via lazy loading inside `frontend/`, extending the completed M1-D0 through M1-D4 React 19 + TypeScript + Tailwind CSS 4 + TanStack Query v5 application without touching `backend/`, `simulator/`, `simulator_service/`, `inference_service/`, `src/`, `tests/`, `pyproject.toml`, `uv.lock`, root `.gitignore`, or frozen model artifacts.
- **Conditions:**
  1. **Mocked HTTP / `jsdom` Testing Boundary Only:** All `72` automated Vitest tests execute against mocked `globalThis.fetch` and mocked `authAdapterOverride` inside `jsdom`. No live Spring Boot (`:8080`/`8081`), FastAPI inference service (`:8090`/`8091`), PostgreSQL (`:5432`/`5434`), or interactive Chromium/Playwright browser was running during this milestone, so live end-to-end network integration and live browser screenshots remain outside this verification pass.
  2. **Pre-Existing Baseline & Production Bundle Advisory:** Pre-existing uncommitted files outside `frontend/` remain untouched from earlier milestones. Vite emits an informational `> 500 kB` chunk warning on the shared core bundle ([index-CfqDdVgo.js](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/dist/assets/index-CfqDdVgo.js), `712.65 kB` raw / `208.39 kB` gzip), while M1-D5 timeline visualization itself loads lazily in [EventAnalysisPage-D58iq-j3.js](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/dist/assets/EventAnalysisPage-D58iq-j3.js) (`56.99 kB` raw / `15.84 kB` gzip).

---

## 1. Verified Event & Timeline Endpoint Mapping

Verified directly against [SessionController.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/SessionController.java), [ApiDtos.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/ApiDtos.java), [InferenceOrchestrationService.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java), [FastApiInferenceClient.java](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiInferenceClient.java), and [inference_engine.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/inference_engine.py):

| Capability | HTTP Method | Verified Endpoint | Request / Query Contract | Response Contract | Authorization | Availability |
|---|---|---|---|---|---|---|
| **Predicted event intervals** | `GET` | `/api/v1/sessions/{sessionId}/runs/{runId}/events` | Path UUIDs `sessionId`, `runId` | `PredictedEventResponse[]` (`intervalId`, `runId`, `onsetRelS`, `offsetRelS`, `durationS`, `peakProb`, `meanProb`, `usedAudioBranch`) | `@sessionAccessGuard.canReadSession` (`researcher_analyst` owner, `clinician_reviewer`, `system_admin`) | Available from PostgreSQL (remains readable even when `SOMNISENSE_INFERENCE_ENABLED=false`) |
| **Synchronized 1 Hz timeline slice** | `GET` | `/api/v1/sessions/{sessionId}/runs/{runId}/timeline` | `?startS` (`>= 0`, finite), `?endS` (`> startS`, optional), `?downsampleFactor` (integer `[1, 60]`) | `TimelineSliceApiResponse` (`nPoints`, `startS`, `endS`, `downsampleFactor`, `tRelS`, `spo21hz`, `prob1hz`, `abstainMask`, `gatePhys`, `gateAudio`, `physMaskEffective`, `audioMaskEffective`, SHA-256 & provenance metadata) | `@sessionAccessGuard.canReadSession` | Available only for terminal (`COMPLETED \| ABSTAINED_FULL`) runs when `.npz` SHA-256 passes and `SOMNISENSE_INFERENCE_ENABLED=true`; returns `501 INFERENCE_SERVICE_M1B_PENDING` when disabled, `409 RUN_NOT_TERMINAL` if active/failed, `500 STORAGE_CHECKSUM_MISMATCH` on artifact mismatch |
| **Run & quality metadata** | `GET` | `/api/v1/sessions/{sessionId}/runs` & `/quality` | Path UUID `sessionId` | `PredictionRunResponse[]`, `QualityAssessmentResponse[]` | `@sessionAccessGuard.canReadSession` | Available |
| **Session & stream metadata** | `GET` | `/api/v1/sessions/{sessionId}` | Path UUID `sessionId` | `SessionResponse` (`cohortOrigin`, `syncContract`, `syncSlope`, `syncInterceptS`, `durationSeconds`, verified `streams`) | `@sessionAccessGuard.canReadSession` | Available |
| **Raw audio waveform / envelope** | — | *(None on `/timeline`)* | — | Only `audioMaskEffective` & bounded `gateAudio` (`0–2` logit) are exposed | — | Not exposed on `/timeline` |
| **Heart-rate (`HR_1HZ_CSV`)** | — | *(None exposed)* | — | Absent from `/timeline`, `/events`, and M1-B2 inference runtime | — | Unavailable |
| **Reference annotations (`ANNOTATIONS_JSON`)** | — | *(None exposed)* | — | Uploaded for archival integrity only; no GET endpoint exposes parsed intervals | — | Unavailable |

---

## 2. Actual Supported Modalities, Temporal & Synchronization Semantics

### Fail-Closed Synchronization Gate (`evaluateTimelineSynchronization`)
Because `PredictionRunResponse` and `TimelineSliceApiResponse` omit `cohortOrigin`, [EventAnalysisPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/event-analysis/EventAnalysisPage.tsx) requires both loaded `SessionResponse` and `PredictionRunResponse` before authorizing a `/timeline` request:
- Cross-modal synchronization is verified **only** when:
  - `session.cohortOrigin !== 'SCIENCEDB_19070'` **AND**
  - `session.syncContract === 'CONTRACT_A_RETROSPECTIVE'` **AND**
  - `run.syncContractUsed === 'CONTRACT_A_RETROSPECTIVE'`.
- **`ScienceDB 19070 V5` (`SCIENCEDB_19070`) Restriction:** Even if `CONTRACT_A_RETROSPECTIVE` appears in metadata, `SCIENCEDB_19070` has `0/50` nights with verified sub-second audio-to-PSG synchronization (`LABEL_INDEPENDENT_ONLY`, plus prior SOMNISENSE Basic exposure on 1 Hz SpO2/HR and `CC BY-NC-ND 4.0` constraints). `useRunTimelineQuery` remains strictly `enabled: false` (`timelineCalls === 0`), preventing cross-modal SpO2 + audio alignment and switching to **Event-Only Temporal Timeline** with explicit limitation disclosures.
- **All 6 Cohort Caveats Preserved:** `getCohortCaveat` surfaces verified cohort disclosures for `SCIENCEDB_19070`, `APSAA_V2` (obstructive/hypopnea-only target with CSA/MSA masked; OOF fold vs 4-fold mean; affine `syncSlope`/`syncInterceptS` dependency), `MESA` (`32 Hz` vibration snore; no broadband audio), `UCDDB` (`N=25`; `8 Hz` telemetry; ~`41.4%` CSA/MSA), `OSASUD` (`N=30` acute stroke-unit inpatient cohort; no broadband audio/EEG), and `SYNTHETIC_SIM` (`SYNTHETIC FIXTURE - NON-CLINICAL TEST DATA`).

### Decimation vs. Exact Event Intervals & Half-Open Window Bounds
- FastAPI `slice_inference_npz` applies `[::downsample_factor]` integer stride decimation (`[1, 60]`) over half-open intervals `(t_rel >= start_s) & (t_rel < end_s)`.
- [timelineDomain.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/timeline/timelineDomain.ts) quantizes request ranges to integer seconds (preserving span on stride shifts and guarding finite `startS`/`endS`), requests `downsampleFactor = 1` whenever span `&le; 600 s` (including `"Jump to Event"` `120 s` centered slices), and scales overview windows cleanly up to 48 hours (`172,800 s` -> `downsampleFactor = 60`).
- **Decimation Disclosure:** `PredictedEventResponse[]` intervals ALWAYS render at exact backend `onsetRelS`/`offsetRelS` (clamped to `>= 3 px` minimum clickable SVG bar width in wide views), while decimated views (`downsampleFactor > 1`) warn explicitly that short abstentions or SpO2 dropouts may sit between stride samples (particularly when `run.abstainPct > 0`).

---

## 3. Event & Signal Visualization, Missing Data, Abstention & Provenance

- **Event Visualization (`EventTimelineViewer`, `EventDetailPanel`, `EventIntervalsTable`):**
  - Displays Event Candidates color-coded by `usedAudioBranch` (`&ge; 1 s` audio-branch overlap, not full-interval audio presence), explains `merge_gap_s = 5 s` bridging and `min_dur_s = 10 s`, renders exact recording-relative onset/offset/duration, model-estimated probability vs uncalibrated raw score (`CALIBRATED_TRAIN_ONLY` vs `UNCALIBRATED_RAW`), `bundleSha256`, `calibratorSha256`, `qualityAssessmentId`, and gated manual Simulator cross-link (`evaluateSimulatorEligibility` — hidden for `clinician_reviewer`/`system_admin` non-owners; never auto-starts playback).
- **Signal Visualization & Logit Gate Scale:**
  - **Model Probability / Raw Score (`0–1`):** Plotted with `t_enter` / `t_exit` hysteresis dashed lines (`UNCALIBRATED_RAW` warns inner-CV FA/hr thresholds do not transfer) and amber abstention shading.
  - **Physiological SpO2 (`%`):** Auto-scaled `[min-2, 100]%` contiguous segments with muted missingness shading; `normalizeTimelineSlice` and `buildPolylinePath` break pen-up cleanly on `null`, non-finite numbers, `abstainMask`, and timestamp gaps (`> 1.5 * downsampleFactor`), using round `h0.01` stroke caps for isolated 1-point valid segments — **zero interpolation**.
  - **Audio Branch Activity & Gate Weight (`0–2` logit scale):** Renders `audioMaskEffective` intervals + `gateAudio` and `gatePhys` on `[0, Math.max(2, observedMaxGate)]`, explicitly labeled **"Model Audio-Branch Activity & Bounded Gate Weights (Logit Scale · Not Raw Audio Waveform)"**.
  - **Unavailable Tracks Disclosed:** Explicit status cards report **Heart Rate (`HR_1HZ_CSV`)** and **Reference Annotations (`ANNOTATIONS_JSON`)** as unavailable from `/timeline`, noting whether an asset exists on the session without deriving HR from SpO2 or fabricating annotations.
- **Abstention & Error Isolation:**
  - `ABSTAINED_FULL` displays `'N/A — Full Abstention'` (overriding FastAPI's `0.0` numeric placeholder), preserves the `"Abstention is NOT a negative or clinically normal finding"` warning, and permits inspecting the `100%` `abstainMask`.
  - `COMPLETED` runs with `0` events disclose that zero predicted intervals do not establish a clinically normal recording.
  - `QUEUED`..`POSTPROCESSING` and `FAILED` runs never query `/events` or `/timeline`; `FAILED` runs display `describeRunFailureCode(run.errorCode)` diagnostics alongside an unavailable timeline empty state.
  - `/timeline` `501 INFERENCE_SERVICE_M1B_PENDING` and `500 STORAGE_CHECKSUM_MISMATCH` errors lock timeline window mutations while leaving `/events` and `EventDetailPanel` interactive.

---

## 4. Files Created and Modified

All changes were strictly scoped to `frontend/` and `docs/milestones/frontend/`:

### Newly Created (`frontend/src/` & `docs/milestones/frontend/`)
1. [useRunTimelineQuery.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useRunTimelineQuery.ts)
2. [timelineDomain.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/timeline/timelineDomain.ts)
3. [lib/timeline/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/timeline/index.ts)
4. [EventTimelineViewer.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/event-analysis/EventTimelineViewer.tsx)
5. [EventDetailPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/event-analysis/EventDetailPanel.tsx)
6. [EventIntervalsTable.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/event-analysis/EventIntervalsTable.tsx)
7. [components/event-analysis/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/event-analysis/index.ts)
8. [EventAnalysisPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/event-analysis/EventAnalysisPage.tsx)
9. [LazyEventAnalysisPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/event-analysis/LazyEventAnalysisPage.tsx)
10. [eventTimelineUtilsAndApi.test.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/eventTimelineUtilsAndApi.test.ts)
11. [eventAnalysisWorkflow.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/eventAnalysisWorkflow.test.tsx)
12. [M1_D5_EVENT_ANALYSIS_TIMELINE_FINAL_REPORT.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_D5_EVENT_ANALYSIS_TIMELINE_FINAL_REPORT.md)

### Modified (`frontend/src/`)
1. [types/api/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/types/api/index.ts) (`TimelineSliceParams`, `TimelineSliceResponse`)
2. [client.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts) (`DEFAULT_TIMELINE_TIMEOUT_MS`, `getPredictionRunTimeline`)
3. [lib/api/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/index.ts)
4. [queryKeys.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/query/queryKeys.ts) (`runs.timeline`)
5. [hooks/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/index.ts) (`useRunTimelineQuery`)
6. [navigation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts) (`event-analysis` -> `active`, `M1-D5`)
7. [routes.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx) (`/event-analysis` -> `LazyEventAnalysisPage` under `<ProtectedRoute><RequireRole>`)
8. [PredictionRunDetailPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/inference/PredictionRunDetailPanel.tsx) (`Open Event Analysis Timeline` cross-link)
9. [RecordingDetailPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx) (`Event Analysis` cross-link on finalized sessions)
10. [appShellAndRouting.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/appShellAndRouting.test.tsx) (updated planned route check to `Research`)
11. [accessibilityAndBoundaries.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/accessibilityAndBoundaries.test.tsx) (updated drawer navigation click to `Research`)

---

## 5. Performance, Bundle Splitting & Accessibility

- **Bundle Splitting:** `EventAnalysisPage-D58iq-j3.js` (`56.99 kB` raw / `15.84 kB` gzip) loads strictly on demand via `React.lazy` + `<Suspense>` inside `<ProtectedRoute><RequireRole>`; [index.html](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/dist/index.html) emits zero eager `modulepreload` links; main entry chunk grew by only ~`+4.65 kB` raw (~`+1.39 kB` gzip) over M1-D4.
- **Bounded Rendering:** `EventTimelineViewer` uses single-`<path>` pen-up curves, min-max column bucketing (`MAX_SVG_BUCKETS = 360`) for traces `&gt; 720` points (verified preserving extrema and trailing points up to 48h `downsampleFactor = 60`), plot-pixel mask interval coalescing, and caps SVG event bars at `MAX_SVG_EVENTS = 250` while `EventIntervalsTable` paginates at `EVENTS_TABLE_PAGE_SIZE = 50` rows per page.
- **Accessibility:** Keyboard-focusable timeline region (`role="region"`, `tabIndex={0}`, `ArrowLeft`/`ArrowRight`/`+`/`-`/`0`/`Home`), `role="group"` SVG container with focus-visible `2.5 px` accent stroke on each interactive `<g role="button">` event bar, explicit toolbar controls, horizontal scrubber, and ARIA status/alert regions.

---

## 6. Multi-Agent Review & Final QA Results

1. **Principal AI Architect (`principal-ai-architect`):** Approved with 7 architectural refinements (`R1–R7` — dual `SessionResponse` + `PredictionRunResponse` sync gate, `0–2` gate scaling, 48h SVG bucketing/mask coalescing, scoped `placeholderData`, `STORAGE_CHECKSUM_MISMATCH` handling, owner-gated simulator links, and non-leaking `LazyEventAnalysisPage`), all implemented.
2. **Research Scientist (`research-scientist`):** Verified temporal/scientific semantics (`0/50` ScienceDB alignment restriction, all 6 cohort caveats, `[startS, endS)` half-open semantics, `ABSTAINED_FULL` `0.0` override, `UNCALIBRATED_RAW` hysteresis caveats, `0–2` logit gate interpretation, `usedAudioBranch` `>= 1 s` & `merge_gap_s = 5 s` bridging).
3. **Independent Code Reviewer (`independent-code-reviewer`):** `0` Critical, `0` High, `3` Medium, `5` Low findings — **all 8 resolved** (`role="group"` SVG ARIA & focus stroke, `FAILED` alert banner & unavailable timeline empty state, locked toolbar/jump controls on 501/500 errors, trailing bucket IEEE-754 fix, isolated-sample `h0.01` paths, span-preserving stride quantization, run-anchored table pagination, and `hooks/index.ts` export + `/inference-runs` link test).
4. **Security Auditor (`security-auditor`):** **`PASS`** — `0` Critical, `0` High, `0` Medium, `1` Low (`startS`/`endS` finiteness guard added in `timelineDomain.ts`); verified zero `localStorage`, zero internal ports/tokens in source or bundle, and strict RBAC + sync isolation.
5. **Final Read-Only QA Verification (`qa-verification-engineer`, post-final-edit):** **`PASS WITH CONDITIONS`**:

| Check (`frontend/`) | Command | Exit Code | Duration / Outcome |
|---|---|---|---|
| TypeScript | `npm run typecheck` (`tsc -b --noEmit`) | `0` | `3.234 s` — `0` diagnostics |
| ESLint | `npm run lint` (`eslint .`) | `0` | `8.125 s` — `0` errors, `0` warnings |
| Unit & Mocked Workflow Tests | `npm test` (`vitest run`) | `0` | `28.51 s` Vitest — **13/13 test files passed**, **72/72 tests passed** (`0` failed, `0` skipped) |
| Production Bundle Build | `npm run build` (`tsc -b && vite build`) | `0` | `616 ms` Vite (`4.209 s` total) — `EventAnalysisPage-D58iq-j3.js` (`56.99 kB` / `15.84 kB` gzip) & `index-CfqDdVgo.js` (`712.65 kB` / `208.39 kB` gzip) |
| Production Bundle Leak Scan | Inspected `index.html` & `frontend/dist/assets/*.js` | Clean | `0` matches for `8090`, `8091`, `8080`, `8081`, `5432`, `5434`, `X-Internal`, `SOMNISENSE_INTERNAL`, `localStorage`, `/dev-auth/token`, or eager `modulepreload` |

---

## 7. Browser Evidence, Deferred Items, Protected Files & Git State

- **Browser Verification Evidence:** No live Chromium/Playwright screenshots were captured because no live backend stack or browser engine was active during M1-D5 QA; interactive DOM/SVG behavior, routing, RBAC, and error states were verified under Vitest + React Testing Library (`jsdom`) with mocked `globalThis.fetch`.
- **Remaining Planned Shell Routes & Live Integration:** Only the governance routes (`Research` `/research` and `Settings` `/settings`) remain `'planned'` in `navigation.ts`. Live full-stack end-to-end verification (PostgreSQL + Spring Boot `:8080` + FastAPI `:8090` + Vite UI with `SOMNISENSE_INFERENCE_ENABLED=true`) remains the next operational validation step across M1-D0–D5.
- **Protected Files & Git Integrity:** Confirmed via timestamps and `git status`: zero files modified outside `frontend/` and `docs/milestones/frontend/` on `2026-12-07` (`backend/`, `simulator/`, `simulator_service/`, `inference_service/`, `src/`, `tests/`, `pyproject.toml`, `uv.lock`, and `.gitignore` remain untouched). Repository remains on branch `main` at commit `cbee2b0` with **zero commits created and zero pushes performed**.
