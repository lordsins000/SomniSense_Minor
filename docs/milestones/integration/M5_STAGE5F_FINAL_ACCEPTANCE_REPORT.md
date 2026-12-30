# SOMNISENSE ADVANCED — M5 Stage 5F: Final Acceptance, Documentation & Release Readiness Report

**Date:** 2026-12-12  
**Milestone:** M5 — Patient Registry, Clinical Portal, Durable Job Queue & GPU Serialization (`Stages 2, 3A–3C, 4, 5A–5E, 5F`)  
**Audit Mode:** Strictly read-only inspection of repository, frozen artifacts, PostgreSQL containers, documentation, and prior M5 verification evidence  
**Scope Disclaimer:** **Non-clinical investigational research prototype only.** Not a medical diagnosis, screening, sleep-study report, or clinical treatment system.  
**Overall M5 Stage 5F Verdict:** **`PASS WITH CONDITIONS`** *(Functional M5 implementation verified cleanly on isolated PostgreSQL 19 `:5435` V13 and Testcontainers; handover documentation synchronization, readiness-probe/runbook alignment, and canonical `:5434` V13 cutover remain prerequisite conditions before production/canonical release.)*

---

## 1. Executive Summary & Release Readiness Assessment

| Readiness Track | Status | Summary Assessment |
|---|---|---|
| **M5 Implementation Completeness (Stages 2–4, 5A–5E)** | **PASS WITH CONDITIONS** | V13 additive migration, patient registry & portal summary backend, `FOR UPDATE SKIP LOCKED` durable queue, singleton GPU lease serialization, React/TS patient pages, and end-to-end E2E/resilience flows all operate as designed on isolated `:5435` (`13\|13`) and ephemeral PostgreSQL 19 Testcontainers (`9/9` queue/GPU resilience tests). |
| **Security, RBAC & Tenant Isolation** | **PASS WITH CONDITIONS** | `ENABLE` + `FORCE ROW LEVEL SECURITY` across protected tables, transaction-local GUC binding (`TenantContextJpaTransactionManager`), strict 1:1 non-synthetic patient linking, append-only consent withdrawal, single `--workers 1` GPU admission & loopback token validation enforced with zero secret leaks. |
| **Frozen Baseline & Integrity Preservation** | **PASS** | SOMNISENSE Basic untouched; frozen M1 bundle `P6B_Hardened6B_DualPath_PlattCal_v1` (`27/27` artifacts, `0` mismatches) verified; `V1–V13` intact; canonical `:5434` untouched at `12\|12`. |
| **Documentation Consistency & Handover** | **PASS WITH CONDITIONS (Drift Found)** | Relative links across 56 checked docs have `0` broken paths, but core developer/ops docs (`README.md`, `LOCAL_OPERATIONS_RUNBOOK.md`, `DEVELOPER_HANDOFF_GUIDE.md`, `DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`, `ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`, `WINDOWS_11_DEVELOPER_SETUP.md`, `API_AND_DATA_CONTRACT_PLAN.md`) still reflect M2/`V1–V9` state and miss M3–M5 security/operational updates. |
| **Academic Research Demonstration** | **READY WITH CONDITIONS** | Verified 5-service live stack (`:5173 -> :8081 -> :8090/:8091 -> :5435`) demonstrates retrospective multimodal CUDA inference, durable recovery, and strict non-clinical patient portal summaries when run against isolated `:5435` with `SPRING_FLYWAY_ENABLED=false` and `>= 4–5 GiB` free host RAM. |
| **Canonical `:5434` / Production Release** | **BLOCKED (Pre-Cutover Prerequisites)** | Blocked pending: (1) operator/handover doc sync (`SPRING_FLYWAY_ENABLED=false` & V13 cutover runbook), (2) authorized pre-V13 `pg_dump -Fc` + `somnisense_migrator` V13 cutover on `:5434`, (3) DB-aware `/actuator/health/readiness` or `/actuator/health` probe alignment, (4) `attempts/` staging GC policy, and (5) live non-local OIDC BFF + tenant-status governance verification. |

---

## 2. Verification Matrix Across All 7 Audit Dimensions

### 2.1 Requirements & Implementation Completeness (`Stages 2, 3A–3C, 4, 5A–5E`) — `PASS WITH CONDITIONS`

