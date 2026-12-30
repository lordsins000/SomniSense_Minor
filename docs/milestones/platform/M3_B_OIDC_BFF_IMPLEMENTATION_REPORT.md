# SOMNISENSE ADVANCED — M3-B OIDC Authentication & BFF Implementation Report

**Milestone:** `M3-B — OIDC Authentication and BFF Implementation`  
**Status / Verdict:** **PASS** *(Independent Security Auditor Re-Audit Verdict: **PASS** — zero unresolved blocking security findings; `I1`–`I5` verified)*  
**Scope Boundary:** OIDC Authorization Code + PKCE BFF, Spring Session JDBC, persistent OIDC back-channel logout correlation, SPA CSRF protection, offline first-admin bootstrap, and Keycloak 26.8.2 `oidc-test` local profile. **M3-C PostgreSQL Row-Level Security (RLS), `SET LOCAL` tenant context, hosted cloud deployment, and production multi-tenant isolation claims remain OUT OF SCOPE.**

---

## 1. Summary of Implemented Deliverables (`I1`–`I5`)

### I1 — Isolated Keycloak Identity Infrastructure
- Added opt-in `oidc-test` profile in [`docker-compose.yml`](../../../docker-compose.yml) with digest-pinned `postgres:18-alpine@sha256:4239b4eefbca93fc6c8acc998198c6fdccfdf74d1c05f4aebf882998bdc01411` (`keycloak_db`, `256m` memory limit, internal bridge network only) and `quay.io/keycloak/keycloak:26.8.2@sha256:b12c63c23040beff917078db3d32acfefae21383dc96362cd4b47dd7a9e3ec43` (`--cache=local`, `1024m` memory limit, `-Xms256m -Xmx512m`, loopback bind `127.0.0.1:8180:8080`, `KC_HOSTNAME=http://127.0.0.1:8180`).
- Created closed-enrollment realm template [`infra/keycloak/realm-somnisense-research.json`](../../../infra/keycloak/realm-somnisense-research.json) (`registrationAllowed=false`, `rememberMe=false`, `resetPasswordAllowed=false`, brute-force lockout, TOTP `HmacSHA256` & WebAuthn policies, confidential client `somnisense-bff-client` with PKCE `S256`, back-channel logout URL, `somnisense-advanced-api` audience mapper, and fail-safe `"sslRequired": "all"` default in VCS).
- Created repeatable bootstrap automation [`infra/keycloak/bootstrap-oidc-test.ps1`](../../../infra/keycloak/bootstrap-oidc-test.ps1) enforcing GPU inference port `8090` co-residency guardrails, Unix-socket DB password synchronization, and ephemeral `kc.sh bootstrap-admin user` recovery across cold starts without storing passwords in `.env`, Git, or logs.

### I2 — Spring Boot BFF, Flyway `V11`, & Session Correlation
- Added `org.springframework.boot:spring-boot-starter-security-oauth2-client` and `org.springframework.boot:spring-boot-starter-session-jdbc` in [`backend/pom.xml`](../../../backend/pom.xml).
- Created additive Flyway migration [`V11__oidc_bff_session_and_authorized_client.sql`](../../../backend/src/main/resources/db/migration/V11__oidc_bff_session_and_authorized_client.sql):
  - `spring_session` (widened `principal_name VARCHAR(512)`) and `spring_session_attributes`
  - `oauth2_authorized_client` (`principal_name VARCHAR(512)`)
  - `oidc_provider_sessions` indexed by `(oidc_issuer, oidc_session_id)`, `(oidc_issuer, oidc_subject)`, `(principal_name)`, and `(expires_at)`
  - Least-privilege `SELECT, INSERT, UPDATE, DELETE` grants for `somnisense_app`.
