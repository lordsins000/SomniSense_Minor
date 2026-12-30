# API AND DATA CONTRACT PLAN — SOMNISENSE ADVANCED

- **Contract Authority:** Unifies [PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md) with actual inspected Python research data models (`CausalAudioConfig`, `CausalAudioQuality6BOutput`, `FusionPredictionOutput`, `FittedCalibrator6B`, `HysteresisConfig`).
- **Scope Rule:** All DTOs carry explicit non-clinical prototype metadata (`"research_disclaimer": "NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY"`), reject `NaN`/`Infinity` JSON floats (`allow_nan=False`), and separate Tier-3 `SYNTHETIC_SIM` records from Tier-1 real cohorts cleanly.

---

## 1. End-to-End Integration Architecture

```mermaid
flowchart LR
    React["React SPA (Vite + TS)"] -->|"HTTPS / JSON + OIDC JWT"| SB["Spring Boot 4.2.0 Gateway (:8080 / :8081 local)"]
    SB -->|"Internal Service HTTP + X-Internal-Service-Token"| Sim["Virtual Simulator (:8091, Internal Only)"]
    SB -->|"JDBC + Flyway"| PG[("PostgreSQL (:5434)")]
    SB -->|"Logical Storage Keys (Path Containment + SHA-256)"| OBJ[("Storage Root (I:\\app_storage\\ or Container Mount)")]
    SB -->|"Bounded Async Dispatcher -> X-Internal-Service-Token"| FA["FastAPI AI Service (:8090, Internal Only)"]
    FA -->|"SHA-256 + weights_only=True + No Symlinks"| CKPT["Deterministic Runtime Bundle (I:\\runtime_bundles\\)"]
    FA -->|"Read/Write allow_pickle=False .npz (Logical Key)"| OBJ
```

---

## 2. Public REST API (`/api/v1`) — React-Facing Gateway (Spring Boot)

> **Wire Naming Convention (Reconciled via ADR-001 Decision B):** Public `/api/v1/*` JSON request/response payloads served by Spring Boot (and published via `/v3/api-docs`) use idiomatic **`camelCase`** property names (e.g., `patientPseudonym`, `cohortOrigin`, `researchDisclaimer`, `sha256Hex`, `modelTag`), whereas internal `/internal/v1/*` FastAPI/Simulator JSON (§3) uses `snake_case`. Enum string literals match PostgreSQL constraints (`SYNTHETIC_SIM`, `platt`, etc.).

1. **`GET /api/v1/sessions` & `GET /api/v1/sessions/{sessionId}`** (`researcher_analyst` owner, `clinician_reviewer` assigned only) — List/fetch BOLA-filtered sessions, `lifecycleStatus`, and `cohortOrigin`.
2. **`POST /api/v1/sessions`** (`researcher_analyst`) — Creates pseudonymous `recording_sessions` row (`patient_pseudonym`, `cohort_origin`, `sync_contract`, `sync_slope`, `sync_intercept_s`, `duration_seconds`). Enforces `^ADV_[A-Z]+_[0-9]{4,}$` and strict binding `SYNTHETIC_SIM <-> ^ADV_SIM_[0-9]{4,}$`.
3. **`PUT /api/v1/sessions/{session_id}/assignments` & `DELETE /api/v1/sessions/{session_id}/assignments/{reviewer_subject}`** (`researcher_analyst` owner or `system_admin`) — Grants/revokes read-only `clinician_reviewer` assignment in `session_reviewer_assignments`.
4. **`PUT /api/v1/sessions/{session_id}/streams/{stream_kind}`** (`researcher_analyst`, owner) — `stream_kind ∈ {RAW_AUDIO_WAV, SPO2_1HZ_CSV, HR_1HZ_CSV, ANNOTATIONS_JSON}`. Enforces `<= 2 GiB`, computes streaming SHA-256, checks WAV RIFF/PCM16 header bytes, transitions syntactically valid non-empty streams to `STREAM_VALIDATED`.
5. **`POST /api/v1/sessions/{session_id}/quality-check` & `GET /api/v1/sessions/{session_id}/quality`** (`POST`: `researcher_analyst` owner; `GET`: owner or assigned `clinician_reviewer`) — Triggers/reads `signal_quality_assessments` (`24` `qc6b_*` quantiles); transitions valid non-empty streams (`n_samples > 0`, even if 100% `NaN`) to `READY`.
6. **`GET /api/v1/sessions/{session_id}/runs` & `POST /api/v1/sessions/{session_id}/runs`** (`GET`: owner or assigned `clinician_reviewer`; `POST`: `researcher_analyst` owner) — List session runs or enqueue inference (`202 Accepted` returning `{ run_id, job_status: "QUEUED" }`). Request body:
   - `model_tag`: string
   - `operating_regime`: `MAXF1 | FA_LE_10 | FA_LE_5 | FA_LE_5_CONSERVATIVE`
   - `qc_rule_profile`: `R6_Composite_Hardened6B | R7_Composite_Plus_FloorJump120s | R0_Phase6A_Rail01`
   - `apply_quality_safety_rules`: boolean (default `true`)
   - `calibration_mode`: `CALIBRATED_TRAIN_ONLY | UNCALIBRATED_RAW`
