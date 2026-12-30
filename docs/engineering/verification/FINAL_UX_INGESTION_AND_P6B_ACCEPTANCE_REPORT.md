# SOMNISENSE ADVANCED — Final UX, Data Ingestion & P6B Acceptance Report

**Date:** 2026-12-26  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch / HEAD:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (staged files: `0`)  
**Authoritative Baseline:** [`UX_AND_DATA_INGESTION_IMPLEMENTATION_REPORT.md`](UX_AND_DATA_INGESTION_IMPLEMENTATION_REPORT.md)  
**Final Review Verdicts:** Security Auditor (Iter 2): **`PASS`** (`0 Critical, 0 High, 0 Medium, 0 Open Low`) · Independent Code Reviewer (Iter 2): **`APPROVE WITH NOTES`**  
**Personal UAT Recommendation:** **`GO` for local Windows 11 personal UAT** (synthetic non-clinical research prototype only — Project Lead retains final acceptance authority)  
**Non-Clinical Framing:** Research prototype only — not a medical device; outputs are for research review only, not diagnosis, screening, or treatment.

---

## 1. Executive Summary

This final closure milestone resolved every remaining technical and UX issue identified after the UX redesign:
1. **Reconciled CSV acceptance contracts** across all four layers (`fileInspector.ts`, `RecordingInspectorService.java`, `StreamValidator.java`, and Python `quality_audit.py`) with zero silent mutation of original uploaded files.
2. **Hardened `MultiFileUploadPanel.tsx`** against partial-batch idempotency collisions, `Retry Refresh` stale confirmation states, React `<StrictMode>` double-inspection, and misleading button labels.
3. **Resolved the Windows `smoke`-mode `MAX_PATH` (260-char) failure** using a short approved C: storage root (`data\smoke_runtime\r\<8hex>`) plus pre-`mkdir`/`mkstemp` path-length guards in `inference_service`, and proved real **P6B GPU inference `COMPLETED`** in **both** `smoke` and persistent `uat` modes.
4. **Eliminated contradictory runtime readiness notes** across `/models/active/runtime-readiness`, `/models/active/input-contract`, and `/sessions/{id}/readiness` via a fail-closed, transaction-free live overlay (`StudyReadinessService.resolveLiveRuntime`).
5. **Executed the complete 19-step persistent UAT browser E2E workflow** (Researcher → Participant → Study → Invalid Matrix → 4 Valid Uploads → Finalize → QC → P6B RTX 5050 GPU Inference → Provenance → Doctor Review/Approve/Release → Patient Released-Report-Only Portal → Restart Persistence → Storage Integrity Audit `53/53 matched, 0 orphans`) and captured **18 fresh final screenshots**.

No `V1`–`V25` migrations were changed or added, no `SOMNISENSE Basic` files were touched, no P6B model weights were modified or retrained, no Git commits/pushes were performed, and all existing persistent UAT records and user data were preserved.

---

## 2. Dispositions of Remaining Issues

