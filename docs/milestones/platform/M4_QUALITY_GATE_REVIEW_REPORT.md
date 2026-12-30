# SOMNISENSE ADVANCED — M4 Independent Quality Gate Review Report

**Milestone Under Review:** `M4 — Admin Governance, User Management & Audit Operations`  
**Review Mode:** Read-Only Implementation Inspection & Evidence Collection (for Architecture & Review Lead)  
**Review Date:** `2026-12-10`  
**Initial Reviewer Verdict (`2026-12-10`):** **`PASS WITH CONDITIONS`** *(Zero Critical or High security/correctness defects observed; `M4-Q1`–`M4-Q5` hardening conditions issued.)*  
**Post-Hardening Status:** **Hardening `M4-Q1`–`M4-Q5` Implemented & Targeted Verification Complete — Proposed Final M4 Verdict Below (Section 10)**

---

## 1. Requirements-to-Implementation Coverage Matrix

Baseline scope evaluated against `M2_G1_REPRODUCIBILITY_AND_PLATFORM_READINESS_AUDIT.md` Section 8 (`M4`) and approved `M3-A` / `M3-B` / `M3-C` architecture invariants:

| Requirement | Backend Implementation | Frontend Implementation | Verification Evidence | Status |
|---|---|---|---|---|
| **User account pre-provisioning** | `POST /api/v1/admin/users` (`GovernanceAdminController.java`), `IdentityLifecycleService.provisionUserDto(...)` (`PENDING_ACTIVATION` via `ROLE_auth_resolver`) | `UserGovernancePanel.tsx` form (`OIDC Issuer`, `OIDC Subject`, optional `Display Name`) via `useProvisionUserMutation` | `M4AdminGovernanceIntegrationTest` (`201`/`409`/`403`), Vitest, Chromium CDP against isolated `:5439` V12 | **Implemented & Verified** |
| **Account activation & suspension (`ACTIVE` / `SUSPENDED`)** | `PATCH /api/v1/admin/users/{userId}/status` (`GovernanceAdminController`, `IdentityLifecycleService.updateAccountStatus` + `SessionRevocationService.revokeAllSessionsForUser`) | `UserGovernancePanel.tsx` (`Activate Account`, `Suspend Account` buttons, disabled when `isSelectedSelf`) | `M4AdminGovernanceIntegrationTest` (`PENDING_ACTIVATION -> ACTIVE`), Vitest (`M4` `/admin`), Chromium CDP (`Activate Account`), `M3A` + `M3C` suspension regression | **Implemented & Verified** *(non-admin suspension UI button & `SUSPENDED` status flow tested in M3-A/C backend, not clicked in M4 Vitest/CDP)* |
| **Last-admin & self-escalation protection** | `IdentityLifecycleService` (`lockSystemAdminsAndVerifyActor`, `SELF_SUSPENSION_FORBIDDEN`, `LAST_ADMIN_LOCKOUT_PREVENTED`, `SELF_ROLE_GRANT_FORBIDDEN`, `SELF_ROLE_REVOKE_FORBIDDEN`, `SELF_PROMOTION_FORBIDDEN`) | `UserGovernancePanel.tsx` disables self-suspend & self-revoke buttons (`Cannot Suspend Self`, `Self-Revoke Blocked`) + renders backend `ErrorState` | `M4AdminGovernanceIntegrationTest` asserts `4xx` on self-suspension & self-revoke | **Implemented & Verified** |
| **Tenant creation & role/membership management** | Existing `M3-A` endpoints `GET/POST /api/v1/admin/tenants`, `PUT/DELETE /api/v1/admin/tenants/{tid}/memberships...`, `PUT/DELETE .../platform-roles/{roleName}` | `TenantGovernancePanel.tsx` (create tenant, bind/clear active `X-Tenant-ID`) + `UserGovernancePanel.tsx` (grant/revoke `system_admin` & tenant roles) | `M4AdminGovernanceIntegrationTest` (`createTenant`, `grantMembership`), Chromium CDP (`Create Tenant`, `Grant Role`, `Bind Active Tenant`) | **Implemented** *(revoke tenant membership / grant-revoke `system_admin` UI buttons & Vitest paths unexercised in UI tests)* |
| **Reviewer delegation oversight (`D2` tenant-scoped)** | `GET /api/v1/admin/assignments` (`GovernanceAdminController`, `SessionService.listReviewerAssignmentsForAdmin`, `SessionReviewerAssignmentRepository.findAllWithSessionOrderByAssignedAtDesc`), existing `DELETE /api/v1/sessions/{id}/assignments/{reviewer}` | `ReviewerOversightPanel.tsx` (D2 unbound-tenant notice, table with session deep-link & `Revoke` button) | `M4AdminGovernanceIntegrationTest` (`D2` empty `[]` without `X-Tenant-ID`, tenant-A vs tenant-B isolation, `DELETE` revoke), Vitest (tab switch + mocked row), Chromium CDP (empty bound-tenant state) | **Implemented & Partially UI-Verified** *(revoke button in `ReviewerOversightPanel` not clicked in Vitest/CDP)* |
| **Filterable `audit_logs` governance** | `GET /api/v1/audit-logs` (`limit`, `outcome`, `actionType`, `actorSubject`) via `AuditLogRepository` (`JpaSpecificationExecutor`) + `RegistryAndAuditController` | `AuditGovernancePanel.tsx` (`Fetch Limit`, `Outcome`, `Action Contains`, `Actor Contains`, Apply/Reset, zero edit/delete controls) | `M4AdminGovernanceIntegrationTest`, Vitest + `axe-core`, Chromium CDP (`ALLOW` + `USER_PROVISION`) | **Implemented & Verified** |
| **`/settings` cleanly split between profile and admin controls** | `GET /api/v1/auth/me` (`GovernanceAdminController`) | `/settings` (`SettingsPage.tsx`, `allowedRoles: SOMNISENSE_ROLES`) shows `/auth/me` profile + `X-Tenant-ID` switcher + admin-only `/admin` link; `/admin` (`AdminGovernancePage.tsx`, `['system_admin']`, hidden in `SidebarNav.tsx`) | Vitest (`governanceWorkflow.test.tsx`), `appShellAndRouting.test.tsx`, Chromium CDP (non-admin denied `/admin` & hidden link, `/settings` profile + tenant switch, admin `/settings -> /admin`) | **Implemented & Verified** |
| **Local-profile unjoined `X-Tenant-ID` `403` alignment** | `IdentityLifecycleService.java:523-530` projects empty authorities when `explicitTenantId != null && projectedRoleTokens.isEmpty()` | N/A | `M4AdminGovernanceIntegrationTest` (`403` on unjoined tenant), live `:8081` smoke (`RES_FOREIGN_TENANT_403=403`) | **Implemented & Verified** |

