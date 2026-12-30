# SOMNISENSE ADVANCED — Complete UX Redesign & Data Ingestion Reliability Report

**Date:** 2026-12-26  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch / HEAD:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (staged files: `0`)  
**Authoritative Baseline:** [`CONSOLIDATED_PRE_UAT_IMPLEMENTATION_REPORT.md`](CONSOLIDATED_PRE_UAT_IMPLEMENTATION_REPORT.md)  
**Final Review Verdicts:** Security Auditor (Iter 2): **`PASS`** · Independent Code Reviewer (Iter 2): **`APPROVE WITH NOTES`**  
**Frontend Quality Gate:** `typecheck` `0` · `eslint` `0` · `vitest` **`22/22` files (`125/125` tests) PASS** · `vite build` **`0` (`601 ms`)**  
**Non-Clinical Framing:** Research prototype only — not a medical device; outputs are for research review only, not diagnosis, screening, or treatment.

---

## 1. Executive Summary

This engineering cycle redesigned the SOMNISENSE ADVANCED frontend into a calm, accessible, role-specific research application and hardened recording ingestion reliability against exact backend contracts. Along the way, live runtime inspection and screenshot review uncovered **five concrete defects** (three frontend authoritative-source/eligibility bugs, one backend CSV finalization mismatch, and one Windows `MAX_PATH` constraint on deeply nested `smoke` storage roots). All frontend defects were resolved and verified via unit tests, automated `axe-core` WCAG 2.2 AA checks, live browser E2E, and two-iteration independent Security and Code Reviews.