- Implemented [`OidcProperties.java`](../../../backend/src/main/java/com/somnisense/advanced/config/OidcProperties.java), [`OidcBffConfiguration.java`](../../../backend/src/main/java/com/somnisense/advanced/security/OidcBffConfiguration.java), [`JdbcOidcSessionRegistry.java`](../../../backend/src/main/java/com/somnisense/advanced/security/JdbcOidcSessionRegistry.java), [`JdbcBackedOidcBackChannelLogoutHandler.java`](../../../backend/src/main/java/com/somnisense/advanced/security/JdbcBackedOidcBackChannelLogoutHandler.java), [`SessionRevocationService.java`](../../../backend/src/main/java/com/somnisense/advanced/security/SessionRevocationService.java), and [`AuthController.java`](../../../backend/src/main/java/com/somnisense/advanced/web/AuthController.java).
- Updated [`SecurityConfig.java`](../../../backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java) into the approved two-filter-chain architecture:
  - `@Order(1)` Stateless Bearer chain (`/dev-auth/token` under local profile + `/api/v1/**` with `Authorization: Bearer ...`), guaranteeing invalid Bearer tokens return `401` with zero session-cookie fallback, and enforcing strict Resource Server `iss`, `aud` (`expected-audience`), and non-blank `sub` validation on all non-local Bearer JWTs (`OidcBffConfiguration.buildStrictResourceServerValidator` + `SecurityConfig.wrapResourceServerDecoder`).
  - `@Order(2)` Session-backed BFF chain (`IF_REQUIRED`, `changeSessionId()`, `maximumSessions` via `SpringSessionBackedSessionRegistry`, `CookieCsrfTokenRepository` + `csrf.spa()` `SpaCsrfTokenRequestHandler`, `oauth2Login` enforcing PKCE `S256` and strict `iss`/`aud`/`azp`/`sub`/`nonce` ID-token validation, `oidcLogout` with persistent PostgreSQL correlation whose row expiry matches the 30-minute session timeout, and `anyRequest().denyAll()`).
  - Non-local Bearer and all `OidcUser` principals ignore JWT/IdP role claims and resolve roles strictly from PostgreSQL (`platform_roles` and active `tenant_memberships`) via [`IdentityLifecycleService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/IdentityLifecycleService.java) and [`AccountLifecycleFilter.java`](../../../backend/src/main/java/com/somnisense/advanced/security/AccountLifecycleFilter.java), while preserving `GET /api/v1/auth/csrf` and `POST /api/v1/auth/logout` for `SUSPENDED` and `PENDING_ACTIVATION` accounts.
  - Startup fail-closed checks reject simultaneous `local` and `prod` profiles in both [`SecurityConfig.java`](../../../backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java) and [`OidcBffConfiguration.java`](../../../backend/src/main/java/com/somnisense/advanced/security/OidcBffConfiguration.java).
  - Admin suspension via `IdentityLifecycleService.updateAccountStatus` immediately deletes matching `spring_session`, `oidc_provider_sessions`, and `oauth2_authorized_client` records.

### I3 — React 19 Frontend Integration
- Extended [`frontend/src/types/api/index.ts`](../../../frontend/src/types/api/index.ts), [`frontend/src/lib/auth/authAdapter.ts`](../../../frontend/src/lib/auth/authAdapter.ts), [`frontend/src/lib/auth/authContext.ts`](../../../frontend/src/lib/auth/authContext.ts), and [`frontend/src/lib/auth/AuthProvider.tsx`](../../../frontend/src/lib/auth/AuthProvider.tsx) with the `bff-oidc` adapter (`/oauth2/authorization/keycloak`, `GET /api/v1/auth/me`, `GET /api/v1/auth/csrf`, `POST /api/v1/auth/logout` + top-level `idpLogoutUrl` redirect).
- Added [`frontend/src/lib/api/csrf.ts`](../../../frontend/src/lib/api/csrf.ts) and wired `X-XSRF-TOKEN` extraction from the `XSRF-TOKEN` cookie into **both** `fetch` requests and `XMLHttpRequest` multipart uploads in [`frontend/src/lib/api/client.ts`](../../../frontend/src/lib/api/client.ts).
- Extended [`frontend/vite.config.ts`](../../../frontend/vite.config.ts) dev proxy with `/oauth2`, `/login/oauth2`, `/logout`, and `xfwd: true` while leaving `local-dev` mode functional in `import.meta.env.DEV` and excluded outside dev mode (`resolveAuthMode(false)` -> `bff-oidc`).
- Zero OAuth2 tokens or secrets are stored in memory, `localStorage`, or `sessionStorage` in `bff-oidc` mode.
- Updated [`SessionStatusControl.tsx`](../../../frontend/src/components/auth/SessionStatusControl.tsx), [`ProtectedRoute.tsx`](../../../frontend/src/components/auth/ProtectedRoute.tsx), [`LocalDevAuthDialog.tsx`](../../../frontend/src/components/auth/LocalDevAuthDialog.tsx), and [`authAdapter.ts`](../../../frontend/src/lib/auth/authAdapter.ts) with SSO login controls, `ACCOUNT_PENDING_ACTIVATION` user guidance, and `403 ACCOUNT_SUSPENDED` graceful handling (eager CSRF cookie bootstrap + Sign Out affordance).

### I4 — Offline First-Admin Bootstrap & MFA Policies
- Created offline SQL procedure [`infra/postgres/admin/bootstrap_first_system_admin.sql`](../../../infra/postgres/admin/bootstrap_first_system_admin.sql) and wrapper [`infra/postgres/admin/Invoke-FirstSystemAdminBootstrap.ps1`](../../../infra/postgres/admin/Invoke-FirstSystemAdminBootstrap.ps1) requiring restricted `somnisense_migrator` DB credentials, explicit `YES_CONFIRMED` operator verification of exact OIDC `iss` and `sub`, rejection of `somnisense_app`, rejection of `somnisense-local-dev`, advisory lock + single-first-admin guard, and immutable `audit_logs` entry (`OFFLINE_FIRST_SYSTEM_ADMIN_BOOTSTRAP`).
- TOTP (`HmacSHA256`, `6` digits, `30s`) and WebAuthn (`SOMNISENSE ADVANCED`, `ES256`/`RS256`) policies configured in Keycloak realm template and maintained by `bootstrap-oidc-test.ps1`.
- Documented operations in [`docs/engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md).

