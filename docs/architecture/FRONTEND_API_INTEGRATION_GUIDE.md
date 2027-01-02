# SOMNISENSE ADVANCED — Frontend API Integration Guide (Release 1 Backend Handoff)

- **Canonical OpenAPI Contract:** [`openapi/somnisense-v1-openapi.json`](openapi/somnisense-v1-openapi.json) (`OpenAPI 3.1.0`, `96` paths, `116` operations, generated directly from Spring Boot controllers via `M3OpenApiContractExportTest`)
- **Production Exposure:** `springdoc.api-docs.enabled=false` and `springdoc.swagger-ui.enabled=false` in `application.yml`; frontend teams consume the committed static JSON contract.
- **Disclaimer:** `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`.

## 1. Authentication, Session & CSRF

- **Production / Staging (OIDC BFF):**
  - Authorization Code + PKCE `S256` via `/oauth2/authorization/keycloak`.
  - Session cookie: `__Host-SOMNISENSE_SESSION` (`HttpOnly`, `Secure=true`, `SameSite=Lax`, `Path=/`).
  - CSRF: Call `GET /api/v1/auth/csrf` first; send `X-XSRF-TOKEN` matching the `XSRF-TOKEN` cookie on all state-changing requests (`POST`, `PUT`, `PATCH`, `DELETE`).
  - Logout: `POST /api/v1/auth/logout` (terminates Spring Session JDBC + returns IdP logout URL).
- **Local Development Only (`@Profile("local")`):**
  - Bearer JWT via `POST /dev-auth/token` (strictly disabled in `prod`). Store only in JS memory — never `localStorage`/`sessionStorage`.
- **Mandatory Headers:**
  - `X-Tenant-ID`: UUID of active tenant (required for tenant-scoped endpoints; `400 INVALID_TENANT_ID` if malformed).
  - `X-Request-ID`: Optional UUID echoed in responses and structured logs for correlation.

## 2. Critical Endpoint Migration (M1/M2/M3)

- **Patient Account Linking (BREAKING CHANGE from legacy `PUT`):**
  - **Use:** `POST /api/v1/admin/patients/{patientId}/user-links/{userId}/verify` with explicit institutional identity-verification metadata (`verificationMethod` ≠ `LEGACY_UNRECORDED`, optional `verificationNotesSummary`).
  - **Do NOT use:** Legacy `PUT /api/v1/admin/patients/{patientId}/user-links/{userId}` (now fails closed with **`410 GONE` / `VERIFICATION_REQUIRED`**).
- **Duplicate Patient Search:** `POST /api/v1/patients/duplicates/search` (supports `dateOfBirth: null` and exact MRN / name matching within active tenant).
- **Notification Delivery History:** `GET /api/v1/notifications/{notificationId}/deliveries` (recipient-isolated; uniform `404` on cross-tenant/non-recipient access).
- **Patient Portal Reports:** `GET /api/v1/patient/reports`, `GET /api/v1/patient/reports/{reportId}`, `GET /api/v1/patient/reports/{reportId}/pdf` (only explicitly released reports with active `PORTAL_SUMMARY_READ` consent).

## 3. Error Format (`ProblemDetail` RFC-7807)

All error responses return `{ status, title, detail, errorCode, instance }`:
- `400 VALIDATION_ERROR` / `MALFORMED_REQUEST` / `INVALID_CSV_FORMAT`
- `401` Unauthenticated / invalid bearer token (no silent fallback to session cookie)
- `403 ACCESS_DENIED` (including PostgreSQL RLS `42501` denials mapped cleanly in M3)
- `404` Resource not found (uniform `404` across IDOR probes and invalid `primaryTenantId` → `TENANT_NOT_FOUND`)
- `409` Workflow/state conflict (optimistic `workflowVersion` / `versionLock` mismatches)
- `410 VERIFICATION_REQUIRED` (deprecated unverified link endpoint)
- `413 STREAM_TOO_LARGE` (upload exceeds `2 GiB` audio / `512 MiB` CSV/JSON limits)
- `500 INTERNAL_ERROR` (sanitized; never exposes stacktraces, SQL, or file paths)

## 4. Upload, Download & Validation Constraints

- Multipart uploads (`PUT /api/v1/sessions/{sessionId}/streams/{streamKind}` and versioned asset upload endpoints) enforce pre-multipart auth (`StreamUploadAuthorizationFilter`).
- CSV contract (aligned across `RecordingInspectorService`, `StreamValidator`, and Python `quality_audit.py`): RFC-4180 quoting, max `128` columns, max `65,536` chars/line, max `500,000` data rows (`510,000` total lines), no underscore numeric literals, strictly increasing non-negative relative timestamps for SpO₂ (`[0, 100]%`).
- JSON annotations: heap container stack, max `1,000,000` tokens, max depth `128`.
- Clinician vs patient-safe PDFs are generated separately; patient downloads strip clinician-only internal notes and AI raw identifiers.

## 5. CI Drift Detection

Run `./backend/mvnw -f backend/pom.xml test -Dtest=M3OpenApiContractExportTest` (also executed in `.github/workflows/m3-backend-pr-validation.yml`). CI runs `git diff --exit-code docs/architecture/openapi/somnisense-v1-openapi.json` to catch unreviewed API drift.
