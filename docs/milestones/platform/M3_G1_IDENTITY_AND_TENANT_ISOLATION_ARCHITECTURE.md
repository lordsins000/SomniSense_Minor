# SOMNISENSE ADVANCED — M3-G1 Identity, Account Lifecycle & Tenant Isolation Architecture

- **Milestone:** `M3-G1` (Read-Only Inspection & Architecture Design — Zero Code, Schema, Config, or Model Changes)
- **Role:** Principal AI Architect
- **Date:** `2026-12-08`
- **Status:** `DESIGN SPECIFICATION — IMPLEMENTATION DEFERRED TO M3-A / M3-B / M3-C`
- **Scope Boundary:** Subscription and billing management remain **`DEFERRED / OUT OF CURRENT SCOPE`**.

---

## 1. Verified Current-State Architecture vs. Target Gaps

Every claim in the "Verified Current State" column below was directly observed in repository files; items in "Target M3 Architecture" are proposed designs.

| Layer / Domain | Verified Current State (M1–M2-D) | Missing / Replacement / Extension Needed for M3 |
|---|---|---|
| **Identity & Account Lifecycle** | No `users`, `tenants`, or `tenant_memberships` tables exist in `V1`–`V9`. `recording_sessions.owner_subject` (`TEXT`) and `session_reviewer_assignments.reviewer_subject` (`TEXT`) store raw JWT `sub` strings. | Add `users` (`PENDING_ACTIVATION`, `ACTIVE`, `SUSPENDED`), immutable `(oidc_issuer, oidc_subject)` mapping, `tenants`, `tenant_memberships`, `platform_roles`, and `patient_user_links` via additive `V10+` migrations. |
| **Authentication (Backend)** | [SecurityConfig.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java) runs a stateless JWT resource server (`SessionCreationPolicy.STATELESS`, CSRF disabled, `anyRequest().denyAll()`). `@Profile("local")` permits `/dev-auth/token` via `LocalJwtService`. Non-`local` profiles rely on Spring's default `issuer-uri` decoder without `aud` or non-blank `sub` validation ([PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md)). | Add `DelegatingOAuth2TokenValidator<Jwt>` (`iss`, `aud`, non-blank `sub`) for bearer JWTs, separate `OidcIdTokenDecoderFactory` (`aud` = `client_id`), fail-closed `prod` startup checks for `OIDC_ISSUER_URI` and `SOMNISENSE_OIDC_EXPECTED_AUDIENCE`, and an OIDC Authorization Code + PKCE BFF session filter chain with CSRF protection. |
| **Authentication (Frontend)** | [authAdapter.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/auth/authAdapter.ts) and [tokenStore.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/lib/auth/tokenStore.ts) store local-dev JWTs in closure memory (`localStorage`/`sessionStorage` unused) and fail closed to `oidc-unconfigured` when `!import.meta.env.DEV`. `vite.config.ts` proxies `/api`, `/dev-auth`, and `/actuator/health`. | Extend `AuthAdapter` with a `bff-oidc` mode using `/oauth2/authorization/{registrationId}`, `/api/v1/auth/me`, and `POST /api/v1/auth/logout` (and proxy `/oauth2` + `/login/oauth2` in Vite dev), while keeping `local-dev` strictly behind `import.meta.env.DEV` + `@Profile("local")`. |
| **Authorization & Tenancy** | `@PreAuthorize` + [SessionAccessGuard.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/security/SessionAccessGuard.java) enforce `system_admin`, `researcher_analyst` (matching `ownerSubject`), and assigned `clinician_reviewer`. No `patient` role or patient portal exists yet; `ml_operator` is currently limited to global `GET /api/v1/models` (`/research`) and receives `403` on `/api/v1/sessions/**`. Zero tenant isolation or `patient_user_links` exist. | Enforce `AccountLifecycleFilter` before authorization, resolve active `tenant_id` per request, project `GrantedAuthority` strictly from `platform_roles` + active tenant's `tenant_memberships`, add `patient` portal scope (`patient_user_links`), and validate reviewer assignment targets against active tenant `clinician_reviewer` memberships. |
| **Database & RLS** | [V1](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V1__initial_core_schema.sql)–[V9](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V9__harden_prediction_run_lineage_immutability.sql) separate `somnisense_migrator` (DDL) from `somnisense_app` (DML), enforce `V4` `REVOKE DELETE`, `V7` finalized-session immutability, and `V9` run-lineage immutability. Zero `ROW LEVEL SECURITY` policies or JDBC `SET LOCAL` context exist. | Bind `SET LOCAL` (`is_local = true`) transaction context (`somnisense.actor_subject`, `somnisense.actor_roles`, `somnisense.tenant_id`, `somnisense.user_id`) on every JDBC transaction, enable `ENABLE` + `FORCE ROW LEVEL SECURITY` across all tenant/user/audit tables, and apply `V10+` privilege revokes. |
| **Audit Logging** | [AuditService.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/service/AuditService.java) writes `ALLOW` (`REQUIRED`) and `DENY`/`ERROR` (`REQUIRES_NEW`) to append-only `audit_logs` protected by `V1` triggers (`reject_audit_mutation`). `SecurityConfig` `authenticationEntryPoint` writes `anonymous` `DENY` records. | Extend audit coverage to user activation, suspension, role grants, tenant membership changes, and cross-tenant denials; add `audit_logs` RLS (`INSERT` for gateway/worker/request actors, `SELECT` for `ROLE_system_admin`, `UPDATE`/`DELETE` unconditionally blocked). |
| **Frozen Baseline** | M1 Python research core, `P6B_Hardened6B_DualPath_PlattCal_v1` (`27` artifacts), `SOMNISENSE Basic`, `V1`–`V9` SQL, `ADV_SIM_9001`/`ADV_SIM_9101` (`0be985d6-3b9f-42d8-85af-8a509cb8aac7`). | **Unchanged & preserved.** |