---

## 2. V11 Database Migration, Drill Restore & Baseline Preservation

### Pre-M3-B Backup & Isolated Drill Verification
- **Backup File:** `I:\SOMNISENSE_ADVANCED_DATA\backups\somnisense_advanced_pre_m3b_20261209_181405.dump` (`pg_restore --list` verified, `158` lines).
- **Backup SHA-256:** `42b2bfcebe536fe182fd883f89bc0c8d96bf56390be6d0c96ef08b02f57f1f63`.
- **Isolated Drill DB (`somnisense_m3b_drill`):** Restored from pre-M3-B dump cleanly; executed `V11` twice (verifying idempotency); verified `DELETE,INSERT,SELECT,UPDATE` privileges for `somnisense_app` on all four new tables; verified `V1`–`V10` checksums untouched; dropped drill DB cleanly.

### Live Local Database (`somnisense_advanced`) Verification
Applied via Flyway during application boot under restricted migrator authority (`somnisense_migrator`).

| Metric / Table | Pre-M3-B Baseline | Post-M3-B Verified | Status |
|---|---:|---:|---|
| Flyway `V1`–`V10` Checksums | Matches baseline (`1:-1124165246` .. `10:1562719537`) | Identical (`1:-1124165246` .. `10:1562719537`) | PRESERVED |
| Flyway `V11` Checksum | N/A | `-1873138272` (`success=t`) | APPLIED |
| `patients` | `2` | `2` | PRESERVED |
| `recording_sessions` | `4` | `4` | PRESERVED |
| `prediction_runs` | `3` | `3` | PRESERVED |
| `signal_quality_assessments` | `3` | `3` | PRESERVED |
| `stream_assets` | `5` | `5` | PRESERVED |
| `model_versions` | `2` | `2` | PRESERVED |
| `audit_logs` | `385` | `385` | PRESERVED |
| `tenants` | `1` | `1` | PRESERVED |
| `users` | `2` | `2` | PRESERVED |
| `platform_roles` | `0` | `0` | PRESERVED |
| `tenant_memberships` | `2` | `2` | PRESERVED |
| `session_tenant_map` / `session_owner_user_map` | `4` / `4` | `4` / `4` | PRESERVED |
| `spring_session` / `oidc_provider_sessions` / `oauth2_authorized_client` | N/A | `0` / `0` / `0` | READY & CLEAN |