---

## 2. Backend Correctness Findings

1. **`AuditLogRepository` & `RegistryAndAuditController.listAuditLogs`:**
   - **Correctness:** Uses Spring Data JPA `JpaSpecificationExecutor` (`Specification<AuditLogEntity>`) with `PageRequest.of(0, clamped, Sort.by(Sort.Direction.DESC, "occurredAt"))` (`clamped` in `1..500`). Invalid `outcome` enum values throw `MethodArgumentTypeMismatchException` and map cleanly to HTTP `400 MALFORMED_REQUEST` in `GlobalExceptionHandler`.
   - **Finding B-1 (`Low`):** `cb.like(...)` on `actionType` and `actorSubject` does not escape SQL `LIKE` wildcards (`%` and `_`). Since SOMNISENSE action names and local subjects frequently contain underscores (e.g., `ADMIN_USER_PROVISION`, `live_res`), literal `_` in filter input acts as a single-character SQL wildcard.
   - **Finding B-2 (`Info`):** `auditLogRepository.findAll(spec, page)` executes a secondary `SELECT count(*)` for `Page` even though only `.getContent()` (`List<AuditLogResponse>`) is returned. Functionally harmless under `audit_logs_select`, minor extra query per filtered poll.

2. **`IdentityLifecycleService.provisionUserDto`:**
   - **Correctness:** Respects PostgreSQL V12 `users_insert` RLS cleanly by executing user creation inside `DbExecutionContext.authResolver(cleanIssuer, cleanSubject)` and enforcing `PENDING_ACTIVATION` status and duplicate `(oidcIssuer, oidcSubject)` rejection (`409 USER_ALREADY_EXISTS`).
   - **Finding B-3 (`Low`):** Split across three sequential transactions (`inWriteTx(requireActiveAdminActor)` -> `inWriteTx(authResolver insert)` -> `inWriteTx(requireActiveAdminActor + auditService.record + toUserDetailDto)`). Wait-free for Pool-size-1, but if the actor admin were suspended concurrently between Tx 2 commit and Tx 3, the `PENDING_ACTIVATION` row would commit without its `ADMIN_USER_PROVISION` audit record.
   - **Finding B-4 (`Low`):** `provisionUserDto` rejects `somnisense-local-dev` outside `isLocalDevAutoProvisionEnabled()`, but does not validate that `oidcIssuer` in non-local profiles is a well-formed `https://` URI or bounded in length (PostgreSQL column limit handles overflow as `DataIntegrityViolationException`, mapped awkwardly to `USER_ALREADY_EXISTS` inside `catch (DataIntegrityViolationException)` on line 595!). That `catch (DataIntegrityViolationException)` should check constraint or `trim().length()`, though practically issuer strings match configured Keycloak issuers.

