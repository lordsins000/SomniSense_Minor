# Phase 4A Feature Engineering Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Implementation:** [`physiological.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/physiological.py)  
**Feature Cache (`I:`):** `I:\SOMNISENSE_ADVANCED_DATA\feature_cache\phase4a\science19070_phys_30s_10s_windows.csv.gz` (`17.4 MiB`)

---

## 1. Design Principles & Basic Independence

- Zero SOMNISENSE Basic code, scalers, imputers, or thresholds were reused.
- Features extract **patient-isolated** temporal summaries (`[w_start - 60 s, w_start)` baseline, `[w_start - 30 s, w_end)` trailing causal context, `[w_start, w_end)` current `30 s` window), fixing Basic's `AUD-001` resaturation collision (via causal `95th`-percentile pre-window baseline `spo2_baseline_p95` rather than post-event peak contamination) and `AUD-006` partial-window distortion (via explicit `*_raw_valid_frac`, `*_valid_frac`, and `hr_available` missingness indicators).
- `Sleep_Stage` is **never** included as a model feature in `P4A-01`–`P4A-04`; it is retained strictly as metadata for `P4A-05` stratified descriptive evaluation.

---

## 2. Feature Inventory (`40` Physiological Features Total)

1. **`SpO2` Feature Set (`16` features — `P4A-01`, `P4A-02`, `P4A-04`):**
   - `spo2_mean`, `spo2_std`, `spo2_min`, `spo2_max`, `spo2_range`, `spo2_slope_bps`, `spo2_baseline_mean`, `spo2_baseline_p95`, `spo2_drop_from_baseline`, `spo2_drop_mean_diff`, `spo2_ext_min`, `spo2_ext_drop`, `spo2_ext_slope`, `spo2_time_below_90_frac`, `spo2_raw_valid_frac`, `spo2_valid_frac`.
2. **`HR` Feature Set (`15` features — `P4A-01`, `P4A-03`, `P4A-04`):**
   - `hr_mean`, `hr_std`, `hr_min`, `hr_max`, `hr_range`, `hr_slope_bps`, `hr_baseline_mean`, `hr_baseline_std`, `hr_delta_from_baseline`, `hr_surge_from_baseline`, `hr_ext_std`, `hr_ext_range`, `hr_raw_valid_frac`, `hr_valid_frac`, `hr_available`.
3. **`Flow_DR` Ablation Feature Set (`9` features — strictly isolated to `P4A-04` on `N = 34`):**
   - `flow_abs_mean`, `flow_abs_std`, `flow_rms`, `flow_p90`, `flow_p10_abs`, `flow_baseline_rms`, `flow_rms_ratio_to_baseline`, `flow_reduction_frac`, `flow_valid_frac`.

---

## 3. Observed Top Predictive Drivers (`P4A-01` & `P4A-04`)

- **Primary Wearable-Like Model (`P4A-01_CatBoost`, `N = 50`):**
  1. `spo2_ext_drop` (`14.98`)
  2. `spo2_range` (`9.42`)
  3. `spo2_std` (`8.81`)
  4. `hr_mean` (`6.55`)
  5. `spo2_slope_bps` (`5.67`)
- **PSG-Rich Ablation (`P4A-04_CatBoost`, `N = 34`):**
  1. `spo2_range` (`10.31`)
  2. `spo2_ext_drop` (`9.56`)
  3. `flow_reduction_frac` (`9.32`)
  4. `spo2_std` (`9.27`)
  5. `flow_rms_ratio_to_baseline` (`7.61`)

**Interpretation:** Dynamic `SpO2` excursions (`spo2_ext_drop`, `spo2_range`, `spo2_std`) dominate non-linear models, while `hr_mean`/`hr_baseline_std` provide complementary autonomic signal when `HR` missingness is handled natively rather than linearly median-imputed. Adding PSG nasal airflow (`flow_reduction_frac`, `flow_rms_ratio_to_baseline`) raises event-level `HYPO` hit sensitivity (`84.23% -> 85.96%` on matched `N = 34`).
