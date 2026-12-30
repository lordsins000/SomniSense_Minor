# SOMNISENSE ADVANCED — M1-D2 Recording Management UI Final Report

- **Final Milestone Verdict:** **`PASS WITH CONDITIONS`**
- **Milestone Scope:** Domain UI for Recording Management (`/recordings` and `/recordings/:sessionId`), extending the M1-D0/M1-D1 React 19 + TypeScript + Tailwind CSS 4 + TanStack Query v5 foundation inside `frontend/` without modifying backend code, research modules, or frozen artifacts.
- **Conditions:**
  1. **Mocked HTTP Test Scope:** Vitest (`jsdom`) exercises mocked `globalThis.fetch` and mocked `XMLHttpRequest`. End-to-end browser verification against live Spring Boot (`127.0.0.1:8081`), PostgreSQL (`:5434`), and the internal simulator (`:8091`) was not executed in this verification run.
  2. **Pre-Existing Repository Baseline:** Uncommitted pre-existing files from prior milestones (`.gitignore`, `pyproject.toml`, `uv.lock`, three `docs/` files, plus untracked backend/simulator/inference/research directories) exist in the working tree untouched by M1-D2.
  3. **Production Chunk Advisory:** Vite emits an informational single-chunk advisory on `frontend/dist/assets/index-BHkMNiu5.js` (`573.05 kB` raw / `175.66 kB` gzip).

---

## 1. Inspected Backend Endpoint & DTO Contract Mapping

Verified directly against `SessionController.java`, `SessionService.java`, `StreamIngestService.java`, `RecordingFinalizationService.java`, `StreamValidator.java`, `SessionAccessGuard.java`, `StreamUploadAuthorizationFilter.java`, `RecordingSessionEntity.java`, `StreamAssetEntity.java`, `ApiDtos.java`, `DomainEnums.java`, and `application.yml`:

| Frontend capability | Actual backend endpoint | Request DTO / Payload | Response DTO | Authorization |
|---|---|---|---|---|
| **List visible sessions** | `GET /api/v1/sessions` (no query params; ordered by `ingestedAt DESC`) | None | `SessionResponse[]` (`streams` intentionally empty `[]` on list) | `hasAnyRole('researcher_analyst', 'clinician_reviewer', 'system_admin')` (`403` for `ml_operator`) |
| **Create session** | `POST /api/v1/sessions` | `CreateSessionRequest` (`patientPseudonym` `^ADV_[A-Z]+_[0-9]{4,}$`, `SYNTHETIC_SIM` ↔ `ADV_SIM_` coupling, `cohortOrigin`, `syncContract`, `syncSlope` `[0.1, 10.0]`, `syncInterceptS` `[-172800, 172800]`, `durationSeconds` `[0, 172800]`) | `201 Created` `SessionResponse` | `hasRole('researcher_analyst')` |
| **Inspect session detail & verified streams** | `GET /api/v1/sessions/{sessionId}` | `UUID sessionId` path param | `SessionResponse` with populated `streams: StreamAssetResponse[]` (`checksumVerified` checked server-side on every read) | `@sessionAccessGuard.canReadSession` (`system_admin`, owning `researcher_analyst`, or assigned `clinician_reviewer`) |
| **Upload / register stream asset** | `PUT /api/v1/sessions/{sessionId}/streams/{streamKind}` (`multipart/form-data`, part `"file"`) | `FormData` (`file`: PCM16 WAV max `2 GiB`, or UTF-8 CSV / JSON max `512 MiB`) | `201 Created` (new) or `200 OK` (`idempotentReplay: true` if identical SHA-256) `StreamAssetResponse` | `@sessionAccessGuard.canModifySession` (owning `researcher_analyst` only; enforced pre-multipart by `StreamUploadAuthorizationFilter`) |
| **Finalize recording session** | `POST /api/v1/sessions/{sessionId}/finalize` | Empty body (`UUID sessionId`) | `200 OK` (`idempotentReplay` on repeat) `SessionFinalizeResponse` | `@sessionAccessGuard.canModifySession` (owning `researcher_analyst` only) |

### Documented Backend Gaps (No Fake Endpoints Implemented)
- **No server-side list filtering/search/pagination:** `GET /api/v1/sessions` takes zero query params; search and filters operate strictly client-side on the returned visible session list and disclose this explicitly.
- **No reviewer assignment listing (`GET /assignments`):** Only `PUT` and `DELETE /api/v1/sessions/{sessionId}/assignments` exist, so M1-D2 omits an assignment list rather than fabricating one.
- **No session or stream delete/edit endpoints:** Registered streams are immutable per SHA-256 checksum (`409 STREAM_CONFLICT_CHECKSUM_MISMATCH`) and permanently locked when `finalizedAt !== null`.
- **Finalization scope:** `RecordingFinalizationService` verifies SHA-256 checksums, WAV/CSV bounds, and timeline overlap and records `finalizedAt` without modifying `lifecycleStatus` or running Signal Quality / AI Inference.

---

## 2. Implemented Functionality