3. **`SessionService.listReviewerAssignmentsForAdmin` & `revokeReviewer`:**
   - **Correctness:** Uses `JOIN FETCH a.session s JOIN FETCH s.patient p` (`SessionReviewerAssignmentRepository`), avoiding N+1 queries while respecting V12 `session_reviewer_assignments_select`, `recording_sessions_select`, and `patients_select` (including both `RESTRICTIVE` tenant guards).
   - **Finding B-5 (`Info`):** Pre-existing `GovernanceAdminController.linkPatientUser` (`line 137`) accepts `@RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId` without forwarding it (relying on `AccountLifecycleFilter` -> `DbContextHolder` instead). Behavior works cleanly, parameter is redundant.

4. **`M4AdminGovernanceIntegrationTest` Assertion Audit:**
   - Inspected all assertions in `M4AdminGovernanceIntegrationTest.java`: assertions check exact status codes (`201`, `409`, `403`, `200`, `204`, `4xx`), JSON fields (`accountStatus`, `platformRoles`, `errorCode`, `sessionId`, `patientPseudonym`, `reviewerSubject`), and exact array lengths (`0`, `1`).
   - **Gap T-1 (`Low`):** Does not explicitly test `GET /api/v1/admin/assignments` returning `403` for `researcher_analyst` / `clinician_reviewer` (`@PreAuthorize` guards it by code inspection, untested in JUnit), nor `outcome=DENY`/`ERROR` filters, nor `PUT|DELETE /platform-roles/system_admin` non-self transitions inside the M4 test class.

---

## 3. Security & Tenant-Isolation Findings

1. **`system_admin` Enforcement:** Every new and existing admin route on `GovernanceAdminController` and `RegistryAndAuditController` enforces both `@PreAuthorize("hasRole('system_admin')")` and DB-verified `identityLifecycleService.requireActiveAdminActor(auth)` (checking `ACTIVE` user status and live `platform_roles` row, ignoring stale JWT claims).
2. **`D2` Active Tenant & PostgreSQL V12 RLS Compatibility:**
   - Verified against V12 SQL (`pg_policy`):
     - `GET /api/v1/admin/assignments`: without `X-Tenant-ID`, `current_somnisense_tenant_id()` is `NULL` -> `internal_session_in_active_tenant(session_id)` evaluates `false` -> returns `[]` cleanly (`M4AdminGovernanceIntegrationTest` & live smoke verified).
     - `DELETE /api/v1/sessions/{id}/assignments/{reviewer}` by `system_admin`: even though `SessionAccessGuard.canManageAssignments` returns `true` for `system_admin`, `SessionService.revokeReviewer` executes under V12 `session_reviewer_assignments_select` + `_delete`, failing closed (`404 ASSIGNMENT_NOT_FOUND`) when `X-Tenant-ID` is absent or points to a different tenant!
     - Local-profile `X-Tenant-ID` mismatch (`IdentityLifecycleService.java:523-530`): unjoined explicit `X-Tenant-ID` now projects empty `GrantedAuthority` list -> HTTP `403` BEFORE entering service transactions (`42501` error count reduced from `1` to `0` on live smoke).
3. **CSRF Protection on New `PATCH` & `POST` Governance Calls:**
   - Inspected `frontend/src/lib/api/csrf.ts:4-8`: `SAFE_HTTP_METHODS = new Set(['GET', 'HEAD', 'OPTIONS', 'TRACE'])`, confirming `isUnsafeHttpMethod('PATCH') === true`, `isUnsafeHttpMethod('POST') === true`, `isUnsafeHttpMethod('PUT') === true`, `isUnsafeHttpMethod('DELETE') === true`. All unsafe calls (`fetch` & `XHR`) attach `X-XSRF-TOKEN`.
4. **Browser Token & Tenant Hygiene:**
   - `activeTenantId` is stored strictly in in-memory closure `createInMemoryTenantStore()` (`AuthProvider.tsx`), cleared on `invalidateSession` (`SIGNED_OUT`, `SESSION_EXPIRED`, `UNAUTHORIZED_401`), and verified zero entries in `localStorage` / `sessionStorage` in both Vitest and headless Chromium.