---

## 2. Proposed Target System Architecture

```mermaid
flowchart TD
    Browser["Browser (Admin / Researcher / Patient Portals)"] -->|"HTTPS + Session Cookie + CSRF (BFF)"| BFF["Spring Boot Gateway & BFF (:8081 local / :8080 prod)"]
    BFF <-->|"OIDC Auth Code + PKCE / JWKS (iss, aud, sub)"| IdP["External OIDC Identity Provider (Provider-Neutral)"]
    BFF -->|"Transaction-Scoped JDBC (SET LOCAL actor + tenant)"| PG["PostgreSQL 19 (ENABLE + FORCE RLS, V10+ Additive)"]
    BFF -->|"X-Internal-Service-Token (Loopback / mTLS)"| Inf["FastAPI Inference Service (:8090, --workers 1, Frozen P6B)"]
    BFF -->|"X-Internal-Service-Token (Loopback / mTLS)"| Sim["FastAPI Simulator Service (:8091, Volatile Slots)"]
```

---

## 3. Section A — Identity & Account Lifecycle

1. **User Identity Model (`users` & `platform_roles`):**
   - `user_id` (`UUID PRIMARY KEY`): immutable internal surrogate key.
   - `(oidc_issuer, oidc_subject)` (`TEXT NOT NULL`, `UNIQUE (oidc_issuer, oidc_subject)`): stable federated identity pair. Never key authorization on mutable `email` or `preferred_username`. Legacy `somnisense-local-dev` issuer subjects are isolated strictly to `@Profile("local")` so production OIDC subjects cannot collide with legacy strings (`researcher.f3`, `live_res`).
   - `display_name` (`TEXT`), `email` (`TEXT`, informational only), `account_status` (`TEXT CHECK IN ('PENDING_ACTIVATION','ACTIVE','SUSPENDED')`), `activated_at`, `suspended_at`, `created_at`, `updated_at`.
   - `platform_roles`: explicit `system_admin` grants (`user_id FK`, `role_name = 'system_admin'`), independent of tenant membership.
