# Phase 5D — Progressive Late Fusion Baseline Report

**Date:** 3 December 2026  
**Cohort:** `APSAA v2.0` (`N = 31` eligible patients, `802,150` valid `1 Hz` seconds, `7,812` GT events; `4 × 4` strict nested CV).  
**Manifest:** [`phase5d_multimodal_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_multimodal_manifest.json)

---

## 1. Progressive Candidate Comparison (`Max-F1` Held-Out Evaluation)

| System | Modality / Config | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC (95% CI)` | `Brier` / `LogLoss` / `ECE` | `EvF1@0.30` (`Sens / Prec`) | `EvF1@0.50` | `FA/hr@0.30` | Delay (`Med s`) | Frag |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| **`FROZEN_P4B02`** | `ZERO_SHOT` (`SpO2`) | `0.7843` (`0.7511–0.8145`) | `0.4880` (`0.4309–0.5472`) | `0.1526 / 0.4607 / 0.0686` | `0.4572` (`0.4747 / 0.4411`) | `0.2148` | `21.089` | `+4.0` | `1.158` |
| **`P5D_Phys_Platt_Nested`** | `TARGET_ADAPTED` (`SpO2`) | `0.7827` (`0.7508–0.8133`) | `0.4777` (`0.4248–0.5340`) | `0.1484 / 0.4477 / 0.0280` | `0.4871` (`0.4956 / 0.4789`) | `0.2372` | `18.908` | `+6.0` | `1.120` |
| **`P5D_Audio_Nested`** | Nested Audio (`MelCNN`) | `0.8082` (`0.7760–0.8380`) | `0.6033` (`0.5146–0.6787`) | `0.1357 / 0.4291 / 0.0383` | **`0.6275`** (`0.6779 / 0.5841`) | **`0.5106`** | `16.924` | **`+1.0`** | **`1.040`** |
| **`P5D_Fusion_LogReg_NoQC`** | Candidate A1 (`6` dims) | **`0.8495`** (`0.8234–0.8715`) | **`0.6402`** (`0.5709–0.7021`) | `0.1262 / 0.3905 / 0.0279` | `0.6080` (`0.6124 / 0.6037`) | `0.4175` | `14.097` | `+2.0` | `1.059` |
| **`P5D_Fusion_LogReg_QC`** | Candidate A2 (`13` dims) | `0.8486` (`0.8224–0.8719`) | `0.6406` (`0.5706–0.7020`) | `0.1265 / 0.3919 / 0.0278` | `0.6100` (`0.6022 / 0.6180`) | `0.4261` | `13.051` | `+2.0` | `1.055` |
| **`P5D_Fusion_CatBoost`** | Candidate B (`depth=3`) | `0.8456` (`0.8192–0.8663`) | `0.6251` (`0.5610–0.6806`) | `0.1274 / 0.3953 / 0.0300` | `0.6144` (`0.5814 / 0.6513`) | `0.4530` | **`10.915`** | `+2.0` | `1.040` |

---

## 2. Key Baseline Findings

1. **Minimal Linear Logit Fusion Delivers Strong Gain:** `P5D_Fusion_LogReg_NoQC` (`[z_phys, z_aud, m_p, m_a, both, z_p*z_a]`) assigns positive weights to both modalities in `4 / 4` outer folds (`coef_phys = 0.849–1.018`, `coef_aud = 0.579–1.134`), raising `1 Hz AUROC` from `0.7843` (`P4B-02`) and `0.8082` (`Audio`) to **`0.8495`** and lifting `AUPRC` to **`0.6402`** while lowering `FA/hr` to `14.097`.
2. **CatBoost Early-Stopping Over-Pruned Fold 2:** Because `depth=3` trees overfit inner splits cleanly in `Fold 2` (`best_iter = 0`), `CatBoost` trailed logistic fusion on continuous ranking (`AUROC 0.8456`, `AUPRC 0.6251`), confirming low-dimensional linear/gated meta-learners are better calibrated on `N = 31`.
3. **Localization Trade-Off vs. Unimodal Audio (`Max-F1`):** While fusion cuts `FA/hr` by `16.7%–35.5%` relative to `P5D_Audio_Nested` (`16.924 -> 10.915–14.097`), `P5D_Audio_Nested` retains higher `EvF1@0.50` (`0.5106` vs `0.4175–0.4530`) because instantaneous audio tracks exact apnea/hypopnea edges (`median delay +1.0 s`) without `SpO2` desaturation lag.
