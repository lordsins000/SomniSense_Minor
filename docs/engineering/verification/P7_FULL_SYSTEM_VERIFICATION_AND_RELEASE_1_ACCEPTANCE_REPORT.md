# SOMNISENSE ADVANCED — P7 Full-System Verification & Release 1 Acceptance Report

**Date:** 2026-12-25  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Verified Snapshot:** Branch `phase1/p1-foundation-remediation`, base `HEAD` `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` + uncommitted working-tree changes (`63` modified tracked files, `238` untracked files prior to this report; `0` staged)  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` (`20f4fdb84e6237d49af500278bf4e27d5d7c9792`)  

> **IMPORTANT ACCEPTANCE DECISION**  
> **Release 1 Overall Acceptance:** **NOT ACCEPTED / BLOCKED (Conditional Non-AI Core PASS)**  
> The non-AI application core, PostgreSQL 19 `V1`–`V24` schema/RLS, live Spring Boot + PG19 + filesystem storage + Playwright Chromium E2E (**42/42** checks), backend offline suites (**25/25, 160/160**), frontend suites (**21/21, 114/114**, zero lint warnings), and `inference_service` Python 3.12.16 pytest (**33/33**, CUDA RTX 5050 + CPU OK) **PASSED**.  
> However, **Release 1 is NOT unconditionally accepted** because three mandatory gates remain **`BLOCKED`** by missing external artifacts/services:
> 1. **P3.5 AI Runtime Execution (`BLOCKED`):** Authoritative 28-file P6B bundle (`_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` and `data/runtime_bundles/`) is absent from the approved workspace; `MODEL_RUNTIME_NOT_PROVISIONED` fail-closed behavior preserved.
> 2. **Live Keycloak 26.8.2 OIDC BFF Authentication (`BLOCKED`):** Docker Desktop daemon is stopped on host (`\\.\pipe\dockerDesktopLinuxEngine` unavailable even outside sandbox).
> 3. **Docker/Testcontainers Spring Boot Integration Suites (`BLOCKED`):** 24 Testcontainers suites unexecuted because Docker Desktop daemon is stopped on host.

---

## 1. Environment & Preflight Inventory

| Component | Observed State | Evidence |
|---|---|---|
| Disk / Host Resources | `C:` `63.77 GB` free / `300.67 GB` total | `[System.IO.DriveInfo]::new('C')` |
| Git Baseline | `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`; `ORIG=20f4fdb84e6237d49af500278bf4e27d5d7c9792`; `STAGED=0`; `MOD=63`; `UNTRACKED=238`; `MIG_COUNT=24`; `MIG_TRACKED_DIFF=0` | Live `git` check *(note: `V15`–`V24` are untracked working-tree files; `V1`–`V14` tracked diff is `0`)* |
| Preservation Archives | `P1.0A_20261223_214405` (`SHA256SUMS.csv`: `431` lines); `_quarantine_P1.0C_*` (`SHA256SUMS.csv`: `252` lines) | Intact |
| PostgreSQL 19 (local) | Available (`C:\Program Files\PostgreSQL\19\bin\postgres.exe`) | Disposable isolated instances tested on `:55443` / `:55444` and destroyed cleanly |
| Docker Desktop | CLI `29.10.2` installed; **daemon NOT running** on host (`open //./pipe/dockerDesktopLinuxEngine: The system cannot find the file specified`, checked outside sandbox) | Blocks Testcontainers (24 suites) and Keycloak 26.8.2 (`oidc-test`) |
| Keycloak 26.8.2 | Port `:8180` closed; Compose `oidc-test` profile requires Docker daemon | `BLOCKED` |
| Java / Node | OpenJDK `25.0.5.1` LTS / Node `v26.13.1` | Local runtime |
| Python Inference Venv | `inference_service\.venv`: `Python 3.12.16`, `torch 2.11.0+cu128`, `fastapi 0.165.1`, `numpy 2.5.5`, `scipy 1.18.1`, **`cuda_available: true` (`NVIDIA GeForce RTX 5050 Laptop GPU`)**, `cpu_tensor_ok: true` | Note: `pip` module not installed inside venv (`No module named pip`) |
| Playwright / Browser | Cached locally at `npm-cache\_npx\e41f203b7505f1fb\node_modules\playwright` + `chromium_headless_shell-1255` | Zero network downloads |
| P6B Runtime Bundle | `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/`: **MISSING** (`_transfer_staging/` holds only git bundle, tracked patch, transfer manifest); `data/runtime_bundles/`: **MISSING** | Only `V6__register_qualified_p6b_model.sql` exists in workspace |

---

