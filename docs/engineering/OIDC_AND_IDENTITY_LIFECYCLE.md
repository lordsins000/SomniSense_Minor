# OIDC and Identity Lifecycle Guide (M1)

**Status:** M1 implementation complete (live SMTP/production IdP configuration remains an external deployment prerequisite)  
**Scope:** Non-clinical academic research prototype (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`)

---

## 1. Authentication Architecture

- **Protocol:** OIDC Authorization Code + **PKCE (`S256`)** Backend-for-Frontend (BFF) with JDBC-backed sessions (`SPRING_SESSION`, `30m` timeout, max `3` concurrent sessions per user).
- **Cookie & CSRF:** Production uses `__Host-SOMNISENSE_SESSION` (`HttpOnly`, `Secure`, `SameSite=Lax`, `Path=/`) and `X-XSRF-TOKEN` CSRF protection on state-changing requests.
- **Immutable Identity Key:** SomniSense binds accounts strictly to **`(oidc_issuer, oidc_subject)`**. Email is a human-friendly login identifier managed by Keycloak and is **never** used as the permanent primary/linking key.
- **Zero Local Passwords:** SomniSense PostgreSQL stores **zero** passwords or password hashes. Credentials, email verification, password reset, and MFA live in Keycloak.
- **Authority Source of Truth:** Effective roles and tenant memberships are **always** loaded from PostgreSQL (`platform_roles`, `tenant_memberships`) — never trusted from client headers or unverified JWT role claims.
- **Local Dev Auth Isolation:** `LocalDevAuthController` (`/dev-auth/token`) is strictly `@Profile("local")` and `somnisense.security.local-dev-auth-enabled=false` in `application.yml`. `OidcBffConfiguration` aborts startup if `local` and `prod` profiles co-activate.

---

## 2. Email Verification & Account Lifecycle (`V27`–`V29` + `OidcBffConfiguration`)

| Column (`users`) | Type / Default | Purpose |
|---|---|---|
| `email_verified` | `BOOLEAN NOT NULL DEFAULT FALSE` | Synced from OIDC `email_verified` claim on login via narrow `SECURITY DEFINER` `internal_sync_oidc_email_verification()` (`V28`/`V29`, `ROLE_auth_resolver` + issuer/subject bound) |
| `email_verified_at` | `TIMESTAMPTZ` | Timestamp when current email was verified; **cleared** if email changes materially (case-insensitively) |
| `idp_provisioning_status` | `TEXT NOT NULL DEFAULT 'LINKED'` | `LINKED`, `INVITED`, `PENDING_VERIFICATION`, `DISABLED` (`INVITED`/`PENDING_VERIFICATION` transition to `LINKED` on verified login) |

- **Enforcement:** `somnisense.security.idp-admin.require-email-verified` defaults to **`true`** in `application.yml` (`false` only in `application-local.yml`). Startup fails closed if `prod` sets it to `false`, or if any OIDC override URI (`authorizationUri`, `tokenUri`, `jwkSetUri`, `userInfoUri`, `endSessionUri`, `revocationUri`) does not use HTTPS. When enabled, both `OidcBffConfiguration.somnisenseOidcUserService` (BFF login), `buildStrictResourceServerValidator` (Bearer JWT, type-safe boolean claim check), and `IdentityLifecycleService.linkPatientPortalUserVerified` enforce `email_verified=true`.
- **Email Changes:** Updating an email address via the IdP updates `users.email` while preserving `(oidc_issuer, oidc_subject)` unchanged. Same-email logins never downgrade `email_verified` from `true` to `false`.
- **Suspension & Revocation:** Suspending an account (`PATCH /api/v1/admin/users/{userId}/status`), revoking sessions (`POST /api/v1/admin/users/{userId}/sessions/revoke`), removing a platform role or tenant membership, or revoking a patient-user link triggers issuer+subject-scoped session revocation via `SessionRevocationService` (and best-effort post-commit IdP logout/disable via `KeycloakAdminClient` when configured).

---

## 3. IdP-Backed Staff & Patient Invitations (`KeycloakAdminClient`)

- **Endpoints (existing `GovernanceAdminController`, `system_admin` only):**
  - `POST /api/v1/admin/users/invite` — runs read-only validation tx, then calls Keycloak Admin REST strictly **outside** database transactions (with `VERIFY_EMAIL`, `UPDATE_PASSWORD` required actions from an explicit allow-list), persists the local `PENDING_ACTIVATION` user + tenant membership in a short write tx, and compensates by disabling the IdP account if DB persistence fails. Pre-granting `system_admin` on invitations is rejected (`SYSTEM_ADMIN_DEFERRED_UNTIL_ACTIVATION`). Duplicate IdP accounts return `409 Conflict` (`IDP_USER_ALREADY_EXISTS`).
  - `POST /api/v1/admin/users/{userId}/password-reset` — delegates `UPDATE_PASSWORD` email strictly to Keycloak (rejects `SUSPENDED` accounts and issuer mismatches).
  - `POST /api/v1/admin/users/{userId}/verify-email` — delegates `VERIFY_EMAIL` email strictly to Keycloak (rejects `SUSPENDED` accounts and issuer mismatches; preserves `LINKED` status when already verified).
- **Least-Privilege Service Credentials (environment variables only — never commit):**
  ```env
  SOMNISENSE_IDP_ADMIN_ENABLED=true
  SOMNISENSE_IDP_ADMIN_BASE_URL=https://idp.example.invalid
  SOMNISENSE_IDP_REALM=somnisense-research
  SOMNISENSE_IDP_ADMIN_TOKEN_URI=https://idp.example.invalid/realms/somnisense-research/protocol/openid-connect/token
  SOMNISENSE_IDP_ADMIN_CLIENT_ID=<least-privilege-service-client-id>
  SOMNISENSE_IDP_ADMIN_CLIENT_SECRET=<secret-min-16-chars-from-secret-store>
  SOMNISENSE_IDP_ADMIN_TIMEOUT_SECONDS=5
  SOMNISENSE_OIDC_REQUIRE_EMAIL_VERIFIED=true
  ```
- **Fail-Closed Default:** When `SOMNISENSE_IDP_ADMIN_ENABLED=false` or credentials are missing/short, `KeycloakAdminClient` fails closed with `400 IDP_PROVISIONING_NOT_CONFIGURED`.

---

## 4. Keycloak Realm & External SMTP Configuration

[`infra/keycloak/realm-somnisense-research.json`](../../infra/keycloak/realm-somnisense-research.json) enables:
- `verifyEmail: true`
- `resetPasswordAllowed: true`
- `loginWithEmailAllowed: true`
- `registrationAllowed: false` *(no public self-registration)*
- Realm roles: `system_admin`, `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `patient`
- Backchannel logout: `backchannel.logout.revoke.offline.tokens: "true"`
- Production note: `CONFIGURE_TOTP` and `webauthn-register` are registered with `defaultAction: false` in the local realm template; production deployment must enforce mandatory MFA for privileged roles and override redirect/backchannel URLs to HTTPS.

**External Production SMTP (NOT configured in repo — required before claiming email delivery):**
Configure Keycloak's realm SMTP settings via your deployment secret manager (`host`, `port`, `from`, `ssl`/`starttls`, `auth`, `user`, `password`). For local backend notification tests only, `TestEmailDeliveryAdapter` activates strictly when `somnisense.email.provider=test` (default `disabled` in `application.yml`) and captures generic, non-PHI messages in memory with idempotency-key deduplication.

> **Honesty note:** Production SMTP email delivery, invitation emails, and password-recovery emails have **not** been tested end-to-end against an external mail relay.
