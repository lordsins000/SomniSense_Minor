# ADR-001: Architecture Reconciliation & Pre-M1 Engineering Decisions

- **Date:** 4 December 2026
- **Status:** **ACCEPTED** (Prerequisite gate before M1-A implementation)
- **Supersedes / Reconciles:** Spring Boot `3.4.x` references, conflicting `PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md` diagram (`API Gateway / FastAPI Backend` + `Redis`), SSE-KMS assumptions, and ad-hoc single-fold / 4-fold bundle assumptions across `docs/engineering/`.

---

## Decision A — Backend Framework, Java Baseline & Build Tool

- **Decision:** Build the backend under `SOMNISENSE_ADVANCED/backend/` on **Spring Boot `4.2.0`** with **Java `21`** (verified installed: Temurin OpenJDK `21.0.13+9-LTS`) and **Maven Wrapper (`mvnw` / `mvnw.cmd`)** (`apache-maven-3.9.16` configured in `.mvn/wrapper/maven-wrapper.properties`; global `mvn` unavailable).
- **Verified Spring Boot `4.2.0` Starters & Compatibility:**
  - Inspected `$env:USERPROFILE\.m2\repository\` and Maven Central directly:
    - `org.springframework.boot:spring-boot-starter-parent:4.2.0`
    - Boot 4 modular starters: `spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-flyway` (`flyway-core:12.11.0`, `flyway-database-postgresql:12.11.0`), `spring-boot-starter-validation`, `spring-boot-starter-actuator`, `spring-boot-starter-jackson` (**Jackson 3 `tools.jackson.core.*`**)
    - `org.postgresql:postgresql:42.7.14`
    - `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1` (verified POM inherits `spring-boot-starter-parent:4.2.0`)
    - Testing: `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-security-test`, `spring-boot-starter-test`, `spring-boot-testcontainers`, `testcontainers-bom:2.0.5`
- **Host Port Reconciliation:** Local port `8080` is occupied by Windows `httpd` (`PID 7436`). `application-local.yml` binds Spring Boot on **`127.0.0.1:8081`** (configurable via `SERVER_PORT`, keeping `8080` optional inside containerized profiles).

---

## Decision B — Canonical Service Topology

- **Decision:** Adopt strictly:
  - **Public Edge:** `React SPA -> Spring Boot` (sole public `/api/v1` API gateway).
  - **Persistence:** `Spring Boot -> PostgreSQL` (`:5434`, DB `somnisense_advanced`, volume `somnisense_advanced_pgdata`).
  - **Internal Compute Boundaries:** `Spring Boot -> FastAPI AI Service (:8090)` and `Spring Boot -> Python Simulator (:8091)` via loopback/Docker bridge with `X-Internal-Service-Token`. Neither FastAPI nor Simulator is ever directly exposed to browser clients.
  - **JSON Casing Boundary Convention:** Public Spring Boot `/api/v1/*` JSON DTOs (and OpenAPI `/v3/api-docs`) use idiomatic **`camelCase`** field names (`patientPseudonym`, `cohortOrigin`, `researchDisclaimer`, `sha256Hex`, `modelTag`), whereas internal Python FastAPI/Simulator boundaries (`/internal/v1/*`) and PostgreSQL SQL column names use `snake_case`. Enum values (`calibrationKind`, `cohortOrigin`, `streamKind`, etc.) retain exact uppercase/lowercase values defined by PostgreSQL `CHECK` constraints.
- **Reconciliation:** Updated [PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md) §1 Mermaid diagram to remove the conflicting "API Gateway / FastAPI Backend" & "Task Queue (Redis)" nodes and align identically with the canonical architecture.

---

## Decision C — M1 Background Inference Execution (No Redis) & Future Queue Evolution

- **Decision:** For all of **M1**, background inference orchestration uses:
  1. Persisted `prediction_runs.job_status` state machine in PostgreSQL (`QUEUED -> ... -> COMPLETED | ABSTAINED_FULL | FAILED`).
  2. Bounded asynchronous execution inside Spring Boot (`ThreadPoolTaskExecutor`, `corePoolSize=2, maxPoolSize=2, queueCapacity=8`, matching 16 GB host RAM).
  3. Explicit per-run HTTP read/connect timeouts and deterministic transition to `FAILED` (`error_code` recorded cleanly) on worker timeout/fault or startup recovery of orphaned in-progress rows.
- **Zero Redis in M1.**
- **Zero-Redesign Path to Redis Later (M3+):** Spring Boot services depend solely on an internal `InferenceJobDispatcher` interface (`dispatch(UUID runId)`). Replacing the M1 `@Async` implementation with a Redis Stream / Celery / Spring Data Redis consumer reads the exact same `prediction_runs` row, transitions the identical `job_status` enum, calls the identical FastAPI `/internal/v1/infer` contract, and requires zero changes to React or `/api/v1/*` contracts.

---

## Decision D — Storage Abstraction, Logical Keys & Honest Filesystem Controls

- **Decision:** Abstract blob I/O behind a Spring `BlobStoragePort` (`LocalFilesystemBlobStorageAdapter` for M1) configured strictly via `somnisense.storage.root` (`SOMNISENSE_STORAGE_ROOT`):
  - **Native Windows Dev:** `I:\SOMNISENSE_ADVANCED_DATA\app_storage\`
  - **Docker Containers:** mounted container path `/var/lib/somnisense/app_storage`
- **Logical Keys Only:** PostgreSQL (`stream_assets.storage_uri`, `prediction_runs.output_npz_uri`) persists **strictly relative logical storage keys** (e.g. `sessions/{sessionId}/streams/{assetId}_RAW_AUDIO_WAV.wav`)—never OS drive prefixes (`I:\...`) or container mount paths (`/...`), and public REST DTOs never return storage keys/URIs.
- **Honest Security Posture (No False KMS Claims):** SSE-KMS encryption is **not implemented** on local filesystem storage in M1-A and is **not claimed** anywhere in M1 specs. M1-A enforces canonical path-containment (`Path.normalize()` inside root, rejecting `..` and symlinks), `0700`/`0600` (POSIX) or Windows ACL-scoped runtime directory permissions, and streaming SHA-256 verification on both write and read. Production S3/MinIO SSE-KMS remains an additive `BlobStoragePort` swap cleanly deferred to cloud deployment.

---

## Decision E — Phase 6B AI Runtime Bundle Inspection & Boundary Preservation

- **Inspected Research Checkpoints (Read-Only):**
  - `P4B-02` frozen physiological model: `CausalCNN1D` (`in_channels=2`, `hidden_channels=64`, `scaler_stats["spo2"] = [92.83652267565792, 4.108088049122461]`, `weights_sha256` verified).
  - Phase 6A + Phase 6B `fold_0..3` checkpoints (`fusion_checkpoint_meta.json`, `audio_norm_and_cal.json`, `calibrator_platt.json`):
    - Each outer fold trains distinct `AudioMelCNN` (`aud_platt` slopes `0.8470..1.0649`), `BoundedGate` (`g_max=2.0`, `clip_threshold=0.01`), `DualPath` (`delta_max=1.5`), and `calibrator_platt` parameters (`slopes: 0.8298, 0.8232, 0.7916, 0.6360`; `intercepts: -0.1906, -0.2300, -0.3268, -0.2044`).
    - `hyst_platt_maxf1.json` holds `3` distinct fold-selected hysteresis configurations across the 31 APSAA test subjects (`(1, 0.45, 0.30, 0, 10.0)` for `8` pts, `(1, 0.40, 0.25, 0, 10.0)` for `15` pts, `(1, 0.50, 0.35, 5, 10.0)` for `8` pts).
- **Engineering Integrity Decision:**
  1. Original checkpoints on `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\` remain **untouched**.
  2. Neither an arbitrary single fold (`fold_k`) nor a 4-fold ensemble average (`Ens4`) has yet been evaluated on an unseen held-out external cohort (Phase 6B metrics are strictly nested outer-fold OOF on APSAA `N=31`).
  3. **M1 Backend Boundary (`InferenceProviderPort`):** Keep inference execution isolated behind `InferenceProviderPort` (`Spring Boot -> FastAPI :8090` in M1-B) targeting a **deterministic Runtime Bundle Spec** (`bundle_manifest.json` declaring exact `source_models`, all `4` fold component SHA-256 digests, explicit `aggregation_policy`, explicit `calibrator` digest, and explicit per-regime `HysteresisConfig`).
  4. **Explicit Blocker Recorded:** Until an aggregated `Ens4` or source-refit runtime bundle is validated reproducibly in M1-B verification against frozen OOF parity (or external holdout benchmark), runtime inference predictions remain behind `InferenceProviderPort` and **never fabricated inside Spring Boot**.
