# Phase 4A.1 Paired Statistical Comparison Report

**Date:** 2 December 2026  
**Source Manifest:** [`phase4a_baseline_results.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4a_baseline_results.json)

---

## 1. Availability of Saved Out-of-Fold Predictions

`phase4a_baseline_results.json` persisted pooled OOF metrics, marginal `1,000`-draw patient-clustered `95%` bootstrap CIs, patient-level summary distributions, and fold records, **without serializing per-window or per-patient `oof_prob` arrays**. Because Phase 4A.1 preserves the Phase 4A baseline without retraining, **paired patient-clustered bootstrap `95%` confidence intervals (`ΔCI_95`) CANNOT be computed from the saved Phase 4A manifests** and are not manufactured here.

---

## 2. Observed Marginal Differences Across Compatible Partitions

| Comparison | Cohort / Windows | `ΔAUROC` | `ΔAUPRC` | `ΔEvent-F1` (`IoU>=0.3`) | `ΔFA/hr` | Paired `95% CI` Status |
|---|---|---:|---:|---:|---:|---|
| **P4A-01 CatBoost vs. P4A-02 CatBoost** | `N=50` / `140,522` | `+0.0067` (`0.8665` vs `0.8598`) | `+0.0119` (`0.7518` vs `0.7399`) | `+0.0079` (`0.5050` vs `0.4971`) | `+0.793` (`15.988` vs `15.195`) | **Unavailable** (`oof_prob` not saved) |
| **P4A-04 CatBoost vs. P4A-01 Matched34 CatBoost** | `N=34` / `92,224` vs `92,228` | `+0.0085` (`0.8690` vs `0.8605`) | `+0.0067` (`0.7480` vs `0.7413`) | `+0.0216` (`0.5192` vs `0.4976`) | `-0.644` (`15.987` vs `16.631`) | **Unavailable** (`oof_prob` not saved) |
| **P4A-01 CatBoost vs. P4A-01 EBM** | `N=50` / `140,522` | `+0.0081` (`0.8665` vs `0.8584`) | `+0.0179` (`0.7518` vs `0.7339`) | `+0.0155` (`0.5050` vs `0.4895`) | `+0.068` (`15.988` vs `15.920`) | **Unavailable** (`oof_prob` not saved) |
| **P4A-01 CatBoost vs. P4A-01 LogReg** | `N=50` / `140,522` | `+0.0514` (`0.8665` vs `0.8151`) | `+0.0963` (`0.7518` vs `0.6555`) | `+0.0162` (`0.5050` vs `0.4888`) | `+0.122` (`15.988` vs `15.866`) | **Unavailable** (`oof_prob` not saved) |

**Phase 4B Mandatory Fix:** Persist compressed per-window OOF predictions (`oof_predictions.npz` keyed by `(patient_id, window_start_abs_s)`) on `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\` for every model so paired patient-clustered bootstrap `ΔCI_95` is always computable.
