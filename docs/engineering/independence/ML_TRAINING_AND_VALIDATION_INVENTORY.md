# ML Training and Validation Inventory

**Scope:** Honest code-level inventory of `src/somnisense_advanced/`, `inference_service/`, `simulator/`, `simulator_service/`, and `tests/`.  
**Verified By:** Read-only AST/symbol audit (`ML Codebase Independence Auditor`) + `pytest` execution (`tests/data`: `64 passed`, `inference_service/tests`: `34 passed`).

---

## 1. Executive Summary

**Can P6B be trained from scratch inside this repository alone?** **No.**

- The repository contains **complete inference, quality-audit, data-reader, DSP, feature-extraction, calibration, evaluation, and zero-pickle checkpoint serialization libraries**.
- It does **not** contain top-level training/evaluation CLI scripts or PyTorch training loops for `CausalCNN1D`/`CausalTCN`/`CausalGRU` (`P4B-02`) or `CausalAudioMelCNN1D`.
- Full raw training cohorts (`APSAA.zip`, `ScienceDB_19070.zip`) are not localized on `C:` (see [`DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md`](./DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md)).
- What **is** fully reproducible locally on `C:`:
  - Offline unit/contract testing of all ML library modules (`64` data tests + `34` inference service tests).
  - Deterministic P6B **runtime bundle assembly** (`build_runtime_bundle.py --dry-run` verified from `data/research_artifacts/`).
  - Real CUDA/CPU **inference and `SQE v1.0.1` quality audit** using the verified 28-file `P6B_Hardened6B_DualPath_PlattCal_v1` bundle.

---

## 2. Pipeline Stage Classification

| Stage | Status | Key Modules & Entry Points | Notes |
|---|---|---|---|
| **Dataset Readers (`APSAA`, `ScienceDB 19070`)** | `IMPLEMENTED_BUT_DEPENDS_ON_EXTERNAL_DATA` | `src/somnisense_advanced/data/readers/{apsaa.py,sciencedb19070.py}` | Streaming ZIP readers; docstring updated to `<SOMNISENSE_DATASETS_ROOT>`. Full archives remain on `I:\`. |
| **Dataset Readers (`UCDDB`, `OSASUD`, `MESA`)** | `MISSING` | None under `src/somnisense_advanced/data/readers/` | `MESA` is explicitly blocked (`COHORT_ON_HOLD`) in `inference_engine.py:316`. |
| **Audio Sync & Streaming Quality DSP** | `IMPLEMENTED_AND_PRESENT` | `src/somnisense_advanced/data/audio_sync.py` | PCM16 streaming summary, NCC lags, Huber affine sync. |
| **Preprocessing (Audio & Phys 1 Hz)** | `IMPLEMENTED_AND_PRESENT` | `src/somnisense_advanced/preprocessing/{phys_pipeline.py,causal_sequence.py}`, `inference_service/somnisense_inference/{audio_safety.py,quality_audit.py}` | Strictly causal; no interpolation/lookahead. |
| **Feature Engineering (4 Hz Mel, 24 QC, Phys)** | `IMPLEMENTED_AND_PRESENT` | `src/somnisense_advanced/features/{audio_causal.py,audio_quality_phase6b.py,physiological.py}` | `phase6b_qc_24_v1` verified against runtime bundle. |
| **Model Architectures** | `IMPLEMENTED_AND_PRESENT` | `src/somnisense_advanced/models/{causal_temporal.py,audio_baselines.py,multimodal_fusion.py,multimodal_fusion_phase6a.py,physiological_baselines.py}` | `CausalCNN1D`, `CausalTCN`, `CausalGRU`, `CausalAudioMelCNN1D`, `BoundedQualityGateFusion`, `DualPathBoundaryFusion`, LogReg/CatBoost/EBM. |
| **Cross-Validation & Training Loops** | `PARTIALLY_IMPLEMENTED` | `physiological_baselines.py:125,234` (tabular nested CV); `multimodal_fusion*.py` (fusion fit helpers) | **Missing:** PyTorch training loops for `P4B-02` & `CausalAudioMelCNN1D` and ALL top-level training CLI runners. |
| **Calibration, Metrics & Post-Processing** | `IMPLEMENTED_AND_PRESENT` | `src/somnisense_advanced/evaluation/{calibration.py,metrics.py,postprocessing.py}`, `models/calibration_phase6b.py` | Platt/temp/isotonic/cubic-logit, ECE/MCE, bootstrap CIs, causal hysteresis. |
| **Zero-Pickle Checkpoint Serialization** | `IMPLEMENTED_AND_PRESENT` | `causal_temporal.py:359,400`, `multimodal_fusion_phase6a.py:696,757`, `calibration_phase6b.py:145,167` | PyTorch `state_dict` `.pt` + SHA-256 JSON. No ONNX/TorchScript export. |
| **Runtime Bundle Builder** | `IMPLEMENTED_AND_LOCALIZED` | `inference_service/scripts/build_runtime_bundle.py` | Refactored to `somnisense_advanced.paths` (`data/research_artifacts/` -> `data/runtime_bundles/`); `--dry-run` verified exact `bundle_sha256`. |
| **FastAPI Inference & Quality Audit** | `IMPLEMENTED_AND_PRESENT` | `inference_service/somnisense_inference/{main.py,inference_engine.py,quality_audit.py,bundle.py,gpu_admission.py,audio_safety.py,security.py}` | Single-worker `--workers 1`; defaults to `<repo>/data/runtime_bundles` & `<repo>/data/app_storage`. |
| **Path Centralization** | `IMPLEMENTED_AND_PRESENT` | `src/somnisense_advanced/paths.py` | `SOMNISENSE_PROJECT_ROOT` & 4 data roots; zero external-drive fallback. |

---

## 3. Python Lockfile Alignment (`uv.lock` rev 5, Python `3.12.*`)

| Package | Root (`pyproject.toml` / `uv.lock`) | `inference_service/` | `simulator_service/` |
|---|---|---|---|
| `torch` | `2.11.0` / `2.11.0+cu128` | `2.11.0` / `2.11.0+cu128` | — |
| `numpy` / `scipy` / `scikit-learn` | `2.5.5` / `1.18.1` / `1.9.1` | `2.5.5` / `1.18.1` / `1.9.1` | — |
| `pandas` / `catboost` / `interpret-core` | `2.3.3` / `1.2.10` / `0.7.8` | `2.3.3` / `1.2.10` / `0.7.8` | — |
| `soundfile` / `pyedflib` / `lxml` / `defusedxml` | `0.14.0` / `0.1.42` / `6.2.1` / `0.7.1` | `0.14.0` / `0.1.42` / `6.2.1` / `0.7.1` | — |
| `fastapi` / `uvicorn` | — | `0.165.1` / `0.55.0` | `0.165.2` / `0.56.0` *(minor patch drift)* |
| `pydantic` / `pydantic-settings` / `httpx` | — | `2.14.4` / `2.16.4` / `0.29.0` | `2.14.4` / `2.16.4` / `0.29.0` |
| `pytest` (dev) | `9.2.0` | `9.2.0` | `9.2.0` |

*Note:* `.github/workflows/phase2-verification.yml` runs `simulator_service` tests only; `tests/data` and `inference_service/tests` should be added to CI in a future authorized change.