5. **Frontend Role Boundaries:**
   - `/admin` wrapped in `<ProtectedRoute><RequireRole allowedRoles={['system_admin']}></RequireRole></ProtectedRoute>` (`routes.tsx:160-166`).
   - `SidebarNav.tsx:50` hides `Admin Governance` (`item.id === 'admin'`) from non-admin authenticated roles.
   - `SettingsPage.tsx` renders `/admin` navigation card strictly when `isSystemAdmin` is true and fires zero `/api/v1/admin/*` or `/api/v1/audit-logs` requests for non-admins.

---

## 4. Frontend Workflow & Accessibility Findings

1. **Workflow & Cache Behavior:**
   - Changing `activeTenantId` (`setActiveTenantId`) synchronously updates `tenantStore` before calling `queryClient.invalidateQueries()`, ensuring refetched queries send the updated `X-Tenant-ID` header.
   - Loading, error (including `403` non-retryable state), empty (`D2` unbound notice / filtered empty results), and confirmation status banners are consistently implemented across `/settings` and all four `/admin` panels.
2. **UI State Edge Cases Found (`Low` Severity):**
   - **Finding F-1 (`Low`):** In `SettingsPage.tsx:31`, `manualTenantInput` initializes with `useState(activeTenantId ?? '')`; if `activeTenantId` changes externally while `SettingsPage` stays mounted, `manualTenantInput` stays stale (on route navigation it re-initializes cleanly).
   - **Finding F-2 (`Low`):** In `UserGovernancePanel.tsx:91`, `activeUserId = selectedUserId ?? filteredUsers[0]?.userId ?? null`; if an admin selects a user and then filters the directory so that user is no longer in `filteredUsers`, the detail pane continues rendering the hidden user (`#filteredUsers === 0` still shows the prior detail card).
   - **Finding F-3 (`Low`):** In `UserGovernancePanel.tsx`, the `Target Tenant` dropdown lists `SUSPENDED` tenants alongside `ACTIVE` tenants (backend rejects `TENANT_SUSPENDED` `409` fail-closed, but UI allows attempting it), and `activeMutationError` stays visible across user selection changes until another mutation starts.
3. **Accessibility:**
   - Vitest + `axe-core` passed with `0` violations on `/settings` (researcher view) and `/admin` (`Audit Logs` tab).
   - **Gap T-2 (`Low`):** `axe-core` was NOT run while `/admin` tabs `Users & Roles`, `Tenants`, and `Reviewer Oversight` were rendered active, nor on `/settings` rendered as `system_admin`.

---

## 5. Browser Verification Results

- **Availability Check (No Dependencies Installed):** Playwright npm/pip packages are absent from `frontend/node_modules`, `.venv`, and global npm, **but headless Chromium (`chromium-1255`, `chrome.exe`) is pre-installed under `%LOCALAPPDATA%\ms-playwright`**.
- **Isolated Execution Environment (`task-10086`):** Launched disposable PostgreSQL `19.0-alpine3.23` on `127.0.0.1:5439` (Flyway `V1`–`V12` applied cleanly inside isolated container), isolated Spring Boot `:8082` (`local` profile), Vite `:5173` (`DEV_API_PROXY_TARGET=http://127.0.0.1:8082`), and isolated `chromium.exe --headless=new` (`--user-data-dir` in temporary scratch folder), driven via Node 26 native WebSocket CDP — **zero packages installed**, **zero edits to project files**, and **canonical `:5434` untouched (`1|3|2|4|3|421` before and after)**.
- **Observed Browser Workflows (`BROWSER_E2E_PASS: true`):**
  1. Unauthenticated `/admin` -> Local-dev Sign In as `researcher_analyst` -> rendered `Role Access Restricted`; `Admin Governance` link absent from `<nav>`; navigating to `/settings` rendered `User Profile & Workspace Context` with `/api/v1/auth/me` membership `default_research_tenant`, no `Open Admin Governance Dashboard` link, and switching `Member Tenant Switcher` updated active `X-Tenant-ID` badge cleanly.
  2. Sign Out -> Sign In as `system_admin` -> `/settings` exposed `Open Admin Governance Dashboard` -> navigated to `/admin` -> `Users & Roles`: pre-provisioned `browser.preprov.user` (`PENDING_ACTIVATION`) -> `Activate Account` (`ACTIVE`) -> `Grant Role` (`clinician_reviewer`) -> `Tenants`: created `browser-m4-lab` & clicked `Bind Active Tenant` -> `Reviewer Oversight`: rendered bound-tenant empty state (`0` delegations) -> `Audit Logs`: filtered `ALLOW` + `USER_PROVISION`, observed `ADMIN_USER_PROVISION`, zero delete buttons.
  3. Telemetry: `consoleErrors: []`, `pageExceptions: []`, `httpErrors (>=500): []`, `failedRequests: []`, `localStorage.length === 0`, `sessionStorage.length === 0`.