## 2. Critical P7 Release-Blocker Found & Fixed (`V24`)

During live **Spring Boot JAR + Hibernate + PostgreSQL 19 (`somnisense_app`, `NOBYPASSRLS`)** E2E verification, **35/35** checks passed before **`POST /api/v1/clinical/sessions/{sessionId}/reports/{reportId}/release`** returned **HTTP `500 INTERNAL_ERROR`**.

- **Root Cause:** `ClinicalReportService.releaseReportToPatient` executed under `ROLE_clinician_reviewer` and accessed the linked patient's LAZY `UserEntity` proxy (`activeLink.get().getUser().getOidcSubject()`). `V12` `users_select` strictly denies `ROLE_clinician_reviewer` from reading other users' rows in `public.users`, causing Hibernate `EntityNotFoundException` — **preventing any doctor from releasing any clinical report to any linked patient**. This defect was invisible to all 160 Mockito unit tests, 114 Vitest tests, and 22 raw SQL checks.
- **Minimal Least-Privilege Fix (Zero `V1`–`V23` edits):**
  1. Added **`backend/src/main/resources/db/migration/V24__p7_release_notification_linked_patient_subject.sql`** introducing narrowly scoped `users_migrator_release_recipient_select` (`CURRENT_USER = 'somnisense_migrator'`, `ROLE_clinician_reviewer`, `ACTIVE` link/user, active tenant, assigned reviewer) and `SECURITY DEFINER` function `public.internal_resolve_released_patient_recipient(p_patient_id UUID)` (`SET search_path = pg_catalog, public`, `REVOKE ALL FROM PUBLIC`, `GRANT EXECUTE TO somnisense_app`), returning **only** `(user_id, oidc_subject)`.
  2. Added parameterized native projection `PatientUserLinkRepository.resolveLinkedPatientRecipient(@Param("patientId") UUID patientId)` returning `Optional<LinkedPatientRecipientView>`.
  3. Updated `ClinicalReportService.releaseReportToPatient` to consume the scalar projection directly without hydrating `public.users`, preserving the `PORTAL_SUMMARY_READ == GRANTED` consent gate, static non-sensitive notification body, and `V22` `wn_insert` `REPORT_RELEASED` check.
- **Verification after fix:**
  - PG19 `V24` scope checks: assigned `dr-a` → `1` row; unassigned `dr-unassigned` → `0`; `staff-a` → `0`; `admin-a` → `0`; cross-tenant `dr-b` → `0`.
  - Live E2E `doctor_release_report` → **`200 OK` (`RELEASED`)**, `patient_safe_pdf_redacted` → **`200 OK` (`2683` bytes, redacting `INTERNAL_INDICATION_P7` and `INTERNAL_NOTE_P7`)**, `patient_released_notification` → **`200 OK`**, `patient_mark_notification_read` → **`200 OK`**.

---

## 3. Complete Regression & Runtime Test Results

| Layer | Suite / Command | Result | Exact Counts |
|---|---|---|---|
| **Frontend** | `npm run typecheck` (`tsc -b --noEmit`) | **PASS** | `exit 0` |
| **Frontend** | `npm run lint` (`eslint .`) | **PASS** | `exit 0` (**0 errors, 0 warnings**) |
| **Frontend** | `npm run test` (`vitest run`) | **PASS** | **21/21 files, 114/114 tests passed** (`31.64s`) |
| **Frontend** | `npm run build` (`tsc -b && vite build`) | **PASS** | `exit 0` (`769ms`) |
| **Backend (Offline)** | 25 non-Docker Maven Surefire suites (JDK 25 + Mockito javaagent) + `package` | **PASS** | **25/25 suites, 160/160 tests passed** (`0` fail, `0` err, `0` skip, `20.107s`) |
| **Inference Service** | `inference_service\.venv\Scripts\python.exe -m pytest inference_service/tests -q` | **PASS** | **33 passed, 1 Starlette warning** (`54.86s`) |
| **PostgreSQL 19 (`V1`–`V24`)** | Isolated disposable PG19 (`somnisense_migrator` + `somnisense_app`, both `super=false, bypassrls=false`) | **PASS** | `tables=29, rls_enabled=29, rls_forced=29, policies=101, triggers=25, fk_constraints=53, check_constraints=159`; **all behavioral & `V24` checks PASSED** |
| **Live Full-Stack E2E** | Real packaged Spring Boot JAR + PG19 (`V1`–`V24`) + `LocalFilesystemBlobStorageAdapter` + Playwright Chromium | **PASS** | **42/42 checks PASSED** (`P7_LIVE_FULL_STACK_E2E=PASS`) |
| **Testcontainers** | 24 Spring Boot Docker-dependent `*IntegrationTest` suites | **BLOCKED** | Docker Desktop daemon not running on host |
| **Keycloak OIDC BFF** | `docker-compose.yml` `oidc-test` profile (`:8180`) | **BLOCKED** | Docker Desktop daemon not running on host |
| **P3.5 P6B Inference** | Real PyTorch P6B model bundle inference | **BLOCKED** | 28-file bundle absent (`MODEL_RUNTIME_NOT_PROVISIONED`) |