- **Recording Sessions Overview ([RecordingsPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingsPage.tsx)):**
  - Lists visible sessions under `<ProtectedRoute>` + `<RequireRole allowedRoles={['researcher_analyst', 'clinician_reviewer', 'system_admin']}>`.
  - Provides honest client-side search (pseudonym, session UUID, owner subject), cohort filter, and finalization status filter (`session.finalizedAt !== null`).
  - Displays prominent `SYNTHETIC FIXTURE — NON-CLINICAL TEST DATA` warnings via [ProvenanceBadge.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/ProvenanceBadge.tsx), lifecycle status, sync contract, duration, owner, timestamps, and loading/error+retry/empty states.
  - Exposes `"New Session"` ([CreateSessionDialog.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/CreateSessionDialog.tsx)) strictly to `researcher_analyst`, with client-side DTO pre-checks (`validateCreateSessionDraft`), immutable contract warning, synchronous double-submit lock, and navigation to `/recordings/{sessionId}` after creation.
- **Recording Detail, Stream Upload & Finalization ([RecordingDetailPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx)):**
  - Validates `:sessionId` UUID syntax before issuing API requests (`INVALID_SESSION_ID`).
  - Renders full session metadata, sync slope/intercept, finalization status (`finalizedAt !== null`), and prominent `CHECKSUM_MISMATCH` danger alerts if any `stream.checksumVerified === false`.
  - Renders all 4 stream slots (`RAW_AUDIO_WAV`, `SPO2_1HZ_CSV`, `HR_1HZ_CSV`, `ANNOTATIONS_JSON`) via [StreamAssetCard.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/StreamAssetCard.tsx) keyed by `${sessionId}:${streamKind}` with `O(1)` `File.slice` pre-flight validation ([filePrechecks.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/recordings/filePrechecks.ts)), real byte-level `XMLHttpRequest` upload progress (`UploadProgressEvent`), two-phase validation messaging (`100% sent — validating format & computing SHA-256 on gateway...`), explicit cancellation, and idempotent-replay display.
  - Gates upload and finalize UI strictly on owning `researcher_analyst && finalizedAt === null && lifecycleStatus !== 'FAILED' && lifecycleStatus !== 'ARCHIVED'`.
  - Provides [FinalizeSessionDialog.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/FinalizeSessionDialog.tsx) explaining irreversible locking, prerequisites, and non-inference scope, with synchronous duplicate-submission protection and in-dialog error surfacing.

---

## 3. Frontend Architecture Decisions

- **Multipart `FormData` over `XMLHttpRequest` ([client.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts)):** Standard browser `fetch` cannot report reliable cross-browser request upload progress. `ApiClient.uploadFormData` uses `XMLHttpRequest` (`PUT`), delegates boundary generation to the browser by stripping any caller `Content-Type` header, enforces relative `/api/v1` paths and UUID validation, clears all event/upload listeners upon single settlement, applies extended `600_000 ms` (`upload`) and `120_000 ms` (`finalize`) timeouts, and shares `normalizeHttpErrorPayload` ([errors.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/errors.ts)) and stale-token `401` guards cleanly with `fetch`.
- **TanStack Query Hygiene ([hooks/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/index.ts)):** `useSessionsQuery` and `useSessionDetailQuery` forward `AbortSignal`; `useCreateSessionMutation`, `useUploadStreamMutation`, and `useFinalizeSessionMutation` enforce `retry: false` and invalidate `queryKeys.sessions.all` (`['somnisense', 'sessions']`); `useUploadStreamMutation` aborts active XHR requests on `cancelUpload()`, unmount, and unauthenticated transitions.
- **Breadcrumb Routing ([navigation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts)):** Promoted `'recordings'` to `availability: 'active'` (`targetMilestone: 'M1-D2'`) and mapped `/recordings/:sessionId` breadcrumbs to `'Session Detail'` / `'Data & Simulation'`. Remaining 6 future workflows stay honestly gated under `PlannedModulePage`.

---

## 4. Exact Changed / Created File List (`frontend/` + This Report Only)

### Created in `frontend/`
- [frontend/src/lib/recordings/validation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/recordings/validation.ts)
- [frontend/src/lib/recordings/filePrechecks.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/recordings/filePrechecks.ts)
- [frontend/src/lib/recordings/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/recordings/index.ts)
- [frontend/src/hooks/useSessionsQuery.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useSessionsQuery.ts)
- [frontend/src/hooks/useSessionDetailQuery.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useSessionDetailQuery.ts)
- [frontend/src/hooks/useCreateSessionMutation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useCreateSessionMutation.ts)
- [frontend/src/hooks/useUploadStreamMutation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useUploadStreamMutation.ts)
- [frontend/src/hooks/useFinalizeSessionMutation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useFinalizeSessionMutation.ts)
- [frontend/src/components/recordings/ProvenanceBadge.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/ProvenanceBadge.tsx)
- [frontend/src/components/recordings/CreateSessionDialog.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/CreateSessionDialog.tsx)
- [frontend/src/components/recordings/StreamAssetCard.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/StreamAssetCard.tsx)
- [frontend/src/components/recordings/FinalizeSessionDialog.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/FinalizeSessionDialog.tsx)
- [frontend/src/components/recordings/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/index.ts)
- [frontend/src/pages/recordings/RecordingsPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingsPage.tsx)
- [frontend/src/pages/recordings/RecordingDetailPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx)
- [frontend/src/pages/recordings/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/index.ts)
- [frontend/src/test/recordingsValidationAndUpload.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/recordingsValidationAndUpload.test.tsx)
- [frontend/src/test/recordingsWorkflow.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/recordingsWorkflow.test.tsx)
- [docs/milestones/frontend/M1_D2_RECORDING_MANAGEMENT_FINAL_REPORT.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_D2_RECORDING_MANAGEMENT_FINAL_REPORT.md) (this deliverable report)