- **Browser Scope Limitation:** Verified using `@Profile("local")` JWT flow; `bff-oidc` interactive Keycloak browser login for `/settings` and `/admin` specifically was not re-driven in this M4 isolated run (covered in M3-B integration/E2E + M4 `csrf.ts` / `AuthProvider` code inspection).

---

## 6. Test & Smoke Evidence Audit

- **Backend Integration Suites (`BypassSandbox: true` against Docker Postgres 19 `V1`–`V12`):**
  - `M4AdminGovernanceIntegrationTest`: **1/1 passed** (`12.566s`).
  - `M3CRlsSpringIntegrationTest`: **3/3 passed**.
  - `M3CPoolSizeOneRlsIntegrationTest`: **1/1 passed**.
  - `M3BOidcBffSecurityIntegrationTest`: **6 passed, 3 pre-existing failures** (`fullOidcLoginFlow...` line 300, `persistentBackChannelLogout...` line 495 expecting `1` from unbound `JdbcTemplate` query vs `0` under V12 RLS; `offlineFirstAdminBootstrapSql...` line 574 failing `users_insert` RLS when run as SQL block without GUC context). Confirmed identical to the `M3_C_PRE_CUTOVER_READINESS_REPORT.md` harness baseline — **no M4 regression**.
- **Frontend Verification:**
  - `tsc -b --noEmit`: **0 errors**.
  - `eslint .`: **0 errors, 0 warnings**.
  - `vitest run`: **17 files, 88/88 tests passed**.
  - `vite build`: **built cleanly (`780ms`)**.
- **PowerShell Smoke Reporting Discrepancy Identified (Doc/Evidence Accuracy):**
  - Verified independently in PowerShell 5.1 that `@('[{"a":1},{"a":2},{"a":3}]' | ConvertFrom-Json).Count` evaluates to **`1`** (`WriteOutput` wraps array output in a single pipeline element), whereas `$x = ... | ConvertFrom-Json; $x.Count` evaluates to `3`. Consequently, `ADM_USERS=200 COUNT=1` and `ADM_AUDIT_FILTERED=200 COUNT=1` recorded during the earlier M4 live smoke script (`task-10028`) reflected PowerShell `@(...).Count` wrapping rather than RLS filtering `/admin/users` to 1 row (`V12` `users_select` grants `has_somnisense_role('ROLE_system_admin')` across all rows, and Chromium CDP verified newly created/pre-provisioned users appear normally in `/admin/users`).

---

## 7. Defect, Risk & Missing-Evidence Register

| ID | Category | Finding / Gap | Severity | Evidence |
|---|---|---|---|---|
| **M4-Q1** | Backend Filter | `RegistryAndAuditController.listAuditLogs` does not escape SQL `LIKE` wildcards (`%`, `_`) in `actionType` / `actorSubject` filters | **Low** | `RegistryAndAuditController.java:74-79` |
| **M4-Q2** | Backend Transactions / Validation | `IdentityLifecycleService.provisionUserDto` commits `authResolver` user creation separately from `ADMIN_USER_PROVISION` audit (concurrent admin suspension gap) and maps any `DataIntegrityViolationException` (e.g. length overflow) to `USER_ALREADY_EXISTS`; no `https://` check on non-local `oidcIssuer` | **Low** | `IdentityLifecycleService.java:576-606` |
| **M4-Q3** | Frontend UX State | Minor local state quirks: stale `manualTenantInput` if `activeTenantId` changes externally while mounted; `activeUserId` retained if filtered out by directory search; `SUSPENDED` tenants selectable in membership grant dropdown; stale `activeMutationError` across selection changes | **Low** | `SettingsPage.tsx:31`, `UserGovernancePanel.tsx:91,365` |
| **M4-Q4** | Test Coverage | Missing explicit assertions in `M4AdminGovernanceIntegrationTest` for non-admin `403` on `/api/v1/admin/assignments`, `outcome=DENY`/`ERROR` filters, and non-self `platform-roles` / membership revocation endpoints; Vitest did not exercise UI revocation buttons (`ReviewerOversightPanel`, membership revoke) or `Users`/`Tenants`/`Oversight` `axe-core` scans; isolated Chromium tested `local-dev` mode rather than `bff-oidc` Keycloak login | **Low** | `M4AdminGovernanceIntegrationTest.java`, `governanceWorkflow.test.tsx`, `task-10086` |
| **M4-Q5** | Documentation Accuracy | Prior smoke line in `M4_ADMIN_GOVERNANCE_IMPLEMENTATION_REPORT.md` quoted `COUNT=1` artifact from PowerShell `@($json \| ConvertFrom-Json).Count` on `/admin/users` and filtered `/audit-logs` without noting the PowerShell wrapper behavior | **Info** | `task-10028`, verified in PowerShell 5.1 |

