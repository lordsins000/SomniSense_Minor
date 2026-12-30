# Phase 5C-A — Audio Data Availability, Quality & Synchronization Eligibility Report

**Date:** 3 December 2026  
**Scope:** Full streaming audit across `APSAA v2.0` (`N = 32`, `3.93 GB` zip) and `ScienceDB 19070 V5` (`N = 50`, `39.60 GB` zip) — zero archive extraction, zero OA/Hypopnea label usage during synchronization.  
**Manifest:** [`phase5c_audio_availability_and_sync.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_audio_availability_and_sync.json)

---

## 1. Cohort-Wide Audio Availability & Eligibility Summary

| Cohort | Streams Audited | Format | Total Duration | `SUPERVISED_RESPIRATORY_ELIGIBLE` | `SUPERVISED_SNORE_ONLY` | `LABEL_INDEPENDENT_ONLY` | `ALIGNMENT_UNCERTAIN` | `AUDIO_UNREADABLE` |
|---|---:|---|---:|---:|---:|---:|---:|---:|
| **`APSAA v2.0` (`N = 32`)** | `32` WAVs (`32/32`) | `4,000 Hz`, 1-ch, `PCM_16` | `234.954 h` | **`31`** | `0` | `0` | **`1`** (`ADV_APSAA_0019`) | `0` |
| **`ScienceDB 19070` (`N = 50`)** | `48` Phone + `45` Rec (`98` segs = `146` WAVs) | `8,000 Hz`, 1-ch, `PCM_16` | `484.01 h` Phone / `498.34 h` Rec | **`0`** | **`0`** | **`48`** *(11 coarse-anchored exploratory)* | **`2`** (`0034`, `0035`) | `0` |

- **Predeclared APSAA Sync Gate Criteria (locked prior to modeling):** `PCM_16` QC pass (`clip < 5%`, `exact_zero < 25%`, `near_silent < 30%`), `>= 4 / 12` valid local cross-correlation segments (`r >= 0.15`, `z >= 3.0`), full-night affine post-sync `lag0_r >= 0.15`, `|residual_lag| <= 0.20 s`, `loocv_rmse_s <= 1.50 s`, and `loocv_max_abs_s <= 3.00 s`.
- **Other Datasets (Governance Lock):** `PSG-IPA` (annotation robustness only), `OSASUD` (`DO NOT POOL`, stress-test only), `UCDDB` (`2/25` pilot, exploratory), `SLPDB` (`30 s` SO2 benchmark), `MESA` (deferred). Zero additional downloads performed.

---

## 2. APSAA v2.0 Independent Affine Synchronization (`WAV` ↔ `Snore_EG`, `N = 32`)

Re-evaluating Phase 5B-01 (`-4.8` to `+0.3 s` lag, `~-40 ppm` drift) via `12`-segment local `10 Hz` cross-correlation (`WAV log-RMS` vs demeaned `|Snore_EG|`) and condition-safe centered IRLS Huber regression (`t_poly = slope * t_audio + intercept_s`):

- **`N = 31 / 32` Verified (`SUPERVISED_RESPIRATORY_ELIGIBLE`):**
  - **Offset (`intercept_s`):** `[-0.791, +1.194, +3.346] s` (`min / med / max`).
  - **Clock Skew (`ppm_skew`):** **`+33.68` to `+66.23 ppm`** (median **`+42.26 ppm`**, consistent across all 31 eligible recordings).
  - **Post-Sync Correlation Jump (`lag = 0`):** Uncalibrated `raw_fullnight_lag0_r` median **`0.0337`** -> affine-synced `synced_fullnight_lag0_r` median **`0.4450`** (`13.2x` gain); residual lag `= 0.0 s` median (`30 / 31` at `0.0 s`, `1 / 31` [`ADV_APSAA_0010`] at `+0.1 s`; all `<= 0.20 s`).
  - **Leave-One-Segment-Out Cross-Validation Error:** `loocv_rmse_s` = **`[0.000, 0.041, 0.094, 0.357] s`** (`min / med / p95 / max`); `loocv_max_abs_s` = **`[0.000, 0.073, 0.190, 1.028] s`**. Worst-case intra-night affine uncertainty (`1.028 s`) is well inside both `30 s` primary and `10 s` sensitivity windows.
  - **Independent Snore RMS Diagnostic:** Unaligned vs aligned `WAV RMS ratio in Snore` improved from median **`1.9931x` -> `2.0627x`**.
- **Excluded Subject (`ALIGNMENT_UNCERTAIN`):** **`ADV_APSAA_0019`** passed acoustic QC (`clip = 0.0`, `exact_zero = 0.0177`, `near_silent = 0.0`) but failed independent alignment (`n_valid = 2 / 12` segments, `post-sync lag0_r = 0.109 < 0.15`), so it is strictly excluded from supervised Task A and Task B evaluation.

---

## 3. Acoustic Signal Quality Comparison (`APSAA` vs. `ScienceDB 19070 V5`)

| Acoustic Quality Indicator | `APSAA` (`N = 32`, `4 kHz`) | `ScienceDB` Phone (`N = 48`, `8 kHz`) | `ScienceDB` Recorder (`N = 45`, `8 kHz`) |
|---|---|---|---|
| **Max Clipping Fraction** | `0.000037` (`0.0037%`) | `0.000000` (`0.0%`) | `0.000038` (`0.0038%`) |
| **Max Exact-Zero Fraction** | `0.026624` (`2.66%`) | `0.007904` (`0.79%`) | `0.035855` (`3.59%`) |
| **Near-Silent `1 s` Fraction (`med / max`)** | `0.0 / 0.0` | `0.0 / 0.0` | `0.0 / 0.0` |
| **Dynamic Range `p95–p05` (`min / med / max dB`)** | `16.28 / 27.64 / 36.21` | `LOW_DYNAMIC_RANGE` flag present | `LOW_DYNAMIC_RANGE` flag present |
| **`SNR` Proxy `p90–p10` (`med [range] dB`)** | **`23.17`** (`10.26–32.38`) | **`5.29`** | **`5.44`** |

**Key Cohort Finding:** `ScienceDB 19070` recordings have dramatically compressed acoustic SNR (`~5.3–5.4 dB` room/ambient floor vs `23.17 dB` close polygraph mic in APSAA) alongside unresolved sample-zero offsets (`0/50` verified sub-second PSG alignment; Phase 3E `11` `METADATA_ANCHORED_WITH_QUANTIFIED_UNCERTAINTY` restricted strictly to isolated coarse exploratory checks).