7. **`GET /api/v1/runs/{run_id}`** (`researcher_analyst` owner, `clinician_reviewer` assigned) — Full run status (`QUEUED`..`COMPLETED`/`ABSTAINED_FULL`/`FAILED`), sanitized `error_code`, provenance (`bundle_sha256`, `calibrator_sha256`, lowercase `calibration_kind` — zero internal paths/URIs exposed), `modality_availability` (`abstain_pct`, persisted `hard_quality_masked_reasons` across all 4 `R6` predicates), `gate_telemetry` (including `max_gate_audio_observed`), `hysteresis`, and `summary` (`total_valid_hours`, `n_predicted_events`, `event_rate_per_valid_hour`).
8. **`GET /api/v1/runs/{run_id}/events?page=0&size=100`** (`researcher_analyst` owner, `clinician_reviewer` assigned) — Paginated `predicted_event_intervals`.
9. **`GET /api/v1/runs/{run_id}/timeline?start_s=0&end_s=3600&step_s=1`** (`researcher_analyst` owner, `clinician_reviewer` assigned) — Windowed slice proxy (`1 Hz` arrays sliced cleanly via FastAPI; `null` wherever `abstain_mask=True` or `SpO2` missing).
10. **`POST /api/v1/simulator/scenarios` & `GET /api/v1/simulator/scenarios`** (`researcher_analyst` only) — Gateway-proxied simulator trigger creating an owned `SYNTHETIC_SIM` session (`ADV_SIM_xxxx`), ingesting generated streams, and returning `{ session_id, injected_event_intervals_rel_s, injected_faults }`.
11. **`GET /api/v1/models`** (`all authenticated`, sanitized without raw `manifest_uri`) & **`POST /api/v1/models`** (`ml_operator`, validating canonical containment in `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\`).
12. **`GET /api/v1/audit-logs`** & **`POST /api/v1/admin/retention-purge`** (`system_admin`) — Immutable audit query & `90`-day raw-stream purge execution.

---

## 3. FastAPI Internal Service Boundaries (`/internal/v1` on `:8090` & `:8091`)

Bound strictly to loopback / Docker internal bridge network; EVERY request requires verified **`X-Internal-Service-Token`** compared via `hmac.compare_digest` and canonical URI/path containment inside `I:\SOMNISENSE_ADVANCED_DATA\app_storage\` (artifacts) or `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\` (checkpoints), rejecting symlinks, `..`, `F:\`, and non-file URIs:

| Endpoint | Direction | Payload & Contract Guarantees |
|---|---|---|
| `GET /internal/v1/health` | Spring Boot -> FastAPI `:8090` | Returns loaded model tags, pinned `bundle_sha256`, Torch device (`cpu`/`cuda`), `allow_pickle=False` readiness |
| `POST /internal/v1/quality-audit` | Spring Boot -> FastAPI `:8090` | Input: `{ session_id, audio_uri?, spo2_uri?, sync_slope, sync_intercept_s, qc_rule_profile }`. Runs streamed `summarize_pcm16_stream` + `extract_causal_audio_quality_6b(..., include_mel_4hz=False)` returning `valid_audio_pct`, `valid_spo2_pct`, `clipped_masked_pct`, `feature_quantiles` (`24` indicators) |
| `POST /internal/v1/infer` | Spring Boot -> FastAPI `:8090` | Input: `{ run_id, session_id, assets: {raw_audio_uri?, spo2_uri?}, sync_slope, sync_intercept_s, model_tag, bundle_sha256, calibrator_sha256, qc_rule_profile, apply_quality_safety_rules, operating_regime, calibration_mode, output_npz_uri }`. Applies causal affine alignment (`resample_audio_onto_reference_1hz_timeline` when `sync_slope != 1.0` or `sync_intercept_s != 0.0`), resamples non-4 kHz WAV causally to `4000 Hz` mono if needed, verifies all external SHA-256 digests (`weights_only=True`, no symlinks), runs `CausalCNN1D` (`SpO2` only) + `CausalAudioMelCNN1D` + `R6/R7` mask + `DualPathBoundaryFusion` + `FittedCalibrator6B` (`valid_pred_mask` only) + `reconstruct_events_from_1hz_probs`, writes runtime `.npz` (`t_rel_s`, `spo2_1hz`, `probs`, `abstain_mask`, `gate_phys`, `gate_audio`, `phys_mask_effective`, `audio_mask_effective`, `allow_pickle=False`) atomically, returns summary (`hard_quality_masked_reasons`, `max_gate_audio_observed`, event intervals, `output_npz_sha256`) |
| `POST /internal/v1/timeline-slice` | Spring Boot -> FastAPI `:8090` | Input: `{ output_npz_uri, expected_sha256, start_s, end_s, step_s }`. Verifies `.npz` SHA-256 + containment before `np.load(..., allow_pickle=False)` and converts ALL non-finite floats (missing `spo2_1hz` `NaN`s AND `abstain_mask=True` `probs`) cleanly to JSON `null` (`allow_nan=False`) |
| `POST /internal/v1/simulate` | Spring Boot -> Simulator `:8091` | Input: `{ scenario_id, seed, duration_s, output_dir_uri }`. Generates `4000 Hz` PCM16 WAV + `1 Hz` `SpO2` CSV inside contained temp session staging path, returning `{ audio_path, spo2_path, sha256s, injected_event_intervals_rel_s, injected_faults }` |

---

## 4. Shared Canonical Data Contracts (Cross-Service Parity Rules)

1. **Temporal Alignment Contract:** Everything exchanged across Simulator, Spring Boot, PostgreSQL, FastAPI, and React uses **strictly relative seconds `t_rel_s >= 0.0`** from session start (`Contract A/B` sync already applied prior to 1 Hz alignment). Raw clock timestamps never leak PII.
2. **Acoustic Format Contract:** Canonical inference rate is **`4000 Hz` mono signed PCM16 WAV** (`CausalAudioConfig.sample_rate_hz = 4000`). Simulator generates `4000 Hz` directly (with optional `16000 Hz` export flag for testing causal anti-aliased downsampling).
3. **Probability & Abstention Serialization (`FusionPredictionOutput`):**
   - Backend internal arrays preserve both `probs_filled` (neutral `0.5` where `abstain_mask == True`) and `abstain_mask`.
   - REST JSON `/timeline` serializes `probs[i] = null` whenever `abstain_mask[i] == true` so React **explicitly renders an "Abstained / No Valid Modality" band** instead of falsely plotting `0.5` confidence.
4. **QC Feature Vector Alignment:** FastAPI extracts the canonical `24` features (`PHASE6B_QC_TEMPORAL_SUPPORT_S`), applies `evaluate_audio_quality_rule_mask(..., R6/R7)` when `apply_quality_safety_rules == true` to modulate `audio_mask`, and maps `[qc6b_clip_frac_30s_rail, qc6b_zero_frac_30s, qc6b_silent_frac_30s, qc6b_abrupt_jump_frac_30s, qc6b_valid_support_frac_30s, qc6b_db_iqr_30s, spo2_causal_30s_valid_frac]` cleanly into `FUSION_QC_COLUMNS` (`7` columns) for `DualPath.predict_safe(...)`.
5. **Calibration Enum Parity:** PostgreSQL `model_versions.calibration_kind` and JSON API payloads both use strictly **lowercase** identifiers: `'none'`, `'temperature_only'`, `'platt'`, `'isotonic'`, `'cubic_logit'` matching `calibration_phase6b.py`.
6. **Artifact Security Invariant:** FastAPI validates canonical JSON `payload_sha256`, `.pt` `weights_sha256` (`weights_only=True`), and rejects symlinks prior to loading any checkpoint. No `pickle`/`joblib` artifacts exist anywhere in the runtime inference path.