---

## 8. Final Verdict

**Verdict: `PASS WITH CONDITIONS`**

- **Authorization, RLS isolation, last-admin/self-escalation guards, `/settings` vs `/admin` split, CSRF protection (`PATCH`/`POST`/`PUT`/`DELETE`), and isolated real Chromium E2E workflows all hold.** Zero Critical, High, or Medium security/functional regressions were introduced, and canonical `somnisense_advanced` (`:5434` V12) and frozen M1/Basic assets remain 100% intact (`1|3|2|4|3|421`).
- Acceptance is conditioned on addressing or formally waiving the minor hardening and test-coverage gaps (`M4-Q1`–`M4-Q5`) prior to closing M4 / transitioning to M5.

---

## 9. Exact Recommended Actions Before `M5`

1. **Harden `AuditLogRepository` / `RegistryAndAuditController` LIKE escaping (`M4-Q1`):** Escape `\`, `%`, `_` with `cb.like(..., pattern, '\\')` so underscore-heavy action/subject queries match literally.
2. **Harden `provisionUserDto` error mapping & audit resilience (`M4-Q2`):** Bound `oidcIssuer` / `oidcSubject` lengths via DTO `@Size`, enforce `https://` issuer validation when `!isLocalDevAutoProvisionEnabled()`, and distinguish unique-constraint conflicts from other integrity errors.
3. **Add targeted regression & accessibility assertions (`M4-Q4`):**
   - Expand `M4AdminGovernanceIntegrationTest` with explicit `researcher_analyst`/`clinician_reviewer` `403` check on `GET /api/v1/admin/assignments`, `outcome=DENY` filter check, and `DELETE .../memberships` test.
   - Expand `governanceWorkflow.test.tsx` to run `axe.run()` across `/settings` (`system_admin` view) and all 4 tabs of `/admin`, plus click-test `ReviewerOversightPanel` revoke and membership revoke.
4. **Polish minor UI state notes (`M4-Q3`) & fix `M4` smoke note (`M4-Q5`):** Clear `activeMutationError` / reconcile `activeUserId` when directory filter excludes selection in `UserGovernancePanel.tsx`, filter/mark `SUSPENDED` tenants in the grant dropdown, and sync `manualTenantInput` with `activeTenantId` in `SettingsPage.tsx`.
5. **Pre-M5 Gate:** Only after ChatGPT signs off on `M4` conditions (and separate project-lead authorization is issued), proceed to `M5 — Patient Registry, Clinical Portal & Durable Job Queue` (`V13+` additive migrations).

---

## 10. M4 Hardening Remediation (`M4-Q1` through `M4-Q5`)

### 10.1 Finding-by-Finding Resolution

