# Phase 5C-D Task B — APSAA Unimodal Obstructive Respiratory-Event Audio Baseline Report

**Date:** 3 December 2026  
**Eligible Cohort:** `N = 31` `SUPERVISED_RESPIRATORY_ELIGIBLE` APSAA subjects (`802,150` valid `1 Hz` seconds, `187,606` positive = `23.39%`, `7,812` evaluable obstructive events; `ADV_APSAA_0019` excluded per alignment gate).  
**Target Hygiene:** Positive `= 1` (`Obstructive Apnea + Hypopnea >= 10 s`); `Central Apnea`, `Mixed Apnea`, `< 10 s` intervals, `< 0.70` coverage boundaries, and isolated `No Effort` spans strictly masked `IGNORE = -1`.  
**Protocol:** Strict `4`-fold patient-grouped CV (`23–24` train -> `~18` inner-fit + `~5` inner-val, `7–8` held-out test per fold); `0.0 s` future lookahead; OOF predictions saved on `I:` (`allow_pickle=False`).  
**Manifest:** [`phase5c_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_experiment_manifest.json)

---

## 1. Held-Out Unimodal Acoustic Performance Summary (`N = 31` Eligible)

| Model | Features / Horizon | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC (95% CI)` | `Brier` / `LogLoss` / `ECE` | `Coarse Bag AUROC` / `AUPRC` | `EvF1@0.30` (`Sens` / `Prec`) | `EvF1@0.50` | `FA/hr@0.3` | Delay (`Med s`) | Frag |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| **`P5C_Audio_LogReg_30s`** | `61` tabular (`30 s`) | `0.7739` (`0.7369–0.8050`) | `0.5369` (`0.4301–0.6271`) | `0.1451` / `0.4556` / `0.0205` | `0.7962` / `0.6870` | `0.5268` (`0.4316 / 0.6758`) | `0.4113` | **`7.261`** | `+2.0` | `1.034` |
| **`P5C_Audio_EBM_30s`** | `61` tabular (`30 s`) | `0.7963` (`0.7636–0.8225`) | `0.5622` (`0.4709–0.6393`) | `0.1407` / `0.4393` / `0.0311` | `0.8207` / `0.7020` | `0.5965` (`0.6350 / 0.5623`) | `0.4668` | `17.332` | `+1.0` | `1.048` |
| **`P5C_Audio_CatBoost_30s`** | `61` tabular (`30 s`) | **`0.8019`** (`0.7669–0.8301`) | **`0.5770`** (`0.4773–0.6574`) | **`0.1385`** / **`0.4322`** / **`0.0194`** | **`0.8321`** / **`0.7278`** | **`0.6033`** (`0.5809 / 0.6275`) | `0.4806` | `12.091` | `+2.0` | `1.036` |
| **`P5C_Audio_CatBoost_10s`** | `61` tabular (`10 s` sens.) | `0.7245` (`0.6838–0.7612`) | `0.4812` (`0.3853–0.5699`) | `0.1566` / `0.4844` / `0.0317` | `0.7621` / `0.4755` (`10 s` bags) | `0.4967` (`0.5069 / 0.4868`) | `0.3483` | `18.733` | `+3.0` | `1.050` |
| **`P5C_Audio_CausalMelCNN`** | `40`-mel `4 Hz` (`53.6k` p.) | **`0.8081`** (`0.7759–0.8380`) | **`0.6033`** (`0.5146–0.6787`) | **`0.1357`** / **`0.4291`** / `0.0383` | `0.8242` / `0.7262` (`30 s` bags) | **`0.6200`** (`0.6226 / 0.6173`) | **`0.4842`** | `13.531` | `+3.0` | **`1.033`** |

*Coarse bags: `30 s` non-overlapping (`24,940` bags, `36.46%` positive); `10 s` sensitivity bags (`66,491` bags, `17.70%` positive).*

---

## 2. Key Architectural, Horizon & Patient-Level Findings

1. **`30 s` Causal Horizon Is Strictly Superior to `10 s`:** Shrinking history from `30 s` (`CatBoost_30s`) to `10 s` (`CatBoost_10s`) loses **`-0.0774` `1 Hz AUROC`** (`0.8019 -> 0.7245`), `-0.0958` `AUPRC`, and `-0.1066` `EvF1@0.30` while raising FA (`12.091 -> 18.733/hr`). A `10 s` window cannot observe full apnea-silence -> arousal-recovery cycles.
2. **Compact `CausalAudioMelCNN` Matches/Leads Across Sequence & Calibration:** Learning temporal filters directly from `4 Hz` causal mel spectrograms reaches `AUROC = 0.8081`, **`AUPRC = 0.6033`**, `Brier = 0.1357`, `EvF1@0.30 = 0.6200` (`AnyHit = 73.55%`, minimal fragmentation `1.0325`, patient median `EvF1@0.30 = 0.5421 [0.4780–0.6995]`, patient median `FA/hr = 12.84 [7.36–19.02]`).
3. **Strong Linear Calibration Baseline:** `P5C_Audio_LogReg_30s` demonstrates conservative precision (`EvPrec = 0.6758`) and the cohort's lowest `FA/hr` (`7.261/hr`, patient median `5.75/hr`) at lower sensitivity (`0.4316`).
4. **Independence from Raw Snore Labels (`Non-Snore` Audit):** Stratified strictly on `y_snore == 0` (`619,710 s`, prevalence `27.15%`), `CausalMelCNN` achieves **`AUROC = 0.8127` / `AUPRC = 0.6405`** (versus `AUROC = 0.7182` inside `y_snore == 1` with `10.59%` prevalence), proving Task B responds to apnea/hypopnea breathing dynamics rather than snoring alone.