### Modified in `frontend/`
- [frontend/src/types/api/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/types/api/index.ts)
- [frontend/src/lib/api/errors.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/errors.ts)
- [frontend/src/lib/api/client.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts)
- [frontend/src/lib/api/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/index.ts)
- [frontend/src/hooks/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/index.ts)
- [frontend/src/config/navigation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts)
- [frontend/src/app/routes.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx)
- [frontend/src/test/appShellAndRouting.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/appShellAndRouting.test.tsx) (updated `/recordings` expectation cleanly from planned stub to active `<ProtectedRoute>` gate)

---

## 5. Independent Review, Security Audit & Final QA Verdicts

- **Principal AI Architect:** **`APPROVED WITH REQUIRED DESIGN CONSTRAINTS`** (verified `finalizedAt !== null`, `canModifySession` ownership guard, XHR multipart handling, timeout overrides, `O(1)` file slicing, and checksum alerts).
- **Independent Code Reviewer:** **`APPROVED`** (`0` Critical/High/Medium; `4` Low & `3` Info improvements applied and re-verified: session-keyed `StreamAssetCard`, preflight sequence race guard, `FAILED`/`ARCHIVED` ingest lock, synchronous submit/finalize locks, shared `ApiClient` auth helpers, `formatDurationSeconds` rollover fix, fatal UTF-8 JSON precheck).
- **Security Auditor:** **`PASS`** (`0` Critical/High/Medium/Low; `4` Info notes; verified zero `localStorage`/cookie credentials, zero internal ports/tokens in `dist/`, preflight size caps, XHR cleanup, and non-interference).
- **QA & Verification Engineer:** **`PASS WITH CONDITIONS`** (verified all checks post-final-edit in strictly read-only mode).

---

## 6. Exact Test Commands & Results (Observed Post-Final-Edit in `frontend/`)

1. **`npm run typecheck` (`tsc -b --noEmit`):** Exit `0` (`2.61 s`), `0` errors.
2. **`npm run lint` (`eslint .`):** Exit `0` (`6.62 s`), `0` errors, `0` warnings.
3. **`npm test` (`vitest run`):** Exit `0` (`4.92 s`, Vitest `v5.1.2`): **7/7 test files, 30/30 tests passed, 0 failed, 0 skipped**:
   - `src/test/recordingsValidationAndUpload.test.tsx`: `3` passed
   - `src/test/apiClient.test.tsx`: `4` passed
   - `src/test/uiPrimitives.test.tsx`: `4` passed
   - `src/test/appShellAndRouting.test.tsx`: `9` passed
   - `src/test/accessibilityAndBoundaries.test.tsx`: `2` passed
   - `src/test/authAndQueryIntegration.test.tsx`: `5` passed
   - `src/test/recordingsWorkflow.test.tsx`: `3` passed
4. **`npm run build` (`tsc -b && vite build`):** Exit `0` (`656 ms`, `2395` modules):
   - `frontend/dist/index.html`: `442 B` (`0.44 kB | gzip: 0.31 kB`)
   - `frontend/dist/assets/index-CLAmh1-0.css`: `30,998 B` (`30.99 kB | gzip: 6.82 kB`)
   - `frontend/dist/assets/index-BHkMNiu5.js`: `573,055 B` (`573.05 kB | gzip: 175.66 kB`)
5. **Production Asset Scan (`frontend/dist/assets/*` & `frontend/dist/index.html`):** `0` matches for `8081`, `8090`, `8091`, `5434`, `DEV_API_PROXY_TARGET`, `/dev-auth/token`, and `localStorage`.

---

## 7. Verification Scope, Preservation & Git Confirmation

- **Browser / Live E2E Boundary:** Live browser execution against running Spring Boot (`127.0.0.1:8081`) + PostgreSQL (`:5434`) was not executed in M1-D2; all Vitest HTTP/upload workflows exercised mocked `globalThis.fetch` and mocked `XMLHttpRequest`.
- **Protected Work Preserved:** Verified untouched across M1-D2: `SOMNISENSE Basic`, research phases 4A–6B (`src/`), trained model bundles/calibrators, `simulator/` and `simulator_service/`, `inference_service/`, Spring Boot `backend/` source & Flyway migrations (`V1`–`V9`), `pyproject.toml`, `uv.lock`, and root `.gitignore`.
- **Git Discipline Confirmed:** `HEAD` remains `cbee2b0` (`cbee2b024a48af35e1677abfe6045a4325720cdd`); zero Git commits, resets, cleans, remotes, or pushes were executed.
