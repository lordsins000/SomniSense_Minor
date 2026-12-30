# Final Acceptance and GitHub Publication-Readiness Report

**Date:** `2026-12-30` (updated with final `428 / 26 / 31` publication classification and exact manifest link)  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Independence Baseline:** `C_DRIVE_INDEPENDENT_WITH_RESEARCH_DATA_LIMITATIONS`  
**Publication Manifest:** [`docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json`](../publication/GITHUB_PUBLICATION_MANIFEST.json)  
**Disclaimer:** `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY` — technical acceptance, diagnostics, and publication-readiness only; **not** clinical validation or regulatory clearance.

---

## 1. Executive Verdict

| Area | Verdict | Summary |
|---|---|---|
| Empty staging archive | **PASS** | Verified empty `2026-12-26` `.staging` dir (`0` entries, non-reparse) archived to `_preservation_backup/local_staging_archive_20261230/.staging` with `ARCHIVE_RECORD.json` (not deleted). |
| Persistent local runtime | **PASS** | Full start → stop → restart → stop verified on `127.0.0.1:5442` (`somnisense-local-pg19`, `somnisense_local_pgdata`, `25/25 V1–V25`, `29/29 FORCE RLS`, `103` policies, `NOBYPASSRLS`, CUDA `UP`, simulator `DISABLED`, identical `SYSID`/`VOL`/`PROBE_HASH` across restart). |
| T1 diagnostic logging | **PASS** | `GlobalExceptionHandler.handleUnexpected` now logs sanitized structured `ERROR` (`UNEXPECTED_HTTP_500`, opaque UUID `correlation_id`, `exception_class`, bounded `exception_frames` & `cause_chain` without messages/paths/PII). HTTP response stays generic `500 INTERNAL_ERROR`. Verified (`2/2` new tests + `8/8` security tests). |
| Historical T1 root cause | **INCONCLUSIVE** | `2026-12-28` disposable DB removed & no stack trace captured then. Live synthetic reproduction on matching 60 s WAV + 60-row relative SpO₂ CSV returned HTTP `201 Created`. |
| Git ignore rules | **PASS** | Added `/_preservation_backup/` and `/_transfer_staging/` to tracked `.gitignore:89-90`; verified via `git check-ignore -v`; zero tracked files inside either directory. |
| Git publication audit | **READY FOR REVIEW** | `lordsins000/SomniSense_Minor` returns HTTP `404` (intended visibility: `PRIVATE`). Original pending-file baseline: **`485`** (`INCLUDE: 428`, `EXCLUDE: 26`, `CONTINUE HOLD: 31`), plus `1` new publication metadata file ([`GITHUB_PUBLICATION_MANIFEST.json`](../publication/GITHUB_PUBLICATION_MANIFEST.json)) recorded separately (`486` total working-tree pending). Zero Git writes performed. |
| Professor demonstration guide | **COMPLETE** | [`docs/research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md`](../../research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md) created and indexed in `docs/README.md` with honest missing-trainer disclosures & `allow_pickle=False` commands. |
| Regression verification | **PASS** | Independence `6/6`, dependencies `13/13`, PowerShell AST `8/8`, backend diagnostics `2/2` + security `8/8`, live persistent `local` start/stop/restart all green. |
| Git state | **UNTOUCHED** | `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`, `STAGED=0`, `origin` unchanged (`lordsins000/somnisense-advanced.git`). |
| Protected resources | **PRESERVED** | All `6` running Compose/Postgres containers (`:5434`, `:8088`) healthy (`Up 2 hours`); `somnisense-uat-pg19`, `somnisense-stage5-live-postgres` (`:5435`), `somnisense-keycloak*` untouched. Zero `I:\` access. |

---

## 2. Empty `.staging` Preservation Archive

- **Source:** `data\local_runtime\app_storage\.staging`
- **Pre-move verification:** `Attributes=Directory`, `IsReparsePoint=False`, `CreatedUtc=ModifiedUtc=2026-12-26T11:25:34.8257019Z`, `CHILD_COUNT=0`, `DOTNET_ENTRIES=0`, only entry in `app_storage`.
- **Archived destination (preserved, not deleted):** `_preservation_backup/local_staging_archive_20261230/.staging` + `ARCHIVE_RECORD.json`.
- **Post-move verification:** `SOURCE_STILL_EXISTS=False`, `DEST_EXISTS=True`, `APP_STORAGE_REMAINING=0`.
- **Existing ACL recorded:** Inherited defaults (`LORD`: `FullControl`, `Administrators`: `FullControl`, `SYSTEM`: `FullControl`, `CodexSandboxUsers` / sandbox SID: `ReadAndExecute, Synchronize`).

---

## 3. Persistent Local-Mode Lifecycle Test Evidence

- **Start 1 (`local-20261230-095859-9ce6af`):**
  - Container: `somnisense-local-pg19` at `127.0.0.1:5442/somnisense_local_db`
  - Volume: `somnisense_local_pgdata` (`CreatedAt=2026-12-30T09:59:00Z`, `/var/lib/docker/volumes/somnisense_local_pgdata/_data`)
  - PostgreSQL `system_identifier`: `7725034441150070829`
  - Migrations: **`25/25`** (`V1`–`V25` applied; SQL `max(version)` lexicographically `'9'`, count `25`)
  - Security: **`29/29 FORCE RLS`**, **`103` policies** in `public`, `somnisense_app` = `false:false` (`NOSUPERUSER`, `NOBYPASSRLS`)
  - Ownership marker (`.somnisense-storage-owner.json`): `mode=persistent-local`, `dbName=somnisense_local_db`, `containerName=somnisense-local-pg19`, `volumeName=somnisense_local_pgdata`
  - Services: Inference `:8090` `UP`/`readiness=UP` (`cuda`, `NVIDIA GeForce RTX 5050 Laptop GPU`, `torch 2.11.0+cu128`, `bundleVerified=true`, `27` artifacts); Backend `:8081` `UP`/`readiness=UP`; Frontend `:5173` `reachable=true`/`proxyHealth=UP`; Simulator **`DISABLED`**; `secretAclOk=true`
  - Synthetic probe SHA-256: `92becda698a26aef3e30a58e8bdf4d2850a735158ac26ac866f6808b67f4d7c1`
  - *(Note: low physical RAM warning `1.5 GiB` free / `14.63 GiB` pagefile free logged safely without terminating any user app.)*
- **Stop 1:** All processes stopped `GRACEFUL`; `CONTAINER_STATE=exited`, `VOLUME_EXISTS=True`, `PROBE_EXISTS=True`, ephemeral secrets cleaned.
- **Restart (`local-20261230-100039-c45bb9`):** Reused existing `somnisense-local-pg19` container; `PERSISTENCE_MATCH`: **`VOL=True SYSID=True HASH=True MIG=True`** (`POLICIES_2=103`, `PROBE_HASH_2=92becda698a26aef3e30a58e8bdf4d2850a735158ac26ac866f6808b67f4d7c1`). Synthetic probe removed (`PROBE_CLEANED=True`).
- **Stop 2 (final):** All processes stopped `GRACEFUL`; `FINAL_LOCAL_CONTAINER_STATE=exited`, `FINAL_VOLUME_EXISTS=True`.

---

## 4. Sanitized T1 Exception Diagnostics & Historical QC Status

- **Code updated:** [`backend/src/main/java/com/somnisense/advanced/web/GlobalExceptionHandler.java`](../../../backend/src/main/java/com/somnisense/advanced/web/GlobalExceptionHandler.java)
  - Follows `TelemetryLog` / `RequestCorrelation` flat structured SLF4J conventions (no duplicate `correlation_id` JSON key when MDC already holds it).
  - Logs `service="backend"`, `event="UNEXPECTED_HTTP_500"`, validated opaque UUID `correlation_id`, `outcome="error"`, `error_code="INTERNAL_ERROR"`, `exception_class`, top `8` `class#method:line` frames (`exception_frames`), and up to `4` nested causes (`cause_chain`, top `4` frames each).
  - Strictly **omits** exception messages, file names/host paths, headers, request bodies, tokens, credentials, and patient identifiers. HTTP response remains unchanged (`500 INTERNAL_ERROR`, `"An unexpected internal error occurred."`).