| Issue | Disposition | Exact Fix & File(s) |
|---|---|---|
| CSV disagreement (`RecordingInspectorService` vs. `StreamValidator` vs. `fileInspector.ts` vs. `quality_audit.py`) | **RESOLVED** | Enforced strict `SPO2_1HZ_CSV` parity across all 4 layers (details in Section 3). Original bytes/timestamps/values are never modified. |
| Partial-batch retry idempotency collision (`oldKey:0`) | **RESOLVED** | `MultiFileUploadPanel.tsx` rotates `batchIdempotencyKey` whenever `confirmedKeys.size > 0 && !allSucceededAndConfirmed`, while reusing the exact key after a full transport failure. |
| `Retry Refresh` not updating `persistedConfirmed` / StrictMode double-inspection | **RESOLVED** | Extracted `reconcilePersistence()`, tracked `submittedCountRef.current`, added `loading`/`disabled` on `versionsQuery.isFetching`, downgraded `DUPLICATE_REPLAY` badge when unconfirmed, separated `queueNotice` from `errorMsg`, used `queueRef` outside `setQueue` updaters, gated `useStudyAssetVersionsQuery(sessionId, canModify)`. |
| Windows `smoke`-mode 263-char `MAX_PATH` `FileNotFoundError` | **RESOLVED** | `scripts/runtime/start-local.ps1` uses `data\smoke_runtime\r\<8hex>` (85-char root → max artifact ~221 chars, 39 chars under limit) with post-create reparse-point check; `inference_engine.py` guards `len(str(target)) >= 255` and `projected_tmp_len >= 255` **before** `mkdir()` and `mkstemp()`. Persistent `uat` storage root unchanged. |
| Hardcoded stale `RUNTIME_BUNDLE_UNPROVISIONED_NOTE` in `StudyReadinessService.java` | **RESOLVED** | Added `resolveLiveRuntime()`, `getActiveInputContractWithLiveRuntime()`, and `withLiveRuntime()` invoked strictly **outside** DB transactions by `StudyAssetController.java` (zero JDBC connection held across HTTP I/O; checks `ready && manifestVerified && executionAllowed && modelTag match`). |
| `StudyReadinessPanel.tsx` stale runtime banner risk | **RESOLVED** | Cross-checks `r.runtimeBundleVerified`, `ready`, `manifestVerified`, `executionAllowed`, and `modelTag === r.activeModelTag`; renders `r.runtimeBundleNote` fallback. |
| `ClinicalReviewQueuePage.tsx` silent filtered KPI fallback | **RESOLVED** | Removed fallback to filtered `allRows`; displays `'—'` when `summaryQueueQuery.isLoading || summaryQueueQuery.isError`; `Refresh` refetches both queries. |

---

## 3. Reconciled Canonical CSV & Asset Contract

All four layers (`fileInspector.ts`, `RecordingInspectorService.java`, `StreamValidator.java`, and `inference_service/somnisense_inference/quality_audit.py`) now agree on one exact contract:

| Modality | Contract Role | Consumed by P6B? | Accepted Format & Parity Rules |
|---|---|---|---|
| `RAW_AUDIO_WAV` | `REQUIRED` | **Yes** | `RIFF/WAVE` PCM16, 1–2 ch, `[4,000, 48,000] Hz`, `(0, 172,800] s`. |
| `SPO2_1HZ_CSV` | `REQUIRED` | **Yes** | UTF-8 (BOM stripped via `\uFEFF` / `utf-8-sig`), **comma-delimited (`,`) only**, non-numeric header with non-empty column names, **column 0** strictly increasing finite non-negative relative seconds (`[0, 172,799] s`), **column 1** SpO₂ `%` (`[0, 100]%`), all extra columns `c >= 1` numeric or missing, balanced quoted numeric cells unquoted consistently, exact 6-token missing set `{"", "nan", "-", "na", "null", "none"}` (**`"n/a"` rejected consistently across all 4 layers**). Zero duplicate timestamps, zero malformed rows. |
| `HR_1HZ_CSV` | `ACCEPTED_UNUSED` | **No — stored only** | Preserved with SHA-256 provenance; non-comma delimiter / non-relative timestamps emit `WARNING` while remaining readable and never falsely claimed as P6B inputs. |
| `ANNOTATIONS_JSON` | `OPTIONAL_UNUSED` | **No — stored only** | Supplementary relative-timestamp context; retained with SHA-256 provenance. |

*Note on Provenance Snapshot vs. Model Dispatch:* Confirmed directly in `InferenceOrchestrationService.java:630-631,830-831` that FastAPI `/internal/v1/infer` receives **strictly `RAW_AUDIO_WAV` and `SPO2_1HZ_CSV`**. Meanwhile `prediction_run_asset_inputs` pins the complete 4-asset study snapshot (`RAW_AUDIO_WAV`, `SPO2_1HZ_CSV`, `HR_1HZ_CSV`, `ANNOTATIONS_JSON`) for immutable audit traceability.

---

## 4. Regression Testing Results (Re-Run After Convergence Fixes)

