# Phase 4B Validation & Paired Statistical Report

**Date:** 2 December 2026  
**Manifests:** [`phase4b_temporal_results.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4b_temporal_results.json), [`phase4b_paired_comparisons.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4b_paired_comparisons.json)

---

## 1. Leakage Controls & OOF Artifact Integrity

- All `6` experiments (`P4B-01`, `P4B-02`, `P4B-01_Matched34`, `P4B-03`, `P4B-04`, `P4B-05`) used identical `StratifiedGroupKFold` patient partitions with runtime `isdisjoint` assertions across outer and inner folds, train-fold-only channel standardization, and inner-validation-only hysteresis tuning.
- Every experiment persisted compressed `oof_predictions.npz` under `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\phase4b\<exp_id>\` (`5.00–7.59 MB` each, reloaded cleanly with `allow_pickle=False`).
- **Phase 4A Restriction Honored:** Historical Phase 4A (`phase4a_baseline_results.json`) did not persist per-window `oof_prob` vectors and remains untouched; therefore, Phase 4A comparisons are reported as matched-partition reference benchmarks rather than paired bootstrap tests.

---

## 2. Paired `1,000`-Draw Patient-Clustered Bootstrap Comparisons (`Phase 4B`)

| Paired Comparison (`A - B`) | `N` | `Δ 1 Hz AUROC (95% CI)` | `Δ 1 Hz AUPRC (95% CI)` | `Δ Event F1@0.3 (95% CI)` | `Δ FA/hr (95% CI)` | Statistical Conclusion |
|---|---:|---|---|---|---|---|
| **`P4B-01` (`SpO2+HR`) vs `P4B-02` (`SpO2`)** | `50` | **`+0.0178`** (`+0.0068` to `+0.0292`) | **`+0.0419`** (`+0.0268` to `+0.0583`) | **`+0.0391`** (`+0.0105` to `+0.0694`) | `+0.713` (`+0.007` to `+1.370`) | Adding causal `HR` yields significant `AUROC`, `AUPRC`, `Brier` (`-0.0059`), and `Event F1` gains. |
| **`P4B-03` (`+Flow_DR`) vs `P4B-01_Matched34`** | `34` | **`+0.0721`** (`+0.0562` to `+0.0873`) | **`+0.1413`** (`+0.1083` to `+0.1722`) | **`+0.1433`** (`+0.0997` to `+0.1904`) | `+3.473` (`+1.568` to `+5.352`) | Causal airflow yields large, statistically significant localization & calibration (`-0.0240` Brier) gains. |
| **`P4B-04` (`TCN`) vs `P4B-01` (`1D-CNN`)** | `50` | `+0.0030` (`-0.0018` to `+0.0077`) | `-0.0011` (`-0.0189` to `+0.0125`) | `-0.0010` (`-0.0166` to `+0.0125`) | `-0.184` (`-0.769` to `+0.461`) | No statistically significant difference despite `2x` params. |
| **`P4B-05` (`GRU`) vs `P4B-01` (`1D-CNN`)** | `50` | `+0.0014` (`-0.0045` to `+0.0071`) | `-0.0055` (`-0.0284` to `+0.0128`) | `+0.0096` (`-0.0019` to `+0.0223`) | `+0.027` (`-0.463` to `+0.504`) | All `95%` CIs cross zero; `14.2x` slower CPU inference. |
