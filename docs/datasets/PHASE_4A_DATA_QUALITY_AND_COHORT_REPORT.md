# Phase 4A Data Quality & Cohort Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Cohort:** `ScienceDB_19070.zip` (`N = 50` patients, `0` extraction, `0` raw modifications)  
**Sanitized Cohort Quality Manifest:** [`phase4a_cohort_quality_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4a_cohort_quality_manifest.json)

---

## 1. Cohort-Wide Signal & Annotation Summary (`N = 50`)

- **Physiological Modalities Present:** `SpO2` (`50 / 50`, `1 Hz`), `HR` (`50 / 50`, `1 Hz`), `Flow_DR` (`34 / 50`, `2 Hz`), `Sleep_Stage` (`50 / 50`, `30 s` epochs).
- **Timestamp Integrity:** `0` non-monotonic timestamps across `SpO2` and `HR` (`N = 50`). Four midnight-rollover subjects (`ADV_SDB_0007`, `0015`, `0041`, `0047`) required `+86,400 s` CSV-to-JSON clock unwrapping via `unwrap_psg_minus_record_start`.
- **Sensor Validity (`Raw Pre-Interpolation`):**
  - **`SpO2` (`50 / 50`):** Valid range `[53.0, 100.0]%` (`0` out-of-range artifacts `< 50%`); valid fraction **`77.64%`–`99.99%`** (median **`99.68%`**); `546` gaps (`232 <= 5 s`, `88 > 30 s`, max `7,735.0 s`).
  - **`HR` (`50 / 50`):** Raw valid range `[30.0, 264.0] bpm` (`0` `< 25 bpm`, **`2,436` artifact samples `> 220 bpm`** masked to `NaN`); valid fraction **`2.15%`–`100.0%`** (median **`92.66%`**); `3,984` gaps (`1,740 <= 5 s`, max `17,918.0 s`).
  - **`Flow_DR` (`34 / 50`):** Valid range `[-40.2081, 34.5866]`; valid fraction **`99.91%`–`100.0%`** (`1` gap of `28.5 s` across all `34` patients).
- **Heavily Missing `HR` Cohort Warning:**
  - **`8` patients** have `< 50%` valid `HR`: `ADV_SDB_0024` (`2.15%`, yielding only `37` usable `HR >= 70%` windows with `0` positive events), `0022` (`4.54%`), `0033` (`5.53%`), `0046` (`18.35%`), `0008` (`33.34%`), `0038` (`39.76%`), `0011` (`44.90%`), `0003` (`47.68%`). **`17` patients** have `< 80%` valid `HR`.
- **Respiratory Events (`13,455` total):**
  - `13,423` valid events (`>= 10.0 s`: **`8,894` `HYPO`** and **`4,529` `OSA`**); `32` events `< 10.0 s` (`22` `HYPO`, `10` `OSA` across `17` patients); `3` overlapping `HYPO`–`HYPO` pairs (`ADV_SDB_0005`, `0008`, `0016`); `0` `CSA`/`MSA`.
  - **`13,261 / 13,423`** valid `>= 10 s` events overlap `SpO2` recording spans (**`8,759` `HYPO`** and **`4,502` `OSA`**; `162` trailing events [`135` `HYPO`, `27` `OSA`] occur after `SpO2` ends in `0007` [`1`], `0017` [`133`], `0018` [`28`]).
  - **Patient AHI Proxy (`>= 10 s` events/hr):** `4.48`–`82.71` (median `29.54`); `< 5`: `1` patient; `5–15`: `9`; `15–30`: `16`; `>= 30`: `24`.
- **Detection Timing & Scoring-Criteria Clarification:**
  - $\text{SpO}_2$-based models can reproduce aspects of PSG scoring where oxygen desaturation contributes to reference annotations (`OSA` median `6.0%` drop vs `HYPO` median `2.0%`), while missing non-desaturating arousal-driven hypopneas (`60.94%` of evaluable `HYPO` have `< 3%` drop).
  - The Phase 4A baseline performs **real-time-at-window-end detection** (evaluating `[t0, t0 + 30 s)` at `t_end = t0 + 30 s`, subject to the documented `<= 5 s` bounded-interpolation caveat unless `strict_causal=True`), **not** retrospective whole-night detection and **not** pre-onset early-warning prediction.

---

## 2. Window Generation & Eligibility Counts (`30 s` window, `10 s` stride)

- **Total Sliding Windows Extracted (`N = 50`):** **`159,343`**
  - Positive (`1`, valid overlap `>= 10 s`): **`48,167`**
  - Clean Negative (`0`, `0 s` overlap with valid or `< 10 s` events): **`95,580`**
  - Ignored (`-1`, boundary slivers `0 < ov < 10 s` or `< 10 s` spans): **`15,596`**
- **Experiment-Specific Usable Windows (`target in {0, 1}` + signal coverage):**
  - **`P4A-01` / `P4A-02` (`spo2_valid_frac >= 0.70`, `N = 50`):** **`140,522`** (`48,133` pos [`34.25%`], `92,389` neg).
  - **`P4A-03` (`HR`-only, `hr_valid_frac >= 0.70`, `N = 50`):** **`114,306`** (`38,634` pos [`33.80%`], `75,672` neg; `ADV_SDB_0024` drops to `37` negative-only windows).
  - **`P4A-04` (`SpO2 + HR + Flow_DR`, `N = 34`):** **`92,224`** (`33,084` pos [`35.87%`], `59,140` neg), compared against **`92,228`** windows on the matched `N = 34` `SpO2 + HR` baseline.
  - **`P4A-01` Complete-`HR` Sensitivity (`hr_valid_frac >= 0.70`, `N = 50`):** **`113,633`** (`38,617` pos, `75,016` neg).
- **Target Overlap Sensitivity (`>= 15 s` vs `>= 10 s`):** Raising positive overlap from `>= 10 s` to `>= 15 s` shifts `48,133` -> `32,979` positive windows and expands ignored boundary windows to `30,664`.