| Suite | Command / Scope | Result |
|---|---|---|
| **Frontend Typecheck** | `npm --prefix frontend run typecheck` (`tsc -b --noEmit`) | **PASS (`0` errors)** |
| **Frontend Lint** | `npm --prefix frontend run lint` (`eslint .`) | **PASS (`0` errors, `0` warnings)** |
| **Frontend Unit + `axe-core` WCAG 2.2 AA** | `npm --prefix frontend run test` (`vitest run`, `task-3781`) | **PASS (`23/23` files, `128/128` tests, `34.28 s`)** |
| **Frontend Production Build** | `npm --prefix frontend run build` (`tsc -b && vite build`) | **PASS (`0` errors, `645 ms`)** |
| **Backend Targeted Maven Suites** | `CsvAndReadinessReconciliationTest`, `P2StudyUploadAndVersioningTest`, `P3AssetToInferenceBridgeTest`, `P2QdReadinessAndRecoveryUnitTest` (JDK 25 + Mockito 5.24.0 `-javaagent`, `task-3782`) | **PASS (`24/24` tests, `0` failures, `0` errors, `0` skipped, `16.66 s`)** |
| **Python Inference Service** | `inference_service\.venv\Scripts\python.exe -m pytest inference_service\tests -q` (`task-3783`) | **PASS (`33/33` passed, `1` upstream Starlette deprecation warning, `49.88 s`)** |

*Note on Test Suite Scope:* Full backend Docker/Testcontainers integration suites and Keycloak OIDC browser suites were not re-run in this frontend/CSV/readiness closure pass (previously qualified in Release 1 acceptance; no auth/RLS/migration changes were made).

---

## 5. Live Runtime Evidence

### A. Isolated `smoke` Mode — Windows `MAX_PATH` Fix & RTX 5050 GPU Proof (`task-3669`)