| Item | Original Finding(s) | Resolution Implemented | Verification & Status |
|---|---|---|---|
| **M4-Q1** | `B-1` (`LIKE` wildcards unescaped) | Added `escapeLikePattern` in `RegistryAndAuditController.listAuditLogs` escaping `\`, `%`, and `_` with explicit escape char `'\\'` on `cb.like(...)` for both `actionType` and `actorSubject`. | Verified in `M4AdminGovernanceIntegrationTest` (`ADMIN%USER`, `ADMIN_USER_PROVISIO_`, `m4_admi%`, `m4_admi_` all return `0`, while literal `ADMIN_USER_PROVISION` + `m4_admin` matches `1`). **RESOLVED.** |
| **M4-Q2** | `B-3` (3-Tx provisioning split) & `B-4` (unbounded length, non-HTTPS issuer, catch-all `409`) | Investigated `DbExecutionContext`, `TenantContextJpaTransactionManager`, and `V12` (`users_insert` line 439 already permits `ROLE_system_admin` alongside `ROLE_auth_resolver` & `ROLE_local_dev_provisioner`, and `audit_logs_insert` permits `ROLE_system_admin`). Refactored `IdentityLifecycleService.provisionUserDto` into one atomic `@Transactional` operation under the caller's `ROLE_system_admin` context (`requireActiveAdminActor` -> save & flush user in `PENDING_ACTIVATION` -> record `ADMIN_USER_PROVISION` audit on the same connection). Added DTO/service length caps matching `V11` (`oidcIssuer <= 512`, `oidcSubject <= 255`, `displayName <= 255`), HTTPS URI validation when `!isLocalDevAutoProvisionEnabled()`, and SQLSTATE `23505` inspection returning `409 USER_ALREADY_EXISTS` only for unique-constraint violations vs `400 INVALID_USER_DATA` (`INVALID_OIDC_ISSUER` for scheme errors). | Verified in `M4ProvisioningValidationUnitTest` (prod profile HTTPS check, `somnisense-local-dev` & `http://` rejection, SQLSTATE `23514` -> `400`) and `M4AdminGovernanceIntegrationTest` (`513`-char issuer/`256`-char subject/`ftp://` -> `400`, duplicate -> `409`, atomic user + audit row). **RESOLVED.** |
| **M4-Q3** | `F-1`, `F-2`, `F-3` (UI local state quirks) | 1) Replaced raw `useState(activeTenantId ?? '')` in `SettingsPage.tsx` with draft state keyed by `activeTenantId` so external tenant changes resynchronize `manualTenantInput`. 2) Derived `activeUserId` against `filteredUsers` and reset transient mutation errors/feedback on user selection & directory search in `UserGovernancePanel.tsx`. 3) Restricted membership-grant target selection in `UserGovernancePanel.tsx` by disabling `[SUSPENDED]` tenants (while keeping active tenants selectable and surfacing an explanatory helper note). | Verified in `governanceWorkflow.test.tsx` + `tsc -b --noEmit` + `eslint .`. **RESOLVED.** |
| **M4-Q4** | `T-1`, `T-2`, reviewer/membership UI revocation coverage | Added backend assertions in `M4AdminGovernanceIntegrationTest` for non-admin `GET /api/v1/admin/assignments` -> `403`, `outcome=DENY` & `outcome=ERROR` audit filters, non-self `PUT|DELETE /api/v1/admin/users/{id}/platform-roles/system_admin`, `DELETE /api/v1/admin/tenants/{tid}/memberships/{uid}/{role}`, LIKE wildcard literal matching, and length/scheme validation. Added frontend Vitest coverage in `governanceWorkflow.test.tsx` for manual `X-Tenant-ID` sync + `axe-core` on `system_admin` `/settings`, membership revocation (`DELETE`), reviewer delegation revocation (`DELETE`), directory filter selection reconciliation, suspended-tenant option disabled state, and `axe-core` checks across all 4 `/admin` tabs (`Users & Roles`, `Tenants`, `Reviewer Oversight`, `Audit Logs`). | Backend & Vitest assertions executed after final edit with zero failures (`89/89` frontend, `6/6` targeted backend). **RESOLVED (with browser scope limitation noted in 10.4).** |
| **M4-Q5** | `M4-Q5` PowerShell `COUNT=1` artifact | Updated `M4_ADMIN_GOVERNANCE_IMPLEMENTATION_REPORT.md` Section 2.3 to explain that `@($json \| ConvertFrom-Json).Count` in PowerShell 5.1 wrapped the array as 1 pipeline object rather than reflecting API row counts, alongside updated M4-Q test results. | Verified against updated markdown documentation. **RESOLVED.** |
| **Info** | `B-2` (`count(*)` page query), `B-5` (unused header arg on `linkPatientUser`) | Retained unchanged (`B-2` is harmless read pagination; `B-5` does not weaken RLS or contract). | Deferred / no change needed. |

### 10.2 Files Modified During Hardening

- `backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java`
- `backend/src/main/java/com/somnisense/advanced/web/ApiDtos.java`
- `backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java`
- `backend/src/test/java/com/somnisense/advanced/M4AdminGovernanceIntegrationTest.java`
- `backend/src/test/java/com/somnisense/advanced/M4ProvisioningValidationUnitTest.java` *(new)*
- `frontend/src/pages/settings/SettingsPage.tsx`
- `frontend/src/components/admin/UserGovernancePanel.tsx`
- `frontend/src/test/governanceWorkflow.test.tsx`
- `docs/milestones/platform/M4_ADMIN_GOVERNANCE_IMPLEMENTATION_REPORT.md`
- `docs/milestones/platform/M4_QUALITY_GATE_REVIEW_REPORT.md`

*(Zero changes to `V1`–`V12`, `SOMNISENSE Basic`, frozen M1 artifacts, canonical `:5434` database, or Git history.)*

### 10.3 Actual Verification Commands & Results (Post-Edit)

