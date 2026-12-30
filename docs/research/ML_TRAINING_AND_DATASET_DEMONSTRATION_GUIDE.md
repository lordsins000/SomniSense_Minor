# ML Training and Dataset Demonstration Guide (Academic Review)

**Product Scope:** `NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`  
**Canonical Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Audience:** Project Lead and faculty evaluator reviewing the implemented ML code, localized datasets, experiment artifacts, and frozen `P6B_Hardened6B_DualPath_PlattCal_v1` inference bundle.

> **Academic Honesty Notice:** This repository contains **complete inference, quality-audit, feature-extraction, data-reader, fusion, calibration, evaluation, and zero-pickle checkpoint serialization libraries**, plus **saved experiment checkpoints and OOF prediction arrays**. It does **not** currently contain top-level PyTorch training CLI runners or full raw training archives (`ScienceDB_19070.zip`, `APSAA.zip`). Full model retraining from scratch **cannot** be executed from this repository alone.

---

## 1. End-to-End Architecture & Pipeline Diagram

```mermaid
flowchart LR
    subgraph Inputs["Recording Inputs (CONTRACT_A_RETROSPECTIVE)"]
        WAV["PCM16 Mono WAV Audio\n(resampled to 4,000 Hz)"]
        CSV["1 Hz SpO2 CSV\n(relative seconds, no interpolation)"]
    end

    subgraph Pre["Preprocessing & Causal Features"]
        MEL["Causal 4 Hz Log-Mel\n40 bins, 40-1900 Hz\n(audio_causal.py)"]
        QC["SQE v1.0.1 Trailing QC\n24 features, 1s/30s/60s/120s\n(audio_quality_phase6b.py)"]
        PHYS["Standardized 1 Hz SpO2\n[spo2_z, spo2_valid_mask]\n(causal_sequence.py)"]
    end

    subgraph Models["Frozen Multimodal Fusion (4-Fold Paired)"]
        PCNN["P4B-02 CausalCNN1D\n116,609 params (ScienceDB 19070)"]
        ACNN["CausalAudioMelCNN1D\n60.25 s receptive field (APSAA v2.0)"]
        GATE["BoundedQualityGateFusion\n7 QC columns"]
        DUAL["DualPathBoundaryFusion"]
    end

    subgraph Cal["Calibration, Abstention & Post-Processing"]
        PLATT["Per-Fold Platt Calibrator\nPure JSON + SHA-256 (0 pickle)"]
        ABST["Hard Safety Masking (R6/R7)\n& Causal Hysteresis"]
        OUT["Calibrated 1 Hz Probabilities,\nEvent Intervals & Abstention"]
    end

    WAV --> MEL --> ACNN
    WAV --> QC --> GATE
    CSV --> PHYS --> PCNN
    CSV --> QC
    PCNN --> GATE --> DUAL
    ACNN --> GATE
    DUAL --> PLATT --> ABST --> OUT
```

---

## 2. Localized Datasets Walkthrough (`data/datasets/`)

Manifest: [`data/datasets/DATASET_MANIFEST.json`](../../data/datasets/DATASET_MANIFEST.json)

### 2.1 UCDDB 2-Subject Pilot (`data/datasets/ucddb_pilot/`)