2. **Account Lifecycle States & Filter-Chain Placement:**
   - **Filter Placement:** `AccountLifecycleFilter` executes **after authentication and before `AuthorizationFilter` and `StreamUploadAuthorizationFilter`**, ensuring uniform enforcement across `/api/v1/models`, `/api/v1/sessions/**`, `/api/v1/admin/**`, and stream uploads.
   - `PENDING_ACTIVATION`: Initial state on first OIDC login (JIT provisioning) or admin pre-registration. Permitted **only** on `GET /api/v1/auth/me` and `POST /api/v1/auth/logout`; all other `/api/v1/**` endpoints fail closed (`403 ACCOUNT_PENDING_ACTIVATION`).
   - `ACTIVE`: Granted explicitly by an `ACTIVE` `system_admin`. Permitted to access endpoints authorized by `platform_roles` and their active `tenant_memberships`.
   - `SUSPENDED`: Set by `ACTIVE` `system_admin`. Immediately invalidates active BFF sessions and blocks every `/api/v1/**` request (`403 ACCOUNT_SUSPENDED`), even if an upstream IdP token remains unexpired.
   - **Self-Lockout Guard:** Backend rejects suspension or `system_admin` removal of the actor's own account or the last remaining `ACTIVE` `system_admin`.
3. **Active-Tenant Resolution & Per-Tenant Authority Projection:**
   - Users with multiple `tenant_memberships` select an active tenant via `X-Tenant-ID` header (or BFF session active-tenant attribute), validated against `ACTIVE` `tenant_memberships` and `ACTIVE` `tenants` (`403` if non-member; `400 TENANT_SELECTION_REQUIRED` if user belongs to `>1` tenants without selection; platform `system_admin` routes and `/api/v1/auth/me` may operate with empty `tenant_id`).
   - Outside `@Profile("local")` dev mode, JWT `roles` claims are **unconditionally ignored**. Spring Security `GrantedAuthority` is projected strictly from `platform_roles` plus all `ACTIVE` `tenant_memberships.tenant_role` rows for that user in the **active `tenant_id`** (never from other tenants). A user may hold multiple tenant roles within the same tenant (e.g., `researcher_analyst` and `clinician_reviewer`), enforced via `UNIQUE (tenant_id, user_id, tenant_role)` on `tenant_memberships`.
   - `model_versions` (`GET /api/v1/models`) remains a global read-only catalog accessible to any `ACTIVE` authenticated user (`researcher_analyst`, `clinician_reviewer`, `ml_operator`, `system_admin`).

---

## 4. Section B — Tenant & Patient Data Model

```mermaid
erDiagram
    TENANTS ||--o{ TENANT_MEMBERSHIPS : contains
    USERS ||--o{ TENANT_MEMBERSHIPS : holds
    TENANTS ||--o{ TENANT_PATIENT_LINKS : scopes
    PATIENTS ||--|| TENANT_PATIENT_LINKS : owned_by
    USERS ||--o{ PATIENT_USER_LINKS : self_access
    PATIENTS ||--o{ PATIENT_USER_LINKS : linked_subject
    TENANTS ||--o{ SESSION_TENANT_MAP : scopes
    RECORDING_SESSIONS ||--|| SESSION_TENANT_MAP : mapped_to
    USERS ||--o{ SESSION_OWNER_USER_MAP : owns_m3
    RECORDING_SESSIONS ||--o| SESSION_OWNER_USER_MAP : mapped_owner
    PATIENTS ||--o{ RECORDING_SESSIONS : has
    RECORDING_SESSIONS ||--o{ SESSION_REVIEWER_ASSIGNMENTS : assigns

    TENANTS {
        uuid tenant_id PK
        text tenant_slug UK
        text tenant_status
    }
    USERS {
        uuid user_id PK
        text oidc_issuer
        text oidc_subject
        text account_status
    }
    TENANT_MEMBERSHIPS {
        uuid membership_id PK
        uuid tenant_id FK
        uuid user_id FK
        text tenant_role
        text membership_status
    }
    TENANT_PATIENT_LINKS {
        uuid link_id PK
        uuid tenant_id FK
        uuid patient_id UK
    }
    SESSION_TENANT_MAP {
        uuid session_id PK
        uuid tenant_id FK
    }
    SESSION_OWNER_USER_MAP {
        uuid session_id PK
        uuid owner_user_id FK
    }
    PATIENT_USER_LINKS {
        uuid link_id PK
        uuid patient_id FK
        uuid user_id FK
        text link_status
    }
```