### Frozen M1 Runtime Bundle Preservation
- `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\bundle_manifest.json`: SHA-256 `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5` (unchanged).
- `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\artifacts\p4b02\frozen_model_manifest.json`: SHA-256 `9c6988182093e729c3ad254c5d9199ebf5b5b71e47f30fa10ae1bb2a59c2b3c1` (unchanged).
- `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\artifacts\p4b02\model_weights.pt`: SHA-256 `3e3dbad9c78b9a88b8624a7f2f7c6f944d722158ed6609b399d8ee46a3245688` (unchanged).

---

## 3. Security Acceptance & Verification Matrix (`I5`)

| Control | Verification Method | Result |
|---|---|---|
| OIDC Authorization Code + PKCE (`S256`), `state`, `nonce` | `M3BOidcBffSecurityIntegrationTest` + Live Keycloak 26.8.2 + Vite `:5173` E2E | PASS (`code_challenge_method=S256`, tampered `state` rejected, callback succeeds) |
| Strict ID Token Validation (`iss`, `aud`, `azp`, `sub`, `nonce`, sig) | `M3BOidcBffSecurityIntegrationTest.strictIdTokenValidator...` | PASS (rejects wrong `iss`, untrusted `aud`, missing/mismatched `azp`, missing `nonce`) |
| Strict Resource Server Bearer Validation (`iss`, `aud`, `sub`) | `M3BOidcBffSecurityIntegrationTest.strictResourceServerValidator...` + `wrapResourceServerDecoder` | PASS (rejects untrusted `aud`, blank `sub`, and wrong `iss` outside local dev tokens) |
| Session Fixation Protection & Cookie Hardening | `M3BOidcBffSecurityIntegrationTest` + `DefaultCookieSerializer` | PASS (session ID rotates on login; `SOMNISENSE_SESSION` local / `__Host-SOMNISENSE_SESSION` + `Secure` non-local, `HttpOnly`, `SameSite=Lax`) |
| CSRF Enforcement (`fetch` + `XHR` Multipart + BFF `403`/`401` Split) | `M3BOidcBffSecurityIntegrationTest` + `bffOidcAuthAndCsrf.test.tsx` + Live Keycloak E2E | PASS (missing CSRF on cookie session -> `403`; unauthenticated cookie-less upload -> `401`; `GET /api/v1/auth/csrf` permitted for `PENDING_ACTIVATION`/`SUSPENDED`; `X-XSRF-TOKEN` sent on unsafe `fetch` & `XHR`) |
| Invalid Bearer vs Valid Session Precedence | `M3BOidcBffSecurityIntegrationTest` | PASS (Bearer mismatch returns `401` even with valid session cookie) |
| Untrusted IdP/JWT Role Claims Ignored Outside `local` | `M3BOidcBffSecurityIntegrationTest` + Live Keycloak E2E | PASS (`PENDING_ACTIVATION` user gets zero roles despite IdP claim `system_admin`; roles refreshed immediately from PostgreSQL) |
| Account Suspension, Session Purge & Logout Access | `M3BOidcBffSecurityIntegrationTest` + `bffOidcAuthAndCsrf.test.tsx` | PASS (suspension deletes `spring_session`, `oidc_provider_sessions`, `oauth2_authorized_client`; API blocked `403 ACCOUNT_SUSPENDED`; SPA handles `403 ACCOUNT_SUSPENDED` cleanly and `POST /api/v1/auth/logout` clears cookie & returns `idpLogoutUrl`) |
| Concurrent Session Eviction | `M3BOidcBffSecurityIntegrationTest` (`max-sessions-per-user=2`) | PASS (`3rd` login expires `1st` session with `401`) |
| Persistent Back-Channel Logout (`sid` & `sub`, Prohibited `nonce` Rejected) | `M3BOidcBffSecurityIntegrationTest` + Live Keycloak 26.8.2 (`host.docker.internal:8081`) | PASS (Keycloak admin logout sends signed `logout_token` -> deletes PostgreSQL correlation & `spring_session` -> immediate `401`; `sub`-wide invalidates remaining sessions; token with `nonce` returns `400`; `expires_at` aligned with 30m session timeout) |
| Offline First-Admin Bootstrap Safeguards | `M3BOidcBffSecurityIntegrationTest` + Live Keycloak E2E (`somnisense_migrator`) | PASS (rejects `somnisense_app`, unconfirmed args, `somnisense-local-dev`, duplicate admin; writes `audit_logs`) |
| Production Fail-Closed Startup | `M3BOidcBffSecurityIntegrationTest` + `SecurityConfigFailClosedTest` | PASS (rejects non-HTTPS OIDC issuer in `prod`; rejects `prod` without valid OIDC/JWT issuer; rejects `local-dev-auth-enabled` outside `local`; rejects simultaneous `local,prod` profiles) |
| Zero Frontend Token Persistence | `bffOidcAuthAndCsrf.test.tsx` + `authAndQueryIntegration.test.tsx` | PASS (`Storage.prototype.setItem` never called; no secrets in `localStorage`/`sessionStorage`) |

