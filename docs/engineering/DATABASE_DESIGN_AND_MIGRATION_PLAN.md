# DATABASE DESIGN AND MIGRATION PLAN (POSTGRESQL + FLYWAY)

- **Target Engine:** PostgreSQL 16+ (local workstation CLI verified: **`psql (PostgreSQL) 19.0`**; isolated Docker Compose instance `postgres:16-alpine` or `postgres:17-alpine` distinct from SOMNISENSE Basic's `somnisense_postgres_data` volume).
- **Schema Governance:** Strictly implements the 9-table architecture finalized in [PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md), managed exclusively via versioned Flyway migrations under `backend/src/main/resources/db/migration/`.

---

## 1. Role Separation & Security Model

To enforce `audit_logs` append-only immutability meaningfully:
1. **`somnisense_migrator`:** Owns tables, sequences, triggers, and indexes; executes Flyway migrations (`V1`–`Vn`). Never used by the running Spring Boot application pool.
2. **`somnisense_app` (`NOSUPERUSER NOCREATEDB NOCREATEROLE`):** Runtime least-privilege role used by Spring Boot HikariCP pool. Granted `SELECT, INSERT, UPDATE` on operational and model tables, `DELETE` strictly limited to `session_reviewer_assignments` and `predicted_event_intervals` (revoked from `patients`, `recording_sessions`, `stream_assets`, `signal_quality_assessments`, `model_versions`, `prediction_runs` in `V4`), and `SELECT, INSERT` ONLY on `audit_logs` plus `USAGE, SELECT` on `audit_logs_audit_id_seq` (`REVOKE UPDATE, DELETE, TRUNCATE ON audit_logs FROM PUBLIC, somnisense_app`).
3. **Zero Raw PHI/PII:** `patients.patient_pseudonym` strictly enforces `CHECK (patient_pseudonym ~ '^ADV_[A-Z]+_[0-9]{4,}$')`. Real identity crosswalks never enter PostgreSQL.

---

## 2. Concrete Table-by-Table Migration Breakdown (`V1__initial_core_schema.sql`)

| # | Table | Primary Key & Foreign Keys | Key Constraints & Indices |
|---|---|---|---|
| 1 | `patients` | PK `patient_id UUID` | `patient_pseudonym TEXT UNIQUE`, `cohort_origin TEXT NOT NULL` |
| 2 | `recording_sessions` | PK `session_id UUID`; FK `patient_id -> patients ON DELETE RESTRICT` | `owner_subject TEXT NOT NULL`; `lifecycle_status` `CHECK` (`CREATED`, `UPLOADING`, `STREAM_VALIDATED`, `SYNC_AUDITED`, `READY`, `FAILED`, `ARCHIVED` — non-empty valid-header streams with 0% valid QC samples transition to `READY`, not `FAILED`); `sync_contract` `CHECK`; `sync_slope > 0.0` (or `NULL`); `duration_seconds >= 0.0`; `purge_due_at`, `purged_at`; Index `(owner_subject, lifecycle_status)` |
| 3 | `session_reviewer_assignments` | PK `assignment_id UUID`; FK `session_id -> recording_sessions ON DELETE CASCADE` | `UNIQUE (session_id, reviewer_subject)` (BOLA/IDOR enforcement for `clinician_reviewer`); Index `(reviewer_subject)` |
| 4 | `stream_assets` | PK `asset_id UUID`; FK `session_id -> recording_sessions ON DELETE CASCADE` | `stream_kind` `CHECK` (`RAW_AUDIO_WAV`, `SPO2_1HZ_CSV`, `HR_1HZ_CSV`, `ANNOTATIONS_JSON`); `sha256_hex CHAR(64) CHECK (~ '^[a-f0-9]{64}$')`; `byte_size > 0`; `UNIQUE (session_id, stream_kind)` |
| 5 | `signal_quality_assessments` | PK `qc_id UUID`; FK `session_id -> recording_sessions ON DELETE CASCADE` | `qc_schema_version`, `valid_audio_pct`, `valid_spo2_pct`, `clipped_masked_pct` (`0.0..100.0`), `feature_quantiles JSONB`; Index `(session_id, assessed_at DESC)` |
| 6 | `model_versions` | PK `model_version_id UUID` | `model_tag UNIQUE`; `calibration_kind` `CHECK` (`'none'`, `'temperature_only'`, `'platt'`, `'isotonic'`, `'cubic_logit'`); `bundle_sha256 CHAR(64)`; optional `calibrator_sha256 CHAR(64)`; `manifest_uri`; `active_for_research BOOLEAN` |
| 7 | `prediction_runs` | PK `run_id UUID`; FK `session_id -> recording_sessions ON DELETE CASCADE`, `model_version_id -> model_versions` | `job_status` `CHECK` (9 states); `calibration_status` `CHECK` (`CALIBRATED_TRAIN_ONLY`, `UNCALIBRATED_RAW`); `sync_contract_used`; `operating_regime` `CHECK` (`MAXF1`, `FA_LE_10`, `FA_LE_5`, `FA_LE_5_CONSERVATIVE`); `qc_rule_profile` (`R6_Composite_Hardened6B` default); `apply_quality_safety_rules BOOLEAN`; `calibrator_sha256 CHAR(64)`; `hysteresis_config JSONB`; `hard_quality_masked_reasons JSONB NOT NULL DEFAULT '[]'`; `output_npz_uri`; `output_npz_sha256 CHAR(64)`; `abstain_pct`, `audio_active_pct`, `spo2_active_pct`, `mean_gate_phys`, `mean_gate_audio`, `max_gate_audio_observed REAL`, `event_rate_per_valid_hour`, `error_code`; Index `(session_id, created_at DESC)` |
| 8 | `predicted_event_intervals` | PK `interval_id UUID`; FK `run_id -> prediction_runs ON DELETE CASCADE` | `onset_rel_s >= 0.0`; `offset_rel_s > onset_rel_s`; `peak_prob`, `mean_prob` (`0.0..1.0`); `used_audio_branch BOOLEAN`; Index `(run_id, onset_rel_s)` |
| 9 | `audit_logs` | PK `audit_id BIGSERIAL` | `actor_subject`, `actor_role`, `action_type`, `target_resource` (logical IDs only), `request_id UUID`, `outcome IN ('ALLOW','DENY','ERROR')`, `occurred_at`; **Append-only DB triggers `trg_audit_logs_immutable` (`BEFORE UPDATE OR DELETE FOR EACH ROW`) AND `trg_audit_logs_no_truncate` (`BEFORE TRUNCATE FOR EACH STATEMENT`)**; Index `(occurred_at DESC)`, `(actor_subject, action_type)` |

---

## 3. Planned Migration Sequence (`V1`–`V3`)

1. **`V1__initial_core_schema.sql`:** `pgcrypto`, all `9` tables, `CHECK` constraints (including lowercase `'^[a-f0-9]{64}$'` SHA-256 regexes and `offset_rel_s > onset_rel_s`), B-tree query indexes, `trg_audit_logs_immutable`, and `trg_audit_logs_no_truncate` (`BEFORE TRUNCATE`).
2. **`V2__roles_and_seed_models.sql`:** Configures least-privilege permissions for `somnisense_app` (`NOSUPERUSER NOCREATEDB NOCREATEROLE`, `USAGE, SELECT` on `audit_logs_audit_id_seq`, `REVOKE UPDATE, DELETE, TRUNCATE`) and seeds baseline non-production registry placeholder (`active_for_research = false` until ML Operator signs real bundle SHA-256).
3. **`V3__retention_and_timeline_constraints.sql`:** Adds `CHECK` preventing `purged_at < ingested_at`, index on `recording_sessions(purge_due_at) WHERE purged_at IS NULL`, complete `cohort_origin IN ('APSAA_V2','SCIENCEDB_19070','MESA','UCDDB','OSASUD','SYNTHETIC_SIM')` constraint, **and direct table-level `CHECK ((cohort_origin = 'SYNTHETIC_SIM') = (patient_pseudonym ~ '^ADV_SIM_[0-9]{4,}$'))` on `patients`** (so mismatched real/synthetic identities cannot exist even before session creation).
4. **`V4__tighten_app_role_privileges.sql`:** Revokes over-broad `DELETE` grants from `somnisense_app` on `patients`, `recording_sessions`, `stream_assets`, `signal_quality_assessments`, `model_versions`, and `prediction_runs`, leaving `DELETE` only on `session_reviewer_assignments` and `predicted_event_intervals`.

---

## 4. Storage Separation Boundary (Relational vs. Binary Object Store)

- **PostgreSQL stores ONLY:** pseudonymous metadata, QC aggregate quantiles, immutable run parameters/SHA-256 digests, event intervals (~`50–300` rows/night), and audit logs.
- **PostgreSQL NEVER stores:** raw `PCM16 WAV` waveforms, `4 Hz` Log-Mel matrices, host filesystem paths (`I:\...`), or `86,400+` row per-second timeseries arrays in BLOB columns. `stream_assets.storage_uri` and `prediction_runs.output_npz_uri` persist **strictly relative logical storage keys** resolved by Spring Boot / FastAPI against the configured storage root; dense `1 Hz` timelines live in `.npz` (`allow_pickle=False`) files verified against `prediction_runs.output_npz_sha256` (no unimplemented SSE-KMS claimed on local filesystem dev storage).

---

## 5. Isolation From SOMNISENSE Basic

- Dedicated Docker volume `somnisense_advanced_pgdata`, dedicated DB name `somnisense_advanced`, dedicated TCP host port (e.g. `5434:5432` to avoid colliding with Basic or host PostgreSQL on `5432`).
- Zero shared schemas, tables, or migration histories with Basic's `V1`–`V8`.