---

## 4. Release 1 Acceptance Matrix

| Acceptance Area | Status | Evidence & Notes |
|---|---|---|
| **Authentication (Keycloak OIDC BFF)** | **BLOCKED** | Live Keycloak 26.8.2 blocked by stopped Docker Desktop daemon. Local-dev signed-JWT auth, `401` unauth gate, cache teardown, and session lifecycle verified live. |
| **Admin governance** | **PASS** | Live E2E: `admin.p7` lists users (`200`), links patient portal (`200`), and is denied `/api/v1/patients`, `/api/v1/clinical/queue`, and `/api/v1/notifications` (`403`). |
| **Patient management** | **PASS** | Live E2E: register (`201`), duplicate conflict (`409`), search (`200`), tenant-scoped pseudonym uniqueness verified in PG19. |
| **Study management** | **PASS** | Live E2E: multiple studies per patient created (`201, 201`), model-aware readiness (`200:INCOMPLETE`). |
| **Upload & immutable versions** | **PASS** | Live E2E: multipart SpO2 CSV upload (`200`), idempotency replay without duplication (`200`), asset history (`1` row), verified original download with `X-Content-SHA256` (`200`). |
| **Data quality** | **PASS (offline/unit)** | Live `inference_service` pytest (`33/33`) and backend unit suites pass; live Spring↔FastAPI QC path blocked by unprovisioned P6B/stopped service. |
| **AI execution (P6B)** | **BLOCKED** | Canonical commitments registered in `V6` (`8c4b0169...` / `30c8c8a2...`), Python `3.12.16` + CUDA RTX 5050 verified, **28-file authoritative bundle absent**. Fail-closed `MODEL_RUNTIME_NOT_PROVISIONED` verified live. |
| **Doctor review** | **PASS** | Live E2E: unassigned doctor denied (`403`), assigned doctor queue (`200`), start review, return for correction, staff resubmit, restart review, clinical notes (`200`), missing optimistic lock (`400`), stale lock (`409`). |
| **Reporting & deterministic PDF** | **PASS** | Live E2E: versioned report creation, immutable approved report (`409` on edit), clinician PDF (`4282` bytes, `%PDF-1.4`, Unicode `SpO2 <= 90% +/-2%`, `INTERNAL_NOTE_P7` present). |
| **Approval** | **PASS** | Live E2E: doctor-controlled approval (`200`), strict role separation (`admin`/`staff` denied). |
| **Patient release** | **PASS** | **Fixed by `V24`!** Live E2E: explicit doctor release (`200 RELEASED`), hidden before release (`[]` / `404`), patient-safe notification emitted atomically. |
| **Patient portal** | **PASS** | Live E2E: `LEGACY_PATIENT_SUMMARY_DISABLED` (`403`), own released report visible (`1` row), patient-safe PDF (`2683` bytes, omits `INTERNAL_INDICATION_P7` & `INTERNAL_NOTE_P7`), unlinked/other patient denied (`403`). |
| **Notifications** | **PASS** | Live E2E: patient receives `REPORT_RELEASED` (`1` row) and marks read (`200`); `admin` denied (`403`); PG19 RLS enforces recipient & `user_id`+`subject` isolation. |
| **Database (`V1`–`V24`)** | **PASS** | PG19: `29/29` public tables `ENABLE+FORCE RLS`, `101` policies, `25` triggers, `53` FKs, `159` checks, `NOBYPASSRLS` roles, `V24` 5/5 scope checks passed. |
| **Security** | **PASS WITH CONDITIONS** | P7 Security Auditor: `PASS WITH CONDITIONS` (`0` Critical, `0` High, `0` Medium; 2 Low defense-in-depth items L-1/L-2). |
| **Frontend** | **PASS** | `typecheck` exit `0`, `lint` exit `0` (`0` warnings), Vitest `21/21` (`114/114`), Vite build `769ms`, Playwright Chromium proxied smoke (`0` page/console errors). |
| **End-to-end** | **PARTIAL (`PASS` non-AI/non-OIDC)** | Live local-dev-auth full-stack Spring Boot + PG19 (`V1`–`V24`) + storage + Chromium: **42/42 PASS**. Full Keycloak OIDC + Docker Testcontainers + P6B inference remain **`BLOCKED`**. |

