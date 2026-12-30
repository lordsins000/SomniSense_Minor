# ENGINEERING BASELINE AUDIT — SOMNISENSE ADVANCED

- **Date:** 4 December 2026
- **Audit Scope:** Strictly read-only inspection of `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED`, installed host toolchains, `.venv` packages, and verified external artifact layouts under `I:\SOMNISENSE_ADVANCED_DATA\`.
- **Non-Interference Compliance:** Zero existing files modified; zero Phase 6B research files/checkpoints/configs altered; zero `SOMNISENSE Basic` files edited; zero commits or external uploads.

---

## 1. Executive Reality Check: What Exists vs. What Must Be Built

`SOMNISENSE_ADVANCED` currently contains **exclusively the offline/causal AI research library and scientific documentation**. **No application runtime layer exists yet** inside the repository:

| Workstream | Current Repo State | Target Architecture Reference | Implementation Readiness Gap |
|---|---|---|---|
| **Python ML Research Core (`src/somnisense_advanced/`)** | **Implemented** (`18` non-`__init__.py` modules / `25` `.py` files, `11` pytest test files, `64` tests) | `causal_sequence.py`, `audio_causal.py`, `audio_quality_phase6b.py`, `causal_temporal.py`, `audio_baselines.py`, `multimodal_fusion_phase6a.py`, `calibration_phase6b.py`, `postprocessing.py` | Reusable for offline/batch FastAPI inference **only if** wrapped with stateful buffering, package extras (`fastapi`, `uvicorn`, `pydantic`), and pinned bundle assembly (`torch==2.11.0+cu128` missing from `pyproject.toml`) |
| **Spring Boot Backend** | **Absent (`0` files)** | [PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md) | Missing completely: `backend/` Maven project + wrapper (`mvnw`), Java 21 Spring Boot `4.2.0` service, Security/OIDC/RBAC, Flyway runner, storage & FastAPI client |
| **PostgreSQL & Migrations** | **Absent (`0` SQL files)** | 9-table DDL in `PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md` | `psql 19.0` CLI installed locally, Docker `29.9.3` installed; missing `docker-compose.yml` DB service, Flyway `V1__...` migrations, `app_user` role separation (`audit_logs` owner vs runtime role) |
| **React Frontend SPA** | **Absent (`0` files)** | Non-diagnostic Researcher / Clinician UI (`Node v26.13.1`, `npm 11.20.0` installed) | Missing completely: `frontend/` Vite + React + TypeScript + Tailwind + Recharts app, auth guard, session upload, timeline chart, QC/gate telemetry views |
| **FastAPI Model Inference Service** | **Absent (`0` files)** | Decoupled inference worker/service | `fastapi`, `uvicorn`, `pydantic`, `python-multipart`, `httpx` **not installed** in `.venv` or `pyproject.toml` |
| **Virtual Simulator** | **Absent (`0` files)** | Tier-3 Synthetic Data role in [DATA_GOVERNANCE_AND_AI_TOOL_POLICY.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/ethics/DATA_GOVERNANCE_AND_AI_TOOL_POLICY.md) | Missing completely: synthetic multimodal (`SpO2` 1 Hz + `4000 Hz` PCM16 WAV) scenario & fault-injection generator + streaming harness |

---

## 2. Exact Inspected Repository Inventory

### 2.1 Python Package (`src/somnisense_advanced/`)

| Module | Verified Symbols / Contract | Reusability Assessment for App Services |
|---|---|---|
| [`data/readers/apsaa.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/apsaa.py) | `ApsaaReader`, `Apsaa1HzData`, `CAUSAL_3HZ_TO_1HZ_FIR7` | Dataset-specific offline reader (`APSAA.zip`); **do not couple** runtime API ingestion to zip archive readers |
| [`data/readers/sciencedb19070.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/sciencedb19070.py) | `PhysiologicalSeries`, `AnnotationBundle`, `CanonicalEvent`, `WavHeaderInfo`, `parse_wav_header_bytes` | **`parse_wav_header_bytes` & `CanonicalEvent` directly reusable** for WAV PCM16 validation and domain DTOs |
| [`data/audio_sync.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/audio_sync.py) | `StreamingAudioQualitySummary`, `ApsaaAffineSyncResult`, `summarize_pcm16_stream` | **Directly reusable** (`O(T/fs)` streaming WAV quality pass) |
| [`preprocessing/phys_pipeline.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/preprocessing/phys_pipeline.py) | `SignalQualityReport`, `preprocess_physiological_series`, `merge_intervals` | Reusable interval helpers; `preprocess_physiological_series` handles NaN/out-of-range + short gaps |
| [`preprocessing/causal_sequence.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/preprocessing/causal_sequence.py) | `CausalPatientSequence`, `extract_causal_1hz_patient_sequence`, `_causal_trailing_valid_frac` | **Reusable if adapted**: masks `SpO2 < 50 or > 100` to `NaN` (`0.0 s` lookahead); requires `AnnotationBundle` wrapper when annotations are optional |
| [`features/audio_causal.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_causal.py) | `CausalAudioConfig`, `resample_audio_onto_reference_1hz_timeline`, `extract_causal_audio_features` | **Critical contract finding:** `CausalAudioConfig` operates at **`4000 Hz`** (`subframe_s=0.25`, `n_mels=40`, `f_min_hz=40.0`, `f_max_hz=1900.0`), *not* the `16 kHz` / `64`-mel Phase 1 target prose |
| [`features/audio_quality_phase6b.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_quality_phase6b.py) | `PHASE6B_QC_TEMPORAL_SUPPORT_S` (`24` features), `extract_causal_audio_quality_6b(..., include_mel_4hz=True)`, `evaluate_audio_quality_rule_mask` | **Directly reusable** for FastAPI session inference; **caveat:** returns `mel_4hz=None` if `n_1hz == 0` (`< 1 s` input), and requires `>= 150 s` causal history for settled `noise_floor_jump_30s_vs_120s` |
| [`models/causal_temporal.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/causal_temporal.py) | `CausalCNN1D`, `build_standardized_channels`, `save_oof_predictions_atomic`, `load_frozen_causal_artifact` | **Wrap with symlink/path-containment + external SHA-256 check**: `load_frozen_causal_artifact` uses `weights_only=True` & local manifest JSON only, lacking symlink/external-digest guards; runtime `.npz` timeline needs extended writer beyond `save_oof_predictions_atomic` |
| [`models/audio_baselines.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/audio_baselines.py) | `CausalAudioMelCNN1D` (`n_mels=40`, `hidden_channels=32`, `RF=241` @ `4 Hz` = `60.25 s`) | **Reusable via explicit wrapper**: `audio_mel_cnn.pt` + `audio_norm_and_cal.json` (`mel_mean[40]`, `mel_std[40]`, `platt_slope`, `platt_intercept`, `weights_sha256`) live per fold (`weights_only=True` + external digest verify) |
| [`models/multimodal_fusion.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion.py) | `FUSION_QC_COLUMNS` (`7` cols), `safe_masked_logits` | **Explicit named 30 s bridge required:** `DualPath` consumes `FUSION_QC_COLUMNS` (`[qc6b_clip_frac_30s_rail, qc6b_zero_frac_30s, qc6b_silent_frac_30s, qc6b_abrupt_jump_frac_30s, qc6b_valid_support_frac_30s, qc6b_db_iqr_30s, spo2_causal_30s_valid_frac]`—**not** `features_1hz[:, :6]`, which are `1 s` indicators), while `R6`/`R7` gates `audio_mask` via the `24` `qc6b_*` matrix |
| [`models/multimodal_fusion_phase6a.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion_phase6a.py) | `FusionPredictionOutput`, `apply_hard_safety_masks`, `load_phase6a_fusion_checkpoint`, `reconstruct_events_audio_priority_causal` | **Directly reusable**: `weights_only=True`, pre-resolve symlink guard, explicit `abstain_mask`, bounded `gate_phys` / `gate_audio` in `[0, g_max]` (note M1 uses `reconstruct_events_from_1hz_probs` from `postprocessing.py`) |
| [`models/calibration_phase6b.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/calibration_phase6b.py) | `FittedCalibrator6B`, `load_phase6b_calibrator_json` | **Directly reusable**: pure JSON (`"schema_version": "1.0.0"`), canonical JSON SHA-256 verification (`allow_nan=False`, symlink check) |
| [`evaluation/postprocessing.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/evaluation/postprocessing.py) | `HysteresisConfig`, `causal_moving_average_1hz`, `reconstruct_events_from_1hz_probs` | **Directly reusable**: deterministic causal event interval reconstruction resetting cleanly on gaps `> 1.5 s` |

