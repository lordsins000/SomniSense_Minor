# SOMNISENSE ADVANCED — PHASE 0 READ-ONLY FULL-APPLICATION AUDIT REPORT

> [!IMPORTANT]
> **Phase 0C Update Notice (23 December 2026):** This file preserves the original Phase 0 audit report (prior SHA-256: `FDA40A74A94176258404253B028399F46B8940A06F1B1A3536934289ECE5B215`) verbatim in Sections 1–20 below, followed by the authoritative **[Phase 0B Independent Review and Phase 0C Reconciliation Addendum](#phase-0b-independent-review-and-phase-0c-reconciliation-addendum)**. Where a severity, classification, or interpretation differs between Sections 1–20 and the Addendum, the **Phase 0C Reconciliation Addendum** supersedes the original text.

**Date:** 23 December 2026  
**Audit Phase:** Phase 0 — Mandatory Read-Only Full-Application Audit  
**Primary Engineering Agent:** Antigravity  
**Project Authority:** Project Lead (Approval Required Before Any Phase 1 Work)  
**Approved Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Authoritative Specification:** `_project_spec\SOMNISENSE_ADVANCED_PHASE0_HANDOFF_AND_SPECIFICATION.zip`  
- Verified SHA-256: `8CFFFFE6A956DDB61931D2E83AFEF7248BE67C58090CF1FB2722C685C26A131F` (exact match; 18/18 documents read in memory without extraction).  
**Simulator Scope Decision:** **OUT OF SCOPE** for Release 1 (existing simulator code preserved untouched; excluded from remediation roadmap).

> **Read-Only Attestation:** No application source code, database, migration, model asset, dependency lockfile, Docker config, or Git branch/history was modified. No external project roots (`SOMNISENSE_ADVANCED`, `I:`) were accessed. The sole intentionally authored project file is this `AUDIT_REPORT.md`. Running offline Maven unit tests generated gitignored output under `backend/target/`, preserved per audit instructions.

---

## Section 1 — Executive Summary and Readiness

**Overall Readiness Verdict: NOT READY for Release 1 clinical recorded-study workflow or feature-freeze. Ready to enter a planned, prioritized Phase 1 remediation once approved by the Project Lead.**

The existing codebase represents a **genuinely engineered, security-conscious non-clinical research prototype** — not a fake mockup. It includes a Spring Boot 4.2.0 control plane with PostgreSQL Force-RLS across 22 tables, OIDC BFF + CSRF + JDBC session revocation, streaming SHA-256-verified file ingestion, a durable fenced GPU inference queue with strict retry policies, a React 19 + TanStack Query + Radix SPA with zero mock data or `localStorage` tokens, and a strict zero-pickle FastAPI inference service.

However, measured against the **23 December 2026 authoritative specification** for a multi-patient sleep-study management and AI-assisted clinical review platform, **three Critical and six High gaps block Release 1**:

1. **Missing Clinical Reporting, Doctor Approval, Release & Notifications (Critical — `F-001`, `F-002`):** Across the entire repository (including newer branches `origin/integration/phase1-core-remediation`, `origin/ux1/product-experience-redesign`, and `runtime/r7-repeatable-demo`), there are **zero** report entities, PDF generators, clinician review notes, approval/return workflows, or notifications. Worse, `PatientPortalSummaryService` currently exposes completed AI run summaries directly to the linked patient **without any doctor approval or release gate**.
2. **Missing Active Model Weights & Runtime Environment (Critical — `F-003`):** The workspace contains **0** trained weight files, calibration JSONs, or `bundle_manifest.json` files for `P6B_Hardened6B_DualPath_PlattCal_v1` (28 files expected by `build_runtime_bundle.py`). Real inference cannot execute.
3. **Authentication, Role & Domain Model Mismatch (High — `F-004` to `F-007`):**
   - No local password authentication, invitation/activation token, or password-recovery backend exists (production depends on external Keycloak OIDC; local dev uses unauthenticated `POST /dev-auth/token` minting arbitrary roles including `system_admin`).
   - Roles are research-oriented (`researcher_analyst`, `clinician_reviewer`, `ml_operator`, `system_admin`, `patient`), not Admin/Doctor/Staff/Patient clinical permissions; doctors (`clinician_reviewer`) cannot create or edit patients.
   - Patient records hold only `patient_pseudonym` + `cohort_origin` (globally unique regex `^ADV_[A-Z]+_[0-9]{4,}$`), with no demographics, MRN, medical history, or edit endpoint.
   - Synthetic demo patients (`SYNTHETIC_SIM` / `ADV_SIM_*`) are explicitly **blocked** from the patient portal by code (`PatientRegistryService.isPortalEligible`) and DB trigger (`V13: trg_patient_user_links_non_synthetic`), blocking Release 1 demo Acceptance Criterion H.
4. **Windows Concurrency Failure in Baseline Unit Tests (High — `F-008`):** Offline backend unit testing executed **100 tests across 15 suites** (`99 passed, 0 failures, 1 error`). `AtomicFilesystemPromotionTest.concurrentReadersSeeOnlyWholeOldOrNewCanonicalPayload` failed with `StorageFailureException` on `LocalFilesystemBlobStorageAdapter.promoteVerifiedBlob` line 182.
5. **No Application Dockerfiles / No Frontend or Python Runtime Installed (High — `F-009`):** `docker-compose.yml` defines PostgreSQL and opt-in Keycloak only (no Dockerfiles for backend, frontend, or `inference_service`). Frontend tests/builds and Python tests could not run because `node_modules` and `.venv` are not installed yet.

---

## Section 2 — Repository, Branch, Commit and Working-Tree Status

| Property | Value | Status / Evidence |
|---|---|---|
| Approved workspace | `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor` | CONFIRMED |
| Repository root | `C:/Users/LORD/Downloads/Advanced_Minor/SomniSense_Minor` | CONFIRMED (`git rev-parse --show-toplevel`) |
| Current branch | `p2/p2-final-closure-readiness` | CONFIRMED |
| Current `HEAD` commit | `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (`20f4fdb`) | CONFIRMED |
| Git remote `origin` | `https://github.com/lordsins000/somnisense-advanced.git` (fetch/push; no embedded credentials) | CONFIRMED |
| Tracked files | `224` (`6` modified, `218` unmodified) | CONFIRMED |
| Modified tracked files | `README.md`, `docs/planning/ANTIGRAVITY_EXECUTION_HANDOFF.md`, `docs/planning/PHASE_1_ROADMAP_AND_ACCEPTANCE_GATES.md`, `docs/research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md`, `pyproject.toml`, `uv.lock` | CONFIRMED |
| Untracked entries | `418` (`414` transferred source/docs/tests/infra/simulator + `1` `_project_spec/` + `3` `_transfer_staging/`) | CONFIRMED |
| Preserved materials | `.kilo/agents/data.md`, `.vscode/settings.json`, `r7_cycle1_evidence.json`, `r7_cycle1_status.json`, `r7_cycle2_status.json`, `_transfer_staging/`, `_project_spec/` | CONFIRMED (all exist & untouched) |
| Spec archive integrity | `SHA-256: 8CFFFFE6A956DDB61931D2E83AFEF7248BE67C58090CF1FB2722C685C26A131F` (18/18 files) | CONFIRMED |
| Branch divergence note | `HEAD` (`20f4fdb`) is **44 commits behind** `origin/integration/phase1-core-remediation` (`72b8f53`) and **17 commits behind** `origin/main` (`17af181`). Newer branches `ux1/product-experience-redesign` (`0e41300`) and `runtime/r7-repeatable-demo` (`bbe542c`) exist locally. | CONFIRMED (Phase 0A ref inventory) |
| Disk space on `C:` | `72.20 GB` free / `300.67 GB` total | CONFIRMED (`Win32_LogicalDisk`) |

### Toolchain Versions Verified
| Tool | Version | Path |
|---|---|---|
| `git` | `2.56.0.windows.4` | `C:\Program Files\Git\cmd\git.exe` |
| `java` | OpenJDK Temurin `25.0.5.1` LTS | `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot\bin\java.exe` |
| `node` | `v26.13.1` | `C:\Program Files\nodejs\node.exe` |
| `npm` | `11.20.0` | `C:\Program Files\nodejs\npm.ps1` |
| `python` | `3.15.2` *(note: repo requires `>=3.12,<3.13`)* | `C:\Python315\python.exe` |
| `uv` | `0.13.9` | `C:\Users\LORD\AppData\Local\Microsoft\WinGet\Links\uv.exe` |
| `docker` | `29.10.2` (`57d3ebd`) | `C:\Program Files\Docker\Docker\resources\bin\docker.exe` |
| `mvn` / `pnpm` | Not installed globally (Maven wrapper `backend\mvnw.cmd` + `~/.m2` cache present) | — |

---

## Section 3 — Architecture and Component Inventory

```text
React 19 SPA (frontend/, Vite 8, TS 6, Tailwind 4, TanStack Query 5, Radix)
        |
        | HTTP/JSON + XHR multipart uploads (/api/v1, /oauth2, /dev-auth)
        v
Spring Boot 4.2.0 Control Plane (backend/, Java 25, port 8081 local / 8080 prod)
   ├── Security: OIDC BFF + JDBC Session + CSRF + LocalDev JWT (local only)
   ├── Persistence: PostgreSQL (Flyway V1–V14, 22 tables w/ FORCE RLS)
   ├── Storage: LocalFilesystemBlobStorageAdapter (opaque keys, SHA-256)
   ├── Async Queue: DurableInferenceQueueService + GpuResourceLeaseService
   ├── Internal HTTP -> FastAPI Inference Service (inference_service/, :8090)
   │                        └── Editable dep: src/somnisense_advanced/ (DSP + models)
   └── [OUT OF SCOPE] Simulator Service (simulator_service/, :8091) + simulator/
```

| Module / Directory | Status | Files (clean) | Purpose |
|---|---|---:|---|
| `backend/` | Tracked | `153` | 94 Java main classes, 16 resources (`application*.yml` + `V1`–`V14`), 39 Java test files, Maven wrapper |
| `frontend/` | Untracked (clean copy) | `175` | React 19 SPA (`src/app`, `src/components`, `src/pages`, `src/hooks`, `src/lib`, `src/test`) |
| `inference_service/` | Tracked | `19` | Internal FastAPI AI service (8 routes), zero-pickle bundle verifier, inference engine, GPU fencing, 5 test files |
| `src/somnisense_advanced/` | Untracked | `25` | Core DSP/feature extraction, readers (APSAA, ScienceDB 19070), P4B-02/P6A/P6B models & calibration |
| `tests/` | Untracked | `17` | 11 data/model pytest suites + 6 simulator pytest suites |
| `infra/` & `docker-compose.yml` | Untracked | `6` | Postgres 19 Compose, opt-in Keycloak 26.8.2 (`oidc-test`), role init & first-admin SQL bootstrap |
| `simulator/` & `simulator_service/` | Untracked (preserve) | `23` | **OUT OF SCOPE** playback core + FastAPI service (:8091) |
| `docs/` & `README.md` | Mixed | `201` | Historical architecture, dataset audits, milestones, research, QA reports |
| `.github/workflows/` | Tracked | `9` | CI verification workflows |

---

## Section 4 — Frontend Audit

### Route Inventory (`frontend/src/app/routes.tsx`, `frontend/src/config/navigation.ts`)
| Path | Component | Guard Roles | Real API Connected? | Notes |
|---|---|---|---|---|
| `/` | `OverviewPage` | Public | Partial (`GET /actuator/health`, `GET /api/v1/models` on demand) | Static architecture/orientation landing page for **all** roles (no role-specific post-login dashboard redirect) |
| `/recordings` | `LazyRecordingsPage` | `researcher_analyst`, `clinician_reviewer`, `system_admin` | Yes (`/api/v1/sessions`) | Session intake & listing |
| `/recordings/:sessionId` | `LazyRecordingDetailPage` | same | Yes (`/api/v1/sessions/{id}`, streams, assignments) | Upload + reviewer assignment |
| `/simulator` | `LazySimulatorPage` | `researcher_analyst` | Yes (`/simulator/playbacks`) | **OUT OF SCOPE** for Release 1 — still routed & in sidebar |
| `/signal-quality` | `LazySignalQualityPage` | `researcher_analyst`, `clinician_reviewer`, `system_admin` | Yes (`/quality`, `/quality-check`) | Phase 6B causal QC audit |
| `/inference-runs` | `LazyInferenceRunsPage` | same | Yes (`/runs`) | Enqueue & inspect prediction runs |
| `/event-analysis` | `LazyEventAnalysisPage` | same | Yes (`/runs/{runId}/events`, `/timeline`) | Synchronized SpO₂ + prob timeline canvas |
| `/patients` | `LazyPatientRegistryPage` | same | Yes (`/api/v1/patients`) | Pseudonymous registry & consent only (no demographics, no medical history, no edit form) |
| `/patient-portal` | `LazyPatientPortalPage` | `patient` | Yes (`/api/v1/patient/consent`, `/summary`) | Consent withdrawal + non-clinical summary (no released reports, no PDF download) |
| `/research` | `LazyResearchPage` | all except `patient` | Yes (`/api/v1/models`) | Model registry |
| `/settings` | `LazySettingsPage` | all authenticated | Yes (`/api/v1/auth/me`) | Account profile & tenant context |
| `/admin` | `LazyAdminGovernancePage` | `system_admin` | Yes (`/api/v1/admin/**`, `/api/v1/audit-logs`) | Users, tenants, memberships, links, audit logs |
| `/gateway-access` | `LazyGatewayAccessPage` | all authenticated | Yes | Session status & auth controls |

### Frontend Findings Summary
- **Positive (CONFIRMED):** Zero hardcoded mock patient/report arrays, zero `localStorage`/`sessionStorage` token storage, zero hardcoded backend URLs (relative `/api/v1` proxied by `frontend/vite.config.ts`), in-memory token store (`tokenStore.ts`), CSRF header injection (`client.ts` line 326), XHR upload progress (`client.ts` line 269), UUID validation before request construction, and clean Vite proxy (`DEV_API_PROXY_TARGET` default `http://127.0.0.1:8081`).
- **Gap — Auth UX (`F-004`, CONFIRMED):** `resolveAuthMode()` (`authAdapter.ts` lines 29–46) defaults to `local-dev` in Vite dev mode, rendering `LocalDevAuthDialog` ("Mint Local Token") with user-selectable roles including `system_admin`. Outside dev (`!isDev`), it forces `bff-oidc` (Keycloak redirect). No password sign-in, invitation acceptance, or password-recovery UI exists.
- **Gap — Multi-tenant role display (`F-013`, CONFIRMED):** `normalizeRolesFromAccount()` (`authAdapter.ts` lines 113–129) merges active roles across **all** active tenant memberships rather than scoping to `activeTenantId`. (Backend still enforces tenant-scoped roles per request.)
- **Gap — Missing Release 1 screens (`F-001`, CONFIRMED):** No doctor review queue, clinician notes editor, report preview/approval/return UI, PDF viewer/download, patient medical history / edit UI, notification center, or separate role-specific landing dashboards.
- **Gap — `local-dev` logout (`F-004`, CONFIRMED):** `createLocalDevAuthAdapter().signOut()` (`authAdapter.ts` line 108) is a no-op because local dev JWTs are stateless with no revocation endpoint.
- **Note:** `frontend` cannot be built/tested in Phase 0 (`node_modules` absent); static analysis only.

---

## Section 5 — Complete Backend Endpoint Inventory

**Total REST handler mappings inspected:** `53` across `8` Spring Boot controllers + `8` FastAPI routes in `inference_service` + `10` out-of-scope FastAPI routes in `simulator_service`.

### 5.1 Spring Boot Control Plane (`backend/src/main/java/com/somnisense/advanced/web/`)

| # | Method | Path | Controller | Auth / `@PreAuthorize` | Object/Tenant Scoping | Service | Notes / Gaps |
|---:|---|---|---|---|---|---|---|
| 1 | `GET` | `/api/v1/auth/csrf` | `AuthController` | Public (`permitAll`) | N/A | Spring CSRF | Materializes deferred `XSRF-TOKEN` cookie |
| 2 | `POST` | `/api/v1/auth/logout` | `AuthController` | Authenticated (incl. `SUSPENDED`) | Own session | `SessionRevocationService` | Revokes JDBC session + clears cookies + optional IdP logout URL |
| 3 | `POST` | `/dev-auth/token` | `LocalDevAuthController` | Public (`@Profile("local")` + prop only) | Default research tenant | `LocalJwtService`, `IdentityLifecycleService` | **DEV RISK**: Mints arbitrary roles (incl. `system_admin`) & auto-provisions user; no rate limit; disabled outside `local` |
| 4 | `GET` | `/api/v1/auth/me` | `GovernanceAdminController` | `isAuthenticated()` | Self | `IdentityLifecycleService` | Allowed for `PENDING_ACTIVATION` |
| 5 | `GET` | `/api/v1/admin/users` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform (RLS) | `IdentityLifecycleService` | Lists user accounts |
| 6 | `POST` | `/api/v1/admin/users` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | Provisions `PENDING_ACTIVATION` OIDC `(issuer, subject)` only (no email invite/password) |
| 7 | `GET` | `/api/v1/admin/users/{userId}` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | User detail |
| 8 | `PATCH` | `/api/v1/admin/users/{userId}/status` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | Calls `revokeAllSessionsForUser` on `SUSPENDED` |
| 9 | `GET` | `/api/v1/admin/users/{userId}/memberships` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | User tenant memberships |
| 10 | `GET` | `/api/v1/admin/assignments` | `GovernanceAdminController` | `hasRole('system_admin')` | Active tenant (RLS) | `SessionService` | Lists reviewer assignments |
| 11 | `GET` | `/api/v1/admin/tenants` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | Lists tenants |
| 12 | `POST` | `/api/v1/admin/tenants` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | Creates tenant |
| 13 | `PUT` | `/api/v1/admin/tenants/{tenantId}/memberships` | `GovernanceAdminController` | `hasRole('system_admin')` | Target tenant | `IdentityLifecycleService` | Grants tenant role |
| 14 | `DELETE` | `/api/v1/admin/tenants/{tenantId}/memberships/{userId}/{tenantRole}` | `GovernanceAdminController` | `hasRole('system_admin')` | Target tenant | `IdentityLifecycleService` | Does **not** explicitly revoke active sessions (DB roles still reloaded on non-local requests) |
| 15 | `PUT` | `/api/v1/admin/users/{userId}/platform-roles/{roleName}` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | Grants `system_admin` |
| 16 | `DELETE` | `/api/v1/admin/users/{userId}/platform-roles/{roleName}` | `GovernanceAdminController` | `hasRole('system_admin')` | Platform | `IdentityLifecycleService` | Blocks self-revoke; does **not** explicitly call `revokeAllSessionsForUser` |
| 17 | `GET` | `/api/v1/admin/patient-links` | `GovernanceAdminController` | `hasRole('system_admin')` | `X-Tenant-ID` (RLS) | `IdentityLifecycleService` | Lists portal links |
| 18 | `GET` | `/api/v1/admin/patients/{patientId}/user-links` | `GovernanceAdminController` | `hasRole('system_admin')` | `X-Tenant-ID` (RLS) | `IdentityLifecycleService` | Links for one patient |
| 19 | `PUT` | `/api/v1/admin/patients/{patientId}/user-links/{userId}` | `GovernanceAdminController` | `hasRole('system_admin')` | `X-Tenant-ID` (RLS) | `IdentityLifecycleService` | Explicit 1:1 link; blocks `SYNTHETIC_SIM` |
| 20 | `DELETE` | `/api/v1/admin/patients/{patientId}/user-links/{userId}` | `GovernanceAdminController` | `hasRole('system_admin')` | `X-Tenant-ID` (RLS) | `IdentityLifecycleService` | Revokes portal link |
| 21 | `GET` | `/api/v1/patients` | `PatientController` | `researcher_analyst`, `clinician_reviewer`, `system_admin` | Active tenant (RLS) | `PatientRegistryService` | Optional `cohortOrigin` filter; **no search/pagination** |
| 22 | `POST` | `/api/v1/patients` | `PatientController` | `researcher_analyst`, `system_admin` | `X-Tenant-ID` | `PatientRegistryService` | **GAP**: `clinician_reviewer` cannot create; pseudonym only |
| 23 | `GET` | `/api/v1/patients/{patientId}` | `PatientController` | `researcher_analyst`, `clinician_reviewer`, `system_admin` | Active tenant (RLS) | `PatientRegistryService` | **GAP**: no `PUT`/`PATCH` edit or medical history |
| 24 | `GET` | `/api/v1/patients/{patientId}/consent` | `PatientController` | `researcher_analyst`, `system_admin` | Active tenant (RLS) | `PatientConsentService` | Reads portal consent history |
| 25 | `POST` | `/api/v1/patients/{patientId}/consent` | `PatientController` | `researcher_analyst`, `system_admin` | Active tenant (RLS) | `PatientConsentService` | Appends consent event; blocks `SYNTHETIC_SIM` |
| 26 | `GET` | `/api/v1/patient/consent` | `PatientPortalController` | `hasRole('patient')` | Own active link + tenant | `PatientConsentService` | Returns own consent status |
| 27 | `POST` | `/api/v1/patient/consent/withdraw` | `PatientPortalController` | `hasRole('patient')` | Own active link + tenant | `PatientConsentService` | Appends `WITHDRAWN` event |
| 28 | `GET` | `/api/v1/patient/summary` | `PatientPortalController` | `hasRole('patient')` | Own active link + consent + tenant | `PatientPortalSummaryService` | **CRITICAL (`F-002`)**: exposes `COMPLETED`/`ABSTAINED_FULL` runs w/o doctor approval |
| 29 | `GET` | `/api/v1/patient/summary/sessions/{sessionId}` | `PatientPortalController` | `hasRole('patient')` | Own active link + consent + tenant | `PatientPortalSummaryService` | Same missing approval gate; no report/PDF download |
| 30 | `GET` | `/api/v1/models` | `RegistryAndAuditController` | `isAuthenticated()` | Global registry | `ModelVersionRepository` | **LOW**: `patient` role can also query `/api/v1/models` |
| 31 | `GET` | `/api/v1/audit-logs` | `RegistryAndAuditController` | `hasRole('system_admin')` | Platform (RLS) | `AuditLogRepository` | Bounded `limit` `1..500`; LIKE escaped |
| 32 | `GET` | `/api/v1/sessions` | `SessionController` | `researcher_analyst`, `clinician_reviewer`, `system_admin` | Owner / assigned / admin + RLS | `SessionService` | Lists visible sessions |
| 33 | `POST` | `/api/v1/sessions` | `SessionController` | `hasRole('researcher_analyst')` | `X-Tenant-ID` | `SessionService` | Creates study; auto-creates patient if absent |
| 34 | `GET` | `/api/v1/sessions/{sessionId}` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `SessionService` | Session detail + stream SHA verification |
| 35 | `PUT` | `/api/v1/sessions/{sessionId}/streams/{streamKind}` (multipart) | `SessionController` | `canModifySession` (+ pre-filter) | Owner only + RLS | `StreamIngestService` | Max 2 GiB audio / 512 MB text; idempotent replay |
| 36 | `PUT` | `/api/v1/sessions/{sessionId}/streams/{streamKind}` (octet-stream) | `SessionController` | `canModifySession` (+ pre-filter) | Owner only + RLS | `StreamIngestService` | Streaming upload |
| 37 | `GET` | `/api/v1/sessions/{sessionId}/streams` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `StreamIngestService` | Metadata + SHA verification (no file bytes) |
| 38 | `GET` | `/api/v1/sessions/{sessionId}/streams/{streamKind}` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `StreamIngestService` | Metadata + SHA verification (no download endpoint) |
| 39 | `PUT` | `/api/v1/sessions/{sessionId}/assignments` | `SessionController` | `canManageAssignments` | Owner/admin + RLS | `SessionService` | Assigns eligible `clinician_reviewer` in tenant |
| 40 | `DELETE` | `/api/v1/sessions/{sessionId}/assignments/{reviewerSubject}` | `SessionController` | `canManageAssignments` | Owner/admin + RLS | `SessionService` | Revokes reviewer assignment |
| 41 | `POST` | `/api/v1/sessions/{sessionId}/quality-check` | `SessionController` | `canModifySession` | Owner only + RLS | `InferenceOrchestrationService` | Calls FastAPI `/internal/v1/quality-audit` |
| 42 | `GET` | `/api/v1/sessions/{sessionId}/quality` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `InferenceOrchestrationService` | Lists QC assessments |
| 43 | `POST` | `/api/v1/sessions/{sessionId}/runs` | `SessionController` | `canModifySession` | Owner only + RLS | `InferenceOrchestrationService` | Enqueues async persistent `PredictionRun` (202 Accepted) |
| 44 | `GET` | `/api/v1/sessions/{sessionId}/runs` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `InferenceOrchestrationService` | Lists runs |
| 45 | `GET` | `/api/v1/sessions/{sessionId}/runs/{runId}` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `InferenceOrchestrationService` | Run status/metrics |
| 46 | `GET` | `/api/v1/sessions/{sessionId}/runs/{runId}/events` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `InferenceOrchestrationService` | Predicted event intervals |
| 47 | `GET` | `/api/v1/sessions/{sessionId}/runs/{runId}/timeline` | `SessionController` | `canReadSession` | Owner/assigned/admin + RLS | `InferenceOrchestrationService` | Calls FastAPI `/internal/v1/timeline-slice` |
| 48 | `POST` | `/api/v1/sessions/{sessionId}/finalize` | `SimulatorController` | `canModifySession` | Owner only + RLS | `RecordingFinalizationService` | Freezes recording session (`finalized_at` immutable trigger in `V7`) |
| 49–53 | `POST`/`GET`/`DELETE` | `/api/v1/sessions/{sessionId}/simulator/playbacks/**` (5 routes) | `SimulatorController` | `canModifySession` | Owner only + RLS | `SimulatorOrchestrationService` | **OUT OF SCOPE** — simulator playback endpoints |

### 5.2 Internal Python Services
- **`inference_service` (`:8090`, `X-Internal-Service-Token` required on all 8 routes, loopback-only default, docs disabled):** `GET /internal/v1/health`, `GET /internal/v1/liveness`, `GET /internal/v1/readiness`, `GET /internal/v1/cuda-status`, `GET /internal/v1/metrics`, `POST /internal/v1/quality-audit`, `POST /internal/v1/infer`, `POST /internal/v1/timeline-slice`.
- **`simulator_service` (`:8091`, out of scope, preserved):** 10 internal routes (`health`, `liveness`, `readiness`, `metrics`, plus 6 playback routes).

### 5.3 Missing Endpoints Required by Release 1 Specification
- **Auth/accounts:** password login/change/reset, account invitation/activation tokens (non-OIDC environments), session listing/revocation API.
- **Patients:** patient search/pagination, `PUT`/`PATCH /api/v1/patients/{id}`, medical history / clinical notes CRUD with change history.
- **Doctor review & reporting:** review queue, clinician notes, report draft/preview/version list, `POST approve`, `POST return-for-correction`, `POST release`, external signed PDF attachment upload, authorized PDF download.
- **Patient portal:** released-only report list & secure download, correction requests.
- **Notifications:** in-app notification list & mark-read endpoints.
- **Assets:** authorized binary stream download endpoint (only metadata exists today).

---

## Section 6 — Authentication and Account Lifecycle

- **Production / BFF mode (`SecurityConfig.java`, `OidcBffConfiguration.java`):** Real Spring Security OAuth2 Client (Keycloak Authorization Code + PKCE) + JDBC-backed `SPRING_SESSION` (`__Host-SOMNISENSE_SESSION`, `HttpOnly`, `Secure`, `SameSite=Lax`, 30m timeout, max 3 concurrent sessions) + `CookieCsrfTokenRepository` (`.spa()`, `X-XSRF-TOKEN`) + persistent OIDC back-channel logout (`JdbcBackedOidcBackChannelLogoutHandler`). Default profile is `prod` (`application.yml` line 5) and `validateProfileAndFailClosedConfiguration()` fails closed if neither OIDC BFF nor a valid HTTPS JWT issuer is configured. **No password hashing (`BCrypt`/`Argon2`) exists in backend** because password verification is delegated to Keycloak.
- **Local dev mode (`application-local.yml`, `LocalDevAuthController.java`):** Unauthenticated `POST /dev-auth/token` mints a 900s HS256 JWT for **any subject and any roles** (including `system_admin`) and auto-provisions them into DB. Guarded by `@Profile("local")` + `local-dev-auth-enabled=true` (blocked outside `local` and blocked when `local`+`prod` are both active). **Also note:** `cookie.secure: false` in `application-local.yml` line 21.
- **Account lifecycle (`AccountLifecycleFilter.java`, `IdentityLifecycleService.java`):** Enforces `PENDING_ACTIVATION`, `ACTIVE`, and `SUSPENDED` **server-side** before authorization. First-time OIDC logins start `PENDING_ACTIVATION` with zero roles (cannot access business APIs). `updateAccountStatus(..., SUSPENDED)` calls `sessionRevocationService.revokeAllSessionsForUser(saved)` (`IdentityLifecycleService.java` line 920).
- **Gaps (`F-004`, `F-010`, `F-011`):**
  1. No rate limiting / brute-force protection anywhere in Spring Boot.
  2. No CORS configuration bean (relies solely on same-origin Vite proxy / reverse proxy).
  3. No email/SMS invitation or password-reset backend.
  4. `revokePlatformRole` and `revokeTenantMembership` do not explicitly invoke `revokeAllSessionsForUser` (though non-local requests reload authorities from DB each call).
  5. First admin bootstrap relies on a manual SQL/PowerShell script (`infra/postgres/admin/bootstrap_first_system_admin.sql`).

---

## Section 7 — Authorization and Security

### Strong Controls Verified (CONFIRMED)
- **Defense-in-depth PostgreSQL RLS:** 22 tables have `ENABLE` + `FORCE ROW LEVEL SECURITY` (`V12` + `V13`), enforced via `TenantContextJpaTransactionManager` + `DbContextHolder`.
- **DB-resolved roles:** Outside `local-dev` tokens, `SecurityConfig.jwtAuthConverter()` (lines 355–362) **ignores JWT `roles` claims** and loads authoritative roles strictly from PostgreSQL.
- **Pre-multipart upload authorization:** `StreamUploadAuthorizationFilter` runs before Spring MVC resolves multipart bodies, blocking unauthorized 2 GiB uploads early.
- **Object-level session checks:** `SessionAccessGuard` enforces `canReadSession`, `canModifySession`, `canManageAssignments` across all `/api/v1/sessions/{sessionId}/**` routes.
- **Safe error handling:** `GlobalExceptionHandler` returns RFC 7807 `ProblemDetail` with `include-stacktrace: never` and `include-message: never` (`application.yml` lines 53–54).
- **Append-only audit trail:** `audit_logs` has immutability & no-truncate triggers (`V1`) and `REVOKE UPDATE, DELETE, TRUNCATE` (`V2`).

### Security Findings & Subtle Risks
- **CRITICAL (`F-002`) — Unapproved AI findings exposed to patients:** `PatientPortalSummaryService.java` lines 302–316 returns `COMPLETED`/`ABSTAINED_FULL` metrics directly to linked patients without doctor approval or release.
- **MEDIUM (`F-012`) — Temporary `ROLE_system_admin` RLS elevation inside patient summary projection:** `PatientPortalSummaryService.buildTenantBoundProjectionContext()` (lines 285–297) sets `ROLE_system_admin` in `DbExecutionContext` scoped to `access.tenantId()`/`access.patientId()` so the read-only projection can query `patients`/`recording_sessions`/`prediction_runs`. Soundly fenced today, but any future bug inside that read transaction bypasses per-patient RLS.
- **MEDIUM (`F-014`) — Global `patient_pseudonym` uniqueness across tenants:** `V1__initial_core_schema.sql` line 5 enforces `UNIQUE` globally (not `(tenant_id, patient_pseudonym)`), and `SessionService.java` line 127 returns `409 PATIENT_PSEUDONYM_UNAVAILABLE` if another tenant already registered that pseudonym (minor cross-tenant existence oracle + prevents two clinics from sharing an identifier).
- **LOW (`F-015`) — Role model & permission matrix mismatch vs spec:** Spec forbids admin from gaining clinical permissions implicitly, while `SessionAccessGuard.canReadSession` allows `system_admin` to read all sessions and `PatientController` allows `system_admin` to create patients and record consent. Also `GET /api/v1/models` is `isAuthenticated()`, allowing `patient` accounts to inspect internal model metadata.
- **LOW (`F-016`) — No rate limiting / no explicit CORS policy / no security headers config (CSP/HSTS):** No Spring rate limiter, `CorsConfigurationSource`, or explicit CSP/HSTS customization found in `SecurityConfig.java`.

---

## Section 8 — Database and Data Integrity

- **Engine:** PostgreSQL (Compose uses `postgres:19.0-alpine3.23` on `5434`; `application-local.yml` targets isolated Stage 5 DB on `5435` with `DatabaseStartupSafetyValidator` blocking `:5434` and blocking Flyway on `:5435`).
- **ORM / Migration:** Spring Data JPA (`ddl-auto: validate`, `open-in-view: false`) + Flyway `V1`–`V14` (14 SQL files).
- **Core tables (22 w/ FORCE RLS):** `tenants`, `users`, `platform_roles`, `tenant_memberships`, `patients`, `tenant_patient_links`, `patient_user_links`, `patient_consent_events`, `recording_sessions`, `session_tenant_map`, `session_owner_user_map`, `session_reviewer_assignments`, `stream_assets`, `signal_quality_assessments`, `model_versions`, `prediction_runs`, `predicted_event_intervals`, `inference_resource_leases`, `audit_logs`, `spring_session`, `spring_session_attributes`, `oauth2_authorized_client`, `oidc_provider_sessions`.
- **Integrity strengths:** `uq_patient_user_links_one_active_per_patient` & `uq_patient_user_links_one_active_per_user` (1:1 explicit portal link, `V13`), `uq_prediction_runs_single_active_per_session` (`V5`), immutable finalized sessions & stream rejection trigger (`V7`), immutable run lineage trigger (`V8`/`V9`), worker & GPU lease fencing triggers (`V13`/`V14`), immutable consent events trigger (`V13`), least-privilege `somnisense_app` grants (`V2`/`V4`/`V10`/`V12`/`V13`).
- **Missing schema for Release 1:** **No** `reports`, `report_versions`, `report_reviews`, `clinician_notes`, `patient_medical_history`, `notifications`, `account_invitations`, or `password_reset_tokens` tables.
- **Note on `V1`–`V14` runtime validation:** **NOT VERIFIED** at runtime in Phase 0 (no database started or mutated).

---

## Section 9 — Patient and Sleep Study Domain

| Target Entity (Spec `05_DOMAIN_DATA_MODEL.md`) | Actual Entity / Table | Gap vs Spec |
|---|---|---|
| Organization / Workspace | `TenantEntity` (`tenants`) | Exists; well-scoped via RLS |
| User / Auth Identity | `UserEntity` (`users`) | OIDC `(issuer, subject)` only; no password credentials or invite status |
| Patient | `PatientEntity` (`patients`) | **Pseudonym only** (`^ADV_[A-Z]+_[0-9]{4,}$`), `cohort_origin`, `tenant_id`; **no name, DOB, contact, MRN, medical history, or update endpoint** |
| PatientMedicalHistory / ClinicalNote | **MISSING** | Not implemented |
| PatientAccountLink | `PatientUserLinkEntity` (`patient_user_links`) | Exists (explicit 1:1, never email/name-matched); blocks `SYNTHETIC_SIM` |
| SleepStudy | `RecordingSessionEntity` (`recording_sessions`) | Exists; supports multiple sessions per patient (`ON DELETE RESTRICT`) |
| RecordingAsset | `StreamAssetEntity` (`stream_assets`) | Exists (`UNIQUE (session_id, stream_kind)`); **re-upload/replacement blocked on finalized session**, no replacement version history |
| AnalysisRun | `PredictionRunEntity` (`prediction_runs`) | Exists; immutable lineage, model version, QC ref, checksums |
| AnalysisResult / Event | `PredictedEventIntervalEntity` (`predicted_event_intervals`) | Exists (`onset_rel_s`, `offset_rel_s`, `peak_prob`, `mean_prob`, `modality_mode`) |
| Report / ReportReview / Approval | **MISSING** | Not implemented |
| AuditEvent | `AuditLogEntity` (`audit_logs`) | Exists (append-only w/ immutability triggers) |
| Notification | **MISSING** | Not implemented |

---

## Section 10 — Upload and Private Storage

- **Upload endpoints:** `PUT /api/v1/sessions/{sessionId}/streams/{streamKind}` (both `multipart/form-data` and `application/octet-stream`).
- **Limits:** `max_audio_bytes = 2 GiB` (`2,147,483,648` B), `max_text_asset_bytes = 512 MiB` (`536,870,912` B), CSV max `500,000` rows, max duration `172,800 s` (48 h) (`application.yml`, `StreamValidator.java`).
- **Validation (`StreamValidator.java`):**
  - `RAW_AUDIO_WAV`: RIFF/WAVE PCM16 LE, 1–2 channels, 4,000–48,000 Hz, 64 KiB header scan window, strict chunk/frame alignment.
  - `SPO2_1HZ_CSV` / `HR_1HZ_CSV`: UTF-8 strict, `>= 2` columns, finite non-negative monotonic timestamps, numeric checks.
  - `ANNOTATIONS_JSON`: streaming Jackson parser.
- **Storage (`LocalFilesystemBlobStorageAdapter.java`):** Opaque server-generated logical keys (`sessions/{sessionId}/streams/{assetId}_{streamKind}`), outside web root, regex allowlist, blocks `..`, `:`, `.staging`, symlinks (parent & target), computes/verifies SHA-256 on stage/read/inspect/promote.
- **Defects & Gaps:**
  - **HIGH (`F-008`):** `AtomicFilesystemPromotionTest.concurrentReadersSeeOnlyWholeOldOrNewCanonicalPayload` failed on Windows NTFS (`StorageFailureException` at `LocalFilesystemBlobStorageAdapter.java:182`) — concurrent readers can block `ATOMIC_MOVE` + `REPLACE_EXISTING`.
  - **MEDIUM (`F-017`):** No authorized binary **download** endpoint exists for uploaded streams (`GET /streams/{kind}` returns metadata JSON only), and no **external signed PDF upload** exists for doctor-attached reports.
  - **LOW (`F-018`):** `StreamIngestService.java:91` commits blob to disk inside the DB write transaction before `saveAndFlush`; an abrupt JVM crash between filesystem move and DB commit can leave an unreferenced orphan blob (reconciliation logic exists in `ArtifactReconciliationDryRunQualificationTest` docs/design).
  - **LOW (`F-019`):** `StreamValidator.validatePhysCsv1Hz` does not enforce specific column *names* (e.g., `t_rel_s`, `spo2`).

---

## Section 11 — Active AI Model and Complete Model Contract

Direct code evidence establishes **P6B** as the sole active model wired into the repository (`inference_service/somnisense_inference/config.py:29`, `scripts/build_runtime_bundle.py:29`, `V6__register_qualified_p6b_model.sql:11`). No newer HR+SpO₂+audio model implementation exists in this workspace.

| Contract Field | Value / Evidence | Status |
|---|---|---|
| Active model ID | `P6B_Hardened6B_DualPath_PlattCal_v1` | CONFIRMED |
| Bundle version | `1.0.0` (`build_runtime_bundle.py:173`) | CONFIRMED |
| Expected bundle SHA-256 | `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` (`V6` migration) | CONFIRMED (expected); **NOT VERIFIED** (file missing) |
| Expected calibrator SHA-256 | `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` (`V6` migration) | CONFIRMED (expected); **NOT VERIFIED** (file missing) |
| Architecture | `CausalCNN1D+CausalAudioMelCNN1D+BoundedQualityGateFusion+DualPathBoundaryFusion+FittedCalibrator6B(platt)` | CONFIRMED |
| Inference entry point | `POST /internal/v1/infer` → `inference_engine.run_runtime_inference` | CONFIRMED |
| Required/optional modalities | `raw_audio_uri` (WAV) + `spo2_uri` (CSV) — **HR is NOT consumed** (`0` matches in `inference_service/somnisense_inference/*.py`; absent from `InferAssetsDto` & `QualityAuditRequest`) | CONFIRMED |
| Audio spec | `PCM16_LE_WAV`, mono (stereo downmixed via `(L+R)//2`), canonical `4000 Hz` (causal Hamming FIR + backward ZOH if `>4000 Hz`), `0.25 s` subframe, `40` mels (`40–1900 Hz`), `60.25 s` receptive field | CONFIRMED |
| SpO₂ spec | CSV `>= 2` columns, UTF-8, col 0 = finite non-negative strictly increasing `t_rel_s` (`<=172799`), col 1 = SpO₂ value; 1 Hz grid (`spo2_z`, `spo2_valid_mask`) | CONFIRMED |
| Sync contract | `CONTRACT_A_RETROSPECTIVE` supported; `CONTRACT_B_*` unvalidated (`sync_slope` `[0.1, 10.0]`, `sync_intercept_s` `[-172800, 172800]`) | CONFIRMED |
| Missing-data / QC policy | Causal QC profiles: `R0_Phase6A_Rail01`, `R6_Composite_Hardened6B`, `R7_Composite_Plus_FloorJump120s` (24 QC features); abstains rather than guesses | CONFIRMED |
| Calibration / folds | Strict 4-fold nested pipelines (`strict_outer_fold_oof_routing_only` for enrolled APSAA; `paired_4fold_calibrated_prob_mean` for unseen/synthetic); Platt JSON zero-pickle | CONFIRMED |
| Output schema | `InferResponse` (`predicted_events[]` w/ `onset_rel_s`, `offset_rel_s`, `duration_s`, `peak_prob`, `mean_prob`, `modality_mode`; `abstain_pct`, gate stats, `output_npz_uri`/`sha256`, `event_rate_per_valid_hour`, `hysteresis_used`, `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`) | CONFIRMED |
| Runtime dependencies | Python `>=3.12,<3.13`, PyTorch `2.11.0` (`pytorch-cu128`), NumPy, SciPy, scikit-learn, soundfile, FastAPI, Pydantic v2, editable `somnisense-advanced` | CONFIRMED |
| Memory/audio limits | `max_processed_audio_samples=144,000,000`, `max_audio_memory_budget_mb=6144`, `max_wav_bytes=2 GiB`, `max_csv_bytes=512 MiB` | CONFIRMED |
| Genuine inference executable today? | **NO** — weights/bundle absent & Python 3.12 `.venv` absent | CONFIRMED |
| Determinism / GPU lease | Single-concurrency GPU semaphore + `X-GPU-Lease-Token` / `X-GPU-Fencing-Generation` headers | CONFIRMED |

---

## Section 12 — ML Asset Inventory and Consolidation Readiness

### Verified Assets Present Inside `SomniSense_Minor`
| Asset Category | Relative Path | Files | Size | Status |
|---|---|---:|---:|---|
| Model/DSP source & preprocessing | `src/somnisense_advanced/` | `25` | `264.6 KB` | VERIFIED PRESENT |
| Inference service & bundle verifier | `inference_service/` | `19` | `~360 KB` | VERIFIED PRESENT |
| Lockfiles & runtime specs | `pyproject.toml`, `uv.lock`, `inference_service/pyproject.toml`, `inference_service/uv.lock` | `4` | `~140 KB` | VERIFIED PRESENT |
| Research / evaluation docs | `docs/research/` (55), `docs/datasets/` (41), `docs/milestones/` (50) | `146` | `~1.29 MB` | VERIFIED PRESENT (Markdown only) |
| **Trained weights / checkpoints / calibrators** | **`data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/`** | **`0`** | **`0 B`** | **MISSING** |
| **Training datasets / raw recordings** | **`data/`** | **`0`** | **`0 B`** | **MISSING** (not required for inference) |

### Missing Runtime Bundle Assets Required for Real Inference (`build_runtime_bundle.py`)
**28 files** must be sourced under a **separate Project Lead asset-transfer authorization** (source location unknown/not inspected; script defaults point to `I:\SOMNISENSE_ADVANCED_DATA\...`, which was NOT accessed):
- `bundle_manifest.json`
- `artifacts/p4b02/frozen_model_manifest.json`, `artifacts/p4b02/model_weights.pt`
- `artifacts/hyst_platt_maxf1.json`
- For each fold `k ∈ {0, 1, 2, 3}` (6 × 4 = 24 files): `audio_mel_cnn.pt`, `audio_norm_and_cal.json`, `bounded_gate_weights.pt`, `dual_path_boundary_weights.pt`, `fusion_checkpoint_meta.json`, `calibrator_platt.json`

*(Note: `bundle.py` strictly forbids `.pkl`/`.pickle`/`.joblib` and enforces `weights_only=True`.)*

---

## Section 13 — Analysis-Job Lifecycle

- **Persistent job record:** `PredictionRunEntity` (`prediction_runs`) with statuses `QUEUED → LOADING_CHECKPOINTS → EXTRACTING_FEATURES → INFERRING → CALIBRATING → POSTPROCESSING → COMPLETED | ABSTAINED_FULL | FAILED` (`DomainEnums.JobStatus`).
- **Concurrency & idempotency:** Unique partial index `uq_prediction_runs_single_active_per_session` (`V5`) prevents duplicate active runs per session.
- **Resilience & fencing:** `DurableInferenceQueueService` + `GpuResourceLeaseService` enforce DB-backed lease tokens and monotonically increasing fencing generations (`V13`/`V14`).
- **Retry policy (`PredictionRunEntity.java:129`, `InferenceRetryPolicy.java`):** `maxAttempts = 1` default on entity (automatic retries disabled by default); pure policy class supports up to `3` attempts with full jitter backoff and conservative `AMBIGUOUS` classification (read timeouts never auto-retry blindly).
- **Provenance:** Stores `model_version_id`, `calibrator_sha256`, `qc_id` (`V8`/`V9` immutable lineage trigger), `output_npz_sha256`, `sync_contract_used`, `operating_regime`, `calibration_status`.
- **Gap vs spec:** Study-level clinical workflow status (`awaiting_doctor_review`, `approved`, `released`, `returned_for_correction`) is **not separated or implemented**; analysis completion stops at `COMPLETED`/`ABSTAINED_FULL`.

---

## Section 14 — Reporting, Doctor Approval and Patient Delivery

- **Report entities / tables:** **NONE** (`0` across all branches).
- **PDF generation:** **NONE**.
- **Clinician review notes / return-for-correction:** **NONE**.
- **Doctor approval / release gate:** **NONE**. **CRITICAL (`F-002`):** `PatientPortalSummaryService.java` lines 302–316 serves `COMPLETED`/`ABSTAINED_FULL` AI run summaries straight to linked patients once `PORTAL_SUMMARY_READ` consent is granted.
- **In-app notifications / email / SMS:** **NONE**.
- **Doctor-uploaded signed PDF attachment:** **NONE**.
- **Positive note:** Patient portal **does** strictly isolate data by explicit 1:1 `patient_user_links` (never name/email matching) + mandatory `PORTAL_SUMMARY_READ` consent + non-clinical disclaimers + audit logging (`PATIENT_SUMMARY_READ`).

---

## Section 15 — Docker and Deployment

- **`docker-compose.yml`:** Defines `postgres` (`postgres:19.0-alpine3.23`, port `127.0.0.1:5434`), plus opt-in `oidc-test` profile (`keycloak:26.8.2` on `8180` + `postgres:18-alpine`). `docker compose config --quiet` **passed (`exit 0`)**.
- **Missing Dockerfiles (`F-009`):** **Zero** Dockerfiles exist for `backend`, `frontend`, or `inference_service` — full-stack Compose startup is not containerized.
- **Configuration structure:** `.env.example` documents safe placeholders (`SOMNISENSE_DB_*`, `SOMNISENSE_STORAGE_ROOT`, `SOMNISENSE_RUNTIME_BUNDLES_ROOT`, `SOMNISENSE_ACTIVE_BUNDLE_ID`, fail-closed `SOMNISENSE_INFERENCE_ENABLED=false`, `SOMNISENSE_SIMULATOR_ENABLED=false`). Note `.env` is intentionally absent in `SomniSense_Minor`.
- **Health/readiness probes:** Spring Boot exposes `/actuator/health` (`liveness`, `readiness` w/ `db`, `show-details: never`) and `/actuator/metrics` (`ROLE_system_admin` only); FastAPI exposes `/internal/v1/health`, `/liveness`, `/readiness` (token-protected).
- **DB startup guard (`DatabaseStartupSafetyValidator.java`):** Protects `:5434` canonical local DB and forbids Flyway on `:5435` Stage 5 DB.
- **Local Python version mismatch (`F-020`):** Host global Python is `3.15.2`, while `pyproject.toml` and `inference_service/pyproject.toml` pin `requires-python = ">=3.12,<3.13"`.

---

## Section 16 — Build and Test Results

| Check | Exact Command / Scope | Working Dir | Exit Code | Result |
|---|---|---|---:|---|
| Backend pure unit tests (15 suites, offline `-o`) | `.\mvnw.cmd -o test -Dtest="ArtifactReconciliationDryRunQualificationTest,AtomicFilesystemPromotionTest,DatabaseStartupSafetyTest,FilesystemBlobStorageContractTest,InferenceRetryPolicyTest,M1C5UnitHardeningTest,M4ProvisioningValidationUnitTest,M5PatientBackendUnitTest,M5Stage3BDurableQueueUnitTest,M5Stage3CGpuLeaseUnitTest,OperationalMetricsTest,P0New9CoalescingUnitTest,P2QdReadinessAndRecoveryUnitTest,RequestCorrelationTest,SecurityConfigFailClosedTest"` | `backend\` | **`1`** | **94 main + 39 test Java files compiled cleanly** (`release 25`). **`100` tests run: `99` passed, `0` failures, `1` error** (`AtomicFilesystemPromotionTest.concurrentReadersSeeOnlyWholeOldOrNewCanonicalPayload` → `StorageFailureException` at `LocalFilesystemBlobStorageAdapter.java:182`). |
| Docker Compose static validation | `docker compose config --quiet` *(dummy in-memory env vars only; no pull/start)* | repo root | **`0`** | **PASS** |
| Python AST syntax check (35 files, in-memory) | `python -c "import ast..."` over `inference_service/somnisense_inference` & `src/somnisense_advanced` *(zero `.pyc` written)* | repo root | **`0`** | **PASS** (`35/35` files parsed cleanly) |
| Backend integration/DB tests (23 suites) | Not executed | — | — | **NOT RUN** — require Docker/Testcontainers PostgreSQL containers (prohibited in Phase 0) |
| Frontend tests / typecheck / lint / build | Not executed | — | — | **NOT RUN** — `frontend/node_modules` absent (package install prohibited in Phase 0) |
| AI service pytest & model load check | Not executed | — | — | **NOT RUN** — `.venv` / `inference_service/.venv` / global `pytest` absent, Python 3.12 absent, and 28 model bundle files missing |
| Simulator tests | Not executed | — | — | **NOT RUN** — out of scope for Release 1 |

### Per-Suite Backend Unit Test Breakdown (`100` total)
`DatabaseStartupSafetyTest` (16/16), `FilesystemBlobStorageContractTest` (5/5), `M1C5UnitHardeningTest` (5/5), `M4ProvisioningValidationUnitTest` (1/1), `M5PatientBackendUnitTest` (3/3), `M5Stage3BDurableQueueUnitTest` (3/3), `M5Stage3CGpuLeaseUnitTest` (4/4), `OperationalMetricsTest` (1/1), `P0New9CoalescingUnitTest` (7/7), `P2QdReadinessAndRecoveryUnitTest` (3/3), `RequestCorrelationTest` (1/1), `SecurityConfigFailClosedTest` (6/6), `InferenceRetryPolicyTest` (34/34), `ArtifactReconciliationDryRunQualificationTest` (8/8), **`AtomicFilesystemPromotionTest` (2/3, 1 error)**.

---

## Section 17 — Severity-Ranked Findings

| ID | Severity | Status | Summary & Evidence | Impact | Recommended Resolution | Deps | Auth Req? |
|---|---|---|---|---|---|---|---|
| **F-001** | **Critical** | Confirmed | Missing clinical Report, Doctor Review, Clinician Notes, Approval, Return-for-Correction, PDF & Notification subsystems across all branches (`0` matching files on `HEAD`, `origin/integration/phase1-core-remediation`, `ux1`, `r7`). | Core Release 1 workflow cannot function end-to-end. | Design & add Flyway migrations, domain entities, services, endpoints, and UI for versioned reports, reviews, clinician notes, release, PDF, and in-app notifications. | F-005, F-006 | **Yes** (schema + API) |
| **F-002** | **Critical** | Confirmed | Unapproved AI results exposed directly to patients (`PatientPortalSummaryService.java:302-316` releases `COMPLETED`/`ABSTAINED_FULL` runs w/o doctor approval). | Violates clinical guardrail & Release 1 requirement that only approved/released reports are patient-visible. | Gate patient portal visibility behind explicit doctor-approved & released report versions; keep unapproved runs invisible to `patient`. | F-001 | **Yes** |
| **F-003** | **Critical** | Confirmed | Missing all 28 runtime bundle files for `P6B_Hardened6B_DualPath_PlattCal_v1` in `SomniSense_Minor` (`MODEL_OR_DATA_FILES_IN_WORKSPACE=0`). | Genuine AI inference cannot execute or be verified. | Confirm active model (P6B vs newer HR+SpO₂+audio), authorize source location, copy bundle (never move), and verify SHA-256 manifest. | PL decision | **Yes** (asset transfer) |
| **F-004** | **High** | Confirmed | No local password auth, invitation/activation token, or password-recovery flow; `local-dev` defaults to unauthenticated `POST /dev-auth/token` minting arbitrary roles (`LocalDevAuthController.java:49-60`, `authAdapter.ts:29-46`). `local-dev` sign-out is a no-op. | Blocks standalone clinic deployments without Keycloak; risky dev default if misread as real login. | Decide Keycloak OIDC BFF vs adding local Spring Security password/Argon2id/bcrypt + invite/reset flows; remove or harden dev auth UX for Release 1 demo. | PL decision | **Yes** |
| **F-005** | **High** | Confirmed | Role model mismatch: `researcher_analyst` / `clinician_reviewer` / `ml_operator` / `system_admin` / `patient` (`DomainEnums.java:53-59`). Doctors (`clinician_reviewer`) cannot create/edit patients (`PatientController.java:47`). | Does not satisfy Admin/Doctor/Staff/Patient Release 1 permission matrix. | Map or evolve roles explicitly with backward-safe migration plan and backend matrix tests. | PL decision | **Yes** |
| **F-006** | **High** | Confirmed | Patient domain limited to `patient_pseudonym` (`^ADV_[A-Z]+_[0-9]{4,}$`) + `cohort_origin` (`PatientEntity.java`, `V1:5`). No demographics, MRN, medical history, search/pagination, or `PUT`/`PATCH` edit endpoints. | Cannot manage hospital patients, edit permitted details, or maintain clinical history. | Extend patient schema/DTOs/API/UI (with minimal necessary fields, change history & audit) via approved migration. | F-005 | **Yes** (schema) |
| **F-007** | **High** | Confirmed | Synthetic patients (`SYNTHETIC_SIM` / `ADV_SIM_*`) blocked from patient portal (`PatientRegistryService.java:122-126`, `PatientConsentService.java:104`, `V13: trg_patient_user_links_non_synthetic`). | Blocks Release 1 demo Acceptance Criterion H using synthetic data in patient portal. | Define lawful clearly-flagged demo patient policy (or separate synthetic demo flag) without weakening real-vs-synthetic separation. | PL decision | **Yes** (policy/DB) |
| **F-008** | **High** | Confirmed | `AtomicFilesystemPromotionTest.concurrentReadersSeeOnlyWholeOldOrNewCanonicalPayload` failed (`StorageFailureException` at `LocalFilesystemBlobStorageAdapter.java:182`). | Concurrent readers on Windows NTFS can fail atomic artifact promotion during inference completion. | Diagnose Windows NTFS sharing semantics for `ATOMIC_MOVE` + `REPLACE_EXISTING` and add bounded retry or immutable versioned paths. | None | **Yes** (code fix) |
| **F-009** | **High** | Confirmed | No Dockerfiles for `backend`, `frontend`, or `inference_service`; no `node_modules` or Python 3.12 `.venv` installed yet; global Python is `3.15.2` (repo pins `>=3.12,<3.13`). | Cannot build/test frontend or AI service locally or run reproducible full-stack Compose. | Authorize dependency installation (`npm ci`, Python 3.12 + `uv sync`) and decide Dockerfiles/Compose packaging scope. | F-020 | **Yes** (install/Docker) |
| **F-010** | **Medium** | Confirmed | Branch baseline drift: `HEAD` (`20f4fdb`) is 44 commits behind `origin/integration/phase1-core-remediation` (`72b8f53`), with 27 divergent untracked files (Phase 0A). | Risk of re-implementing or conflicting with fixes already merged on `integration/phase1-core-remediation` / `ux1`. | Reconcile `20f4fdb` + dirty tree against `72b8f53`, `ux1`, and `r7` before writing Phase 1 code. | PL decision | **Yes** (Git) |
| **F-011** | **Medium** | Confirmed | No rate limiting on auth/API endpoints and no explicit CORS / CSP / HSTS configuration (`SecurityConfig.java`). | Brute-force & cross-origin hardening gap in non-proxy deployments. | Add auth/upload rate limiting, explicit security headers, and confirm same-origin reverse-proxy vs CORS policy. | F-004 | **Yes** |
| **F-012** | **Medium** | Confirmed | `PatientPortalSummaryService.buildTenantBoundProjectionContext()` (`:285-297`) elevates RLS context to `ROLE_system_admin` (tenant-scoped) for read-only summary queries. | Widens blast radius if a bug is later introduced inside the projection transaction. | Replace with dedicated narrow DB `SECURITY DEFINER` view/function or explicit patient-scoped read policy. | F-001, F-002 | **Yes** (migration) |
| **F-013** | **Medium** | Confirmed | Frontend `normalizeRolesFromAccount()` (`authAdapter.ts:113-129`) merges roles across all active tenant memberships rather than `activeTenantId`. | UI may display controls/menus for a role held in a different tenant (backend still blocks unauthorized calls). | Scope client role projection to `activeTenantId`. | None | **Yes** |
| **F-014** | **Medium** | Confirmed | `patients.patient_pseudonym` is globally `UNIQUE` (`V1:5`), not `(tenant_id, patient_pseudonym)`, and `SessionService.java:127` returns `409`. | Minor cross-tenant existence leak & prevents identical MRNs across separate clinics. | Scope uniqueness to `(tenant_id, patient_pseudonym)` in future migration if multi-clinic SaaS is enabled. | F-006 | **Yes** (migration) |
| **F-015** | **Medium** | Confirmed | `system_admin` can read sessions (`SessionAccessGuard.java:36`), create patients, and record consent (`PatientController.java:47,70,80`); `patient` can call `GET /api/v1/models` (`RegistryAndAuditController.java:47`). | Slightly broader than strict least-privilege spec matrix. | Restrict `/api/v1/models` to staff/admin/doctor; review `system_admin` clinical read/write scope. | F-005 | **Yes** |
| **F-016** | **Medium** | Confirmed | `revokePlatformRole` and `revokeTenantMembership` (`IdentityLifecycleService.java:989,1054`) do not explicitly revoke active sessions (non-local requests still reload DB roles). | Delayed hygiene if stateless/cached token paths ever change. | Invoke `sessionRevocationService` on role/membership revocation per session policy. | F-004 | **Yes** |
| **F-017** | **Medium** | Confirmed | No authorized binary stream download endpoint (`GET /streams/{kind}` returns metadata JSON only) and no doctor-uploaded external signed PDF attachment flow. | Staff/doctors cannot download stored originals or attach external signed reports. | Add authorized streaming download & private PDF document upload/release endpoints. | F-001 | **Yes** |
| **F-018** | **Low** | Confirmed | `StreamIngestService.java:91` moves blob before DB commit inside transaction. | Crash between move and commit can leave orphan blob on disk. | Retain/document M6-A orphan reconciliation task. | F-008 | **Yes** |
| **F-019** | **Low** | Confirmed | `StreamValidator.validatePhysCsv1Hz` & `quality_audit.py:178-210` check `>= 2` columns without enforcing header column names. | Ambiguous multi-column CSV uploads could silently pick wrong measurement column (col 1). | Document exact canonical CSV header schema (`t_rel_s,spo2`) and validate column names strictly. | F-003 | **Yes** |
| **F-020** | **Low** | Confirmed | Host global Python `3.15.2` vs pinned `>=3.12,<3.13`; `simulator` routes/code still present (out of scope). | Environment setup blocker for AI service; simulator UI route adds surface clutter. | Install Python 3.12 via `uv` for Phase 1+; hide/disable `/simulator` nav link only if approved (keep source untouched). | None | **Yes** |
| **F-021** | **Informational** | Confirmed | Heart rate (`HR_1HZ_CSV`) is accepted by `StreamValidator` and stored in `stream_assets`, but **never sent to or consumed by** `inference_service` (`InferAssetsDto` only accepts `raw_audio_uri` + `spo2_uri`). | UI must not imply HR is consumed by the current P6B model unless a newer model replaces it. | Disclose accurately in upload UI & report contract; revisit only if a newer HR+SpO₂+audio model is authorized. | F-003 | **Yes** (decision) |
| **F-022** | **Informational** | Confirmed | Active `local` profile sets `cookie.secure: false` (`application-local.yml:21`) — acceptable on loopback HTTP only; `prod` enforces `secure: true` + `__Host-` prefix. | Must stay confined to `local` profile. | Keep enforced by `SecurityConfig` tests. | None | No |
| **F-023** | **Informational** | Confirmed | Test warning: Mockito self-attaching dynamic agent under JDK 25 (`mvnw.cmd` output) and deprecation warnings in `InferenceRetryPolicy.java` / `ActuatorHealthConfigurationTest.java`. | Future JDK may disallow dynamic agent attachment. | Configure Mockito Java agent in `pom.xml` during stabilization. | None | No |

---

## Section 18 — Prioritized Remediation Roadmap (Simulator Excluded)

*(Proposal only — DO NOT execute until Project Lead authorizes each phase.)*

1. **Pre-Phase 1 Gate — Baseline & Asset Decisions:** Reconcile `20f4fdb` + dirty tree vs `origin/integration/phase1-core-remediation` (`72b8f53`); confirm active model (P6B vs newer HR+SpO₂+audio); authorize copy-only transfer of the 28-file model bundle; decide auth strategy (Keycloak OIDC BFF vs local password auth); confirm role mapping & demo synthetic-patient portal policy.
2. **Phase 1 — Foundation, Auth, Roles & Domain Schema:** Fix Windows `AtomicFilesystemPromotionTest` (`F-008`), reconcile role permissions (`F-005`, `F-015`, `F-016`), add approved migrations for demographics/medical history (`F-006`, `F-014`), configure auth/rate limiting/headers (`F-004`, `F-011`), fix multi-tenant UI role scoping (`F-013`), and replace RLS admin elevation in `PatientPortalSummaryService` (`F-012`).
3. **Phase 2 — Recorded Study Assets & Download Safety:** Complete upload contract validation (`F-019`), add authorized binary download (`F-017`) and optional doctor-uploaded signed PDF storage, clarify HR storage-only status (`F-021`).
4. **Phase 3 — Real AI Service Integration & Verification:** Install Python 3.12 + `uv sync` (`F-020`), verify all 28 P6B bundle checksums (`F-003`), execute real inference & parity tests, and confirm persistent async job lifecycle.
5. **Phase 4 — Clinical Review, Reporting & Notifications:** Implement versioned reports, clinician notes, explicit doctor approval / return-for-correction, PDF generation, release state, and in-app notifications (`F-001`), and enforce the approval gate before patient visibility (`F-002`).
6. **Phase 5 — Patient Portal & Role Dashboards:** Build separate Doctor, Staff/Admin, and Patient landing dashboards; gate patient portal strictly to approved/released reports for explicitly linked accounts (and lawful demo patient policy `F-007`).
7. **Phase 6 — Stabilization, Packaging & E2E Acceptance:** Add Dockerfiles if approved (`F-009`), install frontend deps & run full unit/integration/E2E/security matrix, verify full Release 1 demo path (staff login → patient/study → upload → real inference → doctor review/approve/release → patient view/download).

*(Simulator development, repair, and integration are explicitly excluded from this roadmap.)*

---

## Section 19 — Unknowns, Blockers and Project Lead Decisions

1. **Active AI model confirmation (`F-003`, `F-021`):** Is `P6B_Hardened6B_DualPath_PlattCal_v1` (SpO₂ 1 Hz + Audio 4 kHz, no HR) the official Release 1 model, or does a newer HR+SpO₂+audio model exist elsewhere?
2. **Model bundle source authorization (`F-003`):** Where are the 28 runtime bundle files located, and do you authorize a verified copy-only transfer into `SomniSense_Minor\data\runtime_bundles\`?
3. **Git baseline reconciliation (`F-010`):** Should Phase 1 branch from `origin/integration/phase1-core-remediation` (`72b8f53`), `ux1/product-experience-redesign` (`0e41300`), or the current `p2/p2-final-closure-readiness` (`20f4fdb`) + dirty tree? (Also confirm what to do with the 27 divergent untracked files.)
4. **Authentication strategy (`F-004`):** Retain Keycloak OIDC BFF as the sole production identity provider (requiring Keycloak to run locally for demos), or add backend local password auth + invite/reset tokens?
5. **Role mapping & permissions (`F-005`, `F-015`):** Confirm exact mapping from `researcher_analyst` / `clinician_reviewer` / `ml_operator` / `system_admin` / `patient` to Release 1 Admin / Doctor / Staff / Patient, and whether doctors should create/edit patients.
6. **Demo/synthetic patient portal rule (`F-007`):** How should Acceptance Criterion H demonstrate patient portal access if `SYNTHETIC_SIM` (`ADV_SIM_*`) patients are currently blocked by both code and DB trigger `V13`?
7. **Patient demographics scope (`F-006`):** Which exact demographic/medical-history fields should be added (data minimization)?
8. **Environment & Docker packaging (`F-009`, `F-020`):** Authorize installing `frontend/node_modules`, Python 3.12 + `inference_service/.venv`, and adding Dockerfiles for backend/frontend/AI service?
9. **Simulator UI visibility:** Confirm existing `/simulator` code stays untouched on disk and decide whether the `/simulator` navigation link should be hidden in Release 1 UI.
10. **Unverified runtime areas:** Integration/DB tests (23 Testcontainers suites), frontend build/tests, Python AI tests, and live database schema validation remain **NOT VERIFIED** until approved dependencies/containers/weights are available.

---

## Section 20 — Overall Readiness Recommendation

**Recommendation: DO NOT start feature implementation yet.** Convene a brief Project Lead review of Decisions 1–9 above (especially branch reconciliation `F-010`, active model + 28-file bundle `F-003`, auth model `F-004`, and role/reporting design `F-001`/`F-002`/`F-005`).

Once approved, execute **Phase 1** in small, test-verified increments: fix `F-008` first so Windows storage unit tests are 100% green, install isolated dev runtimes (Python 3.12 + `node_modules`), consolidate the verified model bundle, then build the missing clinical reporting / doctor-approval / patient-release backbone (`F-001`, `F-002`) before polishing role-specific dashboards.

**Phase 0 audit complete. Hard stop enforced pending explicit Project Lead authorization.**

---

# Phase 0B Independent Review and Phase 0C Reconciliation Addendum

**Addendum Date:** 23 December 2026  
**Phase:** Phase 0C — Audit Reconciliation (Documentation-Only Update)  
**Primary Agent:** Antigravity  
**Independent Reviewer:** Codex (Phase 0B)  
**System Architect:** ChatGPT  
**Project Authority:** Project Lead (Phase 0C authorized; Phase 1 **NOT** authorized)  
**Approved Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Preserved Git Baseline:** Branch `p2/p2-final-closure-readiness`, Commit `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (unchanged)  
**Authoritative Specification Pack:** `_project_spec\SOMNISENSE_ADVANCED_PHASE0_HANDOFF_AND_SPECIFICATION.zip` (SHA-256: `8CFFFFE6A956DDB61931D2E83AFEF7248BE67C58090CF1FB2722C685C26A131F`, 18/18 documents; remains authoritative)  
**Original Phase 0 Report SHA-256 (pre-0C):** `FDA40A74A94176258404253B028399F46B8940A06F1B1A3536934289ECE5B215`  
**Simulator Scope Decision:** **OUT OF SCOPE** for Release 1 (preserved untouched; excluded from remediation roadmap).

> **Phase 0C Documentation-Only Attestation:** Only `AUDIT_REPORT.md` was modified. No application source code, frontend, backend, database, migration, model file, dependency, lockfile, Docker config, other documentation, or Git branch/history was modified. No dependencies were installed, no model assets were transferred, no builds or tests were executed, and no Git commits/pushes/merges were performed. Original Phase 0 audit evidence in Sections 1–20 above is preserved verbatim. Project Lead clarifications below are recorded as dated decisions/addenda, not silently substituted into the original specification.

---

## C.1 Revision History

| Revision | Date | Phase | Author / Reviewer | Summary |
|---|---|---|---|---|
| `r1.0` | 23 Dec 2026 | Phase 0 | Antigravity | Initial read-only full-application audit against authoritative specification pack (`F-001`–`F-023`). Pre-0C SHA-256: `FDA40A74A94176258404253B028399F46B8940A06F1B1A3536934289ECE5B215`. |
| `r1.1` | 23 Dec 2026 | Phase 0B | Codex (Independent Review) | Independent review of `AUDIT_REPORT.md`: recalibrated severities (`F-002`, `F-007`, `F-008`, `F-009`, `F-010`, `F-012`, `F-014`, `F-016`, `F-019`), split conflated findings (`F-011`, `F-015`, `F-017`), removed duplicate `F-016` text from Section 7, and added 4 new findings (`F-024`–`F-027`). *(Note: Codex memo was provided through Project Lead Phase 0C instructions; no separate memo file exists in the workspace.)* |
| `r2.0` | 23 Dec 2026 | Phase 0C | Antigravity (authorized by Project Lead) | Reconciled findings in this Addendum, re-verified code/Git evidence directly in workspace (no builds/tests executed), and recorded the dated Project Lead Release 1 decision for clinician-friendly file uploads (Section C.9). |

---

## C.2 Reconciled Executive Readiness Assessment

**Overall Readiness Verdict: NOT READY for Release 1 clinical recorded-study workflow or feature-freeze. Ready to proceed to Phase 1 planning and Project Lead approval gate.**

The original Phase 0 assessment identified **3 Critical and 6 High** blockers. Following Phase 0B independent review and Phase 0C code/Git re-verification, the reconciled count across **27 unique finding IDs (`F-001`–`F-027`; 30 register entries after 3 splits)** is:

| Classification | Count | Finding IDs |
|---|---:|---|
| **Critical** | **2** | `F-001`, `F-003` |
| **High** | **4** | `F-002`, `F-004`, `F-005`, `F-006` |
| **Medium** | **11** | `F-008`, `F-009`, `F-011a`, `F-013`, `F-014`, `F-015a`, `F-017a`, `F-024`, `F-025`, `F-026`, `F-027` |
| **Low** *(incl. PL decision, deployment-dependent, defense-in-depth, optional workflow)* | **8** | `F-007`, `F-011b`, `F-012`, `F-015b`, `F-016`, `F-017b`, `F-018`, `F-020` |
| **Planning Risk** | **1** | `F-010` |
| **Not Verified as a Defect** | **1** | `F-019` |
| **Informational** | **3** | `F-021`, `F-022`, `F-023` |
| **Total Register Rows** | **30** | **27 unique IDs** (`F-011`, `F-015`, `F-017` each split into `a`/`b`) |

Key executive corrections from Phase 0:
1. **`F-002` recalibrated from Critical to High:** Missing doctor approval/release gate remains a Release 1 blocker, but **no cross-patient breach was demonstrated** (explicit 1:1 `patient_user_links`, tenant RLS, and consent gating remain intact). Cross-referenced with new finding `F-024` regarding non-completed analysis-run status/metadata exposure.
2. **`F-007` recalibrated from High to Low / Project Lead decision:** Blocking `SYNTHETIC_SIM` / `ADV_SIM_*` from the patient portal is an intentional existing safety restriction, not an accidental defect; resolving demo Acceptance Criterion H is a Project Lead policy decision.
3. **`F-008` recalibrated from High to Medium:** Unit test error in `AtomicFilesystemPromotionTest` is confirmed from Phase 0 test output, **but root cause is not established** because `LocalFilesystemBlobStorageAdapter.java:182` discards the caught `IOException` without logging or chaining it.
4. **`F-009` recalibrated from High to Medium:** Missing app Dockerfiles and uninstalled local `node_modules`/Python 3.12 `.venv` are packaging and local environment readiness gaps, not application logic defects.
5. **`F-010` reclassified from Medium to Planning Risk:** Direct Git ancestry verification confirms `HEAD` (`20f4fdb`) is strictly **behind-only** (`0` commits ahead) relative to `origin/integration/phase1-core-remediation`, `origin/main`, `origin/ux1/product-experience-redesign`, and `runtime/r7-repeatable-demo` (see Section C.5).
6. **New Release 1 design/completeness gaps added (`F-024`–`F-027`):** Patient-portal run-status leakage (`F-024`), missing asset replacement/version history design (`F-025`), missing tenant-scoped patient search/pagination (`F-026`), and incomplete study metadata/clinical workflow lifecycle (`F-027`).
7. **New Project Lead Release 1 Product Requirement (Section C.9):** Clinician-friendly multi-file upload with automatic channel/timestamp/column detection, model-aware validation, non-destructive processing, readiness checks, and minimal manual input. **Status: PROPOSED / NOT YET IMPLEMENTED.**

---

## C.3 Reconciled Severity Register (`F-001`–`F-027`)

*(Authoritative register superseding Section 17 and the duplicate `F-016` bullet in Section 7.)*

| ID | Reconciled Severity / Class | Prior (Phase 0) | Disposition / Status | Evidence Reference (Verified in Phase 0 / 0C) | Dependencies | Change in Phase 0C |
|---|---|---|---|---|---|---|
| **F-001** | **Critical** | Critical | Confirmed — missing clinical reporting, doctor review, clinician notes, approval/return, release & notification workflow | `0` matching entities/endpoints across inspected branches (Phase 0); spec `08_REPORTING_AND_PATIENT_DELIVERY.md` | F-005, F-006, F-027 | Retained; wording aligned |
| **F-002** | **High** | Critical | Confirmed — missing doctor approval/release gate before patient visibility; **no demonstrated cross-patient breach** | `PatientPortalSummaryService.java:302-316`, `PredictionRunRepository.java:40-80` | F-001, F-024 | Recalibrated Critical→High; explicit no-breach note; cross-ref F-024 |
| **F-003** | **Critical** | Critical | Confirmed — missing 28-file runtime model bundle for `P6B_Hardened6B_DualPath_PlattCal_v1` | `data/runtime_bundles/` empty (`0` weight/calibrator files; Phase 0); `V6` migration expected hashes unverified | PL decision (source + transfer auth) | Retained |
| **F-004** | **High** | High | Confirmed — account-lifecycle requirements remain unresolved (no local password/invite/reset backend; `local-dev` token minting & no-op logout) | `LocalDevAuthController.java:49-60`, `SecurityConfig.java:97-109,355-362`, `authAdapter.ts:29-46,108` | PL decision (OIDC vs local auth) | Retained; wording aligned |
| **F-005** | **High** | High | Confirmed — role and permission mismatch vs Release 1 Admin/Doctor/Staff/Patient matrix | `DomainEnums.java:63-69`, `PatientController.java:47` (`clinician_reviewer` cannot create/edit patients) | PL decision | Retained |
| **F-006** | **High** | High | Confirmed — patient domain requirements missing (pseudonym only; no demographics, MRN, medical history, edit endpoint) | `PatientEntity.java`, `V1__initial_core_schema.sql:5`, `PatientController.java:1-94`, `ApiDtos.java:415-425` | F-005 | Retained; search/pagination tracked in `F-026` |
| **F-007** | **Low / PL Decision** | High | Confirmed intentional policy guard — synthetic patients (`SYNTHETIC_SIM` / `ADV_SIM_*`) blocked from patient portal | `PatientRegistryService.java:128-132`, `PatientPortalSummaryService.java:99-105`, `PredictionRunRepository.java:53-54`, `V13` trigger | PL decision (demo policy for AC-H) | Recalibrated High→Low / PL Decision |
| **F-008** | **Medium** | High | Confirmed test error; **root cause NOT established** (`IOException` caught and discarded without cause/log) | Phase 0 offline `mvnw.cmd` output (99/100 pass, 1 error); `LocalFilesystemBlobStorageAdapter.java:181-183` | None | Recalibrated High→Medium; removed unproven NTFS root-cause claim |
| **F-009** | **Medium** | High | Confirmed — packaging and local environment readiness gap (no Dockerfiles for backend/frontend/AI service; `node_modules` & Python 3.12 `.venv` absent) | Workspace inventory (Phase 0); host Python `3.15.2` vs `>=3.12,<3.13` (`F-020`) | F-020 | Recalibrated High→Medium |
| **F-010** | **Planning Risk** | Medium | Confirmed — **behind-only** Git relationship (NOT diverged commits); `20f4fdb` is ancestor of newer branches | `git rev-list --left-right --count` & `git merge-base --is-ancestor` (Section C.5) | PL decision (branch base) | Reclassified Medium→Planning Risk; exact behind-only counts corrected |
| **F-011a** | **Medium** | Medium (combined) | Confirmed — no rate limiting / brute-force protection in backend (auth or upload endpoints) | Backend search for `RateLimit` / `Bucket4j` returned `0` matches; `SecurityConfig.java` | F-004 | Split from `F-011` |
| **F-011b** | **Low / Deployment-dependent** | Medium (combined) | Confirmed — no explicit `CorsConfiguration` bean or custom CSP/HSTS DSL in `SecurityConfig.java`; same-origin proxy avoids CORS in local dev | Backend search for `CorsConfiguration` / `cors(` / `contentSecurityPolicy` / `httpStrictTransportSecurity` returned `0` matches | Deployment architecture decision | Split from `F-011`; deployment-dependent framing |
| **F-012** | **Low / Defense-in-depth** | Medium | Confirmed implementation pattern; **no concrete bypass evidence** | `PatientPortalSummaryService.java:285-297` (read-only tx, tenant/patient-bound projection context) | F-001, F-002 | Recalibrated Medium→Low / Defense-in-depth |
| **F-013** | **Medium** | Medium | Confirmed (Phase 0 evidence preserved) — frontend merges roles across all active tenant memberships instead of `activeTenantId` | `authAdapter.ts:113-129` (Phase 0) | None | Retained unchanged |
| **F-014** | **Medium** | Medium | Confirmed global `patient_pseudonym` `UNIQUE` constraint across tenants; **do NOT claim demonstrated existence disclosure** | `V1__initial_core_schema.sql:5`, `SessionService.java:122-131`, `PatientRegistryService.java:99-105` (`409 PATIENT_PSEUDONYM_UNAVAILABLE`) | F-006 | Retained Medium; existence-leak claim softened to unverified/potential consideration |
| **F-015a** | **Medium** | Medium (combined) | Confirmed — role-policy mismatch: `system_admin` has broad clinical read/create/consent permissions vs strict least-privilege spec | `SessionAccessGuard.java:36,61`, `PatientController.java:47,70,80` | F-005 | Split from `F-015` |
| **F-015b** | **Low** | Medium (combined) | Confirmed — internal model-metadata exposure: `GET /api/v1/models` allows any authenticated user including `patient` | `RegistryAndAuditController.java:46-55` (`@PreAuthorize("isAuthenticated()")`) | F-005 | Split from `F-015` |
| **F-016** | **Low / Defense-in-depth** | Medium (+ duplicated in Sec. 7) | Confirmed — `revokePlatformRole` / `revokeTenantMembership` do not explicitly revoke active sessions (non-local requests reload DB roles every call) | `IdentityLifecycleService.java:989-1006,1054+`; `SecurityConfig.java:355-362` | F-004 | Recalibrated Medium→Low / Defense-in-depth; **duplicate rate-limit/CORS entry from Sec. 7 removed** |
| **F-017a** | **Medium** | Medium (combined) | Confirmed — missing authorized binary download endpoint for stored original recording files | `SessionController` returns metadata JSON + SHA verification only (Phase 0) | None | Split from `F-017` |
| **F-017b** | **Low / Optional workflow** | Medium (combined) | Confirmed — missing optional doctor-uploaded external signed-PDF attachment & release flow (spec `08_REPORTING_AND_PATIENT_DELIVERY.md` §3) | No external document entity/upload/release flow in codebase (Phase 0) | F-001, F-017a | Split from `F-017` |
| **F-018** | **Low** | Low | Confirmed — `StreamIngestService.java:101` commits blob inside DB write transaction before `saveAndFlush` | `StreamIngestService.java:89-115` | F-008 | Retained; line reference refined (`:91`→`:101`) |
| **F-019** | **Not Verified as a Defect** | Low | **Not a confirmed defect** — actual positional CSV contract (`col 0` = timestamp, `col 1` = measurement) is implemented consistently in backend & AI service | `StreamValidator.java:180-230`, `quality_audit.py:166-220` | F-003, Upload UX decision | Reclassified Low→Not Verified as a Defect; preserve positional contract |
| **F-020** | **Low** | Low | Confirmed — host global Python `3.15.2` vs pinned `>=3.12,<3.13`; out-of-scope `/simulator` UI route still present | Phase 0 toolchain check & route inventory | None | Retained |
| **F-021** | **Informational** | Informational | Confirmed — `HR_1HZ_CSV` is accepted/stored but NOT consumed by active P6B inference (`InferAssetsDto` accepts audio + SpO₂ only) | Phase 0 contract inspection; upload decision Sec. C.9(D) | F-003 | Retained; linked to model-aware upload UX |
| **F-022** | **Informational** | Informational | Confirmed — `local` profile sets `cookie.secure: false` (loopback HTTP only; `prod` enforces `secure: true`) | `application-local.yml:21`, `SecurityConfig.java:167-170` | None | Retained |
| **F-023** | **Informational** | Informational | Confirmed — JDK 25 Mockito dynamic agent and deprecation warnings | Phase 0 `mvnw.cmd` output | None | Retained |
| **F-024** | **Medium** | *(New — Codex)* | **Confirmed** — Patient portal returns analysis-run status and internal metadata for **all** runs (not only completed results), beyond the missing approval gate | `PredictionRunRepository.java:40-80`, `PatientPortalSummaryService.java:302-316`, `ApiDtos.java:482-494` | F-001, F-002 | **NEW** (Codex); cross-ref `F-002` |
| **F-025** | **Medium** | *(New — Codex)* | **Confirmed** — Recording asset replacement and version history lack an explicit correction/re-analysis design | `V1__initial_core_schema.sql:48` (`UNIQUE (session_id, stream_kind)`), `StreamAssetEntity.java:1-80`, `StreamIngestService.java:91-97,150-156` | F-001, F-017a, PL decision | **NEW** (Codex) |
| **F-026** | **Medium** | *(New — Codex)* | **Confirmed** — Tenant-scoped patient search and bounded pagination are missing | `PatientController.java:37-45`, `PatientRegistryService.java:63-67`, `PatientRepository.java:12-13` | F-006 | **NEW** (Codex) |
| **F-027** | **Medium** | *(New — Codex)* | **Confirmed** — Study metadata and clinical workflow lifecycle require explicit reconciliation | `RecordingSessionEntity.java:1-116`, `ApiDtos.java:21-47`, `DomainEnums.java:16-18` | F-001, F-005, F-006, PL decision | **NEW** (Codex) |

---

## C.4 Detailed Reconciled and New Findings

### C.4.1 Reconciled Existing Findings (Key Clarifications)

- **`F-002` (High — Missing Doctor Approval / Release Gate; No Demonstrated Cross-Patient Breach):**
  - *Evidence:* `PatientPortalSummaryService.java:302-316` maps `COMPLETED` / `ABSTAINED_FULL` metrics (`abstainPct`, `eventRatePerValidHour`) straight to the linked patient without any doctor-approval or release-state check.
  - *Scope boundary:* Explicit 1:1 `patient_user_links`, tenant PostgreSQL FORCE RLS, and `PORTAL_SUMMARY_READ` consent checks remain intact. **No cross-patient breach was demonstrated.**
  - *Cross-reference:* Exposure of non-completed run status and internal execution metadata is tracked separately as **`F-024`** without duplicating the missing approval/release gate defect.
- **`F-007` (Low / Project Lead Decision — Synthetic-Patient Restriction):**
  - *Evidence:* `PatientRegistryService.isPortalEligible()` (`PatientRegistryService.java:128-132`), `PatientPortalSummaryService.java:99-105`, `PredictionRunRepository.java:53-54`, and DB trigger `V13: trg_patient_user_links_non_synthetic` intentionally exclude `SYNTHETIC_SIM` / `ADV_SIM_*` records from the patient portal.
  - *Classification:* Not a security defect. Recorded as a **Project Lead policy decision** required to reconcile Acceptance Criterion H (end-to-end demo path using synthetic data) without weakening real-vs-synthetic separation.
- **`F-008` (Medium — Confirmed Test Error, Root Cause Not Established):**
  - *Evidence:* Phase 0 offline test run recorded 1 error in `AtomicFilesystemPromotionTest.concurrentReadersSeeOnlyWholeOldOrNewCanonicalPayload` throwing `StorageFailureException` from `LocalFilesystemBlobStorageAdapter.java:182`.
  - *Evidence limit:* Lines 181–183 catch `IOException ex` and throw `new StorageFailureException("Failed to promote verified artifact into canonical location.")` **without chaining `ex` or logging it**. Therefore, Windows NTFS sharing semantics are a **hypothesis only**, not an established root cause. Root-cause diagnosis must precede any fix.
- **`F-011a` / `F-011b` (Split — Rate Limiting vs Deployment-Dependent CORS/Headers):**
  - **`F-011a` (Medium):** No rate-limiting / brute-force protection exists in the backend (`0` matches across `backend/src/main/java`). Relevant to authentication and upload endpoints.
  - **`F-011b` (Low / Deployment-dependent):** No explicit `CorsConfiguration` bean or custom CSP/HSTS DSL exists in `SecurityConfig.java`. Local development uses same-origin Vite proxying (`frontend/vite.config.ts`). Explicit CORS is only required if a cross-origin deployment topology is chosen; CSP/HSTS responsibility depends on reverse-proxy vs application TLS termination.
- **`F-012` (Low / Defense-in-Depth — Temporary `ROLE_system_admin` Projection Context):**
  - *Evidence:* `PatientPortalSummaryService.buildTenantBoundProjectionContext()` (`:285-297`) runs inside a read-only transaction bound to verified `access.tenantId()` and `access.userId()`, querying projections filtered by `access.patientId()`.
  - *Classification:* Defense-in-depth hardening opportunity only — **no bypass or concrete exploit evidence exists**.
- **`F-014` (Medium — Global `patient_pseudonym` Uniqueness; No Demonstrated Existence Disclosure):**
  - *Evidence:* `V1__initial_core_schema.sql:5` enforces global `UNIQUE` on `patient_pseudonym` (not `(tenant_id, patient_pseudonym)`). Both `SessionService.java:122-131` and `PatientRegistryService.java:99-105` return generic `409 PATIENT_PSEUDONYM_UNAVAILABLE` ("Patient pseudonym is already registered.").
  - *Evidence limit:* Global uniqueness prevents two clinics from registering the same identifier and is confirmed. However, **no cross-tenant existence disclosure attack or oracle exploit has been demonstrated**; do not report it as a confirmed disclosure without evidence.
- **`F-015a` / `F-015b` (Split — Role-Policy Mismatch vs Internal Model-Metadata Exposure):**
  - **`F-015a` (Medium):** `SessionAccessGuard.java:36,61` allows `system_admin` to read all sessions and manage assignments, and `PatientController.java:47,70,80` allows `system_admin` to create patients and read/record consent — broader than the strict least-privilege spec matrix (cross-ref `F-005`).
  - **`F-015b` (Low):** `RegistryAndAuditController.java:46-55` annotates `GET /api/v1/models` with `@PreAuthorize("isAuthenticated()")`, exposing internal model registry metadata (architecture, calibration kind, SHA-256 hashes) to `patient` accounts.
- **`F-016` (Low / Defense-in-Depth — Reconciled; Duplicate Entry Removed):**
  - *Cleanup:* Section 7 of the original Phase 0 report erroneously reused `F-016` for rate-limiting/CORS/security headers, duplicating `F-011`. That duplicate text is superseded by `F-011a` / `F-011b`.
  - *Actual `F-016` scope:* `revokeTenantMembership` (`IdentityLifecycleService.java:989`) and `revokePlatformRole` (`IdentityLifecycleService.java:1054+`) do not explicitly call `sessionRevocationService.revokeAllSessionsForUser(...)`. Because non-local requests reload authoritative roles from PostgreSQL on every request (`SecurityConfig.java:355-362`), and account `SUSPENDED` already revokes sessions, this is **Low / defense-in-depth** hygiene.
- **`F-017a` / `F-017b` (Split — Authorized Original-File Download vs Optional Signed-PDF Upload):**
  - **`F-017a` (Medium):** `GET /api/v1/sessions/{sessionId}/streams/{streamKind}` returns metadata JSON + SHA verification only; authorized streaming binary download of original uploaded files does not exist.
  - **`F-017b` (Low / Optional Workflow):** Spec `08_REPORTING_AND_PATIENT_DELIVERY.md` §3 permits an optional doctor-uploaded external signed PDF document attached to a patient/study with explicit release authorization. Not implemented; depends on `F-001`.
- **`F-019` (Not Verified as a Defect — Positional CSV Contract Preserved):**
  - *Evidence:* `StreamValidator.validatePhysCsv1Hz` (`StreamValidator.java:180-230`) and `quality_audit.read_spo2_csv_series` (`quality_audit.py:166-220`) consistently implement the positional CSV contract: UTF-8, `>= 2` columns, non-numeric header row (strict finalization mode), column `0` = finite non-negative strictly increasing relative timestamp (`<= 172,799 s` in strict mode), column `1` = measurement value.
  - *Disposition:* **Not verified as a defect.** Preserve the actual positional CSV contract. Any future move toward header-based inference or guided column mapping belongs to the **proposed** Release 1 clinician-friendly upload design (Section C.9), not a bug fix to current parity.

### C.4.2 New Findings Added from Phase 0B Independent Review (`F-024`–`F-027`)

#### `F-024` — Patient Portal Returns Analysis-Run Status and Internal Metadata Beyond Completed Results
- **Severity:** **Medium**
- **Classification:** Clinical Guardrail / Unintended Internal Metadata Exposure (Defense-in-Depth Boundary)
- **Cross-reference:** Related to **`F-002`** (missing doctor approval/release gate). `F-002` covers exposing **completed** AI metric summaries (`abstainPct`, `eventRatePerValidHour`) without doctor approval. `F-024` specifically covers exposing **non-completed / internal analysis-run status and execution metadata**; it does not duplicate `F-002`.
- **Verified Evidence:**
  - `PredictionRunRepository.java:40-80` (`findSanitizedRunSummariesByPatientId` and `findSanitizedRunSummariesByPatientIdAndSessionId`) contain **no** filter on `jobStatus` or doctor release state — returning all runs including `QUEUED`, `LOADING_CHECKPOINTS`, `EXTRACTING_FEATURES`, `INFERRING`, `CALIBRATING`, `POSTPROCESSING`, `FAILED`, `COMPLETED`, and `ABSTAINED_FULL`.
  - `PatientPortalSummaryService.toSanitizedRunSummary` (`PatientPortalSummaryService.java:302-316`) and `ApiDtos.PatientRunSummaryResponse` (`ApiDtos.java:482-494`) serialize `runId`, `jobStatus`, `operatingRegime`, `calibrationStatus`, `syncContractUsed`, `createdAt`, and `completedAt` for every run regardless of completion or review status (while nulling only `abstainPct` and `eventRatePerValidHour` when not finalized-success).
- **Impact:** Patients can observe internal ML processing states (`LOADING_CHECKPOINTS`, `EXTRACTING_FEATURES`, `CALIBRATING`, `FAILED`), operating regimes, calibration statuses, and sync contracts before any clinician review or release.
- **Remediation Requirement:** Keep **all** internal run status, intermediate states, failure states, operating regime, calibration status, and execution metadata behind the doctor review/release workflow. Expose only approved/released patient-facing report artifacts (and appropriate high-level study status only if explicitly approved by the workflow contract).
- **Dependencies:** `F-001`, `F-002`.

#### `F-025` — Recording Asset Replacement and Version History Lack an Explicit Correction / Re-Analysis Design
- **Severity:** **Medium**
- **Classification:** Domain Data Integrity / Correction & Re-Analysis Workflow Gap
- **Verified Evidence:**
  - `V1__initial_core_schema.sql:48` enforces `UNIQUE (session_id, stream_kind)` on `stream_assets`.
  - `StreamAssetEntity.java:1-80` has no `version`, `supersedes_asset_id`, `is_active`/`status`, `original_filename`, or replacement-reason columns.
  - `StreamIngestService.java:91-97,150-156` rejects any upload for an existing `stream_kind` with a different SHA-256 checksum via `409 STREAM_CONFLICT_CHECKSUM_MISMATCH`.
  - Finalized sessions cannot accept stream replacements (`V7` immutability trigger / `SESSION_ALREADY_FINALIZED`).
- **Impact:** Staff cannot safely replace an erroneous or updated recording file, trigger a traceable re-analysis, and preserve which exact asset version produced each prior analysis run and released report (required by spec `08_REPORTING_AND_PATIENT_DELIVERY.md` §7 and `12_ACCEPTANCE_CRITERIA.md` §B).
- **Remediation Requirement:** Define an explicit immutable asset-versioning and study-correction/re-analysis model: preserve prior asset records and blobs referenced by historical `prediction_runs` / released reports, create a new asset version + new `AnalysisRun` + new draft report version on correction, and record actor/reason/timestamp in `audit_logs`.
- **Dependencies:** `F-001`, `F-017a`, `F-027`, and Project Lead workflow decision.

#### `F-026` — Tenant-Scoped Patient Search and Bounded Pagination Are Missing
- **Severity:** **Medium**
- **Classification:** API Contract / Scalability / Duplicate-Prevention Workflow Gap
- **Verified Evidence:**
  - `PatientController.java:37-45` (`GET /api/v1/patients`) accepts only an optional `cohortOrigin` query parameter — no search term and no `page`/`size`/cursor pagination parameters.
  - `PatientRegistryService.java:63-67` calls `patientRepository.findAllByOrderByCreatedAtDesc()` or `findAllByCohortOriginOrderByCreatedAtDesc(...)`.
  - `PatientRepository.java:12-13` declares unbounded `List<PatientEntity>` return types (no `Pageable`/`Page`). *(Tenant isolation itself IS enforced by PostgreSQL FORCE RLS.)*
- **Impact:** Staff cannot perform permitted identifier search to prevent duplicate patient creation (spec `03_USERS_ROLES_AND_WORKFLOWS.md` §2), and unbounded `List` responses risk memory/latency degradation as a clinic grows.
- **Remediation Requirement:** Add tenant-scoped, permission-checked search (by permitted identifiers after `F-006`) and bounded server-side pagination (e.g., max page size cap, deterministic sort order, LIKE escaping matching `RegistryAndAuditController.escapeLikePattern`).
- **Dependencies:** `F-006` (patient identifier/demographic fields), `F-005` (role-scoped directory visibility).

#### `F-027` — Study Metadata and Clinical Workflow Lifecycle Require Explicit Reconciliation
- **Severity:** **Medium**
- **Classification:** Domain Model / Clinical Workflow Lifecycle Gap
- **Verified Evidence:**
  - `RecordingSessionEntity.java:1-116` and `ApiDtos.CreateSessionRequest` (`ApiDtos.java:21-31`) capture `patientPseudonym`, `cohortOrigin`, `syncContract`, `syncSlope`, `syncInterceptS`, `durationSeconds`, and system timestamps `ingestedAt`/`finalizedAt`. They lack **study date/time/timezone**, **ordering/assigned doctor reference** (tracked only separately via `session_reviewer_assignments` after creation), **study type/protocol label**, and **study notes**.
  - `DomainEnums.SessionLifecycleStatus` (`DomainEnums.java:16-18`) defines `CREATED, UPLOADING, STREAM_VALIDATED, SYNC_AUDITED, READY, FAILED, ARCHIVED` — it does **not** separate or represent the spec's clinical workflow lifecycle (`draft → awaiting_upload → validating → ready_for_analysis → queued/processing → awaiting_doctor_review → returned_for_correction | approved → released`; spec `03_USERS_ROLES_AND_WORKFLOWS.md` §5, `05_DOMAIN_DATA_MODEL.md` §1, `08_REPORTING_AND_PATIENT_DELIVERY.md` §1).
- **Impact:** Clinical users cannot record when a sleep study actually occurred (with timezone), who ordered/is assigned to it at creation, or distinguish technical ingestion/inference completion from clinical review/approval/release state.
- **Remediation Requirement:** Reconcile study metadata fields and explicitly separate technical asset/job status (`stream_validated`, `queued`, `processing`, `completed`/`failed`) from clinical workflow/report status (`awaiting_doctor_review`, `returned_for_correction`, `approved`, `released`) via approved migration and API contract design.
- **Dependencies:** `F-001`, `F-005`, `F-006`, Project Lead workflow decision.

---

## C.5 Corrected Git Baseline Interpretation (`F-010`)

Direct read-only Git verification executed in Phase 0C against the preserved workspace (`C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`):

- **Current branch:** `p2/p2-final-closure-readiness`
- **Current `HEAD`:** `20f4fdb84e6237d49af500278bf4e27d5d7c9792`

| Target Ref | Tip SHA | Ahead (from `HEAD`) | Behind (from `HEAD`) | `HEAD` Is Ancestor? | Exact Relationship |
|---|---|---:|---:|---|---|
| `origin/integration/phase1-core-remediation` | `72b8f53` | **`0`** | **`44`** | **Yes (`exit 0`)** | **Strictly behind-only** |
| `origin/main` | `17af181` | **`0`** | **`17`** | **Yes (`exit 0`)** | **Strictly behind-only** |
| `origin/ux1/product-experience-redesign` | `0e41300` | **`0`** | **`55`** | **Yes (`exit 0`)** | **Strictly behind-only** |
| `runtime/r7-repeatable-demo` | `bbe542c` | **`0`** | **`49`** | **Yes (`exit 0`)** | **Strictly behind-only** |

**Correction to Section 2 and `F-010`:** Prior wording used "Branch divergence note", which could imply two-way commit divergence. Verified ancestry proves **`HEAD` (`20f4fdb`) has `0` unique commits ahead of all four refs** — the Git commit relationship is **strictly behind-only**. Local planning risk arises solely from the **6 modified tracked files and untracked workspace files** overlaid on top of behind-only `HEAD` (`20f4fdb`), which must be reconciled before creating a Phase 1 implementation branch.

---

## C.6 Reconciled AI Model Assessment (`F-003`, `F-019`, `F-021`)

- **Configured active model (code-verified):** `P6B_Hardened6B_DualPath_PlattCal_v1` (bundle version `1.0.0`). No newer HR+SpO₂+audio model exists in this workspace.
- **Verified modality consumption contract (current P6B):**
  - **SpO₂ (`SPO2_1HZ_CSV`):** **CONSUMED** (positional CSV: UTF-8, `>= 2` columns, col `0` = finite non-negative strictly increasing `t_rel_s`, col `1` = SpO₂ value; 1 Hz grid).
  - **Respiratory audio (`RAW_AUDIO_WAV`):** **CONSUMED** (RIFF/WAVE PCM16 LE, 1–2 channels, 4,000–48,000 Hz, canonical 4,000 Hz causal downsampling/downmix).
  - **Heart rate (`HR_1HZ_CSV`):** **NOT consumed** by current P6B inference (`InferAssetsDto` / `QualityAuditRequest` omit HR). May be stored as a supplementary asset where justified by approved workflow (`F-021`).
  - **Annotations (`ANNOTATIONS_JSON`):** **NOT part of** current P6B inference contract. May be preserved as a supplementary asset where justified by approved workflow.
- **CSV contract clarification (`F-019`):** Positional column semantics (`col 0` = timestamp, `col 1` = value) are consistent between `StreamValidator.java` and `quality_audit.py`. Preserve this contract; do not treat missing fixed column-name enforcement as an existing defect.
- **Runtime readiness:** **NOT executable today** — all 28 bundle files are absent from `data/runtime_bundles/` (`F-003`), expected `V6` SHA-256 digests are **NOT VERIFIED** against actual files, and Python 3.12 `.venv` is absent (`F-009`, `F-020`).
- **Model-aware upload requirement (proposed):** Per Section C.9(D), mandatory vs optional upload modalities must be derived dynamically from the verified active model contract rather than hardcoded UI assumptions.

---

## C.7 Updated Remediation Roadmap (Simulator Excluded)

*(Planning proposal only — DO NOT execute until Project Lead authorizes each phase.)*

1. **Pre-Phase 1 Gate — Baseline, Policy & Contract Decisions:**
   - Reconcile behind-only `20f4fdb` + dirty working tree against `origin/integration/phase1-core-remediation` (`72b8f53`) / `ux1` (`0e41300`) (`F-010`).
   - Confirm active model (P6B vs newer model) and authorize copy-only transfer of 28 runtime bundle files (`F-003`).
   - Decide auth strategy (`F-004`), role mapping + `system_admin` clinical scope (`F-005`, `F-015a`), demo synthetic-patient portal rule (`F-007`), patient fields (`F-006`), CORS/deployment topology (`F-011b`), study metadata/lifecycle (`F-027`), and asset replacement/versioning policy (`F-025`).
2. **Phase 1 — Foundation, Identity, Roles & Domain Schema:**
   - Diagnose and capture root cause of `AtomicFilesystemPromotionTest` error (`F-008`, chain/log `IOException` first).
   - Reconcile roles/permissions (`F-005`, `F-015a`), restrict `/api/v1/models` away from `patient` (`F-015b`), add session revocation hygiene on role/membership revocation (`F-016`), fix multi-tenant UI role scoping (`F-013`).
   - Implement approved auth/account-lifecycle decisions (`F-004`), rate limiting (`F-011a`), and deployment-matched CORS/header config (`F-011b`).
   - Add approved migrations for patient demographics/history (`F-006`), tenant-scoped pseudonym uniqueness if approved (`F-014`), tenant-scoped patient search & bounded pagination (`F-026`), and study metadata/lifecycle (`F-027`).
   - Harden `PatientPortalSummaryService` projection context as defense-in-depth (`F-012`).
3. **Phase 2 — Clinician-Friendly Upload, Asset Versioning & Downloads:**
   - Design and implement Release 1 clinician-friendly multi-file upload UX & backend parsing/readiness pipeline per **Section C.9 (A–H)** while preserving non-destructive originals and positional CSV compatibility (`F-019`, `F-021`).
   - Implement immutable asset versioning / correction / re-analysis workflow (`F-025`) and address orphan-blob crash window (`F-018`).
   - Add authorized streaming binary download for original recordings (`F-017a`).
4. **Phase 3 — Real AI Service Integration & Verification:**
   - Set up isolated Python 3.12 + `uv sync` (`F-020`), verify all 28 P6B bundle SHA-256 digests (`F-003`), execute genuine inference & preprocessing parity tests, confirm persistent async job lifecycle.
5. **Phase 4 — Clinical Review, Reporting, Optional Signed PDF & Notifications:**
   - Implement versioned reports, clinician notes, explicit doctor approval/return-for-correction, PDF generation, release state, and in-app notifications (`F-001`).
   - Implement optional doctor-uploaded external signed PDF attachment & release flow if approved (`F-017b`).
   - Gate patient portal strictly behind approved/released reports (`F-002`) and remove all unapproved/non-completed internal run status & metadata from patient portal responses (`F-024`).
6. **Phase 5 — Patient Portal & Role Dashboards:**
   - Separate Doctor, Staff/Admin, and Patient dashboards backed by real authorized APIs; apply approved demo/synthetic patient policy (`F-007`).
7. **Phase 6 — Stabilization, Packaging & E2E Acceptance:**
   - Add app Dockerfiles/Compose packaging if approved (`F-009`), install frontend deps, address JDK 25 warnings (`F-023`), execute full unit/integration/E2E/security authorization matrix (including negative checks per spec `11_AUTHENTICATION_AUTHORIZATION_AND_ACCOUNT_LIFECYCLE.md` §9).

---

## C.8 Unresolved Project Lead Decisions

1. **Active AI model confirmation (`F-003`, `F-021`):** Confirm `P6B_Hardened6B_DualPath_PlattCal_v1` (SpO₂ + Audio only) for Release 1, or identify an authorized newer model.
2. **Model bundle source & copy-only transfer (`F-003`):** Identify source location and authorize copy-only transfer + SHA-256 verification of the 28 runtime bundle files.
3. **Git baseline reconciliation (`F-010`):** Select target baseline branch (`origin/integration/phase1-core-remediation` `72b8f53`, `origin/ux1/product-experience-redesign` `0e41300`, or `p2/p2-final-closure-readiness` `20f4fdb` + dirty tree) and disposition of untracked workspace files.
4. **Authentication strategy (`F-004`):** Keycloak OIDC BFF only vs adding local password auth + invite/reset tokens.
5. **Role mapping & `system_admin` clinical scope (`F-005`, `F-015a`):** Confirm Admin / Doctor / Staff / Patient mapping and whether `system_admin` may retain clinical read/create/consent permissions.
6. **Patient demographics & search fields (`F-006`, `F-026`):** Specify minimal required demographic/medical-history fields and permitted search identifiers.
7. **Demo / synthetic-patient portal rule (`F-007`):** Decide how Acceptance Criterion H demonstrates patient portal access while preserving real-vs-synthetic separation.
8. **Asset correction & re-analysis policy (`F-025`):** Confirm rules for replacing recordings before vs after finalization / approval / release and how superseded versions display.
9. **Study metadata & lifecycle states (`F-027`):** Confirm exact required study metadata fields (date/time/timezone, ordering/assigned doctor, protocol, notes) and canonical workflow status transitions.
10. **Optional signed PDF workflow (`F-017b`):** Confirm whether Release 1 includes doctor-uploaded external signed PDF attachments or defers them.
11. **CORS / deployment topology (`F-011b`):** Confirm same-origin reverse proxy vs cross-origin SPA/API deployment and where CSP/HSTS headers are terminated.
12. **Packaging & local runtime installation (`F-009`, `F-020`):** Authorize installing `frontend/node_modules`, Python 3.12 + `.venv`, and creating Dockerfiles for backend/frontend/`inference_service`.
13. **Simulator UI link visibility (`F-020`):** Keep `/simulator` code untouched; confirm whether the `/simulator` navigation link should be hidden in Release 1 UI.
14. **Clinician-friendly upload UX scope confirmation (Section C.9):** Approve supported file formats/signatures, guided column-mapping UI requirements, and supplementary-file retention rules (HR & annotations) for the next implementation-planning stage.

---

## C.9 Project Lead Product Decision — Clinician-Friendly Upload Requirements (Release 1)

> **Dated Decision Addendum (23 December 2026):** Recorded by explicit Project Lead direction as a **Release 1 product requirement** for the next implementation-planning stage. This addendum **supplements** `workflows/06_RECORDED_STUDY_WORKFLOW.md` and `ux/09_UI_UX_REQUIREMENTS.md` without silently rewriting the original specification pack. **NONE of the proposed intelligent upload capabilities below are implemented today.**

### Core Requirement

The system **must NOT require doctors or staff to rename original recording files manually** to encode timestamps or column positions.

### Required Capabilities (A–H)

| Ref | Requirement | Detailed Specification | Status Today |
|---|---|---|---|
| **A** | **Multi-File Upload** | Allow multiple original recordings to be selected and uploaded together in a single study upload flow (with per-file progress, validation, and failure reporting). | **PROPOSED — Not Implemented** *(current API accepts one `PUT .../streams/{streamKind}` per stream kind)* |
| **B** | **Automatic Channel Detection** | Identify likely `SpO2`, `HR`, `audio`, and `annotation` files through verified file signatures (magic bytes/headers), content structure, metadata, and supported schemas — not filename conventions or browser MIME type alone. | **PROPOSED — Not Implemented** *(current flow requires caller to specify `streamKind` in URL path)* |
| **C** | **Automatic Timestamp and Column Detection** | Parse available timestamps and infer supported channel columns automatically. When detection is ambiguous, present a simple guided mapping interface for the user to confirm or select columns. | **PROPOSED — Not Implemented** *(current validator/service uses positional CSV cols `0` and `1` only; `F-019`)* |
| **D** | **Model-Aware Validation** | Determine mandatory vs optional modalities dynamically from the **verified active model contract**, not hardcoded assumptions. **Currently configured P6B contract:** SpO₂ = **consumed**; Respiratory audio = **consumed**; HR = **not consumed** by current inference; Annotations = **not part of** current inference contract. Preserve supplementary files where justified by the approved workflow. If the active model changes, its verified contract must determine the new input requirements. | **PROPOSED — Not Implemented** *(no dynamic model-contract capability endpoint or model-aware UI readiness gate exists yet)* |
| **E** | **Metadata Extraction** | Automatically extract audio duration, sample rate, channel count, and supported format information; extract CSV timestamp coverage, sampling characteristics, and data-quality information. | **PARTIAL** *(backend validates WAV sample rate/duration/channels/frames & CSV monotonicity/bounds internally during ingest, but does not expose full structured CSV coverage, sampling characteristics, or DQ summaries pre-submission)* |
| **F** | **Non-Destructive Processing** | Preserve original uploaded recordings verbatim. Any derived or normalized model-ready representation must carry traceable provenance and checksums linking back to the original asset. **Do NOT silently fabricate timestamps, interpolate missing values, shift recordings, crop data, or alter scientific meaning.** Perform only transformations explicitly required by the verified active model contract. | **PARTIAL** *(original blobs are stored verbatim with SHA-256 checksums; derived provenance/normalization pipeline for flexible uploads is **Not Implemented**)* |
| **G** | **Study Readiness Panel** | Before submission for analysis, display: (1) recognized files, (2) required files present or missing, (3) parsing results, (4) timestamp coverage, (5) synchronization status, (6) audio validation, (7) model compatibility, and (8) warnings and required corrections — using clear, actionable, understandable language for clinical users. | **PROPOSED — Not Implemented** |
| **H** | **Minimal Manual Input** | Prompt users only for information that cannot reliably be inferred from the uploaded files or trusted metadata. **Must NOT demand manual timestamp-based filename conventions.** | **PROPOSED — Not Implemented** |

---

## C.10 Implemented vs Proposed Capability Matrix

| Capability | Current Status in `20f4fdb` + Working Tree | Evidence / Notes |
|---|---|---|
| OIDC BFF + JDBC sessions + CSRF + Force-RLS (22 tables) | **IMPLEMENTED** | Verified statically (Phase 0); runtime DB tests unrun |
| Streaming single-file ingest (`PUT .../streams/{kind}`) w/ SHA-256 & opaque storage | **IMPLEMENTED** | `StreamIngestService.java`, `LocalFilesystemBlobStorageAdapter.java` |
| Positional CSV (`col 0`=t, `col 1`=val) & PCM16 WAV validation | **IMPLEMENTED** | `StreamValidator.java`, `quality_audit.py` (`F-019` not a defect) |
| Durable async inference queue + GPU lease fencing | **IMPLEMENTED** | `DurableInferenceQueueService`, `GpuResourceLeaseService` (runtime weights missing: `F-003`) |
| Patient portal explicit 1:1 link + consent + non-clinical disclaimer | **IMPLEMENTED** | `PatientConsentService`, `PatientPortalSummaryService` (missing doctor approval gate: `F-002`, `F-024`) |
| Real AI inference execution (`P6B_Hardened6B_DualPath_PlattCal_v1`) | **NOT OPERATIONAL** | 28 bundle files & Python 3.12 `.venv` missing (`F-003`, `F-009`, `F-020`) |
| Clinical reporting, doctor notes, approval, return, release, notifications | **PROPOSED / MISSING** | `F-001`, `F-002` |
| Authorized original-file binary download | **PROPOSED / MISSING** | `F-017a` |
| Optional doctor-uploaded external signed PDF | **PROPOSED / MISSING** | `F-017b` |
| Recording asset replacement & version history | **PROPOSED / MISSING** | `F-025` |
| Tenant-scoped patient search & bounded pagination | **PROPOSED / MISSING** | `F-026` |
| Study date/time/timezone, assigned doctor & clinical workflow states | **PROPOSED / MISSING** | `F-027` |
| Local password auth / invite / reset (if selected over OIDC-only) | **PROPOSED / UNRESOLVED** | `F-004` |
| Clinician-friendly multi-file upload, auto-detection, guided mapping, readiness panel | **PROPOSED / NOT IMPLEMENTED** | Section C.9 (A–H) — **DO NOT implement in Phase 0C** |

---

**Phase 0C documentation reconciliation complete. Hard stop enforced pending Project Lead review and explicit Phase 1 authorization.**
