# SOMNISENSE ADVANCED — M2-G1 Reproducibility, Developer Handoff & Multi-User Expansion Readiness Audit

- **Milestone:** `M2-G1` (Read-Only Architectural Audit — Zero Code, Config, DB, or Model Changes)
- **Role:** Principal AI Architect
- **Execution Date:** `2026-12-08`
- **Scope Boundary:** Subscription & billing management is **`DEFERRED / OUT OF CURRENT SCOPE`**; user account lifecycle (activation, suspension, roles, and permissions) remains in scope.
- **Audit Verdict:** **`PASS WITH CONDITIONS`**
  - *Condition Summary:* The M1 baseline is verified intact and trustworthy as a **single-workstation, single-tenant non-clinical research prototype** (`M1-F7`: `PASS WITH CONDITIONS`). Before onboarding external developers (`M2`) or expanding to multi-user/patient-facing workflows (`M3`–`M6`), the system **must** remediate two structural Python/Torch packaging blockers, replace workstation-hardcoded storage/bundle paths, implement real `users` account lifecycle + OIDC `aud` + PostgreSQL RLS isolation, add durable async job infrastructure, and enforce non-breaking `V10+` migrations around M1 immutability triggers.

---

## 1. Executive Summary & Final Verdict

Inspected directly across the repository (`pyproject.toml`, `uv.lock`, `inference_service/`, `simulator_service/`, `backend/`, `frontend/`, `infra/`, `docs/`), runtime environment (`inference_service/.venv`), and live baseline qualification state ([M1_F7_FINAL_SYSTEM_QUALIFICATION_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/integration/M1_F7_FINAL_SYSTEM_QUALIFICATION_REPORT.md)).

