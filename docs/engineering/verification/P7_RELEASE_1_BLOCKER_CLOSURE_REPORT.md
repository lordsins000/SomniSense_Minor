# SOMNISENSE ADVANCED — P7 Release 1 Blocker Closure & Re-Assessment Report

**Date:** 2026-12-25  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Verified Snapshot:** Branch `phase1/p1-foundation-remediation`, base `HEAD` `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` + uncommitted working-tree changes (`63` modified tracked, `240` untracked prior to adding this report, `0` staged)  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` (`20f4fdb84e6237d49af500278bf4e27d5d7c9792`)  
**Previous Report:** [`P7_FULL_SYSTEM_VERIFICATION_AND_RELEASE_1_ACCEPTANCE_REPORT.md`](P7_FULL_SYSTEM_VERIFICATION_AND_RELEASE_1_ACCEPTANCE_REPORT.md)

> **FORMAL RELEASE 1 RE-ASSESSMENT DECISION: `NOT ACCEPTED / BLOCKED`**  
> All code-level and database-level hardening recommendations from the P7 reviews (`V25` least-privilege hardening, unused import removal, and release-recipient unit tests) are **CLOSED and independently verified** (**`PASS` / `APPROVE WITH NOTES`**, zero Critical/High/Medium/Blocker defects).  
> However, Release 1 **cannot be accepted** because the three external mandatory gates remain **`BLOCKED`**:
> 1. **P3.5 P6B AI runtime bundle (`BLOCKED`):** `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` is absent from the approved C-workspace.
> 2. **Docker Desktop / 24 Testcontainers integration suites (`BLOCKED`):** Docker Desktop daemon is not running on the host (`DOCKER_EXIT=1`).
> 3. **Keycloak 26.8.2 OIDC BFF live authentication (`BLOCKED`):** Compose `oidc-test` profile requires the stopped Docker Desktop daemon.

---

## 1. Preflight & Environment Verification

| Check | Result | Evidence |
|---|---|---|
| Branch / Base HEAD | `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` | Unchanged |
| Original Branch | `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` | Unchanged |
| Working-Tree Counts (pre-`V25` / post-`V25`) | Pre: `STAGED=0`, `MOD=63`, `UNTRACKED=239`, `MIG_COUNT=24`; Post (pre-report): `STAGED=0`, `MOD=63`, `UNTRACKED=240`, `MIG_COUNT=25` | `V1`–`V14` tracked diff: **`0`** (`V15`–`V25` untracked) |
| Preservation Archives | `P1.0A_20261223_214405` (`SHA256SUMS.csv`: `431` lines); `_quarantine_P1.0C_*` (`SHA256SUMS.csv`: `252` lines) | Intact |
| Docker Desktop (host, read-only check) | CLI `29.10.2` (`desktop-linux`), **daemon NOT running** (`open //./pipe/dockerDesktopLinuxEngine: The system cannot find the file specified`, `DOCKER_EXIT=1`, zero Docker processes) | Not modified or worked around |
| `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` | **ABSENT** (`P6B_STAGING_ABSENT`; `_transfer_staging/` holds only `somnisense_all_refs.bundle`, `tracked_modifications.patch`, `transfer_sha256_manifest.csv`) | AI execution halted; `MODEL_RUNTIME_NOT_PROVISIONED` fail-closed preserved |

---

## 2. `V25` Least-Privilege Hardening & Cleanup (Closed)

Strictly additive migration — `V1`–`V24` left untouched:

1. **Added [`V25__p7_release_recipient_least_privilege_hardening.sql`](../../../backend/src/main/resources/db/migration/V25__p7_release_recipient_least_privilege_hardening.sql):**
   - Tightened `users_migrator_release_recipient_select` with `public.internal_patient_in_active_tenant(pul.patient_id)`.
   - Added narrow migrator-only SELECT policies `tenants_migrator_release_recipient_select` and `tenant_memberships_migrator_release_recipient_select` (`CURRENT_USER = 'somnisense_migrator'`, `ROLE_clinician_reviewer`, active tenant/membership/link, assigned reviewer).
   - Added **`STABLE` `SECURITY DEFINER`** 3-argument function `public.internal_resolve_released_patient_recipient(p_patient_id UUID, p_session_id UUID, p_report_id UUID)` (`SET search_path = pg_catalog, public`, deterministic `ORDER BY pul.created_at DESC, pul.link_id DESC LIMIT 1`), enforcing:
     - `ROLE_clinician_reviewer` assigned to `p_session_id` in active tenant;
     - `tenants.tenant_status = 'ACTIVE'`;
     - `tenant_memberships` (`tenant_role = 'patient'`, `membership_status = 'ACTIVE'`);
     - `patient_user_links.link_status = 'ACTIVE'` & `users.account_status = 'ACTIVE'`;
     - `clinical_reports` bound to `(p_report_id, p_session_id, p_patient_id, tenant_id)` with `report_status = 'RELEASED' AND released_at IS NOT NULL`.
   - **Revoked `EXECUTE`** on the superseded 1-arg `V24` overload from `PUBLIC, somnisense_app`; granted 3-arg `V25` overload only to `somnisense_app`.
