# BACKEND IMPLEMENTATION PLAN (SPRING BOOT + JAVA 21)

- **Scope:** Standalone backend control-plane and REST API gateway under a new top-level `backend/` directory in `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED\backend\` implementing the reviewed Phase 6B architecture specification without modifying any Python research code or frozen data.
- **Confirmed Local Java Runtime:** OpenJDK `21.0.13+9-LTS`. Maven (`mvn`) is absent globally; **must vendor Maven Wrapper (`mvnw` / `mvnw.cmd`)**.

---

## 1. Spring Boot Project Layout (`backend/`)

```text
backend/
├── mvnw, mvnw.cmd, .mvn/wrapper/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/com/somnisense/advanced/
    │   │   ├── SomnisenseAdvancedApplication.java
    │   │   ├── config/          (SecurityConfig, ObjectStorageConfig, InferenceClientConfig, OpenApiConfig, AsyncConfig)
    │   │   ├── domain/          (JPA entities + enums matching 9 PG tables & CHECK constraints)
    │   │   ├── repository/      (Spring Data JPA repositories + custom pagination/projection queries)
    │   │   ├── security/        (JwtAuthConverter, SessionAccessGuard BOLA evaluator, AuditAspect/AuditService)
    │   │   ├── service/         (SessionService, StreamIngestService, QualityService, InferenceOrchestrator, ModelRegistryService, RetentionService)
    │   │   ├── client/          (FastApiInferenceClient via RestClient/WebClient + HMAC/mTLS headers, StreamObjectStoreAdapter)
    │   │   └── web/             (Controllers, RFC 7807 ProblemDetail GlobalExceptionHandler, DTO records)
    │   └── resources/
    │       ├── application.yml
    │       ├── application-local.yml
    │       └── db/migration/    (Flyway V1__initial_core_schema.sql, V2__roles_and_seed_models.sql, V3__retention_and_timeline_constraints.sql)
    └── test/
        └── java/com/somnisense/advanced/
            ├── web/             (MockMvc RBAC + BOLA + validation tests)
            ├── service/         (Orchestration state machine & checksum verification tests)
            └── integration/     (Testcontainers PostgreSQL 16+ Flyway migration + trigger immutability tests)
