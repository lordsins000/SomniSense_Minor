# Phase 5C-D Task A — APSAA Unimodal Snore Detection Baseline Report

**Date:** 3 December 2026  
**Subtask Scope:** Acoustic snoring detection (`Snore` intervals from `Annotations.csv`, **`5,950` raw annotations; `5,933` valid inside aligned coverage**). Strictly an acoustic subtask—**never equated with obstructive apnea/hypopnea detection**.  
**Eligible Cohort:** `N = 31` `SUPERVISED_RESPIRATORY_ELIGIBLE` APSAA subjects (`822,103` valid `1 Hz` seconds, `183,864` positive = `22.37%`; `ADV_APSAA_0019` excluded per alignment gate).  
**Manifest:** [`phase5c_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_experiment_manifest.json)

---

## 1. Held-Out Patient-Grouped `4`-Fold Snore Detection Performance

*All preprocessing, scaling, Platt calibration, and hysteresis selection performed strictly within training/inner-validation folds (`TARGET_DOMAIN` APSAA `4`-fold CV).*

| Model | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC` | `Brier` / `LogLoss` / `ECE` | `10 s` Bag `AUROC (95% CI)` | `10 s` Bag `AUPRC (95% CI)` | Snore `EvF1@0.30` | Snore `FA/hr` | AnyHit (`%`) |
|---|---|---|---|---|---|---|---|---|
| **`TaskA_Snore_LogReg`** | **`0.8359`** (`0.8108–0.8590`) | **`0.5759`** | `0.1278` / `0.4018` / `0.0258` | **`0.8832`** (`0.8556–0.9052`) | **`0.6176`** (`0.5182–0.7174`) | **`0.3060`** (`S=0.2660, P=0.3602`) | `12.274` | `63.48%` |
| **`TaskA_Snore_CatBoost`** | `0.8233` (`0.7975–0.8462`) | `0.5408` | `0.1330` / `0.4117` / `0.0203` | `0.8700` (`0.8427–0.8938`) | `0.5788` (`0.4698–0.6739`) | `0.2568` (`S=0.2119, P=0.3259`) | `11.385` | `54.91%` |

---

## 2. Diagnostic Observations & Why Snore != Apnea/Hypopnea

1. **Strong Acoustic Separability at `1 Hz` and `10 s` Scales:** Simple regularized `LogisticRegression` on our causal spectral/MFCC/burst features achieves **`10 s` bag `AUROC = 0.8832` (`0.8556–0.9052`)** and **`1 Hz AUROC = 0.8359`** across held-out nights, outperforming tree splits (`CatBoost` overfit snore gain differences across rooms/patients, `best_iter = 3–147`).
2. **Short Burst Granularity Explains Event-Level Gap (`EvF1@0.30 = 0.3060` vs `AnyHit = 63.48%`):** `1,299 / 5,950` (`21.8%`) of raw APSAA `Snore` intervals are `< 10 s` isolated snores (`>= 1 s`), so a model dominated by `30 s` context (`X30` features) merges adjacent bursts (`mean delay -4.5 s`), reducing exact `IoU >= 0.30` event matching even though `63.48%` of snores are hit.
3. **Empirically Distinct from Task B Apnea/Hypopnea:** Evaluating the Phase 5C obstructive-event `CausalMelCNN` stratified by `Snore` status confirms `y_snore == 1` carries **lower** OA/Hypopnea prevalence (`10.59%`) than non-snoring breathing pauses (`27.15%`), where obstructive detection actually peaks (`AUROC = 0.8127` vs `0.7182`). Snore detection is therefore strictly reported separately and never conflated with apnea detection.
