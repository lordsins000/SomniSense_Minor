# SOMNISENSE ADVANCED — M3-B-G1 OIDC Provider Selection, BFF Architecture & Implementation Readiness

- **Milestone:** `M3-B-G1` (Read-Only Architecture & Implementation Readiness — Revision `1.1`)
- **Primary Author:** Principal AI Architect
- **Independent Reviewer:** Security Auditor (Read-Only)
- **Date:** `2026-12-09`
- **Status:** `ARCHITECTURE & READINESS SPECIFICATION COMPLETE — M3-B IMPLEMENTATION NOT AUTHORIZED`
- **Scope Boundary:** Documentation-only revision. Zero changes to source code, `backend/pom.xml`, `V1`–`V10`, active database state, `.env`/secrets, external IdPs, `SOMNISENSE Basic`, frozen M1 runtime bundle (`P6B_Hardened6B_DualPath_PlattCal_v1`), or SQE `v1.0.1`.

---

## 1. Purpose and Scope

This document finalizes the architecture and implementation-readiness specification for Milestone **M3-B (Production OIDC & Backend-for-Frontend Authentication)** of `SOMNISENSE ADVANCED`. Revision `1.1` resolves all nine technical gaps identified in the initial `M3-B-G1` draft so that no unresolved filter-precedence, CSRF, PKCE, `aud`/`azp`, session-storage, concurrency, logout/revocation, or admin-bootstrap ambiguities remain when M3-B implementation is separately authorized.

**Frozen Boundaries Preserved:**
- `V1`–`V10` migrations remain untouched; future BFF session/authorized-client tables belong strictly to additive `V11+`.
- Frozen M1 Python pipeline, calibrators, bundle manifest (`P6B_Hardened6B_DualPath_PlattCal_v1`), inference routes, and `SOMNISENSE Basic` remain unmodified.
- PostgreSQL Row-Level Security (`ENABLE`/`FORCE RLS`) and `SET LOCAL` transaction propagation remain scoped to **M3-C** (unless otherwise authorized).

---

## 2. Verified Current-State Repository Evidence (Read-Only Inspection)

| Component / File | Verified Current State |
|---|---|
| [backend/pom.xml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/pom.xml) & Packaged `BOOT-INF/lib` | Spring Boot **4.2.0**, Java **25**, Spring Framework **7.1.0**, Spring Security **7.2.0** (`spring-security-{config,core,web,oauth2-core,oauth2-jose,oauth2-resource-server}:7.2.0`), BOM-managed `spring-session-bom:4.2.0`. Neither `spring-boot-starter-security-oauth2-client` nor `spring-session-jdbc` nor Redis starters are currently present. |
| [SecurityConfig.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java) | Single `SecurityFilterChain`: CSRF disabled, `SessionCreationPolicy.STATELESS`, `/actuator/health/**` permitted, `/dev-auth/token` permitted only under `@Profile("local")` + `local-dev-auth-enabled=true`, local Swagger permitted under `@Profile("local")`, `/api/v1/**` authenticated, `anyRequest().denyAll()`. `AccountLifecycleFilter` runs before `AuthorizationFilter`; `StreamUploadAuthorizationFilter` runs after `AuthorizationFilter`. |
| Internal Service Clients ([FastApiInferenceClient.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiInferenceClient.java), [FastApiSimulatorClient.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiSimulatorClient.java)) & Python Gateways ([inference security.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/security.py), [simulator security.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/security.py)) | `X-Internal-Service-Token` is **strictly an outbound Spring Boot → FastAPI request header** (sent by `FastApiInferenceClient` and `FastApiSimulatorClient` and verified inbound by Python FastAPI services using `hmac.compare_digest` with distinct `>= 16`-character tokens). Spring Boot has **zero** inbound `X-Internal-Service-Token` authentication filter. |
| [application.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml) & [application-local.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml) | Default profile `prod`; `spring.security.oauth2.resourceserver.jwt.issuer-uri` defaults to `https://oidc-unconfigured.invalid`; `local-dev-auth-enabled: false`; `local` profile binds `127.0.0.1:8081` and sets `local-dev-auth-enabled: true`. No `expected-audience` or OAuth2 client registration properties exist yet. |
| [V1__initial_core_schema.sql](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V1__initial_core_schema.sql), [V2__roles_and_seed_models.sql](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V2__roles_and_seed_models.sql), [V10__identity_tenant_lifecycle_foundation.sql](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V10__identity_tenant_lifecycle_foundation.sql) | `audit_logs` has `NOT NULL` columns: `actor_subject`, `actor_role`, `action_type`, `target_resource`, `request_id` (`UUID`), `outcome` (`ALLOW \| DENY \| ERROR`), `occurred_at` (`DEFAULT now()`), guarded by `V1` append-only triggers (`reject_audit_mutation`). `somnisense_migrator` owns tables (`NOSUPERUSER`); `somnisense_app` holds constrained DML grants (`REVOKE DELETE/UPDATE/TRUNCATE` on `audit_logs`). M3-A active DB starts with `platform_roles = 0`. |
| Frontend ([authAdapter.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/auth/authAdapter.ts), [tokenStore.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/auth/tokenStore.ts), [vite.config.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/vite.config.ts)) | In-memory token store only (zero `localStorage`/`sessionStorage`/cookies); `resolveAuthMode` switches between `local-dev` (`import.meta.env.DEV` only) and fail-closed `oidc-unconfigured`. `vite.config.ts` proxies `/api`, `/dev-auth`, and `/actuator/health` to `http://127.0.0.1:8081` (no `/oauth2`, `/login/oauth2`, or `/logout` proxy yet). |

---

## 3. OIDC Identity Provider Evaluation

### 3.1 Comparison Matrix (Verified Official Capabilities)