```

---

## 2. Core Functional Responsibilities & Design Boundaries

1. **Identity, OIDC/JWT & Object-Level Access Control (BOLA/IDOR Prevention):**
   - **Fail-Closed Auth Default:** Spring Security resource server (`oauth2-resource-server`) enforces RS256 OIDC JWT validation unconditionally by default. Any `local` dev-JWT profile (`@Profile("local")`) is strictly opt-in, uses ephemeral/env-injected local keys (never hardcoded in YAML), and fails startup immediately if `local` and `prod` profiles are co-active.
   - **Strict Role & Object-Level Ownership Mapping:**
     - `clinician_reviewer`: Strictly `READ ONLY` across assigned sessions. On `GET /api/v1/sessions/{sessionId}*` -> `@PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")`; on `GET /api/v1/runs/{runId}*` (`/runs/{runId}`, `/events`, `/timeline`) -> `@PreAuthorize("@sessionAccessGuard.canReadRun(#runId, authentication)")` resolving `prediction_runs.session_id -> session_reviewer_assignments`. Denied on all `POST`/`PUT`/`DELETE` routes (`403`).
     - `researcher_analyst`: Creates pseudonymous sessions, triggers simulator via Spring `/api/v1/simulator/*`, manages reviewer assignments on owned sessions (`PUT`/`DELETE .../assignments`), streams owned assets (`PUT`), triggers `quality-check` & `runs` (`POST`), and **reads ONLY owned sessions/runs (`recording_sessions.owner_subject == authentication.name`)** via `@sessionAccessGuard.canReadSession(...)` / `canReadRun(...)`.
     - `ml_operator`: Register verified immutable model + calibrator bundles (`POST /api/v1/models`) enforcing canonical URI containment under `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\`.
     - `system_admin`: Query append-only `audit_logs` (`GET /api/v1/audit-logs`), execute retention purges (`POST /api/v1/admin/retention-purge`), and manage retention/assignments.
2. **Stream Ingestion & Storage Boundary (`PUT /api/v1/sessions/{session_id}/streams/{stream_kind}`):**
   - Streaming multipart/octet upload capped strictly at **`2 GiB` (`max-file-size: 2147483648`)** via streaming IO (no whole-file byte[] buffering in JVM heap).
   - Computes streaming `SHA-256` on ingest, validates basic RIFF/`WAVE`/`PCM16` header bytes (`RAW_AUDIO_WAV`) or UTF-8 numeric CSV headers (`SPO2_1HZ_CSV`, `HR_1HZ_CSV`), rejects path-traversal keys/symlinks, writes blob under environment-configured storage root (`I:\SOMNISENSE_ADVANCED_DATA\app_storage\` native Windows dev; mounted container path in Docker), persists **strictly relative logical storage keys** (e.g. `sessions/{sessionId}/streams/{assetId}_{streamKind}`), and transitions **non-empty syntactically valid** streams `CREATED -> UPLOADING -> STREAM_VALIDATED` (reserving `FAILED` strictly for corrupt headers / `0`-sample streams so 100%-`NaN` synthetic streams still reach `READY -> ABSTAINED_FULL`). **Note:** local filesystem storage does not claim SSE-KMS; canonical path containment, directory ACLs, and SHA-256 checks govern integrity.
   - Zero internal `storage_uri`, `output_npz_uri`, `manifest_uri`, host OS paths, or Java stack traces (`server.error.include-stacktrace: never`) ever appear in public DTOs or RFC 7807 `ProblemDetail` payloads.
3. **Orchestration, Simulator Proxy & Async Job State Machine (`prediction_runs`):**
   - `POST /api/v1/simulator/scenarios` (`researcher_analyst` only): Spring Boot proxies scenario generation to internal FastAPI `simulator/api.py` (`X-Internal-Service-Token`), creates a `SYNTHETIC_SIM` session owned by `authentication.name` (requiring `ADV_SIM_xxxx`), ingests generated streams, and audits the action cleanly.
   - `POST /api/v1/sessions/{session_id}/runs` inserts a `QUEUED` `prediction_runs` row (`202 Accepted` + `run_id`), pinning `model_version_id`, `qc_rule_profile` (`R6_Composite_Hardened6B` default or `R7_Composite_Plus_FloorJump120s`), `operating_regime`, and `calibration_status`.
   - **Asynchronous Execution (No Redis for M1):** Dispatches via `InferenceJobDispatcher` backed by bounded Spring `@Async` (`core=2, max=2`, explicit timeout -> `FAILED` + `error_code`) to internal FastAPI `:8090` (`InferenceProviderPort`, `X-Internal-Service-Token`). Future Redis/worker queueing can swap cleanly behind `InferenceJobDispatcher` without changing `/api/v1` or `prediction_runs`.
4. **Strict Separation Between Spring Boot & AI Execution + JSON Safety:**
   - **Never run PyTorch, NumPy, or waveform DSP inside JVM.** Configure Jackson cleanly to fail/reject non-finite floats (never serialize `"NaN"`/`"Infinity"` strings) and enforce `SYNTHETIC_SIM <-> ADV_SIM` matching in `SessionService`.
5. **Immutable Audit Trail (`AuditService` + Spring Security Events):**
   - Wire Spring Security `AccessDeniedHandler` / `AuthorizationEventPublisher` and `AuthenticationEntryPoint` cleanly to `AuditService` (`REQUIRES_NEW` propagation) so pre-controller `403 DENY` / `401 DENY` attempts always emit immutable `audit_logs` rows using logical resource IDs (`session:<uuid>`, `run:<uuid>`), never raw paths/tokens.

---

## 3. Required Spring Boot Dependencies (`pom.xml` Baseline)

Use **Spring Boot `4.2.0`** with Java 21 (`<java.version>21</java.version>`) and Boot 4 modular starters (verified compatible with local `.m2\repository\` cache and Maven Central):
- `spring-boot-starter-webmvc` (Spring WebMVC + `RestClient`, replacing Boot 3 `starter-web`)
- `spring-boot-starter-security` + `spring-boot-starter-security-oauth2-resource-server`
- `spring-boot-starter-data-jpa`
- `spring-boot-starter-validation` (Bean Validation JSR-380)
- `spring-boot-starter-actuator` (health/readiness probes)
- `spring-boot-starter-jackson` (Jackson 3 `tools.jackson.*`)
- `spring-boot-starter-flyway` + `org.flywaydb:flyway-database-postgresql` (`12.11.0`)
- `org.postgresql:postgresql` (`42.7.14`, compatible with PostgreSQL 16–19)
- `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1` (verified Boot `4.2.0` parent)
- `spring-boot-starter-test`, `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-security-test`, `spring-boot-testcontainers`, `org.testcontainers:testcontainers-postgresql` (`2.0.5`)

---

## 4. Key Implementation Risks & Mitigations

| Risk | Mitigation |
|---|---|
| `mvn` not installed on Windows PATH | Vendor `mvnw.cmd` / `.mvn/wrapper/` inside `backend/` so builds are zero-setup |
| JVM heap OOM on multi-hundred-MB `RAW_AUDIO_WAV` uploads | Enable Servlet `resolve-lazily: true`, stream chunks directly to disk/object store while computing `MessageDigest` `SHA-256` |
| Long FastAPI full-night inference holding Tomcat worker threads | Always decouple `POST .../runs` (`202 Accepted`) onto bounded background executor (`core=2, max=2`, matching 16 GB RAM budget) polling or receiving FastAPI completion |
| Accidental reuse of `audit_logs` DDL without app role isolation | Configure Flyway under `somnisense_migrator` and Spring `DataSource` under least-privilege `somnisense_app` |
