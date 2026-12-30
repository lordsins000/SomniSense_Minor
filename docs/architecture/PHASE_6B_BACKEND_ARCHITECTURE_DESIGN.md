# SOMNISENSE ADVANCED — Phase 6B Backend Architecture Design (Design Only)

**Date:** 4 December 2026  
**Scope:** Architectural engineering design for future integration of SOMNISENSE ADVANCED causal multimodal models. **No runtime backend code is implemented in Phase 6B; existing research inference pipelines remain untouched.**  
**Model Contracts Referenced:** `FusionPredictionOutput` & `load_phase6a_fusion_checkpoint` ([`multimodal_fusion_phase6a.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion_phase6a.py)), `CausalAudioQuality6BOutput` ([`audio_quality_phase6b.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_quality_phase6b.py)), `FittedCalibrator6B` ([`calibration_phase6b.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/calibration_phase6b.py)), `HysteresisConfig` ([`postprocessing.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/evaluation/postprocessing.py)).

> [!IMPORTANT]
> **Non-Clinical Research Prototype Boundary:** This backend architecture supports strictly pseudonymous offline/retrospective research evaluation. It is **not** cleared or designed as a clinical diagnostic, screening, or patient-management device.

---

## 1. System Architecture Diagram

```mermaid
flowchart LR
    UI["Frontend Web Client (React SPA — Non-Diagnostic)"] -->|"HTTPS + OIDC JWT"| GW["Spring Boot API Gateway (:8080 / :8081 local)"]
    GW -->|"JDBC + Flyway"| PG[("PostgreSQL Primary (:5434, somnisense_advanced)")]
    GW -->|"Read/Write Logical Storage Keys"| OBJ[("Storage Root (Env-Configured Filesystem / Future KMS Store)")]
    GW -->|"Bounded Async Dispatcher (M1 PostgreSQL Job States; Optional Redis M3+)"| FA["FastAPI AI Inference Service (:8090, Internal Only)"]
    GW -->|"Internal HTTP + X-Internal-Service-Token"| SIM["Python Virtual Simulator (:8091, Internal Only)"]
    FA -->|"Read Logical Keys (SHA-256 + Path Containment)"| OBJ
    FA -->|"Load SHA-256 Verified Bundles (.pt + JSON)"| REG["Runtime Model Bundle Registry"]
    FA -->|"Write Compressed 1 Hz Timelines (allow_pickle=False)"| OBJ
```

**Strict Security Boundary:** Neither the frontend client nor external browsers ever receive database credentials or direct object-storage URLs/buckets. All reads and writes traverse authenticated, role-checked backend API endpoints.

---

## 2. Entity-Relationship Model

```mermaid
erDiagram
    PATIENT ||--o{ RECORDING_SESSION : owns
    RECORDING_SESSION ||--o{ SESSION_REVIEWER_ASSIGNMENT : restricts_access_via
    RECORDING_SESSION ||--o{ STREAM_ASSET : stores
    RECORDING_SESSION ||--o{ SIGNAL_QUALITY_ASSESSMENT : produces
    MODEL_VERSION ||--o{ PREDICTION_RUN : executes_as
    RECORDING_SESSION ||--o{ PREDICTION_RUN : evaluated_in
    PREDICTION_RUN ||--o{ PREDICTED_EVENT_INTERVAL : emits

    PATIENT {
        uuid patient_id PK
        text patient_pseudonym UK
        text cohort_origin
        timestamptz created_at
    }
    RECORDING_SESSION {
        uuid session_id PK
        uuid patient_id FK
        text owner_subject
        text lifecycle_status
        text sync_contract
        float sync_slope
        float sync_intercept_s
        float duration_seconds
        timestamptz purge_due_at
        timestamptz purged_at
        timestamptz ingested_at
    }
    SESSION_REVIEWER_ASSIGNMENT {
        uuid assignment_id PK
        uuid session_id FK
        text reviewer_subject
        timestamptz assigned_at
    }
    STREAM_ASSET {
        uuid asset_id PK
        uuid session_id FK
        text stream_kind
        text storage_uri
        char sha256_hex
        bigint byte_size
        int sample_rate_hz
        timestamptz created_at
    }
    SIGNAL_QUALITY_ASSESSMENT {
        uuid qc_id PK
        uuid session_id FK
        text qc_schema_version
        float valid_audio_pct
        float valid_spo2_pct
        float clipped_masked_pct
        jsonb feature_quantiles
        timestamptz assessed_at
    }
    MODEL_VERSION {
        uuid model_version_id PK
        text model_tag UK
        text architecture
        text calibration_kind
        char bundle_sha256
        char calibrator_sha256
        text manifest_uri
        boolean active_for_research
        timestamptz created_at
    }
    PREDICTION_RUN {
        uuid run_id PK
        uuid session_id FK
        uuid model_version_id FK
        text job_status
        text calibration_status
        text sync_contract_used
        text operating_regime
        text qc_rule_profile
        boolean apply_quality_safety_rules
        char calibrator_sha256
        jsonb hysteresis_config
        text output_npz_uri
        char output_npz_sha256
        float abstain_pct
        float audio_active_pct
        float spo2_active_pct
        float mean_gate_phys
        float mean_gate_audio
        float event_rate_per_valid_hour
        text error_code
        timestamptz created_at
        timestamptz completed_at
    }
    PREDICTED_EVENT_INTERVAL {
        uuid interval_id PK
        uuid run_id FK
        float onset_rel_s
        float offset_rel_s
        float peak_prob
        float mean_prob
        boolean used_audio_branch
    }
    AUDIT_LOG {
        bigint audit_id PK
        text actor_subject
        text actor_role
        text action_type
        text target_resource
        uuid request_id
        text outcome
        timestamptz occurred_at
    }
```

