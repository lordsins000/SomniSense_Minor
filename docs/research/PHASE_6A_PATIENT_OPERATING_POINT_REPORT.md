# Phase 6A — Patient Operating-Point Calibration & Heterogeneity Report

**Date:** 3 December 2026  
**Manifest:** [`phase6a_operating_points_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_operating_points_manifest.json)

---

## 1. Population Operating Points (Selected Strictly Inside Outer-Train `T_k`)

To address Phase 5D's inner-to-outer alarm overshoot (`fa_le_5` drifting to `5.35–5.71 FA/hr`), we evaluated four strictly training-only policies (`maxf1`, `fa_le_10`, `fa_le_5`, and `fa_le_5_conservative` selecting at `inner <= 3.5 FA/hr` safety margin) on untouched outer `test_k`:

| System (`N = 31` Held-Out) | Regime | `EvF1@0.30` | `Sens / Prec` | `EvF1@0.50` | **`FA/hr`** (`Pooled`) | **`FA/hr` Med (IQR)** | `% FA<=5` | `% FA<=10` | `% Sens>=0.4` |
|---|---|---:|---|---:|---:|---|---:|---:|---:|
| **`BoundedGate_ModDropout`** | `maxf1` | `0.6061` | `0.587 / 0.626` | `0.4205` | `12.297` | `13.08 (8.02–16.57)` | `6.5%` | `38.7%` | `74.2%` |
| **`BoundedGate_ModDropout`** | `fa_le_10` | `0.6104` | `0.559 / 0.672` | `0.4197` | **`9.577`** | `9.17 (5.15–12.34)` | `25.8%` | `54.8%` | `58.1%` |
| **`BoundedGate_ModDropout`** | `fa_le_5` | `0.5648` | `0.452 / 0.752` | `0.3734` | `5.233` | `4.08 (2.24–6.94)` | `58.1%` | `87.1%` | `41.9%` |
| **`BoundedGate_ModDropout`** | `fa_le_5_cons` | `0.5426` | `0.420 / 0.768` | `0.3587` | **`4.452`** | `3.68 (1.68–6.39)` | `64.5%` | `90.3%` | `35.5%` |
| **`AudioPriority_Boundary`** | `fa_le_5` | `0.6096` | `0.515 / 0.746` | `0.4347` | `6.144` | `5.01 (3.71–8.13)` | `48.4%` | `83.9%` | `51.6%` |
| **`AudioPriority_Boundary`** | `fa_le_5_cons` | `0.5707` | `0.454 / 0.768` | `0.3888` | **`4.766`** | `3.99 (2.67–6.11)` | `64.5%` | `90.3%` | `41.9%` |
| **`DualPath_Boundary`** | `maxf1` | **`0.6656`** | `0.676 / 0.656` | **`0.5352`** | `12.418` | `12.38 (6.79–16.64)` | `9.7%` | `32.3%` | **`83.9%`** |
| **`DualPath_Boundary`** | `fa_le_10` | **`0.6479`** | `0.619 / 0.680` | **`0.5096`** | `10.224` | `10.03 (5.72–13.71)` | `12.9%` | `48.4%` | `71.0%` |
| **`DualPath_Boundary`** | `fa_le_5` | **`0.6229`** | `0.526 / 0.764` | **`0.4817`** | `5.713` | `4.83 (3.59–7.22)` | `51.6%` | `87.1%` | `48.4%` |
| **`DualPath_Boundary`** | `fa_le_5_cons` | **`0.5833`** | `0.464 / 0.785` | **`0.4264`** | **`4.443`** | `3.81 (2.10–5.27)` | **`71.0%`** | **`93.5%`** | `45.2%` |

- **Median Delay & Fragmentation (`DualPath`):** `Max-F1` median delay **`2.0 s` (IQR `-0.5 to 3.5 s`)**, frag **`1.0314` (`1.010–1.055`)**; `fa_le_5` median delay **`5.0 s` (`3.0–6.0 s`)**, frag **`1.0039`**; `fa_le_5_cons` median delay **`5.5 s` (`4.25–7.0 s`)**, frag **`1.0000`**.
- **Conservative Margin Achieves Pooled Budget (`<= 5 FA/hr`) Without Test Leakage:** Selecting at `<= 3.5 FA/hr` inside `T_k` brings held-out pooled `FA/hr` strictly below `5.0` across all architectures (`4.443–4.766 FA/hr`), with **`71.0%` (`22 / 31`) of patients `<= 5 FA/hr`** and **`93.5%` (`29 / 31`) `<= 10 FA/hr`** on `DualPath_Boundary`. Yet **`29%` of nights still exceed `5 FA/hr`**.

---

## 2. Diagnostic Non-Deployable Per-Patient Oracle Ceiling (`BoundedGate_ModDropout`)

> **WARNING — NON-DEPLOYABLE DIAGNOSTIC ONLY:** Per-patient thresholds fit retrospectively using that patient's ground-truth labels cannot be deployed clinically and serve exclusively to separate threshold-transfer variance from intrinsic precision limits.

- **Oracle Constraint (`<= 5.0 FA/hr` per individual night):** Satisfies `FA <= 5.0/hr` on `100.0%` of nights (`median FA = 3.92, IQR 3.36–4.32`), **yet only `25.8%` (`8 / 31`) of nights achieve `Sens >= 0.40`** (`median EvF1@0.30 = 0.4069 [0.3005–0.5175]`).
- **Interpretation:** Cohort-wide clinical compliance at `<= 5 FA/hr` with high sensitivity cannot be solved by threshold recalibration alone — noisy nights require better SNR-invariant artifact suppression and respiratory/snore separation inside the representation itself.
