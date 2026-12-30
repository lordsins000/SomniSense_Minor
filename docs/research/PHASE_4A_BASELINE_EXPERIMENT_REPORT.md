# Phase 4A Baseline Experiment Report — Physiological-Only Modeling (`P4A-01`..`P4A-05`)

**Date:** 2 December 2026  
**Cohort & Prior Exposure Disclosure:** `ScienceDB 19070 V5` (`N = 50`); SOMNISENSE Basic previously trained `Model C v1.0.0` on `19070` physiological streams, so these results represent a fresh, uncontaminated re-implementation rather than an unexposed external cohort.  
**Results Manifest:** [`phase4a_baseline_results.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4a_baseline_results.json)

---

## 1. Model & Dependency Progression

Following the controlled progression (`LogisticRegression` -> `CatBoost` -> `EBM` -> `TabPFN` feasibility):
1. **L2 Logistic Regression (`scikit-learn 1.9.1`):** Linear reference with strictly train-fold-fitted `SimpleImputer(strategy="median", keep_empty_features=True)` + `StandardScaler()`, inner-CV tuned `C in {0.01, 0.1, 1.0, 10.0}`, and inner-CV operating-threshold selection.
2. **CatBoost (`catboost 1.2.10`):** Non-linear gradient-boosted trees with native `NaN` handling (`depth in {4, 6}`, `iterations=300`).
3. **Explainable Boosting Machine (`interpret-core 0.7.8`):** Glass-box additive model (`interactions=0`, `max_bins=128`, `outer_bags=2`, `max_rounds=250`).
4. **TabPFN Feasibility Assessment (Deferred):** Dry-run resolution showed `tabpfn==10.3.0` requires `43` additional packages (`torch==2.15.0`, `huggingface-hub`, external foundation weights) and `<= 10,000`-row context limits, whereas outer training folds here contain `~112,000` windows (`~40` patients). Deferred unless fold-internal prototype subsampling is explored in Phase 4B.

---

## 2. Pooled Out-of-Fold Results (`5`-Fold Outer x `4`-Fold Inner Nested Patient-Grouped CV)

| Experiment | Model | Cohort / Windows | AUROC (`95% CI`) | AUPRC (`95% CI`) | Brier | Tuned F1 (`Sens / Spec`) | Event F1 (`IoU>=0.3`) / `FA/hr` |
|---|---|---:|---|---|---|---|---|
| **P4A-01** (`SpO2+HR`) | `LogReg` | `N=50` / `140,522` | `0.8151` (`0.7909–0.8390`) | `0.6555` (`0.5930–0.7313`) | `0.1722` | `0.6865` (`0.7460 / 0.7774`) | `0.4888` / `15.866` |
| **P4A-01** (`SpO2+HR`) | `CatBoost` | `N=50` / `140,522` | **`0.8665`** (`0.8391–0.8889`) | **`0.7518`** (`0.6860–0.8077`) | **`0.1380`** | **`0.7316`** (`0.8051 / 0.7938`) | **`0.5050`** / `15.988` |
| **P4A-01** (`SpO2+HR`) | `EBM` | `N=50` / `140,522` | `0.8584` (`0.8286–0.8832`) | `0.7339` (`0.6567–0.7988`) | `0.1411` | `0.7257` (`0.7983 / 0.7907`) | `0.4895` / `15.920` |
| **P4A-02** (`SpO2-only`) | `LogReg` | `N=50` / `140,522` | `0.8299` (`0.7985–0.8576`) | `0.6626` (`0.5981–0.7420`) | `0.1767` | `0.7124` (`0.7733 / 0.7928`) | `0.4899` / `15.478` |
| **P4A-02** (`SpO2-only`) | `CatBoost` | `N=50` / `140,522` | `0.8598` (`0.8315–0.8827`) | `0.7399` (`0.6647–0.8006`) | `0.1405` | `0.7272` (`0.8046 / 0.7874`) | `0.4971` / `15.195` |
| **P4A-03** (`HR-only`) | `LogReg` | `N=50` / `114,306` | `0.6975` (`0.6559–0.7394`) | `0.5003` (`0.4131–0.5872`) | `0.2046` | `0.5640` (`0.7662 / 0.5145`) | `0.4304` / `17.880` |
| **P4A-03** (`HR-only`) | `CatBoost` | `N=50` / `114,306` | `0.6876` (`0.6379–0.7383`) | `0.5159` (`0.4177–0.6180`) | `0.2055` | `0.5571` (`0.8044 / 0.4469`) | `0.4350` / `18.611` |
| **P4A-01 Matched34** | `CatBoost` | `N=34` / `92,228` | `0.8605` (`0.8284–0.8884`) | `0.7413` (`0.6633–0.8147`) | `0.1439` | `0.7300` (`0.8101 / 0.7711`) | `0.4976` / `16.631` |
| **P4A-04** (`+Flow_DR`) | `CatBoost` | `N=34` / `92,224` | **`0.8690`** (`0.8314–0.8992`) | **`0.7480`** (`0.6600–0.8278`) | **`0.1390`** | **`0.7453`** (`0.8330 / 0.7749`) | **`0.5192`** / `15.987` |
| **P4A-04** (`+Flow_DR`) | `EBM` | `N=34` / `92,224` | `0.8630` (`0.8254–0.8928`) | `0.7480` (`0.6551–0.8277`) | `0.1418` | `0.7374` (`0.8212 / 0.7728`) | `0.5087` / `15.502` |
| **P4A-01 CompleteHR70** | `LogReg` | `N=50` / `113,633` | `0.8129` (`0.7832–0.8418`) | `0.6440` (`0.5792–0.7449`) | `0.1714` | `0.6752` (`0.7606 / 0.7465`) | `0.4394` / `13.010` |

---

## 3. Key Scientific Takeaways

1. **Linear vs. Non-Linear Missingness Interaction:** Adding median-imputed `HR` to `LogReg` slightly reduced `AUROC` (`0.8299 -> 0.8151`) because `17` patients have `< 80%` valid `HR`; conversely, `CatBoost` handled missing `HR` natively and improved over `SpO2-only` (`AUROC 0.8598 -> 0.8665`, `AUPRC 0.7399 -> 0.7518`, `AnyHit 86.98% -> 88.76%`).
2. **Event Subtype Detection Gap (`OSA` vs. `HYPO`):** On `P4A-01_CatBoost`, `98.80%` of `OSA` events had at least one overlapping predicted window (`60.04%` at `IoU >= 0.3`), versus `83.59%` (`48.05%` at `IoU >= 0.3`) for `HYPO`. Adding `Flow_DR` (`P4A-04_CatBoost`) improved matched-cohort `HYPO` any-hit recall (`84.23% -> 85.96%`) and event `F1` (`0.4976 -> 0.5192`).
3. **`P4A-05` Sleep-Stage Stratification (`P4A-01_CatBoost`):** Performance is highest in `N2` (`AUROC 0.8969`, `AUPRC 0.8019`), `N3` (`AUROC 0.9278`, `AUPRC 0.7142`), and `REM` (`AUROC 0.8702`, `AUPRC 0.8221`), moderate in `N1` (`AUROC 0.7441`, `AUPRC 0.7650`, `Spec 0.5644`), and weakest in `W` (`AUROC 0.7677`, `AUPRC 0.1675`, high false-alarm risk from wake artifacts).