---

## 3. PostgreSQL Schema Proposal (`9` Tables + Audit Immutability)

```sql
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

CREATE TABLE patients (
    patient_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_pseudonym   TEXT NOT NULL UNIQUE CHECK (patient_pseudonym ~ '^ADV_[A-Z]+_[0-9]{4,}$'),
    cohort_origin       TEXT NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE recording_sessions (
    session_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id          UUID NOT NULL REFERENCES patients(patient_id) ON DELETE RESTRICT,
    owner_subject       TEXT NOT NULL,
    lifecycle_status    TEXT NOT NULL CHECK (lifecycle_status IN (
                            'CREATED','UPLOADING','STREAM_VALIDATED','SYNC_AUDITED','READY','FAILED','ARCHIVED')),
    sync_contract       TEXT NOT NULL CHECK (sync_contract IN ('CONTRACT_A_RETROSPECTIVE','CONTRACT_B_STREAMING','UNSYNCHRONIZED')),
    sync_slope          DOUBLE PRECISION CHECK (sync_slope IS NULL OR sync_slope > 0.0),
    sync_intercept_s    DOUBLE PRECISION,
    duration_seconds    DOUBLE PRECISION NOT NULL CHECK (duration_seconds >= 0.0),
    purge_due_at        TIMESTAMPTZ,
    purged_at           TIMESTAMPTZ,
    ingested_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Object-level authorization (BOLA prevention) mapping assigned clinician reviewers per session
CREATE TABLE session_reviewer_assignments (
    assignment_id       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id          UUID NOT NULL REFERENCES recording_sessions(session_id) ON DELETE CASCADE,
    reviewer_subject    TEXT NOT NULL,
    assigned_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (session_id, reviewer_subject)
);

CREATE TABLE stream_assets (
    asset_id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id          UUID NOT NULL REFERENCES recording_sessions(session_id) ON DELETE CASCADE,
    stream_kind         TEXT NOT NULL CHECK (stream_kind IN ('RAW_AUDIO_WAV','SPO2_1HZ_CSV','HR_1HZ_CSV','ANNOTATIONS_JSON')),
    storage_uri         TEXT NOT NULL,
    sha256_hex          CHAR(64) NOT NULL,
    byte_size           BIGINT NOT NULL CHECK (byte_size > 0),
    sample_rate_hz      INTEGER NOT NULL CHECK (sample_rate_hz > 0),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (session_id, stream_kind)
);

CREATE TABLE signal_quality_assessments (
    qc_id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id          UUID NOT NULL REFERENCES recording_sessions(session_id) ON DELETE CASCADE,
    qc_schema_version   TEXT NOT NULL,
    valid_audio_pct     REAL NOT NULL CHECK (valid_audio_pct BETWEEN 0.0 AND 100.0),
    valid_spo2_pct      REAL NOT NULL CHECK (valid_spo2_pct BETWEEN 0.0 AND 100.0),
    clipped_masked_pct  REAL NOT NULL CHECK (clipped_masked_pct BETWEEN 0.0 AND 100.0),
    feature_quantiles   JSONB NOT NULL,
    assessed_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE model_versions (
    model_version_id    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    model_tag           TEXT NOT NULL UNIQUE,
    architecture        TEXT NOT NULL,
    calibration_kind    TEXT NOT NULL CHECK (calibration_kind IN ('none','temperature_only','platt','isotonic','cubic_logit')),
    bundle_sha256       CHAR(64) NOT NULL,
    calibrator_sha256   CHAR(64),
    manifest_uri        TEXT NOT NULL,
    active_for_research BOOLEAN NOT NULL DEFAULT true,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE prediction_runs (
    run_id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id                  UUID NOT NULL REFERENCES recording_sessions(session_id) ON DELETE CASCADE,
    model_version_id            UUID NOT NULL REFERENCES model_versions(model_version_id),
    job_status                  TEXT NOT NULL CHECK (job_status IN (
                                    'QUEUED','LOADING_CHECKPOINTS','EXTRACTING_FEATURES',
                                    'INFERRING','CALIBRATING','POSTPROCESSING','COMPLETED','ABSTAINED_FULL','FAILED')),
    calibration_status          TEXT NOT NULL CHECK (calibration_status IN ('CALIBRATED_TRAIN_ONLY','UNCALIBRATED_RAW')),
    sync_contract_used          TEXT NOT NULL CHECK (sync_contract_used IN ('CONTRACT_A_RETROSPECTIVE','CONTRACT_B_STREAMING','UNSYNCHRONIZED')),
    operating_regime            TEXT NOT NULL CHECK (operating_regime IN ('MAXF1','FA_LE_10','FA_LE_5','FA_LE_5_CONSERVATIVE')),
    qc_rule_profile             TEXT NOT NULL DEFAULT 'R6_Composite_Hardened6B',
    apply_quality_safety_rules  BOOLEAN NOT NULL DEFAULT true,
    calibrator_sha256           CHAR(64),
    hysteresis_config           JSONB NOT NULL,
    output_npz_uri              TEXT,
    output_npz_sha256           CHAR(64),
    abstain_pct                 REAL CHECK (abstain_pct BETWEEN 0.0 AND 100.0),
    audio_active_pct            REAL CHECK (audio_active_pct BETWEEN 0.0 AND 100.0),
    spo2_active_pct             REAL CHECK (spo2_active_pct BETWEEN 0.0 AND 100.0),
    mean_gate_phys              REAL,
    mean_gate_audio             REAL,
    event_rate_per_valid_hour   REAL CHECK (event_rate_per_valid_hour >= 0.0),
    error_code                  TEXT,
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at                TIMESTAMPTZ
);

CREATE TABLE predicted_event_intervals (
    interval_id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    run_id              UUID NOT NULL REFERENCES prediction_runs(run_id) ON DELETE CASCADE,
    onset_rel_s         DOUBLE PRECISION NOT NULL CHECK (onset_rel_s >= 0.0),
    offset_rel_s        DOUBLE PRECISION NOT NULL CHECK (offset_rel_s > onset_rel_s),
    peak_prob           REAL NOT NULL CHECK (peak_prob BETWEEN 0.0 AND 1.0),
    mean_prob           REAL NOT NULL CHECK (mean_prob BETWEEN 0.0 AND 1.0),
    used_audio_branch   BOOLEAN NOT NULL
);

CREATE TABLE audit_logs (
    audit_id            BIGSERIAL PRIMARY KEY,
    actor_subject       TEXT NOT NULL,
    actor_role          TEXT NOT NULL,
    action_type         TEXT NOT NULL,
    target_resource     TEXT NOT NULL,
    request_id          UUID NOT NULL,
    outcome             TEXT NOT NULL CHECK (outcome IN ('ALLOW','DENY','ERROR')),
    occurred_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Enforce append-only audit immutability at DB role and trigger levels
REVOKE UPDATE, DELETE, TRUNCATE ON audit_logs FROM PUBLIC;
CREATE OR REPLACE FUNCTION reject_audit_mutation() RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is strictly append-only';
END;
$$ LANGUAGE plpgsql;
CREATE TRIGGER trg_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION reject_audit_mutation();
```