---

## 4. Full Regression Test Summary

| Suite | Command | Result | Notes |
|---|---|---|---|
| Backend Maven (`9` suites) | `backend\mvnw.cmd -f backend\pom.xml package` | **36 / 36 PASSED** | Includes `30` baseline + `6` new `M3BOidcBffSecurityIntegrationTest` tests (`0` failures, `0` skipped) |
| Frontend TypeScript Check | `npm --prefix frontend run typecheck` | **PASSED** (`0` errors) | Strict `tsc -b --noEmit` |
| Frontend ESLint | `npm --prefix frontend run lint` | **PASSED** (`0` errors, `0` warnings) | Includes React 19 compiler hook rules |
| Frontend Vitest | `npm --prefix frontend run test` | **87 / 87 PASSED** (`17` files) | Includes `83` baseline + `4` `bffOidcAuthAndCsrf.test.tsx` tests (including `ACCOUNT_PENDING_ACTIVATION` & `ACCOUNT_SUSPENDED` UI gates) |
| Frontend Production Build | `npm --prefix frontend run build` | **PASSED** (`1.58s`) | Clean Vite bundle (`VITE_AUTH_MODE` defaults to `bff-oidc` outside dev) |
| `uv` Lockfile Integrity | `uv lock --check` (+ inference & simulator) | **PASSED** | Root `67`, inference `91`, simulator `32` packages resolved |
| Root Research Python | `.venv\Scripts\python.exe -m pytest -q` | **207 PASSED** | Preserved M1/M2 research baseline |
| Inference Service | `inference_service\.venv\Scripts\python.exe -m pytest inference_service/tests -q` | **19 PASSED** | Loopback & fail-closed checks intact |
| Simulator Service | `simulator_service\.venv\Scripts\python.exe -m pytest simulator_service/tests -q` | **5 PASSED** | Preserved M1/M2 baseline |
| Live Keycloak 26.8.2 + Vite + BFF E2E | Isolated `somnisense_m3b_live_e2e` DB & transient Keycloak user | **PASSED** (`Steps 1`–`5`) | Cleaned up temporary Keycloak user & E2E DB afterward; zero impact on `somnisense_advanced` |

---

## 5. Remaining Limitations & Next Milestone (`M3-C`) Prerequisites

1. **No Row-Level Security Yet (M3-C Scope):** Database tenant isolation currently relies on application-layer filtering and gateway authorization (`SessionAccessGuard` / `IdentityLifecycleService`), not PostgreSQL `ENABLE ROW LEVEL SECURITY` / transaction-scoped `SET LOCAL` GUCs. **Production multi-tenant readiness is NOT claimed.**
2. **Real Browser UI Drive vs Live E2E Harness:** Interactive UI flows were verified across jsdom (`Vitest` 87/87 including accessibility, `ACCOUNT_SUSPENDED` handling, & CSRF XHR tests) and live Keycloak 26.8.2 + Vite `:5173` + Spring Boot `:8081` HTTP end-to-end tests (`run_live_keycloak_e2e.ps1`); Playwright/Chromium standalone headless E2E automation was not installed (`NO_PLAYWRIGHT`).
3. **Production Deployment Prerequisites Remaining for M3-C/Hosting:** HTTPS reverse-proxy TLS termination (enabling `__Host-SOMNISENSE_SESSION` + `Secure=true` CSRF cookies), Keycloak realm `sslRequired=all`, multi-node Keycloak cache/HA clustering (or `--cache=local` recreate-upgrade discipline), and PostgreSQL `V12+` RLS rollout.

