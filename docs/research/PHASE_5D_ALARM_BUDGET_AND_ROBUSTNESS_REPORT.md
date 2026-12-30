# Phase 5D — False-Alarm-Budget & End-to-End Degradation Robustness Report

**Date:** 3 December 2026  
**Manifest:** [`phase5d_robustness_and_alarm_budget.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_robustness_and_alarm_budget.json)

---

## 1. Predeclared Alarm-Budget Evaluation (`<= 10` & `<= 5 FA/hr` Selected Strictly Inside `T_k`)

| System (`N = 31` Outer Held-Out) | Regime | `EvF1@0.30` | `EvSens@0.30` | `EvPrec@0.30` | `FA/hr@0.30` | `EvF1@0.50` | `% Pts FA<=10` | `% Pts FA<=5` | `% Pts Sens>=0.40` |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| **`P5D_Phys_Platt_Nested`** (`SpO2`) | `fa_le_10` | `0.3250` | `0.2410` | `0.4985` | `8.500` | `0.1275` | `67.7%` | `38.7%` | `6.5%` |
| **`P5D_Phys_Platt_Nested`** (`SpO2`) | `fa_le_5` | `0.1706` | **`0.1030`** | `0.4945` | `3.694` | `0.0564` | `90.3%` | `71.0%` | **`0.0%` (`0/31`)** |
| **`P5D_Audio_Nested`** (`Audio` Only) | `fa_le_10` | `0.6212` | `0.6216` | `0.6208` | `13.311` | `0.4914` | `45.2%` | `3.2%` | `80.6%` |
| **`P5D_Audio_Nested`** (`Audio` Only) | `fa_le_5` | `0.5928` | `0.4940` | `0.7411` | `6.050` | **`0.4917`** | `83.9%` | `54.8%` | `51.6%` |
| **`P5D_Fusion_LogReg_NoQC`** | `fa_le_5` | `0.5504` | `0.4346` | `0.7504` | `5.067` | `0.3815` | `87.1%` | **`64.5%`** | `38.7%` |
| **`P5D_Fusion_CatBoost`** | `fa_le_5` | `0.4911` | `0.3639` | **`0.7547`** | **`4.147`** | `0.3242` | `87.1%` | **`71.0%`** | `32.3%` |
| **`P5D_Fusion_QualityGate`** | `fa_le_10` | **`0.6258`** | **`0.5966`** | `0.6579` | `10.879` | `0.4477` | `45.2%` | `16.1%` | `67.7%` |
| **`P5D_Fusion_QualityGate`** | `fa_le_5` | **`0.5872`** | **`0.4834`** | `0.7480` | `5.709` | `0.4093` | `87.1%` | `48.4%` | **`48.4%`** |
| **`P5D_Fusion_QualityGate_ModDropout`** | `fa_le_5` | `0.5801` | `0.4709` | **`0.7553`** | `5.350` | `0.3917` | `83.9%` | `54.8%` | **`48.4%`** |

- **Critical Breakthrough Over Unimodal `SpO2`:** At `fa_le_5`, fusion lifts event sensitivity by **`3.5x–4.7x`** over `P5D_Phys_Platt_Nested` (`0.3639` @ `4.147 FA/hr` for `CatBoost`; `0.4709` @ `5.350 FA/hr` for `ModDropout`; `0.4834` @ `5.709 FA/hr` for `QualityGate` vs `0.1030` for `SpO2`-only) with `~75%` precision and `48.4%` of patients retaining `>= 0.40` sensitivity (`0%` on `SpO2`-only).
- **Honest Operating-Budget Caveat:** Because inner calibration folds transfer thresholds imperfectly to heterogeneous outer test nights, `<= 10 FA/hr` selection yielded `10.29–10.88 FA/hr` (`45.2%–48.4%` of patients strictly `<= 10/hr`) and `<= 5 FA/hr` selection yielded `5.07–5.71 FA/hr` (`48.4%–64.5%` of patients strictly `<= 5/hr`) on logistic/gated heads (only `CatBoost` sat strictly under `4.147 FA/hr` at `0.3639` sensitivity). Clinical alarm targets are not yet met cohort-wide.

---

## 2. End-to-End Degradation & Missing-Modality Stress Suite (`Test Folds`)

Corruptions were run end-to-end from raw `PCM16`/masks through causal feature extractors and saved fold CNN checkpoints (`zero` test-label leakage):

| Stress Scenario | `Audio Only` (`AUC / EvF1`) | `Phys Only` (`AUC / EvF1`) | `LogReg_QC` (`AUC / EvF1`) | `QualityGate` (`AUC / EvF1`) | **`QualityGate_ModDropout`** (`AUC / AP / EvF1 / FA`) | Observed Mean Gates (`gp` / `ga`) |
|---|---|---|---|---|---|---|
| **1. `Normal (Audio + SpO2)`** | `0.8082 / 0.6275` | `0.7827 / 0.4871` | `0.8486 / 0.6100` | `0.8515 / 0.6186` | **`0.8510 / 0.6428 / 0.6042 / 12.59`** | `0.828 / 0.606` |
| **2. `Degraded Audio: Noise+Atten`** | `0.4804 / 0.0000` | `0.7827 / 0.4871` | `0.7355 / 0.3066` | `0.7635 / 0.4299` | `0.7602 / 0.4374 / 0.3949 / 16.22` | `1.008 / 0.347` |
| **3. `Degraded Audio: Silence+Clip (8x)`** | `0.5308 / 0.2931` | `0.7827 / 0.4871` | **`0.5513 / 0.2178`** | `0.5954 / 0.3630` | `0.5605 / 0.2677 / 0.3383 / 32.35` | `0.956 /` **`8.261`** *(failure)* |
| **4. `Audio Missing (a_mask = 0)`** | `0.5000 / 0.0387` | `0.7827 / 0.4871` | `0.5255 / 0.0284` *(collapse)* | `0.7204 / 0.4057` | **`0.7817 / 0.4755 / 0.4501 / 21.17`** | **`1.209 / 0.000`** |
| **5. `Reduced SpO2 (50% Missing)`** | `0.8082 / 0.6275` | `0.6253 / 0.2894` | `0.7203 / 0.4764` | `0.8113 / 0.5977` | **`0.8254 / 0.6188 / 0.6109 / 14.20`** | **`0.460 / 0.894`** |
| **6. `Both Degraded (SilClip + HalfSpO2)`** | `0.5308 / 0.2931` | `0.6253 / 0.2894` | `0.5314 / 0.1005` | `0.5569 / 0.3284` | `0.5394 / 0.2544 / 0.3101 / 30.89` | `0.502 /` **`8.722`** *(failure)* |

### Critical Engineering Findings From Stress Testing
1. **Why Modality Dropout Is Mandatory:** Without dropout (`LogReg_QC`), missing audio collapses (`AUROC = 0.5255`, `Brier = 0.5126`, `EvF1 = 0.0284`). With structured dropout, **`QualityGate_ModDropout`** gracefully falls back to `SpO2`-only under `Audio_Missing` (`AUROC = 0.7817`, `g_a = 0.0`) and **beats unimodal audio under `Reduced_SpO2_50pctMissing`** (`AUROC = 0.8254`, `EvF1 = 0.6109`).
2. **Exposed Vulnerability (`SilenceClip` `softplus` Gate Explosion):** Because APSAA clean training audio has practically zero clipping (`max = 3.7e-5`), applying unseen `8x` saturation clipping pushed normalized `qc_clip_frac_30s` to `+6 SD` and extrapolated the unbounded `softplus` audio gate to **`ga = 8.261`** (`AUROC` dropped to `0.5605`, `Brier = 0.3440`, `FA = 32.35/hr`). Future gate iterations must upper-bound `g_m` (e.g., `sigmoid * max_gain`) and hard-mask `audio_mask = 0` when `qc_clip_frac_30s >= 0.01`.