- **New test:** [`backend/src/test/java/com/somnisense/advanced/GlobalExceptionHandlerDiagnosticsTest.java`](../../../backend/src/test/java/com/somnisense/advanced/GlobalExceptionHandlerDiagnosticsTest.java) (`2/2 PASS`): verifies correlation propagation, generated UUID fallback, exception class + nested cause + bounded frames, generic HTTP response, and **absence** of outer/cause secret sentinels & `.java` filenames.
- **Historical `2026-12-28` T1 HTTP `500`:** Remains **`INCONCLUSIVE`** (disposable DB removed, no stack trace logged on `2026-12-28`). Earlier live synthetic smoke repro (`smoke-20261230-083420-e8687a`) returned HTTP **`201 Created`** (`phase6b_qc_24_v1`, `validAudioPct: 100.0`, `validSpo2Pct: 100.0`, FastAPI `200 OK` in `61 ms`).

---

## 5. Tracked `.gitignore` Corrections & GitHub Readiness

- Added lines `89`–`90` to [`.gitignore`](../../../.gitignore):
  - `/_preservation_backup/`
  - `/_transfer_staging/`
- Verified via `git check-ignore -v`: both directories and nested paths match `.gitignore:89` and `.gitignore:90`.
- Verified `git ls-files -- _preservation_backup _transfer_staging`: **`0` tracked files**.
- Existing `.git/info/exclude` left untouched.
- **GitHub target repository:** `lordsins000/SomniSense_Minor` → still **HTTP `404`** (not created). Local `origin` unchanged (`lordsins000/somnisense-advanced.git` — **DO NOT PUSH**).

---

## 6. Professor's ML Training & Dataset Demonstration Package

- **Guide location:** [`docs/research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md`](../../research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md) (indexed in [`docs/README.md`](../../README.md)).
- Covers: pipeline Mermaid diagram; verified `UCDDB` 14-channel EDF/REC headers (`pyedflib`) & `OSASUD` NPZ schema (`allow_pickle=False`, `961,357` rows); full `src/somnisense_advanced/` & `inference_service/` code walkthrough; `phase4b`–`phase6b` artifacts (`75` files); frozen `P4B-02` & `P6B` metrics (`4/31` ≤ 10 FA/hr honest attainment); explicit missing training-pipeline components; copy-paste read-only demo commands; and a 15-minute faculty walkthrough sequence.
- **Academic honesty preserved:** Explicitly distinguishes saved checkpoints/OOF arrays from missing top-level PyTorch training CLI runners and unlocalized raw training cohorts.

---

## 7. Exact Proposed Git Exclusion Manifest (`26` original baseline files)

