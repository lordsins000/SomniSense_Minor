# SOMNISENSE ADVANCED — M4 Admin Governance, User Management & Audit Operations Implementation Report

**Milestone:** `M4` — Admin Governance, User Management & Audit Operations (`M2 -> M3 -> M4 -> M5 -> M6` roadmap per [M2_G1_REPRODUCIBILITY_AND_PLATFORM_READINESS_AUDIT.md](M2_G1_REPRODUCIBILITY_AND_PLATFORM_READINESS_AUDIT.md#L115-L124))  
**Date:** `2026-12-10`  
**Baseline Preserved:** Frozen M1 model artifacts & runtime bundle (`P6B_Hardened6B_DualPath_PlattCal_v1`), `SOMNISENSE Basic`, Flyway `V1`–`V12`, canonical `somnisense_advanced` (`:5434`) V12 RLS, `ADV_SIM_9001` & `ADV_SIM_9101` clinical data.  
**Status:** **`PASS` (M4 Hardening `M4-Q1`–`M4-Q5` Completed; Targeted Backend Unit + PostgreSQL 19 V12 Tests, Frontend Typecheck/Lint/89 Vitest + `axe-core`/Build & Canonical V12 Baseline Preservation Verified)**

---

## 1. Milestone Scope & Completed Work

### 1.1 Stage M4-A — Backend Governance & Audit Completion (`backend/`)
- **Filterable Audit Logs (`GET /api/v1/audit-logs`):**
  - Updated [`AuditLogRepository.java`](../../../backend/src/main/java/com/somnisense/advanced/repository/AuditLogRepository.java) to extend `JpaSpecificationExecutor<AuditLogEntity>`.
  - Updated [`RegistryAndAuditController.java`](../../../backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java) to accept optional `outcome` (`ALLOW | DENY | ERROR`), `actionType` (case-insensitive substring), and `actorSubject` (case-insensitive substring) filters alongside `limit` (`1..500`, default `50`), escaping SQL `LIKE` wildcards (`\`, `%`, `_`) with explicit escape `'\\'` (`M4-Q1`), while preserving `occurredAt DESC` sorting, `requireActiveAdminActor(auth)`, `AuditOutcome.ALLOW` audit recording, and V12 `audit_logs_select` RLS.
- **OIDC Account Pre-Provisioning (`POST /api/v1/admin/users`):**
  - Added `ProvisionUserRequest` (`ApiDtos.java` with `@Size` bounds `512`/`255`/`255`), `IdentityLifecycleService.provisionUserDto(...)`, and `@PostMapping("/admin/users")` (`GovernanceAdminController.java`, returning `201 Created`).
  - Executes atomically in one `@Transactional` method under the caller's `ROLE_system_admin` context (`V12` `users_insert` permits `ROLE_system_admin` directly and `audit_logs_insert` records `ADMIN_USER_PROVISION` in the same transaction/connection; `M4-Q2`), enforces `PENDING_ACTIVATION` with zero roles, requires `https://` issuer URIs outside `local` dev (`!isLocalDevAutoProvisionEnabled()`), and distinguishes SQLSTATE `23505` unique conflicts (`409 USER_ALREADY_EXISTS`) from non-unique `DataIntegrityViolationException` (`400 INVALID_USER_DATA`).
- **Tenant-Scoped Reviewer Delegation Oversight (`GET /api/v1/admin/assignments`):**
  - Added `AdminReviewerAssignmentResponse` (`ApiDtos.java`), `SessionReviewerAssignmentRepository.findAllWithSessionOrderByAssignedAtDesc()`, `SessionService.listReviewerAssignmentsForAdmin(auth)`, and `@GetMapping("/admin/assignments")` (`GovernanceAdminController.java`).
  - Operates cleanly under V12 `session_reviewer_assignments_select` RLS and `D2`: returns `[]` when no `X-Tenant-ID` is bound and returns exclusively assignments within the bound active tenant when `X-Tenant-ID` is supplied.
- **Local-Profile Foreign `X-Tenant-ID` Harmonization (`IdentityLifecycleService.java`):**
  - Updated [`IdentityLifecycleService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java#L523-L530) (`buildActiveLifecycleDecision`) so explicit `X-Tenant-ID` headers yielding zero active roles under `somnisense-local-dev` project empty Spring Security authorities (`permitWithRolesAndContext`), matching non-local OIDC principals and failing cleanly with HTTP `403` instead of entering `@Transactional` services and tripping PostgreSQL RLS `42501` (`500`).

### 1.2 Stage M4-B — Frontend Active-Tenant Context, Profile Split & Admin Governance UI (`frontend/`)
- **API Client & In-Memory Tenant Context (`X-Tenant-ID`):**
  - Extended [`types/api/index.ts`](../../../frontend/src/types/api/index.ts) with M4 governance DTOs (`TenantResponse`, `CreateTenantRequest`, `UserAccountResponse`, `UserAccountDetailResponse`, `ProvisionUserRequest`, `AccountStatusUpdateRequest`, `GrantTenantMembershipRequest`, `AdminReviewerAssignmentResponse`, `AuditLogFilterParams`).
  - Extended [`client.ts`](../../../frontend/src/lib/api/client.ts) with `'PATCH'` request support, optional `getActiveTenantId()` dependency injecting `X-Tenant-ID` on both `fetch` and `XMLHttpRequest` multipart uploads (never overriding caller headers or sending on `/actuator/health` & `/dev-auth/token`), filtered `listAuditLogs`, `getCurrentAccount`, user/tenant/membership/platform-role governance endpoints, and `listAdminAssignments`.
  - Added in-memory `tenantStore` (`activeTenantId`, `setActiveTenantId`) in [`AuthProvider.tsx`](../../../frontend/src/lib/auth/AuthProvider.tsx) and [`authContext.ts`](../../../frontend/src/lib/auth/authContext.ts) (cleared on sign-out / 401 expiry; never persisted to browser `localStorage` or `sessionStorage`), invalidating cached TanStack queries on tenant switch.
  - Added TanStack Query keys ([`queryKeys.ts`](../../../frontend/src/lib/query/queryKeys.ts)) and hooks ([`useAdminGovernance.ts`](../../../frontend/src/hooks/useAdminGovernance.ts), [`useAuditLogsQuery.ts`](../../../frontend/src/hooks/useAuditLogsQuery.ts), [`hooks/index.ts`](../../../frontend/src/hooks/index.ts)).
- **Clean Split Between User Profile (`/settings`) and Admin Governance (`/admin`):**
  - [`SettingsPage.tsx`](../../../frontend/src/pages/settings/SettingsPage.tsx) (`/settings`, `allowedRoles: SOMNISENSE_ROLES`): Displays verified `/api/v1/auth/me` account lifecycle status, OIDC issuer/subject, platform roles, tenant memberships, active `X-Tenant-ID` switcher (`Default Resolution` or active member tenant / explicit admin UUID), and links to `/admin` strictly for `system_admin`.
  - [`AdminGovernancePage.tsx`](../../../frontend/src/pages/admin/AdminGovernancePage.tsx) (`/admin`, `allowedRoles: ['system_admin']`, hidden from non-admin sidebar in [`SidebarNav.tsx`](../../../frontend/src/components/layout/SidebarNav.tsx#L50)): Four focused tabs:
    - [`UserGovernancePanel.tsx`](../../../frontend/src/components/admin/UserGovernancePanel.tsx): Pre-provision OIDC users, search directory, activate/suspend accounts (self-suspension disabled/blocked), grant/revoke `system_admin` (self-revoke blocked), and grant/revoke tenant memberships.
    - [`TenantGovernancePanel.tsx`](../../../frontend/src/components/admin/TenantGovernancePanel.tsx): List tenants, create tenants (`^[a-z0-9][a-z0-9_-]{1,63}$`), and bind/clear active `X-Tenant-ID` for D2 oversight.
    - [`ReviewerOversightPanel.tsx`](../../../frontend/src/components/admin/ReviewerOversightPanel.tsx): Inspect active-tenant `clinician_reviewer` delegations (`D2` empty-context notice when `X-Tenant-ID` unset), revoke delegations, and deep-link to `/recordings/{sessionId}`.
    - [`AuditGovernancePanel.tsx`](../../../frontend/src/components/admin/AuditGovernancePanel.tsx): Read-only filterable `/api/v1/audit-logs` viewer (`limit`, `outcome`, `actionType`, `actorSubject`, zero edit/delete controls).

---

## 2. Verification Results

### 2.1 Backend PostgreSQL 19 (V1–V12 Testcontainers)
| Test Suite | Command | Result | Notes |
|---|---|---|---|
| `M4ProvisioningValidationUnitTest` | `.\backend\mvnw.cmd -f backend\pom.xml -o "-Dtest=M4ProvisioningValidationUnitTest" test` | **1 run, 0 failed, 0 errors** (`0.715s`) | Verified non-local `https://` OIDC issuer requirement (rejecting `somnisense-local-dev` and `http://`) and SQLSTATE `23514` mapping to `400 INVALID_USER_DATA` |
| `M4AdminGovernanceIntegrationTest` | `.\backend\mvnw.cmd -f backend\pom.xml -o "-Dtest=M4AdminGovernanceIntegrationTest" test` | **1 run, 0 failed, 0 errors** (`4.312s`) | Verified `POST /api/v1/admin/users` (`201`/`409`/`403`/length/`ftp://`), activation, local foreign `X-Tenant-ID` -> `403`, `D2` `/api/v1/admin/assignments` (`403` non-admin, tenant isolation & revocation), non-self `platform-roles` & membership revocation, LIKE wildcard (`%`, `_`) escaping, `ALLOW`/`DENY`/`ERROR` filters, and last-admin self-protection |
| `M3CRlsSpringIntegrationTest` | `.\backend\mvnw.cmd -f backend\pom.xml -o "-Dtest=M3CRlsSpringIntegrationTest" test` | **3 run, 0 failed, 0 errors** | Full V12 RLS + `REQUIRES_NEW` + worker + startup recovery regression clean |
| `M3CPoolSizeOneRlsIntegrationTest` | `.\backend\mvnw.cmd -f backend\pom.xml -o "-Dtest=M3CPoolSizeOneRlsIntegrationTest" test` | **1 run, 0 failed, 0 errors** | Pool-size-1 commit/rollback/connection-eviction checks clean |
| `M3BOidcBffSecurityIntegrationTest` | Prior M4 baseline run *(not re-run after M4-Q edits)* | **6 passed, 3 pre-existing harness failures** | Same `3` pre-V12 unbound `JdbcTemplate` / SQL bootstrap test-harness cases documented in `M3_C_PRE_CUTOVER_READINESS_REPORT.md` |

### 2.2 Frontend Typecheck, Lint, Vitest & Build
| Check | Command | Result |
|---|---|---|
| TypeScript (`tsc -b --noEmit`) | `npm.cmd --prefix frontend run typecheck` | **PASSED (`0` errors)** |
| ESLint (`eslint .`) | `npm.cmd --prefix frontend run lint` | **PASSED (`0` errors, `0` warnings)** |
| Vitest (`vitest run`) | `npm.cmd --prefix frontend run test` | **PASSED (`17` files, `89 / 89` tests, including `axe-core` on `/settings` admin/researcher views and all 4 `/admin` tabs)** |
| Production Build (`vite build`) | `npm.cmd --prefix frontend run build` | **PASSED (`733ms`)** |

### 2.3 Zero-Mutation Live Verification Against Canonical V12 (`127.0.0.1:5434`) & `M4-Q5` Count Note
- Spring Boot (`:8081`, `local` profile, `SPRING_FLYWAY_ENABLED=false`, empty migrator/admin secrets) + Vite (`:5173`):
  - Foreign `X-Tenant-ID` (`researcher.f3` on `/api/v1/sessions`): **`403`** (`BACKEND_ERROR_OR_42501_LINES=0`).
  - Non-admin `/api/v1/admin/users`: **`403`**.
  - Admin `/api/v1/admin/users` (`200`), `/api/v1/admin/tenants` (`200`, `default_research_tenant`), `/api/v1/admin/assignments` (`200 []` with/without `X-Tenant-ID`), filtered `/api/v1/audit-logs?limit=10&outcome=ALLOW&actionType=ADMIN` (`200`), Vite SPA `/admin` & `/settings` (`200`), followed by clean reverse shutdown (`POST_SHUTDOWN_OPEN_PORTS=0`).
- **`M4-Q5` PowerShell 5.1 Reporting Clarification:** The earlier PowerShell live-smoke check logged `ADM_USERS=200 COUNT=1` and `ADM_AUDIT_FILTERED=200 COUNT=1` because `@($json | ConvertFrom-Json).Count` in Windows PowerShell 5.1 wraps an already-deserialized JSON array as `1` single pipeline object when wrapped directly in `@(...)`, rather than counting the elements inside the API JSON array. Direct JSON payload inspection (`$arr = $json | ConvertFrom-Json; $arr.Count`) and `M4` browser/integration checks confirm `GET /api/v1/admin/users` returns the full user directory (including `3` initial local identities plus any provisioned accounts) and `GET /api/v1/audit-logs` returns all matching audit entries.

---

## 3. Remaining Tasks & Next Planned Step

1. **Optional Real-Browser Interactive Smoke (`M4` Polish):** Drive `/settings` (`X-Tenant-ID` switcher) and `/admin` (`Users & Roles`, `Tenants`, `Reviewer Oversight`, `Audit Logs`) interactively via headless Chromium/Playwright if browser screenshot evidence is requested prior to `M5`.
2. **Next Planned Milestone (`M5`):** `M5 — Patient Registry, Clinical Portal & Durable Job Queue` (per `M2_G1` Section 8: patient portal summary endpoints, `patient` role summary views with strict non-clinical disclaimers, durable PostgreSQL `FOR UPDATE SKIP LOCKED` job queue + single-GPU VRAM lease). Separate authorization should be requested before beginning `M5` or any `V13+` migrations.
3. **Open Pre-Existing Operational Condition (from `M3-C`):** Off-device disaster-recovery storage beyond local `I:`/`F:` (`DiskNumber 0`) remains deferred; no Git commits or pushes performed.
