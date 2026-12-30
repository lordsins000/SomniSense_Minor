# SOMNISENSE ADVANCED — M1-D3 Simulator UI and Playback Controls Final Report

- **Final Milestone Verdict:** **`PASS WITH CONDITIONS`**
- **Milestone Scope:** Virtual Simulator UI and Playback Controls (`/simulator` and `?sessionId=` deep link from Recording Detail), extending the M1-D0/M1-D1/M1-D2 React 19 + TypeScript + Tailwind CSS 4 + TanStack Query v5 frontend inside `frontend/` without modifying `backend/`, `simulator/`, `simulator_service/`, `inference_service/`, `src/`, `pyproject.toml`, `uv.lock`, root `.gitignore`, or frozen bundles.
- **Conditions:**
  1. **Mocked HTTP / jsdom Scope Only:** All automated frontend tests execute against mocked `globalThis.fetch` and mocked `authAdapterOverride` inside `jsdom`. Live runtime end-to-end integration against Spring Boot (`127.0.0.1:8081`), PostgreSQL (`:5434`), and the internal FastAPI simulator (`:8091`) was not executed here and remains deferred to live stack verification.
  2. **Pre-Existing Baseline & Production Chunk Advisory:** Pre-existing uncommitted files outside `frontend/` remain untouched from earlier milestones. Vite emits an informational single-chunk advisory on `frontend/dist/assets/index-D532Exzk.js` (`629.00 kB` raw / `190.03 kB` gzip > `500 kB`).

---

## 1. Inspected Backend & Simulator Contract Mapping

Verified directly against `SimulatorController.java`, `SimulatorOrchestrationService.java`, `FastApiSimulatorClient.java`, `SessionAccessGuard.java`, `ApiDtos.java`, `application.yml`, and Python modules `simulator/somnisense_sim/{states.py,playback.py,config.py,playback_adapter.py,wav_source.py,csv_source.py}` and `simulator_service/somnisense_sim_service/{config.py,registry.py,schemas.py,main.py}`:

| Capability | Spring Boot Public Endpoint | Request DTO / Bounds | Response DTO / Key Semantics | Authorization |
|---|---|---|---|---|
| **Initialize playback slot** | `POST /api/v1/sessions/{sessionId}/simulator/playbacks` | `InitPlaybackRequest` (`speed?` in `[0.125, 16.0]`, default `1.0`) | `201 Created` `PlaybackStateResponse` (`READY`, WAV/CSV metadata, provenance, volatile 1,800 s TTL / 8-per-actor / 32-global notice, research disclaimer) | `@sessionAccessGuard.canModifySession` (owning `researcher_analyst` only) |
| **Inspect playback state** | `GET /api/v1/sessions/{sessionId}/simulator/playbacks/{playbackId}` | Path UUIDs `sessionId`, `playbackId` | `200 OK` `PlaybackStateResponse` | `@sessionAccessGuard.canModifySession` |
| **Control playback lifecycle** | `POST /api/v1/sessions/{sessionId}/simulator/playbacks/{playbackId}/control` | `ControlPlaybackRequest` (`action`: `play \| pause \| resume \| seek \| set_speed \| stop \| finalize`; `targetS` in `[0, durationS]`; `speed` in `[0.125, 16.0]`) | `200 OK` `PlaybackStateResponse` | `@sessionAccessGuard.canModifySession` |
| **Read synchronized signal window** | `POST /api/v1/sessions/{sessionId}/simulator/playbacks/{playbackId}/window` | `PlaybackWindowRequest` (`0 < windowS <= 10.0`, `startS >= 0`, `includeAudio`, `includeSpo2`, `maxFrames <= 480000`, `maxRows <= 10000`) | `200 OK` `PlaybackWindowResponse` (`positionS`, `state`, `audio.pcm16Base64`, `spo2.rows` preserving `spo2: null` & `extraValues`) | `@sessionAccessGuard.canModifySession` |
| **Release volatile slot** | `DELETE /api/v1/sessions/{sessionId}/simulator/playbacks/{playbackId}` | Path UUIDs `sessionId`, `playbackId` | `204 No Content` | `@sessionAccessGuard.canModifySession` |

