# SOMNISENSE ADVANCED — M2-D Security Polish & Governance UI Final Report

- **Final Acceptance Verdict:** **`PASS`** *(All Workstream A & B implementations, 207+19+5 Python tests, 25 Maven tests, 83 Vitest/axe-core tests, production build, and isolated Playwright Chromium real-browser verification against live Vite `:5173` + Spring Boot `:8081` + PostgreSQL `:5434` passed with zero console/JS errors and zero direct internal-service calls.)*
- **Milestone:** `M2-D` (Security Polish & Governance UI)
- **Primary Role:** Principal AI Architect
- **Execution Date:** `2026-12-08`

---

## 1. Initial Findings

- **Workstream A Gaps Identified:**
  1. [config.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/config.py) lacked startup loopback host validation (`simulator_service` already enforced `simulator_allow_non_loopback`).
  2. Spring Boot startup did not validate that `SOMNISENSE_INTERNAL_SERVICE_TOKEN` and `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` are distinct when both are non-empty.
  3. [FastApiSimulatorClient.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiSimulatorClient.java) passed through upstream `INVALID_INTERNAL_TOKEN` / `403` instead of masking upstream `401`/`403` to `502 SIMULATOR_AUTH_FAILED` like `FastApiInferenceClient`.
- **Workstream B Gaps Identified:**
  1. `/research` and `/settings` in `navigation.ts` were still `planned` placeholders (`PlannedModulePage`), and `settings` allowed all roles instead of restricting to `system_admin`.
  2. [RecordingDetailPage.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx) lacked a UI for `PUT /api/v1/sessions/{id}/assignments` and `DELETE /api/v1/sessions/{id}/assignments/{reviewerSubject}`.

---

## 2. Files Changed

### Workstream A — Security Hardening
- [config.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/config.py) — Added `allow_non_loopback: bool = False` and loopback startup check (`127.0.0.1`, `::1`, `localhost`) in `validate_startup()`.
- [test_security_and_bundle.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/tests/test_security_and_bundle.py) — Added `test_loopback_host_validation_enforced_by_default`.
- [InternalUrlValidator.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/config/InternalUrlValidator.java) — Added `validateDistinctInternalTokens(inferenceToken, simulatorToken)` rejecting identical non-empty tokens without printing values.
- [SimulatorClientConfig.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/config/SimulatorClientConfig.java) — Invoked `validateDistinctInternalTokens` at Spring Boot bean initialization.
- [FastApiSimulatorClient.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiSimulatorClient.java) — Masked upstream HTTP `401` and `403` to `502 BAD_GATEWAY` (`SIMULATOR_AUTH_FAILED`).
- [M1C5UnitHardeningTest.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/test/java/com/somnisense/advanced/M1C5UnitHardeningTest.java) — Added `distinctInternalTokensValidatedWithoutLeakingValues` and `simulatorClientMasksUpstream401And403AsSimulatorAuthFailed`.

