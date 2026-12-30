# SOMNISENSE ADVANCED — M3-B-G2 OIDC Provider Selection & Decision

- **Milestone:** `M3-B-G2` (Read-Only Provider Evaluation & Architecture Decision — Implementation **NOT** Authorized)
- **Authors:** Principal AI Architect (Lead), Research Scientist (Provider Research)
- **Independent Reviewer:** Security Auditor (Read-Only)
- **Date:** `2026-12-09`
- **Upstream Baseline:** [M3_G1_IDENTITY_AND_TENANT_ISOLATION_ARCHITECTURE.md](./M3_G1_IDENTITY_AND_TENANT_ISOLATION_ARCHITECTURE.md), [M3_A_IDENTITY_TENANT_LIFECYCLE_IMPLEMENTATION_REPORT.md](./M3_A_IDENTITY_TENANT_LIFECYCLE_IMPLEMENTATION_REPORT.md), and [M3_B_G1_OIDC_PROVIDER_SELECTION_BFF_ARCHITECTURE_READINESS.md](./M3_B_G1_OIDC_PROVIDER_SELECTION_BFF_ARCHITECTURE_READINESS.md) (Revision `1.1`)
- **Strict Scope Notice:** Documentation-only deliverable. Zero source-code, dependency, database, `.env`, secret, Docker, or IdP configuration changes were executed. A recommendation in this document is **not** authorization to register an IdP or begin M3-B implementation.

---

## 1. Decision Framing & Authority Separation