- **License / Source:** `ODC-By v1.0` (St. Vincent's University Hospital / UCD Sleep Apnea Database pilot subset).
- **Files (`8`):** `RECORDS` (`50` lines), `SHA256SUMS.txt` (`8,532` B), `ucddb002.rec` (`28,765,440` B), `ucddb002_respevt.txt` (`9,960` B), `ucddb002_stage.txt` (`2,244` B), `ucddb003.rec` (`33,895,680` B), `ucddb003_respevt.txt` (`24,448` B), `ucddb003_stage.txt` (`2,646` B).
- **Verified EDF/REC header metadata (read via `pyedflib`):**
  - `ucddb002.rec`: `14` signals, duration **`22,470.0 s`** (`6.24 h`).
  - `ucddb003.rec`: `14` signals, duration **`26,478.0 s`** (`7.35 h`). *(Note: channel 8 label in `ucddb003.rec` is spelled `"Soud"` in the original upstream file.)*
  - **Channels & sampling rates:** `Lefteye`, `RightEye`, `EMG` (`64 Hz`, `NV`); `C3A2`, `C4A1`, `ECG` (`128 Hz`, `NV`); `SpO2` (`8 Hz`, `%`), `Sound`/`Soud` (`8 Hz`), `Flow` (`8 Hz`, `L/min`), `Sum`, `ribcage`, `abdo`, `BodyPos` (`8 Hz`), `Pulse` (`8 Hz`, `1/min`).
- **Annotations:**
  - `*_respevt.txt`: Fixed-width respiratory event list (`Time`, `Type` e.g. `HYP-C`, `PB/CS`, `Duration`, desaturation `Low`/`%Drop`, `Snore`, `Arousal`, `B/T`).
  - `*_stage.txt`: Integer sleep-stage epochs (one value per line; leading epochs `"0"`).

### 2.2 OSASUD Processed Tabular NPZ (`data/datasets/osasud_processed/`)

- **License / Source:** `CC0` (non-pickle derived NPZ + original `preprocess_dataset.ipynb` notebook). Raw `dataset_OSAS.pickle` (`3.28 GB`) is **intentionally excluded** under the zero-pickle security policy.
- **File:** `osasud_1hz_tabular.npz` (`3,221,969` bytes, `allow_pickle=False` verified).
- **Verified array schema (`961,357` 1 Hz rows):**

| Array | Shape | Dtype | Finite | NaN | Min | Max |
|---|---|---|---:|---:|---:|---:|
| `patient_id` | `[961357]` | `<U15` | — | — | — | — |
| `t_rel_s` | `[961357]` | `float64` | `961,357` | `0` | `0.0` | `42876.0` |
| `hr_bpm` | `[961357]` | `float32` | `957,813` | `3,544` | `30.0` | `168.0` |
| `spo2_pct` | `[961357]` | `float32` | `828,777` | `132,580` | `60.0` | `100.0` |
| `pi_pct` | `[961357]` | `float32` | `828,102` | `133,255` | `0.06` | `20.0` |
| `rr_rpm` | `[961357]` | `float32` | `942,901` | `18,456` | `5.0` | `36.0` |
| `pvc_per_min` | `[961357]` | `float32` | `957,813` | `3,544` | `0.0` | `123.0` |
| `event` | `[961357]` | `<U17` | — | — | — | — |
| `anomaly` | `[961357]` | `int8` | `961,357` | `0` | `0.0` | `1.0` |

### 2.3 Excluded External Training Cohorts (Documented)

- `ScienceDB_19070.zip` (`39.60 GB`, `CC BY-NC-ND 4.0` conservative) — exceeds safe `C:` headroom once extracted.
- `APSAA.zip` (`3.93 GB` compressed / `7.66 GB` uncompressed) — ethics approval & consent documented in `README.txt`, but **no license/redistribution string exists inside the archive**.
- `dataset_OSAS.pickle` (`3.28 GB`, `CC0`) — rejected under zero-pickle security policy.
- `psg-ipa-1.0.0.zip` (`2.25 GB`, `CC BY 4.0`) & `slpdb-1.0.0.zip` (`0.66 GB`) — optional non-core cohorts.
- All `3` `*_PRIVATE.json` pseudonym maps — **strictly excluded** from `data/` and GitHub.

---

## 3. ML Source Code Walkthrough

| Layer | Repository Path | Key Implemented Components |
|---|---|---|
| **Path Resolution** | [`src/somnisense_advanced/paths.py`](../../src/somnisense_advanced/paths.py) | `SOMNISENSE_PROJECT_ROOT` & 4 project-relative data roots; zero external-drive defaults. |
| **Data Readers & Sync** | [`src/somnisense_advanced/data/`](../../src/somnisense_advanced/data/) | `readers/apsaa.py` (`ApsaaReader`, causal `3 Hz -> 1 Hz` `hamming_fir7`), `readers/sciencedb19070.py` (`ScienceDB19070Reader`), `audio_sync.py` (NCC lag & Huber affine sync). *(No reader modules exist for UCDDB/OSASUD/MESA.)* |
| **Preprocessing** | [`src/somnisense_advanced/preprocessing/`](../../src/somnisense_advanced/preprocessing/) | `phys_pipeline.py` (gap detection, interval merging), `causal_sequence.py` (strictly causal 1 Hz grid, `-1`/`0`/`1` targets). |
| **Features & QC** | [`src/somnisense_advanced/features/`](../../src/somnisense_advanced/features/) | `audio_causal.py` (4 Hz Mel, MFCC, spectral), `audio_quality_phase6b.py` (24 trailing QC indicators across `1s`/`30s`/`60s`/`120s`, rule masks `R0`–`R7`), `physiological.py`. |
| **Models & Fusion** | [`src/somnisense_advanced/models/`](../../src/somnisense_advanced/models/) | `causal_temporal.py` (`CausalCNN1D`, `CausalTCN`, `CausalGRU`, zero-pickle save/load), `audio_baselines.py` (`CausalAudioMelCNN1D`), `multimodal_fusion.py` (`QualityAwareGatedFusion`), `multimodal_fusion_phase6a.py` (`BoundedQualityGateFusion`, `DualPathBoundaryFusion`, hard safety masks), `calibration_phase6b.py` (Platt/temp/isotonic/cubic-logit), `physiological_baselines.py` (LogReg/CatBoost/EBM nested CV). |
| **Evaluation & Post-Proc** | [`src/somnisense_advanced/evaluation/`](../../src/somnisense_advanced/evaluation/) | `metrics.py` (AUROC/AUPRC, patient-clustered bootstrap CIs, event IoU), `calibration.py` (Platt/isotonic, threshold search), `postprocessing.py` (causal smoothing, hysteresis). |
| **FastAPI Runtime** | [`inference_service/somnisense_inference/`](../../inference_service/somnisense_inference/) | `bundle.py` (SHA-256 manifest verifier), `quality_audit.py` (`SQE v1.0.1` + SpO₂ `[0,100]` validation), `inference_engine.py` (4-fold paired inference, abstention), `gpu_admission.py` (single-GPU mutex + fencing), `audio_safety.py` (`6,144 MiB` budget), `security.py` (containment, zero-pickle). |
| **Bundle Builder** | [`inference_service/scripts/build_runtime_bundle.py`](../../inference_service/scripts/build_runtime_bundle.py) | Assembles deterministic bundle from `data/research_artifacts/` -> `data/runtime_bundles/` with `--dry-run` verification. |

---

## 4. Research Experiment History (`data/research_artifacts/`)

### Saved Experiment Outputs (`experiment_outputs/` — `75` files)

| Phase | Files | Total Bytes | Evidence Present |
|---|---:|---:|---|
| **`phase4b`** | `6` | `40,171,843` | OOF predictions `.npz` for `P4B-01`..`P4B-05` + `P4B-01_Matched34` |
| **`phase5b01`** | `6` | `9,326,638` | Frozen `P4B-01` & `P4B-02` `model_weights.pt` + `frozen_model_manifest.json` + zero-shot APSAA OOF `.npz` |
| **`phase5b02`** | `2` | `6,091,160` | Adaptation OOF `.npz` (`ISOTONIC`, `PLATT`) |
| **`phase5c`** | `3` | `12,249,668` | Audio baseline OOF `.npz` (`CatBoost_30s`, `CausalMelCNN`, `EBM_30s`) |
| **`phase5d`** | `13` | `20,422,636` | 4-fold `audio_mel_cnn.pt` + `audio_norm_and_cal.json` + 5 fusion OOF `.npz` |
| **`phase6a`** | `23` | `13,353,306` | 4-fold `audio_mel_cnn.pt`, `bounded_gate_weights.pt`, `dual_path_boundary_weights.pt`, `fusion_checkpoint_meta.json` + 3 OOF `.npz` |
| **`phase6b`** | `22` | `18,615,896` | 4-fold JSON calibrators (`platt`, `temperature_only`, `isotonic`, `cubic_logit`), `hyst_platt_maxf1.json` + 5 calibrated OOF `.npz` |

### Verified Metadata Recorded Inside Artifacts (Read-Only Facts — Not Re-Run)

- **`P4B-02` frozen source physiology model** (`phase5b01/frozen_source_models/P4B-02/frozen_model_manifest.json`):
  - `arch`: `causal_cnn`, `modality_mode`: `spo2_only`, `in_channels`: `2`, `hidden_channels`: `64`, `n_params`: `116,609`
  - `scaler_stats.spo2`: `[92.83652267565792, 4.108088049122461]`
  - `training_metadata` (recorded provenance): `ScienceDB_19070_V5`, `n_source_patients=50`, `n_training_chunks=8,685`, `epochs=11`, `lr=0.001`, `weight_decay=0.0001`, `batch_size=64`, `seed=42`, `final_epoch_train_loss=0.41217`, `source_insample_1hz_auroc=0.8093`, `source_insample_1hz_auprc=0.535`, `fit_runtime_s=14.11`
  - `weights_sha256`: `3e3dbad9c78b9a88b8624a7f2f7c6f944d722158ed6609b399d8ee46a3245688`
- **APSAA nested splits** (`manifests/phase5d_nested_splits.json`): `n_eligible_patients=31`, `4` outer folds (`train/test` sizes: `23/8`, `23/8`, `24/7`, `23/8`).
- **Phase 6B Platt-calibrated APSAA OOF regimes** (`manifests/phase6b_calibration_manifest.json`, **not** validated for unseen clinical use):

| Regime | APSAA OOF Event F1 (IoU 0.3) | APSAA OOF FA/hr (IoU 0.3) |
|---|---:|---:|
| **`MAXF1`** | `0.6588` | `13.365` |
| **`FA_LE_10`** | `0.6577` | `10.641` |
| **`FA_LE_5`** | `0.6277` | `6.045` |
| **`FA_LE_5_CONSERVATIVE`** | `0.5748` | `4.156` |

- **Per-patient attainment (`manifests/phase6b_per_patient_attainment.json`, `maxf1`):** `4 / 31` patients met `<= 10 FA/hr`, `0 / 31` met `<= 5 FA/hr`, median FA/hr **`18.48`**, p90 FA/hr **`32.1`**, median event-F1 (IoU 0.3) **`0.3636`**.

---

## 5. Frozen `P6B_Hardened6B_DualPath_PlattCal_v1` Runtime Bundle

- **Location:** `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/` (`28` files, `1,456,198` bytes)
- **Version / Status:** `1.0.0` (`M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE`)
- **Canonical `bundle_sha256`:** `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
- **Canonical 4-fold `calibrator_sha256`:** `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`
- **Security:** `allow_pickle=false`, `weights_only=true` (`13/13` `.pt` files verified), `0` pickle files, `0` manifest mismatches.
- **Inputs & Fusion:**
  - Physiological: `1.0 Hz`, `["spo2_z", "spo2_valid_mask"]`
  - Audio: mono `PCM16_LE_WAV`, resampled to `4,000 Hz`, `0.25 s` subframe, `40` mels (`40`–`1,900 Hz`), `60.25 s` receptive field
  - `7` fusion QC columns: `qc_clip_frac_30s`, `qc_zero_frac_30s`, `qc_silent_frac_30s`, `qc_abrupt_jump_frac_30s`, `qc_valid_support_frac_30s`, `db_30s_iqr_proxy`, `spo2_causal_30s_valid_frac`
  - Unseen/synthetic aggregation: paired 4-fold calibrated probability mean (no weight averaging, no cross-fold calibrator mixing).

---

## 6. Missing Training Pipeline Components (Reproducibility Boundary)

To be completely transparent with the evaluator, this repository **does not** contain:
1. Top-level CLI training/evaluation orchestration scripts for `P4B-02`, `P5`, `P6A`, or `P6B`.
2. PyTorch neural training loops (optimizer/loss/schedule) for `CausalCNN1D`, `CausalTCN`, `CausalGRU`, or `CausalAudioMelCNN1D` (only model definitions and fusion/tabular fit helpers exist).
3. Full raw training cohorts (`ScienceDB_19070.zip`, `APSAA.zip`) on `C:`.
4. ONNX / TorchScript exporters (weights are stored as pure PyTorch `state_dict` `.pt` + JSON).

---

## 7. Safe Read-Only Demonstration Commands

Run from `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`:

```powershell
# 1. Inspect OSASUD NPZ schema safely (strictly allow_pickle=False)
.\inference_service\.venv\Scripts\python.exe -c "import numpy as np; z=np.load('data/datasets/osasud_processed/osasud_1hz_tabular.npz', allow_pickle=False); print({k:(z[k].shape, str(z[k].dtype)) for k in z.files})"

# 2. Inspect UCDDB pilot EDF/REC headers safely (no raw samples printed)
.\inference_service\.venv\Scripts\python.exe -c "import pyedflib; r=pyedflib.EdfReader('data/datasets/ucddb_pilot/ucddb002.rec'); print(r.file_duration, list(zip(r.getSignalLabels(), [r.getSampleFrequency(i) for i in range(r.signals_in_file)]))); r.close()"

# 3. Inspect P4B-02 frozen source manifest & P6B bundle integrity
Get-Content data\research_artifacts\experiment_outputs\phase5b01\frozen_source_models\P4B-02\frozen_model_manifest.json
.\scripts\bootstrap\verify-dependencies.ps1

# 4. Dry-run deterministic bundle assembly from local C: research artifacts
.\inference_service\.venv\Scripts\python.exe .\inference_service\scripts\build_runtime_bundle.py --dry-run

# 5. Run ML/data & inference contract unit tests (synthetic fixtures)
.\inference_service\.venv\Scripts\python.exe -m pytest -q tests\data
.\inference_service\.venv\Scripts\python.exe -m pytest -q inference_service\tests

# 6. Check directory independence
.\scripts\runtime\check-project-independence.ps1
```

### Suggested 15-Minute Professor Demonstration Sequence

1. **System Scope & Honesty (2 min):** Show the pipeline diagram and Section 6 (what is implemented vs. what artifacts are pre-trained).
2. **Data & Zero-Pickle Safety (3 min):** Run Commands #1–#2 to show real UCDDB 14-channel EDF headers and OSASUD NPZ arrays (`allow_pickle=False`).
3. **Source Walkthrough (4 min):** Open `causal_temporal.py`, `audio_quality_phase6b.py`, `multimodal_fusion_phase6a.py`, and `calibration_phase6b.py` to explain causal gating, abstention, and zero-pickle JSON calibration.
4. **Experiment Provenance & Metrics (3 min):** Show Command #3–#4 (`P4B-02` manifest, 4-fold `phase6b_calibration_manifest.json`, exact `bundle_sha256` dry-run reproduction, honest per-patient attainment `4/31` ≤ 10 FA/hr).
5. **Runtime Verification (3 min):** Run Command #5–#6 (or launch `start-local.ps1 -Mode local` for a live UI walk-through after Project Lead UAT approval).

---

*This guide is strictly documentation of verified local code and artifacts. Do not upload raw datasets, `*_PRIVATE.json` pseudonym maps, or `.pt`/`.npz` binaries to ordinary Git commits.*