---

## 3. Verified Host Toolchains & Python Environment Gaps

Verified directly via CLI checks on 4 December 2026:

| Component | Inspected Version / Status | Critical Engineering Impact |
|---|---|---|
| **Java / JDK** | Temurin OpenJDK `21.0.13+9-LTS` (`java` + `javac`) | Compatible with Spring Boot **`4.2.0`** Java 21 baseline (and Boot `4.2.0` starters already cached in `.m2\repository`) |
| **Build Tool (`mvn` / `gradle`)** | **`NOT_FOUND`** globally on `PATH` | Spring Boot module MUST embed Maven Wrapper (`mvnw.cmd` / `mvnw`) or require Maven `3.9+` setup in bootstrap |
| **Node.js / npm / pnpm** | `node v26.13.1`, `npm 11.20.0` (`pnpm` `NOT_FOUND`) | Use **`npm`** (`package-lock.json`) for the Vite + React frontend; Node 26 verified compatibility check needed for Vite/Tailwind plugins |
| **PostgreSQL / Docker** | `psql (PostgreSQL) 19.0` CLI; `Docker version 29.9.3` (note `~/.docker/config.json` sandbox ACL) | Local PostgreSQL 19 client matches target PostgreSQL 16–19; Docker Desktop/Engine usable for Compose stack outside restrictive sandbox |
| **Python `.venv`** | Python `3.12.16` (`uv`), `torch 2.11.0+cu128`, `numpy 2.5.5`, `scikit-learn 1.9.1`, `scipy 1.18.1`, `soundfile 0.14.0` | **Gap 1:** `torch==2.11.0+cu128` is installed in `.venv` via `uv pip install` but **undeclared in `pyproject.toml`/`uv.lock`**. **Gap 2:** `fastapi`, `uvicorn`, `pydantic`, `python-multipart`, `httpx` are **not installed** |