### 1.1 Authentication vs. Application Authorization Boundary
Per `M3-G1`, `M3-A`, and `M3-B-G1` Revision `1.1`:
- **Identity Provider (IdP) Responsibility:** Solely authenticates human users via OIDC Authorization Code Flow + PKCE (`S256`) to the confidential Spring Boot `4.2.0` / Spring Security `7.2.0` Backend-for-Frontend (BFF), enforces MFA, and provides logout/revocation endpoints.
- **PostgreSQL / Application Responsibility:** All SOMNISENSE roles (`system_admin` in `platform_roles`; `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `patient` in `tenant_memberships`), `PENDING_ACTIVATION | ACTIVE | SUSPENDED` account states ([AccountLifecycleFilter.java](../../../backend/src/main/java/com/somnisense/advanced/security/AccountLifecycleFilter.java)), and tenant memberships ([V10__identity_tenant_lifecycle_foundation.sql](../../../backend/src/main/resources/db/migration/V10__identity_tenant_lifecycle_foundation.sql)) remain governed strictly inside PostgreSQL. In current M3-A [SecurityConfig.java](../../../backend/src/main/java/com/somnisense/advanced/security/SecurityConfig.java#L129-L145), `jwtAuthConverter()` still converts JWT `roles` claims into Spring `GrantedAuthority` while `IdentityLifecycleService` already enforces DB roles for governance/tenancy; M3-B completes stripping JWT `roles` claims unconditionally outside `@Profile("local")`.

### 1.2 Fact vs. Recommendation vs. Assumption Epistemic Labeling
Throughout this document:
- **`[VERIFIED]`** denotes capabilities or baseline facts confirmed directly in repository files (`M3-A`/`M3-B-G1`/`LOCAL_OPERATIONS_RUNBOOK.md`) or current official vendor documentation (`keycloak.org`, `redhat.com`, `learn.microsoft.com`, `auth0.com`, `developer.okta.com`, `okta.com`).
- **`[UNVERIFIED]`** denotes vendor parameters not explicitly confirmed in the inspected official pages (never filled in from memory).
- **`[ASSUMPTION]`** and **`[RECOMMENDATION]`** denote architectural projections or decisions requiring explicit user sign-off.

---

## 2. Comparative Provider Evaluation (Verified Official Facts)

| Evaluation Dimension | 1. Keycloak (`26.8.2` OSS / RHBK `26`) | 2. Microsoft Entra External ID | 3. Auth0 (Okta Customer Identity Cloud) | 4. Okta Customer Identity (OCI / OIE) |
|---|---|---|---|---|
| **Distribution & License** | `[VERIFIED]` Self-hosted open source (**Apache License 2.0**); v26.8.2 released Nov 5, 2026 (`keycloak.org` snapshot as of 2026-12-09). Optional Red Hat Build of Keycloak (RHBK 26: >=2-year lifecycle). | `[VERIFIED]` Managed Microsoft Azure cloud CIAM service (`learn.microsoft.com`). | `[VERIFIED]` Managed SaaS CIAM (Okta CIC, separate infrastructure from Okta OIE). | `[VERIFIED]` Managed SaaS enterprise CIAM on Okta Identity Engine (OIE). |
| **OIDC + PKCE (`S256`) Confidential BFF** | `[VERIFIED]` Full confidential client (`client_secret` / JWT) + `S256` PKCE + `state` + `nonce`. | `[VERIFIED]` Full confidential client (`client_secret` / cert) + `S256` PKCE recommended + `state` + `nonce`. | `[VERIFIED]` Regular Web Application confidential client + `S256` PKCE + `state` + `nonce`. | `[VERIFIED]` Confidential Web client + `S256` PKCE + `state` + `nonce`. |
| **`aud` & `azp` Controls** | `[VERIFIED]` Explicit via `oidc-audience-mapper` / `roles` scope (`aud` omitted if unmapped); `azp` = requesting `client_id`. | `[VERIFIED]` v2.0 `aud` = API/Client ID; `azp` = initiating app ID. | `[VERIFIED]` ID token `aud` = `client_id`; access token `aud` = API identifier; `azp` set when distinct. | `[VERIFIED]` Custom `aud` requires **Custom Authorization Server** (**API Access Management** paid SKU in prod). |
| **MFA (TOTP & Passkeys/WebAuthn)** | `[VERIFIED]` Both built-in (`otp`, `webauthn`) at `$0`, zero tier gating. | `[VERIFIED]` Built-in Passkeys (FIDO2 WebAuthn) + TOTP / Email OTP. | `[VERIFIED]` Passkeys on Free; **MFA disabled on Free** (**Pro MFA/OTP** requires Essentials; **WebAuthn/Push/SMS** requires Professional; **Adaptive MFA** requires Enterprise). | `[VERIFIED]` Built-in FIDO2 WebAuthn/Passkeys + TOTP (Okta Verify / authenticator). |
| **Account Lifecycle & M5 Self-Signup Toggle** | `[VERIFIED]` `enabled: false` + `POST .../logout` + `DELETE .../sessions/{id}` via Admin REST API (in `26.8.2`, custom Admin REST API service-account clients require the built-in **`kc-admin-api`** client scope and Admin API audience check intact). M5 signup controlled by realm `registrationAllowed: true\|false`. | `[VERIFIED]` Graph `accountEnabled = false` + `POST .../revokeSignInSessions`. M5 signup controlled via Graph `PATCH /identity/authenticationEventsFlows/{id}` (`isSignUpAllowed: false`). | `[VERIFIED]` `PATCH /api/v2/users/{id}` (`blocked: true`), Actions, Log/Event Streams. M5 signup disabled via DB Connection toggle or Pre-User Registration Action. | `[VERIFIED]` `/lifecycle/suspend`, `/lifecycle/deactivate`, Event Hooks (`user.lifecycle.*`). Self-Service Registration disabled by default via policy. |
| **Logout & RFC 7009 `/revoke`** | `[VERIFIED]` `end_session_endpoint`, **OIDC Back-Channel Logout 1.0** (IdP sender capability; BFF receiver still required in M3-B), and **RFC 7009 `/revoke`**. | `[VERIFIED]` `end_session_endpoint` + Front-Channel only. **No OIDC Back-Channel Logout; No RFC 7009 `/revoke` endpoint**; `revokeSignInSessions` has a few-minute propagation delay; fixed 24h (SPA/OTP) or 90d refresh TTL. Native CAE in External ID CIAM tenants `[UNVERIFIED]`. | `[VERIFIED]` `/oidc/logout` & `/v2/logout`, **RFC 7009 `/oauth/revoke`**. **Back-Channel Logout 1.0 gated to Enterprise plan.** | `[VERIFIED]` `/oauth2/v1/logout`, **RFC 7009 `/oauth2/v1/revoke`**. Uses Okta **Universal Logout** instead of standard `backchannel_logout_uri`. |
| **Availability / SLA** | `[VERIFIED]` No vendor SLA on self-hosted OSS; team engineers HA replicas & backups. | `[VERIFIED]` **99.99%** Entra ID SLA on paid Azure subscriptions (External ID free-tier SLA exclusions `[UNVERIFIED]`). | `[VERIFIED]` **99.99% financial SLA gated to Enterprise plan only** (no SLA on Free/Essentials/Pro). | `[VERIFIED]` **99.99% SLA** on paid Enterprise contracts. |
| **Pricing & Licensing** | `[VERIFIED]` **$0 software license** (Apache 2.0); RHBK commercial support quote-based `[UNVERIFIED]`. Team funds compute/DB hosting. | `[VERIFIED]` **50,000 MAU/month Free** (Basic). Metered PAYG beyond 50k MAU (exact USD rate & Front Door custom-domain SKU cost `[UNVERIFIED]`); SMS & Go-Local billed separately. | `[VERIFIED]` **Free ($0, 25k MAU, no MFA)** -> Essentials (**$35 B2C / $150 B2B** at 500 MAU) -> Pro (**$240 B2C / $800 B2B** at 500 MAU) -> **Enterprise** (custom quote; re-verify live pricing sheet before procurement). | `[VERIFIED]` No self-serve OCI free tier (sales quote; base cost `[UNVERIFIED]`; API Access Management SKU extra). |
| **Data Residency & Health Compliance (HIPAA/GDPR/DPDP)** | `[VERIFIED]` Full self-hosted sovereignty (US/EU/India/on-prem); zero third-party SaaS IdP BAA dependency. *(Note: self-hosting alone does not establish HIPAA, GDPR, or DPDP compliance; hosting-provider BAA/DPA, technical safeguards, and organizational controls remain mandatory.)* | `[VERIFIED]` Immutable tenant region at creation; paid **Go-Local** covers **AU/JP only**; HIPAA BAA covered via Microsoft Online Services DPA. | `[VERIFIED]` Public cloud US/EU/AU/JP; **HIPAA BAA & Private Cloud strict residency gated to Enterprise only**. | `[VERIFIED]` Regional cells (US/EMEA/APAC) & **HIPAA BAA (Regulated IDaaS Cells) gated to Enterprise**. |

---

## 3. Workstation Hardware & Resource Isolation Analysis

**Target Local Workstation (`[VERIFIED]` via [WINDOWS_11_DEVELOPER_SETUP.md](../../engineering/WINDOWS_11_DEVELOPER_SETUP.md#L19) & [LOCAL_OPERATIONS_RUNBOOK.md](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md)):** Windows 11, Intel i7-14650HX, NVIDIA RTX 5050 (`8 GB` / `8,151 MiB` VRAM), **`16 GB` system RAM**.

### 3.1 Existing Five-Service Footprint (`[VERIFIED]` Limits vs. `[ASSUMPTION]` Host RAM Estimates)

| Service / Component | Verified Runtime Limits (`[VERIFIED]`) | Estimated Host RAM / Resource Impact (`[ASSUMPTION]`) |
|---|---|---|
| **Windows 11 OS + IDE + Browser + WSL2/Docker VM** | Host OS + WSL2 virtualization engine | `[ASSUMPTION]` ~6.0 – 8.0 GB RAM baseline |
| **FastAPI Inference (`:8090`)** | Strictly `--workers 1`; PyTorch `2.11.0+cu128`; `6,144 MiB` audio memory lease; RTX 5050 `8 GB` VRAM | `[ASSUMPTION]` ~2.0 – 4.5 GB host RAM + up to ~6–8 GB VRAM during inference runs |
| **Spring Boot Gateway (`:8081`)** | `-Xmx512m` JVM + non-heap metaspace (`local` profile) | `[ASSUMPTION]` ~0.65 – 0.85 GB RAM |
| **PostgreSQL 19 (`:5434`) + Simulator (`:8091`) + Vite (`:5173`)** | Docker PG 19 (`postgres:19.0-alpine3.23`) + Python simulator (`32` max slots) + Node Vite | `[ASSUMPTION]` ~0.75 – 1.2 GB RAM combined |

### 3.2 Keycloak Memory Requirements & PostgreSQL 19 Constraint
- **Keycloak Quarkus Sizing (`[VERIFIED]`, `keycloak.org`):** Minimum container cap documented at **`750 MB`**; light production baseline **`~1,250 MB`** (`~300 MB` non-heap + `-XX:MaxRAMPercentage=70` -> `1,360 MB` computed floor, `2 GB` recommended per production pod); **`1 vCPU` per `15` password logins/sec** or **`120` refresh token requests/sec** per `1 vCPU` plus startup/GC headroom.
- **Workstation Implication (`[ASSUMPTION]`):** Running a local Keycloak container (`~0.8–1.5 GB`) + its own PostgreSQL container (`~128–256 MB`) **simultaneously** with active PyTorch CUDA inference (`:8090`), Spring Boot, Vite, and IDE on **`16 GB` RAM** will push total commit near host exhaustion and cause Windows/WSL2 paging.
- **PostgreSQL 18 Dedicated Target vs. PostgreSQL 19 Gap:** `[VERIFIED]` Official Keycloak documentation certifies **PostgreSQL `14.x–18.x`** only—PostgreSQL `19` is **not** listed in Keycloak's certified database matrix; whether Keycloak operates cleanly against PostgreSQL `19` at runtime remains `[UNVERIFIED]`. Keycloak must therefore **never** share `somnisense_advanced` (`postgres:19.0-alpine3.23`), and **PostgreSQL `18`** (`postgres:18-alpine` / managed PG 18) is selected as the preferred dedicated Keycloak database (`keycloak_db`) to stay on the newest certified major version while isolating identity tables from clinical/research RLS (`V1`–`V10+`).

---

## 4. User Cohorts: Research Users (M3-B) vs. Patient Portal (Future M5)

1. **Current Scope (M3-B — Closed Research & Clinical Governance Users):**
   - Self-registration **must be disabled** at the IdP (`registrationAllowed: false`). Accounts are administrator-invited/provisioned and still pass through M3-A's PostgreSQL `AccountLifecycleFilter` (`PENDING_ACTIVATION` → manual `system_admin` activation → `ACTIVE`).
   - Users include `researcher_analyst`, `clinician_reviewer`, `ml_operator`, and `system_admin`.
2. **Future Scope (M5 — Patient Portal Scaling, Deferred Out of M3-B):**
   - Patient onboarding introduces higher MAU volume, TOTP/Passkey MFA expectations for health-related access, potential self-registration or clinic-invite workflows, and health-data compliance (`HIPAA BAA` / regional data residency such as EU GDPR or India DPDP).
   - Choosing a provider now that gates MFA, Back-Channel Logout, and BAA/residency behind Enterprise SaaS contracts (`Auth0`, `Okta OCI`) creates severe cost/re-migration risk before M5.

---

## 5. Provider Recommendation & Rejected Alternatives

### 5.1 Recommended Provider: **Keycloak `26.8.2` (Self-Hosted Apache 2.0)**

**`[RECOMMENDATION]`** Pin **Keycloak `26.8.2` (Apache License 2.0, Quarkus distribution)** as the **evaluated baseline OIDC Identity Provider for M3-B and future M5** (deployed with immutable SHA-256 image digest pinning at implementation time), coupled with strict environment separation:
- **Local Daily Development (16 GB Workstation):** Keep existing `@Profile("local")` `/dev-auth/token` (`SecurityConfig` Chain 1) so ML/inference work pays **`0 MB`** extra IdP overhead.
- **Local OIDC/BFF Testing:** Run Keycloak `26.8.2` **strictly on demand** via an isolated Docker Compose `--profile oidc-test` (`1024 MB` cap, `-Xmx512m` heap, `--cache=local`) paired with an isolated **PostgreSQL `18`** container (`keycloak_db`), with FastAPI Inference (`:8090`) stopped during BFF auth testing.
- **Hosted Production:** Deploy dedicated Keycloak `26.8.2` HA replicas (`2 GB` RAM / replica, `--cache=ispn` distributed Infinispan cluster with default `jdbc-ping` discovery + built-in `--cache-embedded-mtls-enabled=true` JGroups mTLS + `persistent-user-sessions`) backed by dedicated managed **PostgreSQL `18` (`keycloak_db`)**, separate from `somnisense_advanced` PostgreSQL `19`.

**Primary Architectural Rationale (`[VERIFIED]` capabilities matched to `M3-B-G1`):**
1. **100% Protocol Fidelity with M3-B-G1 Revision `1.1`:** Natively satisfies confidential BFF + explicit PKCE (`S256`), custom `aud`/`azp` mappers, **RFC 7009 `/revoke`**, and **OIDC Back-Channel Logout 1.0** without missing protocol pieces or Enterprise feature gates. *(Note: Keycloak provides the IdP sender side for Back-Channel Logout 1.0; SOMNISENSE BFF must still implement and test a Spring Security Back-Channel Logout receiver in M3-B if enabled.)*
2. **Zero Feature Paywalls for MFA & M5 Scale:** Native Passkeys (`webauthn`) and TOTP (`otp`) at `$0`; trivial `registrationAllowed: false` enforcement during M3-B; zero MAU tax when M5 adds patients.
3. **Sovereign Hosting Control (Compliance Caveat):** Full institutional/regional hosting control removes third-party SaaS IdP BAA dependencies, **though self-hosting alone does not establish HIPAA, GDPR, or India DPDP compliance**—hosting-provider BAA/DPA, technical encryption/audit safeguards, and organizational controls remain mandatory.
4. **Clean Separation of Concerns:** Keycloak handles authentication only; `somnisense_advanced` PostgreSQL (`V10+`) retains complete authority over roles, tenants, and `AccountLifecycleFilter`.

### 5.2 Managed Runner-Up & Flip Condition: **Microsoft Entra External ID**
- **Why Not Primary:** Missing **RFC 7009 `/revoke`** and **OIDC Back-Channel Logout 1.0**, fixed non-configurable refresh token TTLs (24h/90d), few-minute `revokeSignInSessions` propagation delay, immutable region selection with **Go-Local** paid residency limited to AU/JP only, and unverified native CAE support in External ID external tenants.
- **`[RECOMMENDATION]` Flip Condition:** Approve **Microsoft Entra External ID** instead of Keycloak **if and only if** the team/organization lacks DevOps capacity to patch/operate a self-hosted Keycloak + `keycloak_db` HA stack in hosted production, already standardizes on Azure + Microsoft DPA/BAA, and explicitly accepts replacing RFC 7009 + Back-Channel Logout with `AccountLifecycleFilter` DB suspension + short access tokens + Graph `revokeSignInSessions`.

### 5.3 Explicitly Rejected Alternatives
- **Auth0 (Rejected):** Gates core security and health-research prerequisites behind paid jumps and custom Enterprise contracts—no MFA on Free, Back-Channel Logout + 99.99% financial SLA + Private Cloud residency + HIPAA BAA all locked strictly to **Enterprise** (`auth0.com/pricing`).
- **Okta Customer Identity / OCI (Rejected):** No self-serve free tier for OCI, requires paid `API Access Management` SKU for Custom Authorization Servers (`aud`), relies on proprietary Universal Logout rather than standard `backchannel_logout_uri`, and targets large Enterprise budgets.

---

## 6. Unresolved Risks, Open Items & Decision Gate

| Risk / Unresolved Item | Category | Mitigation / Action Required Before M3-B |
|---|---|---|
| **Self-hosted Keycloak Ops, Patching & Compliance** | Operational / Compliance | Hosted deployment requires digest-pinned upgrades (`26.8.2` -> patched digest), **non-rolling / recreate cluster upgrade** when crossing `26.8.2`'s client-registration policy provider change, `kc-admin-api` scope provisioning for any Admin REST API service accounts (never disabling audience checks), CVE monitoring, Infinispan HA (`>= 2` replicas), TLS proxy, automated `keycloak_db` backups, and hosting-provider BAA/DPA + organizational HIPAA/GDPR/DPDP controls (or commercial RHBK). |
| **PostgreSQL 19 Not in Keycloak Matrix (`[VERIFIED]` certified ceiling = PG `18.x`; PG `19` runtime `[UNVERIFIED]`)** | Compatibility | Never colocate Keycloak schema in `somnisense_advanced` PG 19; isolate Keycloak on a dedicated certified **PostgreSQL `18`** instance (`keycloak_db`). |
| **BFF Back-Channel Logout Receiver Pending** | Security / Integration | Keycloak 26.8.2 covers IdP Back-Channel Logout transmission; M3-B must still implement and test the Spring Boot BFF receiver (`logout_token` validation + session eviction) if enabled. |
| **Workstation 16 GB RAM Contention** | Hardware | Enforce opt-in `oidc-test` profile (`1 GB` cap) with Inference `:8090` stopped during local OIDC integration runs; use existing `/dev-auth/token` for daily ML dev. |
| **Native Webhook Parity (`[UNVERIFIED]`)** | Integration | Do not depend on unverified built-in Keycloak HTTP webhooks in M3-B; use synchronous BFF `/auth/logout` + `AccountLifecycleFilter` DB `users.account_status` checks instead. |
| **Final Provider Sign-Off** | Governance | **User must explicitly approve Keycloak (or select the Entra External ID flip condition)** before authorizing M3-B client/realm creation and Spring Security `oauth2-client` implementation. |