---

## 4. Raw Audio & Derived-Data Storage Strategy

- **PostgreSQL:** Holds relational metadata, pseudonyms, SHA-256 digests, calibration manifests, quality summaries, audit trail, and predicted event intervals (`~KB/night`). Zero raw PCM samples or dense `1 Hz` vectors live in PostgreSQL.
- **Controlled File / Object Store:** Immutable content-addressed blobs addressed strictly by **logical storage keys** (`sessions/{session_id}/...`) under an environment-configured storage root (`I:\SOMNISENSE_ADVANCED_DATA\app_storage\` on Windows dev; mounted container path in Docker), enforced via canonical path containment and streaming SHA-256 checks (future cloud deployment may back the same logical-key contract with SSE-KMS object storage):
  - `raw_audio.wav` (strictly capped at `<= 2 GiB`, verified RIFF/PCM16 header prior to persistence), `spo2_1hz.csv`, optional `annotations.json` (`strictly relative timestamps <= duration_seconds`).
  - Derived dense arrays (`mel_4hz.npz`, `qc_1hz.npz`, `run_{run_id}_timeline.npz`) strictly persisted via `allow_pickle=False` + SHA-256 recorded in `prediction_runs.output_npz_sha256`.
  - **Access Guard:** Worker/backend processes access storage with short-lived scoped credentials; UI downloads decimated chart slices (`1 Hz` timeline windows) solely through `GET /api/v1/runs/{run_id}/timeline`.

---

## 5. REST API Endpoint Specification & JSON Payloads

| Method | Path | Role Access | Purpose |
|---|---|---|---|
| `POST` | `/api/v1/sessions` | `researcher_analyst` | Create pseudonymous recording session container |
| `PUT` | `/api/v1/sessions/{session_id}/streams/{stream_kind}` | `researcher_analyst` (session owner) | Stream raw audio/SpO₂ asset (size-bounded, header-validated) -> object store + SHA-256 |
| `POST` | `/api/v1/sessions/{session_id}/quality-check` | `researcher_analyst` (session owner) | Trigger causal `1 s`/`30 s`/`60 s`/`120 s` quality audit (`qc6b_*`) |
| `POST` | `/api/v1/sessions/{session_id}/runs` | `researcher_analyst` (session owner) | Enqueue hardened causal inference job |
| `GET` | `/api/v1/runs/{run_id}` | `clinician_reviewer` (assigned only), `researcher_analyst` | Poll `job_status`, calibration, modality availability, abstention & event-rate summary |
| `GET` | `/api/v1/runs/{run_id}/events` | `clinician_reviewer` (assigned only), `researcher_analyst` | Fetch paginated predicted event intervals `[onset_rel_s, offset_rel_s)` |
| `GET` | `/api/v1/runs/{run_id}/timeline` | `clinician_reviewer` (assigned only), `researcher_analyst` | Fetch downsampled/windowed `[start_s, end_s]` calibrated probs, gates & masks |
| `GET` | `/api/v1/models` | `all authenticated` | List verified immutable `model_versions` + SHA-256 checksums |
| `POST` | `/api/v1/models` | `ml_operator` | Register signed `model_versions` & pure-JSON calibrator SHA-256 bundle |
| `GET` | `/api/v1/audit-logs` | `system_admin` | Query append-only security/access audit ledger |
| `POST` | `/api/v1/admin/retention-purge` | `system_admin` | Execute audited object-store raw-stream purge upon `purge_due_at`, preserving metadata |

> **Note (ADR-001 Decision B):** Conceptual field names shown in the M1-B example snippets below illustrate logical domain semantics; public Spring Boot `/api/v1/*` JSON payloads serialize idiomatic **`camelCase`** fields matching `/v3/api-docs`, whereas `/internal/v1/*` Python workers use `snake_case`.

### Request Example: `POST /api/v1/sessions/{session_id}/runs`
```json
{
  "model_tag": "P6B_Hardened6B_DualPath_PlattCal_v1",
  "operating_regime": "FA_LE_5_CONSERVATIVE",
  "qc_rule_profile": "R6_Composite_Hardened6B",
  "apply_quality_safety_rules": true,
  "calibration_mode": "CALIBRATED_TRAIN_ONLY"
}
```

### Prediction Output Contract (`GET /api/v1/runs/{run_id}`)
```json
{
  "run_id": "9f2d4b8c-3a1e-4c72-91ad-7e115e9c2101",
  "patient_pseudonym": "ADV_APSAA_0007",
  "session_id": "4e119c80-28b4-4e3f-8b9a-0032aa110045",
  "job_status": "COMPLETED",
  "error_code": null,
  "research_disclaimer": "NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY",
  "sync_contract_used": "CONTRACT_A_RETROSPECTIVE",
  "qc_rule_profile": "R6_Composite_Hardened6B",
  "apply_quality_safety_rules": true,
  "model_version": {
    "model_tag": "P6B_Hardened6B_DualPath_PlattCal_v1",
    "bundle_sha256": "69c0be706033166c0f613cfeb144a50ff3d0f2ab78ba769d70a17c379d16f6f0",
    "calibrator_sha256": "d01e6c076312761f3658c5123e7f660f52a5392522bb1bebc347d1b8767f0508",
    "calibration_status": "CALIBRATED_TRAIN_ONLY",
    "calibration_kind": "platt"
  },
  "modality_availability": {
    "audio_raw_present": true,
    "audio_effective_pct": 98.4,
    "spo2_effective_pct": 99.1,
    "abstain_pct": 0.4,
    "hard_quality_masked_reasons": [
      "qc6b_clip_frac_30s_rail >= 0.01",
      "qc6b_clip_frac_30s_near85 >= 0.005",
      "qc6b_spec_flatness_30s >= 0.45",
      "qc6b_valid_support_frac_60s < 0.70"
    ]
  },
  "gate_telemetry": {
    "g_max": 2.0,
    "mean_gate_phys": 0.84,
    "mean_gate_audio": 0.56,
    "max_gate_audio_observed": 1.994
  },
  "hysteresis": {"smooth_s": 1, "t_enter": 0.60, "t_exit": 0.45, "merge_gap_s": 5, "min_dur_s": 10.0},
  "summary": {
    "total_valid_hours": 7.42,
    "n_predicted_events": 31,
    "event_rate_per_valid_hour": 4.18
  }
}
```

---

## 6. Session & Inference Job Lifecycles

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> UPLOADING : PUT stream assets
    UPLOADING --> STREAM_VALIDATED : Check WAV PCM16 + SpO2 ranges + SHA-256
    STREAM_VALIDATED --> SYNC_AUDITED : Apply Contract A/B clock metadata
    SYNC_AUDITED --> READY : Causal QC pass recorded
    UPLOADING --> FAILED : Corrupt header / size limit / NaN bomb
    STREAM_VALIDATED --> FAILED : Zero valid duration
    SYNC_AUDITED --> FAILED : Causal sync/QC validation failure
    READY --> ARCHIVED : Retention purge_due_at reached
    ARCHIVED --> [*]
    FAILED --> [*]
```

```mermaid
stateDiagram-v2
    [*] --> QUEUED
    QUEUED --> LOADING_CHECKPOINTS : Verify SHA-256 + weights_only=True
    LOADING_CHECKPOINTS --> EXTRACTING_FEATURES : 4 Hz causal mel + SpO2 + qc6b
    EXTRACTING_FEATURES --> INFERRING : Hard safety masks + BoundedGate + DualPath
    INFERRING --> CALIBRATING : CALIBRATED_TRAIN_ONLY (JSON SHA-256)
    INFERRING --> POSTPROCESSING : Skip when UNCALIBRATED_RAW
    CALIBRATING --> POSTPROCESSING : Causal hysteresis (no future lookahead)
    POSTPROCESSING --> COMPLETED : >=1 valid frame emitted
    INFERRING --> ABSTAINED_FULL : abstain_pct == 100% (all modalities invalid)
    LOADING_CHECKPOINTS --> FAILED : Checksum mismatch -> alert admin
    EXTRACTING_FEATURES --> FAILED : Runtime/NaN extraction fault
    INFERRING --> FAILED : Tensor/device fault
    CALIBRATING --> FAILED : Calibrator digest/schema fault
    POSTPROCESSING --> FAILED : Postprocessing fault
    COMPLETED --> [*]
    ABSTAINED_FULL --> [*]
    FAILED --> [*]
```

---

## 7. Authentication, RBAC, Audit & Data Retention

- **Authentication:** OAuth2 / OIDC RS256 short-lived JWT access tokens (`15 min`) verified on API Gateway; workers authenticate via scoped mTLS / service credentials; PII lookup mapping (`raw_patient_id <-> ADV_xxx`) never resides in the analytics/inference database. Object-level ACLs (`recording_sessions.owner_subject` and `session_reviewer_assignments`) prevent cross-session BOLA/IDOR enumeration.
- **Role Matrix:**
  - `clinician_reviewer`: view **strictly assigned** pseudonymous session runs, QC flags, calibrated timelines (`READ ONLY`).
  - `researcher_analyst`: create pseudonymous sessions, upload owned stream assets, trigger QC & approved inference jobs, inspect aggregate manifests.
  - `ml_operator`: register signed `model_versions` bundles and pure-JSON calibrators via `POST /api/v1/models` with mandatory SHA-256 digest checks.
  - `system_admin`: inspect append-only `audit_logs` via `GET /api/v1/audit-logs`, execute audited retention purges via `POST /api/v1/admin/retention-purge`.
- **Audit & Retention:** Every upload, quality failure, checkpoint verification, API read, purge action, and run completion appends an immutable row to `audit_logs` (enforced via `REVOKE UPDATE, DELETE, TRUNCATE` and `trg_audit_logs_immutable`). Raw `WAV` streams default to configurable lifecycle tiering and raw-object purge after **`90` days post-closeout** (`purge_due_at`, stamped on `purged_at`) using tombstoned storage removal while preserving `recording_sessions` metadata, `audit_logs`, and SHA-256 provenance digests without FK cascade failure.
