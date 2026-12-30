# SOMNISENSE ADVANCED — Developer Handoff Guide

Welcome to **SOMNISENSE ADVANCED**, a non-clinical, research-oriented multimodal sleep-related respiratory event detection workstation (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`).

---

## 1. System Overview & Architectural Boundaries

SOMNISENSE ADVANCED consists of five isolated tiers coordinating strictly over loopback `127.0.0.1` in local development:

1. **Frontend SPA (`frontend/`, `:5173`):** React 19 + TypeScript + Vite 8 + TanStack Query (`11` navigation items / `12` active routes including `/patients`, `/patient-portal`, `/research`, `/settings`, `/admin`, `/gateway-access`). Communicates strictly via relative paths (`/api/v1/*`, dev `/dev-auth/*`) proxied through Vite to Spring Boot; stores local-dev Bearer tokens in closure memory only (and uses HttpOnly cookies + CSRF `X-XSRF-TOKEN` in BFF OIDC mode).
   - *Key M3–M5 Gateway Endpoints:* `/api/v1/auth/{csrf,me,logout}`, `/api/v1/admin/{users,tenants,assignments,patient-links,...}`, `/api/v1/patients` (`/{patientId}`, `/{patientId}/consent`), `/api/v1/admin/patients/{patientId}/user-links/{userId}`, `/api/v1/patient/{summary,summary/sessions/{sessionId},consent,consent/withdraw}`, `/api/v1/sessions/{sessionId}/{streams,finalize,simulator/playbacks,quality-check,runs}`, and `/api/v1/{models,audit-logs}`.
   - *Patient Portal Invariant:* `/api/v1/patient/**` strictly serves `ROLE_patient` accounts with an `ACTIVE` non-synthetic 1:1 `patient_user_links` record and `GRANTED` `PORTAL_SUMMARY_READ` consent, returning sanitized scalar summaries with `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY` disclosures.
2. **Spring Boot Control Plane (`backend/`, `:8081` local):** Java 25 / Spring Boot 4.2.0 gateway enforcing OIDC PKCE BFF / Bearer JWT auth, RBAC, transaction-local 6-GUC PostgreSQL RLS (`TenantContextJpaTransactionManager`), `AccountLifecycleFilter`, `StreamUploadAuthorizationFilter`, SHA-256 verification, Flyway schema `V1`–`V13`, `FOR UPDATE OF pr SKIP LOCKED` durable queue (`DurableInferenceQueueService`), singleton DB GPU leasing (`GpuResourceLeaseService`), immutable auditing, and fail-closed dispatch (`SOMNISENSE_INFERENCE_ENABLED=false` and `SOMNISENSE_SIMULATOR_ENABLED=false` by default).
3. **Inference Service (`inference_service/`, `:8090`, `--workers 1`):** FastAPI + PyTorch `2.11.0+cu128` wrapping frozen research causal quality (`SQE v1.0.1`), `P6B_Hardened6B_DualPath_PlattCal_v1` inference (`weights_only=True`, `allow_pickle=False`), process-local CUDA serialization (`_CUDA_EXECUTION_LOCK` + `GpuFencingTracker`), `/internal/v1/cuda-status`, atomic `.npz` persistence, and timeline slicing.
4. **Simulator Service (`simulator_service/` + `simulator/`, `:8091`):** ML-free FastAPI service (`create_app()` factory) providing deterministic retrospective (`CONTRACT_A_RETROSPECTIVE`) windowed inspection over finalized recordings using volatile in-memory playback slots.
5. **PostgreSQL 19 (`docker-compose.yml`, `:5434` Canonical `V12` / `:5435` Isolated M5 `V13`):** Canonical container `somnisense-advanced-postgres` (`:5434`, currently frozen at `V12`) and isolated M5 Stage 5 demonstration container `somnisense-stage5-live-postgres` (`:5435`, `V13`, `23` `FORCE RLS` tables), both enforcing `somnisense_migrator` DDL vs `somnisense_app` DML role separation.

---

## 2. Repository Organization

```text
SOMNISENSE_ADVANCED/
├── src/somnisense_advanced/     # Frozen Phase 4A–6B research models, SQE & calibration
├── tests/                       # Research & simulator core pytest suites (207 tests)
├── inference_service/           # Internal AI FastAPI service (:8090, own .venv & uv.lock)
├── simulator/                   # Pure-Python deterministic playback library (somnisense-sim)
├── simulator_service/           # Internal Simulator FastAPI service (:8091, own .venv & uv.lock)
├── backend/                     # Spring Boot gateway, JPA, Flyway V1–V13, Testcontainers tests (28 test classes)
├── frontend/                    # React 19 + TypeScript SPA & Vitest/axe-core suite (18 test files)
├── infra/
│   ├── postgres/init/           # Role bootstrap SQL shell script (fresh volume init)
│   └── keycloak/                # Optional M3-B Keycloak 26.8.2 oidc-test realm & bootstrap script
├── docs/
│   ├── architecture/            # Target architecture specs
│   ├── datasets/                # Phase 3–5 dataset audits
│   ├── engineering/             # Developer setup, ops, security, backup, bundle & M1 specs
│   ├── milestones/              # Milestone reports (frontend/, integration/, platform/)
│   ├── planning/                # Charters & phase roadmaps
│   ├── project-management/      # Documentation placement policy
│   └── research/                # Phase 3–6B scientific validation reports
├── .env.example                 # Portable environment template (zero secrets)
├── docker-compose.yml           # PostgreSQL 19 container definition
├── pyproject.toml & uv.lock     # Root research package & CUDA PyTorch lockfile
└── README.md                    # Top-level entry point
```

---

## 3. Local Setup & Operations References

- Installation: [Windows 11 Developer Setup Guide](./WINDOWS_11_DEVELOPER_SETUP.md)
- Running & Health Checks: [Local Operations Runbook](./LOCAL_OPERATIONS_RUNBOOK.md)
- Secrets, Flags & Boundaries: [Environment and Security Configuration](./ENVIRONMENT_AND_SECURITY_CONFIGURATION.md)
- Model Bundle Verification: [Runtime Bundle Provisioning and Verification Guide](./RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md)
- **Optional OIDC BFF Test Stack:** [Keycloak 26.8.2 Local OIDC Runbook](./KEYCLOAK_LOCAL_OIDC_RUNBOOK.md)
- **M5–M6 Acceptance & Operational Conditions:** [M5 Stage 5F Final Acceptance Report](../milestones/integration/M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md) · [M6 Final Acceptance Report](../milestones/integration/M6_FINAL_ACCEPTANCE_REPORT.md)

---

## 4. Coding, Testing & CI Qualification Conventions

Every non-trivial change must pass all affected regression suites without relaxing assertions or skipping tests:

| Component | Required Verification Commands |
|---|---|
| **Root Research Python** | `.\.venv\Scripts\python.exe -m pytest -q` + `uv lock --check` |
| **Inference Service** | `Push-Location inference_service; uv lock --check; .\.venv\Scripts\python.exe -m pytest -q; Pop-Location` |
| **Simulator Service** | `Push-Location simulator_service; uv lock --check; .\.venv\Scripts\python.exe -m pytest -q; Pop-Location` |
| **Backend (Java 25)** | `Push-Location backend; .\mvnw.cmd test; Pop-Location` *(Docker Desktop must be running for Testcontainers PostgreSQL 19 `V1`–`V13`; `28` Java test classes: `21` unit/M3-C+/M4/M5/M6 classes green (`67/67`) alongside `15` legacy pre-V12 unbound-JDBC/JPA harness failures accepted in M3-C)* |
| **Frontend (TS/React)** | `Push-Location frontend; npm run typecheck; npm run lint; npm test; npm run build; Pop-Location` *(`18` Vitest test files; `@playwright/test` is not in `package.json`—interactive UI E2E uses isolated cached Chromium CDP)* |

- **Scientific Honesty Standard:** Preserve null SpO2 non-interpolation, non-clinical disclaimers (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`), non-normal zero-event cautions, `CALIBRATED_TRAIN_ONLY` framing, and `CONTRACT_A_RETROSPECTIVE` guards (`SCIENCEDB_19070` cross-modal timeline remains excluded).

---

## 5. Git Workflow, Migrations & Preservation Rules

### Git Discipline
- Repository history (`git log -1`) sits at Phase 2 (`cbee2b0`) with M1–M5 deliverables currently uncommitted in the working tree; create scoped feature/fix branches (`git switch -c feat/<topic>` or `fix/<topic>`) when committing or isolating new work.
- Never commit `.env`, raw `.wav`/`.csv`/`.edf` recordings, `.venv/`, `frontend/dist/`, `backend/target/`, `.pkl`/`.joblib` pickles, or credentials. Verify `git diff --cached` before committing.

### Database Migration Rules (`Flyway V14+`)
- **Never edit existing migrations `V1`–`V13`.** All future schema evolution must be strictly additive (`V14__...sql` onward).
- Run normal backend runtimes with `SPRING_FLYWAY_ENABLED=false` against already-migrated databases (`:5434` currently at `V12`, `:5435` at `V13`), and do **not** run M5 runtime against canonical `:5434` until an authorized pre-V13 backup and `somnisense_migrator` V13 cutover are executed.
- Respect existing database immutability, RLS, and fencing triggers (`V1` `reject_audit_mutation`, `V7` finalized recording triggers, `V9` `enforce_prediction_run_lineage_immutability`, `V12` `FORCE RLS` + 6-GUC guards across `21` tables, `V13` non-synthetic `patient_user_links`, append-only `patient_consent_events`, `enforce_prediction_run_worker_fencing`, and `enforce_inference_lease_monotonicity`) as well as `V3` `chk_patients_synthetic_pseudonym_binding`. Always run `.\mvnw.cmd test` against real PostgreSQL 19 Testcontainers after adding a migration.

### Strict Preservation Invariants
Do **not** modify without dedicated research sign-off:
- **SOMNISENSE Basic** (5 separate Docker containers & source directories).
- Frozen research modules (`src/somnisense_advanced/`, Phases 4A–6B, `SQE v1.0.1`).
- Frozen runtime bundle (`P6B_Hardened6B_DualPath_PlattCal_v1`: bundle SHA-256 `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, calibrator SHA-256 `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`).
- Excluded volume **`F:\`** (never access).

---

## 6. Security Responsibilities

- Keep `SOMNISENSE_INFERENCE_ENABLED=false`, `SOMNISENSE_SIMULATOR_ENABLED=false`, and `SPRING_FLYWAY_ENABLED=false` during runtime; enable inference/simulator only via transient per-shell overrides alongside distinct `>= 16`-char tokens (`SOMNISENSE_INTERNAL_SERVICE_TOKEN` != `SOMNISENSE_SIMULATOR_SERVICE_TOKEN`).
- Preserve stateless Bearer JWT boundaries (production OIDC mode refreshes authorities from PostgreSQL, ignoring JWT claims), pre-multipart upload auth (`StreamUploadAuthorizationFilter`), zero browser token persistence (`localStorage`/`sessionStorage`), SHA-256 checks, `weights_only=True`, `allow_pickle=False`, strict 1:1 non-synthetic patient linking, and scalar-only `/api/v1/patient/**` summary projections.
- Treat canonical `:5434` cutover and multi-node production deployment as **gated** until the prerequisites tracked in [`PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md`](./PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md), [`M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md`](../milestones/integration/M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md), and [`M6_FINAL_ACCEPTANCE_REPORT.md`](../milestones/integration/M6_FINAL_ACCEPTANCE_REPORT.md) are completed (pre-V13 backup/cutover on `:5434`, scheduled maintenance execution of the M6-A orphan `attempts/` cleanup CLI, live OIDC BFF validation, and `PATCH /api/v1/admin/tenants/{tenantId}/status`). *(Note: DB-aware `/actuator/health/readiness` was completed in M6-C.)*

---

## 7. Team Responsibility Breakdown (5-Member Ownership Model)

| Ownership Track | Primary Modules & Duties | Gatekeeping Standard |
|---|---|---|
| **Track 1 — Architecture, Security & Database Governance** | System contracts (`ADR-001`), Flyway `V14+` additive migrations, OIDC/RLS hardening (`V10`–`V13`), backup/restore drills, canonical V13 cutover | Enforces fail-closed defaults, `23` `FORCE RLS` tables, immutability triggers, and [`PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md`](./PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md) |
| **Track 2 — Spring Boot Gateway & Control Plane** | `backend/` REST endpoints (`/api/v1/sessions`, `/patients`, `/patient`, `/admin`, `/auth`), RBAC/RLS context, `SKIP LOCKED` queue & GPU lease, FastAPI clients | Maintains `21` post-V12/unit/M6 Java test classes (`67/67` green across `28` total classes) in Maven Testcontainers (`V1`–`V13`) and zero direct FastAPI browser exposure |
| **Track 3 — Inference Service & Research Parity** | `inference_service/` (`:8090`), `uv` CUDA packaging, SQE & P6B bundle integrity (`27` artifacts), `_CUDA_EXECUTION_LOCK` / `/internal/v1/cuda-status` | Preserves `--workers 1` memory caps, zero pickle, and exact OOF/ensemble parity (`5` pytest files) |
| **Track 4 — Virtual Simulator & Ingestion QA** | `simulator/` + `simulator_service/` (`:8091`), deterministic windowing, stream checksums | Preserves ML-free isolation (`1` service test file + core suite), `CONTRACT_A_RETROSPECTIVE`, null SpO2 fidelity |
| **Track 5 — React UI, Accessibility & E2E Qualification** | `frontend/` (`12` routes incl. `/patients`, `/patient-portal`, `/admin`, `/settings`), TanStack Query cache hygiene, SVG timeline honesty, CDP E2E & WCAG 2.2 AA | Enforces `typecheck`/`lint`/`vitest` (`18` test files)/`vite build` and non-clinical research disclosures |

---

## 8. Defect Reporting & Change Submission Workflow

1. **Reproduce Safely:** Capture exact endpoint/component, profile (`local`), sanitized error code/status (`request_id`), and failing minimal test or reproduction command (never attach `.env`, tokens, or raw recordings).
2. **TDD Fix:** Write a failing regression test matching the observed defect, apply the minimal scoped fix, and verify all impacted suites (`pytest`, `mvnw test`, `npm test`/`build`).
3. **Document & Review:** Place any new design specs or milestone reports in the designated `docs/` subdirectory per [Documentation Organization Report](../project-management/DOCUMENTATION_ORGANIZATION_REPORT.md) and request peer review from the owning module track before merging.