| Stage | Core Deliverables | Status & Reference Evidence | Known Gaps / Conditions |
|---|---|---|---|
| **Stage 2 (`V13` Schema & RLS)** | 1:1 active `patient_user_links` indexes & non-synthetic trigger; append-only `patient_consent_events` + `FORCE RLS`; `prediction_runs` worker lease/fencing fields; `inference_resource_leases` singleton | **PASS WITH CONDITION** — [`V13__m5_patient_consent_durable_queue_and_gpu_leases.sql`](../../../backend/src/main/resources/db/migration/V13__m5_patient_consent_durable_queue_and_gpu_leases.sql), `M5V13DatabaseMigrationTest.java` | Applied on `:5435` and Testcontainers only; canonical `:5434` remains at `V12`. Pre-V13 synthetic portal links block migration by design. |
| **Stage 3A (Patient Backend)** | Registry CRUD/filter, global pseudonym uniqueness (`D3`), admin 1:1 linking/revocation, consent lifecycle & self-withdrawal, scalar patient summary projection | **PASS WITH CONDITIONS** — [`PatientController.java`](../../../backend/src/main/java/com/somnisense/advanced/web/PatientController.java), [`PatientPortalController.java`](../../../backend/src/main/java/com/somnisense/advanced/web/PatientPortalController.java), [`GovernanceAdminController.java`](../../../backend/src/main/java/com/somnisense/advanced/web/GovernanceAdminController.java), [`PatientPortalSummaryService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/PatientPortalSummaryService.java) | `PatientPortalSummaryService` and `DurableInferenceQueueService` elevate internal `readTx` context to `ROLE_system_admin` (strictly tenant/user-scoped) because V12 base table RLS excludes `ROLE_patient`/`ROLE_system_worker`. Missing HTTP `PATCH /api/v1/admin/tenants/{tenantId}/status`. |
| **Stage 3B & 3C (Durable Queue & GPU Lease)** | `FOR UPDATE OF pr SKIP LOCKED`, monotonic `fencing_generation`, staging `.npz` SHA-256 promotion, `primary_cuda_gpu` singleton lease, `20s` heartbeat, `ApplicationReadyEvent` startup recovery, `Semaphore(1)`, bounded backoff (`2s..15s`), Python `_CUDA_EXECUTION_LOCK` + `GpuFencingTracker` | **PASS WITH CONDITIONS** — [`DurableInferenceQueueService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/DurableInferenceQueueService.java), [`GpuResourceLeaseService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/GpuResourceLeaseService.java), [`InferenceOrchestrationService.java`](../../../backend/src/main/java/com/somnisense/advanced/service/InferenceOrchestrationService.java), [`gpu_admission.py`](../../../inference_service/somnisense_inference/gpu_admission.py) | Read timeout intentionally holds DB GPU lease until `60s` expiry; `/actuator/health/readiness` excludes `db` ([`application.yml`](../../../backend/src/main/resources/application.yml#L56-L65)); crashed attempts can leave unpromoted files under `attempts/` without automatic GC. |
| **Stage 4 (Frontend UI)** | `/patients` registry/linking/consent UI, `/patient-portal` personal summaries & withdrawal, role-filtered navigation, loading/empty/error states | **PASS WITH CONDITION** — [`routes.tsx`](../../../frontend/src/app/routes.tsx), [`navigation.ts`](../../../frontend/src/config/navigation.ts), `PatientRegistryPage.tsx`, `PatientPortalPage.tsx` | Vitest (`18` test files) and `axe-core` passed; Playwright (`@playwright/test`/Python package) is absent from manifests (browser E2E used cached `chromium-1255` CDP directly). |
| **Stages 5A–5E (Live Integration & Resilience)** | Isolated PG19 `:5435` setup, 5-tier sequential bring-up, RBAC/tenant isolation, patient portal E2E, full CUDA inference E2E, 12-scenario resilience & recovery | **PASS WITH OBSERVED CONDITIONS** — [5A](M5_STAGE5A_INFRASTRUCTURE_BRINGUP_REPORT.md), [5B](M5_STAGE5B_AUTHENTICATION_RBAC_REPORT.md), [5C](M5_STAGE5C_PATIENT_REGISTRY_PORTAL_E2E_REPORT.md), [5D](M5_STAGE5D_FULL_INFERENCE_E2E_REPORT.md), [5E](M5_STAGE5E_RESILIENCE_FAILURE_TEST_REPORT.md) | Live verification ran in `local` profile with synthetic `ADV_SIM_*` fixtures (see Consolidated Conditions §5). |

**Repository Test Suite Inventory (Read-Only Count):** `backend` `22` Java test files (`*Test*.java`), `inference_service` `5` Python test files, `simulator_service` `1` Python test file, `frontend` `18` Vitest files (`*.test.*`). No tests or source code were altered during Stage 5F.

---

### 2.2 Architecture, API, Database & Frontend Documentation Consistency — `PASS WITH CONDITIONS (Sync Needed)`

Link scan across 56 documentation files (`README.md`, `docs/engineering/*.md`, `docs/architecture/*.md`, `docs/milestones/platform/*.md`, `docs/milestones/integration/M5_STAGE5*.md`) confirmed **`0` broken relative links**, but surfaced substantive version/content drift relative to the M5 implementation:

1. **Outdated Version & Route Counts (`M2-C / V9` Snapshot):**
   - [`README.md`](../../../README.md): cites `7 active researcher views` (actual app has **12 active routes / 11 nav entries** including `/patients`, `/patient-portal`, `/research`, `/settings`, `/admin`, `/gateway-access`), `Flyway V1–V9` (actual: **`V1–V13`**), omits M3–M5 milestones, and marks [`PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md`](../../engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md) as `NOT IMPLEMENTED`.
   - [`DEVELOPER_HANDOFF_GUIDE.md`](../../engineering/DEVELOPER_HANDOFF_GUIDE.md) & [`WINDOWS_11_DEVELOPER_SETUP.md`](../../engineering/WINDOWS_11_DEVELOPER_SETUP.md): still cite `V1–V9`, future `V10`, and stale M2 test totals (`23` backend / `18` inference / `79` frontend).
   - [`ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`](../../engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md): still marks OIDC `aud` validation, PKCE/BFF login, JDBC `SET LOCAL`, and PostgreSQL RLS as `NOT IMPLEMENTED` / design-only despite full M3-B/M3-C (`V11`–`V12`) and M5 (`V13`) implementation.
2. **Operational & Cutover Safety Drift:**
   - [`README.md`](../../../README.md#L107-L118) & [`LOCAL_OPERATIONS_RUNBOOK.md`](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md#L102-L115): Spring Boot launch blocks omit `$env:SPRING_FLYWAY_ENABLED = "false"` and `:5435` vs `:5434` separation. Because `.env` holds `SOMNISENSE_MIGRATOR_PASSWORD` for Docker Compose and `application.yml` defaults `spring.flyway.enabled: true`, launching against canonical `:5434` (`V12`) without `SPRING_FLYWAY_ENABLED=false` risks unintended unbacked `V13` migration.
   - [`LOCAL_OPERATIONS_RUNBOOK.md`](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md#L115,L136): inaccurately claims `/actuator/health/readiness` confirms DB readiness, omits `/internal/v1/cuda-status` and `X-GPU-Lease-Token` headers, does not cross-link [`KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md), and describes pre-M5 `ORPHANED_BY_RESTART` handling rather than V13 queue recovery.
   - [`DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`](../../engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md): covers only `V1–V9` and 5 tables (omitting `V10–V13` tables, V13 triggers, `:5434`/`:5435` split, and pre-V13 cutover instructions).
3. **Design-Phase Contract Drift:**
   - [`API_AND_DATA_CONTRACT_PLAN.md`](../../engineering/API_AND_DATA_CONTRACT_PLAN.md) & [`PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md`](../../architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md) still reference `/api/v1/runs/{run_id}*`, `/api/v1/simulator/scenarios`, `POST /api/v1/models`, and `POST /api/v1/admin/retention-purge` rather than implemented `/api/v1/sessions/{sessionId}/runs/{runId}*`, `/simulator/playbacks*`, `/patients`, `/patient`, `/admin`, and `/internal/v1/cuda-status`.
   - [`BACKEND_IMPLEMENTATION_PLAN.md`](../../engineering/BACKEND_IMPLEMENTATION_PLAN.md), [`DATABASE_DESIGN_AND_MIGRATION_PLAN.md`](../../engineering/DATABASE_DESIGN_AND_MIGRATION_PLAN.md), and [`FRONTEND_IMPLEMENTATION_PLAN.md`](../../engineering/FRONTEND_IMPLEMENTATION_PLAN.md) remain pre-M3 planning specs (`Java 21`, `9` tables, `recharts`), while `docs/milestones/platform/` contains no M5 Stage 2–4 milestone closeout files (Stage 5 integration docs only).
4. **Non-Portable Absolute Links:** Several older M2/M3 docs and engineering plans contain absolute `file:///C:/Users/LORD/...` links (and `M3_C_I2_FAILURE_DIAGNOSIS_REPORT.md` links to ephemeral `.gemini` session paths).

---

### 2.3 Security, RBAC, Tenant Isolation & Operational Safeguards — `PASS WITH CONDITIONS`

- **Database RLS & Fencing (`V13`):** `ENABLE` + `FORCE ROW LEVEL SECURITY` on `patient_consent_events` and `inference_resource_leases`; append-only consent enforcement (`UPDATE`/`DELETE`/`TRUNCATE` blocked); `SECURITY DEFINER` triggers with fixed `SET search_path = pg_catalog, public`; `PUBLIC` function privileges revoked; migrator helper policies gated by `CURRENT_USER = 'somnisense_migrator' AND pg_catalog.pg_trigger_depth() > 0`; combined-role bypass (`ROLE_system_worker`+`ROLE_system_recovery`, `ROLE_researcher_analyst`+`ROLE_system_recovery`) rejected.
- **Spring Security & Fail-Closed Configuration:** Distinct `@Order(1)` stateless `Bearer` API chain and `@Order(2)` OIDC BFF session chain (`PKCE S256`, `CookieCsrfTokenRepository`, `anyRequest().denyAll()`); `SecurityConfig.validateProfileAndFailClosedConfiguration()` prevents `local` + `prod` co-activation and disables `local-dev-auth` outside `local`; [`application.yml`](../../../backend/src/main/resources/application.yml) defaults to `prod` (`local-dev-auth-enabled: false`, `oidc.enabled: false`, `inference.enabled: false`, `simulator.enabled: false`, `springdoc.enabled: false`, `__Host-SOMNISENSE_SESSION`, `include-stacktrace: never`).
- **Patient Portal & Research Boundaries:** `PatientPortalController` (`@PreAuthorize("hasRole('patient')")`) + `PatientPortalSummaryService` enforce `ACTIVE` user/membership/1:1 link + `GRANTED` `PORTAL_SUMMARY_READ` consent, exclude `SYNTHETIC_SIM`/`ADV_SIM_*`, project strictly scalar summary fields, and embed explicit `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY` notices across API DTOs and React components.
- **Service Safeguards & Secret Hygiene:** Inference (`:8090`) and simulator (`:8091`) enforce loopback host binding (`allow_non_loopback` false by default), `>= 16`-char distinct `X-Internal-Service-Token` validation (`hmac.compare_digest`), Swagger disabled (`docs_url=None, openapi_url=None`), symlink/path-traversal rejection, `weights_only=True`/`allow_pickle=False`, and single-worker serialization guidance (`--workers 1`). Secret hygiene scan across tracked configs, `.env.example`, docs, and M5 logs confirmed **`0` exposed credentials or private keys**. Frontend local-dev bearer tokens remain in closure memory (`tokenStore.ts`, `0` browser storage persistence outside test assertions).

---

### 2.4 Frozen M1 Bundle & `V1–V13` Migration Integrity — `PASS`

- **SOMNISENSE Basic:** Not present in workspace and completely untouched.
- **Frozen M1 Runtime Bundle (`I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1`):** Direct SHA-256 verification against `bundle_manifest.json` confirmed `bundle_id = P6B_Hardened6B_DualPath_PlattCal_v1`, `bundle_version = 1.0.0`, `bundle_sha256 = 8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, and **`27/27` artifacts verified (`0` mismatches)**.
- **PostgreSQL Containers:** `somnisense-advanced-postgres` (`127.0.0.1:5434`) remains untouched at Flyway **`12|12`**; isolated `somnisense-stage5-live-postgres` (`127.0.0.1:5435`) stands cleanly at **`13|13`**.
- **Verified Flyway Migration Checksums (`backend/src/main/resources/db/migration/`):**

| Migration | SHA-256 |
|---|---|
| `V1__initial_core_schema.sql` | `C3516804C4DA69F0A312EE730C840927A859268A0E376BBCA7D8C9B5B7AADFE4` |
| `V2__roles_and_seed_models.sql` | `3A4293B5B649231E0354C1E3FF1CE09FA312D22BA16A63953CC733EBB06E9171` |
| `V3__retention_and_timeline_constraints.sql` | `489B5457532CA50753630EDA86B3052C8F66C2CD4F46C3E0EED813EF3D145A34` |
| `V4__tighten_app_role_privileges.sql` | `96365765AB3CCE6DAE3D43EE252F05B01AB1E6FAA73252393DDA58A943172AC` |
| `V5__active_run_unique_index.sql` | `FC60A105F71508BE080A6B22EBCAA740BE8825CF22BCDEFDA48CB8690FB6083C` |
| `V6__register_qualified_p6b_model.sql` | `669CAAFE12B45D4FE1E3CF1145B0E1A36A8DB0535BAF6D3A795D8859DC07E202` |
| `V7__recording_session_finalization.sql` | `DB6445FCBF5E0BB28F28C4AC57DF8E3F7BC305D99321051A47F3EDD98357A4D3` |
| `V8__prediction_run_quality_reference.sql` | `075FF77F8ACACF154B35EDA5CFE37BFAAC9DC917D91E0DEDFB16A988727E9489` |
| `V9__harden_prediction_run_lineage_immutability.sql` | `34A3CB651D5F9680D9AB9E7312F6A9D000BA548D0A8B94DBDD73B326BDC1276F` |
| `V10__identity_tenant_lifecycle_foundation.sql` | `C9C18318E829FC0E2D9C11290F83BFEB6817BCAD8A326AB70B07C88166A513E8` |
| `V11__oidc_bff_session_and_authorized_client.sql` | `4205C2298625AC070F3923F01947539FBDF6C218DF39BB395CA14EE810250DFC` |
| `V12__rls_context_helpers_and_policies.sql` | `C12D1905C14051A5AC39FB2277FD4744BD155C61259E2771C28410E71DC8D2C0` |
| `V13__m5_patient_consent_durable_queue_and_gpu_leases.sql` | `27B8939EBEB13483553EB55171C9569BF3AAA49CD01BA9E0ECC1EECEEBA28B40` |

---

### 2.5 Research Limitations & Complete Consolidated Observed Conditions (`Stages 2 through 5E`)

All research boundaries and previously recorded conditions remain explicitly preserved without concealment:

#### Research & Prototype Limitations
1. **Non-Clinical Prototype Scope:** SOMNISENSE ADVANCED is strictly a non-clinical research prototype and must never present diagnostic scores, AHI thresholds, or clinical advice.
2. **Retrospective Synchronization Boundary (`CONTRACT_A_RETROSPECTIVE` only):** Real-time acoustic-to-SpO2 drift compensation (`CONTRACT_B_LIVE_UNVALIDATED`) remains experimental/unvalidated and excluded from qualified runtime inference.
3. **ScienceDB Audio Integrity Caveat:** Inherited ScienceDB cohort synchronization uncertainty limits remain documented in research governance records.
4. **Synthetic Fixture Operating Regime (`0` Live Predicted Event Intervals):** Stage 5D confirmed pure-synthetic `ADV_SIM_*` waveforms yield calibrated P6B peak probabilities (`0.328–0.391`) below `t_enter=0.45`, resulting in `0` `predicted_event_intervals` rows live on `:5435` (non-zero interval persistence is verified via unit/Testcontainers suites).

#### Consolidated Engineering, Security & Operational Conditions (`M5 Stages 2–5E`)
1. **Canonical `:5434` Remains at V12:** Runtime M5 execution targets isolated `:5435` (`13|13`) or Testcontainers pending an authorized pre-V13 backup and migrator cutover on `:5434`.
2. **V13 Synthetic Portal-Link Guard & Trigger-Depth Migrator Policies:** V13 rejects any pre-existing `SYNTHETIC_SIM`/`ADV_SIM_` portal links (`V13:12–24`) and uses narrow `pg_trigger_depth() > 0` migrator `SELECT` policies inside `SECURITY DEFINER` consent verification (`V13:213–223`).
3. **Internal `ROLE_system_admin` Read Elevation (`Stage 3A/3B`):** `PatientPortalSummaryService` (`L288–297`) and `DurableInferenceQueueService` (`L326–333`) use strictly tenant/user-scoped scalar queries with `ROLE_system_admin` inside isolated `readTx` contexts because V12 base clinical tables exclude `ROLE_patient` and `ROLE_system_worker`.
4. **Strict Consent Preconditions (`Stage 3A/5C`):** Recording `GRANTED`/`WITHDRAWN` `PORTAL_SUMMARY_READ` events strictly requires an existing `ACTIVE` 1:1 `patient_user_links` record and `ACTIVE` `patient` tenant membership.
5. **Single-Worker & Single-JVM Constraints (`Stage 3B/3C/5A`):** Inference service must run with `--workers 1` (process-enforced CLI policy backed by `_CUDA_EXECUTION_LOCK`, `GpuFencingTracker`, and DB `primary_cuda_gpu`); backend runs single-JVM (`-Xmx512m`, `Semaphore(1)`).
6. **Ambiguous HTTP Read Timeout Lease Retention (`Stage 3C/5E`):** HTTP read timeouts retain the `primary_cuda_gpu` DB lease until 60s expiry rather than immediately releasing, preventing overlapping CUDA execution; Stage 5E Scenario 5 exercised the sub-second timeout path in `M5Stage3CGpuLeaseIntegrationTest` rather than overriding live `request-timeout-seconds: 240`.
7. **`/actuator/health/readiness` Excludes `db` (`Stage 5E`):** `/actuator/health/readiness` returns `200` during PostgreSQL outages unless `management.endpoint.health.group.readiness.include=readinessState,db` is configured (whereas `/actuator/health` returns `503 DOWN`).
8. **Orphaned Staging `.npz` Accumulation (`Stage 5E`):** Crash-interrupted inference leaves unpromoted files under `sessions/{sid}/runs/{rid}/attempts/`. They are safely ignored on read, but lack automated background garbage collection.
9. **Missing `PATCH /api/v1/admin/tenants/{tenantId}/status` API (`Stage 5B–5D`):** Tenant suspension is enforced at service/DB layers (`403`/`409 TENANT_SUSPENDED`), but toggling tenant status lacks a REST controller endpoint in `GovernanceAdminController`.
10. **`local-dev` Cross-Tenant Multi-Role JWT Nuance (`Stage 5B–5D`):** Under `local` profile only (`IdentityLifecycleService.java:529–536`), controller `@PreAuthorize` retains JWT role claims if a user has non-empty roles in the target `X-Tenant-ID` tenant; service checks and V12 RLS still fail closed (`403`/`404`). Production OIDC mode always refreshes authorities strictly from PostgreSQL.
11. **Stateless `local-dev` JWT Expiry & Live OIDC Isolation (`Stage 5B–5E`):** `local-dev` bearer JWTs (`900s` TTL) remain valid until `exp` unless account `SUSPENDED`; Stage 5A–5E tested `local` profile with Keycloak stopped (`oidc` failover & live BFF regression tested via `M3BOidcBffSecurityIntegrationTest`).
12. **Workstation Constraints, Port `8080` Conflict & No Playwright Dependency (`Stage 5 Preflight–5D`):** Host `0.0.0.0:8080` is occupied (`httpd.exe`), requiring port `8081` (`local` profile); `16 GB` workstation RAM constrains running Keycloak + CUDA + JVM + sibling containers concurrently; `playwright` npm/pip runner is absent (only cached `chromium-1255` exists); `chrome_devtools` MCP fails on host Chrome `DevToolsActivePort`.
13. **Windows PowerShell Runbook Nuances (`Stage 5A`):** `mvnw.cmd`/`npm.cmd` require `Start-Process` rather than `cmd /c`; PowerShell 5.1 returns Actuator JSON via `Invoke-WebRequest` as `byte[]`.
14. **Single-Disk Disaster Recovery (`M3-C` Exception):** Local `I:` and `F:` PostgreSQL backups share physical `DiskNumber 0`; external/off-device disaster-recovery storage remains deferred.

---

### 2.6 Setup, Deployment, Recovery & Team Handover Documentation — `PASS WITH CONDITIONS`

- **Strengths:** Dedicated operational guides exist across [`README.md`](../../../README.md), [`LOCAL_OPERATIONS_RUNBOOK.md`](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md), [`KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../../engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md), [`WINDOWS_11_DEVELOPER_SETUP.md`](../../engineering/WINDOWS_11_DEVELOPER_SETUP.md), [`DEVELOPER_HANDOFF_GUIDE.md`](../../engineering/DEVELOPER_HANDOFF_GUIDE.md), [`DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`](../../engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md), and Stage 5 preflight/DB/bring-up/resilience reports.
- **Handover Gaps Requiring Authorization Before Final Team Handover:**
  1. **Uncommitted Git Repository History:** `git log -1` remains at `cbee2b0` (Phase 2), with all M1–M5 code and milestone artifacts sitting uncommitted in the working tree.
  2. **Outdated M2 Runbooks & Missing V13 Cutover Procedure:** Launching the backend per current `README.md` / `LOCAL_OPERATIONS_RUNBOOK.md` omits `SPRING_FLYWAY_ENABLED=false` and `:5435` selection, risking accidental Flyway `V13` execution against canonical `:5434`.

---

### 2.7 Academic Demonstration Readiness — `READY WITH CONDITIONS`

Live execution across Stages 5A–5E verified all components required for an academic technical demonstration on this workstation:
- **Verified Live Flow:** Vite/React SPA (`127.0.0.1:5173`) -> Spring Boot Gateway (`127.0.0.1:8081`) -> Simulator (`127.0.0.1:8091`) / CUDA Frozen M1 Inference (`127.0.0.1:8090 --workers 1`, RTX 5050) -> Isolated PostgreSQL 19 (`127.0.0.1:5435`, `13|13`).
- **Academic Pre-Demo Checklist:**
  1. Ensure `>= 4–5 GiB` free host RAM (`AVAIL_MB=8956.2` at clean idle with services stopped).
  2. Start services sequentially (Inference `--workers 1` -> Simulator -> Spring Boot `-Xmx512m` with `SPRING_FLYWAY_ENABLED=false`, `SOMNISENSE_DB_PORT=5435`, distinct ephemeral internal tokens -> Vite `--bypass-lock`).
  3. Present `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY` disclosures clearly, clarify synthetic `ADV_SIM_*` zero-event calibration behavior, and showcase RBAC separation (`/patients` staff workflow vs `/patient-portal` strict summary-only patient view).

---

## 3. Proposed Remediation Options Before Release / Canonical Cutover

Per Stage 5F instructions, **zero code or documentation files outside this report were modified during the read-only audit.** Before finalizing production/canonical release or committing M5, the project lead should review and authorize:

1. **Documentation Sync Batch (Recommended Next):** Update `README.md`, `LOCAL_OPERATIONS_RUNBOOK.md`, `DEVELOPER_HANDOFF_GUIDE.md`, `DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`, `ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`, `WINDOWS_11_DEVELOPER_SETUP.md`, and `PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md` to reflect `V1–V13`, `SPRING_FLYWAY_ENABLED=false`, `:5434` vs `:5435`, `/actuator/health` readiness probe guidance, M5 endpoints/routes, and accurate test counts.
2. **Optional Engineering Hardening (If Production Cutover Targeted):**
   - Configure `management.endpoint.health.group.readiness.include=readinessState,db` in `application.yml`.
   - Add startup/periodic garbage collection for orphaned `attempts/*.npz` staging files of terminal `FAILED` runs.
   - Expose `PATCH /api/v1/admin/tenants/{tenantId}/status` in `GovernanceAdminController`.
3. **Authorized Canonical `:5434` V13 Cutover Gate (Separate Approval Required):** Follow a dedicated V13 cutover runbook with a fresh `pg_dump -Fc` backup of `:5434` (plus external backup copy if available), transient `somnisense_migrator` execution, post-cutover RLS/trigger verification, and `SPRING_FLYWAY_ENABLED=false` runtime verification.

---

## 4. Final M5 Closure Recommendation

- **Recommendation:** **Formally close M5 (`Stages 1–5F`) as `PASS WITH CONDITIONS` for Research Prototype & Academic Demonstration** on the isolated `127.0.0.1:5435` (`V13`) stack.
- **Keep Canonical `:5434` (`V12`) & Production Deployment Gated:** Do **not** cut over canonical `:5434` or authorize production deployment until Documentation Sync (`§3.1`) and Authorized Canonical V13 Cutover Preflight (`§3.3`) are explicitly approved and executed.