2. **Updated [`PatientUserLinkRepository.java`](../../../backend/src/main/java/com/somnisense/advanced/repository/PatientUserLinkRepository.java):** Parameterized 3-arg native query calling `internal_resolve_released_patient_recipient(:patientId, :sessionId, :reportId)` returning minimal `LinkedPatientRecipientView(userId, oidcSubject)`.
3. **Updated [`ClinicalReportService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/ClinicalReportService.java):** Removed unused `PatientUserLinkEntity` import and switched `releaseReportToPatient` to the 3-arg call after `reportRepository.saveAndFlush(report)`.
4. **Updated [`P4ClinicalWorkflowAndReportingTest.java`](../../../backend/src/test/java/com/somnisense/advanced/P4ClinicalWorkflowAndReportingTest.java):** Added `releaseReportNotifiesPatientOnlyWhenRecipientResolvedAndConsentGranted` covering `GRANTED` consent + resolved recipient (emits notification), `WITHDRAWN` consent + resolved recipient (suppressed), and `Optional.empty()` recipient (suppressed).

---

## 3. Verification Evidence (Post-`V25`)

| Verification Layer | Result | Exact Evidence |
|---|---|---|
| **Isolated PostgreSQL 19 (`V1`–`V25`)** | **PASS** | `SEQUENTIAL_V1_TO_V25=PASS`; `tables=29, rls_enabled=29, rls_forced=29, policies=103, triggers=25, fk_constraints=53, check_constraints=159`; **`ALL_8_V25_LEAST_PRIVILEGE_CHECKS_PASSED`** (`STABLE` `'s'`, old 1-arg `V24` overload denied `42501`, valid `RELEASED`=1, unreleased `APPROVED`=0, `SUSPENDED` membership=0, `SUSPENDED` tenant=0, unassigned dr=0, staff=0, admin=0, cross-tenant dr=0). |
| **Backend Offline Unit Suites + Package** | **PASS** | **25/25 suites, 161/161 tests PASSED** (`0` fail, `0` err, `0` skip, `20.272s`) + repackaged Spring Boot JAR. |
| **Live Full-Stack E2E (`V1`–`V25`)** | **PASS** | Real Spring Boot JAR + disposable PG19 (`V1`–`V25`) + `LocalFilesystemBlobStorageAdapter` + cached Playwright Chromium (`chromium_headless_shell-1255`): **`ALL_E2E_CHECKS_PASSED=42/42` (`P7_LIVE_FULL_STACK_E2E=PASS`)** *(note: script log label `DB_READY=V1_TO_V23_APPLIED` is hardcoded static text; psql output directly above confirms `V24` and `V25` both applied)*. |
| **Frontend Suite (unchanged since P7)** | **PASS** *(prior P7 run)* | `typecheck` exit `0`, `lint` exit `0` (`0` warnings), Vitest `21/21` (`114/114` passed), Vite build `769ms`. Not re-run because zero frontend files changed in this pass. |
| **Inference Service Pytest (unchanged since P7)** | **PASS** *(prior P7 run)* | `Python 3.12.16` `inference_service\.venv`: `33 passed, 1 warning`, `torch 2.11.0+cu128`, CUDA RTX 5050 + CPU OK. Not re-run because zero Python files changed in this pass. |
| **Docker / Testcontainers (24 suites)** | **BLOCKED** | Host Docker Desktop daemon not running (`DOCKER_EXIT=1`). |
| **Keycloak 26.8.2 OIDC BFF Workflows** | **BLOCKED** | Compose `oidc-test` profile requires Docker Desktop daemon (`DOCKER_EXIT=1`). |
| **P3.5 P6B Model Bundle Inference** | **BLOCKED** | `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` absent; `MODEL_RUNTIME_NOT_PROVISIONED` fail-closed preserved. |

---

## 4. Independent Review Verdicts (`V25` Closure Pass)

- **Security Auditor (`security-auditor`):** **`PASS`** — **0 Critical, 0 High, 0 Medium**. Verified active tenant/membership checks, `internal_patient_in_active_tenant`, `STABLE SECURITY DEFINER`, `search_path`, 1-arg `V24` revocation, acyclic RLS graph, parameterized query, and `ClinicalReportService` flush order. One non-exploitable Low defense-in-depth note (migrator policies omit `clinical_reports` `RELEASED` check, strictly enforced inside the function) and Info notes documented.
- **Independent Code Reviewer (`independent-code-reviewer`):** **`APPROVE WITH NOTES`** — **0 Blockers, 0 Warnings**. Five minor non-blocking hygiene notes (`tenants_migrator_release_recipient_select` shadowed by `V12` `tenants_select`, policy-level `RELEASED` predicate, superseded 1-arg catalog body, two pre-existing unused imports in `P4ClinicalWorkflowAndReportingTest.java`, optional test-body exact-string & `Optional.empty()` consent branch tightening).

---

## 5. Formal Release 1 Acceptance Gate Matrix

| Gate | Classification | Basis |
|---|---|---|
| Authentication (Keycloak 26.8.2 OIDC BFF live) | **BLOCKED** | Docker Desktop daemon stopped on host (`DOCKER_EXIT=1`); local-dev JWT path verified live. |
| Admin governance | **PASS** | Live E2E (`V1`–`V25`): user listing, patient linking, denied clinical/patient/notification (`403`). |
| Patient management | **PASS** | Live E2E: register, duplicate `409`, search, tenant-scoped uniqueness. |
| Study management | **PASS** | Live E2E: multiple studies per patient, model-aware readiness. |
| Upload & immutable asset versioning | **PASS** | Live E2E: multipart upload, idempotency replay, asset history, verified SHA-256 download. |
| Data quality | **PASS (unit/offline)** | `inference_service` pytest (`33/33`) + backend units; live Spring↔FastAPI execution depends on P3.5/service startup. |
| AI execution (P6B 28-file bundle) | **BLOCKED** | Authoritative bundle absent from `_transfer_staging/`; fail-closed `MODEL_RUNTIME_NOT_PROVISIONED` verified. |
| Doctor review | **PASS** | Live E2E: assigned/unassigned isolation, notes, return/resubmit, optimistic lock `400`/`409`. |
| Reporting & deterministic PDF | **PASS** | Live E2E: immutable approved report (`409`), clinician PDF (`%PDF-1.4`, Unicode transliteration). |
| Approval | **PASS** | Live E2E: doctor-controlled approval, role separation. |
| Patient release | **PASS** | Live E2E (`V1`–`V25`): explicit release (`200 RELEASED`), hidden before release (`[]`/`404`). |
| Patient portal | **PASS** | Live E2E: `LEGACY_PATIENT_SUMMARY_DISABLED` (`403`), redacted patient-safe PDF (`2683` bytes), other patient denied (`403`). |
| Notifications | **PASS** | Live E2E + PG19 `V25` 8/8 checks + unit tests (3 branches). |
| Database (`V1`–`V25` & RLS) | **PASS** | PG19: `29/29` tables `ENABLE+FORCE RLS`, `103` policies, `NOBYPASSRLS`, `V25` 8/8 checks. |
| Security (code & `V25` audit) | **PASS** | P7B Security Auditor `PASS` (`0` Critical/High/Medium). |
| Frontend (`typecheck`/`lint`/`test`/`build`) | **PASS** | Verified in P7 (`0` warnings, `114/114` Vitest, `769ms` build; no frontend edits since). |
| Docker / Testcontainers (24 suites) | **BLOCKED** | Host Docker Desktop daemon stopped (`DOCKER_EXIT=1`). |
| Full-stack E2E (non-AI, local-dev auth) | **PASS** | Live Spring Boot + PG19 (`V1`–`V25`) + storage + Playwright Chromium (`42/42`). |
| Clinical validation / Regulatory readiness | **NOT APPLICABLE / NOT PERFORMED** | Non-clinical research prototype only; no device clearance. |

---

## 6. Remaining Dependencies to Accept Release 1

1. **Provision the authoritative 28-file P6B bundle** into `_transfer_staging/P6B_Hardened6B_DualPath_PlattCal_v1/` and pass P3.5 SHA-256 verification, CUDA/CPU PyTorch inference, and Java provenance checks.
2. **Start Docker Desktop** on the host and run:
   - All **24 Testcontainers integration suites**.
   - Live **Keycloak 26.8.2 OIDC BFF** authenticated browser workflows across Admin, Staff, Doctor, and Patient.
3. *(Optional housekeeping prior to P8 tagging)* Commit `V15`–`V25` and working-tree changes when P8 is authorized; clean 2 pre-existing unused imports in `P4ClinicalWorkflowAndReportingTest.java`.

---

## 7. Git & Preservation Integrity

- **Branch:** `phase1/p1-foundation-remediation` | **Base HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (unchanged)
- **Original branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (unchanged)
- **Staged:** `0` | **Modified tracked:** `63` | **Untracked:** `240` *(prior to adding this report)* | **Migrations:** `25` (`V1`–`V25`); tracked `V1`–`V14` diff lines: `0`
- **Preservation archives:** `P1.0A_20261223_214405` (`431` lines) and `_quarantine_P1.0C_*` (`252` lines) intact.
- Zero commits, pushes, merges, rebases, remote changes, P8 work, or access to `I:\` / former roots / `SOMNISENSE Basic`.

**Final Decision: Release 1 remains `NOT ACCEPTED / BLOCKED`. Stopping as instructed — P8 not started.**