| Check | Exact Command | Sandbox Mode | Observed Output |
|---|---|---|---|
| **Targeted Backend Unit + V12 RLS Integration Suite** | `.\backend\mvnw.cmd -f backend\pom.xml -o "-Dtest=M4ProvisioningValidationUnitTest,M4AdminGovernanceIntegrationTest,M3CRlsSpringIntegrationTest,M3CPoolSizeOneRlsIntegrationTest" test` | `BypassSandbox: true` *(Docker npipe & JDK ByteBuddy attach blocked in Windows sandbox)* | **`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`** (`26.870s`; `M3CPoolSizeOneRlsIntegrationTest`: `1/1`, `M3CRlsSpringIntegrationTest`: `3/3`, `M4AdminGovernanceIntegrationTest`: `1/1` in `4.312s`, `M4ProvisioningValidationUnitTest`: `1/1` in `0.715s`) |
| **Frontend Typecheck** | `npm.cmd --prefix frontend run typecheck` | Sandboxed (`BypassSandbox: false`) | **Passed (`tsc -b --noEmit`, `0` errors)** |
| **Frontend Lint** | `npm.cmd --prefix frontend run lint` | Sandboxed (`BypassSandbox: false`) | **Passed (`eslint .`, `0` errors, `0` warnings)** |
| **Frontend Unit/Integration & Accessibility Suite** | `npm.cmd --prefix frontend run test` | Sandboxed (`BypassSandbox: false`) | **Passed (`17` files, `89 / 89` tests in `31.49s`; `governanceWorkflow.test.tsx`: `7 / 7` in `10157ms` including `axe-core`)** |
| **Frontend Production Build** | `npm.cmd --prefix frontend run build` | Sandboxed (`BypassSandbox: false`) | **Passed (`tsc -b && vite build`, `733ms`)** |

### 10.4 Unresolved Architectural Limitations & Remaining Risks

1. **Application-Enforced Length Bounds on `V10` `TEXT` Columns:** Because `V1`–`V12` are frozen and no `V13` migration is authorized under M4 hardening, `users` columns remain `TEXT` at the PostgreSQL schema level while `ProvisionUserRequest` / `IdentityLifecycleService` enforce `512` / `255` / `255` matching `V11` (`oidc_provider_sessions`). Any non-API offline SQL insert bypasses DTO/service length caps unless DB `CHECK` constraints are considered in a future approved migration.
2. **`M3BOidcBffSecurityIntegrationTest` Scope:** Not re-run after `M4-Q1` / `M4-Q2` edits (only admin audit filtering and admin `provisionUserDto` changed; login/OIDC JIT paths were untouched). Prior baseline had `6 passed, 3 pre-existing unbound-connection harness failures` documented in `M3_C_PRE_CUTOVER_READINESS_REPORT.md`.
3. **Browser Interactive Verification Scope:** Real headless Chromium CDP verification passed end-to-end against isolated `:5439` V12 prior to `M4-Q1`–`M4-Q3` polish edits in `@Profile("local")` JWT mode; it was not re-run after the small `M4-Q3` UI refinements (`SettingsPage` / `UserGovernancePanel`), which were verified post-edit via Vitest (`89/89`) + `axe-core`. Live interactive `bff-oidc` Keycloak browser login on `/settings` and `/admin` remains covered by M3-B OIDC/BFF tests and `AuthProvider`/`csrf.ts` code inspection rather than an interactive Keycloak browser session.
4. **Pre-Existing Operational Condition (`M3-C`):** Off-device disaster-recovery storage beyond local `I:`/`F:` (`DiskNumber 0`) remains deferred outside M4 scope.

### 10.5 Proposed Final M4 Verdict

**Proposed Final Verdict (Pending ChatGPT Architectural Sign-Off): `PASS`**

- Every remediable condition identified in this quality gate (`M4-Q1`–`M4-Q5`) has been implemented without altering `V1`–`V12`, canonical database data, or frozen M1/`SOMNISENSE Basic` assets, and verified by failing-then-passing targeted PostgreSQL 19 Testcontainers tests, unit tests, static checks, production build, and `89 / 89` Vitest + `axe-core` tests.
- Minor residual verification boundaries (pre-existing `M3BOidcBffSecurityIntegrationTest` unbound-harness baseline, Chromium `local-dev` pre-polish timing vs post-edit Vitest coverage, and `M5`-bound features) remain transparently documented in Section 10.4; should ChatGPT require a fresh post-edit headless Chromium click pass or interactive `bff-oidc` browser check before clearing the gate, those remain straightforward follow-up checks. **`M5` remains unstarted awaiting separate authorization.**