### Workstream B — Governance UI
- [index.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/types/api/index.ts) — Added `AssignReviewerRequest` and `ReviewerAssignmentResponse`.
- [client.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts) — Added `listAuditLogs`, `assignSessionReviewer`, `revokeSessionReviewer`, `validateReviewerSubject` (rejecting blank, `>128`, `.`/`..`, `/`, `\`, `%`), and `Number.isFinite` clamping on `limit`.
- [useAuditLogsQuery.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useAuditLogsQuery.ts), [useAssignReviewerMutation.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useAssignReviewerMutation.ts), [useRevokeReviewerMutation.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/useRevokeReviewerMutation.ts), [index.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/hooks/index.ts).
- [ResearchPage.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/research/ResearchPage.tsx) — Read-only Model Registry (`/research`).
- [SettingsPage.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/settings/SettingsPage.tsx) — `system_admin`-only append-only Audit Logs (`/settings`).
- [ReviewerAssignmentsCard.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/ReviewerAssignmentsCard.tsx), [index.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/recordings/index.ts), and [RecordingDetailPage.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/recordings/RecordingDetailPage.tsx) (`key={record.sessionId}`).
- [navigation.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts), [SidebarNav.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/components/layout/SidebarNav.tsx) (admin-only `/settings` link hidden from non-`system_admin` authenticated users), [lazyPages.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/lazyPages.tsx), [routes.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx).
- Tests updated/created: [governanceWorkflow.test.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/governanceWorkflow.test.tsx), [appShellAndRouting.test.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/appShellAndRouting.test.tsx), [accessibilityAndBoundaries.test.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/accessibilityAndBoundaries.test.tsx), [accessibilityAxe.test.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/test/accessibilityAxe.test.tsx).
- Report created: [M2_D_SECURITY_AND_GOVERNANCE_UI_FINAL_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M2_D_SECURITY_AND_GOVERNANCE_UI_FINAL_REPORT.md).

---

## 3. Actual API Contracts Used

- `GET /api/v1/models` (`@PreAuthorize("isAuthenticated()")`) -> `ModelVersionResponse[]`
- `GET /api/v1/audit-logs?limit={1..500}` (`@PreAuthorize("hasRole('system_admin')")`) -> `AuditLogResponse[]`
- `PUT /api/v1/sessions/{sessionId}/assignments` (`{ reviewerSubject }` -> `ReviewerAssignmentResponse`, `@PreAuthorize("@sessionAccessGuard.canManageAssignments(#sessionId, authentication)")`)
- `DELETE /api/v1/sessions/{sessionId}/assignments/{reviewerSubject}` (`204 No Content`, `@PreAuthorize("@sessionAccessGuard.canManageAssignments(#sessionId, authentication)")`)

---

## 4. Regression, Security, Authorization & Accessibility Results

- **Root Research Python (`.\.venv\Scripts\python.exe -m pytest tests -q`):** `207 passed in 30.95s`
- **Inference Service (`inference_service\.venv\Scripts\python.exe -m pytest inference_service\tests -q`):** `19 passed in 37.15s`
- **Simulator Service (`simulator_service\.venv\Scripts\python.exe -m pytest simulator_service\tests -q`):** `5 passed in 1.88s`
- **Spring Boot Maven (`.\mvnw.cmd test`):** `Tests run: 25, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`)
- **Frontend Verification (`frontend/`):**
  - `npm run typecheck` (`tsc -b --noEmit`): `0` errors
  - `npm run lint` (`eslint .`): `0` errors, `0` warnings
  - `npm test` (`vitest run`): `16 passed (16)` files, `83 passed (83)` tests (including `governanceWorkflow.test.tsx` + `axe-core` WCAG checks with `0` violations)
  - `npm run build` (`tsc -b && vite build`): `built in 643ms`
- **Independent Code Review (`independent-code-reviewer`):** Workstream A passed with `0` defects; all 3 warnings and 2 notes identified in Workstream B were remediated and re-verified.

---

## 5. Live Integration & Authenticated Real-Browser Verification Evidence

- **Browser & Isolation Environment:** Pre-existing Playwright Chromium (`C:\Users\LORD\AppData\Local\ms-playwright\chromium-1255\chrome-win64\chrome.exe`, `--headless=new`) launched with a fresh disposable `--user-data-dir` in `scratch/isolated_chrome_profile` (personal Chrome profile untouched, zero new packages installed) against live Vite (`127.0.0.1:5173`) -> Spring Boot (`127.0.0.1:8081`) -> PostgreSQL (`127.0.0.1:5434`). Pre-gate DB backup captured via `pg_dump -U somnisense_migrator -Fc` (`117,216` bytes).
- **Verified Roles & Routes:**
  - `researcher_analyst` (`researcher.f3`, owner of `0be985d6-3b9f-42d8-85af-8a509cb8aac7`):
    - `/research`: Loaded `P6B_Hardened6B_DualPath_PlattCal_v1` with bundle & calibrator SHA-256 hashes, read-only & non-clinical notices, and zero edit/delete/retrain buttons (`m2d_research_registry.png`).
    - `/settings`: Hidden from sidebar navigation (`NAV_SETTINGS_FOR_RESEARCHER: false`) and direct route denied (`Role Access Restricted`); backend also verified `403`.
    - Reviewer Assignments: Rejected `..` dot-segment input; assigned & revoked `m2d.gate.owner.rev1`; switching to `6e058521-1a26-4dfa-8810-52b33bad0493` (`ADV_SIM_9001`, owned by `live_res`) denied non-owner access with zero state leak (`CROSS_SESSION_LEAK_RESEARCHER: false`).
  - `clinician_reviewer` (`clinician.m2d.gate`):
    - Session `0be985d6-3b9f-42d8-85af-8a509cb8aac7` (when temporarily assigned): Rendered restricted notice with zero `Assign Reviewer` / `Revoke` buttons (`CLINICIAN_HAS_ASSIGN_OR_REVOKE_BTN: false`); backend `PUT` verified `403`.
  - `system_admin` (`admin.m2d.gate`):
    - `/settings`: Loaded live PostgreSQL audit log rows, verified `Fetch Limit` (`25 entries`), zero edit/delete controls (`ADMIN_AUDIT_CHECK: {"rows":25,"hasEditOrDelete":false}`, `m2d_admin_audit_logs.png`).
    - Reviewer Assignments: Assigned `m2d.gate.admin.rev1` (`m2d_reviewer_assignments.png`), switched between `0be985d6-3b9f-42d8-85af-8a509cb8aac7` and `6e058521-1a26-4dfa-8810-52b33bad0493` with zero state leak (`CROSS_SESSION_LEAK_ADMIN: false`), and revoked all temporary test assignments.
- **Network, Storage & Console Hygiene:** `TOTAL_NETWORK_REQUESTS: 145`, `FORBIDDEN_DIRECT_CALLS: 0` (zero direct calls to `:8090`, `:8091`, `:5434`, or `:8081`), `UNCAUGHT_JS_EXCEPTIONS: 0`, `localStorage.length === 0` and `sessionStorage.length === 0` across all sessions. Temporary Vite/Spring Boot daemons and isolated Chrome profile were removed afterward.

---

## 6. Preservation Checks

- `P6B_Hardened6B_DualPath_PlattCal_v1\bundle_manifest.json` SHA-256 unchanged (`DABA4D9094EF4F597068159BAEE8B4614981835FAAB23262AF65B5CFC92176D5`).
- PostgreSQL post-gate state: `session_reviewer_assignments` = `0` rows (all temporary test assignments removed), `recording_sessions` = `4` rows, `model_versions` = `2` rows (`P6B_Hardened6B_DualPath_PlattCal_v1` active).
- Flyway `V1`–`V9`, `.env.example`, M2-A lockfiles, M2-B config, M2-C documentation, frozen research models/data, and `SOMNISENSE Basic` remain untouched.
- M3 has not been started.