| Dimension | Keycloak (Self-Managed) | Microsoft Entra External ID | Auth0 | Okta |
|---|---|---|---|---|
| **Hosting & Operations** | Self-hosted container/VM; team owns patches, DB backups, HA, and JWKS/key rotation. | Managed Microsoft cloud CIAM control plane. | Managed SaaS control plane. | Managed SaaS control plane. |
| **OIDC & PKCE Support** | OIDC Authorization Code + PKCE (`S256`), `state`, `nonce`, Discovery, JWKS (`keycloak.org` OIDC endpoints `/protocol/openid-connect/{auth,token}`). | Microsoft identity platform v2.0 Authorization Code + PKCE, `state`/`nonce`, `offline_access` refresh tokens (`learn.microsoft.com`). | OIDC Authorization Code + PKCE, `state`/`nonce`, refresh-token rotation (`auth0.com`). | Certified OIDC Authorization Code + PKCE, `state`/`nonce`, `offline_access`, custom authorization server policies (`developer.okta.com`). |
| **BFF Client Type** | Confidential client (secret stays server-side in Spring Boot BFF; PKCE `S256` explicitly enabled). | Confidential web client (or SPA public client via `spa` redirect type; BFF uses confidential web registration). | Regular Web Application (confidential server-side BFF client). | Confidential Web Application client for Spring Boot BFF. |
| **Logout & Token Revocation** | RP-Initiated Logout (`end_session_endpoint` at `/protocol/openid-connect/logout`), Back-Channel Logout, and RFC 7009 `/revoke`. | `end_session_endpoint` (`logout`), front/back-channel logout; **note:** RFC 7009 unauthenticated/client revocation semantics differ from Okta/Keycloak—rely on short token lifetimes + Graph session revocation + gateway `AccountLifecycleFilter`. | `/v2/logout` (`returnTo` allow-list) / OIDC logout, back-channel logout, refresh-token revocation. | OIDC logout endpoint (`/oauth2/<server>/v1/logout`), RFC 7009 `/v1/revoke`, session revocation. |
| **Multi-Tenant Organization Model** | Realms and clients (explicit realm/claim-to-tenant mapping). | Entra External ID tenant boundaries / B2B & B2C isolation. | Organizations / tenant isolation. | Organizations & Authorization Server policies. |
| **Cost & Data Residency** | Zero SaaS fee; local/institutional data residency fully under team control. | MAU-based Entra pricing; confirm regional cloud data residency for research metadata. | MAU/tier-based SaaS pricing; confirm tenant region residency. | Per-user/MAU tier pricing; confirm organizational residency. |

### 3.2 Provider Decision Status
**No OIDC provider is selected by this `M3-B-G1` specification.** All four providers integrate cleanly with the confidential Spring Boot BFF architecture below because tokens remain server-side and authorization authorities remain governed locally in PostgreSQL (`platform_roles` + `tenant_memberships`). The user must select the production IdP and confirm licensing/residency before M3-B client registration begins.

---

## 4. Target BFF & Dual Filter-Chain Architecture (Specification Only)

```mermaid
flowchart LR
    SPA["React 19 SPA (In-Memory Session Metadata Only)"] -->|"Same-Origin HTTPS + HttpOnly BFF Cookie + X-XSRF-TOKEN"| GW["Spring Boot BFF & Resource Gateway (:8081 local / :8080 prod)"]
    API["Automated / OIDC Bearer Client"] -->|"Authorization: Bearer JWT (Order 1 Stateless)"| GW
    GW <-->|"OIDC Auth Code + PKCE S256 (Confidential Client Secret Server-Side)"| IDP["External OIDC IdP"]
    GW -->|"Outbound X-Internal-Service-Token (Loopback Only)"| FAST["FastAPI Inference (:8090) & Simulator (:8091)"]
    GW -->|"somnisense_app JDBC (SPRING_SESSION + Users/Tenants/Data)"| PG["PostgreSQL 19"]
```

### 4.1 Spring Security Filter Chains, Matchers, Ordering, Precedence & Fallback (`Issue #1`)

Spring Boot must configure **exactly two** ordered `SecurityFilterChain` beans (`@Order(1)` and `@Order(2)`) so stateless Bearer API requests and stateful Browser BFF cookie requests never interfere:

| Chain | `@Order` | `securityMatcher` Scope | Session & CSRF Policy | Exact Filter Sequence & Authorization Rules |
|---|---|---|---|---|
| **Chain 1: Bearer JWT & Local-Dev API Chain** | `@Order(1)` | Matches **strictly**: (a) `/api/v1/**` when `Authorization` header starts with `"Bearer "` (case-insensitive prefix `Bearer `), **OR** (b) `POST /dev-auth/token` **only when** `@Profile("local")` and `somnisense.security.local-dev-auth-enabled=true`. **Explicitly excluded:** `/oauth2/**`, `/login/oauth2/**`, `/logout`, `/api/v1/auth/logout`, `/actuator/**`. | `SessionCreationPolicy.STATELESS`; CSRF disabled (`AbstractHttpConfigurer::disable`). | 1. `BearerTokenAuthenticationFilter`<br>2. `AccountLifecycleFilter` (before `AuthorizationFilter`)<br>3. `AuthorizationFilter`<br>4. `StreamUploadAuthorizationFilter` (after `AuthorizationFilter`)<br>**Authz:** `/dev-auth/token` `permitAll()` (local+flag only); `/api/v1/**` `authenticated()`; `anyRequest().denyAll()`. |
| **Chain 2: Browser BFF Session Fallback Chain** | `@Order(2)` | Catch-all fallback chain (`securityMatcher("/**")` after Chain 1) for browser BFF routes (`/oauth2/authorization/**`, `/login/oauth2/code/**`, `/api/v1/auth/me`, `/api/v1/auth/logout`, cookie-authenticated `/api/v1/**`, `/actuator/health/**`, local OpenAPI/Swagger). | `SessionCreationPolicy.IF_REQUIRED`; CSRF enabled via `.csrf(csrf -> csrf.spa().csrfTokenRepository(customCookieRepo))`; `sessionFixation().changeSessionId()`; concurrent session strategy. | 1. OAuth2 Login / Session `SecurityContextHolderFilter`<br>2. `CsrfFilter` (`CookieCsrfTokenRepository` + `SpaCsrfTokenRequestHandler`)<br>3. `AccountLifecycleFilter` (before `AuthorizationFilter`)<br>4. `AuthorizationFilter`<br>5. `StreamUploadAuthorizationFilter` (after `AuthorizationFilter`)<br>**Authz:** `/actuator/health`, `/actuator/health/**` `permitAll()`; `/oauth2/authorization/**`, `/login/oauth2/code/**` `permitAll()`; Swagger/OpenAPI `permitAll()` strictly under `@Profile("local")`; (optional pre-login `GET /api/v1/auth/csrf` `permitAll()` only if explicitly exposed); `/api/v1/**` `authenticated()`; **Final fallback: `anyRequest().denyAll()`**. |