---

## 6. Independent Security Auditor Review & Remediations

### Initial Audit Remediations Applied (`PASS WITH CONDITIONS` -> Re-Audit)
All findings identified during initial independent `security-auditor` review have been remediated and covered by automated regression tests:
1. **`[HIGH]` Resource Server Bearer JWT `aud` + `sub` Validation:** Implemented `OidcBffConfiguration.buildStrictResourceServerValidator` and `SecurityConfig.wrapResourceServerDecoder` so all non-local Bearer JWTs enforce issuer, `somnisense-advanced-api` audience, and non-blank `sub` (`M3BOidcBffSecurityIntegrationTest.strictResourceServerValidatorEnforcesAudienceSubjectAndIssuer`).
2. **`[MEDIUM-1]` CSRF Bootstrap Exemption for Non-Active Lifecycle States:** Exempted `GET /api/v1/auth/csrf` alongside `POST /api/v1/auth/logout` in `AccountLifecycleFilter.java` so `PENDING_ACTIVATION` and `SUSPENDED` BFF sessions can obtain `XSRF-TOKEN` before submitting logout POST (`M3BOidcBffSecurityIntegrationTest`).
3. **`[MEDIUM-2]` SPA `ACCOUNT_SUSPENDED` Handling:** Updated `authAdapter.ts` (`loadCurrentSession`), `ProtectedRoute.tsx`, and `SessionStatusControl.tsx` to catch `403 ACCOUNT_SUSPENDED`, bootstrap CSRF best-effort, and present an accessible `Account Suspended` gate with a working Sign Out action (`bffOidcAuthAndCsrf.test.tsx`).
4. **`[LOW-1]` `oidc_provider_sessions` Expiry Alignment:** Aligned `JdbcOidcSessionRegistry` fallback row expiration with the 30-minute Spring Session timeout (`M3BOidcBffSecurityIntegrationTest`).
5. **`[LOW-2]` Co-Active `local` + `prod` Profile Fail-Closed Rejection:** Added explicit rejection in both `SecurityConfig` and `OidcBffConfiguration` whenever `local` and `prod` profiles are active together (`M3BOidcBffSecurityIntegrationTest`).
6. **`[LOW-3]` Realm `sslRequired` Fail-Safe VCS Default:** Restored `"sslRequired": "all"` in `infra/keycloak/realm-somnisense-research.json`; local loopback HTTP (`none`) is applied ephemerally by `bootstrap-oidc-test.ps1` strictly inside the local `oidc-test` container.

### Final Audit Sign-Off & Git Boundary Verification
- **Independent `security-auditor` Verdict (`91cad32d-aa20-4cdd-bce5-2a87521835b7`):** **PASS** (read-only re-verification of all 6 remediations, `git diff backend/src/main/resources/db/migration` empty for `V1`–`V10`, Vitest `87/87` passing, and `SecurityConfigFailClosedTest` `6/6` passing; full Testcontainers + Mockito + SpringBootTest Maven run verified at `36/36 PASSED` in the host run `backend\mvnw.cmd -f backend\pom.xml package`).
- **Protected Baseline & Git Discipline:** No commits or pushes were executed; `V1`–`V10` Flyway checksums (`1:-1124165246` .. `10:1562719537`), `V11` (`-1873138272`), live `somnisense_advanced` research record counts, frozen M1 runtime bundle SHA-256 digests, and `.venv` / `inference_service` / `simulator_service` baselines remain completely intact; `SOMNISENSE Basic` remains untouched; `.env` and Git contain zero runtime credentials or secrets.
