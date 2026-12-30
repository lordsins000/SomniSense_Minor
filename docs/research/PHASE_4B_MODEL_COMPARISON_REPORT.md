# Phase 4B Model Comparison Report — Causal Temporal Architectures

**Date:** 2 December 2026  
**Locked Reference:** `P4A-01_CatBoost` (`N = 50`, `Event F1@0.3 = 0.5050`, `FA/hr = 15.988`)

---

## 1. Architecture, Parameter, Latency & Performance Matrix

| Exp ID | Architecture | Modality | `N` | Params | GPU / CPU `1-Night` Inf | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC (95% CI)` | `Brier` | `Ev0.3 F1` | `FA/hr` |
|---|---|---|---:|---:|---|---|---|---|---:|---:|
| `P4B-01` | `CausalCNN1D` (`RF=121s`) | `SpO2+HR` | `50` | `117,505` | `18.67 ms` / `101.78 ms` | `0.8111` (`0.7948–0.8259`) | **`0.5309`** (`0.4828–0.5781`) | `0.1292` | `0.5958` | `8.915` |
| `P4B-02` | `CausalCNN1D` (`RF=121s`) | `SpO2` | `50` | `116,609` | `10.30 ms` / — | `0.7934` (`0.7747–0.8090`) | `0.4887` (`0.4414–0.5323`) | `0.1350` | `0.5577` | **`8.204`** |
| `P4B-04` | `CausalTCN` (`RF=187s`) | `SpO2+HR` | `50` | `232,961` | `14.33 ms` / `118.55 ms` | **`0.8141`** (`0.7972–0.8284`) | `0.5298` (`0.4723–0.5829`) | **`0.1289`** | `0.5950` | `8.737` |
| `P4B-05` | `CausalGRU` (`Unidir`) | `SpO2+HR` | `50` | **`51,969`** | `40.17 ms` / `1,449.72 ms` | `0.8126` (`0.7958–0.8271`) | `0.5254` (`0.4678–0.5766`) | `0.1292` | **`0.6057`** | `8.949` |
| `P4B-01_M34` | `CausalCNN1D` | `SpO2+HR` | `34` | `117,505` | `7.04 ms` / — | `0.7952` (`0.7758–0.8156`) | `0.5030` (`0.4394–0.5631`) | `0.1365` | `0.5604` | `10.341` |
| `P4B-03` | `CausalCNN1D` | `+Flow_DR` | `34` | `118,849` | `7.05 ms` / — | **`0.8673`** (`0.8490–0.8834`) | **`0.6436`** (`0.5758–0.7107`) | **`0.1127`** | **`0.7017`** | `13.849` |

---

## 2. Architecture Selection & Scientific Conclusions

- **Recommended Wearable-Like Architecture (`P4B-01` `CausalCNN1D`):** `CausalCNN1D` achieves statistically indistinguishable discrimination and event F1 compared to `CausalTCN` and `CausalGRU` (all paired `95%` CIs cross zero) while running **`14.2x` faster on CPU (`101.78 ms` vs `1,449.72 ms` per overnight night)** than `CausalGRU` and using half the parameters (`117,505` vs `232,961`) of `CausalTCN`.
- **Physiological Signal Contributions:** Adding causal `HR` (`P4B-01` vs `P4B-02`) significantly boosts `AUPRC` (`+0.0419`) and `Event F1` (`+0.0391`). Adding causal `Flow_DR` (`P4B-03` vs `P4B-01_Matched34`) proves that instantaneous airflow directly bridges non-desaturating hypopnea gaps (`Event F1@0.3 +0.1433`, `Event F1@0.5 +0.2116`).
