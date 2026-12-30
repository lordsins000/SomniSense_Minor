# Phase 5D — Strictly Causal Audio + $\text{SpO}_2$ Multimodal Fusion Research Protocol

**Date:** 3 December 2026  
**Cohort Scope:** `APSAA v2.0` **`N = 31` `SUPERVISED_RESPIRATORY_ELIGIBLE` patients** (`802,150` valid `1 Hz` seconds, `187,606` positive = `23.39%`, `7,812` evaluable obstructive events).  
**Exclusions & Cohort Governance:**
- **`ADV_APSAA_0019`** excluded per Phase 5C-A alignment gate (`ALIGNMENT_UNCERTAIN`, `n_valid = 2/12`, `post-sync r = 0.109`).
- **`ScienceDB 19070 V5` (`N = 50`):** Strictly excluded from `1 Hz` fusion (`0/50` verified sub-second PSG alignment; `5.44 dB` room SNR compression).
- **`OSASUD` (`N = 30`):** Restricted to stress-test only; never pooled.

---

## 1. Frozen Reference Preservation & Matched Evaluation Grid

All prior benchmarks remain unmodified:
1. **`FROZEN_P4B02` (`ZERO_SHOT`, `SpO2`-only):** `1 Hz AUROC = 0.7843`, `AUPRC = 0.4880`, `EvF1@0.30 = 0.4572`, `EvF1@0.50 = 0.2148`, `21.089 FA/hr` across the identical `N = 31` valid timestamps (`0` coverage gaps, `0` label mismatches).
2. **`P5D_Phys_Platt_Nested` (`TARGET_DOMAIN_ADAPTED`, `SpO2`-only):** Outer-train-only Platt recalibration of `P4B-02` re-fitted per Phase 5D outer fold (eliminating any cross-fold leak from Phase 5B-02's 32-patient split).
3. **`P5D_Audio_Nested` (`4`-fold Audio-Only Reference):** `CausalAudioMelCNN1D` (`53,569` params, `4 Hz` causal log-mel) trained strictly on each outer-train fold `T_k`.

---

## 2. Preserved Task B Target Definition (`1.0 Hz`)

- **Positive (`y = 1`):** `Obstructive Apnea` (`>= 10.0 s`) + `Hypopnea` (`>= 10.0 s`).
- **`IGNORE` (`y = -1`):** `Central Apnea`, `Mixed Apnea`, sub-10s intervals, `< 0.70` trailing `SpO2` support (`30 s`), `< 0.70` trailing affine audio support (`30 s`), and isolated `No Effort` intervals. Never converted to negatives (`y = 0`).
- **Acoustical Exclusion:** `Snore` annotations are never positive targets; `Task A` remains strictly separated.

---

## 3. Predeclared Operating Points, Statistical Tests & Stress Suite

- **Alarm-Budget Regimes (tuned strictly inside outer-train patients `T_k`, evaluated once on untouched outer `test_k`):**
  1. Unconstrained **`Max-F1` (`EvF1@IoU 0.30`)**
  2. **`<= 10 FA/hr`** calibration constraint
  3. **`<= 5 FA/hr`** calibration constraint
- **Paired Inference:** `1,000`-replicate paired patient-clustered bootstrap (`n = 31` independent patients) comparing each fusion model simultaneously against `FROZEN_P4B02`, `P5D_Phys_Platt_Nested`, and `P5D_Audio_Nested`.
- **End-to-End Degradation Suite (zero test-label tuning):** Normal, Ambient Noise + Attenuated Audio (`0.15x + sigma=0.04` through actual causal DSP + CNN checkpoints), Silence-Clipped Audio (`33%` dropouts + `8x` clipping), Missing Audio (`a_mask = 0`), Reduced `SpO2` (`50%` dropouts), and Both Modalities Degraded.
