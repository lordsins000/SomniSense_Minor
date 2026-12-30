# SOMNISENSE ADVANCED — M3-B-G2 Identity & Deployment Architecture

- **Milestone:** `M3-B-G2` (Read-Only Deployment Architecture — Implementation **NOT** Authorized)
- **Lead Author:** Principal AI Architect
- **Independent Reviewer:** Security Auditor (Read-Only)
- **Date:** `2026-12-09`
- **Companion Decision:** [M3_B_G2_OIDC_PROVIDER_DECISION.md](./M3_B_G2_OIDC_PROVIDER_DECISION.md)
- **Upstream Specifications:** [M3_B_G1_OIDC_PROVIDER_SELECTION_BFF_ARCHITECTURE_READINESS.md](./M3_B_G1_OIDC_PROVIDER_SELECTION_BFF_ARCHITECTURE_READINESS.md) (Revision `1.1`), [M3_G1_IDENTITY_AND_TENANT_ISOLATION_ARCHITECTURE.md](./M3_G1_IDENTITY_AND_TENANT_ISOLATION_ARCHITECTURE.md), [LOCAL_OPERATIONS_RUNBOOK.md](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md)
- **Evaluated IdP Baseline:** **Keycloak `26.8.2` (Apache 2.0)** pinned by immutable SHA-256 image digest at implementation, paired with a dedicated **PostgreSQL `18`** instance (`keycloak_db`).
- **Strict Scope Notice:** Documentation-only deliverable. Zero source-code, Docker Compose, database, `.env`, secret, or container changes were performed.

---

## 1. Three-Stage Environment Strategy

To protect the **16 GB RAM / 8 GB RTX 5050 Windows 11** research workstation while maintaining strict parity with hosted production security invariants, SOMNISENSE ADVANCED separates identity deployment into three distinct operational modes:

| Stage | Target Environment | Identity Mechanism | Compute & Database Isolation |
|---|---|---|---|
| **Stage A: Local Daily Dev (Current Workstation)** | Windows 11 (`127.0.0.1`) | Existing `@Profile("local")` `/dev-auth/token` (`LocalJwtService`, `LOCAL_DEV_ISSUER`) — **0 MB IdP RAM overhead** | 5 baseline tiers ([LOCAL_OPERATIONS_RUNBOOK.md](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md)): Vite `:5173`, Spring Boot `:8081` (`-Xmx512m`), Inference `:8090` (`--workers 1`), Simulator `:8091`, PostgreSQL 19 `:5434`. |
| **Stage B: Production-Like OIDC/BFF Testing (Opt-In Profile)** | Windows 11 (`127.0.0.1`, opt-in) | On-demand **Keycloak `26.8.2`** (`--cache=local` single-node) via future Compose profile (`--profile oidc-test`), **Inference `:8090` stopped** | Dedicated Keycloak container (`quay.io/keycloak/keycloak@sha256:<pinned-26.8.2-digest>`, `mem_limit: 1024m`, `JAVA_OPTS_KC_HEAP="-Xms256m -Xmx512m"`, loopback-bound e.g. `127.0.0.1:8180`) + dedicated **PostgreSQL `18`** container (`keycloak_db`, `mem_limit: 256m`), completely isolated from PG 19 `somnisense_advanced` (`:5434`). |
| **Stage C: Future Hosted Production** | Linux Cloud / Institutional Host | Dedicated **Keycloak `26.8.2` HA cluster** (`>= 2` replicas, `--cache=ispn` + JGroups TLS + `persistent-user-sessions`) behind TLS 1.3 Reverse Proxy; `/dev-auth/token` profile-blocked | Dedicated managed/isolated **PostgreSQL `18` HA** (`keycloak_db`) separate from **`somnisense_advanced` PostgreSQL `19`** (`V1`–`V10+` + M3-C RLS); Inference workers on isolated GPU compute nodes over private network/mTLS. |

---

## 2. Target Topology Diagrams

### 2.1 Stage B — Local Production-Like OIDC/BFF Testing (`127.0.0.1`, `16 GB` Host)

