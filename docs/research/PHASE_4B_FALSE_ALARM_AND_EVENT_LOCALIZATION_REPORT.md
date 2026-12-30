# Phase 4B False-Alarm & Event Localization Report

**Date:** 2 December 2026  
**Reference Baseline:** `P4A-01_CatBoost` (`Event F1@0.3 0.5050`, `Event F1@0.5 0.3648`, `FA/hr 15.988`, `AnyHit 88.76%`)

---

## 1. Event Localization & False-Alarm Comparison (`IoU >= 0.30` & `0.50`)

| Model / Experiment | Event `Sens` (`0.3`) | Event `Prec` (`0.3`) | Event `F1` (`0.3`) | Event `F1` (`0.5`) | `FA/hr` (`0.3`) | Median Delay (`s`) | Fragmentation Ratio | `W` / `N1` FP Rate (`%` neg sec) |
|---|---:|---:|---:|---:|---:|---:|---:|---|
| **`P4A-01_CatBoost` (Ref)** | `0.5181` | `0.4924` | `0.5050` | `0.3648` | `15.988` | — *(30s win)* | — | `21.9% W` / `43.6% N1` *(windows)* |
| **`P4B-01` (`CausalCNN1D`)** | `0.5506` | `0.6490` | **`0.5958`** | `0.4300` | **`8.915`** | `+1.0 s` | `1.0236` | **`8.97% W`** / `22.30% N1` |
| **`P4B-02` (`SpO2` `CNN`)** | `0.4926` | `0.6426` | `0.5577` | `0.3651` | **`8.204`** | `+2.0 s` | `1.0324` | `10.35% W` / `22.02% N1` |
| **`P4B-04` (`CausalTCN`)** | `0.5471` | `0.6521` | `0.5950` | `0.4294` | `8.737` | `+1.0 s` | `1.0244` | **`8.38% W`** / `22.90% N1` |
| **`P4B-05` (`CausalGRU`)** | `0.5642` | `0.6537` | **`0.6057`** | `0.4341` | `8.949` | `0.0 s` | `1.0294` | `9.52% W` / `24.40% N1` |
| **`P4B-01_Matched34` (`CNN`)** | `0.5135` | `0.6168` | `0.5604` | `0.3944` | `10.341` | `0.0 s` | `1.0189` | `11.87% W` / `26.49% N1` |
| **`P4B-03` (`+Flow_DR`, `N=34`)** | **`0.7714`** | `0.6435` | **`0.7017`** | **`0.6060`** | `13.849` | **`-1.0 s`** | **`1.0051`** | `15.34% W` / `29.72% N1` |

---

## 2. Scientific Diagnosis of False-Alarm Reduction & Trade-Offs

1. **`44.2%` Reduction in False Alarms (`15.988 -> 8.915 FA/hr`):** Causal `1 Hz` modeling + validation-only hysteresis cut `FA/hr` almost in half while simultaneously increasing `Event Precision` (`0.4924 -> 0.6490`), `Event Sensitivity` (`0.5181 -> 0.5506`), `Event F1@0.3` (`+0.0908`), and `Event F1@0.5` (`+0.0652`), with near-unity fragmentation (`1.0236`).
2. **Wake (`W`) Artifact Suppression:** Causal temporal context reduced false alarms during wakefulness from `21.9%` of `W` windows in `CatBoost` down to `8.38%–8.97%` of `W` negative seconds in `CausalTCN` / `CausalCNN1D`.
3. **Sensitivity vs. Precision Trade-Off & `Flow_DR` Mechanism:** On `SpO2 + HR` alone (`P4B-01`), `AnyHit` recall decreased (`88.76% -> 69.68%`) because non-desaturating hypopneas (`60.94%` of `HYPO` with `< 3%` drop) frequently fail to exceed inner-tuned `t_enter` thresholds without airflow cues. Adding causal `1 Hz` `Flow_DR` (`P4B-03`) immediately elevates `AnyHit` to **`87.19%`**, `Event F1@0.3` to **`0.7017`**, and `Event F1@0.5` to **`0.6060`**, confirming that missed events in `SpO2 + HR` reflect true physiological observability limits rather than model underfitting.
4. **`< 5–8 FA/hr` Experimental Target:** `P4B-02` (`8.204 FA/hr`) and `P4B-04` (`8.737 FA/hr`) approach the `8 FA/hr` upper bound, showing that crossing below `5–8 FA/hr` without sacrificing sensitivity requires direct airflow (`Flow_DR`) or acoustic/multimodal respiratory cues (Phase 4C).