### Backward-Compatible Legacy Identity Migration, `INSERT ... RETURNING`, & Pseudonym Uniqueness
- **Preserving `V7` & `V9` Immutability:** `V7__recording_session_finalization.sql` (`enforce_finalized_recording_immutability`) forbids updating `patient_id`, `owner_subject`, or core metadata on finalized `recording_sessions` (`ADV_SIM_9101` `0be985d6-3b9f-42d8-85af-8a509cb8aac7`), and `V9` forbids updating terminal `prediction_runs`. Therefore, `V10+` **never** runs `UPDATE` on existing `recording_sessions`, `prediction_runs`, or `audit_logs` rows.
- **Explicit Legacy Identity & Session Backfill (`V10+` Additive SQL):**
  1. Seed `default_research_tenant` (`tenant_slug = 'default_research_tenant'`, `tenant_status = 'ACTIVE'`) in `tenants`.
  2. Populate `users` (`INSERT ... ON CONFLICT (oidc_issuer, oidc_subject) DO NOTHING`) for every distinct existing `recording_sessions.owner_subject` and `session_reviewer_assignments.reviewer_subject` (including `researcher.f3`, `live_res`) with `oidc_issuer = 'somnisense-local-dev'` and `account_status = 'ACTIVE'`.
  3. Populate `tenant_memberships` (`UNIQUE (tenant_id, user_id, tenant_role)`, `ACTIVE`) via `INSERT ... ON CONFLICT (tenant_id, user_id, tenant_role) DO NOTHING`: assign `researcher_analyst` for existing `recording_sessions.owner_subject` values and `clinician_reviewer` for existing `session_reviewer_assignments.reviewer_subject` values in `default_research_tenant`, preserving both memberships where the same identity holds both responsibilities.
  4. Populate `session_owner_user_map(session_id, owner_user_id)` by joining `recording_sessions.owner_subject` to `users(oidc_issuer = 'somnisense-local-dev', oidc_subject)`, preserving `recording_sessions.owner_subject` untouched.
  5. Populate `session_tenant_map(session_id, default_research_tenant)` and `tenant_patient_links(default_research_tenant, patient_id)` via `INSERT ... SELECT ... ON CONFLICT DO NOTHING`.
- **Local-Dev `AccountLifecycleFilter` Compatibility (`@Profile("local")`):**
  - Existing `@Profile("local")` integration tests and `/dev-auth/token` workflows mint arbitrary test subjects (`researcher.m2d`, `admin.m2d`, `clinician.m2d.gate`, etc.) without pre-registration.
  - Under `@Profile("local")` with `local-dev-auth-enabled=true` **only**, `LocalDevAuthController` / local JIT resolution auto-provisions `users(oidc_issuer = 'somnisense-local-dev', oidc_subject = sub, account_status = 'ACTIVE')`, maps `system_admin` to `platform_roles`, and maps tenant-scoped roles to `ACTIVE` `tenant_memberships` (`UNIQUE (tenant_id, user_id, tenant_role)`) in `default_research_tenant` (while still honoring explicit `SUSPENDED` or `PENDING_ACTIVATION` statuses if a test explicitly sets them). Outside `@Profile("local")`, `AccountLifecycleFilter` strictly enforces `PENDING_ACTIVATION` / `SUSPENDED` fail-closed behavior with zero auto-activation.
- **Resolving RLS `INSERT ... RETURNING` Deadlock:**
  - `V10+` adds a **nullable** `tenant_id UUID REFERENCES tenants(tenant_id)` column to `patients` and `recording_sessions`, populated **only on new `INSERT`s** (existing M1 rows retain `tenant_id IS NULL` and are mapped via `INSERT ... SELECT` into `session_tenant_map(session_id PK, tenant_id)` and `tenant_patient_links(tenant_id, patient_id UNIQUE)` under a seeded `default_research_tenant`).
  - `ENABLE` + `FORCE ROW LEVEL SECURITY` policies on `patients` and `recording_sessions` check `tenant_id = nullif(current_setting('somnisense.tenant_id', true), '')::uuid` **OR** `EXISTS` in `session_tenant_map` / `tenant_patient_links`. Because new Hibernate `INSERT ... RETURNING` statements set `tenant_id` directly on the inserted row, PostgreSQL evaluates the `SELECT` `USING` policy to `true` immediately without chicken-and-egg deadlock.
