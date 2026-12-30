# Phase 4B-01 Causal 1D-CNN Experiment Report (`SpO2 + HR`, `N = 50`)

**Date:** 2 December 2026  
**Architecture:** `CausalCNN1D` (`117,505` trainable parameters, receptive field `121 s`, strict causal `0.0 s` lookahead)  
**OOF Artifact:** `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\phase4b\P4B-01\oof_predictions.npz` (`7,578,581` B, `1,559,348` valid `1 Hz` seconds)  
**Manifest:** [`phase4b_temporal_results.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4b_temporal_results.json)

---

## 1. Training Configuration & Compute Performance

- **Partitions:** Exact Phase 4A `5`-fold outer patient-disjoint `StratifiedGroupKFold` splits (`[11, 10, 9, 9, 11]` test patients; `4`-fold inner `StratifiedGroupKFold` for checkpoint epoch selection `max 12` epochs and inner-validation hysteresis tuning).
- **Inputs:** `4` causal `1 Hz` channels (`spo2_std`, `spo2_mask`, `hr_std`, `hr_mask`), standardized strictly per training fold, reset at patient boundaries and `SpO2` gaps `> 60 s`.
- **Training Setup:** `AdamW(lr=1e-3, weight_decay=1e-4)`, batch size `64`, `360 s` segments (`120 s` causal warm-up + `240 s` supervised horizon), unweighted BCE-with-logits preserving calibrated probabilities.
- **Hardware & Runtime:** `NVIDIA GeForce RTX 5050 Laptop GPU` (`8,151 MiB` VRAM); total 5-fold CV runtime **`504.40 s`** (including `1,000`-draw bootstrap); **single-night inference latency (`~10 h`): `18.67 ms` (GPU) / `101.78 ms` (CPU)**.

---

## 2. Primary Results (`N = 50` Outer OOF)

- **`1 Hz` Per-Second Metrics (`p >= 0.50`, `21.19%` positive prevalence):**
  - `AUROC`: **`0.8111`** (`95% Clustered CI: 0.7948–0.8259`)
  - `AUPRC`: **`0.5309`** (`95% Clustered CI: 0.4828–0.5781`)
  - `Brier Score`: **`0.1292`** (`0.1157–0.1415`), `Log Loss`: **`0.4077`**
  - `Sensitivity / Specificity`: `0.4153 / 0.9246` (`Precision: 0.5970`, `F1: 0.4899`)
- **Event-Level Localization (Inner-CV Tuned Hysteresis across `13,261` covered events, `442.961` PSG hours):**
  - **`IoU >= 0.30`:** **`Event F1 = 0.5958`**, `Event Sensitivity = 0.5506` (`7,302 / 13,261`), `Event Precision = 0.6490` (`7,302 / 11,251`), **`FA/hr = 8.915`**, **`Median Detection Delay = +1.0 s`**, **`Fragmentation Ratio = 1.0236`**.
  - **`IoU >= 0.50`:** **`Event F1 = 0.4300`**, `Sensitivity = 0.3974`, `Precision = 0.4684`, `FA/hr = 13.502`.
  - **`IoU >= 0.10`:** **`Event F1 = 0.6735`**, `Sensitivity = 0.6225`, `Precision = 0.7337`, `FA/hr = 6.764`.
  - **`Any-Overlap Recall`:** `69.68%`.
- **Fold-Selected Hysteresis:** Smooth `1 s` across all `5` folds; `(t_enter, t_exit, merge_gap_s)` = `(0.50, 0.35, 5)` in Fold 0, `(0.45, 0.30, 0)` in Fold 1, `(0.40, 0.25, 0)` in Folds 2–4.