| Status | Path | Category | Reason |
|---|---|---|---|
| `UNTRACKED` | `.kilo/agents/data.md` | `GENERATED_OR_TEMP` | Local IDE/agent configuration; exclude from repository. |
| `UNTRACKED` | `.vscode/settings.json` | `GENERATED_OR_TEMP` | Local IDE/agent configuration; exclude from repository. |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint.zip` | `SUPERSEDED_DRAFT` | Superseded early draft ZIP (24 min older than SOMNISENSE_RELEASE_1_FIGMA_HANDOFF.zip); markdown source already in docs/engineering/figma/release-1-blueprint/. |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_21_48 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_07 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_10 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_13 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_17 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_23 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_29 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_33 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_37 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_43 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_47 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_50 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_54 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_22_57 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_23_00 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_23_04 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/engineering/verification/ChatGPT Image Dec 26, 2026, 06_23_07 PM.webp` | `RAW_PRE_REDESIGN_IMAGE` | Informal pre-redesign user-supplied WEBP input superseded by final_closure screenshots (includes 2 duplicate pairs). |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_01_portal_entry_desktop.png` | `EXACT_DUPLICATE_IMAGE` | Byte-identical duplicate of corresponding docs/quality_assurance/screenshots/final_closure/final_01_portal_entry_*.png. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_01_portal_entry_mobile.png` | `EXACT_DUPLICATE_IMAGE` | Byte-identical duplicate of corresponding docs/quality_assurance/screenshots/final_closure/final_01_portal_entry_*.png. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_01_portal_entry_tablet.png` | `EXACT_DUPLICATE_IMAGE` | Byte-identical duplicate of corresponding docs/quality_assurance/screenshots/final_closure/final_01_portal_entry_*.png. |
| `UNTRACKED` | `r7_cycle1_evidence.json` | `LOCAL_RUNTIME_DUMP` | Obsolete local R7 root dump containing workstation-specific absolute paths (.gemini / SOMNISENSE_ADVANCED_R7_WT). |
| `UNTRACKED` | `r7_cycle1_status.json` | `LOCAL_RUNTIME_DUMP` | Obsolete local R7 root dump containing workstation-specific absolute paths (.gemini / SOMNISENSE_ADVANCED_R7_WT). |
| `UNTRACKED` | `r7_cycle2_status.json` | `LOCAL_RUNTIME_DUMP` | Obsolete local R7 root dump containing workstation-specific absolute paths (.gemini / SOMNISENSE_ADVANCED_R7_WT). |

*(Also excluded by tracked `.gitignore`: `/data/`, `/_preservation_backup/`, `/_transfer_staging/`, `.env`, `*.log`, `node_modules/`, `.venv/`, `backend/target/`, `src/somnisense_advanced.egg-info/`, `.pytest_cache/`, and `.github/modernize/` via nested `.gitignore`.)*

---

## 8. Exact `CONTINUE HOLD` Manifest (`31` original baseline files)

| Status | Path | Category | Reason |
|---|---|---|---|
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_02_researcher_dashboard.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_03_recordings_list.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_04_recording_detail_desktop.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_04_recording_detail_mobile.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_04_recording_detail_tablet.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_05_doctor_queue.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_06_doctor_study_review.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_07_admin_governance.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_08_ml_research.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_09_patient_home_desktop.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_09_patient_home_mobile.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_10_patient_reports_desktop.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_inference_v2_ready.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_signal_quality_v2_ready.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_study_uploaded_ready.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/after_upload_matrix_validation.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_01_portal_entry_desktop.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_01_portal_entry_mobile.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_01_portal_entry_tablet.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_02_researcher_dashboard.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_03_recordings_list.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_04_recording_detail_desktop.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_04_recording_detail_mobile.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_04_recording_detail_tablet.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_05_doctor_queue.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_06_doctor_study_review.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_07_admin_governance.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_08_ml_research.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_09_patient_home_desktop.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_09_patient_home_mobile.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |
| `UNTRACKED` | `docs/quality_assurance/screenshots/ux_redesign/before_10_patient_reports_desktop.png` | `OPTIONAL_UX_HISTORY_SCREENSHOT` | Non-duplicate historical before/after UX redesign screenshot; optional for private repo history, not required for onboarding. |

---

## 9. Exact Proposed Git Inclusion Manifest (`428` original baseline files)

*(Exact per-file sizes and SHA-256 digests are recorded in [`docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json`](../publication/GITHUB_PUBLICATION_MANIFEST.json). The manifest itself is recorded separately as publication metadata, reconciling `485` original pending baseline + `1` new manifest = `486` total working-tree pending entries.)*

#### APPLICATION_SOURCE (`117` files)

| Status | Path |
|---|---|
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/config/AppProperties.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/config/InferenceClientConfig.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/AssetMappingDecisionEntity.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/ClinicalReportEntity.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/ClinicalReviewEventEntity.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/DomainEnums.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/PatientEntity.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/PredictionRunAssetInputEntity.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/PredictionRunEntity.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/RecordingSessionEntity.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/StudyAssetVersionEntity.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/domain/WorkflowNotificationEntity.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/AssetMappingDecisionRepository.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/ClinicalReportRepository.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/ClinicalReviewEventRepository.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/PatientRepository.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/PatientUserLinkRepository.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/PredictionRunAssetInputRepository.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/PredictionRunRepository.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/RecordingSessionRepository.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/SessionReviewerAssignmentRepository.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/StudyAssetVersionRepository.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/repository/WorkflowNotificationRepository.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/security/DbExecutionContext.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/security/JdbcOidcSessionRegistry.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/security/SessionAccessGuard.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/security/SessionRevocationService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/security/StreamUploadAuthorizationFilter.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/AuthoritativeAssetResolver.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/ClinicalReportPdfGenerator.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/ClinicalReportService.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/ClinicalWorkflowService.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/ClinicalWorkflowStateMachine.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/DurableInferenceQueueService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/FastApiInferenceClient.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/ModelRuntimeReadinessService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/PatientPortalSummaryService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/PatientRegistryService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/RecordingFinalizationService.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/RecordingInspectorService.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/RunProvenanceService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/SessionService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/service/StreamValidator.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/StudyAssetService.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/StudyReadinessService.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/service/WorkflowNotificationService.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/storage/LocalFilesystemBlobStorageAdapter.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/ApiDtos.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/ApiExceptions.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/web/ClinicalWorkflowController.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/GlobalExceptionHandler.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/GovernanceAdminController.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/web/NotificationController.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/web/P2Dtos.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/web/P3Dtos.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/web/P4Dtos.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/PatientController.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/PatientPortalController.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java` |
| `MODIFIED_TRACKED` | `backend/src/main/java/com/somnisense/advanced/web/SessionController.java` |
| `UNTRACKED` | `backend/src/main/java/com/somnisense/advanced/web/StudyAssetController.java` |
| `MODIFIED_TRACKED` | `backend/src/main/resources/application-local.yml` |
| `MODIFIED_TRACKED` | `backend/src/main/resources/application.yml` |
| `MODIFIED_TRACKED` | `frontend/src/app/routes.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/auth/SessionStatusControl.tsx` |
| `UNTRACKED` | `frontend/src/components/clinical/NotificationBellMenu.tsx` |
| `UNTRACKED` | `frontend/src/components/clinical/WorkflowStatusBadge.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/layout/NonClinicalBanner.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/layout/SidebarNav.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/layout/TopHeader.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/patients/PatientProfileAndConsentPanel.tsx` |
| `UNTRACKED` | `frontend/src/components/portal/PatientReleasedReportsSection.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/portal/PatientSummarySection.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/quality/QualityEligibilityCard.tsx` |
| `UNTRACKED` | `frontend/src/components/recordings/AssetVersionHistoryCard.tsx` |
| `UNTRACKED` | `frontend/src/components/recordings/GuidedMappingModal.tsx` |
| `UNTRACKED` | `frontend/src/components/recordings/MultiFileUploadPanel.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/components/recordings/ReviewerAssignmentsCard.tsx` |
| `UNTRACKED` | `frontend/src/components/recordings/StudyReadinessPanel.tsx` |
| `UNTRACKED` | `frontend/src/components/recordings/StudyWorkflowStepper.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/config/navigation.ts` |
| `UNTRACKED` | `frontend/src/hooks/useClinicalWorkflow.ts` |
| `MODIFIED_TRACKED` | `frontend/src/hooks/useRunsQuery.ts` |
| `UNTRACKED` | `frontend/src/hooks/useStudyAssets.ts` |
| `MODIFIED_TRACKED` | `frontend/src/lib/api/client.ts` |
| `UNTRACKED` | `frontend/src/lib/api/p2Client.ts` |
| `UNTRACKED` | `frontend/src/lib/api/p4Client.ts` |
| `MODIFIED_TRACKED` | `frontend/src/lib/auth/AuthProvider.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/lib/auth/authAdapter.ts` |
| `MODIFIED_TRACKED` | `frontend/src/lib/inference/inferenceDomain.ts` |
| `MODIFIED_TRACKED` | `frontend/src/lib/quality/qualityDomain.ts` |
| `MODIFIED_TRACKED` | `frontend/src/lib/query/queryKeys.ts` |
| `UNTRACKED` | `frontend/src/lib/recordings/fileInspector.ts` |
| `MODIFIED_TRACKED` | `frontend/src/pages/OverviewPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/PortalEntryPage.tsx` |
| `UNTRACKED` | `frontend/src/pages/clinical/ClinicalReviewQueuePage.tsx` |
| `UNTRACKED` | `frontend/src/pages/clinical/ClinicalStudyReviewPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/inference/InferenceRunsPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/lazyPages.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/patients/PatientRegistryPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/portal/PatientPortalPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/quality/SignalQualityPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/recordings/RecordingDetailPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/recordings/RecordingsPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/pages/research/ResearchPage.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/styles/index.css` |
| `MODIFIED_TRACKED` | `frontend/src/styles/tokens.css` |
| `MODIFIED_TRACKED` | `frontend/src/types/api/index.ts` |
| `UNTRACKED` | `frontend/src/types/api/p2.ts` |
| `UNTRACKED` | `frontend/src/types/api/p4.ts` |
| `MODIFIED_TRACKED` | `inference_service/scripts/build_runtime_bundle.py` |
| `MODIFIED_TRACKED` | `inference_service/somnisense_inference/inference_engine.py` |
| `MODIFIED_TRACKED` | `inference_service/somnisense_inference/quality_audit.py` |
| `MODIFIED_TRACKED` | `src/somnisense_advanced/data/readers/apsaa.py` |
| `UNTRACKED` | `src/somnisense_advanced/paths.py` |