- **1-to-1 Patient Ownership & Global Pseudonym Collision:** `tenant_patient_links` enforces `UNIQUE (patient_id)` (one owning tenant per patient). Because `V1:5` enforces global `UNIQUE(patient_pseudonym)` and `V3` enforces `chk_patients_synthetic_pseudonym_binding`, `SessionService.createSession` must handle cross-tenant `DataIntegrityViolationException` (`23505`) deterministically as `409 PATIENT_PSEUDONYM_UNAVAILABLE` (or `V11+` may introduce tenant-scoped pseudonym uniqueness for non-synthetic cohorts while keeping `^ADV_SIM_[0-9]{4,}$` intact).
- **Owner & Reviewer Integrity:** New M3 sessions record `session_owner_user_map(session_id, owner_user_id)` alongside `owner_subject`; `PUT /api/v1/sessions/{id}/assignments` validates that the target reviewer resolves to an `ACTIVE` user with an `ACTIVE` `clinician_reviewer` membership in the session's active `tenant_id`.
- **Patient Portal Boundary:** `patient_user_links` (`ACTIVE`/`REVOKED`) binds a `patient`-role `user_id` to their own non-synthetic `patient_id` (`SYNTHETIC_SIM` cannot be bound to portal accounts), exposing strictly read-only summary endpoints (`/api/v1/my/sessions`).

---

## 5. Section C — Provider-Neutral Authentication Architecture

1. **Standardized BFF Endpoints & Dual Security Filter Chains:**
   - **Browser BFF Chain (`@Order(2)`):** Handles `/oauth2/authorization/{registrationId}`, `/login/oauth2/code/{registrationId}`, `/api/v1/auth/me`, `/api/v1/auth/logout`, and browser-initiated `/api/v1/**` requests using Authorization Code + PKCE (`S256`), `state`, and `nonce`. Vite dev proxy (`vite.config.ts`) proxies `/oauth2` and `/login/oauth2` alongside `/api`.
   - **Cookie, Session Fixation & CSRF:** Server-side OAuth2 tokens never enter browser JS or Web Storage. Browser receives an `HttpOnly; SameSite=Lax` session cookie (`__Host-SOMNISENSE_SESSION` with `Secure` in HTTPS `prod`; standard non-`__Host-` cookie for local HTTP `127.0.0.1` testing), Spring Security `changeSessionId` fixation protection, and `CookieCsrfTokenRepository` CSRF enforcement on `POST`/`PUT`/`DELETE`.
   - **Bearer API Chain (`@Order(1)`):** Matches requests carrying `Authorization: Bearer ...` and `@Profile("local")` `/dev-auth/token` with `SessionCreationPolicy.STATELESS` and CSRF disabled, preserving existing automated API tests and local-dev isolation without `403` CSRF conflicts.
2. **Separated ID-Token vs. Access-Token Validation:**
   - **ID Token (`OidcIdTokenDecoderFactory`):** Validates `iss`, `exp`, non-blank `sub`, and ID-token `aud` matching the OAuth2 `client_id`.
   - **Resource Server Access Token (`NimbusJwtDecoder`):** Uses `DelegatingOAuth2TokenValidator<Jwt>` enforcing `JwtValidators.createDefaultWithIssuer(issuerUri)`, `aud` containment against `SOMNISENSE_OIDC_EXPECTED_AUDIENCE`, and non-blank `sub`. `prod` startup aborts if `OIDC_ISSUER_URI` is placeholder, `SOMNISENSE_OIDC_EXPECTED_AUDIENCE` is blank, or `local-dev-auth-enabled=true`.
3. **Logout & Token Lifecycle:** `POST /api/v1/auth/logout` invalidates the BFF session, clears cookies, and invokes IdP `end_session_endpoint` when available. `AccountLifecycleFilter` enforces `users.account_status = 'ACTIVE'` on every request regardless of remaining token TTL.
4. **Open Provider Decisions:** Selection of production OIDC IdP (Keycloak, Entra ID, Okta, Auth0), Redis vs. JDBC Spring Session store for multi-replica BFF, and whether M2M client-credentials tokens are enabled.