- **Container / DB:** Disposable `somnisense-smoke-pg19-smoke-20261226-134319-3d6b3b` (`25/25 V1–V25`, `29/29 FORCE RLS`, `NOBYPASSRLS`)
- **Storage Root:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor\data\smoke_runtime\r\0a5eb516` (`85` chars; well under 260)
- **Bundle & Hardware:** `P6B_Hardened6B_DualPath_PlattCal_v1 v1.0.0` (27 manifest artifacts verified, SHA-256 + calibrator verified) on `NVIDIA GeForce RTX 5050 Laptop GPU` (`torch 2.11.0+cu128`, CUDA)
- **Result:** Real browser upload → finalize → QC → **`POST /runs` → `COMPLETED`** (`runId=75b1a58e`, `assetSource=STUDY_ASSET_VERSIONS`, simulator disabled), graceful stop, disposable container removed (`sm1=0 sme=0 sms=0`).

### B. Persistent Local UAT — Full 19-Step Browser E2E & Restart Persistence (`task-3718`, `task-3729`, `task-3739`)

- **Synthetic Study Identity:** Participant `ADV_UAT_194067` (user `uat_patient_194067`, new unique identity — zero existing UAT records altered or deleted)
- **Database & Storage:** Persistent `somnisense-uat-pg19` (`127.0.0.1:5440/somnisense_uat_db`, `25/25 V1–V25`, `29/29 FORCE RLS`, `NOBYPASSRLS`), `data\uat_runtime\app_storage`, **simulator disabled**.
- **Runtime Readiness Parity Verified Live:** `/api/v1/models/active/runtime-readiness` (`ready=true`), `/api/v1/models/active/input-contract` (`runtimeBundleVerified=true`), and `/api/v1/sessions/{id}/readiness` (`runtimeBundleVerified=true`) **all agreed with zero contradiction**.

| Steps | Verified Outcome |
|---|---|
| 1–3 | Researcher UI sign-in (`uat_staff_01`), synthetic participant registered/linked/consented (`ADV_UAT_194067`), study created (`7bb2b6d3-...`) |
| 7 | Browser pre-upload matrix **blocked** `not_audio.wav` (PDF magic), `bad_2khz.wav` (`2 kHz`), `spo2_tab.tsv` (tab delimiter), and `spo2_iso.csv` (ISO-8601) with clear remediation (`Upload 0 Ready File(s)` disabled) |
| 4–6, 8 | Uploaded `final_audio.wav`, `final_spo2.csv`, `final_hr.csv`, `final_annotations.json` — all 4 confirmed **`Persisted · v1` / `Server record verified`**; checksums and 3-endpoint readiness parity verified |
| 9 | Study finalized through real UI dialog (`Finalized (Locked)`) |
| 10 | Signal Quality Check executed through real UI button (`phase6b_qc_24_v1`: 24/24 features, `100.00%` audio & SpO₂ coverage, `0.00%` clipped) |
| 11–14 | Real **P6B RTX 5050 CUDA inference** dispatched via UI confirmation dialog → **`COMPLETED`** (`runId=00b01c18-3132-43e6-b2c9-18705c6d7f1f`, bundle SHA-256 `8c4b0169...`, calibrator SHA-256 `30c8c8a2...`, output NPZ SHA-256 `590083c9...`, `0.00 / valid hr`, `4`-asset immutable provenance snapshot with `RAW_AUDIO_WAV` + `SPO2_1HZ_CSV` dispatched to FastAPI) |
| 15–17 | Submitted for review with `workflowVersion` optimistic lock → `uat_doctor_01` started review, added clinical note, created report `Final Closure Synthetic Report 194067` (`reportId=aae954b1`), approved with attestation & `versionLock`, and released report |
| 18 | After full stop & restart, Patient signed in at `/user/login` (`uat_patient_194067`): `GET /api/v1/patient/summary` returned **HTTP `403`** (legacy unreviewed AI summary disabled); Patient Portal **My Reports** showed strictly `Final Closure Synthetic Report 194067` with PDF SHA-256 & Download PDF button |
| 19 | **Restart Persistence & Storage Audit:** `stop-local.ps1` → `start-local.ps1 -Mode uat` confirmed all `4` asset versions, `COMPLETED` P6B run `00b01c18`, and released report intact. **`check-storage-integrity.ps1 -Mode uat`:** `rows=53 | unique=53 | disk=53 | matched=53 | unverified=0 | missing=0 | mismatch=0 | orphans=0` |

*Timing transparency:* The live `uat`/`smoke` runs (`task-3669`, `task-3718`, `task-3739`) executed immediately prior to the final Iteration 2 convergence patch (tightening `"n/a"`, `measIdx === 1`, `172_799 s` bound, `unquoteCsvCell`, `encoding="utf-8-sig"`, pre-`mkdir` guard, and minor UI polish). All affected code paths were verified afterward by the re-run frontend (`23/23` / `128/128`), backend (`24/24`), and Python (`33/33`) suites and Iteration 2 independent reviews.

---

## 6. Fresh Final Screenshots (`docs/quality_assurance/screenshots/final_closure/`)

All **18 fresh PNG screenshots** (never reused from earlier passes):
- Portal Entry: `final_01_portal_entry_desktop.png`, `final_01_portal_entry_tablet.png`, `final_01_portal_entry_mobile.png`
- Researcher Dashboard (all 9 steps on one clean line): `final_02_researcher_dashboard.png`
- Studies & Uploads List: `final_03_recordings_list.png`
- Study Workspace: `final_upload_invalid_matrix.png`, `final_04_study_workspace_uploaded.png`, `final_04_study_workspace_tablet.png`, `final_04_study_workspace_mobile.png`
- Signal Quality (`phase6b_qc_24_v1`, 24 features): `final_signal_quality_passed.png`
- P6B GPU Inference **`COMPLETED`**: `final_inference_completed.png`
- Doctor Review Queue & Study Review (complete audit trail + AI provenance): `final_05_doctor_queue.png`, `final_06_doctor_study_review.png`
- Administration Governance: `final_07_admin_governance.png`
- Research / ML Models: `final_08_ml_research.png`
- Patient Portal (`Home` desktop & mobile with wrapped tabs; `My Reports` post-restart): `final_09_patient_home_desktop.png`, `final_09_patient_home_mobile.png`, `final_10_patient_reports_desktop.png`

---

## 7. Independent Reviews (2 Iterations, Max 2 Concurrent)

- **Security Auditor (`fbaac757-a632-4653-8f4f-2c35732881f8`):**
  - Iteration 1: `PASS WITH NOTES` (0 Critical, 0 High, 0 Medium, 5 Low).
  - Iteration 2: **`PASS`** (**0 Critical, 0 High, 0 Medium, 0 Open Low** — all 5 Low defense-in-depth findings verified resolved in source).
- **Independent Code Reviewer (`b36bf49a-598d-4009-b9f6-32c489bbf4d8`):**
  - Iteration 1: `REQUEST CHANGES` (3 Major, 9 Minor).
  - Iteration 2: **`APPROVE WITH NOTES`** (ALL 3 Major + ALL 9 Minor findings verified fixed in source).

### Remaining Non-Blocking Residual Notes

1. `StudyReadinessPanel.tsx:125`: During a 1-cycle cache transition where `runtimeQuery.data.status === 'READY'` is stale while `r.runtimeBundleVerified === false`, the warning banner label reads `Model Runtime: READY — ...` (styling and `runtimeReady = false` remain fail-closed).
2. `StreamValidator.java:200-204`: `unquoteCsvCell` runs on data rows, not header columns (`cols[0]` in `looksNumeric` / empty check).
3. `fileInspector.ts:785-791`: `finalizeCompatible` does not check `tsIdx === 0` for stored-only `HR_1HZ_CSV` (not a P6B model input).
4. `authMode=local-dev` is strictly for loopback synthetic testing; genuine SSO uses Keycloak (`-AuthMode oidc`).

---

## 8. Preservation Confirmation

- Branch `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`, staged files: **`0`**
- `V1`–`V25` Flyway migrations: **`25/25`, `MIG_DIFF=0`** (zero edits)
- `P1.0A` archive: **`432` files intact**
- `P6B` runtime bundle: **`28` files intact**
- `somnisense-uat-pg19` stopped gracefully (`Exited (0)`), persistent volume & `app_storage` preserved
- `17` user-supplied `.webp` screenshots in `docs/engineering/verification/` preserved untouched

---

## 9. How to Start & Stop Locally on Windows 11

```powershell
# Start persistent local UAT (simulator disabled by default; uses RTX 5050 CUDA + P6B bundle)
.\scripts\runtime\start-local.ps1 -Mode uat