- **What holds:** Core single-node M1 capabilities—retrospective dual-stream ingest, causal SQE `v1.0.1` quality audit, frozen `P6B_Hardened6B_DualPath_PlattCal_v1` 4-fold/OOF inference (`weights_only=True`, `allow_pickle=False`), deterministic simulator playback, SHA-256 integrity containment, non-interpolated SpO2 `null` handling, abstention semantics, and `122/122` passing tests—are sound and preserved.
- **Why conditions apply (`PASS WITH CONDITIONS`):**
  1. **Developer Handoff Blocked on Clean Host:** `torch==2.11.0+cu128` is missing from every `pyproject.toml` and `uv.lock`, root [README.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/README.md) stops at Phase 1, `simulator_service` has no isolated `.venv`/`uv.lock`/`README.md`, and `I:\SOMNISENSE_ADVANCED_DATA\` paths are hardcoded across configs.
  2. **Multi-User & Platform Governance Unimplemented:** Zero `users`/`accounts` or `tenants` tables exist (no activation/suspension/permission persistence); OIDC `aud`/PKCE and PostgreSQL RLS remain `Design Specification Only` ([PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md)); `patients` has no self-portal role/endpoints. *(Subscription/billing is `DEFERRED / OUT OF CURRENT SCOPE`.)*
  3. **Concurrency & Hardware Ceilings:** Inference is locked to `SOMNISENSE_INFERENCE_WORKERS=1` with process-local `_ACTIVE_AUDIO_MEMORY_BYTES` (`6,144 MiB`) and `_BUNDLE_CACHE`; Spring Boot has `2` async threads (`queueCapacity: 8`) with zero persistent job recovery (`ORPHANED_BY_RESTART`); `RTX 5050` (`8,151 MiB` VRAM, `7,172 MiB` free) and `23.64 GB` RAM (`3.39–6.19 GB` free) constrain parallel workloads; `CONTRACT_B_STREAMING` is intentionally blocked across all layers.

---

## 2. Verified Current-State Inventory

| Layer | Verified Implementation State | Authoritative Paths |
|---|---|---|
| **Research Core (Frozen)** | Phases 4A–6B causal preprocessing, SQE `v1.0.1`, Dual-Path fusion, Platt JSON calibrators; Python `>=3.12,<3.13` (`catboost`, `numpy`, `scipy`, `scikit-learn`, `soundfile`, `pyedflib`) | [pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/pyproject.toml), [audio_quality_phase6b.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_quality_phase6b.py) |
| **Inference Service (`:8090`)** | FastAPI + Uvicorn (`--workers 1`), `torch 2.11.0+cu128` (`cuda_avail=True`), verified 27-artifact P6B bundle, atomic `.npz` writer/slicer, memory budget tracker (`6,144 MiB`, `144M` samples) | [inference_service/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/pyproject.toml), [inference_service/config.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/config.py), [main.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/main.py), [inference_engine.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/inference_engine.py), [audio_safety.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/audio_safety.py) |
| **Simulator Service (`:8091`)** | FastAPI `create_app()` factory (`no` module-level `app`), volatile in-memory slots (`32` max, `8` per actor, `1800 s` TTL, `10 s` max window), shares `inference_service/.venv` | [simulator_service/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/pyproject.toml), [simulator_service/config.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/config.py), [registry.py](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/somnisense_sim_service/registry.py) |
| **Backend Gateway (`:8081` local / `:8080` prod)** | Spring Boot (`Java 25`), HikariCP (`max=8`), async pool (`core=2, max=2, queue=8, timeout=300 s`), stateless JWT + `@PreAuthorize` + `SessionAccessGuard` + `StreamUploadAuthorizationFilter`, fail-closed service toggles | [application.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application.yml), [application-local.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/application-local.yml), [AppProperties.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/config/AppProperties.java), [InferenceClientConfig.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/config/InferenceClientConfig.java), [SimulatorProperties.java](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/config/SimulatorProperties.java) |
| **PostgreSQL 19 (`:5434`)** | Docker `postgres:19.0-alpine3.23`; roles `somnisense_migrator` (DDL owner) & `somnisense_app` (DML); Flyway `V1`–`V9` (`9` migrations, immutable audit log + finalized session + lineage triggers) | [docker-compose.yml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docker-compose.yml), [01_init_roles.sh](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/infra/postgres/init/01_init_roles.sh), [V1](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V1__initial_core_schema.sql)–[V9](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/resources/db/migration/V9__harden_prediction_run_lineage_immutability.sql) |
| **Frontend (`:5173`)** | React 19 + TypeScript + Vite 8 + TanStack Query; `7` active routes + `2` planned routes (`/research`, `/settings`); in-memory token store; `OIDC_NOT_CONFIGURED` in prod builds | [routes.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/app/routes.tsx), [navigation.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts), [PlannedModulePage.tsx](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/pages/PlannedModulePage.tsx), [types.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/types/api/index.ts) |
| **Preserved Baseline Data** | `4` sessions (`3` unfinalized `ADV_SIM_9001`, `1` finalized `ADV_SIM_9101` `0be985d6-...`), `5` stream assets, `3` QC rows, `3` prediction runs (`08e5f8b3-...` `COMPLETED`), `.npz` `4,504` B (`4614750a...`), `2` backups (`37,186` B & `56,790` B) | Observed via live F7 PostgreSQL & `I:\SOMNISENSE_ADVANCED_DATA\` reconciliation |

---

## 3. Existing Capabilities vs. Missing Capabilities

| Domain | Existing Capability (M1 Verified) | Missing Capability for M2–M6 Platform |
|---|---|---|
| **Developer Setup** | Verified 5-service startup documented fragments in `M1_F1`–`M1_F6` reports; Docker Postgres init script (`01_init_roles.sh`) | Unified quickstart/ops runbook, declarative PyTorch CUDA/CPU lockfile, independent `simulator_service` venv, portable storage/bundle defaults |
| **Identity & Auth** | Stateless HMAC local-dev JWT (`local`), 4 fixed JWT roles (`SOMNISENSE_ROLES`), closure token store | Real OIDC IdP (`aud` + `sub` validator, PKCE/BFF login), `users` account lifecycle (provisioning, activation, suspension, roles, permissions), `patient` role |
| **Tenancy & RLS** | App-layer `@PreAuthorize`, `SessionAccessGuard`, `owner_subject` string matching, DB role split (`migrator`/`app`) | `tenants`/`organizations`, membership roles, JDBC `SET LOCAL` context, PostgreSQL `ENABLE/FORCE ROW LEVEL SECURITY`, `V10+` privilege revokes |
| **Patient & Admin UX** | Auto-created `patients` via `patientPseudonym` (`^ADV_[A-Z]+_[0-9]{4,}$`), backend `PUT/DELETE /assignments` & `GET /audit-logs` | Patient directory/consent/search APIs & UI, Clinician Assignment UI, Admin Console (`/audit-logs`, user activation/suspension, model registry), Patient Portal (`GET /my/sessions`, simplified summary) |
| **Subscription & Billing** | N/A | **`DEFERRED / OUT OF CURRENT SCOPE`** *(Not investigated or designed in M2–M6; technical resource guards remain single-node bounds)* |
| **Execution & Scale** | Single-worker CUDA Uvicorn, Spring `2`-thread executor, `CONTRACT_A_RETROSPECTIVE` retrospective file analysis | Multi-worker/distributed worker queue (outbox + worker heartbeat instead of in-memory `TaskExecutor`), object/S3-compatible storage abstraction, streaming (`CONTRACT_B_STREAMING`) |
| **Frontend Governance Routes** | Static `PlannedModulePage` for `/research` (`/api/v1/models`) and `/settings` (`/api/v1/audit-logs`) | Live Model Registry Explorer (`/research`) and Admin/Settings console (`/settings` scoped cleanly from user prefs) |

---

## 4. Reproducibility Defects & Remediation (Audit Pillars 1–3)

1. **`BLOCKER` — Unpinned / Missing PyTorch in `pyproject.toml` & `uv.lock`:**
   - *Evidence:* `inference_service/.venv` runs `torch 2.11.0+cu128` (`cuda_avail=True`), imported unconditionally in `inference_service/somnisense_inference/main.py:13`, yet neither root [pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/pyproject.toml), [inference_service/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/pyproject.toml), nor their `uv.lock` files declare `torch`. Notice `inference_service/pyproject.toml` also omits direct runtime research deps (`numpy`, `soundfile`, `scipy`, `pandas`, `scikit-learn`), relying silently on root `.venv` injection.
   - *Remediation:* Declare explicit `torch` optional/CUDA index configuration (`[tool.uv.sources]` + CPU/CUDA extras) and explicit runtime dependencies in `inference_service/pyproject.toml` + `uv.lock`; eliminate manual site-packages `.pth` injection.
2. **`BLOCKER` — Windows-Coupled `.pth` Bridge & Shared Simulator Runtime:**
   - *Evidence:* `inference_service/.venv/Lib/site-packages/somnisense_research_bridge.pth` contains `../../..`, `../../../../src`, `../../../../.venv/Lib/site-packages` (Windows venv depth fails on POSIX `lib/python3.12/site-packages`). [simulator_service/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/pyproject.toml) has no `.venv`, no `uv.lock`, and no `README.md`, and `simulator_service/somnisense_sim_service/main.py` lacks a module-level `app` variable (`python -m somnisense_sim_service.main` or `--factory` required).
   - *Remediation:* Package shared core `somnisense-advanced` and `somnisense-sim` cleanly as editable workspace/path dependencies (`uv` workspace or wheel installs), generate `simulator_service/uv.lock` + `README.md`, and document exact startup commands (`uvicorn ...:create_app --factory`).
3. **`BLOCKER` — Root `README.md` Frozen at Phase 1 & Hardcoded `I:\` Workstation Paths:**
   - *Evidence:* [README.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/README.md) documents Phase 1 only (`16 GB` RAM, `TabPFN`, zero M1 services). `.env.example`, `application-local.yml`, `inference_service/config.py:22-23`, and `simulator_service/config.py:22` hardcode `I:\SOMNISENSE_ADVANCED_DATA\...`; `.env.example` omits `SOMNISENSE_RUNTIME_BUNDLES_ROOT`, transient `SOMNISENSE_*_ENABLED` / `SOMNISENSE_*_TOKEN` rules, `:8080` conflict -> `--spring.profiles.active=local` (`:8081`, `-Xmx512m`), `--workers 1`, forward-slash requirement for `.env[.properties]`, health endpoints, and safe shutdown (avoiding `docker compose down -v`).
   - *Remediation:* Add portable defaults/overrides (`SOMNISENSE_RUNTIME_BUNDLES_ROOT`, sample local bootstrap config), document `inference_service/scripts/build_runtime_bundle.py` / bundle verification checklist, and publish an authoritative M2 Developer Handoff Runbook in root `README.md` + `docs/engineering/`.

---

## 5. Multi-User Account Lifecycle, Multi-Patient & Scope Boundaries (Audit Pillars 4, 6, 7, 8)

1. **Identity & Account Lifecycle Absence (`V1`):**
   - `recording_sessions.owner_subject` (`TEXT`) and `session_reviewer_assignments.reviewer_subject` (`TEXT`) store raw JWT subjects with no `users` foreign key, no account status (`ACTIVE`, `SUSPENDED`, `PENDING_ACTIVATION`), no role-assignment history, and no organization/tenant ownership.
2. **Rigid Patient Schema (`V1`, `V3`):**
   - `patients` exposes only `patient_id`, `patient_pseudonym` (`^ADV_[A-Z]+_[0-9]{4,}$`), `cohort_origin` (`CHECK IN ('APSAA_V2','SCIENCEDB_19070','MESA','UCDDB','OSASUD','SYNTHETIC_SIM')`), and `created_at`.
   - Zero API endpoints exist under `/api/v1/patients` or `/api/v1/users`; sessions implicitly auto-create `patients` rows inside `SessionService`.
   - Zero `patient` role exists in `SOMNISENSE_ROLES` (`frontend/src/types/api/index.ts:57-62`) or backend RBAC, blocking patient portal self-service.
   - **Critical Constraint:** `V3` enforces `chk_patients_synthetic_pseudonym_binding` (`(cohort_origin = 'SYNTHETIC_SIM') = (patient_pseudonym ~ '^ADV_SIM_[0-9]{4,}$')`), and `V7` trigger `enforce_finalized_recording_immutability` blocks changing `patient_id` or `owner_subject` on any finalized session.
3. **Placeholder Governance Routes & Role UX Mismatch:**
   - [navigation.ts](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/frontend/src/config/navigation.ts#L123-L149) marks `/research` (`/api/v1/models`) and `/settings` (`/api/v1/audit-logs`) as `availability: 'planned'`. Notably, `/settings` lists all `4` roles in `allowedRoles`, yet `GET /api/v1/audit-logs` strictly requires `hasRole('system_admin')` ([RegistryAndAuditController.java:46-47](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/backend/src/main/java/com/somnisense/advanced/web/RegistryAndAuditController.java#L46-L47)). Similarly, `PUT/DELETE /api/v1/sessions/{id}/assignments` exists in `SessionController.java` with no frontend UI.
4. **Subscription & Billing (`DEFERRED / OUT OF CURRENT SCOPE`):**
   - Per updated platform scope, subscription plans, payment gateways, billing, renewals, and subscription entitlements are **excluded** from M2–M6 analysis and design (`DEFERRED / OUT OF CURRENT SCOPE`). Only ordinary user account lifecycle controls (activation, suspension, roles, and permissions) and existing single-node technical resource limits (`2 GiB` WAV, `144M` samples, `6,144 MiB` audio RAM, `32` sim slots) are tracked.

---

## 6. Security, Tenant-Isolation, Concurrency & Streaming Gaps (Audit Pillars 5 & 9)

1. **Production OIDC & PostgreSQL RLS (`NOT IMPLEMENTED`):**
   - Verified directly against [PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md): zero `aud`/non-blank `sub` validators in `SecurityConfig.java`, frontend prod builds fail closed (`OIDC_NOT_CONFIGURED`), zero `set_config('somnisense.actor_*', ..., true)` JDBC propagation, zero `ROW LEVEL SECURITY` / `CREATE POLICY` statements across `V1`–`V9`, and `V2`/`V4` still allow `somnisense_app` `DELETE` on `predicted_event_intervals` and `INSERT`/`UPDATE` on `model_versions`, `stream_assets`, and `signal_quality_assessments`.
2. **Defense-in-Depth Minor Gaps:**
   - `inference_service/config.py` does not reject non-loopback `host` in `validate_startup()` (unlike `simulator_service`); no Spring startup check ensures `SOMNISENSE_INTERNAL_SERVICE_TOKEN != SOMNISENSE_SIMULATOR_SERVICE_TOKEN`; `LocalFilesystemBlobStorageAdapter.java` checks `Files.isSymbolicLink` while Windows NTFS junctions require extra care (`_is_link_or_junction` exists on Python side); `FastApiSimulatorClient` exposes upstream `INVALID_INTERNAL_TOKEN` on `401` (`FastApiInferenceClient` masks to `INFERENCE_AUTH_FAILED`).
3. **Concurrency, Memory, Worker & Volatile State Bottlenecks:**
   - **Inference (`:8090`):** Locked to `--workers 1` because `_ACTIVE_AUDIO_MEMORY_BYTES` (`6,144 MiB`), `_ACTIVE_AUDIO_JOBS` (`audio_safety.py`), and `_BUNDLE_CACHE` (`inference_engine.py`) live in per-process RAM. Adding workers naively multiplies RAM/VRAM bundle copies and breaks the host memory guard (`23.64 GB` RAM, `RTX 5050` `8,151 MiB` VRAM).
   - **Backend Async (`InferenceClientConfig.java`):** `core=2, max=2, queue=8, timeout=300 s` lives inside Spring Boot JVM heap; server restarts orphan active runs (`ORPHANED_BY_RESTART`), preventing clean horizontal API scaling or long-queue fairness across tenants.
   - **Simulator (`:8091`):** Volatile per-process `dict` (`32` total slots, `8` per actor); process restart drops slots (`404 PLAYBACK_INSTANCE_NOT_FOUND`), unsuitable for multi-replica gateways without shared state or sticky routing.
   - **Streaming (`CONTRACT_B_STREAMING`):** Intentionally rejected in `V1` runtime gates, `RecordingFinalizationService`, `SimulatorOrchestrationService`, `simulator/config.py`, and `inference_engine.py` — supporting live streaming requires separate ingestion/ring-buffer/online-QC/recalibration milestones beyond M1's retrospective research contract.

---

## 7. Recommended Target Architecture & Safe Migration Strategy (Audit Pillar 10)

### Target Multi-User Platform Architecture (Built Around Frozen M1 Core)
- **Gateway & Auth Tier:** Spring Boot stateless JWT resource server with `DelegatingOAuth2TokenValidator<Jwt>` (`iss`, `aud`, `sub`), user-status enforcement (`ACTIVE` vs `SUSPENDED`), and OIDC PKCE frontend adapter (keeping `local` dev JWT isolated strictly behind `@Profile("local")`), exposing `/api/v1/{users,tenants,patients,admin}` alongside frozen `/api/v1/{sessions,models,audit-logs}`. *(Subscription/billing services remain `DEFERRED / OUT OF CURRENT SCOPE`.)*
- **Database & RLS Tier (`V10+` Additive Only):**
  - Introduce `tenants`, `users` (subject, status `ACTIVE`/`SUSPENDED`, lifecycle timestamps), `user_roles` / `tenant_memberships`, and `patient_links` (mapping `patients` to owning `tenant_id` and optional `patient_user_id`).
  - Bind HikariCP transaction-local `SET LOCAL somnisense.actor_subject`, `somnisense.actor_roles`, `somnisense.tenant_id`, and dedicated `'system_worker'` identity; enable `ENABLE` / `FORCE ROW LEVEL SECURITY` + `V10+` `REVOKE` hardening per `PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md`.
- **Execution & Storage Tier:** Decouple run scheduling via a transactional **PostgreSQL `prediction_runs` outbox / worker-claim loop** (`FOR UPDATE SKIP LOCKED`) so API nodes can scale statelessly while a resource-aware GPU inference worker lease honors host VRAM/RAM limits (`1` active heavy CUDA job per `8 GB` GPU). Keep `LocalFilesystemBlobStorageAdapter` behind its `BlobStoragePort` interface so S3/MinIO object storage can be swapped cleanly later.
- **Preservation Invariants:**
  - Never alter `V1`–`V9` SQL files, `SOMNISENSE Basic`, Phases 4A–6B, SQE `v1.0.1`, `P6B_Hardened6B_DualPath_PlattCal_v1`, or M1 baseline rows (`ADV_SIM_9001`, `ADV_SIM_9101` `0be985d6-...`, QC `860a0496-...`, run `08e5f8b3-...`, `.npz` `4614750a...`).
  - Backfill existing M1 rows into a seeded `default_research_tenant` using **new additive join/context tables** (`session_tenant_map` or nullable/defaulted metadata that never executes `UPDATE` on immutable columns of finalized `recording_sessions` rows guarded by `V7` `trg_recording_sessions_immutable_finalized` or terminal `prediction_runs` guarded by `V9`).
  - Preserve `chk_patients_synthetic_pseudonym_binding` (`SYNTHETIC_SIM` <-> `ADV_SIM_*`) identically; introduce any new clinical-trial/portal patient cohorts explicitly rather than weakening synthetic constraints.

---

## 8. Proposed M2–M6 Milestone Breakdown & Explicit Implementation Order

*(Subscription and billing management is `DEFERRED / OUT OF CURRENT SCOPE` across M2–M6.)*

| Milestone | Scope & Deliverables | Dependencies & Risks | Exit / Acceptance Criteria |
|---|---|---|---|
| **M2 — Reproducibility, Developer Handoff & Governance UI** | Pin `torch` + deps in `pyproject.toml`/`uv.lock`; isolate `simulator_service` venv/docs; portable `.env.example` (`RUNTIME_BUNDLES_ROOT`, portable storage override); unified root `README.md` runbook; minor hardening (`inference_service` loopback check, distinct-token startup assertion, `FastApiSimulatorClient` `401` mask); wire real `/research` (`/models`), admin `/audit-logs` view, & `assignments` UI | **Dep:** M1-F7 baseline. **Risk:** Breaking CUDA env or Windows symlink/backslash `.env` parsing | Clean-checkout developer brings up all 5 services from `README.md` alone (`uv sync`, `.\mvnw.cmd test`, `npm test`, live health UP, `0` hardcoded `I:\` requirements) |
| **M3 — User Account Lifecycle, OIDC & PostgreSQL RLS** | Additive `V10+` schema (`tenants`, `users` with `ACTIVE`/`SUSPENDED` lifecycle & role grants, `tenant_memberships`, immutable-safe backfill for `ADV_SIM_*`), OIDC `aud` + `sub` validator, OIDC PKCE frontend flow, JDBC `SET LOCAL` propagation, PostgreSQL `ENABLE/FORCE ROW LEVEL SECURITY` + `V10+` `REVOKE`s | **Dep:** M2. **Risk:** `V7`/`V9` trigger conflicts on backfill; HikariCP context bleed (`is_local=true` mandatory); test IdP JWK fixtures | Adversarial tests pass: suspended users blocked (`403`/`401`), cross-tenant `0` rows via SQL & API, `401` on wrong `aud`/blank `sub`, `local` dev JWT unbuildable in `prod`, `ADV_SIM_9101` passes unchanged |
| **M4 — Admin Governance, User Management & Audit Operations** | `/api/v1/users` & Admin Dashboard UI for ordinary account provisioning, activation/suspension, role/permission assignment, reviewer delegation oversight, and filterable `audit_logs` governance (`/settings` cleanly split between admin controls and user profile) | **Dep:** M3 identity & RLS. **Risk:** Privilege escalation (e.g., non-admin role modification); self-lockout of last `system_admin` | Role/status changes take effect deterministically on subsequent requests and emit immutable `audit_logs` entries; strict protection against self-escalation or last-admin suspension |
| **M5 — Patient Registry, Clinical Portal & Durable Job Queue** | `V11+` patient consent/directory & `patient_user_id` linking, `/api/v1/patients` API + Patient Registry & Patient Portal UI (`patient` role with simplified non-clinical summaries + strict `NOT clinical diagnosis` banners), durable DB outbox worker claim (`FOR UPDATE SKIP LOCKED`) + VRAM-aware single-GPU lease | **Dep:** M3–M4. **Risk:** PHI/pseudonym boundary leaks; GPU OOM if >1 concurrent job runs without DB/worker lease | `patient` role sees strictly own linked summaries (zero raw `/simulator` or unconsented tenant data); API restart resumes `QUEUED` runs cleanly without `ORPHANED_BY_RESTART` loss |
| **M6 — Multi-Node Storage, Simulator Resilience & Optional Streaming R&D** | Object-store `BlobStoragePort` adapter (S3/MinIO), shared/sticky simulator routing or external slot store, observability metrics; *optional separate R&D track* for `CONTRACT_B_STREAMING` (online QC, edge buffering, clinical validation study before relaxing non-clinical block) | **Dep:** M5; formal research ethics/calibration gate before any `CONTRACT_B` or clinical claim | Load/soak tests pass across multiple stateless backend replicas; `CONTRACT_A_RETROSPECTIVE` integrity 100% preserved |

**Explicit Implementation Order:** **`M2` -> `M3` -> `M4` -> `M5` -> `M6`** *(Never invert `M3` before `M4`/`M5`, because admin account governance and patient portals require verified DB-level RLS, account-status checks, and OIDC `aud` isolation first).*

---

## 9. Acceptance Gate Check Before Entering M2 Implementation

1. Re-confirm `M1-F7` backup (`somnisense_advanced_pre_m1_f7_20261208_133305.dump`) remains intact before any `V10+` or dependency changes.
2. Treat `SOMNISENSE Basic` (`5` containers), Phases 4A–6B, `P6B_Hardened6B_DualPath_PlattCal_v1`, `V1`–`V9` migrations, and existing M1 Postgres records as read-only invariants across every M2–M6 PR.
