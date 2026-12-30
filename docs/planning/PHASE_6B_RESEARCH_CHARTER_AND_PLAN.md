# SOMNISENSE ADVANCED — Phase 6B Research Charter & Experiment Plan
## Multimodal Quality Intelligence, Calibration Investigation, Robustness & Backend Architecture Design

**Date:** 4 December 2026  
**Authors:** Coordinated Multi-Agent Engineering & Research Team (`Principal AI Architect`, `Research Scientist`, `ML Engineer`, `Data Engineer`, `QA`, `Security Auditor`, `Independent Code Reviewer`)  
**Upstream Baseline:** Phase 6A (`PASS WITH CONDITIONS`, `59` passing pytest tests, untouched `N = 31` APSAA eligible splits)  
**Git & Environment State:** Branch `main` at `cbee2b0` (`0` remotes, `0` commits), `.venv` Python `3.12.16` (CUDA `torch`, `catboost`, `scikit-learn`; `ruff`/`mypy`/`flake8`/`pyright` not installed).

---

## 1. Phase 6B-01 Baseline Verification & Temporal Support Audit

### 1.1 Verified Intact Frozen Assets (`I:\SOMNISENSE_ADVANCED_DATA\`)
All frozen prior artifacts passed SHA-256 verification cleanly prior to Phase 6B work:
- `P4B02_zeroshot_apsaa/oof_predictions.npz`: `df125b3629a26933...`
- `P5D_Fusion_QualityGate/oof_predictions.npz`: `bb1f9cddeb3ac71b...`
- `P5D_Fusion_QualityGate_ModDropout/oof_predictions.npz`: `c7de070918d0a212...`
- `P6A_Fusion_BoundedGate/oof_predictions.npz`: `1ba5eaf5eed58920...`
- `P6A_Fusion_BoundedGate_ModDropout/oof_predictions.npz`: `777dc1d794c1f080...`
- `P6A_Fusion_DualPath_Boundary/oof_predictions.npz`: `69c0be706033166c...` (plus `fold_0..3` checkpoints verified via `load_phase6a_fusion_checkpoint`, `delta_max = 1.5`)
- Raw archives intact: `APSAA.zip` (`ba2fba8b07186a8c...`), `ScienceDB_19070.zip` (`f2436f12ce884988...`), `dataset_OSAS.pickle` (`dbfac3e44ab7dcc0...`).

### 1.2 Exact Temporal Support & Clean APSAA Quantiles (`802,150` Valid `1 Hz` Seconds)
Direct inspection of `src/somnisense_advanced/features/audio_causal.py` (`L238–403`) confirms:
- `FUSION_QC_COLUMNS` (`6` audio + `1` SpO₂) use strictly trailing `<= 30.0 s` (`120` `4 Hz` subframes) windows:
  - `qc_clip_frac_30s` (`p50=0.0`, `p99=0.0`, **`max=0.002358`**): fraction `|x| >= 32767/32768 - 1e-5`. Only triggers `>= 0.01` on `0.28%` of `03_Silence_Clip_8x` rows because quiet APSAA RMS (`-7.13` median) amplified `8x` mostly shifts amplitudes (`~0.0064`) and clips only rare snore peaks, while saturating/shifting `CausalAudioMelCNN1D` mel inputs.
  - `qc_zero_frac_30s` (`p50=0.000892`, `p99=0.002458`, `max=0.27925`).
  - `qc_silent_frac_30s` (`p50=0.0`, `p99=0.0`, `max=0.25`): `rms_sub < 1e-4`.
  - `qc_abrupt_jump_frac_30s` (`p50=0.041667`, `p95=0.15`, `p99=0.191667`, `max=0.40`): genuine clean snoring naturally exhibits `|ΔdB| > 12 dB` subframe steps up to `0.40`, precluding naive hard rejection on step rate alone.
  - `qc_valid_support_frac_30s` (`p0=0.70`, `p50=1.0`, `max=1.0`) & `spo2_causal_30s_valid_frac` (`<= 30.0 s` causal trailing mean).
  - `db_30s_iqr_proxy` (`p50=14.915 dB`, `p95=32.742 dB`, `min=0.772 dB`).
- **Why `13_Partial_Audio_50pct_Drop` Degrades (`AUROC = 0.7156`):** When audio alternates off/on (`60 s` missing -> `60 s` active), `CausalAudioMelCNN1D` (`60.25 s` dilated causal RF) retains zeroed history across the entire recovering `60 s` segment, while fusion lacked a support coverage gate (`min_audio_support`) across `30 s`/`60 s`.
- **Why `DualPathBoundaryFusion` Has Higher `ECE` (`0.04386` vs `0.00880`):** Fold-wise mean predicted probability exceeds true positive rate by `+0.0723` (`Fold 0`: `0.3079` vs `0.2356`), `+0.0331` (`Fold 1`), `+0.0106` (`Fold 2`), and `+0.0318` (`Fold 3`) due to the `0.25 * SoftDice` boundary term in `fit_dual_path_boundary_fusion`.