#### APPROVED_FIGMA_HANDOFF (`1` files)

| Status | Path |
|---|---|
| `UNTRACKED` | `docs/engineering/figma/SOMNISENSE_RELEASE_1_FIGMA_HANDOFF.zip` |

#### AUTHORITATIVE_SPEC (`2` files)

| Status | Path |
|---|---|
| `UNTRACKED` | `_project_spec/SOMNISENSE_ADVANCED_PHASE0_HANDOFF_AND_SPECIFICATION.zip` |
| `UNTRACKED` | `_project_spec/SOMNISENSE_PHASE1_ENGINEERING_EXECUTION_PLAN.md` |

#### BOOTSTRAP_RUNTIME_SCRIPTS (`10` files)

| Status | Path |
|---|---|
| `UNTRACKED` | `scripts/bootstrap/check-prerequisites.ps1` |
| `UNTRACKED` | `scripts/bootstrap/setup-project.ps1` |
| `UNTRACKED` | `scripts/bootstrap/verify-dependencies.ps1` |
| `MODIFIED_TRACKED` | `scripts/runtime/RuntimeCommon.psm1` |
| `UNTRACKED` | `scripts/runtime/check-project-independence.ps1` |
| `UNTRACKED` | `scripts/runtime/check-storage-integrity.ps1` |
| `UNTRACKED` | `scripts/runtime/reset-uat.ps1` |
| `MODIFIED_TRACKED` | `scripts/runtime/start-local.ps1` |
| `MODIFIED_TRACKED` | `scripts/runtime/status-local.ps1` |
| `MODIFIED_TRACKED` | `scripts/runtime/stop-local.ps1` |

#### CONFIGURATION (`2` files)

| Status | Path |
|---|---|
| `MODIFIED_TRACKED` | `.env.example` |
| `MODIFIED_TRACKED` | `.gitignore` |

#### DATABASE_MIGRATIONS (`11` files)

| Status | Path |
|---|---|
| `UNTRACKED` | `backend/src/main/resources/db/migration/V15__p13_identity_rbac_patient_domain.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V16__p13_closeout_least_privilege_rls.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V17__p2_study_metadata_versioning_and_upload.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V18__p2_hardening_triggers_and_constraints.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V19__p2_closeout_asset_immutability_hardening.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V20__p3_asset_to_inference_bridge_and_provenance.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V21__p4_clinical_workflow_reporting_and_notifications.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V22__p4_hardening_patient_pdf_and_rls_guards.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V23__p6_clinical_integrity_and_composite_fk_hardening.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V24__p7_release_notification_linked_patient_subject.sql` |
| `UNTRACKED` | `backend/src/main/resources/db/migration/V25__p7_release_recipient_least_privilege_hardening.sql` |

#### DOCUMENTATION (`218` files)

