# Phase 5D — Quality-Aware Gated Fusion & Complementarity Report

**Date:** 3 December 2026  
**Models Evaluated:** `P5D_Fusion_QualityGate` (Candidate C) & `P5D_Fusion_QualityGate_ModDropout` (Candidate D) on `N = 31` nested CV.  
**Manifest:** [`phase5d_multimodal_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_multimodal_manifest.json)

---

## 1. Clean Evaluation Performance (`N = 31`, `802,150` Seconds)

| Model | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC (95% CI)` | `Brier` / `LogLoss` / **`ECE`** | `EvF1@0.30` | `EvF1@0.50` | `FA/hr@0.30` | `Med Patient EvF1 (IQR)` | `Med Patient FA/hr (IQR)` |
|---|---:|---:|---|---:|---:|---:|---|---|
| **`P5D_Fusion_QualityGate`** | **`0.8515`** (`0.8258–0.8730`) | **`0.6477`** (`0.5796–0.7100`) | `0.1247 / 0.3883 / 0.0215` | **`0.6186`** | **`0.4438`** | `12.755` | **`0.5190`** (`0.4238–0.6685`) | `12.95` (`8.19–18.04`) |
| **`P5D_Fusion_QualityGate_ModDropout`** | `0.8510` (`0.8259–0.8722`) | `0.6428` (`0.5775–0.7010`) | **`0.1241 / 0.3869 / 0.00701`** | `0.6042` | `0.4228` | **`12.589`** | `0.5006` (`0.4268–0.6184`) | `13.34` (`8.30–17.02`) |

- **Best Overall Calibration & Discrimination:** `QualityGate` achieves the highest `1 Hz AUROC` (**`0.8515`**) and `AUPRC` (**`0.6477`**), while adding structured modality dropout (`ModDropout`) preserves clean discrimination (`0.8510 / 0.6428`) and cuts `ECE` to **`0.00701`** (`~10x` lower than zero-shot `P4B-02` `0.06858`).
- **Interpretable Gate Behavior on Clean APSAA (`ModDropout` Mean Gates):** `g_phys = 0.8281`, `g_audio = 0.6064` — smoothly combining physiological desaturation sensitivity with acoustic edge precision.

---

## 2. Complementarity Rescue & False-Alarm Suppression (`ModDropout` vs. `FROZEN_P4B02`)

Evaluating held-out `P5D_Fusion_QualityGate_ModDropout` alongside `FROZEN_P4B02` (`t_enter = 0.45`):
- **Rescuing `P4B-02` Misses (`4,104` `IoU >= 0.30` misses):** Fused predictions recover **`65.06%` (`2,670 / 4,104`)** by any overlap and **`40.03%` (`1,643 / 4,104`)** at `IoU >= 0.30`, including `17.0%` (`145 / 853`) of `0%`-overlap `P4B-02` misses.
- **Separating `P4B-02` True vs. False Alarms (`3,708` TP vs `4,699` FP):** Fused mean probability inside `P4B-02` TPs is **`0.5318`** (`90.43%` overlap) vs **`0.3771`** (`60.44%` overlap) inside `P4B-02` FPs (**`AUROC = 0.7690`**, suppressing false alarms relative to `P4B-02`'s `21.089 FA/hr -> 12.589 FA/hr`).