### Contract Nuances Enforced in UI & Documented Gaps
- **Playable session eligibility:** Requires `hasRole('researcher_analyst') && ownerSubject === auth.subject`, `lifecycleStatus` not `FAILED`/`ARCHIVED`, `finalizedAt !== null` (opposite of ingest lock), `syncContract === 'CONTRACT_A_RETROSPECTIVE'`, `durationSeconds > 0`, at least one `RAW_AUDIO_WAV` or `SPO2_1HZ_CSV` asset, and `checksumVerified === true` on all attached playable sensors (`GET /api/v1/sessions/{sessionId}`).
- **Strict state machine (`states.py`):** `PAUSED` accepts `resume` (never `play`, which yields `409 INVALID_LIFECYCLE_TRANSITION`); reaching `durationS` transitions `PLAYING -> PAUSED` (end-of-recording hold, rejecting `resume`/`play` with `409 PLAYBACK_END_REACHED` until seek earlier or `stop`); `STOPPED` rewinds to `0.0` and disables `stop`; `FINALIZED` terminals every control action (`409 PLAYBACK_FINALIZED`).
- **Unsupported/non-streamed modalities:** Separate `HR_1HZ_CSV` and `ANNOTATIONS_JSON` assets are not loaded or returned by `SimulatorOrchestrationService` / `/window` and cannot satisfy simulator prerequisites alone. Disclosed explicitly in both the eligibility summary and simulator footer.
- **No direct internal service access:** Zero browser calls or references to `:8090`, `:8091`, `:5432`, or internal service tokens exist; all endpoints route strictly over relative `/api/v1/sessions/{sessionId}/simulator/*`.

---

## 2. Implemented M1-D3 Architecture & Features

- **API Client & Query Architecture ([client.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts), [queryKeys.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/query/queryKeys.ts), [types/api/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/types/api/index.ts)):**
  - Typed request/response DTOs matching Spring Boot `ApiDtos.java` with discriminated union `ControlPlaybackRequest`.
  - Five relative `ApiClient` simulator methods with strict UUID validation (`validateSessionUuid`, `validatePlaybackUuid`), `90_000 ms` initialization timeout (accommodating multi-hundred-MiB SHA-256 verification), `35_000 ms` operational timeouts, and synchronous `hasActiveSessionToken()` check.
  - Namespaced `queryKeys.simulator` keys keeping transient signal window frames out of TanStack Query multi-window caches (`16 GB` RAM discipline).
- **Pure Domain, Eligibility & Signal Decoders (`frontend/src/lib/simulator/`):**
  - [eligibility.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/eligibility.ts): Evaluates all 6 backend prerequisites with clear `Met` / `Blocked` guidance and deep-links unfinalized sessions back to `/recordings/{sessionId}`.
  - [validation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/validation.ts): Enforces speed `[0.125, 16.0]`, seek `[0, durationS]`, window `(0, 10.0]`, empty/whitespace rejection, exact `TRANSITION_TABLE`, and `isEndOfRecordingReached`.
  - [pcm16.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/pcm16.ts): Bounded little-endian `DataView.getInt16(..., true)` PCM16 base64 decoder (`<= 1,920,000` raw bytes / `<= 2,048` buckets) emitting mono/stereo min-max SVG envelope paths, peak/RMS % FS metrics, and clipping counts without heavy WebAudio/per-sample DOM bloat.
  - [spo2Series.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/spo2Series.ts): Partitions `spo2` rows into strictly contiguous non-null runs (never bridging `spo2 === null` gaps) and dynamically resolves extra CSV columns from `csv.columnNames`.