---

## 6. Section D — Authorization & PostgreSQL RLS Isolation

1. **PostgreSQL RLS Trust Boundary & GUC Limitations:**
   - Custom PostgreSQL GUCs set via `set_config('somnisense.*', ..., true)` are **application-set session/transaction variables**: any SQL executed on the same `somnisense_app` connection can execute `set_config(...)` or `SET LOCAL` to alter them.
   - **What GUC-backed RLS DOES protect against:** Accidental missing `tenant_id` or ownership predicates in Spring Data JPA / Hibernate queries (defense-in-depth).
   - **What GUC-backed RLS does NOT protect against:** Arbitrary SQL injection, raw unparameterized SQL execution, or compromised `somnisense_app` database credentials.
   - **Mandatory Compensating Controls:** Trusted Spring Boot gateway boundary (`@PreAuthorize`, `SessionAccessGuard`, `AccountLifecycleFilter`), strictly parameterized JPA/JDBC queries (`PreparedStatement` only, zero string concatenation), least-privilege `somnisense_app` (`V2`/`V4`/`V10+` `REVOKE`s, no `SUPERUSER`, no `BYPASSRLS`, no DDL), and immutable `audit_logs` triggers.
2. **Exact Transaction Context Propagation Lifecycle:**
   - **Step-by-step lifecycle on every JDBC transaction:**
     1. Spring `PlatformTransactionManager` / `TransactionTemplate` begins transaction and verifies `autoCommit == false` (fail closed if `autoCommit == true`).
     2. Context decorator executes **parameterized** `PreparedStatement` calls (`SELECT set_config('somnisense.actor_subject', ?, true)`, `...actor_roles`, `...tenant_id`, `...user_id`).
     3. Verify all required context calls succeeded before any application/Hibernate SQL executes. If an exception occurs during context initialization, immediately roll back/abort the transaction, evict/close the broken connection without running any application SQL, and fail closed (`500`/`503`).
     4. Application SQL executes.
     5. `COMMIT` or `ROLLBACK` automatically clears all `is_local = true` GUCs before returning the connection to HikariCP.
   - **Transaction Mode & Edge-Case Coverage:**
     - **Read-Only & Read-Write:** `set_config(..., true)` executes identically in both `@Transactional(readOnly = true)` and read-write transactions.
     - **`Propagation.REQUIRES_NEW` (e.g., `AuditService.recordIndependent`):** Suspends the outer transaction (keeping connection #1 checked out), borrows a second connection (`maximum-pool-size >= 2`), installs its own `SET LOCAL` context, commits, and resumes the outer transaction on connection #1 with the outer transaction's `SET LOCAL` intact.
     - **Nested Transactions (`Propagation.NESTED`):** The current backend uses `JpaTransactionManager` with `HibernateJpaDialect`, where `Propagation.NESTED` is unsupported by default (`NestedTransactionNotSupportedException`). `NESTED` must **not** be assumed to work; savepoint-based nested transaction support would require explicit configuration and verification, and is **not** an M3-C acceptance requirement unless deliberately implemented and tested.
     - **Non-Tenant Contexts:** Auth/JIT lookup binds `ROLE_auth_resolver`; unauthenticated `401` audit inserts bind `somnisense.actor_subject = 'anonymous'`, `ROLE_gateway_anonymous`, `tenant_id = ''`; background workers (`InferenceOrchestrationService`) bind `somnisense.actor_subject = 'system_worker'`, `ROLE_system_worker` without `BYPASSRLS`.
3. **`ENABLE` + `FORCE ROW LEVEL SECURITY` Scope & Fail-Closed Policies:**
   - Enable and force RLS on **all** identity, tenant, clinical/research, and audit tables: `tenants`, `users`, `platform_roles`, `tenant_memberships`, `patients`, `tenant_patient_links`, `patient_user_links`, `recording_sessions`, `session_tenant_map`, `session_owner_user_map`, `session_reviewer_assignments`, `stream_assets`, `signal_quality_assessments`, `prediction_runs`, `predicted_event_intervals`, and `audit_logs`.
   - **Fail-Closed Rule:** Whenever `somnisense.tenant_id` or `somnisense.actor_subject` is `NULL`/blank, all tenant-scoped tables return `0` rows and reject writes (except explicit `ROLE_system_admin` platform operations, `ROLE_system_worker`, `ROLE_auth_resolver` on identity/membership lookup, and `ROLE_gateway_anonymous` `INSERT` on `audit_logs`).
   - **`audit_logs` Policy:** `INSERT` permitted for active request actors, `ROLE_system_worker`, and `ROLE_gateway_anonymous` (`actor_subject = 'anonymous'`); `SELECT` restricted to `ROLE_system_admin`; `UPDATE`/`DELETE`/`TRUNCATE` remain blocked by `V1` triggers and `V2` revokes.
   - **V10+ Privilege Tightening:** `REVOKE INSERT, UPDATE ON model_versions FROM somnisense_app`; `REVOKE UPDATE, DELETE ON predicted_event_intervals FROM somnisense_app`; `REVOKE UPDATE ON stream_assets, signal_quality_assessments FROM somnisense_app`.

---

## 7. Recommended M3 Implementation Sequence

1. **M3-A — Additive Identity, Tenant & Lifecycle Schema + Governance APIs (`V10+`):** `tenants`, `users`, `platform_roles`, `tenant_memberships`, `session_tenant_map`, `session_owner_user_map`, `tenant_patient_links`, `patient_user_links`, nullable `tenant_id` for new `INSERT`s, `AccountLifecycleFilter`, and `V10+` `REVOKE`s.
2. **M3-B — Production OIDC + BFF Authentication & `aud`/`sub` Validation:** Dual filter chains (BFF cookie+CSRF vs bearer), `OidcIdTokenDecoderFactory` + `DelegatingOAuth2TokenValidator<Jwt>`, Vite proxy updates, and frontend `bff-oidc` `AuthAdapter`.
3. **M3-C — JDBC `SET LOCAL` Context Propagation & PostgreSQL `ENABLE/FORCE RLS`:** Transaction-local `set_config(..., true)` decorator, `ROLE_gateway_anonymous`/`ROLE_auth_resolver`/`ROLE_system_worker` contexts, `ENABLE`/`FORCE ROW LEVEL SECURITY` across all 16 tables, and adversarial pool-leak/cross-tenant tests.

---

## 8. M3-A Implementation-Readiness Checklist

- [ ] `V10` migration is strictly additive (`V1`–`V9` untouched; zero `UPDATE` on finalized `recording_sessions`, terminal `prediction_runs`, or `audit_logs`).
- [ ] `default_research_tenant` seeded; `tenant_memberships` uses `UNIQUE (tenant_id, user_id, tenant_role)`; legacy `researcher.f3` / `live_res` / existing `owner_subject` & `reviewer_subject` mapped to `users` (`ACTIVE`), `tenant_memberships` (preserving dual `researcher_analyst` + `clinician_reviewer` roles where applicable), `session_owner_user_map`, `session_tenant_map`, and `tenant_patient_links` (`UNIQUE(patient_id)`).
- [ ] Nullable `tenant_id` added for new `patients` and `recording_sessions` `INSERT`s so M3-C `INSERT ... RETURNING` succeeds without RLS deadlock.
- [ ] `AccountLifecycleFilter` placed before `AuthorizationFilter` / `StreamUploadAuthorizationFilter`; `@Profile("local")` `local-dev-auth-enabled=true` auto-provisions `ACTIVE` local test users in `default_research_tenant` so existing M1/M2 local-dev tests pass, while non-`local` profiles fail closed on `PENDING_ACTIVATION` / `SUSPENDED`.
- [ ] Cross-tenant pseudonym `23505` collisions map to `409 PATIENT_PSEUDONYM_UNAVAILABLE`; `PUT /sessions/{id}/assignments` validates `ACTIVE` `clinician_reviewer` membership in the session's active `tenant_id`.
- [ ] `V10+` `REVOKE` privilege tightening applied (`model_versions`, `predicted_event_intervals`, `stream_assets`, `signal_quality_assessments`).
