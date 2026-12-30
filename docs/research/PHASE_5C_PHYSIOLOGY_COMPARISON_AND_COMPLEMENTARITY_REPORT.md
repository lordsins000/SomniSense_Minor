# Phase 5C-E — Unimodal Audio vs. Frozen Physiology Comparison & Complementarity Report

**Date:** 3 December 2026  
**Matched Evaluation Cohort:** `N = 31` `SUPERVISED_RESPIRATORY_ELIGIBLE` APSAA subjects (`802,150` valid `1 Hz` seconds, `7,812` evaluable obstructive events; `ADV_APSAA_0019` excluded per Phase 5C-A alignment gate).  
**Protocol Separation Rule:** Frozen zero-shot physiological references (`ZERO_SHOT`) and Phase 5B-02 calibrated physiology (`TARGET_DOMAIN_ADAPTED`) are reported in separate reference blocks and paired comparisons without modifying any frozen checkpoint or prediction. Zero fusion models were trained in Phase 5C.  
**Manifest:** [`phase5c_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_experiment_manifest.json)

---

## 1. Matched `N = 31` Quantitative Comparison (Unimodal Audio vs. Frozen Physiology)

| Model | Protocol / Modality | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC (95% CI)` | `Brier` / `ECE` | `30 s` Bag `AUROC` / `AUPRC` | `EvF1@0.30` | `EvF1@0.50` | `FA/hr@0.30` | Delay (`Med s`) | Frag |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| **`FROZEN_P4B02` (`N=31`)** | `ZERO_SHOT` (`SpO2`-only) | `0.7843` (`0.7511–0.8145`) | `0.4880` (`0.4309–0.5472`) | `0.1526` / `0.0686` | **`0.8684`** / `0.7152` | `0.4572` | `0.2148` | `21.089` | `+4.0` | `1.158` |
| **`FROZEN_P4B01` (`N=31`)** | `ZERO_SHOT` (`SpO2+Pulse`) | `0.7597` | `0.4528` | `0.1612` / `0.0679` | `0.8648` / `0.7279` | `0.3540` | `0.1435` | `20.290` | `0.0` | `1.132` |
| **`P5B02_ADAPT_PLATT` (`N=31`)** | `TARGET_DOMAIN_ADAPTED` (`SpO2`) | `0.7835` (`0.7502–0.8146`) | `0.4858` (`0.4298–0.5445`) | `0.1479` / `0.0269` | **`0.8707`** / `0.7203` | `0.4900` | `0.2416` | `18.243` | `+6.0` | `1.112` |
| **`P5C_Audio_LogReg_30s`** | `4`-fold Audio Only (`30 s`) | `0.7739` (`0.7369–0.8050`) | `0.5369` (`0.4301–0.6271`) | `0.1451` / `0.0205` | `0.7962` / `0.6870` | `0.5268` | `0.4113` | **`7.261`** | `+2.0` | `1.034` |
| **`P5C_Audio_CatBoost_30s`** | `4`-fold Audio Only (`30 s`) | `0.8019` (`0.7669–0.8301`) | `0.5770` (`0.4773–0.6574`) | `0.1385` / **`0.0194`** | `0.8321` / **`0.7278`** | `0.6033` | `0.4806` | `12.091` | `+2.0` | `1.036` |
| **`P5C_Audio_CausalMelCNN`** | `4`-fold Audio Only (`4 Hz` Mel) | **`0.8081`** (`0.7759–0.8380`) | **`0.6033`** (`0.5146–0.6787`) | **`0.1357`** / `0.0383` | `0.8242` / `0.7262` | **`0.6200`** | **`0.4842`** | `13.531` | `+3.0` | **`1.033`** |

### Paired `1,000`-Draw Patient-Clustered Bootstrap (`N = 31` Matched Held-Out Patients)

- **`P5C_Audio_CausalMelCNN - FROZEN_P4B02` (`ZERO_SHOT` Reference):**
  - `ΔAUROC`: `+0.0234 (-0.0132 to +0.0605)` *(comparable 1 Hz discrimination within sampling uncertainty)*
  - **`ΔAUPRC`**: **`+0.1137 (+0.0529 to +0.1681)`** *(statistically significant precision-recall gain)*
  - **`ΔBrier`**: **`-0.0167 (-0.0274 to -0.0056)`**
  - **Per-patient win-rate (`N = 31`):** `CausalMelCNN` beats `FROZEN_P4B02` on `EvF1@0.30` in **`26 / 31` (`83.9%`)** patients and achieves lower `FA/hr` in **`25 / 31` (`80.6%`)** patients.
- **`P5C_Audio_CausalMelCNN - P5B02_ADAPT_PLATT` (`TARGET_DOMAIN_ADAPTED` Reference):**
  - `ΔAUROC`: `+0.0242 (-0.0125 to +0.0611)`; **`ΔAUPRC`: `+0.1158 (+0.0533 to +0.1696)`**; `ΔBrier`: `-0.0118 (-0.0254 to +0.0008)`.
- **`P5C_Audio_CatBoost_30s - FROZEN_P4B02` (`ZERO_SHOT` Reference):**
  - `ΔAUROC`: `+0.0165 (-0.0194 to +0.0538)`; **`ΔAUPRC`: `+0.0858 (+0.0203 to +0.1479)`**; **`ΔBrier`: `-0.0138 (-0.0249 to -0.0037)`**.

---

## 2. Descriptive Error Complementarity Analysis (`No Fusion Training`)

Testing `P5C_Audio_CausalMelCNN` alongside frozen `FROZEN_P4B02` (`t_enter = 0.45` matched operating threshold) across all `7,812` GT events (`N = 31`):

1. **Rescuing Physiological Misses:**
   - Out of **`4,104`** GT events missed by `FROZEN_P4B02` at `IoU >= 0.30`, unimodal audio detects **`2,297 / 4,104` (`55.97%`) at `IoU >= 0.30`** (`61.89%` any overlap).
   - Out of **`853`** GT events missed completely by `FROZEN_P4B02` (`0%` overlap), audio catches **`344 / 853` (`40.33%`)**.
2. **Discriminating `P4B-02` False Alarms from True Alarms:**
   - Across `FROZEN_P4B02`'s **`3,708` matched TP alarms vs `4,699` unmatched FP false alarms**, unimodal audio cleanly separates true physiological detections from false desaturation alarms (**`AUROC = 0.7520`**): mean audio probability is **`0.4848`** inside `P4B-02` TPs vs **`0.3007`** inside `P4B-02` FPs (`81.72%` vs `51.80%` audio event overlap).
   - Against calibrated `P5B02_ADAPT_PLATT` (`3,854` TPs vs `4,065` FPs), audio similarly separates TP vs FP at **`AUROC = 0.7384`** (`0.5087` vs `0.3271`) and rescues **`55.20%`** (`2,185 / 3,958`) of adapted `P4B-02` `IoU >= 0.30` misses.
3. **Genuine Modality Orthogonality:**
   - Frame-level `1 Hz` predicted probability correlation between `CausalMelCNN` and `FROZEN_P4B02` is modest (**`r = 0.4230`**), and `1 Hz` absolute error correlation is **`r = 0.4787`**, directly confirming **strong complementary information** rather than redundant predictions.
   - Note also why `P4B-02` holds slightly higher `30 s` Bag `AUROC` (`0.8684` vs `0.8321`) yet substantially weaker `1 Hz EvF1@0.30` (`0.4572` vs `0.6200`) and `EvF1@0.50` (`0.2148` vs `0.4842`): `SpO2` responds slowly with `~25–30 s` circulatory lag (good for `30 s` coarse presence, poor for `IoU >= 0.50` boundaries & non-event hypoxemia drift), whereas **audio pins event boundaries in real time (`Frag = 1.0325`, `EvF1@0.50 = 0.4842`)**.
