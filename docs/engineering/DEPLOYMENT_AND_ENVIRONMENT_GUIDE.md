# SOMNISENSE ADVANCED — Deployment & Environment Configuration Guide (Release 1)

## 1. Current Storage Scope & Single-Node Limitation

- Release 1 uses **private local filesystem storage** (`LocalFilesystemBlobStorageAdapter`) rooted at `SOMNISENSE_STORAGE_ROOT`.
- **Single-node limitation:** Local filesystem storage is coupled to one host volume (`somnisense_uat_pgdata` + `app_storage/` must be backed up and restored as one unit). Multi-replica horizontal scaling requires an explicitly approved shared/object-storage adapter (not invented in Release 1).
- Path validation rejects `..`, URL schemes, symlinks, and NTFS junctions. Restrict directory ACLs strictly to the backend service user (never world-readable).

## 2. Database Role Separation (`V1`–`V31`)

- **`somnisense_migrator`:** Owns schema objects and executes Flyway migrations (`V1`–`V31`). **Required** to run Flyway under `somnisense_migrator` because internal `SECURITY DEFINER` policies (`V12`–`V31`) bind to `current_user = 'somnisense_migrator'`. Never use for serving HTTP traffic.
- **`somnisense_app`:** Runtime JDBC pool role (`NOSUPERUSER`, `NOCREATEDB`, `NOCREATEROLE`, `NOINHERIT`, `NOBYPASSRLS`). Subject to `38/38` `ENABLE + FORCE ROW LEVEL SECURITY` policies.

## 3. Production HTTPS, Keycloak & Secret Requirements

- **TLS mandatory:** Production `prod` profile requires `https://` for `OIDC_ISSUER_URI`, `SOMNISENSE_IDP_ADMIN_BASE_URL`, `revocationUri`, and any non-loopback downstream URL (`InternalUrlValidator`).
- **Keycloak realm overrides:** Before importing `infra/keycloak/realm-somnisense-research.json` into production, replace all `http://127.0.0.1` / `http://host.docker.internal` redirect, web-origin, and backchannel-logout URLs with HTTPS origins, keep `sslRequired: "all"`, and enforce MFA (`CONFIGURE_TOTP` / `webauthn-register`) for privileged roles (`system_admin`, `clinician_reviewer`, `ml_operator`).
- **Secrets (inject via secret manager / transient env — NEVER commit to Git):**
  - `SOMNISENSE_APP_PASSWORD`, `SOMNISENSE_MIGRATOR_PASSWORD`, `POSTGRES_ADMIN_PASSWORD`
  - `SOMNISENSE_OIDC_CLIENT_SECRET`, `SOMNISENSE_IDP_ADMIN_CLIENT_SECRET`
  - `SOMNISENSE_INTERNAL_SERVICE_TOKEN` (`>= 16` chars, distinct from simulator token)
  - `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` (only if simulator is enabled; disabled by default)

## 4. Environment Variable Reference (Key Settings)

| Variable | Default (`prod`) | Notes |
|---|---|---|
| `SOMNISENSE_DB_HOST` / `SOMNISENSE_DB_PORT` / `SOMNISENSE_DB_NAME` | *required* / `5432` / `somnisense_advanced` | No implicit host in `prod`; startup guard rejects `:5434` canonical V12. |
| `SPRING_FLYWAY_ENABLED` | *required* (`true`/`false`) | Must be set explicitly (`DatabaseStartupSafetyValidator`). |
| `SOMNISENSE_STORAGE_ROOT` | `/var/lib/somnisense/app_storage` | Private directory ACL; coupled with PostgreSQL backups. |
| `SOMNISENSE_RUNTIME_BUNDLES_ROOT` | `/var/lib/somnisense/runtime_bundles` | Contains verified frozen `P6B_Hardened6B_DualPath_PlattCal_v1` bundle. |
| `SOMNISENSE_INFERENCE_ENABLED` | `false` | Fail-closed at rest; set `true` only when FastAPI `:8090` + verified P6B bundle are present. |
| `SOMNISENSE_SIMULATOR_ENABLED` | `false` | Not required for Release 1. |
| `SOMNISENSE_OIDC_ENABLED` | `false` | Set `true` with `OIDC_ISSUER_URI`, `SOMNISENSE_OIDC_CLIENT_ID`, `SOMNISENSE_OIDC_CLIENT_SECRET`. |
| `SOMNISENSE_OIDC_REQUIRE_EMAIL_VERIFIED` | `true` | Blocks activation of unverified IdP emails. |
| `SOMNISENSE_EMAIL_PROVIDER` | `disabled` | Production SMTP not enabled in Release 1 (`V31` outbox records `SKIPPED_UNCONFIGURED` when drained). |
| `somnisense.notifications.outbox.scheduler-enabled` | `false` | Set `true` only when async outbox worker polling is intended. |
| `springdoc.api-docs.enabled` / `swagger-ui.enabled` | `false` / `false` | Keep disabled in production; share static `docs/architecture/openapi/somnisense-v1-openapi.json`. |
| `SOMNISENSE_SESSION_COOKIE_NAME` | `__Host-SOMNISENSE_SESSION` | `HttpOnly`, `Secure=true`, `SameSite=Lax`. |

## 5. Frozen Model & Runtime Contract

- Model bundle: `P6B_Hardened6B_DualPath_PlattCal_v1` v1.0.0 (`bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, `calibrator_sha256=30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`).
- `maxAttempts = 1` preserved for inference runs; all 4 operating regimes retain `validated_for_unseen_runtime: false`.
- `spo2_timezone_override` is provenance-only metadata (frozen P6B expects relative seconds).