**Credential Precedence & Non-Fallback Guarantee:**
1. **Both Bearer header and Session cookie present on `/api/v1/**`:** Chain 1 (`@Order(1)`) matches because the `Authorization: Bearer ` header is present. Chain 1 executes stateless JWT authentication only and ignores the session cookie.
2. **No Cross-Chain Fallback on Failure:** If the Bearer token in Chain 1 is expired, malformed, fails `iss`/`aud`/`sub` validation, or belongs to a `SUSPENDED` account, Chain 1 rejects immediately (`401`/`403` + `AuditOutcome.DENY`) and **never** falls through to Chain 2's cookie session.
3. **Unknown Routes Fail Closed:** Any path not matched by Chain 1 enters Chain 2 and hits the terminal `anyRequest().denyAll()`.
4. **Uniform Lifecycle & Stream-Upload Enforcement:** Both chains must install `AccountLifecycleFilter` (before `AuthorizationFilter`) and `StreamUploadAuthorizationFilter` (after `AuthorizationFilter`) so `PENDING_ACTIVATION` / `SUSPENDED` account restrictions and pre-multipart stream-upload checks apply equally to cookie and bearer requests.

### 4.2 Internal Service Token Boundary (`Issue #2`)

- **Verified Codebase Fact:** `X-Internal-Service-Token` is **exclusively an outbound gateway-to-FastAPI credential** sent by [FastApiInferenceClient.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiInferenceClient.java#L213) (`SOMNISENSE_INTERNAL_SERVICE_TOKEN` → `:8090`) and [FastApiSimulatorClient.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/FastApiSimulatorClient.java#L196) (`SOMNISENSE_SIMULATOR_SERVICE_TOKEN` → `:8091`), where `AppProperties`/`SecurityConfig`/Python services enforce distinct `>= 16`-character tokens on loopback bindings.
- **No Inbound Spring Boot `X-Internal-Service-Token` Auth:** Spring Boot never accepts `X-Internal-Service-Token` for inbound authentication. All inbound clients to Spring Boot use either Chain 2 (BFF OIDC session cookie) or Chain 1 (`Authorization: Bearer` JWT). Future M2M callers to Spring Boot (if ever authorized) must use OAuth2 `client_credentials` Bearer JWTs on Chain 1 rather than overloading `X-Internal-Service-Token`.

### 4.3 Complete SPA CSRF Lifecycle (`Issue #3` — Verified for Spring Security `7.2.0`)

Verified against the resolved `spring-security-config:7.2.0` (`CsrfConfigurer`, `CsrfConfigurer$SpaCsrfTokenRequestHandler`) and `spring-security-web:7.2.0` (`CookieCsrfTokenRepository`, `XorCsrfTokenRequestAttributeHandler`, `CsrfTokenRequestAttributeHandler`, `CsrfAuthenticationStrategy`, `CsrfLogoutHandler`):

1. **Configuration (Chain 2 only):** Enable `.csrf(csrf -> csrf.spa().csrfTokenRepository(customCookieRepo))`. Because `CsrfConfigurer$SpaCsrfTokenRequestHandler` is package-private inside `spring-security-config:7.2.0`, calling `csrf.spa()` installs it automatically while chaining `.csrfTokenRepository(customCookieRepo)` preserves `SpaCsrfTokenRequestHandler` and customizes `CookieCsrfTokenRepository.withHttpOnlyFalse()` (`cookieCustomizer` setting `SameSite=Lax` and `Secure=true` in non-`local`/HTTPS profiles).
2. **BREACH / XOR Masking vs. SPA Header Resolution:**
   - Inside `CsrfConfigurer$SpaCsrfTokenRequestHandler`, `handle(...)` delegates to `XorCsrfTokenRequestAttributeHandler` so any server-rendered request attribute remains BREACH-masked.
   - `resolveCsrfTokenValue(request, csrfToken)` inspects `request.getHeader(csrfToken.getHeaderName())` (`X-XSRF-TOKEN`): when non-blank (React SPA copying the raw `XSRF-TOKEN` cookie into `X-XSRF-TOKEN`), it delegates to `CsrfTokenRequestAttributeHandler` (plain comparison); when absent (form `_csrf` parameter), it decodes through `XorCsrfTokenRequestAttributeHandler`.
3. **Opt-Out of Deferred Loading & Bootstrap Emission:**
   - Spring Security defers resolving `DeferredCsrfToken` until read. `SpaCsrfTokenRequestHandler` calls `xor.setCsrfRequestAttributeName(null)`, forcing `CsrfTokenRequestAttributeHandler.handle(...)` to evaluate `CsrfToken.getParameterName()` immediately so `CookieCsrfTokenRepository` writes the `XSRF-TOKEN` cookie (`HttpOnly=false`, `Path=/`, `SameSite=Lax`, `Secure=true` in `prod`) on processed `GET` responses without a custom `CsrfCookieFilter`.
   - Upon initial React boot or OIDC login redirect landing, the SPA issues `GET /api/v1/auth/me` with `credentials: 'same-origin'` before any unsafe request (`POST`, `PUT`, `PATCH`, `DELETE`, including `POST /api/v1/auth/logout`). (Top-level browser navigation to `/oauth2/authorization/{registrationId}` requires no pre-login CSRF header; if a pre-login `GET /api/v1/auth/csrf` endpoint is ever added, it must be explicitly permitted before `/api/v1/**` `.authenticated()` in Chain 2.)
4. **Frontend Transport (Fetch & XHR):** Update both HTTP transport paths in [client.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/api/client.ts) (`executeFetch` and `XMLHttpRequest`-based `uploadFormData`) in `bff-oidc` mode to rely on same-origin cookies (`credentials: 'same-origin'` on `fetch`, same-origin `XMLHttpRequest`), omit `Authorization` headers, and copy the decoded `XSRF-TOKEN` cookie value into the `X-XSRF-TOKEN` header on all `POST`/`PUT`/`PATCH`/`DELETE` requests (including multipart stream uploads via `xhr.setRequestHeader`). Extend [vite.config.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/vite.config.ts) dev proxy with `/oauth2`, `/login/oauth2`, and `/logout` → `127.0.0.1:8081` so dev requests stay strictly same-origin.
5. **Token Regeneration on Authentication & Logout:** `CsrfConfigurer` automatically wires `CsrfAuthenticationStrategy` into `SessionManagementConfigurer` and `CsrfLogoutHandler` into `LogoutConfigurer`. OIDC callback authentication rotates/clears the prior CSRF token, and logout clears the `XSRF-TOKEN` cookie; the post-redirect `GET /api/v1/auth/me` eagerly materializes the fresh rotated token via `SpaCsrfTokenRequestHandler`.

---

## 5. PKCE, ID Token `aud`/`azp`, Session Storage, Concurrency & Logout Specifications

### 5.1 Resolved Spring Security `7.2.0` PKCE Specification (`Issue #8`)

- **Verified Dependency Baseline:** `backend/pom.xml` resolves Spring Boot `4.2.0` / Spring Security **`7.2.0`**. `spring-boot-starter-security-oauth2-client` (`spring-security-oauth2-client:7.2.0`) must be added cleanly at M3-B start (not in M3-B-G1).
- **Exact PKCE Behavior in Spring Security 7.x:** `DefaultOAuth2AuthorizationRequestResolver` automatically adds PKCE (`S256`) for **public clients** (`client-authentication-method: none` / empty `client-secret`) OR when `ClientRegistration.clientSettings.isRequireProofKey()` is `true`.
- **Mandatory M3-B Rule for Confidential BFF Clients:** Because the Spring Boot BFF operates as a **confidential client** (keeping `client_secret` server-side), M3-B must **never** leave PKCE implicit. It must explicitly enforce PKCE (`S256`) by:
  1. Setting `ClientSettings.builder().requireProofKey(true)` (`spring.security.oauth2.client.registration.<id>.client-settings.require-proof-key=true` or programmatic `ClientRegistration` customizer), **AND/OR**
  2. Configuring `DefaultOAuth2AuthorizationRequestResolver.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce())`.
- BFF generates `code_verifier` server-side in session-bound `OAuth2AuthorizationRequest` attributes alongside cryptographic `state` and OIDC `nonce`, sends `code_challenge` + `code_challenge_method=S256`, and exchanges `code` + `code_verifier` + confidential client credentials server-to-server at the IdP token endpoint.

### 5.2 Corrected OIDC ID-Token vs. Access-Token Validation (`Issue #9`)

| Token & Validator | Exact Claim Rules (OIDC Core 1.0 §3.1.3.7 & Spring Security `OidcIdTokenValidator`) | Failure Action |
|---|---|---|
| **ID Token (Chain 2 OIDC Login)** — `JwtDecoderFactory<ClientRegistration>` + `OidcIdTokenValidator` + Custom Strict-Audience Validator | 1. **`iss`:** Exact equality to `ClientRegistration.getProviderDetails().getIssuerUri()`.<br>2. **`aud`:** May be a single string or `List<String>`; `OidcIdTokenValidator` verifies `aud` **contains** the BFF's registered `client_id`. Because default `OidcIdTokenValidator` allows additional audiences once `client_id` is present, M3-B's `JwtDecoderFactory<ClientRegistration>` bean **must compose an explicit `OAuth2TokenValidator<Jwt>`** rejecting multi-audience `aud` claims containing any audience outside an explicit allow-list (default: strict `client_id` only unless explicitly configured).<br>3. **`azp` (Authorized Party):** Whenever `aud` has **multiple elements** (`aud.size() > 1`), `azp` **MUST be present**; whenever `azp` is present (single or multi-audience), `azp` **MUST strictly equal** `client_id`.<br>4. **`sub`, `nonce`, `exp`, `nbf`, `iat`:** Nonblank `sub` required; cryptographic `nonce` hash must match the session-bound `OAuth2AuthorizationRequest` `nonce`; valid timestamps enforced. | Reject callback (`OAuth2AuthenticationException`), destroy partial session, audit `DENY`. |
| **Access Token (Chain 1 Resource Server)** — `NimbusJwtDecoder` + `DelegatingOAuth2TokenValidator<Jwt>` | 1. `JwtValidators.createDefaultWithIssuer(issuerUri)` (`iss`, `exp`, `nbf`).<br>2. **`aud`:** Must contain configured `SOMNISENSE_OIDC_EXPECTED_AUDIENCE` (the API resource identifier — distinct from BFF `client_id`; single string or array supported).<br>3. **`sub`:** Nonblank `sub` required.<br>4. **Authorities:** Outside `@Profile("local")`, JWT `roles`/`groups` claims are **unconditionally ignored**; authorities project strictly from DB (`platform_roles` + `ACTIVE` `tenant_memberships` for resolved `tenant_id`). | Immediate `401 Unauthorized` + `DENY` audit log (`AccountLifecycleFilter` + `AuthenticationEntryPoint`). |

- **Fail-Closed Startup (`prod` / non-`local`):** Abort application startup if `OIDC_ISSUER_URI` is blank or equals `https://oidc-unconfigured.invalid`, if `SOMNISENSE_OIDC_EXPECTED_AUDIENCE` is blank, or if `local-dev-auth-enabled=true` outside `@Profile("local")`. Note: never allow an OIDC ID Token (`aud = client_id`) to authenticate against Chain 1's API resource endpoints (`aud = SOMNISENSE_OIDC_EXPECTED_AUDIENCE`).

### 5.3 JDBC Session Storage Privilege & Isolation Corrections (`Issue #4`)

- **Selected Store:** **Spring Session JDBC (`spring-session-jdbc`, BOM `4.2.0`)** backed by PostgreSQL (`SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES`) — Redis is **not** assumed, installed, or required for this single-instance workstation gateway.
- **Migration, Schema Sizing & Privileges (`V11+`, owned by `somnisense_migrator`):**
  - DDL for `SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES`, and `OAUTH2_AUTHORIZED_CLIENT` executed strictly by `somnisense_migrator`.
  - Default Spring Session DDL uses `SPRING_SESSION.PRINCIPAL_NAME VARCHAR(100)` (and `OAUTH2_AUTHORIZED_CLIENT.principal_name VARCHAR(200)`), which will overflow on concatenated issuer+subject keys from Entra v2.0, Keycloak, or Okta. In `V11+`, either **widen** `PRINCIPAL_NAME` / `principal_name` to `TEXT` (or `VARCHAR(512)`) or standardize the persisted principal index on `user_id` UUID (`36` chars) while updating `IdentityLifecycleService.extractIdentity` (to resolve `OidcUser`) and keeping `SessionAccessGuard` aligned.
  - Grant only `SELECT, INSERT, UPDATE, DELETE` on these tables to `somnisense_app` (never DDL ownership or `ALL ON SCHEMA public`).
- **Corrected Trust Boundary Statement:** SQL `GRANT` enforces **table-level access control for the `somnisense_app` role; it does NOT provide per-user or per-tenant row-level isolation.** Because the single Spring Boot gateway role executes SQL under `somnisense_app`, a SQL injection or compromised `somnisense_app` connection could access any row in `SPRING_SESSION` or `OAUTH2_AUTHORIZED_CLIENT`. Compensating controls are mandatory:
  1. Cryptographically random session IDs inside `HttpOnly; SameSite=Lax` (`__Host-` + `Secure` in `prod`) cookies.
  2. Strict parameterized JDBC (`Spring Session` / `Spring Data`), zero dynamic SQL.
  3. Minimal stored session attributes (no plaintext DB secrets; evaluate encrypting `OAUTH2_AUTHORIZED_CLIENT` token columns if required before cloud deployment).
  4. **M3-C Coordination:** Because session resolution (`SPRING_SESSION`) and auth lookup occur **before** tenant selection, M3-C RLS on `SPRING_SESSION` must permit `ROLE_auth_resolver` / gateway lookup by session primary key rather than expecting an active `somnisense.tenant_id`.

### 5.4 Safe Concurrent-Session Policy & Race Prevention (`Issue #5`)

- **Canonical Principal Key:** Derive Spring Session's `PRINCIPAL_NAME_INDEX_NAME` strictly from the immutable normalized identity (`oidc_issuer + "|" + oidc_subject` with widened `PRINCIPAL_NAME` column in `V11+`, or canonical `user_id` UUID string resolved at JIT/OidcUserService time), **never** from mutable `email` or `preferred_username`, and ensure `IdentityLifecycleService.extractIdentity` and `SessionAccessGuard` support `OidcUser` principals cleanly alongside `Jwt` principals.
- **Policy:** `maximumSessions(1)` with `maxSessionsPreventsLogin(false)` (**evict-oldest / expire prior session on new login**, default configurable via `SOMNISENSE_MAX_CONCURRENT_SESSIONS`, recommended `1` for research workstations). Evicting oldest avoids blocking users after browser crashes until idle TTL expires.
- **Registry & Persistence:** Standard `InMemorySessionRegistryImpl` loses state across restarts and cannot read `SPRING_SESSION`. M3-B must wire **`SpringSessionBackedSessionRegistry`** backed by **`JdbcIndexedSessionRepository`**, paired with `AccountLifecycleFilter` DB validation on every request.
- **Concurrency Race Prevention:** Two simultaneous `/login/oauth2/code/{registrationId}` completions for the same `(oidc_issuer, oidc_subject)` can race past non-atomic session-count checks:
  1. Inside the transactional OIDC authentication success / `SessionAuthenticationStrategy` hook, acquire a PostgreSQL transaction-scoped advisory lock keyed to the normalized user identity (`SELECT pg_advisory_xact_lock(hashtextextended(?, 0))` via `PreparedStatement`), serialize enumeration/expiration of older `PRINCIPAL_NAME_INDEX_NAME` sessions, and save the newly created `HttpSession`.
  2. On every HTTP request, verify both session non-expired status and `users.account_status = 'ACTIVE'` in PostgreSQL (`AccountLifecycleFilter`), ensuring evicted sessions fail closed (`401`/`403`) on their very next API call.

### 5.5 Local Logout, IdP Logout, Refresh-Token Revocation & Bearer Expiry (`Issue #6`)

| Path / Layer | Exact Behavior & Failure Handling |
|---|---|
| **1. Local BFF Logout (`POST /api/v1/auth/logout`)** | Requires valid `X-XSRF-TOKEN` header in BFF cookie mode (prevents CSRF forced-logout). Allowed even for `PENDING_ACTIVATION` and `SUSPENDED` accounts per `AccountLifecycleFilter`. Runs `SecurityContextLogoutHandler` (`invalidateHttpSession = true` → deletes `SPRING_SESSION` row), clears `SecurityContext`, clears `XSRF-TOKEN` via `CsrfLogoutHandler`, sends `Set-Cookie` (`Max-Age=0`) deleting `__Host-SOMNISENSE_SESSION`/`SOMNISENSE_SESSION`, deletes server-side `OAUTH2_AUTHORIZED_CLIENT` tokens, and triggers frontend `queryClient.clear()`. |
| **2. IdP RP-Initiated Logout (`end_session_endpoint`)** | Returning a raw `302` redirect from `OidcClientInitiatedLogoutSuccessHandler` breaks browser `fetch('/api/v1/auth/logout')` calls across CORS origins. Therefore, `POST /api/v1/auth/logout` completes local session destruction + token revocation first, constructs the IdP `end_session_endpoint` URL (passing `id_token_hint` and allow-listed `post_logout_redirect_uri`, or provider equivalent such as Auth0 `/v2/logout` `returnTo`), and returns JSON `{ "localLogout": true, "idpLogoutUrl": "..." }`. Frontend navigates top-level via `window.location.assign(idpLogoutUrl)` **only** after verifying the origin matches configured issuer metadata. |
| **3. Refresh-Token & Server Token Store Revocation** | Server-side OAuth2 tokens stay in `JdbcOAuth2AuthorizedClientService` (`OAUTH2_AUTHORIZED_CLIENT`). On **both** `POST /api/v1/auth/logout` and admin `SUSPENDED` transition (`IdentityLifecycleService.updateAccountStatus`), BFF deletes persisted authorized-client rows and dispatches a best-effort, timeout-bounded RFC 7009 POST to `revocation_endpoint` when published by the IdP (`Keycloak`, `Okta`, `Auth0`). IdP revocation network timeouts must **not** prevent local session deletion or admin suspension (`AccountLifecycleFilter` already denies immediately). *(Provider note: Microsoft Entra v2.0 does not rely on standard RFC 7009 client token revocation for all refresh flows; local `OAUTH2_AUTHORIZED_CLIENT` deletion + `end_session_endpoint` + optional Graph `revokeSignInSessions` + `AccountLifecycleFilter` cover immediate enforcement.)* |
| **4. Independent Bearer-Token Expiry (Chain 1)** | `@Order(1)` stateless `Authorization: Bearer` tokens are **independent** of BFF sessions and are **not** invalidated by `POST /api/v1/auth/logout`. They expire strictly by JWT `exp` (short access-token TTLs recommended, e.g., 5–15 min) and are blocked immediately upon DB suspension by `AccountLifecycleFilter` (`403 ACCOUNT_SUSPENDED`). |

**Cookie & Expiry Policies:**
- Session cookie: `__Host-SOMNISENSE_SESSION` (`HttpOnly`, `SameSite=Lax`, `Secure=true`, `Path=/`) in `prod` HTTPS; non-`__Host-` `SOMNISENSE_SESSION` (`HttpOnly`, `SameSite=Lax`) permitted in local HTTP `127.0.0.1` testing.
- Session timeouts: **15–30 minutes idle expiry** + **8–24 hours absolute maximum lifetime** (stored server-side as session attribute `auth_established_at`, checked by a lightweight session/lifecycle guard regardless of idle renewal).

---

## 6. First `system_admin` Bootstrap & Break-Glass Recovery (`Issue #7`)

### 6.1 Schema-Verified Constraint Check (`audit_logs`)
From [V1__initial_core_schema.sql](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V1__initial_core_schema.sql#L118-L144):
- `audit_logs` columns: `audit_id` (`BIGSERIAL PK`), `actor_subject` (`TEXT NOT NULL`), `actor_role` (`TEXT NOT NULL`), `action_type` (`TEXT NOT NULL`), `target_resource` (`TEXT NOT NULL`), `request_id` (`UUID NOT NULL`), `outcome` (`TEXT NOT NULL CHECK IN ('ALLOW','DENY','ERROR')`), `occurred_at` (`TIMESTAMPTZ NOT NULL DEFAULT now()`).
- Triggers `trg_audit_logs_immutable` and `trg_audit_logs_no_truncate` prevent `UPDATE`/`DELETE`/`TRUNCATE`.

### 6.2 Restricted Offline Operator Bootstrap Design
1. **Zero HTTP Bootstrap Endpoints:** `POST /api/v1/admin/users/bootstrap` or automatic first-login admin promotion **must never exist**.
2. **Restricted Credential Choice:** Execute bootstrap/recovery strictly as an **offline, operator-initiated single-transaction SQL script via `somnisense_migrator`** (table owner, `NOSUPERUSER NOCREATEDB NOCREATEROLE` — **never** `postgres` superuser for routine operations and **never** via `somnisense_app` web requests).
3. **Exact Transactional Procedure (`psql -U somnisense_migrator ...`, single atomic transaction):**
   *(Pass operator-supplied literals safely via `psql` `-v` variables into a transaction-scoped `TEMP` table before entering `DO $$`, since `psql` does not substitute `:var` inside `$$`-quoted PL/pgSQL blocks.)*
   ```sql
   BEGIN;
   CREATE TEMP TABLE _bootstrap_input (
       oidc_issuer TEXT NOT NULL,
       oidc_subject TEXT NOT NULL,
       display_name TEXT NOT NULL
   ) ON COMMIT DROP;
   INSERT INTO _bootstrap_input VALUES (:'oidc_issuer', :'oidc_subject', :'display_name');

   DO $$
   DECLARE
       v_admin_count INTEGER;
       v_input       RECORD;
       v_user_id     UUID;
   BEGIN
       SELECT count(*) INTO v_admin_count
       FROM platform_roles WHERE role_name = 'system_admin';
       IF v_admin_count > 0 THEN
           RAISE EXCEPTION 'Initial bootstrap aborted: active system_admin already exists (use break-glass recovery procedure).';
       END IF;

       SELECT oidc_issuer, oidc_subject, display_name INTO STRICT v_input FROM _bootstrap_input;

       INSERT INTO users (oidc_issuer, oidc_subject, display_name, account_status, activated_at)
       VALUES (v_input.oidc_issuer, v_input.oidc_subject, v_input.display_name, 'ACTIVE', now())
       ON CONFLICT (oidc_issuer, oidc_subject) DO UPDATE
           SET account_status = 'ACTIVE',
               activated_at = COALESCE(users.activated_at, now()),
               suspended_at = NULL,
               updated_at = now()
       RETURNING user_id INTO v_user_id;

       INSERT INTO platform_roles (user_id, role_name)
       VALUES (v_user_id, 'system_admin')
       ON CONFLICT (user_id, role_name) DO NOTHING;

       -- Least privilege: do NOT automatically grant researcher_analyst/clinician_reviewer
       -- unless this operator is also explicitly authorized for tenant research access.

       INSERT INTO audit_logs (
           actor_subject, actor_role, action_type, target_resource, request_id, outcome
       ) VALUES (
           'operator:' || current_user,
           'db_operator',
           'ADMIN_BOOTSTRAP_GRANT',
           'user:' || v_user_id::text || ':system_admin',
           gen_random_uuid(),
           'ALLOW'
       );
   END $$;
   COMMIT;
   ```
   *(For break-glass recovery when a sole existing `system_admin` is locked out/suspended, omit the `v_admin_count > 0` abort check under explicit change-control approval and record `action_type = 'ADMIN_BOOTSTRAP_RECOVERY'`.)*
4. **M3-C `FORCE ROW LEVEL SECURITY` Compatibility Note:** In PostgreSQL, `FORCE ROW LEVEL SECURITY` restricts even table owners (`somnisense_migrator`). Therefore, when M3-C later enables `FORCE RLS` on `users`, `platform_roles`, and `audit_logs`, recovery SQL executed after M3-C must bind the approved transaction-local context (e.g., `set_config('somnisense.actor_roles', 'ROLE_system_admin', true)`) inside the same transaction or follow the M3-C RLS break-glass policy.

---

## 7. Local vs. Production Authentication Boundaries

| Control | Local (`local` Profile) | Production (`prod` Profile — Default) |
|---|---|---|
| Bind Address | `127.0.0.1:8081` | `0.0.0.0:8080` (TLS behind trusted reverse proxy) |
| `/dev-auth/token` & Local JIT | Allowed **only** when `@Profile("local")` + `local-dev-auth-enabled=true` | **Unconditionally blocked**; `local-dev-auth-enabled=true` aborts startup (`IllegalStateException`) |
| `OIDC_ISSUER_URI` | Optional for offline local-dev; required for local BFF testing | Mandatory; blank or placeholder aborts startup |
| `SOMNISENSE_OIDC_EXPECTED_AUDIENCE` | Optional for local dev JWT | Mandatory non-blank API audience; blank aborts startup |
| JWT `roles` Claims | Honored only on local-dev JWTs | **Ignored unconditionally**; authorities derived from DB (`platform_roles` + `tenant_memberships`) |
| Session & CSRF Cookies | Non-`__Host-` HTTP cookies permitted for `127.0.0.1`; `HttpOnly`, `SameSite=Lax` on session; `XSRF-TOKEN` (`HttpOnly=false`) | `__Host-SOMNISENSE_SESSION` (`HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`) + `XSRF-TOKEN` (`Secure`, `SameSite=Lax`) |
| Browser Exposure | Vite proxy (`/api`, `/oauth2`, `/login/oauth2`, `/logout`, `/dev-auth`); zero direct DB/FastAPI access | Same-origin SPA/BFF; production Vite build tree-shakes `/dev-auth/token` (`OIDC_NOT_CONFIGURED` fallback) |
| Fail-Closed Flags | Inference & simulator disabled at rest; distinct `>= 16`-char internal tokens outbound only | Same; inference/simulator disabled unless explicitly enabled with transient secrets |

---

## 8. M3-B Security Acceptance & Verification Matrix

| ID | Verification Requirement | Expected Outcome | Scope |
|---|---|---|---|
| **B1** | Valid RS256 Bearer token (`iss`, `aud` contains `SOMNISENSE_OIDC_EXPECTED_AUDIENCE`, nonblank `sub`) on Chain 1 | `200 OK`; DB authorities enforced; JWT `roles` ignored in `prod` | M3-B |
| **B2–B5** | Wrong `aud`, missing `aud`, wrong `iss`, or blank `sub` on Chain 1 Bearer JWT | `401 Unauthorized` + `DENY` audit log; never falls back to Chain 2 session | M3-B |
| **B6–B8** | Startup under `prod` with `local-dev-auth-enabled=true`, placeholder `OIDC_ISSUER_URI`, or blank `SOMNISENSE_OIDC_EXPECTED_AUDIENCE` | Startup aborts fail-closed | M3-B |
| **B9–B11** | Confidential BFF Auth Code + explicit PKCE (`S256`), `state`, `nonce`; `code_verifier` mismatch; forged `state` | Valid callback sets `HttpOnly; SameSite=Lax` session cookie (`__Host-` + `Secure` in `prod`); mismatch/forged `state` rejected (`400`/`401`) | M3-B |
| **B12** | ID Token validation (`OidcIdTokenValidator`): missing `client_id` in `aud`, multi-`aud` missing `azp`, `azp != client_id`, untrusted extra `aud` | OIDC login rejected; no session created; audit `DENY` | M3-B |
| **B13** | Both BFF session cookie AND invalid `Authorization: Bearer` header sent to `/api/v1/models` | Chain 1 (`@Order(1)`) wins and returns `401` (never falls back to cookie) | M3-B |
| **B14** | Session fixation & CSRF (`CsrfConfigurer.spa()`): session ID rotates (`changeSessionId`), CSRF token rotates on login, missing/invalid `X-XSRF-TOKEN` on `POST`/`PUT`/`PATCH`/`DELETE` (including `/api/v1/auth/logout`) rejected | New session ID + rotated `XSRF-TOKEN` issued; missing/bad CSRF returns `403`; Bearer Chain 1 still works statelessly | M3-B |
| **B15** | Concurrent-session policy (`maximumSessions(1)`, `SpringSessionBackedSessionRegistry` + `pg_advisory_xact_lock`): parallel logins & sequential re-login | Oldest session evicted deterministically without race; evicted cookie fails next request | M3-B |
| **B16** | `POST /api/v1/auth/logout` (including `PENDING_ACTIVATION` / `SUSPENDED` callers) + admin `SUSPENDED` transition | Local `SPRING_SESSION` + `OAUTH2_AUTHORIZED_CLIENT` purged, cookies cleared, JSON `idpLogoutUrl` returned (validated origin), best-effort RFC 7009 revoke dispatched | M3-B |
| **B17** | M3-A guards preserved: `PENDING_ACTIVATION`, `SUSPENDED` (`AccountLifecycleFilter`), self-promotion/self-suspend/last-admin guards, `StreamUploadAuthorizationFilter` on Chain 1 & Chain 2 | `403`/`409` enforced identically across cookie and bearer chains | M3-B / M3-A |
| **B18** | Unknown routes & inbound `X-Internal-Service-Token` spoofed against Spring Boot | Chain 2 terminal `anyRequest().denyAll()` denies unknown paths; spoofed `X-Internal-Service-Token` grants zero access | M3-B |
| **B19** | Offline operator `system_admin` bootstrap SQL as `somnisense_migrator` + absence of HTTP bootstrap route | First admin & `audit_logs` row created with all 6 `NOT NULL` columns; zero HTTP bootstrap surface | M3-B |
| **B20** | Frontend `bff-oidc` mode: `X-XSRF-TOKEN` sent on both `fetch` and `XMLHttpRequest` (`uploadFormData`) unsafe methods, zero `localStorage`/`sessionStorage`, `/dev-auth/token` tree-shaken in prod build | Verified in Vitest + Playwright BFF tests | M3-B |

---

## 9. Blockers, Assumptions & Unresolved Decisions Before M3-B Authorization

### Blockers (Must Resolve Before Starting M3-B Implementation)
1. **OIDC Identity Provider Not Selected:** User must select Keycloak / Entra External ID / Auth0 / Okta and register client credentials, redirect URIs, and logout URL allow-lists.
2. **M3-B Implementation Not Yet Authorized:** Adding `spring-boot-starter-security-oauth2-client`, `spring-session-jdbc`, and `V11+` DDL migrations awaits explicit authorization.
3. **Offline First `system_admin` Bootstrap Pending:** Active local DB currently has `platform_roles = 0`; the first admin must be provisioned offline via the `somnisense_migrator` SQL runbook before testing admin governance under OIDC.
4. **M3-C Tenant DB Isolation Still Pending:** M3-B adds production OIDC + BFF authentication, **not** PostgreSQL RLS (`M3-C`). Production multi-tenant exposure remains blocked until M3-C (`ENABLE/FORCE RLS` + `SET LOCAL`) is also complete.

### Architectural Assumptions & Deferrals
- **Single-Instance Gateway:** Local workstation/single-node gateway allows `spring-session-jdbc` in PostgreSQL without Redis; future multi-replica clustering would only need sticky sessions or Redis reassessment post-M3.
- **Unresolved Configuration Parameters (Set During M3-B Implementation):** Exact chosen IdP issuer/client registration ID, exact idle timeout (recommended 15–30 min) vs absolute limit (recommended 8–24 h), configurable `SOMNISENSE_MAX_CONCURRENT_SESSIONS` (default `1`), whether `OAUTH2_AUTHORIZED_CLIENT` token encryption-at-rest is enabled in DB, and whether IdP supports RFC 7009 `/revoke`.

---

## 10. M3-B-G1 Readiness Verdict

**Verdict: `PASS WITH CONDITIONS`**

Revision `1.1` resolves all filter-ordering, credential-precedence, `X-Internal-Service-Token` directionality, Spring Security `7.2.0` SPA CSRF (`csrf.spa()` / `SpaCsrfTokenRequestHandler`), Spring Session `4.2.0` JDBC privilege boundaries, concurrent-session serialization, logout/revocation/bearer-expiry, schema-accurate `audit_logs` bootstrap, Spring Security `7.2.0` explicit confidential-client PKCE, and OIDC `aud`/`azp` specification gaps. Implementation of **M3-B** remains gated on explicit user authorization, provider selection, and adherence to M3-A/M3-B/M3-C isolation boundaries.
