# Phase 3A Experimental Design — SOMNISENSE ADVANCED

**Date:** 1 December 2026  
**Primary Cohort:** ScienceDB `10.57760/sciencedb.19070` (`N=50` patients)  
**Secondary / Robustness Cohorts:** `APSAA v2.0` (`N=32`), `OSASUD` (`N=30`), `PSG-IPA` (`N=20`), `UCDDB` (`N=25` pilot)  
**Status:** **PREPARATION SPECIFICATION ONLY** (Zero model training, zero package installation, zero cache creation)  

---

## 1. Scientific Independence & Exposure Disclosure

- **Complete Model Independence:** Zero SOMNISENSE Basic models, weights, checkpoints, fitted scalers/imputers, feature caches, predictions, or thresholds may be reused. All Phase 4+ pipelines start from raw source data and independently implemented code.
- **Mandatory Prior-Exposure Disclosure:** SOMNISENSE Basic previously trained `Model C v1.0.0` on the `1 Hz` $\text{SpO}_2$/HR physiological streams of `ScienceDB 19070` (while leaving its consumer audio recordings unused). All publications/reports must disclose this prior investigator exposure and **must not** present `19070` physiological results as an unexposed external validation.

---

## 2. Proposed Fresh Experiments

### 2.1 Physiological Machine Learning (Tabular & Temporal Baselines)
- **Input Modalities:** Freshly extracted causal `1 Hz` $\text{SpO}_2$ + `HR` features (plus `Flow DR` ablation on the `36/50` airflow-available subset); continuous SQI v2 features (fixing Basic's `AUD-001` resaturation collision & `AUD-006` partial-window scaling).
- **Models:**
  1. **L2 Logistic Regression** (freshly implemented linear reference; zero Basic weights/schema reuse).
  2. **CatBoost** (native `NaN`/missingness handling, non-linear interactions, TreeSHAP explainability).
  3. **Explainable Boosting Machine (EBM)** (glass-box additive + pairwise interaction baseline).
  4. **TabPFN (Feasibility-Gated):** Evaluated strictly inside inner folds via patient-stratified training-row subsampling / prototype distillation if full sliding-window counts exceed TabPFN's row/memory ceiling; aborted if incompatible or non-competitive.
- **Targets:** Window-level binary respiratory event (`>= 10 s` overlap/presence) + frame/stride probabilities for event localization; subtype (`OSA` vs. `CSA/MSA` vs. `Hypopnea`) where supported.
- **Leakage Risks & Controls:** Feature selection, imputation, scaling, and hyperparameter tuning strictly inside inner CV folds.
- **Resources:** CPU-friendly (`16 GB RAM`); chunked feature extraction to `I:\SOMNISENSE_ADVANCED_DATA\feature_cache\`.

### 2.2 Audio Deep Learning (Device-Aware Acoustic Models)
- **Input Modalities:** Chunked mono Log-Mel spectrograms (canonical `16 kHz` resampling for cross-device parity, plus `48 kHz` ablation on smartphone audio) cached as `float16`/`float32` on `I:\...\spectrogram_cache\`.
- **Models:**
  1. **2D Spectrogram CNN** (lightweight conv baseline).
  2. **CRNN** (2D CNN + BiGRU/TCN temporal sequence head for event onset/offset localization).
  3. **Resource-Efficient Audio Architecture** (depthwise-separable / MobileNet- or TinyResNet-style compact backbone $\le 5\text{M}$–$10\text{M}$ parameters).
  4. **Device-Aware Experiments:** Compare (a) Smartphone-only, (b) Digital-recorder-only, (c) Mixed-device training with per-recording robust gain normalization, and (d) Cross-device transfer (train on smartphone $\rightarrow$ test on digital recorder, and vice versa; plus `19070` $\leftrightarrow$ `APSAA v2.0`).
- **Resources:** RTX 5050 (`8,151 MiB` VRAM), PyTorch AMP (`bf16`/`fp16`), bounded `30–60 s` chunks, batch sizes tuned to stay `< 6 GB` VRAM.

### 2.3 Multimodal Fusion (Audio + Physiology)
- **Input Modalities:** Synchronized acoustic embeddings/logits + physiological features/logits + continuous SQI v2 reliability vectors $\mathbf{q}_t$.
- **Fusion Strategies:**
  1. **Early Fusion:** Concatenated acoustic + physiological feature/embedding vectors.
  2. **Intermediate Fusion:** Cross-modal projection / attention fusion at latent representation level.
  3. **Late Fusion:** Weighted/meta-learned combination of fold-calibrated unimodal logits.
  4. **Quality-Aware Fusion:** SQI-conditioned gating network modulating modality weights by $\mathbf{q}_t$ and availability mask $\mathbf{m}_t$, trained with **structured modality dropout** and synthetic noise/dropout stress perturbations.

---

## 3. Statistical Validation Protocol

- **Strict Patient-Grouped Partitioning:** Split strictly by `patient_id` **before** windowing/spectrogram tiling. All recordings and devices (`smartphone`, `recorder`, `SpO2`, `HR`, `Flow`) of a patient remain in the same partition. Never split overlapping windows across train/test.
- **Nested Patient-Disjoint CV:** `5-fold` outer `StratifiedGroupKFold` (`10` held-out test patients/fold across `N=50`) + `4-fold` inner loop for feature selection, preprocessing, hyperparameter tuning, and post-hoc calibration (Platt/temperature scaling).
- **Sample-Size & Clustering Awareness:** `N=50` is small at the independent-patient level; windows are never treated as independent samples. All CIs use **patient-clustered nonparametric bootstrap** ($B \ge 1,000$ patient draws) alongside **patient-macro** distributions.
- **Evaluation Metrics:**
  - *Discrimination:* `AUROC`, `AUPRC`, `Sensitivity`, `Specificity`, `Balanced Accuracy`.
  - *Event-Level Localization:* `>= 10 s` duration filter, 1-to-1 bipartite IoU matching (`IoU >= 0.50` primary + `{0.1, 0.3, 0.5}` sweep), `Event F1`, `False alarms/hour`, onset/offset errors.
  - *Calibration:* `Brier score`, `Log Loss`, calibration intercept/slope, reliability diagrams, `ECE` (with binning caveats).
  - *Robustness:* Device-specific metrics (`smartphone` vs. `recorder`), SQI strata, missing-modality dropout curves (`Audio+Phys`, `Phys-Only`, `Audio-Only`), and external cohort checks (`APSAA v2.0`, `OSASUD`, `PSG-IPA` inter-scorer agreement, `UCDDB`).
- **Inference Causality Boundary:** Keep offline retrospective lag ablations strictly separated from the causal (`<= t` only) online/wearable contract.

---

## 4. Data Governance, Storage & Hardware Plan

- **Licence & Privacy:** Enforce conservative `CC BY-NC-ND 4.0` non-commercial/no-redistribution terms on `ScienceDB 19070` (no redistribution of derived caches/weights); zero raw clinical uploads to external AI; all raw data outside Git.
- **Compute & Storage (`i7-14650HX`, `RTX 5050 8 GB`, `16 GB RAM`, `I:\` `245.12 GiB` free):** Process one patient recording at a time into `I:\SOMNISENSE_ADVANCED_DATA\`, maintain `>= 220 GiB` free on `I:` during staged extraction, and defer all extraction/caching until Phase 3B authorization.