---

## 4. Architecture & Artifact Discrepancies Identified During Audit

1. **`4000 Hz` vs `16 kHz` Acoustic Sample Rate Drift:** `ADVANCED_TARGET_ARCHITECTURE.md` planned `16 kHz` / `64` Mel bins in Phase 1, whereas implemented Phase 5C–6B research models (`CausalAudioConfig`, `CausalAudioMelCNN1D`) strictly expect **`4000 Hz` mono PCM16** (`40` Mel bins, `0.25 s` subframes). **FastAPI and Virtual Simulator MUST target `4000 Hz` (resampling higher-rate `16 kHz`/`48 kHz` inputs causally down to `4000 Hz` mono if accepted) rather than feeding `16 kHz` directly.**
2. **Fold-Indexed Checkpoints & Per-Patient Hysteresis File vs. Runtime Bundle:** On `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\phase6a\checkpoints\` and `phase6b\checkpoints\`, Phase 6A (`audio_mel_cnn.pt`, `bounded_gate_weights.pt`, `dual_path_boundary_weights.pt`) and Phase 6B (`calibrator_platt.json`) are partitioned across **`fold_0`..`fold_3`** (`cal_platt` slopes `0.8298, 0.8232, 0.7916, 0.6360`), while `hyst_platt_maxf1.json` sits at the `phase6b\checkpoints\` root keyed by APSAA pseudonym (`ADV_APSAA_0001`..`0032`) with `3` distinct configs and no files for `FA_LE_10`, `FA_LE_5`, or `FA_LE_5_CONSERVATIVE`. Neither single-fold selection nor 4-fold averaging has yet been validated on an unseen external holdout cohort. FastAPI must keep inference behind an explicit interface targeting a deterministic runtime bundle manifest without modifying original checkpoints or fabricating predictions.
3. **Unauthenticated Direct Execution vs Synchronous Batch HTTP:** Phase 6B architecture specifies asynchronous queued jobs (`QUEUED -> COMPLETED/ABSTAINED_FULL/FAILED`) because multi-hour full-night feature extraction + inference takes seconds to minutes, while `CausalAudioMelCNN1D` also takes `< 50 ms` on single `60–120 s` rolling windows for simulator streaming. Both async session-run endpoints and stateless/buffered simulator scoring need clear contract boundaries.
4. **SQL Trigger vs ORM/Flyway Role Separation:** `PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md` specifies `REVOKE UPDATE, DELETE, TRUNCATE ON audit_logs FROM PUBLIC` + `trg_audit_logs_immutable`. Application runtime DB connections must use a least-privilege role (`somnisense_app`) distinct from the Flyway migration owner role (`somnisense_migrator`) so runtime compromise cannot alter triggers or schemas.
