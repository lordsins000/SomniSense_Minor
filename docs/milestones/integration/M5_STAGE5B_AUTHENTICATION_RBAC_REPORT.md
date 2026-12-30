# SOMNISENSE ADVANCED — M5 Stage 5B Authentication & RBAC Integration Report

**Date:** 2026-12-11  
**Milestone:** M5 — Stage 5B (Authentication & RBAC Integration)  
**Target Stack:** Stage 5A live services (`127.0.0.1:5173` -> `127.0.0.1:8081` -> `127.0.0.1:5435`, isolated PostgreSQL 19 V13)  
**Mode Tested:** Spring Boot `local` profile (`somnisense.security.local-dev-auth-enabled=true`, `somnisense.security.oidc.enabled=false`); Keycloak stopped  
**Overall Verdict:** **PASS WITH OBSERVED CONDITIONS / BLOCKED BROWSER CHECK**

---

## 1. Executive Summary & Verdicts by Area

| Area | Task | Verdict | Key Evidence / Notes |
| :--- | :---: | :--- | :--- |
| Local Auth Bootstrap & Provisioning | 1 | **PASS** | `POST /dev-auth/token` rejects invalid roles (`400 INVALID_DEV_ROLE`), provisions `ACTIVE` users under `somnisense-local-dev` + `default_research_tenant` / `system_admin`; `POST /api/v1/admin/users` pre-provisions `PENDING_ACTIVATION` (`201`) |
| Login, Logout, Session Handling & `/auth/me` | 2 | **PASS** | `/api/v1/auth/me` returns exact lifecycle status, platform roles, and tenant memberships; `/api/v1/auth/csrf` sets `XSRF-TOKEN` (`Path=/`, `SameSite=Lax`); `POST /api/v1/auth/logout` returns `200` and logs `AUTH_LOGOUT:ALLOW` (stateless Bearer JWTs remain valid until 900s `exp` or account suspension) |
| Five-Role Live Matrix (`system_admin`, `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `patient`) | 3, 4 | **PASS** | 50-cell live HTTP matrix through `:5173` proxy plus unassigned/assigned reviewer isolation (`403` -> `200` -> `204` revoke -> `0` rows) |
| Protected Frontend Routes (UI) | 4 | **BLOCKED (Live Browser) / PASS (Code)** | `chrome_devtools` MCP failed (`DevToolsActivePort` ENOENT on host Chrome); frontend `ProtectedRoute`, `RequireRole`, and `routes.tsx` verified by source inspection |
| Invalid, Tampered, Forged-Expired & Insufficient Tokens | 5 | **PASS (Partial on Natural Clock Expiry)** | Missing auth, malformed Bearer, tampered signature, forged wrong-key expired JWT, `Basic` auth, and unknown routes all rejected `401`; 900s genuine-token natural clock expiry was not waited out in real time |
| Tenant Switching & Cross-Tenant `X-Tenant-ID` Isolation | 6 | **PASS** | `400 INVALID_TENANT_ID` on non-UUID header; `403` on unauthorized cross-tenant reads/writes; isolated Tenant B session/patient visibility; M3-C D2 explicit `X-Tenant-ID` enforced for `system_admin` (`0` rows without header, `1` with `T1`) |
| Suspended Users & Suspended Tenants | 7 | **PASS (With API Gap Noted)** | `SUSPENDED` & `PENDING_ACTIVATION` users denied (`403 ACCOUNT_SUSPENDED` / `ACCOUNT_PENDING_ACTIVATION`) while `/auth/logout` stays `200`; last `system_admin` self-suspend blocked (`409`); suspended tenant blocks reads/writes (`403`) & admin membership grants (`409 TENANT_SUSPENDED`); no REST endpoint exists to suspend/unsuspend a tenant |
| Audit Events & Patient/Staff Route Separation | 8 | **PASS** | `GET /api/v1/audit-logs` (`system_admin` only; `403` for other 4 roles) returned 150 records across 23 distinct `(actionType, outcome)` pairs; staff blocked from `/api/v1/patient/**` (`403`) and `patient` blocked from `/sessions`, `/patients`, `/admin/**`, `/audit-logs` (`403`) |

---

## 2. Boundary & Stack Preservation

- **Running stack preserved:** Daemon `task-11803` (`5173`, `8081`, `8090`, `8091`) remained `RUNNING` throughout Stage 5B.
- **Database preservation:** Isolated `127.0.0.1:5435` remains at Flyway `13|13`; canonical `127.0.0.1:5434` (`somnisense-advanced-postgres`) remains completely untouched at Flyway `12|12`.
- **No source, migration, `.env`, or frozen M1 changes:** Zero workspace code edits were performed.

---

## 3. Detailed Live Verification Evidence

### 3.1 Local Authentication Bootstrap, `/auth/me`, `/auth/csrf`, `/auth/logout`

Inspected implementation: [LocalDevAuthController.java](../../../backend/src/main/java/com/somnisense/advanced/web/LocalDevAuthController.java), [LocalJwtService.java](../../../backend/src/main/java/com/somnisense/advanced/security/LocalJwtService.java), [AuthController.java](../../../backend/src/main/java/com/somnisense/advanced/web/AuthController.java), [SecurityConfig.java](../../../backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java), [AccountLifecycleFilter.java](../../../backend/src/main/java/com/somnisense/advanced/security/AccountLifecycleFilter.java), [IdentityLifecycleService.java](../../../backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java).

- **Invalid dev role rejection:** `POST http://127.0.0.1:5173/dev-auth/token` with `{"subject":"stage5b.invalid","roles":["superuser"]}` -> HTTP `400`, `errorCode: "INVALID_DEV_ROLE"`.
- **Provisioned test accounts via documented `/dev-auth/token` endpoint (`iss="somnisense-local-dev"`, `expiresInSeconds=900`):**
  - `stage5b.admin` (`system_admin`): `/api/v1/auth/me` -> `200`, `accountStatus: ACTIVE`, `platformRoles: [system_admin]`, `tenantMemberships: []`.
  - `stage5b.researcher` (`researcher_analyst`): `/api/v1/auth/me` -> `200`, `ACTIVE`, `tenantMemberships: [default_research_tenant:researcher_analyst:ACTIVE]`.
  - `stage5b.reviewer` (`clinician_reviewer`): `/api/v1/auth/me` -> `200`, `ACTIVE`, `tenantMemberships: [default_research_tenant:clinician_reviewer:ACTIVE]`.
  - `stage5b.operator` (`ml_operator`): `/api/v1/auth/me` -> `200`, `ACTIVE`, `tenantMemberships: [default_research_tenant:ml_operator:ACTIVE]`.
  - `stage5b.patient` (`patient`): `/api/v1/auth/me` -> `200`, `ACTIVE`, `tenantMemberships: [default_research_tenant:patient:ACTIVE]`.
- **Pre-provisioned pending user via admin governance API:** `POST /api/v1/admin/users` (`oidcIssuer: "https://idp.somnisense.test/realms/somnisense"`, `oidcSubject: "stage5b.pending"`) -> `201`, `accountStatus: PENDING_ACTIVATION`.
- **CSRF bootstrap:** `GET /api/v1/auth/csrf` -> `200`, `{"headerName":"X-XSRF-TOKEN","parameterName":"_csrf",...}` with `Set-Cookie: XSRF-TOKEN=...; Path=/; SameSite=Lax`.
- **Logout behavior:** `POST /api/v1/auth/logout` with `stage5b.operator` Bearer token -> `200`, `{"loggedOut":true,"idpLogoutUrl":null}`, and emits `AUTH_LOGOUT:ALLOW` to `audit_logs`. Calling `GET /api/v1/auth/me` afterward with the same stateless Bearer token still returned `200` (expected because `bearerApiFilterChain` is stateless and client `createLocalDevAuthAdapter.signOut()` clears in-memory browser token/tenant/query state rather than issuing server-side JWT blocklists; OIDC BFF mode uses server-side Spring Session JDBC revocation).

### 3.2 Five-Role Backend Endpoint Authorization Matrix (via `http://127.0.0.1:5173` proxy)

| Endpoint | `system_admin` | `researcher_analyst` | `clinician_reviewer` | `ml_operator` | `patient` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| `GET /api/v1/auth/me` | `200` | `200` | `200` | `200` | `200` |
| `GET /api/v1/models` | `200` | `200` | `200` | `200` | `200` *(0 rows via RLS)* |
| `GET /api/v1/sessions` | `200` | `200` | `200` | `403` | `403` |
| `POST /api/v1/sessions` (valid DTO) | `403` | `201` | `403` | `403` | `403` |
| `GET /api/v1/patients` | `200` | `200` | `200` | `403` | `403` |
| `POST /api/v1/patients` (valid DTO) | `201` | `201` | `403` | `403` | `403` |
| `GET /api/v1/audit-logs` | `200` | `403` | `403` | `403` | `403` |
| `GET /api/v1/admin/users` | `200` | `403` | `403` | `403` | `403` |
| `GET /api/v1/admin/tenants` | `200` | `403` | `403` | `403` | `403` |
| `GET /api/v1/patient/summary` | `403` | `403` | `403` | `403` | `403` *(`PATIENT_PORTAL_LINK_REQUIRED`)* |
| `GET /api/v1/patient/consent` | `403` | `403` | `403` | `403` | `200` *(`linked: false`, `effectiveStatus: NONE`)* |

- **DTO validation note:** Earlier probes with incomplete request payloads returned `400 VALIDATION_ERROR` / `MALFORMED_REQUEST` prior to `@PreAuthorize` AOP checks; all POST cells above were re-executed with valid DTO payloads (`CreateSessionRequest` and `CreatePatientRequest`) to verify true role enforcement.
- **Model registry & patient separation:** `GET /api/v1/models` uses `@PreAuthorize("isAuthenticated()")` ([RegistryAndAuditController.java](../../../backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java#L46-L55)) so `patient` receives HTTP `200`, while V12 `model_versions_select` RLS ([V12](../../../backend/src/main/resources/db/migration/V12__rls_context_helpers_and_policies.sql#L398-L403)) omits `ROLE_patient` and returns `0` rows (`[]`) versus `2` rows for `researcher_analyst`. Frontend [routes.tsx](../../../frontend/src/app/routes.tsx#L32-L37) separately restricts `/research` from `patient`.
- **Reviewer assignment isolation & M3-C Decision D2 (`system_admin`):**
  - `GET /api/v1/sessions` as `stage5b.admin` without `X-Tenant-ID` returned `0` rows; with `X-Tenant-ID: 00000000-0000-4000-8000-000000000001` returned `1` session.
  - `stage5b.reviewer` attempting `GET /api/v1/sessions/{t1SessionId}` before assignment -> `403` (and `0` rows in list).
  - After admin assignment (`PUT /api/v1/sessions/{t1SessionId}/assignments` with `X-Tenant-ID`) -> `200`, reviewer sees `1` session and `GET` detail `200`.
  - After admin removal (`DELETE`) -> `204`, reviewer list drops back to `0` sessions.

### 3.3 Invalid, Tampered & Malformed Authentication Tokens

| Probe | Endpoint | Observed Result |
| :--- | :--- | :--- |
| No `Authorization` header | `GET /api/v1/auth/me`, `GET /api/v1/models` | `401` |
| Malformed Bearer (`Bearer not.a.jwt`) | `GET /api/v1/auth/me` | `401` |
| Tampered signature on live `/dev-auth/token` JWT | `GET /api/v1/auth/me` | `401` |
| Wrong-key signed JWT with `exp = now - 600s` | `GET /api/v1/auth/me` | `401` |
| `Authorization: Basic ...` header | `GET /api/v1/models` | `401` |
| Unmatched path direct to `127.0.0.1:8081/nonexistent-route` | `GET /nonexistent-route` | `401` (`anyRequest().denyAll()`) |

- **Gap/Limitation:** `LocalDevAuthController` hardcodes `900L` (15 minutes) and `LocalJwtService` enforces a minimum `60L` TTL, so natural clock expiration of an authentic server-signed local token was not waited out live.

### 3.4 Tenant Switching & Cross-Tenant `X-Tenant-ID` Isolation

- **Malformed `X-Tenant-ID: bad-uuid`:** `GET /api/v1/sessions` -> `400`, `{"errorCode":"INVALID_TENANT_ID","detail":"X-Tenant-ID header must be a valid UUID.",...}` (verified identically on direct `:8081` and proxy `:5173`).
- **Tenant A (`default_research_tenant`) vs Tenant B (`stage5b_tenant_b`):**
  - `stage5b.t1only` (`researcher_analyst` in `T1` only) with `X-Tenant-ID: <Tenant B>`: `GET /sessions` -> `403`, `POST /sessions` -> `403`, `POST /patients` -> `403`.
  - `stage5b.tenantb.researcher` (T1 membership revoked via `DELETE /admin/tenants/{T1}/memberships/...`, `researcher_analyst` granted in `Tenant B`): creates session (`201`) and patient (`201`) in `Tenant B`; lists only `Tenant B` session (`t2Count=1`, `t1Count=0` relative to T1); attempting `X-Tenant-ID: T1` returns `403`.
- **Multi-tenant multi-role probe in `local-dev` mode:**
  - `stage5b.researcher` (who holds `researcher_analyst` in `T1` and was granted `clinician_reviewer` in `Tenant B`) queried `Tenant B` (`X-Tenant-ID: <Tenant B>`): `POST /sessions` -> `403 TENANT_MEMBERSHIP_REQUIRED`, `POST /patients` -> `403 TENANT_MEMBERSHIP_REQUIRED`, `GET /patients/{t2PatId}/consent` -> `404 PATIENT_NOT_FOUND`, `POST /patients/{t2PatId}/consent` -> `404 PATIENT_NOT_FOUND`.
  - **Code-level observation:** In [IdentityLifecycleService.java](../../../backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java#L529-L530), for `LOCAL_DEV_ISSUER` tokens only, controller Spring Security `authorities` are replaced only when `projectedRoleTokens.isEmpty()` (`!LOCAL_DEV_ISSUER` / OIDC always refreshes `authorities`). Thus, in `local-dev` mode, when a caller holds a non-empty distinct role in `Tenant B` (`ROLE_clinician_reviewer`), `@PreAuthorize` still sees the JWT's `ROLE_researcher_analyst` claim while `DbExecutionContext` binds `ROLE_clinician_reviewer` in PostgreSQL; V12 RLS + service checks still prevent data read/mutation (`403`/`404`), though endpoints without an explicit Java membership pre-check fail closed via RLS as `404 PATIENT_NOT_FOUND` rather than `403 Access denied`.

### 3.5 Pending Accounts, Suspended Users, Last-Admin Guard & Suspended Tenants

- **`PENDING_ACTIVATION` user (`stage5b.pendtest`):**
  - `GET /api/v1/auth/me` -> `200` (`accountStatus: PENDING_ACTIVATION`).
  - `GET /api/v1/sessions` -> `403` (`ACCOUNT_PENDING_ACTIVATION`).
  - `POST /api/v1/auth/logout` -> `200`.
- **Last-admin protection:** `PATCH /api/v1/admin/users/{adminId}/status` (`SUSPENDED`) -> `409 LAST_ADMIN_LOCKOUT_PREVENTED`.
- **Suspended user (`stage5b.operator` -> `SUSPENDED` via Admin PATCH):**
  - `GET /api/v1/auth/me` -> `403`, `errorCode: "ACCOUNT_SUSPENDED"`.
  - `GET /api/v1/models` -> `403`, `errorCode: "ACCOUNT_SUSPENDED"`.
  - `POST /api/v1/auth/logout` -> `200` (remains reachable per `AccountLifecycleFilter`).
  - Reactivating to `ACTIVE` immediately restored `GET /api/v1/models` -> `200`.
- **Suspended tenant (`stage5b_susp_tenant`):**
  - Created via `POST /api/v1/admin/tenants` (`201`) and granted `researcher_analyst` to `stage5b.researcher` (`GET /sessions` -> `200`).
  - Transitioned `tenant_status = 'SUSPENDED'` on `:5435` as `somnisense_pg_admin` (because [GovernanceAdminController.java](../../../backend/src/main/java/com/somnisense/advanced/web/GovernanceAdminController.java) exposes no tenant-status update endpoint).
  - Subsequent requests with `X-Tenant-ID: <suspTid>`: `GET /sessions` -> `403`, `POST /sessions` -> `403`, `POST /patients` -> `403`, `PUT /admin/tenants/{suspTid}/memberships` -> `409 TENANT_SUSPENDED`.

### 3.6 Audit Logs & Frontend Protected Route Inspection

- **Audit log verification:** `GET /api/v1/audit-logs?limit=150` as `stage5b.admin` returned `200` (`150` rows) containing both `ALLOW` and `DENY` records across 23 distinct action/outcome pairs: `AUDIT_LOG_QUERY:ALLOW`, `HTTP_POST:DENY`, `HTTP_GET:DENY`, `MODEL_LIST:ALLOW`, `ADMIN_USER_STATUS_ACTIVE:ALLOW`, `AUTH_LOGOUT:ALLOW`, `ADMIN_USER_STATUS_SUSPENDED:ALLOW/DENY`, `ADMIN_USER_STATUS_PENDING_ACTIVATION:ALLOW`, `PATIENT_CREATE:ALLOW/DENY`, `SESSION_CREATE:ALLOW/DENY`, `ADMIN_TENANT_ROLE_GRANT:ALLOW`, `ADMIN_TENANT_ROLE_REVOKE:ALLOW`, `ADMIN_TENANTS_LIST:ALLOW`, `ADMIN_USERS_LIST:ALLOW`, `ADMIN_TENANT_CREATE:ALLOW`, `ADMIN_USER_PROVISION:ALLOW`, `PATIENT_CONSENT_READ:ALLOW`, `PATIENT_SUMMARY_READ:DENY`, `SESSION_LIST:ALLOW`, `PATIENT_LIST:ALLOW`.
- **Frontend UI route guards inspected:** [routes.tsx](../../../frontend/src/app/routes.tsx), [ProtectedRoute.tsx](../../../frontend/src/components/auth/ProtectedRoute.tsx), and [RequireRole.tsx](../../../frontend/src/components/auth/RequireRole.tsx) enforce separate `patient` (`/patient-portal`), clinical/research (`/recordings`, `/simulator`, `/signal-quality`, `/inference-runs`, `/event-analysis`, `/patients`, `/research`), and `system_admin` (`/admin`) route gates, plus `PENDING_ACTIVATION` / `SUSPENDED` UI lockouts with `Sign Out`.
- **Live Browser Verification Status (`BLOCKED`):** Invoking the `browser` subagent failed before navigation because `chrome_devtools` could not find `C:\Users\LORD\AppData\Local\Google\Chrome\User Data\DevToolsActivePort` (`ENOENT`), and attaching to or modifying the user's personal Chrome profile is prohibited.

---

## 4. Findings & Open Conditions Summary

1. **BLOCKED Check — Real-Browser UI Flow:** Interactive Chrome verification of `/admin`, `/patients`, `/patient-portal`, and UI Sign In/Sign Out in Stage 5B could not execute (`chrome_devtools` remote debugging unavailable). API + Vite `:5173` proxy routing and frontend guard source code were verified.
2. **Operational Gap — Missing Tenant Status Admin Endpoint:** `GovernanceAdminController` provides `GET/POST /api/v1/admin/tenants` without a `PATCH /api/v1/admin/tenants/{tenantId}/status` endpoint for suspending/reactivating tenants via HTTP.
3. **Behavioral Nuance — `local-dev` Cross-Tenant Multi-Role Authority Refresh ([IdentityLifecycleService.java#L529-L530](../../../backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java#L529-L530)):** When a `somnisense-local-dev` user has different roles in Tenant A and Tenant B, controller `@PreAuthorize` retains JWT role claims if `projectedRoleTokens` in Tenant B is non-empty; service checks and V12 RLS still fail closed (`403`/`404`). Production/OIDC tokens are unaffected (always refreshed from DB).
4. **Limitation — Natural 900s Token Expiry & `local-dev` Stateless Logout:** Valid local JWT natural clock expiration (`900s`) was not waited out live; stateless local JWTs remain accepted until expiry unless the account is suspended (`403 ACCOUNT_SUSPENDED`), whereas OIDC BFF mode revokes PostgreSQL server sessions.