```mermaid
flowchart LR
    Browser["Browser (http://127.0.0.1:5173)"] -->|"Same-Origin Cookies + X-XSRF-TOKEN"| Vite["Vite Proxy :5173 (/api, /oauth2, /login/oauth2, /logout; xfwd/redirect_uri aligned)"]
    Browser <-->|"Top-Level OIDC Auth Redirect & MFA (127.0.0.1:8180)"| KC["Keycloak 26.8.2 Container (:8180, --cache=local, Cap 1 GB)"]
    Vite -->|"HTTP Loopback"| SB["Spring Boot BFF :8081 (-Xmx512m)"]
    SB <-->|"Server-Side Token / JWKS / Back-Channel Logout / /revoke"| KC
    KC -->|"Dedicated Identity Store"| KCPG["PostgreSQL 18 (keycloak_db, Cap 256 MB)"]
    SB -->|"somnisense_app (SPRING_SESSION + V10+ Domain)"| APPPG["PostgreSQL 19 (:5434, somnisense_advanced)"]
    SB -->|"Loopback X-Internal-Service-Token"| SIM["FastAPI Simulator :8091 (Inference :8090 Stopped)"]
```

*(Vite Proxy Condition for M3-B: [vite.config.ts](../../../frontend/vite.config.ts#L47-L61) currently uses `changeOrigin: true` without `xfwd: true`. During Stage B OIDC callback testing, either set `xfwd: true` in Vite paired with `server.forward-headers-strategy=framework` on Spring Boot `:8081` OR configure explicit `redirect-uri=http://127.0.0.1:5173/login/oauth2/code/{registrationId}` so OAuth redirects return to `:5173` rather than `:8081`.)*

### 2.2 Stage C — Hosted Production Topology

```mermaid
flowchart TD
    Users["Researchers / Clinicians / Admins / (M5 Patients)"] -->|"HTTPS TLS 1.3 (HSTS)"| RP["TLS Reverse Proxy / Ingress (app.<domain> vs auth.<domain>)"]
    RP -->|"app.<domain>: SPA Static Assets + /api/v1/** + /oauth2/** + /login/oauth2/** + /logout"| GW["Spring Boot BFF & Resource Gateway (:8080, prod profile)"]
    RP -->|"auth.<domain>: /protocol/openid-connect/* + /login-actions/* + /resources/* (/admin & /account blocked)"| KC["Keycloak 26.8.2 HA Cluster (2+ Replicas, --cache=ispn, 2 GB RAM each)"]
    KC <-->|"JGroups mTLS + jdbc-ping (Default Stack)"| KC
    KC -->|"Dedicated Private Subnet (TLS)"| KCPG["Managed PostgreSQL 18 HA (keycloak_db)"]
    GW <-->|"Private/TLS OIDC Discovery / JWKS / Token / /revoke / Back-Channel Logout Receiver"| KC
    GW -->|"somnisense_app (V11+ Session/OIDC + M3-C ENABLE/FORCE RLS)"| APPPG["PostgreSQL 19 (somnisense_advanced)"]
    GW -->|"Private Network / mTLS + Distinct >=16-char X-Internal-Service-Token"| GPU["FastAPI Inference (--workers 1, Frozen P6B) & Simulator"]
    Ops["Admin Bastion / Private VPN"] -->|"MFA + Allow-listed IP Only"| KCADM["Keycloak Admin Console (/admin) & DB Admin/Migrator"]
```

### 2.3 Keycloak `26.8.2` Production HA Architecture & Failover Validation
- **Distributed Infinispan (`--cache=ispn`) vs. `--cache=local`:**
  - **Stage B Local (`--cache=local`):** Single-node dev mode disables Infinispan clustering while keeping `persistent-user-sessions` active in `keycloak_db`. `--cache=local` is **forbidden in multi-replica Stage C HA** because `authenticationSessions` (transient login/MFA state) and `realms`/`users` cache invalidations remain node-local.
  - **Stage C Production HA (`--cache=ispn`):** Run `>= 2` identical Keycloak `26.8.2` nodes with `--cache=ispn` and default `persistent-user-sessions` enabled in PostgreSQL `18`.
  - **Node Discovery & Encrypted Cache Communication:** Standardize on Keycloak `26.8.2`'s default **`jdbc-ping`** discovery stack (`--cache-stack=jdbc-ping` / `JDBC_PING` via `keycloak_db`, valid across both VM/Compose and Kubernetes without deprecated `DNS_PING`). Encrypt all JGroups cluster/state-transfer traffic on the private subnet using Keycloak's built-in JGroups mTLS (`--cache-embedded-mtls-enabled=true`, with automatic 30-day rotation or custom `--cache-embedded-mtls-key-store-file` / `--cache-embedded-mtls-trust-store-file`).
  - **Failover Validation Criteria (Required Stage C Gate):** (1) Terminate 1 of 2 Keycloak pods mid-session → verify load balancer stops routing to failed node via `:9000/health/ready`, surviving node serves active sessions from `persistent-user-sessions` + `keycloak_db`, and fresh OIDC + PKCE logins succeed; (2) Disable a user via Admin API on node A → verify node B rejects token refresh/login immediately without stale cache; (3) Verify BFF Back-Channel Logout receiver endpoint (`logout_token` signature + `sid`/`sub` eviction in `JdbcIndexedSessionRepository`) if back-channel logout is enabled.

---

## 3. Database Isolation & Role Architecture

1. **Strict Engine & Instance Separation (`[VERIFIED]` requirement):**
   - `somnisense_advanced` runs **PostgreSQL `19.0`** (`V1`–`V10+`) and retains strict ownership via `somnisense_migrator` (`NOSUPERUSER`) and restricted runtime DML via `somnisense_app` ([docker-compose.yml](../../../docker-compose.yml)).
   - Keycloak `26.8.2` is officially certified on **PostgreSQL `14.x–18.x`** (`[VERIFIED]`), **not `19.x`**. Therefore, Keycloak **must use a separate PostgreSQL `18` instance (`keycloak_db`)** (newest certified PG major) with its own dedicated role (`keycloak_db_user`, `NOSUPERUSER`), separate storage volume, and zero network/SQL access to clinical/research tables.
2. **BFF Session & Application Identity Tables (`somnisense_advanced`, `V11+`):**
   - `SPRING_SESSION`, `SPRING_SESSION_ATTRIBUTES`, and `OAUTH2_AUTHORIZED_CLIENT` live in `somnisense_advanced` under `somnisense_migrator` DDL ownership with `SELECT, INSERT, UPDATE, DELETE` granted solely to `somnisense_app`.
   - Per `M3-B-G1` Revision `1.1`, `SPRING_SESSION.PRINCIPAL_NAME` and `OAUTH2_AUTHORIZED_CLIENT.principal_name` must be sized (`TEXT`/`VARCHAR(512)` or `user_id` UUID `36` chars) to avoid overflow from Keycloak `oidc_issuer|oidc_subject` keys, `OAUTH2_AUTHORIZED_CLIENT` token encryption-at-rest should be evaluated before cloud deployment, and M3-C PostgreSQL RLS must coordinate `SPRING_SESSION` lookups under `ROLE_auth_resolver` prior to `somnisense.tenant_id` binding.
3. **Zero Frozen Impact:** Neither `keycloak_db` nor `V11+` touches `V1`–`V10`, `model_versions`, `recording_sessions` (`V7` finalized rows), `prediction_runs` (`V9` terminal rows), `audit_logs`, or `P6B_Hardened6B_DualPath_PlattCal_v1`.

---

## 4. TLS, Reverse Proxy & Cookie Security

1. **Hosted Production TLS & Proxy Headers:**
   - TLS `1.3` (TLS `1.2+` minimum strong cipher suites) terminated at the public reverse proxy/load balancer with strict HSTS.
   - Reverse proxy forwards sanitized `X-Forwarded-Proto`, `X-Forwarded-Host`, `X-Forwarded-Port`, and `X-Forwarded-For` headers (stripping untrusted client-supplied forwarding headers at ingress) to Spring Boot (`server.forward-headers-strategy=framework`) and Keycloak (`KC_PROXY_HEADERS=xforwarded`, hostname verification enabled). **Both backend services must be firewall/subnet-isolated from direct public access so external callers cannot bypass the reverse proxy and spoof `X-Forwarded-*` headers.**
   - **Dedicated Auth Subdomain & Same-Origin App/BFF Boundary:** Host the React SPA and Spring Boot BFF (`/api/v1/**`, `/oauth2/**`, `/login/oauth2/**`, `/logout`) together on the primary application origin (`https://app.<domain>`), while hosting Keycloak on a **dedicated origin** (`https://auth.<domain>`). Because OIDC Authorization Code uses top-level browser redirects, `SameSite=Lax` + `__Host-SOMNISENSE_SESSION` (`HttpOnly; Secure; Path=/`) work cleanly across domains without third-party cookie blockage, while preventing `XSRF-TOKEN` and `__Host-SOMNISENSE_SESSION` cookies from ever leaking to Keycloak endpoints.
   - **Keycloak Public vs. Restricted Endpoints:** Public ingress on `auth.<domain>` permits only `/realms/{realm}/protocol/openid-connect/**`, **`/realms/{realm}/login-actions/**`** (needed for login POSTs, TOTP/WebAuthn MFA challenges, and required actions), and `/resources/**`. Both **`/admin/**`** and **`/realms/{realm}/account/**`** (unnecessary during closed M3-B enrollment) must be blocked on public ingress, leaving `/admin/**` accessible solely over VPN/bastion allow-list.
2. **Local Port & Bind Safety:**
   - Retain `127.0.0.1:8081` (`local` profile) to avoid host `0.0.0.0:8080` `httpd.exe` conflict ([LOCAL_OPERATIONS_RUNBOOK.md](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md)); bind optional local `oidc-test` Keycloak solely on loopback (`127.0.0.1:8180`, never `0.0.0.0`), and keep `local-dev-auth-enabled=false` mandatory in `prod`.
3. **Compliance Boundary (Hosted Operations):**
   - Self-hosting Keycloak on institutional/cloud infrastructure **does not itself establish HIPAA, GDPR, or India DPDP compliance**. Production compliance still requires hosting-provider BAA/DPA agreements, disk/backup encryption, TLS, audit retention, breach-response procedures, and administrative governance controls.

---

## 5. Backup, Recovery & Key Rotation Strategy

1. **`somnisense_advanced` (PostgreSQL 19 — Clinical, Sessions & Audit):**
   - Execute logical custom-format backups (`pg_dump -Fc`) per [DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md](../../engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md#L34-L40) as `POSTGRES_ADMIN_USER` (`somnisense_pg_admin`, or a dedicated `BYPASSRLS` backup role in hosted production — **never** `somnisense_migrator` once M3-C `FORCE ROW LEVEL SECURITY` is enabled, because `FORCE RLS` constrains even table owners), alongside `pg_restore --list` verification, SHA-256 checksums, and WAL PITR archiving in hosted production.
   - Ensure backup artifacts never expose unencrypted OAuth2 tokens publicly; store dumps on encrypted backup storage with restricted ACLs.
2. **`keycloak_db` (PostgreSQL 18 — Realms, Users & Credentials), Patching & Rollback Policy (`26.8.2` Upgrading Guide):**
   - **Image-Digest Pinning & CVE Monitoring:** Pin the Keycloak container strictly by immutable SHA-256 image digest (`quay.io/keycloak/keycloak@sha256:...` for `26.8.2`, never mutable `:latest` tags). Monitor Keycloak GitHub Security Advisories / Quay releases continuously for security patches.
   - **Non-Rolling Upgrade Exception (`26.8.2` Client-Registration Policy Provider):** Per the official Keycloak `26.8.2` upgrading guide, `26.8.2` introduces a new built-in **client-registration policy provider** unrecognized by older cluster nodes. Rolling upgrades across mixed-version nodes into `26.8.2` are **not supported**; operators **must stop all cluster nodes and upgrade together (or execute a recreate update)** during a maintenance window after capturing a verified pre-upgrade `pg_dump -Fc` snapshot of `keycloak_db`.
   - **Backup Compatibility & Upgrade Discipline:** Run automated `pg_dump -Fc` + PITR WAL backups on `keycloak_db` alongside sanitized realm config templates (excluding secrets). Always capture a verified pre-upgrade `pg_dump -Fc` snapshot immediately before applying any `26.8.x` patch or minor upgrade.
   - **Rollback Policy:** Because Keycloak schema migrations in `keycloak_db` are forward-only, **never** roll back a Keycloak container digest against a forward-migrated database. Rollback requires restoring both the prior pinned container digest **and** the matching pre-upgrade `keycloak_db` backup snapshot.
   - **JWKS & Key Recovery:** Because Keycloak stores active realm signing keys (JWKS) in `keycloak_db`, restoring `keycloak_db` recovers user credential hashes (`Argon2id`/`PBKDF2`), WebAuthn registrations, and active key metadata together. Key rotation uses Keycloak's dual active/passive key model so old tokens remain verifiable until natural `exp` expiry (`<= 5–15 min`).
3. **Never Run `docker compose down -v`:** Volume preservation rules from M2-C apply equally to `somnisense_advanced_pgdata` and any future `keycloak_pgdata` volume.

---

## 6. Monitoring, Audit Logging & Administrative Access

1. **Dual Audit Trail:**
   - **Application & Security Audits (`somnisense_advanced.audit_logs`):** Append-only `V1` table records all HTTP `401`/`403` denials, `AccountLifecycleFilter` rejections, session/QC/run governance actions, `system_admin` role mutations, and offline `somnisense_migrator` bootstrap/recovery events.
   - **IdP Authentication Events (`Keycloak Admin & Login Events`):** Enable Keycloak Login Events (`LOGIN`, `LOGIN_ERROR`, `LOGOUT`, `CODE_TO_TOKEN`) and Admin Events (`USER`, `CLIENT`, `REALM_ROLE`, `USER_SESSION`) forwarded via structured JSON logs to centralized monitoring (`[ASSUMPTION]` log sink configured at hosted deployment). Never log `code_verifier`, `client_secret`, access/refresh tokens, or `X-Internal-Service-Token` headers.
2. **Health & Readiness Endpoints:**
   - Spring Boot: `/actuator/health/liveness` & `/actuator/health/readiness` (verified `UP`).
   - Keycloak `26.x`: management port (`9000` default in Keycloak 25+/26 Quarkus) `/health/ready` and `/health/live`, kept private (never exposed on public ingress).
3. **Administrative Access & Break-Glass Control:**
   - **Keycloak Realm Admins & `kc-admin-api` Scope Requirement (`26.8.2`):** Separate break-glass admin realm (`master`) from user realm (`somnisense`); enforce hardware security key / TOTP MFA; disable public `/admin` access; export minimal realm admin privileges. Per the Keycloak `26.8.2` upgrading guide, any custom service-account client or automation script calling the Keycloak Admin REST API **must be assigned the built-in `kc-admin-api` client scope** (as default or requested optional scope) and carry the realm Admin API audience; **never disable the Admin REST API audience security check** as a workaround.
   - **SOMNISENSE `system_admin`:** Initial bootstrap and locked-out recovery run solely in PostgreSQL (`platform_roles`) via offline `somnisense_migrator` SQL ([M3-B-G1 §6](./M3_B_G1_OIDC_PROVIDER_SELECTION_BFF_ARCHITECTURE_READINESS.md#L165-L223)), while ongoing runtime `system_admin` grants/revokes execute through `GovernanceAdminController` protected by M3-A's `PESSIMISTIC_WRITE` + scalar last-admin guards (`IdentityLifecycleService`).

---

## 7. Readiness Gate & Upgrade/Deployment Acceptance Criteria

Implementation of **M3-B** must **not** begin until:
1. User approves **Keycloak `26.8.2`** (or selects the **Microsoft Entra External ID** managed alternative and signs off on its revocation trade-offs).
2. User grants explicit separate authorization for **M3-B implementation** (`spring-boot-starter-security-oauth2-client`, `spring-session-jdbc`, `V11+` session/authorized-client schema, optional Compose `--profile oidc-test` with PG 18 `keycloak_db` & digest-pinned Keycloak `26.8.2`, Vite proxy extension, Spring Security Back-Channel Logout receiver if enabled, and frontend `bff-oidc` adapter + dual `client.ts` CSRF support).
3. **M3-C (`ENABLE`/`FORCE ROW LEVEL SECURITY` + `SET LOCAL`)** remains explicitly scheduled immediately after M3-B before any multi-tenant hosted exposure.

### Future Keycloak `26.8.2` Upgrade & Deployment Acceptance Criteria
- **Non-Rolling Recreate Upgrade Gate:** Upgrades into `26.8.2` must execute as a full-cluster stop/upgrade or recreate deployment (zero mixed-version rolling pods) after taking a verified `keycloak_db` `pg_dump -Fc` snapshot.
- **`kc-admin-api` & Audience Enforcement Gate:** Confirm the Admin REST API audience security check remains enabled, any Admin REST API service-account client holds `kc-admin-api` + Admin API audience, and negative testing without `kc-admin-api` fails with `401 Unauthorized`.