| Status | Path |
|---|---|
| `UNTRACKED` | `AGENTS.md` |
| `UNTRACKED` | `AUDIT_REPORT.md` |
| `MODIFIED_TRACKED` | `README.md` |
| `UNTRACKED` | `docs/README.md` |
| `UNTRACKED` | `docs/academic/A1_DEMONSTRATION_AND_DELIVERY_PLAN.md` |
| `UNTRACKED` | `docs/architecture/DATABASE_SCHEMA_REFERENCE.md` |
| `UNTRACKED` | `docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md` |
| `UNTRACKED` | `docs/architecture/database/DATABASE_RELATIONSHIP_MAP.md` |
| `UNTRACKED` | `docs/architecture/database/README.md` |
| `UNTRACKED` | `docs/architecture/database/SOMNISENSE_SCHEMA_V1_V25.sql` |
| `UNTRACKED` | `docs/architecture/database/schema_inventory_v1_v25.json` |
| `UNTRACKED` | `docs/datasets/PHASE_3A_ACQUISITION_INVENTORY_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3A_DATASET_AUDIT_PROTOCOL.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3B_COHORT_COMPLETENESS_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3B_SCIENCEDB_METADATA_AUDIT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3C_ANNOTATION_HARMONISATION.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3C_READER_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3C_SYNCHRONISATION_FINDINGS.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3D_ANNOTATION_VALIDATION_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3D_FULL_COHORT_ALIGNMENT_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3D_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3E_ABSOLUTE_AUDIO_PSG_ALIGNMENT_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3E_ALIGNMENT_ELIGIBILITY_MATRIX.md` |
| `UNTRACKED` | `docs/datasets/PHASE_3E_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/datasets/PHASE_4A_DATA_QUALITY_AND_COHORT_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_4A_FEATURE_ENGINEERING_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_4A_PREPROCESSING_PROTOCOL.md` |
| `UNTRACKED` | `docs/datasets/PHASE_4A_TARGET_DEFINITION_AND_WINDOW_POLICY.md` |
| `UNTRACKED` | `docs/datasets/PHASE_4B_CAUSAL_SEQUENCE_PREPROCESSING_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_APSAA_AUDIT_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_EXTERNAL_DATASET_MASTER_AUDIT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_LABEL_HARMONIZATION_MATRIX.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_OSASUD_SAFETY_AND_SCHEMA_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_PSG_IPA_AUDIT_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_SLPDB_AUDIT_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5A_UCDDB_AUDIT_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B01_ANNOTATION_HARMONIZATION_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B01_APSAA_READER_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B01_CAUSAL_RESAMPLING_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B01_SIGNAL_COMPATIBILITY_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B01_SYNCHRONIZATION_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B02_ANNOTATION_ROBUSTNESS_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B02_OSASUD_CONTROLLED_SCHEMA_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B02_PSG_IPA_INTERSCORER_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5B02_RESAMPLING_SENSITIVITY_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5C_AUDIO_DATA_AVAILABILITY_AND_SYNC_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5C_AUDIO_FEATURE_AND_QUALITY_REPORT.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5C_CAUSAL_AUDIO_PREPROCESSING_SPEC.md` |
| `UNTRACKED` | `docs/datasets/PHASE_5C_SCIENCEDB_AUDIO_EXPLORATORY_REPORT.md` |
| `MODIFIED_TRACKED` | `docs/deployment/LOCAL_RUNTIME_QUICKSTART.md` |
| `UNTRACKED` | `docs/engineering/ADR_001_ARCHITECTURE_RECONCILIATION.md` |
| `UNTRACKED` | `docs/engineering/API_AND_DATA_CONTRACT_PLAN.md` |
| `UNTRACKED` | `docs/engineering/BACKEND_IMPLEMENTATION_PLAN.md` |
| `UNTRACKED` | `docs/engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md` |
| `UNTRACKED` | `docs/engineering/DATABASE_DESIGN_AND_MIGRATION_PLAN.md` |
| `UNTRACKED` | `docs/engineering/DEVELOPER_HANDOFF_GUIDE.md` |
| `UNTRACKED` | `docs/engineering/ENGINEERING_BASELINE_AUDIT.md` |
| `UNTRACKED` | `docs/engineering/ENGINEERING_MILESTONE_AND_ACCEPTANCE_PLAN.md` |
| `UNTRACKED` | `docs/engineering/FRONTEND_IMPLEMENTATION_PLAN.md` |
| `MODIFIED_TRACKED` | `docs/engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md` |
| `MODIFIED_TRACKED` | `docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md` |
| `UNTRACKED` | `docs/engineering/M1B2_VERIFICATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/M1B_FASTAPI_SERVICE_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/M1B_MODEL_VALIDATION_PROTOCOL.md` |
| `UNTRACKED` | `docs/engineering/M1B_RUNTIME_BUNDLE_QUALIFICATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/M1B_RUNTIME_BUNDLE_SPECIFICATION.md` |
| `UNTRACKED` | `docs/engineering/M6_A_ARTIFACT_RECONCILIATION_DESIGN.md` |
| `UNTRACKED` | `docs/engineering/M6_A_RECONCILIATION_DRY_RUN_QUALIFICATION.md` |
| `UNTRACKED` | `docs/engineering/RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md` |
| `UNTRACKED` | `docs/engineering/SOMNISENSE_ADVANCED_FINAL_PROJECT_HANDOFF.md` |
| `UNTRACKED` | `docs/engineering/VIRTUAL_SIMULATOR_IMPLEMENTATION_PLAN.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_BACKEND_TRACEABILITY_MATRIX.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_DESIGN_SYSTEM_SPEC.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_FIELD_AND_COMPONENT_CATALOG.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_INTERACTION_AND_STATE_SPECIFICATION.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_READY_TO_DESIGN_CHECKLIST.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_RELEASE_1_SITEMAP.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_REPORT_AND_PDF_DESIGN_SPEC.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_ROLE_BASED_WORKFLOW_MAP.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_SCREEN_BY_SCREEN_BLUEPRINT.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/FIGMA_UNRESOLVED_QUESTIONS_AND_BLOCKERS.md` |
| `UNTRACKED` | `docs/engineering/figma/release-1-blueprint/SOURCE_VERIFICATION_AND_FINAL_QA_REPORT.md` |
| `UNTRACKED` | `docs/engineering/independence/DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/independence/EXTERNAL_PATH_AND_DEPENDENCY_AUDIT.md` |
| `UNTRACKED` | `docs/engineering/independence/FINAL_ACCEPTANCE_AND_PUBLICATION_READINESS_REPORT.md` |
| `UNTRACKED` | `docs/engineering/independence/FINAL_INDEPENDENT_VERIFICATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/independence/GITHUB_ARTIFACT_PROVISIONING_GUIDE.md` |
| `UNTRACKED` | `docs/engineering/independence/I_TO_C_ASSET_TRANSFER_LOG.md` |
| `UNTRACKED` | `docs/engineering/independence/LOCAL_BOOTSTRAP_AND_REPRODUCIBILITY_GUIDE.md` |
| `UNTRACKED` | `docs/engineering/independence/ML_TRAINING_AND_VALIDATION_INVENTORY.md` |
| `UNTRACKED` | `docs/engineering/independence/P6B_LOCAL_ASSET_VERIFICATION.md` |
| `UNTRACKED` | `docs/engineering/independence/PERSISTENT_LOCAL_RUNTIME_GUIDE.md` |
| `UNTRACKED` | `docs/engineering/independence/PROJECT_DIRECTORY_INDEPENDENCE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/independence/path_dependency_inventory.json` |
| `UNTRACKED` | `docs/engineering/independence/project_asset_manifest.json` |
| `UNTRACKED` | `docs/engineering/verification/CONSOLIDATED_PRE_UAT_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/DOCUMENTATION_ORGANIZATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/FINAL_INDEPENDENT_FINDINGS_CLOSURE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/FINAL_UX_INGESTION_AND_P6B_ACCEPTANCE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/LOCAL_ENVIRONMENT_PREPARATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P3.5_ENVIRONMENT_REMEDIATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P4_IMPLEMENTATION_AND_VERIFICATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P5_FULL_APPLICATION_INTEGRATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P6B_AUTONOMOUS_RECOVERY_AND_RUNTIME_ACCEPTANCE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P6_SECURITY_RELIABILITY_HARDENING_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P7_DEFECT_REMEDIATION_AND_TEST_ALIGNMENT_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P7_EXTERNAL_DEPENDENCY_ACCEPTANCE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P7_FULL_SYSTEM_VERIFICATION_AND_RELEASE_1_ACCEPTANCE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/P7_RELEASE_1_BLOCKER_CLOSURE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/RELEASE_1_FINAL_TECHNICAL_ACCEPTANCE_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/UX_AND_DATA_INGESTION_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/multi_patient_concurrency/2026-12-28-run-01/FAILURE_AND_LIMITATION_REGISTER.md` |
| `UNTRACKED` | `docs/engineering/verification/multi_patient_concurrency/2026-12-28-run-01/MULTI_PATIENT_CONCURRENCY_REPORT.md` |
| `UNTRACKED` | `docs/engineering/verification/multi_patient_concurrency/2026-12-28-run-01/concurrency_results.json` |
| `UNTRACKED` | `docs/engineering/verification/multi_patient_concurrency/2026-12-28-run-01/resource_metrics.csv` |
| `UNTRACKED` | `docs/engineering/verification/quality_check_500/2026-12-28-readonly-investigation/QUALITY_CHECK_500_ROOT_CAUSE_REPORT.md` |
| `UNTRACKED` | `docs/milestones/frontend/M1_D2_RECORDING_MANAGEMENT_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/frontend/M1_D3_SIMULATOR_UI_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/frontend/M1_D4_QUALITY_AND_INFERENCE_UI_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/frontend/M1_D5_EVENT_ANALYSIS_TIMELINE_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/frontend/M1_E_FRONTEND_QUALIFICATION_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/A0_RECONCILIATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M1_F1_ENVIRONMENT_READINESS_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M1_F2_DATABASE_BACKEND_BRINGUP_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M1_F3_FRONTEND_GATEWAY_INTEGRATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M1_F4_SIMULATOR_LIVE_INTEGRATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M1_F5_QUALITY_AND_INFERENCE_LIVE_INTEGRATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M1_F6_COMPLETE_RESEARCHER_WORKFLOW_E2E_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M1_F7_FINAL_SYSTEM_QUALIFICATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_DOCUMENTATION_SYNCHRONIZATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5A_INFRASTRUCTURE_BRINGUP_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5B_AUTHENTICATION_RBAC_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5C_PATIENT_REGISTRY_PORTAL_E2E_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5D_FULL_INFERENCE_E2E_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5E_RESILIENCE_FAILURE_TEST_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5_ENVIRONMENT_PREFLIGHT.md` |
| `UNTRACKED` | `docs/milestones/integration/M5_STAGE5_ISOLATED_DATABASE_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M2_A_PYTHON_ENVIRONMENT_REPRODUCIBILITY_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M2_B_PORTABLE_CONFIGURATION_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M2_C_DEVELOPER_DOCUMENTATION_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M2_D_SECURITY_AND_GOVERNANCE_UI_FINAL_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M2_G1_REPRODUCIBILITY_AND_PLATFORM_READINESS_AUDIT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_A_IDENTITY_TENANT_LIFECYCLE_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_B_G1_OIDC_PROVIDER_SELECTION_BFF_ARCHITECTURE_READINESS.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_B_G2_IDENTITY_DEPLOYMENT_ARCHITECTURE.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_B_G2_OIDC_PROVIDER_DECISION.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_B_OIDC_BFF_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_CANONICAL_CUTOVER_PREFLIGHT_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_CANONICAL_V12_CUTOVER_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_G1_IMPLEMENTATION_READINESS_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_G1_RLS_TENANT_CONTEXT_ARCHITECTURE.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_G1_RLS_THREAT_MODEL_AND_SECURITY_ACCEPTANCE_MATRIX.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_G1_SCHEMA_POLICY_COVERAGE_MATRIX.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_I1_BACKUP_RESTORE_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_I2_FAILURE_DIAGNOSIS_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_I2_V12_RLS_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_I3_SPRING_BOOT_RLS_INTEGRATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_C_PRE_CUTOVER_READINESS_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_G1_IDENTITY_AND_TENANT_ISOLATION_ARCHITECTURE.md` |
| `UNTRACKED` | `docs/milestones/platform/M3_G1_THREAT_MODEL_AND_SECURITY_ACCEPTANCE_MATRIX.md` |
| `UNTRACKED` | `docs/milestones/platform/M4_ADMIN_GOVERNANCE_IMPLEMENTATION_REPORT.md` |
| `UNTRACKED` | `docs/milestones/platform/M4_QUALITY_GATE_REVIEW_REPORT.md` |
| `UNTRACKED` | `docs/planning/PHASE_6B_RESEARCH_CHARTER_AND_PLAN.md` |
| `UNTRACKED` | `docs/project-management/DOCUMENTATION_ORGANIZATION_REPORT.md` |
| `MODIFIED_TRACKED` | `docs/research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md` |
| `UNTRACKED` | `docs/research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md` |
| `UNTRACKED` | `docs/research/PHASE_3A_EXPERIMENTAL_DESIGN.md` |
| `UNTRACKED` | `docs/research/PHASE_3D_ANNOTATION_INTERPRETATION_ERRATUM.md` |
| `UNTRACKED` | `docs/research/PHASE_4A1_BASELINE_CLOSEOUT_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4A1_CAUSALITY_VERIFICATION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4A1_PAIRED_STATISTICAL_COMPARISON.md` |
| `UNTRACKED` | `docs/research/PHASE_4A_BASELINE_EXPERIMENT_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4A_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_4A_VALIDATION_AND_STATISTICAL_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B1_INFERENCE_BENCHMARK_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B1_RELEASE_AUDIT_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B1_RELEASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_4B1_REPRODUCIBILITY_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B1_SIGNAL_AND_TIMING_AUDIT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_01_CNN_EXPERIMENT_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_EXTERNAL_COHORT_VALIDATION_PLAN.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_FALSE_ALARM_AND_EVENT_LOCALIZATION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_MODEL_COMPARISON_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_TEMPORAL_MODEL_EXPERIMENTAL_DESIGN.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_TEMPORAL_TARGET_CONTRACT.md` |
| `UNTRACKED` | `docs/research/PHASE_4B_VALIDATION_AND_STATISTICAL_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5B01_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_5B01_ZERO_SHOT_VALIDATION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5B02_FALSE_ALARM_OPERATING_POINT_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5B02_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_5B02_TARGET_DOMAIN_ADAPTATION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5B02_ZERO_SHOT_CALIBRATION_AUDIT.md` |
| `UNTRACKED` | `docs/research/PHASE_5C_APSAA_RESPIRATORY_AUDIO_BASELINE_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5C_APSAA_SNORE_BASELINE_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5C_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_5C_PHYSIOLOGY_COMPARISON_AND_COMPLEMENTARITY_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_ALARM_BUDGET_AND_ROBUSTNESS_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_CAUSALITY_AND_SYNCHRONIZATION_AUDIT.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_FUSION_ARCHITECTURE_AND_DATAFLOW.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_LATE_FUSION_BASELINE_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_MULTIMODAL_RESEARCH_PROTOCOL.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_NESTED_PATIENT_SPLIT_AND_LEAKAGE_AUDIT.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_PAIRED_STATISTICAL_COMPARISON.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_5D_QUALITY_AWARE_FUSION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_AUDIO_CLIPPING_AND_QUALITY_SAFETY_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_BOUNDARY_PRESERVING_FUSION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_BOUNDED_GATE_DESIGN_AND_VERIFICATION.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_CAUSALITY_AND_SYNCHRONIZATION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_CROSS_COHORT_ACOUSTIC_ROBUSTNESS_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_MISSING_MODALITY_AND_DEGRADATION_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_PAIRED_STATISTICAL_COMPARISON.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_PATIENT_OPERATING_POINT_REPORT.md` |
| `UNTRACKED` | `docs/research/PHASE_6A_PHASE_GATE_DECISION.md` |
| `UNTRACKED` | `docs/research/PHASE_6B_FINAL_RESEARCH_REPORT.md` |

