# Phase 5C Gate Decision — Unimodal Causal Audio Research

**Date:** 3 December 2026  
**Compliance Statement:** Zero multimodal fusion models were trained in Phase 5C. Zero clinical-readiness or early-warning claims are made. All Phase 4A/4B/5B-01/5B-02 frozen benchmarks, `APSAA.zip`, `ScienceDB_19070.zip`, and `dataset_OSAS.pickle` remain unaltered.  
**Authoritative Manifests:** [`phase5c_audio_availability_and_sync.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_audio_availability_and_sync.json), [`phase5c_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_experiment_manifest.json), [`phase5c_sciencedb_exploratory.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_sciencedb_exploratory.json)

---

## 1. Phase 5C Criterion-by-Criterion Gate Assessment

| Criterion | Status | Quantitative Basis & Caveats |
|---|---|---|
| **1. Audio Availability & Synchronization Eligibility** | **PASS WITH EXCLUSION** | Audited `32/32` APSAA (`234.954 h`, `4 kHz`) & `50/50` ScienceDB (`146` WAVs, `8 kHz`, `0` extraction). Predeclared affine `WAV <-> Snore_EG` gate cleared `31/32` APSAA (`LOOCV RMSE <= 0.357 s`, `r_lag0 0.034 -> 0.445`) and excluded **`1/32`** (`ADV_APSAA_0019`, `r = 0.109`, `ALIGNMENT_UNCERTAIN`). ScienceDB stays `LABEL_INDEPENDENT_ONLY` (`48`) / `ALIGNMENT_UNCERTAIN` (`2`). |
| **2. Causal Preprocessing & `0.0 s` Lookahead Verification** | **PASS** | Bit-exact future-sample invariance (`t >= 60 s` adversarial noise causes zero change in features & `4 Hz` mel frames `<= 60 s`), affine edge invalidation, and `0` full-night normalization confirmed via automated unit tests. |
| **3. Feature & Signal-Quality Reproducibility** | **PASS** | Reproducible `61`-feature causal tabular (`30 s` & `10 s`) + `40`-band `4 Hz` mel pipeline (`40–1,900 Hz` Nyquist-safe); `mod_apnea_pow_30s` (`16.3%`) & `mod_ratio_apnea_breath` (`8.1%`) drive prediction rather than raw snore volume. |
| **4. Unimodal Acoustic Baselines (`Task A` & `Task B`)** | **PASS** | `Task A` Snore (`N=31`): `LogReg 1 Hz AUROC = 0.8359` (`10 s` bag `0.8832`). `Task B` OA/Hypopnea (`N=31`, `Central/Mixed` & `No Effort` masked `-1`): `CausalMelCNN 1 Hz AUROC = 0.8081`, **`AUPRC = 0.6033`**, `Brier = 0.1357`, **`EvF1@0.30 = 0.6200`**, `FA/hr = 13.531`; `CatBoost_30s` `AUROC = 0.8019`, `EvF1@0.30 = 0.6033`, `12.091 FA/hr`; `LogReg_30s` `7.261 FA/hr`. Verified strong in non-snoring breathing (`y_snore=0 AUROC = 0.8127, AUPRC = 0.6405`). |
| **5. Paired Patient-Clustered Comparison vs Frozen Physiology** | **PASS (SUBSTANTIAL COMPLEMENTARY EVIDENCE)** | On matched `N=31`: `CausalMelCNN` outperforms `FROZEN_P4B02` (`ZERO_SHOT`) by **`ΔAUPRC = +0.1137 (+0.0529 to +0.1681)`**, **`ΔBrier = -0.0167 (-0.0274 to -0.0056)`**, `+0.1628 EvF1@0.30` (`0.6200 vs 0.4572`), `+0.2694 EvF1@0.50` (`0.4842 vs 0.2148`), `-35.8% FA/hr` (`13.53 vs 21.09`), and wins in **`26/31`** patients (`EvF1@0.30`). Preserves significant `ΔAUPRC = +0.1158 (+0.0533 to +0.1696)` vs `P5B02_ADAPT_PLATT`. |
| **6. Complementarity Evidence for Fusion** | **PASS** | Rescues **`55.97%` (`2,297 / 4,104`)** of `P4B-02` `IoU>=0.30` misses (`40.33%` of `0%`-overlap misses), separates `P4B-02` TPs vs FPs at **`AUROC = 0.7520`** (`0.4848` vs `0.3007` mean score), with modest score correlation (`r = 0.4230`). |
| **7. Generalization & Cohort Limits Disclosed** | **PASS (CRITICAL CONSTRAINTS RECORDED)** | APSAA training is **within-cohort `4`-fold CV (`N = 31`)**, whereas `P4B-02` is out-of-domain zero-shot; APSAA close-mic SNR (`23.17 dB`) far exceeds `ScienceDB 19070` ambient recorder SNR (`5.44 dB`, `2.22 dB` `30 s` IQR vs `14.72 dB`), causing `APSAA -> ScienceDB` zero-shot `30 s` bag drop (`AUROC 0.8321 -> 0.6148`). |
| **8–10. Tests, Code/Security Reviews & Immutability** | **PASS** | Full pytest suite passed, independent code & security reviews passed, raw archives & frozen references checksum-verified untouched, zero auto-commits/remotes. |

---

## 2. Final Phase 5D Authorization Decision

**Decision:** **AUTHORIZED — PROCEED TO PHASE 5D MULTIMODAL FUSION (SCOPED TO VALIDATED `APSAA v2.0 N = 31` FIRST, WITH EXPLICIT DOMAIN-NORMALIZATION CONSTRAINTS)**

1. **Why Phase 5D Is Scientifically Justified:** Unimodal causal audio demonstrably bridges `P4B-02`'s exact failure modes established in Phase 5B-02: rescuing `56%` of `P4B-02` missed events, separating `P4B-02` true vs false alarms (`AUROC = 0.7520`), sharpening event localization (`EvF1@0.50` `0.2148 -> 0.4842`), and cutting `FA/hr` by `36%–65%` (`7.26–13.53` vs `21.09/hr`) with low error correlation (`r = 0.423–0.479`).
2. **Mandatory Guardrails Entering Phase 5D:**
   - **Never pool `APSAA` + `ScienceDB` audio blindly** and **never train `1 Hz` early fusion on `ScienceDB 19070`** (`0/50` verified sub-second alignment; `5.44 dB` room SNR compression).
   - **Within `APSAA` (`N = 31` aligned):** Evaluate causal late/intermediate fusion (`P4B-02` physiology + `Phase 5C` audio, strict `4`-fold patient-grouped CV with `TARGET_DOMAIN_ADAPTED` labeling, preserving `P4B-02` `ZERO_SHOT` and unimodal audio baselines as mandatory ablation baselines) to measure whether multimodal fusion breaks the `<= 5 FA/hr` clinical alarm barrier where physiology alone collapsed (`0.1203` sensitivity).
   - **Cross-cohort stress testing:** Address `16x–30x` modulation-scale shift before evaluating audio-physiological models on `ScienceDB 19070` (`N = 11` coarse anchored exploratory set).

---

## 3. Exact Recommended Next Research Milestone

**Phase 5D — Strictly Causal Audio + Physiological Multimodal Fusion & Alarm-Budget Evaluation on Validated `APSAA v2.0` (`N = 31`), Benchmarked Against Frozen `P4B-02` (`ZERO_SHOT`), `P5B02_ADAPT_PLATT`, and `P5C_Audio_CausalMelCNN` (`Unimodal Audio`).**