---

## 5. Independent Reviews (P7 Final)

- **P7 Security Auditor (`security-auditor`):** **`PASS WITH CONDITIONS`** — `0` Critical, `0` High, `0` Medium on `V24` / `PatientUserLinkRepository` / `ClinicalReportService.releaseReportToPatient`. Low defense-in-depth notes: (L-1) add `tenants.tenant_status = 'ACTIVE'` and active `tenant_memberships` checks inside `V24` helper (optional `V25`); (L-2) bind helper to `(p_patient_id, p_session_id, p_report_id)` requiring `RELEASED` (currently mitigated by `V22` `wn_insert` RLS). Info: add `STABLE` marker; commit `V15`–`V24`.
- **P7 Independent Code Reviewer (`independent-code-reviewer`):** **`APPROVE WITH NOTES`** — `0` Blockers. Verified `V24` is minimal, acyclic, and respects `uq_patient_user_links_one_active_per_patient`. Notes: (W1) match `internal_patient_in_active_tenant` inside `users_migrator_release_recipient_select` + optional `ACTIVE` membership check; (W2) add offline unit tests in `P4ClinicalWorkflowAndReportingTest` for `resolveLinkedPatientRecipient` (`GRANTED`, `WITHDRAWN`, empty); (N3) remove unused `PatientUserLinkEntity` import in `ClinicalReportService.java:8`; (N4) explicitly frame Release 1 acceptance as conditional on stopped Docker/Keycloak and missing P6B bundle.

---

## 6. Separation of Readiness Dimensions

| Dimension | Status |
|---|---|
| Application implementation completeness (P1–P7 non-AI) | **COMPLETE** (with documented non-blocking Low follow-ups) |
| Frontend/backend integration (live API + storage) | **VERIFIED** (`42/42` live E2E + `114/114` Vitest + `160/160` backend unit) |
| Database and security verification (PG19 `V1`–`V24` + RLS) | **VERIFIED** (`29/29` tables RLS+FORCE, `0` Critical/High/Medium) |
| Authenticated system execution (Keycloak OIDC BFF) | **BLOCKED** (Docker Desktop daemon stopped; local-dev JWT path verified) |
| Actual AI model execution (P6B 28-file bundle) | **BLOCKED** (authoritative bundle absent; `MODEL_RUNTIME_NOT_PROVISIONED`) |
| Clinical validation | **NOT PERFORMED** (non-clinical research prototype only) |
| Regulatory readiness | **NOT READY** (non-clinical research prototype; no medical device clearance) |

---

## 7. Follow-Up Actions Before P8 / Release 1 Re-Assessment

1. **Provision authoritative 28-file P6B runtime bundle** into `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` and run P3.5 SHA-256 verification + live PyTorch CUDA/CPU inference + Java provenance verification.
2. **Start Docker Desktop** and execute the **24 Testcontainers integration suites** plus live **Keycloak 26.8.2 OIDC BFF** authenticated browser E2E across all 4 roles.
3. **Optional hardening (`V25` + cleanup):** Add `STABLE`, `internal_patient_in_active_tenant`, `tenants.tenant_status = 'ACTIVE'`, and `tenant_memberships` `ACTIVE` checks to `internal_resolve_released_patient_recipient`; remove unused `PatientUserLinkEntity` import in `ClinicalReportService.java:8`; add `resolveLinkedPatientRecipient` unit tests in `P4ClinicalWorkflowAndReportingTest.java`.
4. **Commit baseline (`P8` when authorized):** Commit `V15`–`V24` and verified P1.2B–P7 changes to establish an immutable Git baseline before release tagging.

---

## 8. Git & Preservation Integrity

- **Branch:** `phase1/p1-foundation-remediation`
- **Base HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (unchanged; zero commits, pushes, merges, or rebases)
- **Preserved original branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (unchanged)
- **Staged:** `0` | **Modified tracked:** `63` | **Untracked:** `238` *(prior to adding this report)*
- **Migrations:** `24` files (`V1`–`V24`); tracked `V1`–`V14` diff lines: **`0`**
- **Preservation archives:** `P1.0A_20261223_214405` (`431` lines) and `_quarantine_P1.0C_*` (`252` lines) intact.
- **No access or modifications** to `I:\`, former project roots, `SOMNISENSE Basic`, simulator, model weights, or dependency lockfiles.

**Status: P7 complete — Release 1 is `NOT ACCEPTED / BLOCKED` (non-AI core `PASS WITH CONDITIONS`). Stopping as instructed; P8 not started.**