#### FINAL_CLOSURE_EVIDENCE (`18` files)

| Status | Path |
|---|---|
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_01_portal_entry_desktop.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_01_portal_entry_mobile.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_01_portal_entry_tablet.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_02_researcher_dashboard.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_03_recordings_list.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_04_study_workspace_mobile.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_04_study_workspace_tablet.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_04_study_workspace_uploaded.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_05_doctor_queue.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_06_doctor_study_review.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_07_admin_governance.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_08_ml_research.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_09_patient_home_desktop.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_09_patient_home_mobile.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_10_patient_reports_desktop.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_inference_completed.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_signal_quality_passed.png` |
| `UNTRACKED` | `docs/quality_assurance/screenshots/final_closure/final_upload_invalid_matrix.png` |

#### TESTS (`49` files)

| Status | Path |
|---|---|
| `UNTRACKED` | `backend/src/test/java/com/somnisense/advanced/CsvAndReadinessReconciliationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/FilesystemBlobStorageContractTest.java` |
| `UNTRACKED` | `backend/src/test/java/com/somnisense/advanced/GlobalExceptionHandlerDiagnosticsTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M1B2InferenceIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M1C4EndToEndWorkflowIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M1C5HardeningIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M3AIdentityTenantLifecycleIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M3CRlsSpringIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M4AdminGovernanceIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M5PatientBackendUnitTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M5PatientPortalAdversarialIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M5PatientPortalBackendIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M5PatientPortalPoolSizeOneIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M5Stage3BDurableQueueIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/M5Stage3CGpuLeaseIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/P0New9TenantDrainCoalescingIntegrationTest.java` |
| `UNTRACKED` | `backend/src/test/java/com/somnisense/advanced/P13IdentityRbacAndPatientDomainTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/P1ContractRemediationIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/P2QcStage2QualificationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/P2QdRecoveryAndFencingIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/P2QeConsolidatedIntegrationFailureTest.java` |
| `UNTRACKED` | `backend/src/test/java/com/somnisense/advanced/P2StudyUploadAndVersioningTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/P2V14DurableRetrySchedulingIntegrationTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/P2V14MigrationAndUpgradeTest.java` |
| `UNTRACKED` | `backend/src/test/java/com/somnisense/advanced/P3AssetToInferenceBridgeTest.java` |
| `UNTRACKED` | `backend/src/test/java/com/somnisense/advanced/P4ClinicalWorkflowAndReportingTest.java` |
| `UNTRACKED` | `backend/src/test/java/com/somnisense/advanced/P6SecurityReliabilityHardeningTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/WorkstreamEAndIRecoverySecurityTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/service/InferenceRetryPolicyTest.java` |
| `MODIFIED_TRACKED` | `backend/src/test/java/com/somnisense/advanced/storage/AtomicFilesystemPromotionTest.java` |
| `MODIFIED_TRACKED` | `frontend/src/test/accessibilityAndBoundaries.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/accessibilityAxe.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/appShellAndRouting.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/eventAnalysisWorkflow.test.tsx` |
| `UNTRACKED` | `frontend/src/test/fileInspector.test.ts` |
| `MODIFIED_TRACKED` | `frontend/src/test/governanceWorkflow.test.tsx` |
| `UNTRACKED` | `frontend/src/test/multiFileUploadPanel.test.tsx` |
| `UNTRACKED` | `frontend/src/test/p5ClinicalWorkflowAndPortal.test.tsx` |
| `UNTRACKED` | `frontend/src/test/p6Hardening.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/patientRegistryAndPortalWorkflow.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/qualityAndInferenceUtilsAndApi.test.ts` |
| `MODIFIED_TRACKED` | `frontend/src/test/qualityAndInferenceWorkflow.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/recordingsWorkflow.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/reliabilityMatrix.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/simulatorWorkflow.test.tsx` |
| `MODIFIED_TRACKED` | `frontend/src/test/topHeaderResponsive.test.tsx` |
| `MODIFIED_TRACKED` | `inference_service/tests/test_api_and_quality_audit.py` |
| `MODIFIED_TRACKED` | `inference_service/tests/test_inference_and_stress_matrix.py` |
| `MODIFIED_TRACKED` | `tests/runtime/RuntimeScripts.Tests.ps1` |


---

## 10. Final Verification Evidence

| Check / Suite | Command | Result |
|---|---|---|
| **Empty `.staging` archive** | Verified empty/non-reparse → moved to `_preservation_backup/local_staging_archive_20261230/.staging` | **PASS** (`APP_STORAGE_REMAINING=0`) |
| **Persistent `local` lifecycle** | `start-local.ps1 -Mode local` → probe → `stop-local.ps1` → restart → verify → `stop-local.ps1` | **PASS** (`VOL/SYSID/HASH/MIG=True`, `29/29 FORCE RLS`, `103` policies, `NOBYPASSRLS`) |
| **Backend diagnostics & security** | `mvnw.cmd -o test -Dtest=GlobalExceptionHandlerDiagnosticsTest,SecurityConfigFailClosedTest` | **PASS (`10/10`: `2/2` + `8/8`)** |
| **`.gitignore` verification** | `git check-ignore -v _preservation_backup/ _transfer_staging/` | **PASS (`.gitignore:89–90`)** |
| **Independence check** | `scripts/runtime/check-project-independence.ps1` | **PASS (`6/6`)** |
| **Dependency & P6B verification** | `scripts/bootstrap/verify-dependencies.ps1` | **PASS (`13/13`, `bundle=8c4b01697e95`, `cal=30c8c8a2d3e1`)** |
| **PowerShell AST parse** | `Parser::ParseFile` across all `8` runtime/bootstrap scripts | **PASS (`8/8`)** |
| **GitHub target repo check** | REST `GET https://api.github.com/repos/lordsins000/SomniSense_Minor` & `gh repo view` | **HTTP `404` / not found (not created)** |
| **Git history security scan** | All `108` commits, `763` blobs (`740` text blobs), `0` tags reachable from `phase1/p1-foundation-remediation` | **PASS** (`0` real secrets, `0` large blobs `>1 MB`, `0` risky-path blobs; `3` synthetic unit-test fixtures) |
| **Protected containers** | `docker ps -a` | **PRESERVED (`6` running healthy, `uat`/`stage5`/`keycloak` untouched)** |
| **Git status (read-only)** | `git status --porcelain=v1 -uall` | **Original baseline: `485` (`STAGED=0`, `MOD_TRACKED=119`, `UNTRACKED=366`); plus `1` new manifest (`486` total)** |

