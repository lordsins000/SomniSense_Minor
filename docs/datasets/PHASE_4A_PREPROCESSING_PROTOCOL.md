# Phase 4A Physiological Preprocessing Protocol — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Cohort:** `ScienceDB_19070.zip` (`N = 50` patients; strictly physiological-only; zero audio/multimodal features)  
**Source Reader:** [`sciencedb19070.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/sciencedb19070.py)

---

## 1. Timeline & Missing-Value Contract

1. **Verified PSG Reference Clock:** All physiological series (`SpO2` at `1 Hz`, `HR` at `1 Hz`, `Flow_DR` at `2 Hz` where present) and `Sleep_Stage` epochs (`30 s`) are aligned strictly on the unwrapped `absolute_seconds` PSG clock (`0 / 50` start-time mismatches; `0` non-monotonic samples across `SpO2` and `HR`).
2. **Explicit Missingness Preservation:** Tokens `{'-', '', 'nan', 'null', 'none', 'na'}` map to `np.nan`. **Zero-filling is strictly prohibited.**
3. **Observed Empirical Missingness (`N = 50`):**
   - **`SpO2` (`50 / 50`):** Valid range `[53.0, 100.0]%` (`0` values `< 50%`); patient valid fraction `77.64%`–`99.99%` (median `99.68%`); `546` gaps (`232 <= 5 s`, `391 <= 15 s`, `88 > 30 s`, max `7,735.0 s`).
   - **`HR` (`50 / 50`):** Valid range `[30.0, 264.0] bpm` (`0` values `< 25 bpm`, **`2,436` samples `> 220 bpm`**); patient valid fraction **`2.15%`–`100.0%`** (median `92.66%`); `8` patients have `< 50%` valid `HR` (`0024`: `2.15%`, `0022`: `4.54%`, `0033`: `5.53%`, `0046`: `18.35%`, `0008`: `33.34%`, `0038`: `39.76%`, `0011`: `44.90%`, `0003`: `47.68%`); `3,984` gaps (`1,740 <= 5 s`, max `17,918.0 s`).
   - **`Flow_DR` (`34 / 50`, `2 Hz`):** Valid range `[-40.2081, 34.5866]`; patient valid fraction `99.91%`–`100.0%` (`1` gap of `28.5 s` across all `34` patients).

---

## 2. Patient-Isolated Preprocessing Rules

1. **Strict Patient Isolation:** Every signal conversion, artifact mask, short-gap interpolation, and feature computation executes inside a single patient's recording boundaries. No calculation crosses patient boundaries.
2. **Plausible Bounds / Artifact Masking:**
   - `SpO2`: Valid domain `[50.0, 100.0]%` (out-of-range mapped to `NaN` with counter logged).
   - `HR`: Values `< 25.0 bpm` or `> 220.0 bpm` (`2,436` samples) are flagged in quality counters and masked to `NaN` prior to short-gap handling and feature extraction (preserving raw pre-mask `hr_raw_valid_frac` and `hr_artifact_count`).
3. **Bounded Short-Gap Interpolation (`<= 5.0 s` only):**
   - Only internal gaps strictly bounded by valid samples on both sides within `<= 5.0 s` (`<= 5` samples at `1 Hz`, `<= 10` samples at `2 Hz`) are linearly interpolated.
   - Leading/trailing missing intervals and all gaps `> 5.0 s` remain `NaN` (never extrapolated or invented).
   - **Causal Lookahead Caveat:** Because `preprocess_physiological_series` bridges `<= 5.0 s` internal gaps before window slicing, a `<= 5.0 s` gap straddling `w_end` uses right-bracket samples up to `<= 5.0 s` past `w_end` (`max_short_gap_s`). No gap `> 5.0 s` or feature-context slice crosses `w_end`.
   - Pre-interpolation validity fractions (`*_raw_valid_frac`) are preserved alongside post-interpolation coverage (`*_valid_frac`).
4. **Midnight-Rollover CSV-to-Annotation Alignment (`+86,400 s`):**
   - In `4` patients (`ADV_SDB_0007`, `0015`, `0041`, `0047`), `json.record_start` precedes midnight while physiological and `Sleep_Stage` CSVs start post-midnight (`759–4,686 s`), whereas JSON `events` and `awake_intervals` are already unwrapped (`87,171–114,742 s`). Applying `unwrap_psg_minus_record_start` per signal aligns all timelines onto the shared clock (`0` misaligned nights across `N = 50`).
   - Additionally, `162` valid events occur after `SpO2` recording ends across `3` patients (`0007`: `1`, `0017`: `133`, `0018`: `28`), leaving `13,261 / 13,423` valid `>= 10 s` events inside `SpO2` recording spans.
4. **Train-Only Imputation & Scaling:**
   - Any missing window-level summary feature remaining after `<= 5 s` interpolation is imputed (`SimpleImputer(strategy="median")`) and standardized (`StandardScaler()`) **strictly inside each training fold** and applied untouched to validation/test folds, alongside explicit missingness indicator features (`hr_valid_frac`, `hr_available`, `spo2_valid_frac`).
   - Sensitivity comparison evaluates (a) `N = 50` train-only imputed + missingness indicators vs. (b) high-`HR`-coverage subset (`hr_valid_frac >= 0.70`).
5. **Storage & Traceability:** Raw `ScienceDB_19070.zip` stays untouched on `I:`; derived patient-isolated feature tables cache on `I:\SOMNISENSE_ADVANCED_DATA\feature_cache\phase4a\` preserving exact `patient_id`, `window_start_abs_s`, `window_end_abs_s`, and `target_label`.
