# Phase 4A Validation & Statistical Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Validation Architecture:** [`physiological_baselines.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/physiological_baselines.py), [`metrics.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/evaluation/metrics.py)

---

## 1. Leakage Controls & Statistical Design

- **Zero Patient Leakage:** All `159,343` windows were partitioned by `patient_id` via `StratifiedGroupKFold(n_splits=5)` outer x `StratifiedGroupKFold(n_splits=4)` inner (`2`-fold inner threshold calibration for single-config EBM), enforced with runtime disjoint-group assertions.
- **Clustered Uncertainty Estimation:** Confidence intervals (`95% CI`) were computed via `1,000`-replicate **patient-clustered nonparametric bootstrap** (sampling `N = 50` [or `N = 34`] patients with replacement, rather than treating correlated windows as independent).

---

## 2. Patient-Level Metric Distributions (Inter-Subject Heterogeneity)

| Experiment | Model | Patient AUROC (`Median [IQR]`, `Min–Max`) | Patient AUPRC (`Median [IQR]`) | Patient F1@0.5 (`Median [IQR]`) |
|---|---|---|---|---|
| **P4A-01** (`SpO2+HR`, `N=50`) | `LogReg` | `0.7858 [0.7149–0.8537]` (`0.4705–0.9077`) | `0.6085 [0.4756–0.8301]` | `0.3841 [0.1196–0.6289]` |
| **P4A-01** (`SpO2+HR`, `N=50`) | `CatBoost` | **`0.8469 [0.7888–0.8780]`** (`0.5410–0.9428`) | **`0.7207 [0.5630–0.8648]`** | **`0.6571 [0.4896–0.7902]`** |
| **P4A-01** (`SpO2+HR`, `N=50`) | `EBM` | `0.8334 [0.7594–0.8776]` (`0.4644–0.9388`) | `0.6903 [0.5145–0.8631]` | `0.6229 [0.4488–0.7881]` |
| **P4A-02** (`SpO2`, `N=50`) | `CatBoost` | `0.8294 [0.7508–0.8730]` (`0.5702–0.9430`) | `0.7135 [0.5354–0.8624]` | `0.6554 [0.4128–0.7907]` |
| **P4A-03** (`HR`, `N=49*`) | `CatBoost` | `0.7147 [0.6407–0.7876]` (`0.2677–0.8660`) | `0.5132 [0.2950–0.6669]` | `0.3056 [0.1597–0.5082]` |
| **P4A-04** (`+Flow_DR`, `N=34`) | `CatBoost` | **`0.8538 [0.7830–0.8996]`** (`0.5118–0.9389`) | **`0.7487 [0.5491–0.8733]`** | **`0.6729 [0.4699–0.7909]`** |

*\*In `P4A-03` (`HR-only`), `ADV_SDB_0024` has only `37` usable `HR >= 70%` windows (`0` positive), so `n = 49` patients are evaluable for per-patient `AUROC`/`AUPRC`.*

---

## 3. Event-Level Localization & False-Alarm Characteristics

Reconstructing predicted events from positive `10 s` window cores (`core_stride_s = 10.0`, `min_pred_duration_s = 10.0 s`) across `13,261` covered valid events (`N = 50`, `442.9` PSG hours):
- **`P4A-01_CatBoost` (`inner-tuned`):** `13,953` predicted events; `IoU >= 0.30`: `TP = 6,871`, `FP = 7,082`, `FN = 6,390`, `Event Sens = 0.5181`, `Event Prec = 0.4924`, `Event F1 = 0.5050`, **`FA/hr = 15.988`** (`IoU >= 0.50`: `Event F1 = 0.3648`, `FA/hr = 20.293`).
- **`P4A-04_CatBoost` (`N = 34`, `9,505` covered events):** `IoU >= 0.30`: `Event Sens = 0.5236`, `Event Prec = 0.5149`, `Event F1 = 0.5192`, `FA/hr = 15.987`.
- **Window-to-Event Gap Diagnosis:** Despite `0.8665` window AUROC and `88.76%` any-overlap event recall, strict `IoU >= 0.30–0.50` boundary localization remains constrained by peripheral $\text{SpO}_2$ desaturation delay (`15–45 s` behind airflow onset) and `30 s / 10 s` tabular window granularity (`15–16 FA/hr`).

---

## 4. Statistical Limitations (`N = 50` Cohort)

1. Effective independent sample size is **`N = 50` patients** (`N = 34` for `Flow_DR`), yielding wide `95%` clustered bootstrap intervals on `AUPRC` (`~0.12–0.17` width).
2. Prior investigator exposure to `19070` physiological streams in SOMNISENSE Basic forbids treating these OOF numbers as an independent external test.
3. No `CSA`/`MSA` events exist in `ScienceDB 19070`, and no audio or multimodal fusion claims are made in Phase 4A.