- **Single-Flight Controller Hook ([useSimulatorPlayback.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useSimulatorPlayback.ts)):**
  - Never auto-initializes on mount (React 19 `<StrictMode>` safe); initializes only via explicit user action.
  - Runs a sequential non-overlapping recursive `setTimeout` (`500 ms`) loop only while `PLAYING` (`isWindowBusyRef` + `.finally()` chaining), halts automatically on end-of-recording hold or polling errors, and restarts cleanly via `pollRestartNonce` if a non-404 control fails mid-playback.
  - Uses monotonic `commandEpochRef`, `windowSeqRef`, `AbortController`, and serialized TanStack `scope: { id: 'simulator-control' }` so out-of-order responses never corrupt state.
  - Handles `404 PLAYBACK_INSTANCE_NOT_FOUND` / `PLAYBACK_INSTANCE_EXPIRED` without redundant `DELETE`, awaits explicit `Release Slot` `DELETE` before tearing down controls (preserving `DELETE` error recovery), cleans up slots on navigation/unmount, and skips unauthenticated `DELETE` on Sign Out / `401` / expiry via `hasActiveSessionToken()`.
- **UI Modules, Route Promotion & Deep-Linking:**
  - [SimulatorPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/simulator/SimulatorPage.tsx): Protected `/simulator` route (`researcher_analyst` only) supporting `?sessionId=` sync and `SimulatorSessionWorkspace` keyed by `validSelectedId` to eliminate `A -> B -> A` zombie state.
  - [EligibilitySummaryCard.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/EligibilitySummaryCard.tsx), [PlaybackControlsPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/PlaybackControlsPanel.tsx), [FinalizePlaybackSlotDialog.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/FinalizePlaybackSlotDialog.tsx), [AudioEnvelopePreview.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/AudioEnvelopePreview.tsx), and [Spo2WindowPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/Spo2WindowPanel.tsx).
  - Updated [navigation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts) (`simulator` active in M1-D3), [routes.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx), and [RecordingDetailPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx) (`Open in Simulator` link for eligible finalized sessions).

---

## 3. Verification & Multi-Agent Review Summary

### Automated Checks (Post-Final-Edit inside `frontend/`)
| Check Command | Scope | Result |
|---|---|---|
| `npm run typecheck` (`tsc -b --noEmit`) | Strict TypeScript across `frontend/src` | Exit `0` (`0` errors) |
| `npm run lint` (`eslint .`) | TypeScript + React Hooks ESLint rules | Exit `0` (`0` errors, `0` warnings) |
| `npm test` (`vitest run`) | All `9` Vitest suites (`jsdom` + mocked HTTP) | **`9/9` files passed (`39/39` tests passed, `0` failed, `0` skipped)** in `7.45s` |
| `npm run build` (`tsc -b && vite build`) | Production bundle (`2,409` modules) | Exit `0` (`dist/assets/index-D532Exzk.js`, `629.00 kB` raw / `190.03 kB` gzip) |

Per-file Vitest breakdown (`39` tests):
- `src/test/simulatorUtilsAndApi.test.ts`: `5/5` passed (domain eligibility, speed/seek/window validation, state transitions, PCM16 mono/stereo/error decoding, SpO2 gap analysis & CSV header resolution, `ApiClient` relative paths & ProblemDetail errors)
- `src/test/simulatorWorkflow.test.tsx`: `5/5` passed (mocked `globalThis.fetch` workflow integration: eligibility gating, play/pause/resume/speed/seek/hold/stop/finalize/delete, PCM16 & missing-preserving SpO2 SVG + table rendering, `501`, `404` slot reset, stale `/window` abort/rejection, unmount `DELETE` & Sign Out reset, RBAC blocking, `<StrictMode>`, `A -> B -> A` switch teardown, `500ms` polling seek-input stability, failed `seek` polling continuation, modal & `DELETE` error surfacing)
- `src/test/appShellAndRouting.test.tsx`: `8/8` passed (updated unauthenticated `/simulator` protection & remaining `5` planned routes)
- `src/test/accessibilityAndBoundaries.test.tsx`: `2/2` passed
- Existing M1-D0/D1/D2 suites (`recordingsWorkflow` `3`, `recordingsValidationAndUpload` `3`, `authAndQueryIntegration` `5`, `apiClient` `4`, `uiPrimitives` `4`): `19/19` passed cleanly