# Check status or storage integrity
.\scripts\runtime\status-local.ps1 -Mode uat
.\scripts\runtime\check-storage-integrity.ps1 -Mode uat

# Graceful stop (preserves database volume, uploaded files, credentials, and logs)
.\scripts\runtime\stop-local.ps1 -Mode uat

# Optional isolated disposable smoke mode (now using short data\smoke_runtime\r\<8hex> root)
.\scripts\runtime\start-local.ps1 -Mode smoke
.\scripts\runtime\stop-local.ps1 -Mode smoke
```

Open `http://127.0.0.1:5173/` and select **`Research & Care Team`** (`/admin/login`) or **`Participant Portal`** (`/user/login`).

---

## 10. Final Verdict & GO/NO-GO

- **Personal Local Windows 11 UAT Recommendation:** **`GO`** (technical, UX, CSV parity, upload retry/idempotency, Windows `MAX_PATH`, live readiness parity, P6B RTX 5050 CUDA inference, provenance, doctor release gate, patient isolation, restart persistence, and storage integrity `53/53` all verified).
- **Non-Clinical / Regulatory Status:** Strictly a **non-clinical research prototype** — clinical validation and regulatory readiness are **not** established.
- **Next Step:** Independent verification by Codex / personal UAT by the Project Lead. **Work stopped per instructions — no commits, pushes, deployments, or P8 work started.**