No `V1`–`V25` migrations were edited or added, no `SOMNISENSE Basic` files were touched, no P6B model weights were altered or retrained, no Git commits/pushes were performed, and all existing persistent UAT data (`somnisense-uat-pg19`, `somnisense_uat_pgdata`, `data\uat_runtime\app_storage\`) and the 17 user-supplied reference screenshots in `docs/engineering/verification/` were preserved untouched.

---

## 2. Preservation & Baseline Verification

Verified read-only on 2026-12-26 after final edits:

| Check | Result |
|---|---|
| Active branch | `phase1/p1-foundation-remediation` |
| HEAD commit | `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` |
| Git staged files | `0` |
| Flyway migrations (`V1`–`V25`) | `25/25` present, `0` SHA-256 differences vs. `pre_uat_migrations_sha256.txt` (`MIG_DIFF=0`) |
| `P1.0A` preservation archive | `432` files intact |
| `P6B` runtime bundle | `28` files intact |
| Persistent UAT PostgreSQL container | `somnisense-uat-pg19` stopped cleanly (`Exited (0)`), data volume preserved |
| Disposable `smoke` containers | Removed cleanly on shutdown after every E2E run |
| User-supplied screenshots in `docs/engineering/verification/` | `17` `.webp` files preserved untouched |

---

## 3. Design System & Information Architecture

- **Design System ("Calm Clinical Telemetry"):** Updated `frontend/src/styles/tokens.css` and `frontend/src/styles/index.css` with Prussian-teal semantic light/dark tokens, restored missing `--color-success` / `--color-success-soft` tokens, `.ss-hero-surface`, and `prefers-reduced-motion`-aware `.ss-fade-in`.
- **Contrast Verification:** Independent Code Reviewer computed 17 light/dark pairs via luminance formula; all passed WCAG 2.2 AA (text `4.91:1`–`8.75:1`; non-text control borders `3.66:1`–`4.75:1`).
- **Plain-Language Role-Specific Navigation (`navigation.ts`, `SidebarNav.tsx`, `TopHeader.tsx`):**
  - Clear labels: `Dashboard`, `My Portal`, `Participants`, `Studies & Uploads`, `Recording Quality`, `Processing Status`, `Research Results`, `Review Queue`, `Research Models`, `Administration`, `Account & Settings`.
  - Collapsible **`Advanced Tools → Optional Simulator`** (`advancedOnly: true`, auto-expands on `/simulator`, `aria-controls="sidebar-advanced-tools"`, keyboard `focus-visible` ring, still guarded server-side & via `RequireRole(['researcher_analyst'])`).
  - Role-specific sidebar subtitles and calm single-line top header breadcrumb + non-clinical banner.

### Role-to-Page Matrix

| Role | Primary Landing & Visible Modules | Restricted / Hidden |
|---|---|---|
| `researcher_analyst` | `Dashboard`, `Participants`, `Studies & Uploads`, `Recording Quality`, `Processing Status`, `Research Results`, `Review Queue` (tracking), `Research Models`, `Account & Settings`, collapsible `Optional Simulator` | `Administration`, `My Portal` |
| `clinician_reviewer` | `Dashboard`, `Participants`, `Studies & Uploads` (read-only), `Recording Quality` (read-only), `Processing Status` (read-only), `Research Results` (read-only), `Review Queue` (approve/return/reject/release), `Research Models`, `Account & Settings` | `Administration`, `My Portal`, `Optional Simulator`, upload/finalize/inference write controls |
| `ml_operator` | `Dashboard`, `Research Models` (read-only runtime status, input contract, SHA-256 lineage), `Account & Settings` | Clinical/study/patient/admin/simulator routes |
| `system_admin` | `Dashboard` (no clinical shortcuts), `Research Models`, `Administration` (users, roles, tenants, reviewer oversight, participant links, audit logs), `Account & Settings` | Clinical review actions, patient clinical payloads, `Optional Simulator` |
| `patient` | `My Portal` (`Home`, `My Reports`, `My Participation`, `Consent & Privacy`), `Account & Settings` | All staff/clinical/admin/research routes; unapproved/legacy AI summaries hidden by default |

---

## 4. Exact Backend Asset Contracts (Verified in Source)

The UI truthfully presents what P6B actually consumes:

| Modality | Stream Key | Contract Role | Consumed by P6B? | Format / Constraints |
|---|---|---|---|---|
| Respiratory Audio (WAV) | `RAW_AUDIO_WAV` | `REQUIRED` | **Yes — model input** | `RIFF/WAVE` PCM16, 1–2 ch, `[4,000, 48,000] Hz`, `(0, 172,800] s` |
| Oxygen Saturation — SpO₂ (CSV) | `SPO2_1HZ_CSV` | `REQUIRED` | **Yes — model input** | UTF-8 CSV, non-numeric header, timestamp + SpO₂ `%`, `[0, 100]%`, `~1 Hz` |
| Heart Rate (CSV) | `HR_1HZ_CSV` | `ACCEPTED_UNUSED` | **No — stored only** | UTF-8 CSV, timestamp + HR `bpm`; retained with SHA-256 provenance |
| Event Annotations (JSON) | `ANNOTATIONS_JSON` | `OPTIONAL_UNUSED` | **No — stored only** | UTF-8 JSON object/array with relative timestamps; supplementary context |

Verified live in `MultiFileUploadPanel.tsx`, `StudyReadinessPanel.tsx`, `AssetVersionHistoryCard.tsx`, `StudyWorkflowStepper.tsx`, and `ResearchPage.tsx`.

---

## 5. Guided 9-Step Study Workflow & Root-Cause Fixes

`StudyWorkflowStepper.tsx` guides users through:
**`1 Participant → 2 Study Details → 3 Upload → 4 Validation → 5 Finalization → 6 Quality Check → 7 AI Analysis → 8 Results → 9 Review`**

Each step displays live completion status, active blockers, and one clear **Next Step** action button.

### Defects Found & Fixed in Frontend

1. **`RecordingDetailPage.tsx` checked legacy `record.streams` instead of authoritative `study_asset_versions`:**
   - **Fix:** Matches `AuthoritativeAssetResolver.java` — if ANY row exists in `study_asset_versions`, it is the sole authoritative source. Fails closed with `ErrorState` (`ASSET_STATE_UNAVAILABLE`) while `assetVersionsQuery` or `readinessQuery` is loading or errored, locking finalization and legacy `StreamAssetCard` edits until loaded.
2. **`qualityDomain.ts`, `inferenceDomain.ts`, `SignalQualityPage.tsx`, `InferenceRunsPage.tsx` checked ONLY legacy `session.streams`:**
   - **Impact (observed in Project Lead's `ChatGPT Image Dec 26, 2026, 06_22_13 PM.webp`):** Studies uploaded via `MultiFileUploadPanel` wrongly showed `"Blocked — Requires at least one uploaded RAW_AUDIO_WAV or SPO2_1HZ_CSV sensor stream"` on both Signal Quality and Inference Runs pages.
   - **Fix:** Added `assetVersions?: readonly StudyAssetVersionResponse[]` parameter to `evaluateQualityEligibility` and `evaluateInferenceEligibility`. Both pages now load `useStudyAssetVersionsQuery`, fail closed on `assetsQuery.isError` (`ASSET_VERSIONS_LOAD_ERROR`), never fall back to legacy `stream_assets` once any versioned row exists, and enforce `AuthoritativeAssetResolver.resolveForSession(session, true)` (**both** mapped non-`ERROR` `RAW_AUDIO_WAV` and `SPO2_1HZ_CSV` required for P6B inference).
3. **`fileInspector.ts` + `MultiFileUploadPanel.tsx` hardening (from Iteration 1 reviews):**
   - Converted JSON `walk()` to an **iterative stack** with `MAX_DEPTH = 64` / `MAX_NODES = 50_000` (`JSON_DEPTH_OR_SIZE_LIMIT` warning) preventing call-stack exhaustion.
   - Wrapped `inspectRecordingFile()` in `try/catch` (`CLIENT_INSPECT_ERROR`) so queue never stalls at `inspecting: true`, and switched `addFiles()` to functional `setQueue((prev) => ...)`.
   - Added `CSV_LARGE_PREVIEW` warning for CSV previews truncated at `1 MiB`.
   - Added `TIME_OF_DAY_HHMMSS` midnight rollover handling, UTC `'Z'` parsing for naive ISO-8601 timestamps, quote-aware `splitCsvRow`, valid-row-only `dataRowCount`, and `tsIdxs.length === 1` check before auto-mapping.
   - Switched post-upload queue cleanup to **1:1 request-index matching** keyed by `entry.key` (handling backend-sanitized filenames and duplicate names), surfaced `verifyWarning` + `Retry Refresh` when `versionsQuery.refetch()` errors, cleared `batchIdempotencyKey` only when all submitted entries succeeded and were confirmed persisted, and removed the duplicate retry button.
4. **Cache key prefix mismatch (`queryKeys.ts` + `useStudyAssets.ts`):**
   - Moved all P2/P3 keys (`inputContract`, `runtimeReadiness`, `provenance`, `metadata`, `assets`, `assetMappings`, `readiness`) under the `'somnisense'` root prefix so invalidations across `useSessionsQuery`, `useSessionDetailQuery`, `useRunsQuery`, `useStudyReadinessQuery`, and `useStudyAssetVersionsQuery` stay synchronized.
5. **UX, Accessibility & Policy Polish:**
   - `OverviewPage.tsx`: Fixed 9-step strip clipping at `1440px` (`flex-wrap`), added `reviewQueue.error`/`runtimeQuery.error` check with working `onRetry`.
   - `PatientPortalPage.tsx`: Horizontal wrapping pill tabs (fixed mobile clipping & vertical icon wrap), **removed background `useOwnPatientSummaryQuery` from Home tab** (zero avoidable HTTP 403s; strictly released-reports-only default), displayed `'Unavailable'` on `reportsQuery.isError`, removed dead-end `"Add a recording"` tab.
   - `ClinicalReviewQueuePage.tsx`: Summary KPI cards now read from unfiltered `'ALL'` query; added `aria-pressed` on filter buttons and `encodeURIComponent(item.sessionId)` in `<Link>`.
   - `ResearchPage.tsx` & `StudyReadinessPanel.tsx`: Replaced stuck `Checking…` with explicit error/unavailable state on `runtimeQuery.isError`.
   - `RecordingDetailPage.tsx`: `refreshAll()` now includes `runtimeQuery.refetch()`; `"Review File Mapping"` and `onNeedsMapping` scroll to `#asset-version-history`.
   - `p2Client.ts`: Sanitized `fallbackFilename` (strips control chars and path separators) before assigning `anchor.download`.
   - `useRunsQuery.ts`: Clears `prevStatusMapRef` when `sessionId` changes; preserves `Array.isArray` guards.

---

## 6. Discovered Backend & Runtime Issues (Documented — Not Modified)

1. **CSV parser mismatch (`RecordingInspectorService.java` vs. `StreamValidator.java`):**
   - Upload inspection accepts tab/semicolon CSVs and ISO-8601/`HH:MM:SS` timestamps, whereas `StreamValidator` (called at Finalization/QC) splits strictly on `,` and requires numeric relative-second timestamps.
   - **Frontend mitigation:** `fileInspector.ts` explicitly warns users before upload with remediation (`CSV_NON_COMMA_DELIMITER`, `CSV_NON_RELATIVE_TIMESTAMP`) without silently modifying file bytes or time origins.
2. **Hardcoded runtime note in `StudyReadinessService.java:29`:**
   - Still returns `RUNTIME_BUNDLE_UNPROVISIONED_NOTE` and `runtimeBundleVerified=false` even when `/models/active/runtime-readiness` returns `READY`.
   - **Frontend mitigation:** `StudyReadinessPanel.tsx`, `OverviewPage.tsx`, and `ResearchPage.tsx` display the **live** `/models/active/runtime-readiness` status rather than the stale static note.
3. **Windows `MAX_PATH` (260-char) failure in `inference_service` on deeply nested `smoke` storage roots:**
   - During the live `smoke` E2E run (`smoke-20261226-132034-a58d79`), `os.replace` threw:
     `FileNotFoundError: [WinError 3] The system cannot find the path specified: ...\.staging\infer_p91gsfa3.npz.tmp -> C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor\data\smoke_runtime\runs\smoke-20261226-132034-a58d79\app_storage\sessions\907df8d3-c7b1-4511-934b-bd4c0a846007\runs\57a0f51d-703d-4518-b331-0e5f2a880954\attempts\1_1_35f6358c-1f64-4afd-8854-f3e115ffabc6.npz` (**263 characters**).
   - **Impact:** Does **not** affect `uat` mode (`data\uat_runtime\app_storage` is 83 chars → total ~227 chars, well under 260, where P6B GPU inference previously passed `10/10` in `CONSOLIDATED_PRE_UAT_IMPLEMENTATION_REPORT.md`), **but** any `storage_root` > ~115 chars on Windows without `LongPathsEnabled` or `\\?\` prefix hits this Win32 limit.
   - **Recommended backend follow-up:** Shorten `smoke_runtime` temp directory naming or enable Win32 extended-length path handling (`\\?\`) in `inference_service` atomic file promotion.

---

## 7. Verification Evidence

### A. Automated Frontend Gate (`task-3545`, exit code `0`)

| Check | Result |
|---|---|
| `npm --prefix frontend run typecheck` (`tsc -b --noEmit`) | **PASS (`0` errors)** |
| `npm --prefix frontend run lint` (`eslint .`) | **PASS (`0` errors, `0` warnings)** |
| `npm --prefix frontend run test` (`vitest run`) | **PASS (`22/22` test files, `125/125` tests, `31.51 s`)** |
| `npm --prefix frontend run build` (`tsc -b && vite build`) | **PASS (`0` errors, `601 ms`)** |

Included regression coverage:
- `src/test/fileInspector.test.ts` (**10/10**): valid mono PCM16 WAV, stereo/wrong-ext/wrong-MIME WAV, 24-bit/2 kHz/96 kHz rejected WAV, empty/truncated/PDF-magic/late-NUL binary rejection, valid SpO₂ CSV, truthful HR CSV (`ACCEPTED_UNUSED_P6B`), tab/ISO-8601/`HH:MM:SS` warnings, single-column/header-only/out-of-range/out-of-order/malformed CSV, valid/malformed/negative-timestamp JSON, **midnight rollover**, **multiple timestamp columns**, **all-invalid-value rows**, and **deeply nested JSON depth cap**.
- `src/test/qualityAndInferenceUtilsAndApi.test.ts` (**10/10**): legacy eligibility checks plus authoritative `study_asset_versions` eligibility for QC & Inference (including strict dual-modality requirement for inference, never falling back to legacy streams once versioned assets exist, `NEEDS_MAPPING` blocking, `ERROR` blocking).
- `src/test/accessibilityAxe.test.tsx` (**3/3**): automated `axe-core` WCAG 2.2 AA scans passing with `0` violations across shell, auth dialogs, Recordings, Simulator, Signal Quality, Inference Runs, and Event Analysis.
- `src/test/patientRegistryAndPortalWorkflow.test.tsx`: updated to verify Release 1 default policy (`api/v1/patient/summary` NOT called on Home tab; `6.25 / valid hr` NOT rendered; `axe-core` `0` violations).

### B. Live Browser File Ingestion Matrix & End-to-End Flow (`task-3463`, isolated `-Mode smoke`, simulator disabled)

| Step | Result |
|---|---|
| `start-local.ps1 -Mode smoke` (PG19 V1–V25, 29/29 FORCE RLS, CUDA RTX 5050, P6B verified, simulator disabled) | **PASS** |
| Real UI sign-in as Researcher (`smoke_staff_01`) | **PASS** |
| Created isolated smoke study (`ADV_UXSMOKE_0001`) | **PASS** |
| Browser pre-upload inspector caught all 6 invalid/warning matrix files (`empty.wav`, PDF-as-`.wav`, `2 kHz` WAV, `145%` SpO₂ CSV, tab-delimited TSV warning, broken JSON) with remediation | **PASS** |
| Browser metadata preview showed WAV/SpO₂/HR/JSON headers, rates, units & truthful P6B roles | **PASS** |
| Uploaded all 4 valid files (`valid_audio.wav`, `valid_spo2.csv`, `optional_hr.csv`, `optional_annotations.json`) & server-confirmed `Persisted · v1` (`study_asset_versions`) | **PASS** |
| `Finalize Recording` button enabled on versioned `study_asset_versions` | **PASS** |
| Duplicate WAV upload replayed (`DUPLICATE REPLAY`) without creating a 5th version | **PASS** |
| Finalized study through real UI confirmation dialog | **PASS** |
| Signal Quality page recognized versioned `study_asset_versions` as **`Session QC Eligible`** | **PASS** |
| Executed Signal Quality Check via real UI button (`Run Signal Quality Check`) | **PASS** |
| Inference Runs page recognized versioned `study_asset_versions` as **`Ready for Inference Dispatch`** | **PASS** |
| Live P6B GPU inference execution (`POST /runs` in `smoke`) | **FAIL** — hit Win32 263-char `MAX_PATH` on `smoke_runtime\runs\...\attempts\...npz` (see Section 6.3). Note: **`uat` mode path is 227 chars** and passed previously (`CONSOLIDATED_PRE_UAT_IMPLEMENTATION_REPORT.md`). |
| `stop-local.ps1 -Mode smoke` graceful teardown & disposable container removal | **PASS** |

*Note on Iteration 2 timing:* The live `smoke` run (`task-3463`) ran immediately before the Iteration 2 polish edits (`fileInspector.ts` iterative walk / `MultiFileUploadPanel.tsx` index-based cleanup / `RecordingDetailPage.tsx` fail-closed loading guard); after those edits, the full Vitest + `axe-core` + `typecheck` + `eslint` + `vite build` gate (`task-3545`) passed `100%`.

### C. Before/After & Live Ingestion Screenshots (`docs/quality_assurance/screenshots/ux_redesign/`)

Total saved: **`34` PNG files** (`15` `before_*.png`, `15` `after_*.png`, `4` live browser ingestion/QC/inference E2E screenshots):
- **Before/After pairs (desktop `1440×900`, tablet `768×1024`, mobile `390×844`):**
  - Portal Entry (`01_portal_entry_{desktop,tablet,mobile}.png`)
  - Researcher Dashboard (`02_researcher_dashboard.png`)
  - Studies List (`03_recordings_list.png`)
  - Study Workspace (`04_recording_detail_{desktop,tablet,mobile}.png`)
  - Doctor Review Queue (`05_doctor_queue.png`) & Study Review (`06_doctor_study_review.png`)
  - Admin Governance (`07_admin_governance.png`)
  - ML Research Models (`08_ml_research.png`)
  - Patient Home (`09_patient_home_{desktop,mobile}.png`) & My Reports (`10_patient_reports_desktop.png`)
- **Live Browser Ingestion & Authoritative Eligibility Proofs:**
  - `after_upload_matrix_validation.png` (6 invalid/warning matrix files with exact remediation)
  - `after_study_uploaded_ready.png` (4 valid files `Persisted · v1`, green `READY FOR PROCESSING`, Step 5 Finalize unlocked)
  - `after_signal_quality_v2_ready.png` (all 6 Signal Quality checks `Met` on versioned `study_asset_versions`)
  - `after_inference_v2_ready.png` (all 5 Inference checks `Met`, `Ready for Inference Dispatch`)

---

## 8. Independent Review Summary (Max 2 Iterations)

- **Security Auditor (`8b196bb9-fb07-47c6-9d3a-d5735a0c9a94`):**
  - Iteration 1: `PASS WITH NOTES` (0 Critical, 0 High, 2 Medium, 5 Low).
  - Iteration 2: **`PASS`** — all Critical/High/Medium resolved (`RecordingDetailPage` fail-closed loading/error guard, iterative JSON stack traversal + `try/catch` in `fileInspector`/`MultiFileUploadPanel`, released-reports-only Patient Portal Home, `CSV_LARGE_PREVIEW`, index-based cleanup, `encodeURIComponent`, download filename sanitization, gated `Review File Mapping`). Non-blocking Low notes recorded below.
- **Independent Code Reviewer (`514010fc-999e-421e-b7b9-2ccb10e6c257`):**
  - Iteration 1: `REQUEST CHANGES` (7 Major, 10 Minor).
  - Iteration 2: **`APPROVE WITH NOTES`** — all 7 Major items (M1–M7) verified fixed. Residual non-blocking notes recorded below.

### Remaining Non-Blocking Notes (Tracked for Next Maintenance Cycle)

1. **`MultiFileUploadPanel.tsx` partial-batch retry edge case (Low):** On a *partial* batch where at least one file succeeded and was removed (`confirmedKeys.size > 0 && !allSucceededAndConfirmed`), keeping the same `batchIdempotencyKey` can collide at index `:0` with `StudyAssetService.java:183` on retry (`409 IDEMPOTENCY_KEY_PAYLOAD_MISMATCH`). Fix: regenerate `batchIdempotencyKey` whenever `confirmedKeys.size > 0`.
2. **`MultiFileUploadPanel.tsx` `Retry Refresh`:** Clears `verifyWarning` and refetches the asset list below, without updating `persistedConfirmed` on already-rendered `results` items.
3. **`MultiFileUploadPanel.tsx` StrictMode updater:** Pushing into outer `additions` inside `setQueue` updater can trigger duplicate read-only inspection calls in React dev StrictMode (state remains accurate).
4. **`ClinicalReviewQueuePage.tsx`:** KPI loading dashes read `queueQuery.isLoading` rather than `summaryQueueQuery.isLoading`, and `Refresh` button refetches `queueQuery` only.
5. **`fileInspector.ts`:** Midnight rollover threshold is `12 h` (`43_200 s`) vs. backend `RecordingInspectorService.java:806` (`3_600 s`); `JSON` flat-array stack growth is bounded by the `512 KiB` preview slice.
6. **`qualityDomain.ts`:** Defaults missing `assetVersions` to `[]` (safe for current callers which gate on `assetsQuery.isSuccess`).
7. **`StudyReadinessPanel.tsx:207`:** `sessionId` link lacks `encodeURIComponent` (target route validates UUID).
8. **`ResearchPage.tsx` / `AssetVersionHistoryCard.tsx`:** Use `Object.hasOwn` on `STREAM_KIND_PLAIN_LABEL` lookups as extra prototype-key hardening.
9. **Optional re-capture:** Two late visual polish edits (`OverviewPage.tsx` 9-step `flex-wrap` and `PatientPortalPage.tsx` mobile tab `flex-wrap`) landed after the initial `after_02` / `after_09` screenshot run; verify visually during personal testing.

---

## 9. How to Start & Personally Test on Windows 11

```powershell
# Persistent personal UAT mode (simulator disabled by default; uses data\uat_runtime\app_storage)
.\scripts\runtime\start-local.ps1 -Mode uat

# Check status or stop gracefully (preserves database volume & uploaded files)
.\scripts\runtime\status-local.ps1 -Mode uat
.\scripts\runtime\stop-local.ps1 -Mode uat
```

Open `http://127.0.0.1:5173/` and sign in via **`Research & Care Team`** (`uat_staff_01` / `uat_doctor_01` / `uat_admin_01` / `uat_ml_01`) or **`Participant Portal`** (`uat_patient_01`).
- Note: `local-dev` role-minting is strictly for loopback testing and separate from genuine Keycloak OIDC SSO (`-AuthMode oidc`).

---

## 10. Final Verdict

**Frontend UX Redesign & Data Ingestion Reliability:** **`PASS WITH NON-BLOCKING NOTES`** (Security Auditor: **`PASS`**; Independent Code Reviewer: **`APPROVE WITH NOTES`**; full frontend gate `22/22` files / `125/125` tests / `0` errors; `V1`–`V25` unchanged; `P1.0A` and `P6B` intact).  
**External / Backend Follow-Ups Noted:** Windows `MAX_PATH` handling in `inference_service` for deeply nested `smoke` paths (> ~115-char `storage_root`), `StreamValidator` comma/relative-second parity, and `StudyReadinessService.java:29` static runtime note.  
**Project Lead retains final UAT acceptance authority.** Work stopped per instructions — no commits, pushes, deployments, or P8 activities started.