### Agent Reviews Executed Sequentially (All Findings Resolved)
- **Principal AI Architect:** Conditional architectural sign-off incorporated (60–120 s / 35 s timeouts, single sequential poll loop, `commandEpoch` + `AbortController`, `<StrictMode>` guard, exact state transitions, gap-preserving SVG & non-audio-playback disclosure).
- **Independent Code Reviewer:** Initial review identified 3 High (`A -> B -> A` zombie slot, 500ms poll wiping seek draft/scrub, failed control stopping polling), 3 Medium (hidden modal error, premature unmount on `releaseSlot`, empty-string `validateSeekTarget`), and 4 Low findings. All 10 were fixed and re-verified as **Approved (0 Critical / 0 High / 0 Medium remaining)**.
- **Security Auditor:** Returned **PASS — Meets local research security posture** (0 Critical, 0 High, 0 Medium). Applied subsequent optional Low hardenings (`queryClient.removeQueries` in unmount cleanup, explicit `decodePcm16Envelope` payload byte/bucket clamps, trimmed URL `sessionId`).
- **QA & Verification Engineer:** Re-ran all checks post-final-edit cleanly, scanned `frontend/dist/assets/index-D532Exzk.js` (`0` hits for `:8090`, `:8091`, `:5432`, `5434`, `localStorage`, or internal tokens), confirmed zero edits outside `frontend/` + this report, and issued **`PASS WITH CONDITIONS`**.

---

## 4. Exact Files Created / Modified (`frontend/` + This Report Only)

### Created
- [frontend/src/lib/simulator/validation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/validation.ts)
- [frontend/src/lib/simulator/eligibility.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/eligibility.ts)
- [frontend/src/lib/simulator/pcm16.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/pcm16.ts)
- [frontend/src/lib/simulator/spo2Series.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/spo2Series.ts)
- [frontend/src/lib/simulator/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/simulator/index.ts)
- [frontend/src/hooks/useSimulatorPlayback.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useSimulatorPlayback.ts)
- [frontend/src/components/simulator/EligibilitySummaryCard.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/EligibilitySummaryCard.tsx)
- [frontend/src/components/simulator/PlaybackControlsPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/PlaybackControlsPanel.tsx)
- [frontend/src/components/simulator/FinalizePlaybackSlotDialog.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/FinalizePlaybackSlotDialog.tsx)
- [frontend/src/components/simulator/AudioEnvelopePreview.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/AudioEnvelopePreview.tsx)
- [frontend/src/components/simulator/Spo2WindowPanel.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/Spo2WindowPanel.tsx)
- [frontend/src/components/simulator/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/simulator/index.ts)
- [frontend/src/pages/simulator/SimulatorPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/simulator/SimulatorPage.tsx)
- [frontend/src/pages/simulator/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/simulator/index.ts)
- [frontend/src/test/simulatorUtilsAndApi.test.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/simulatorUtilsAndApi.test.ts)
- [frontend/src/test/simulatorWorkflow.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/simulatorWorkflow.test.tsx)
- [docs/milestones/frontend/M1_D3_SIMULATOR_UI_FINAL_REPORT.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/frontend/M1_D3_SIMULATOR_UI_FINAL_REPORT.md)

### Modified
- [frontend/src/types/api/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/types/api/index.ts)
- [frontend/src/lib/api/client.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts)
- [frontend/src/lib/query/queryKeys.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/query/queryKeys.ts)
- [frontend/src/hooks/index.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/index.ts)
- [frontend/src/config/navigation.ts](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts)
- [frontend/src/app/routes.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx)
- [frontend/src/pages/recordings/RecordingDetailPage.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx)
- [frontend/src/test/appShellAndRouting.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/appShellAndRouting.test.tsx)
- [frontend/src/test/accessibilityAndBoundaries.test.tsx](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/accessibilityAndBoundaries.test.tsx)
