# Phase 5B-02 Gate Decision — External Calibration, FA Trade-Offs & Remaining Cohorts

**Date:** 3 December 2026  
**Compliance Statement:** Zero clinical-readiness claims. Target-adapted results are strictly labeled `TARGET_DOMAIN_ADAPTED`, never `ZERO_SHOT`. Phase 4B OOF files, Phase 5B-01 frozen checkpoints, original APSAA predictions, and `APSAA.zip` / `dataset_OSAS.pickle` remain untouched.

---

## 1. Itemized Gate Decisions (A–H)

| Dimension | Decision | Verified Basis & Conditions |
|---|---|---|
| **A. Original zero-shot external validity (`P4B-02` on APSAA)** | **VALID RANKING REFERENCE / UNCALIBRATED OPERATING POINT** | `AUROC = 0.7835 (0.7509–0.8125)`, `AUPRC = 0.4853 (0.4220–0.5389)`, logistic slope `= 1.0624` (`ScienceDB 0.9582`). Ranking transfers faithfully, but `-2.18%` baseline `SpO2` shifts scores by `+6.78 pp` (`ECE = 0.06785`, `21.328 FA/hr`). |
| **B. APSAA calibration feasibility** | **FEASIBLE & STABLE (`PLATT` PREFERRED OVER `ISOTONIC`)** | `4`-fold grouped Platt scaling (`24` cal / `8` held-out) is stable (`slope 1.0358–1.1282`, `intercept -0.4164 to -0.3789`) and significantly improves `Brier` (`0.1525 -> 0.1479`, `Δ = -0.0048 [-0.0088, -0.0005]`) without degrading ranking. Isotonic adds tie loss (`ΔAUROC = -0.0015`, `ΔAUPRC = -0.0070`). |
| **C. Target-domain adaptation performance (`TARGET_DOMAIN_ADAPTED`)** | **IMPROVES CALIBRATION & `EvF1`, DOES NOT SOLVE `FA/hr` ALONE** | Held-out `ADAPTED_PLATT_FIXED_HYST045` improves `EvF1@0.30` (`0.4520 -> 0.4816`), `EvF1@0.50` (`0.2098 -> 0.2369`), and cuts `FA/hr` (`21.328 -> 18.352`); `ADAPTED_THRESH_ONLY_MAXF1` reaches `0.4841` at `20.352 FA/hr`. |
| **D. False-alarm operating-point readiness (`SpO2`-only)** | **NOT READY FOR LOW-FA CLINICAL DEPLOYMENT (`HOLD`)** | Tightening thresholds for `FA <= 10` (`8.062 FA/hr`) cuts `EvSens` to `0.2397` (`12.5%` patients `>= 0.40`); forcing `FA <= 5` (`4.306 FA/hr`) collapses `EvSens` to **`0.1203`** (`0 / 32` patients `>= 0.40`). Lowering FA requires respiratory airflow or acoustic cues. |
| **E. `PSG-IPA` annotation robustness readiness** | **PASS (QUANTIFIED INTER-SCORER REFERENCE)** | `125` files parsed (`330` manual pairs across `SN1`–`SN5`): human pairwise `F1@0.30 = 0.6587` (`|ΔOnset|` median `1.5 s`, `p90 5.5 s`), subtype match `81.81%`. Establishes realistic localization ceilings. |
| **F. `OSASUD` schema readiness** | **PASS FOR SAFE SCHEMA / STRESS-TEST ONLY (`DO NOT POOL`)** | Full-file static scan (`15` globals only, `0` code risks) -> isolated conversion to `osasud_1hz_tabular.npz` (`3.22 MB`, `allow_pickle=False`). `N = 30` stroke-unit cohort has elevated resting `SpO2` (`95.48%`), `13.8%` missingness, and `15.3%` central/mixed events. |
| **G. Phase 5C unimodal audio modelling readiness** | **PASS (READY AS NEXT MILESTONE)** | Physiological baselines & external limits are fully characterized across `19070` and `APSAA`; `APSAA` (`32/32`, `4 kHz`) + `ScienceDB 19070` (`Phase 3E` anchored subset) audio pipelines are verified. |
| **H. Multimodal fusion readiness** | **HOLD UNTIL PHASE 5C UNIMODAL AUDIO BASELINE COMPLETES** | Unimodal causal / coarse-horizon audio modeling (`>= 10–30 s` / MIL) must be benchmarked and isolated before combining audio + physiology to ensure measurable multimodal gain over `P4B-01`/`P4B-02`. |

---

## 2. Exact Next Recommended Research Milestone

**Phase 5C — Unimodal Causal / Coarse-Horizon (`>= 10–30 s`) Audio Feature Extraction & Acoustic Baseline Modeling** across `ScienceDB 19070` (`Phase 3E` anchored/coarse-eligible cohort) and `APSAA v2.0` (`N = 32`, `4,000 Hz` WAV, per-recording gain normalization, `0.0 s` future lookahead, strict local containment), measuring acoustic false-alarm suppression complementarity against `P4B-02`/`P4B-01` prior to authorizing Phase 5D multimodal fusion.