*(Skipped full Maven/Vitest/full-pytest suites because only `GlobalExceptionHandler.java`, its new unit test, `.gitignore`, and documentation changed; earlier `pytest tests/data` `64 passed` and `inference_service/tests` `34 passed` remain valid for unchanged Python code.)*

---

## 11. Project Lead UAT, Fresh-Clone Provisioning & Remaining Blockers

- **UAT status:** Ready for **Project Lead personal execution** using synthetic or authorized research inputs (`.\scripts\runtime\start-local.ps1 -Mode local` → authenticate → upload WAV + SpO₂ CSV → finalize → T1 quality check → P6B inference → inspect report → stop/restart → verify persistence → safe stop). Never claim UAT acceptance before the Project Lead signs off.
- **Fresh-clone external provisioning requirement:** Because `/data/` is git-ignored, fresh clones of `lordsins000/SomniSense_Minor` **require external provisioning** of:
  1. `P6B_Hardened6B_DualPath_PlattCal_v1` (28-file runtime bundle, recommended as a GitHub Release asset)
  2. `ASSET_MANIFEST_SHA256.json` (per-file SHA-256 + `weights_only=True` manifest under `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/`)
  3. Dataset assets documented in `data/datasets/DATASET_MANIFEST.json` (`ucddb_pilot/`, `osasud_processed/`, and the manifest itself)
  - **`scripts/bootstrap/verify-dependencies.ps1` cannot pass on a fresh clone until these required external assets are provisioned** (and offline/local Python `.venv` + `frontend/node_modules` dependencies are installed via `setup-project.ps1` / `uv sync --frozen` / `npm ci`).
- **Remaining limitations / blockers:**
  1. Target GitHub repository `lordsins000/SomniSense_Minor` does not exist yet; local `origin` still points to `lordsins000/somnisense-advanced.git`.
  2. Fresh-clone dependency verification requires the external `data/` provisioning listed above.
  3. Historical `2026-12-28` T1 HTTP `500` root cause remains `INCONCLUSIVE` (diagnostics are now in place for any future occurrence).
  4. Full train-from-scratch retraining requires missing top-level PyTorch training scripts/loops and unlocalized large raw archives (`ScienceDB_19070.zip`, `APSAA.zip`).
  5. `check-storage-integrity.ps1` supports `uat`/`smoke` only (not yet `local`).
  6. `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`: no clinical validation or regulatory clearance.
