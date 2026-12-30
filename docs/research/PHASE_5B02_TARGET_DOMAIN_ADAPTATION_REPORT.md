# Phase 5B-02 Task B — Target-Domain Calibration & Adaptation Report (`TARGET_DOMAIN_ADAPTED`)

**Date:** 3 December 2026  
**Protocol Separation:** Protocol 1 (**`ZERO_SHOT`** reference preserved untouched from Phase 5B-01) vs. Protocol 2 (**`TARGET_DOMAIN_ADAPTED`**, `4`-fold patient-grouped `StratifiedGroupKFold`, `24` calibration / `8` held-out patients per fold, `0` patient overlap).  
**Adapted Outputs:** `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\phase5b02\P5B02_ADAPT_PLATT\oof_predictions.npz`, `P5B02_ADAPT_ISOTONIC\oof_predictions.npz`  
**Manifest:** [`phase5b02_adaptation_and_sensitivity.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b02_adaptation_and_sensitivity.json)

---

## 1. Held-Out Cross-Fitted Calibration Results (`N = 32` Patients, `826,060` Seconds)

*All metrics below for adapted variants are evaluated strictly on held-out patients (`TARGET_DOMAIN_ADAPTED`), never on the calibration patients used to fit slopes, intercepts, isotonic maps, or hysteresis thresholds.*

| Variant | Protocol | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC (95% CI)` | `Brier` / `LogLoss` | `EvF1@0.30` | `EvF1@0.50` | `FA/hr@0.30` | `Delay` (`s`) |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| **`ZERO_SHOT_REF`** | `ZERO_SHOT` | `0.7835` (`0.7509–0.8125`) | `0.4853` (`0.4220–0.5389`) | `0.1525` / `0.4602` | `0.4520` | `0.2098` | `21.328` | `+3.0` |
| **`ADAPTED_THRESH_ONLY_MAXF1`** | `TARGET_DOMAIN_ADAPTED` | `0.7835` (`0.7509–0.8125`) | `0.4853` (`0.4220–0.5389`) | `0.1525` / `0.4602` | **`0.4841`** | `0.2350` | `20.352` | `+5.0` |
| **`ADAPTED_PLATT_FIXED_HYST045`** | `TARGET_DOMAIN_ADAPTED` | `0.7827` (`0.7502–0.8119`) | `0.4831` (`0.4218–0.5362`) | **`0.1479`** / **`0.4465`** | **`0.4816`** | **`0.2369`** | **`18.352`** | `+6.0` |
| **`ADAPTED_PLATT_MAXF1`** | `TARGET_DOMAIN_ADAPTED` | `0.7827` (`0.7502–0.8119`) | `0.4831` (`0.4218–0.5362`) | `0.1479` / `0.4465` | `0.4763` | `0.2325` | `18.953` | `+6.0` |
| **`ADAPTED_PLATT_FA_LE_10`** | `TARGET_DOMAIN_ADAPTED` | `0.7827` (`0.7502–0.8119`) | `0.4831` (`0.4218–0.5362`) | `0.1479` / `0.4465` | `0.3266` | `0.1312` | **`8.062`** | `+9.0` |
| **`ADAPTED_PLATT_FA_LE_5`** | `TARGET_DOMAIN_ADAPTED` | `0.7827` (`0.7502–0.8119`) | `0.4831` (`0.4218–0.5362`) | `0.1479` / `0.4465` | `0.1937` | `0.0641` | **`4.306`** | `+10.0` |
| **`ADAPTED_ISOTONIC_MAXF1`** | `TARGET_DOMAIN_ADAPTED` | `0.7819` (`0.7491–0.8112`) | `0.4779` (`0.4172–0.5303`) | **`0.1470`** / **`0.4418`** | `0.4577` | `0.2152` | **`16.648`** | `+6.0` |

### Paired `1,000`-Draw Patient-Clustered Bootstrap (`Adapted - ZERO_SHOT_REF`)

- **`ADAPTED_PLATT` (`logit` recalibration):** `ΔAUROC = -0.0008 (-0.0018 to +0.0001)`, `ΔAUPRC = -0.0020 (-0.0050 to +0.0010)`, **`ΔBrier = -0.0048 (-0.0088 to -0.0005)`** — statistically significant Brier improvement with zero ranking degradation.
- **`ADAPTED_ISOTONIC`:** `ΔBrier = -0.0056 (-0.0094 to -0.0014)`, **but statistically significant minor loss in ranking (`ΔAUROC = -0.0015 [-0.0029, -0.0003]`, `ΔAUPRC = -0.0070 [-0.0114, -0.0027]`)** due to step-function ties despite `~620k` calibration seconds per fold (`24` patients).

---

## 2. Fold Parameter Stability & `N = 32` Statistical Uncertainty

| Fold | `N_cal / N_test` | Platt Slope | Platt Intercept | Cal `1 Hz` F1 Thr (Raw / Platt) | `Platt Max-F1` Hyst (`s, te, tx, mg`) | `Platt FA<=10` Hyst | `Platt FA<=5` Hyst |
|---|---:|---:|---:|---|---|---|---|
| `0` | `24 / 8` | `1.0371` | `-0.3822` | `0.300 / 0.225` | `(1, 0.45, 0.30, 0)` | `(1, 0.60, 0.45, 5)` | `(1, 0.65, 0.50, 5)` |
| `1` | `24 / 8` | `1.1282` | `-0.3789` | `0.325 / 0.225` | `(1, 0.45, 0.30, 0)` | `(1, 0.60, 0.45, 0)` | `(1, 0.65, 0.50, 5)` |
| `2` | `24 / 8` | `1.0358` | `-0.4139` | `0.300 / 0.225` | `(1, 0.45, 0.30, 0)` | `(1, 0.60, 0.45, 5)` | `(1, 0.65, 0.50, 0)` |
| `3` | `24 / 8` | `1.0525` | `-0.4164` | `0.300 / 0.200` | `(1, 0.40, 0.25, 0)` | `(1, 0.60, 0.45, 5)` | `(1, 0.65, 0.50, 5)` |

- **Stability & Sample-Size Caveat (`N = 32`):** Parametric `2`-parameter Platt scaling (`slope ≈ 1.036–1.128`, `intercept ≈ -0.416 to -0.379`) and hysteresis `t_enter` are remarkably stable across `4` folds (`8` test patients/fold), whereas `merge_gap_s` (`0` vs `5`) and `1 Hz` AUROC/AUPRC (`±0.03–0.06` CI width) show expected finite-cohort uncertainty. Target adaptation improves calibration (`Brier 0.1525 -> 0.1479`) and raises `Event F1@0.30` (`0.4520 -> 0.4816–0.4841`), **but cannot decouple false alarms from sensitivity on `SpO2` alone** (no target-adapted `FA <= 5` regime preserves viable sensitivity).