### 1.3 Reusable Existing Test Suite
All `10` test files (`59` unit/causality/leakage tests) remain reusable untouched as regression guardrails, alongside `verify_nested_folds_disjoint` and `phase5d_nested_splits.json` (`N = 31` `4 × 4` patient splits).

---

## 2. Phase 6B Research Workstreams & Experiment Plan

| Workstream | Objective & Experimental Design | Primary Modules & Artifacts |
|---|---|---|
| **6B-02: Causal Audio Quality Intelligence** | Implement `audio_quality_phase6b.py` extracting strictly causal (`<= 30 s` / `<= 60 s` explicitly tagged) candidates: multi-threshold clipping (`>=0.9999`, `>=0.85`, `>=0.50`), longest consecutive near-rail run (`samples`), near-zero run length, DC offset (`|mean|`), waveform flatness/crest factor, spectral flatness/entropy shifts, causal local-vs-baseline noise-floor / RMS gain step (`2 s` vs `30 s` / `120 s` trailing baseline), dynamic-range collapse, and `30 s`/`60 s` causal audio support coverage. Evaluate false rejection rate on **clean APSAA respiratory & normal seconds** vs false acceptance rate on **Silence+Clip `8x`**, **intermediate clips (`2x/4x/6x`)**, **low-dynamic-range**, **Noise+Atten**, and **`50%` partial dropout**, calibrating interpretable causal safety rules strictly inside `T_k`. | `src/somnisense_advanced/features/audio_quality_phase6b.py`, `tests/data/test_phase6b_quality_and_calibration.py`, `phase6b_quality_manifest.json` |
| **6B-03: DualPath Calibration Investigation** | Systematically evaluate uncalibrated `P6A_DualPath_Boundary` (`raw` preserved untouched!) vs strictly **patient-grouped outer-train `T_k`-fitted** (a) **Platt scaling** (nested fold fit), (b) **Isotonic regression**, and (c) **Temperature + Bias / Spline logit calibration** (selected strictly inside `T_k` inner folds!). Measure across outer `test_k`: `AUROC`, `AUPRC`, `Brier`, `ECE`, `MCE`, `LogLoss`, reliability bin tables (`10` bins), `EvF1@0.30`, `EvF1@0.50`, `FA/hr` under `Max-F1`, `fa_le_10`, `fa_le_5`, and `fa_le_5_conservative`. Check fold-by-fold stability. | `src/somnisense_advanced/models/calibration_phase6b.py`, `phase6b_calibration_manifest.json` |
| **6B-04: Hardened Gate & Robustness Evaluation** | Combine **BoundedQualityGate** + **Phase 6B Quality Safety Rules** (`P6B_HardenedGate_DualPath_Cal` & `P6B_HardenedGate_Base`, versioned under `experiment_outputs/phase6b/`) and benchmark side-by-side against **P4B-02**, **P5D_QualityGate / ModDropout**, **P6A_BoundedGate_ModDropout**, and **P6A_DualPath** across all clean & degraded regimes (Normal, Noise+Atten, Silence+Clip `8x`, Clip `2x/4x/6x`, Partial Audio `50%` Drop, Audio Missing, `50% SpO2` Missing, Both Degraded, Both Missing Abstention, `NaN/Inf` QC, `OSASUD audio_mask=0` & `ScienceDB` cohort contract checks — strictly separate, zero pooling). Run `1,000`-draw patient-clustered bootstraps and full per-patient heterogeneity metrics. | `experiment_outputs/phase6b/`, `phase6b_robustness_manifest.json` |
| **6B-05: Verification, Security & Independent Review** | Unit/causality/leakage/determinism/SHA-256 checkpoint tests, full `pytest`, `py_compile`, linter check record, `security-auditor` & `independent-code-reviewer` audits, resolve blockers/material warnings, re-run tests. | Final verified code & test suite |
| **Backend Architecture (Design Only)** | Inspect actual `FusionPredictionOutput`, `CausalAudioFeaturesOutput`, `HysteresisConfig`, and `save_oof_predictions_atomic` contracts; produce complete system architecture diagram, ER diagram, PostgreSQL DDL proposal, object-storage contract, REST API spec + JSON payloads, session/inference job lifecycles, RBAC auth design, audit/retention spec. Zero implementation changes to inference pipeline. | `docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md` |

---

## 3. Acceptance, Integrity & Stopping Criteria
1. **Strict Causality & Zero Leakage:** Every new `6B` quality feature, calibration fit, safety rule threshold, and fusion evaluation uses `[<= t]` samples only and `T_k` patients only. Exact empirical future-mutation tests must pass (`atol = 1e-6`).
2. **Honest Scientific Outcome Rule:** If a Phase 6B quality rule or calibrator reduces clean APSAA sensitivity (`false rejection`), fails to beat Phase 6A, or trades off `EvF1@0.50` / `FA/hr`, retain frozen Phase 6A / P4B-02 references untouched and document every trade-off and negative finding transparently.
3. **Preservation & Governance:** Zero modifications to `Phase 4A–6A` checkpoints/OOFs/manifests, raw archives, or `SOMNISENSE Basic`; zero `F:` paths; zero Git commits or remotes; zero external patient-data uploads.
