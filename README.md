# SOMNISENSE ADVANCED

**Quality-Aware Multimodal Sleep-Related Respiratory Event Detection Research Framework**

[![Platform](https://img.shields.io/badge/Platform-Java%2025%20%7C%20Spring%20Boot%204.2.0-1f6feb.svg)](#technology-stack)
[![AI Runtime](https://img.shields.io/badge/AI%20Runtime-Python%203.12%20%7C%20FastAPI%20%7C%20PyTorch%202.11-0e8a16.svg)](#aiml-multimodal-fusion--calibration)
[![Database](https://img.shields.io/badge/PostgreSQL%2019-Flyway%20V1--V25%20%7C%2029%20FORCE%20RLS-336791.svg)](#security--reliability-architecture)
[![Baseline](https://img.shields.io/badge/Historical%20P2--QF%20(V1--V14)-PASS%20WITH%20CONDITIONS-f59e0b.svg)](#current-project-status)
[![Scope](https://img.shields.io/badge/Scope-Non--Clinical%20Research%20Prototype-b91c1c.svg)](#non-clinical-research-disclaimer)

---

## Non-Clinical Research Disclaimer

> **NON-CLINICAL RESEARCH PROTOTYPE (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`)**  
> SOMNISENSE ADVANCED is an academic software research prototype developed solely for retrospective signal-processing and machine-learning evaluation (`CONTRACT_A_RETROSPECTIVE`, `CALIBRATED_TRAIN_ONLY`). It is **not** a medical device and is **not** cleared for clinical diagnosis, patient screening, real-time monitoring, physiological alerting, or treatment decisions. All outputs, calibrated event probabilities, and participant-facing summaries are strictly informational and non-diagnostic.

---

## Overview & Problem Statement

Automated overnight respiratory event detection from ambient audio and peripheral oxygen saturation (SpO₂) frequently degrades under real-world recording artifacts: background noise, microphone clipping, motion dropouts, and unsynchronized streams. Standard single-modality models either trigger excessive false alarms on degraded windows or mask missing data through acausal interpolation, overstating performance while hiding uncertainty.

**SOMNISENSE ADVANCED** addresses these limitations through a fail-closed, security-isolated research architecture:

1. **Causal Dual-Modality Fusion:** Pairs 4,000 Hz PCM16 respiratory audio with 1 Hz SpO₂ without interpolation or future lookahead.
2. **Trailing Signal Quality Gating (`SQE v1.0.1`):** Evaluates 24 trailing quality indicators across 1s, 30s, 60s, and 120s windows (`phase6b_qc_24_v1`) to enforce calibrated abstention on corrupted intervals (`R6` / `R7`).
3. **Tenant-Isolated & Auditable Execution:** Enforces PostgreSQL 19 Row-Level Security (`FORCE RLS`) across 29 tables, single-GPU worker lease fencing, SHA-256 verified model bundles, and immutable artifact promotion before any inference result is queryable.

### Project Scope: Software Minor Project vs. Planned Hardware Capstone

- **Current Repository Baseline (Minor Project — Software Only):** Includes the Spring Boot backend API and OIDC BFF gateway (`backend/`), React 19 + TypeScript web application (`frontend/`), shared Python DSP/model package (`src/somnisense_advanced/`), FastAPI CUDA/CPU inference service (`inference_service/`), PostgreSQL 19 RLS and durable queue schema (`V1`–`V25`), automated tests (`tests/`), bootstrap and local runtime scripts (`scripts/`), infrastructure templates (`infra/`), CI workflows (`.github/workflows/`), optional playback simulator modules (`simulator/`, `simulator_service/`, disabled by default and **not** required for Release 1), and included project documentation (`docs/`, `_project_spec/`).
- **Externally Provisioned Runtime Assets (Not in Git):** Frozen P6B model weights (`data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/`), localized research artifacts (`data/research_artifacts/`), localized datasets (`data/datasets/`), runtime databases/storage/logs, and secrets (`.env`) are excluded from Git (`/data/` is git-ignored). The source repository alone does not contain all runtime assets and is **not** immediately runnable from a fresh clone without external asset provisioning and local environment setup.
- **Future Capstone Extensions (*Planned*):** Live embedded acoustic/SpO₂ hardware acquisition, hardware-in-the-loop edge streaming (`CONTRACT_B`), and multi-instance high-availability clustering remain **planned future work** and are not implemented in the current software prototype.

---

## Key Capabilities

- **Multi-Tenant Identity, OIDC BFF & Governance (`M3-A` – `M4`):**
  - Keycloak OIDC Authorization Code + PKCE (`S256`) Backend-for-Frontend integration via Spring Session JDBC (`OidcBffConfiguration`), alongside strict `@Profile("local")` development authentication (`LocalDevAuthController`) that fails closed outside local development.
  - Per-transaction PostgreSQL GUC binding (`TenantContextJpaTransactionManager`), account lifecycle enforcement (`AccountLifecycleFilter`: `PENDING_ACTIVATION`, `ACTIVE`, `SUSPENDED`), tenant switching (`X-Tenant-ID`), reviewer delegation, and escape-safe filterable audit logs.
- **Patient Registry & Privacy-Preserving Portal (`M5`):**
  - Tenant-scoped pseudonymous patient registry (`PatientController`), admin-managed 1:1 patient-user links (excluding synthetic patients), and append-only `PORTAL_SUMMARY_READ` consent grant/withdrawal events (`patient_consent_events`).
  - Narrow, sanitized non-clinical participant summaries (`PatientPortalController`) preventing access to base clinical tables, raw audio/SpO₂ streams, or internal diagnostic fields.
- **Durable Queue, Single-GPU Lease & Fail-Closed Recovery (`M5`, `M6`, `P2`):**
  - Tenant-by-tenant `FOR UPDATE SKIP LOCKED` job claiming, singleton PostgreSQL GPU lease (`primary_cuda_gpu`) with monotonic `fencing_generation`, and single-worker Python CUDA admission mutex + `6,144 MiB` audio memory lease (`--workers 1`).
  - Attempt-scoped staging with atomic `/published/` artifact promotion (`P0 NEW-5`), tenant-level queue dispatch coalescing (`TenantDrainSlot`, `P0 NEW-9`), heartbeat resilience distinguishing uncertain DB outages from authoritative lease loss (`P2-QD`), startup recovery gating readiness via `ReadinessState.REFUSING_TRAFFIC`, and pure backoff retry classification (`InferenceRetryPolicy`, `V14` `next_attempt_at`).
  - **Current Runtime Retry Flag:** `PredictionRunEntity.maxAttempts` remains **`1`** by default; runtime automatic retries remain disabled until explicitly enabled in an authorized cutover.

---

## System Architecture

```mermaid
flowchart LR
    UI["Web Application\n(frontend/ — React 19 / TypeScript)"] -->|"HTTPS / Cookie Session or Bearer JWT"| API["Spring Boot 4.2.0 Gateway & Worker\n(backend/ :8081 local | :8080 prod)"]
    API -->|"OIDC PKCE S256 (Optional)"| IDP["External Identity Provider\n(Keycloak OIDC — PKCE BFF Supported)"]
    API -->|"SQL + 6 Transaction GUCs (somnisense_app)"| PG["PostgreSQL 19\n(Flyway V1-V25 | 29 FORCE RLS Tables)"]
    API -->|"Atomic /published/ Promotion"| STORE["Local Artifact & Stream Storage\n(SOMNISENSE_STORAGE_ROOT)"]
    API -->|"X-Internal-Service-Token (Loopback / HTTPS)"| INF["FastAPI Inference Service\n(inference_service/ + src/somnisense_advanced/ :8090 | --workers 1)"]
    INF -->|"Lazy Manifest + SHA-256 Verify"| BUNDLE["Externally Provisioned Model Bundle\n(data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1)"]
    API -.->|"Optional / Disabled by Default"| SIM["Optional Playback Simulator\n(simulator/ & simulator_service/ :8091)"]
```

### Repository Layout

The table below reflects the approved repository baseline indexed in [`GITHUB_PUBLICATION_MANIFEST.json`](docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json) (excluding git-ignored `/data/`, local runtime state, and local backups/staging).

| Path | Role & Contents |
|---|---|
| [`backend/`](backend/) | Java 25 / Spring Boot 4.2.0 gateway, REST controllers, Spring Security BFF/JWT filters, JPA entities, `V1`–`V25` Flyway SQL migrations, durable queue/GPU lease orchestration, and Maven test suites. |
| [`frontend/`](frontend/) | React 19 + TypeScript + Vite web application, TanStack Query data layer, role-scoped workspaces, Vitest suites, and `package-lock.json`. |
| [`src/somnisense_advanced/`](src/somnisense_advanced/) | Core Python DSP, causal audio/physiological feature extraction, quality gating (`SQE v1.0.1`), calibration, path resolution (`paths.py`), and dual-path fusion model package used by `inference_service/`. |
| [`inference_service/`](inference_service/) | Isolated Python 3.12 FastAPI inference service (`--workers 1`), bundle integrity verifier, causal `SQE v1.0.1` quality audit wrapper, CUDA/CPU inference engine, `uv.lock`, and pytest suites. |
| [`simulator/`](simulator/) & [`simulator_service/`](simulator_service/) | Optional playback simulator library and FastAPI wrapper (`uv.lock`). **Disabled by default and not required for Release 1**; no simulator development scope is implied. |
| [`scripts/`](scripts/) | PowerShell bootstrap scripts (`scripts/bootstrap/`: `check-prerequisites.ps1`, `setup-project.ps1`, `verify-dependencies.ps1`) and runtime lifecycle utilities (`scripts/runtime/`: `start-local.ps1`, `stop-local.ps1`, `status-local.ps1`, `reset-uat.ps1`, `check-storage-integrity.ps1`, `check-project-independence.ps1`, `RuntimeCommon.psm1`). |
| [`infra/`](infra/) | Keycloak OIDC test-realm bootstrap (`infra/keycloak/`) and PostgreSQL role/first-admin initialization scripts (`infra/postgres/`). |
| [`tests/`](tests/) | Python data/phase/CI verification suites, runtime script tests (`RuntimeScripts.Tests.ps1`), and optional simulator tests. |
| [`.github/workflows/`](.github/workflows/) | GitHub Actions verification workflows (`p2-qf-verification.yml`, `p2-qe-verification.yml`, and P0/P1/P2 stage workflows) on Ubuntu PostgreSQL 19 (Testcontainers) and Windows. |
| [`docs/`](docs/) | Architecture baseline, database schema reference, engineering/independence/publication reports, security/QA documentation, and research guides (`docs/research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md`). |
| [`_project_spec/`](_project_spec/) | Included Phase 0 handoff specification archive and Phase 1 engineering execution plan. |
| Root configuration | `.env.example`, `.gitattributes`, `.gitignore`, `.python-version`, `docker-compose.yml`, `pyproject.toml`, `uv.lock`, `AGENTS.md`, `AUDIT_REPORT.md`, and `README.md`. |

---

## Technology Stack

| Layer | Technologies & Verified Versions | Source |
|---|---|---|
| **Backend Gateway & Worker** | Java 25, Spring Boot `4.2.0`, Spring Security (OAuth2 Resource Server & Client, Spring Session JDBC), Spring Data JPA / Hibernate, Flyway PostgreSQL, springdoc-openapi `3.2.1` | [`backend/pom.xml`](backend/pom.xml) |
| **Database & Isolation** | PostgreSQL `19` (`V1`–`V25` Flyway migrations, 29 `FORCE RLS` tables, `FOR UPDATE SKIP LOCKED`, advisory/lease fencing) | [`backend/src/main/resources/db/migration/`](backend/src/main/resources/db/migration/) |
| **Inference Microservice & Base Python** | Python `>=3.12,<3.13`, FastAPI (`>=0.115.0,<1.0.0`), Uvicorn (`>=0.32.0`), Pydantic (`>=2.9.0`), `httpx` (`>=0.27.0`), PyTorch `2.11.0` (`cu128` on Win/Linux, `cpu` on macOS), NumPy `>=2.0`, SciPy `>=1.14`, Pandas `>=2.2`, `pyedflib`, `soundfile`, `lxml`, `defusedxml` | [`inference_service/pyproject.toml`](inference_service/pyproject.toml), [`pyproject.toml`](pyproject.toml) |
| **Frontend Web App** | React `19`, TypeScript, Vite, TanStack Query, Vitest | [`frontend/package.json`](frontend/package.json) |
| **Core Python DSP & Models** | Python `>=3.12,<3.13` shared library (`src/somnisense_advanced/`): causal audio/SpO₂ features, `SQE v1.0.1`, calibration, dual-path fusion | [`pyproject.toml`](pyproject.toml), [`src/somnisense_advanced/`](src/somnisense_advanced/) |
| **Optional Playback Simulator *(Not Required for Release 1)*** | Volatile Python playback library and FastAPI wrapper (disabled by default; not part of Release 1 runtime requirements) | [`simulator/`](simulator/), [`simulator_service/`](simulator_service/) |
| **Externally Provisioned Runtime Assets *(Not in Git)*** | Frozen `P6B_Hardened6B_DualPath_PlattCal_v1` weights, `ASSET_MANIFEST_SHA256.json`, `DATASET_MANIFEST.json`, localized research artifacts/datasets under git-ignored `./data/` | See [Model and Dataset Provisioning](#model-and-dataset-provisioning) |

---

## End-to-End Platform Workflow

1. **Session & Dual-Stream Intake:** Authenticated `researcher_analyst` creates a tenant-scoped session (`POST /api/v1/sessions`), uploads a 4,000 Hz PCM16 WAV audio stream and 1 Hz SpO₂ CSV (`PUT /api/v1/sessions/{sessionId}/streams/{streamKind}`), and finalizes the session (`POST /api/v1/sessions/{sessionId}/finalize`).
2. **Causal Quality Audit (`SQE v1.0.1`):** Backend calls `POST /internal/v1/quality-audit` on `inference_service` (`POST /api/v1/sessions/{sessionId}/quality-check`) to compute causal window eligibility (`phase6b_qc_24_v1`) before inference.
3. **Durable Queuing & Coalesced Dispatch:** `POST /api/v1/sessions/{sessionId}/runs` inserts a `QUEUED` `prediction_runs` row and signals per-tenant coalescing (`TenantDrainSlot`).
4. **Fenced Execution & Atomic Publication:** Worker claims the eligible run via `SKIP LOCKED`, acquires the singleton `primary_cuda_gpu` PostgreSQL lease, executes `POST /internal/v1/infer` (`--workers 1`), stages outputs under attempt-specific paths, validates SHA-256 checksums, atomically promotes artifacts into immutable `/published/` storage, and persists calibrated predictions and events inside the same commit lifecycle.
5. **Participant Consent & Sanitized Summaries:** Authorized administrators create patient-user links (`PUT /api/v1/admin/patients/{patientId}/user-links/{userId}`); linked participants manage their `PORTAL_SUMMARY_READ` consent (`POST /api/v1/patient/consent/withdraw`) and view strictly filtered, non-clinical summaries (`GET /api/v1/patient/summary`, `GET /api/v1/patient/summary/sessions/{sessionId}`).

---

## AI/ML Multimodal Fusion & Calibration

| Attribute | Verified Baseline (`P6B_Hardened6B_DualPath_PlattCal_v1`) |
|---|---|
| **Causality Contract** | `CONTRACT_A_RETROSPECTIVE` (strictly causal trailing windows; no non-causal lookahead; missing SpO₂ preserved without interpolation) |
| **Evaluation Cohort** | APSAA v2.0 retrospective sleep cohort (`N = 31` subjects, `4 / 31` meeting `<= 10/hr` false-alarm attainment per [`P0_MASTER_RISK_REGISTER.md`](docs/milestones/integration/P0_MASTER_RISK_REGISTER.md)); `SCIENCEDB_19070` excluded from cross-modal timeline inference |
| **Signal Quality Gate** | `SQE v1.0.1` (`phase6b_qc_24_v1`): 24 causal trailing QC features across 1s, 30s, 60s, and 120s horizons (`R6` / `R7` gating) |
| **Model & Calibration** | Bounded quality-aware dual-path fusion architecture with out-of-fold Platt scaling (`CALIBRATED_TRAIN_ONLY`); documentation and dataset demonstration guidance live in [`docs/research/`](docs/research/), while binary `experiment_outputs/` and non-private `manifests/` are externally provisioned under git-ignored `./data/research_artifacts/` |
| **Bundle Security** | `bundle_manifest.json` + 27-file SHA-256 integrity verification (28 files total) run lazily on `/internal/v1/health` & `/internal/v1/readiness` (cached) and prior to `/internal/v1/infer` (`weights_only=true`, `allow_pickle=false`) |

---

## Model and Dataset Provisioning

The source repository alone does **not** contain all runtime assets required to run live inference or pass dependency checks on a fresh clone (`/data/` is git-ignored):

- **`P6B_Hardened6B_DualPath_PlattCal_v1` (distributed separately):** Frozen model weights and bundle files are **not** committed to Git. Provision the release archive externally into `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/` (configured via `SOMNISENSE_RUNTIME_BUNDLES_ROOT`).
- **`ASSET_MANIFEST_SHA256.json`:** Distributed alongside the external P6B release asset at `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/ASSET_MANIFEST_SHA256.json` for per-file SHA-256 integrity and `weights_only=True` verification.
- **`DATASET_MANIFEST.json` and documented dataset assets:** Expected at `data/datasets/DATASET_MANIFEST.json` for externally licensed provisioning (e.g., `UCDDB` pilot under `ODC-By v1.0`, `OSASUD` non-pickle NPZ under `CC0`). Large or restricted upstream archives (`ScienceDB_19070.zip`, `APSAA.zip`, `dataset_OSAS.pickle`) and private pseudonym maps (`*_PRIVATE.json`) are **never** committed to Git.
- **Fresh-clone verification note:** `scripts/bootstrap/verify-dependencies.ps1` cannot pass on a fresh clone until these external assets are provisioned locally. See [`GITHUB_ARTIFACT_PROVISIONING_GUIDE.md`](docs/engineering/independence/GITHUB_ARTIFACT_PROVISIONING_GUIDE.md) and [`GITHUB_PUBLICATION_MANIFEST.json`](docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json) for full provisioning details.

---

## Security & Reliability Architecture

- **PostgreSQL 19 Row-Level Security (`V12`–`V25`):** All `29` application tables enable `FORCE ROW LEVEL SECURITY` with fail-closed `TenantContextJpaTransactionManager` transaction-local GUC binding; the application runtime role (`somnisense_app`) is least-privilege and non-superuser, separate from schema migration ownership (`somnisense_migrator`).
- **Database Startup Safety (`P1`):** `DatabaseStartupSafetyValidator` aborts startup prior to singleton initialization if `local` and `prod` profiles co-activate, if Flyway is enabled on protected local integration targets, or if runtime startup targets a protected canonical database port.
- **Filesystem & Path Hardening:** `LocalFilesystemBlobStorageAdapter` and Python storage handlers enforce `Path` containment and reject traversal (`..`), URI schemes, symlinks, NTFS junctions, and reparse points across Windows and Linux (`SecurityConfigFailClosedTest`, `FilesystemBlobStorageContractTest`).
- **P2 Reliability Programme Controls:**
  - `P1`: Startup datasource/Flyway validation and portable filesystem resolution.
  - `P2-QB`: Pure `InferenceRetryPolicy` (max `3` attempts, full-jitter exponential backoff `2s` base / `30s` cap; retries eligible for `BEFORE_DISPATCH` transient failures plus explicit `503 CUDA_INFERENCE_BUSY` / `503 AUDIO_CONCURRENCY_BUDGET_EXHAUSTED` contention, while unknown mid-inference read timeouts remain non-retryable `AMBIGUOUS`).
  - `P2-QC` & `V14`: Additive `next_attempt_at` column (`V14__durable_retry_scheduling.sql`) separating retry eligibility from worker lease expiry (`lease_expires_at`), paired with worker crash recovery checks.
  - `P2-QD`: Lease heartbeat resilience retaining execution continuity on brief transient DB errors while aborting immediately on confirmed lease loss (`fencing_generation` mismatch), plus `ReadinessState.REFUSING_TRAFFIC` on startup recovery failure.
  - `P0 NEW-9`: Per-tenant `TenantDrainSlot` dispatch coalescing keeping bounded executors free of duplicate drain storms (`EXECUTOR_QUEUE_FULL` avoided on saturated dispatch).
- **Important Residual Governance Guardrail:** `PredictionRunEntity.maxAttempts` defaults to **`1`** on this branch; automated multi-attempt retries are tested at policy/integration level and remain disabled at runtime until authorized. Canonical database migration cutovers (`V13`/`V14`) also remain separately gated.

---

## Portable Quickstart & Local Development

### 1. Prerequisites

- **Java 25** (Eclipse Temurin JDK 25) and Maven Wrapper (`backend/mvnw` / `backend/mvnw.cmd`)
- **Python 3.12** and [`uv`](https://docs.astral.sh/uv/)
- **PostgreSQL 19** (dedicated local integration instance migrated to `V25` via `somnisense_migrator` prior to app startup)
- **Externally Provisioned Assets (for Live Inference & Full Verification):** `src/somnisense_advanced/` is included in this repository. However, the frozen P6B runtime bundle (`./data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/` with `ASSET_MANIFEST_SHA256.json`) and documented dataset assets (`./data/datasets/DATASET_MANIFEST.json`) must be provisioned externally before live inference or `scripts/bootstrap/verify-dependencies.ps1` can pass.

### 2. Configure Portable Environment Variables

Copy `.env.example` to a git-ignored `.env` file and provide isolated local PostgreSQL credentials using forward slashes (`/`):

```bash
cp .env.example .env
```

Keep fail-closed defaults in `.env` at rest:
- `SPRING_FLYWAY_ENABLED=false`
- `SOMNISENSE_INFERENCE_ENABLED=false`
- `SOMNISENSE_DATASETS_ROOT=./data/datasets`
- `SOMNISENSE_RESEARCH_ARTIFACTS_ROOT=./data/research_artifacts`
- `SOMNISENSE_STORAGE_ROOT=./data/local_runtime/app_storage`
- `SOMNISENSE_RUNTIME_BUNDLES_ROOT=./data/runtime_bundles`

> **Never commit `.env`, database passwords, JWT signing keys, or `X-Internal-Service-Token` values.** Internal tokens (`>= 16` chars) must be generated ephemerally in your current shell session rather than stored on disk.

### 3. Run the Inference Service (`127.0.0.1:8090`, `--workers 1`, Requires Provisioned Bundle)

`src/somnisense_advanced/` is included in the repository. Once the Python `.venv` is synced and the external P6B runtime bundle is provisioned under `SOMNISENSE_RUNTIME_BUNDLES_ROOT`:

```bash
cd inference_service
uv sync
```

Export an ephemeral token in your shell (`SOMNISENSE_INTERNAL_SERVICE_TOKEN`), set `SOMNISENSE_STORAGE_ROOT` and `SOMNISENSE_RUNTIME_BUNDLES_ROOT` if not using defaults, and start **strictly single-worker**:

```bash
uv run python -m uvicorn somnisense_inference.main:app --host 127.0.0.1 --port 8090 --workers 1
```

### 4. Run the Spring Boot API Gateway (`127.0.0.1:8081` Local Profile)

From `backend/` (with PostgreSQL migrated and `SPRING_FLYWAY_ENABLED=false`):

```powershell
# Windows PowerShell
cd backend
.\mvnw.cmd --batch-mode clean test-compile
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

```bash
# Linux / macOS
cd backend
./mvnw --batch-mode clean test-compile
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

When the inference service is healthy, export `SOMNISENSE_INFERENCE_ENABLED=true` and the matching transient `SOMNISENSE_INTERNAL_SERVICE_TOKEN` in the backend shell environment to enable quality-check and inference routes.

For full local startup order, fail-closed security flags, and Windows 11 development details, see [`ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`](docs/engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md), [`LOCAL_OPERATIONS_RUNBOOK.md`](docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md), and [`WINDOWS_11_DEVELOPER_SETUP.md`](docs/engineering/WINDOWS_11_DEVELOPER_SETUP.md).

---

## Testing & CI Verification Matrix

The table below preserves the **historical `P2-QF` CI verification results** recorded in [`.github/workflows/p2-qf-verification.yml`](.github/workflows/p2-qf-verification.yml) and [`P2_QF_FINAL_REGRESSION_AND_ACCEPTANCE_REPORT.md`](docs/quality_assurance/P2_QF_FINAL_REGRESSION_AND_ACCEPTANCE_REPORT.md). Those figures apply to the **historical `V1`–`V14` / 23-table `FORCE RLS` baseline** and are **not** a full `V1`–`V25` verification result.

| Suite / Environment | Scope Covered | Historical Baseline (`P2-QF`, `V1`–`V14`) |
|---|---|---|
| **Ubuntu PostgreSQL 19 (Testcontainers `postgres:19.0-alpine3.23`)** | Historical V1–V14 migrations, 23-table `FORCE RLS`, durable queue/fencing (`SKIP LOCKED`), V14 `next_attempt_at`, P2-QD recovery, P0 NEW-9 coalescing, patient portal isolation, admin governance, storage durability | **31 / 31 test suites** (`165 / 165` tests pass, `0` skipped) |
| **Windows Server Runner (Java 25 / Maven 3.9.16)** | Non-Docker unit, storage path containment (`SecurityConfigFailClosedTest`, `FilesystemBlobStorageContractTest`), startup validation, retry policy, coalescing & recovery unit suites | **15 / 15 test suites** (`100 / 100` tests pass, `0` skipped) |
| **Internal Inference Service (`pytest`)** | Causal QC, audio safety & `6,144 MiB` lease, GPU admission & fencing (`gpu_admission.py`), SHA-256 bundle integrity (`src/somnisense_advanced/` is included in-repo; live bundle tests require the externally provisioned P6B bundle) | Offline pytest suite in [`inference_service/tests/`](inference_service/tests/) |

> Note: `7` legacy pre-V12 Testcontainers integration test classes (`15` historical pre-V12/pre-D2 cases, some also invoking local Python `.venv`/runtime bundles) expect unbound JDBC/JPA execution without explicit GUC binding and remain excluded from the V12+ post-RLS matrix per [`P2_QF_FINAL_REGRESSION_AND_ACCEPTANCE_REPORT.md`](docs/quality_assurance/P2_QF_FINAL_REGRESSION_AND_ACCEPTANCE_REPORT.md).

---

## Current Project Status

### Current Repository Baseline (`V1`–`V25`)

- **Repository Baseline:** Contains `backend/` (Flyway `V1`–`V25`, `29 FORCE RLS` tables, sanitized `UNEXPECTED_HTTP_500` error diagnostics in `GlobalExceptionHandler`), `frontend/`, `src/somnisense_advanced/`, `inference_service/`, `tests/`, `scripts/`, `infra/`, `.github/workflows/`, optional `simulator/` and `simulator_service/` (disabled by default, not required for Release 1), `_project_spec/`, and included `docs/`.
- **Local Workspace Independence Verdict:** `C_DRIVE_INDEPENDENT_WITH_RESEARCH_DATA_LIMITATIONS` (see [`FINAL_ACCEPTANCE_AND_PUBLICATION_READINESS_REPORT.md`](docs/engineering/independence/FINAL_ACCEPTANCE_AND_PUBLICATION_READINESS_REPORT.md)). This does **not** mean a fresh Git clone is runnable without external asset provisioning.
- **Clinical Scope:** Remains strictly `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`. No clinical validation has been performed.

### Historical Milestone (`P2-QF`, `V1`–`V14`)

- **Historical P2 Reliability & Integration Closure:** **`PASS WITH CONDITIONS`** on the earlier `V1`–`V14` / `23 FORCE RLS` baseline (P1 startup safety, P2-QB retry policy, P2-QC child-crash qualification, V14 additive retry schema, P2-QD heartbeat & readiness recovery, P0 NEW-9 tenant drain coalescing, P2-QE consolidated failure matrix, and P2-QF regression acceptance). These historical results are preserved for provenance and are **not** presented as current `V1`–`V25` verification results.

### Outstanding Limitations & Acceptance Requirements

1. **External Asset Provisioning Required:** Fresh clones lack git-ignored `/data/` assets (`P6B_Hardened6B_DualPath_PlattCal_v1`, `ASSET_MANIFEST_SHA256.json`, `DATASET_MANIFEST.json`, and documented dataset assets); `scripts/bootstrap/verify-dependencies.ps1` cannot pass until provisioned locally.
2. **Project Lead UAT Pending:** Personal end-to-end user acceptance testing (UAT) by the Project Lead has not yet been completed or signed off.
3. **Runtime Retry Gate:** `PredictionRunEntity.maxAttempts` remains **`1`** by default; automatic multi-attempt retries remain disabled at runtime until explicitly authorized.
4. **Historical T1 HTTP `500`:** The `2026-12-28` T1 quality-check HTTP `500` root cause remains **`INCONCLUSIVE`** (sanitized structured diagnostics are now implemented for future occurrences).
5. **Model Training Reproducibility:** Full train-from-scratch reproducibility is **not** established — top-level PyTorch training CLI runners/loops are missing and large raw cohorts (`ScienceDB_19070.zip`, `APSAA.zip`) are not localized in this repository (see [`ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md`](docs/research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md)).
6. **Storage Integrity Script Scope:** `scripts/runtime/check-storage-integrity.ps1` currently supports `uat` and `smoke` modes only (not `local`).
7. **Deployment & Clinical Boundaries:** Multi-instance HA deployment, live hardware streaming (`CONTRACT_B`), and clinical validation remain out of scope / not performed.

---

## Collaboration & Onboarding

| Audience / Topic | Guide |
|---|---|
| **Contributors (PRs, branches, commits, review)** | [`CONTRIBUTING.md`](CONTRIBUTING.md) |
| **Security, privacy & vulnerability disclosure** | [`SECURITY.md`](SECURITY.md) |
| **AI Coding Agents (Codex, Antigravity, Claude Code)** | [`AGENTS.md`](AGENTS.md) · [`AI_AGENT_GUIDE.md`](docs/engineering/collaboration/AI_AGENT_GUIDE.md) |
| **Local Development Setup (Windows 11 / platforms)** | [`DEVELOPMENT_SETUP.md`](docs/engineering/collaboration/DEVELOPMENT_SETUP.md) |
| **Branch, Review & CI Policy** | [`BRANCH_AND_REVIEW_POLICY.md`](docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md) |

> **Historical Publication Manifest:** [`GITHUB_PUBLICATION_MANIFEST.json`](docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json) records the **initial 429-file publication baseline** committed at `94f6c7227d964553500cce60c2bbd9c3d238dea7`. Its 428 canonical Git blob hashes are preserved as historical provenance—do **not** validate those snapshot hashes against files edited in later commits.

---

## Documentation Index

| Category | Key Documents |
|---|---|
| **Architecture & Configuration** | [`ADVANCED_TARGET_ARCHITECTURE.md`](docs/architecture/ADVANCED_TARGET_ARCHITECTURE.md), [`ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`](docs/engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md), [`LOCAL_OPERATIONS_RUNBOOK.md`](docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md), [`WINDOWS_11_DEVELOPER_SETUP.md`](docs/engineering/WINDOWS_11_DEVELOPER_SETUP.md) |
| **P-Track & P2 Qualification** | [`P-TRACK_MASTER_EXECUTION_REGISTER.md`](docs/quality_assurance/P-TRACK_MASTER_EXECUTION_REGISTER.md), [`P2_FINAL_CLOSURE_AND_INTEGRATION_READINESS_REPORT.md`](docs/quality_assurance/P2_FINAL_CLOSURE_AND_INTEGRATION_READINESS_REPORT.md), [`P2_QF_FINAL_REGRESSION_AND_ACCEPTANCE_REPORT.md`](docs/quality_assurance/P2_QF_FINAL_REGRESSION_AND_ACCEPTANCE_REPORT.md), [`P2_QE_CONSOLIDATED_INTEGRATION_AND_FAILURE_VERIFICATION_REPORT.md`](docs/quality_assurance/P2_QE_CONSOLIDATED_INTEGRATION_AND_FAILURE_VERIFICATION_REPORT.md) |
| **Security & Engineering Design** | [`P0_MASTER_RISK_REGISTER.md`](docs/milestones/integration/P0_MASTER_RISK_REGISTER.md), [`P1_CONFIGURATION_SAFETY_REMEDIATION_REPORT.md`](docs/milestones/integration/P1_CONFIGURATION_SAFETY_REMEDIATION_REPORT.md), [`P2_POLICY_DECISION_RECORD.md`](docs/quality_assurance/P2_POLICY_DECISION_RECORD.md), [`P2_V14_IMPLEMENTATION_AND_QUALIFICATION_REPORT.md`](docs/quality_assurance/P2_V14_IMPLEMENTATION_AND_QUALIFICATION_REPORT.md), [`P0_NEW9_IMPLEMENTATION_AND_QUALIFICATION_REPORT.md`](docs/quality_assurance/P0_NEW9_IMPLEMENTATION_AND_QUALIFICATION_REPORT.md) |
| **Research & Governance** | [`PHASE_1_RESEARCH_CHARTER.md`](docs/research/PHASE_1_RESEARCH_CHARTER.md), [`BASELINE_MODEL_AND_TARGET_AUDIT.md`](docs/research/BASELINE_MODEL_AND_TARGET_AUDIT.md), [`VALIDATION_AND_STATISTICAL_ANALYSIS_PLAN.md`](docs/research/VALIDATION_AND_STATISTICAL_ANALYSIS_PLAN.md), [`DATA_GOVERNANCE_AND_AI_TOOL_POLICY.md`](docs/ethics/DATA_GOVERNANCE_AND_AI_TOOL_POLICY.md) |
