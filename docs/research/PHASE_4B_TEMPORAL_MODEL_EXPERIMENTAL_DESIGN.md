# Phase 4B Temporal Model Experimental Design — Causal Physiological Sequences

**Date:** 2 December 2026  
**Locked Reference Baseline:** `P4A-01_CatBoost` (`AUROC 0.8665`, `AUPRC 0.7518`, `Event F1@0.3 0.5050`, `FA/hr 15.988`, `AnyHit 88.76%`)  
**Status:** **DESIGN SPECIFICATION ONLY (No Phase 4B training started)**

---

## 1. Causal Inference Contract

- **Strict Causal Preprocessing (`strict_causal=True`):** Zero dependency on samples `> t` (`0.0 s` lookahead). Missing sensor channels (`HR` missingness `2.15%–100%`) are passed as explicit binary availability masks (`m_t`) alongside standardized signals (standardized using **train-fold-only** statistics; missing values masked to `0` *after* standardization ONLY when paired with `m_t = 0` inside neural sequence layers, never raw-zero-filled).
- **No `Sleep_Stage` Input:** `Sleep_Stage` is excluded from all primary predictive inputs and retained strictly for post-hoc stratified diagnostics (`N1`/`W` false-alarm tracking).
- **Offline / Retrospective Ablation Separation:** Any bidirectional (`BiGRU` / non-causal `1D-CNN`) or `+30 s` delayed oximetry-nadir model must be explicitly tagged **`RETROSPECTIVE_OFFLINE`** and never mixed into causal wearable claims.

---

## 2. Candidate Architectures & Post-Processing

1. **Causal `1D-CNN` (Primary Lightweight Baseline):** Dilated causal `Conv1d` stack (`1 Hz` input, receptive field `90–120 s` strictly `<= t`, explicit missingness-mask channels, `< 200k` parameters).
2. **Causal `TCN` (Temporal Convolutional Network):** Residual dilated causal blocks (`d = 1, 2, 4, 8, 16`) with layer normalization and dropout (`<= 500k` parameters) to capture multi-minute desaturation-resaturation cycles.
3. **Optional Unidirectional Causal `GRU`:** 1–2 layer unidirectional `GRU` on `1 Hz` causal sequences for recurrent state comparison.
4. **Validation-Only Post-Processing (Addressing `15.988 FA/hr`):**
   - **Hysteresis Thresholding `(t_enter, t_exit)`** + **Minimum Event Duration (`>= 10.0 s`)** + **Short-Dip Gap Merging (`<= 5–10 s`)**.
   - All post-processing parameters are tuned **strictly inside inner CV folds** (maximizing inner OOF `Event F1@IoU>=0.30` subject to `FA/hr` budget) and evaluated untouched on outer test folds.

---

## 3. Experimental Matrix & Evaluation Protocol

- **Compatible Partitions:** Exact same `5`-fold outer x `4`-fold inner `StratifiedGroupKFold` patient partitions (`N = 50`; `N = 34` for `Flow_DR`) as Phase 4A.
- **Experiments:**
  - `P4B-01`: `SpO2 + HR` (`N = 50`, primary wearable-like).
  - `P4B-02`: `SpO2`-only (`N = 50`).
  - `P4B-03`: `SpO2 + HR + Flow_DR` (`N = 34` PSG-rich ablation, compared against matched `N = 34` `P4B-01`).
  - `P4B-04`: Explicitly labelled `RETROSPECTIVE_OFFLINE` bidirectional `TCN`/`BiGRU` reference.
- **Prioritized Metrics & Paired Inference:**
  - **Primary Event Metrics:** `Event F1` (`IoU >= 0.30` & `0.50`), `Event Precision`, `Event Sensitivity`, `FA/hr`, `Detection Delay` (predicted onset minus GT onset, seconds), and fragmentation ratio (`pred_events / matched_gt`).
  - **Window Metrics:** `AUROC`, `AUPRC`, `Brier`, `LogLoss`, plus `P4A-05`-style `W`/`N1` false-alarm breakdown.
  - **Mandatory OOF Persistence:** Save compressed `oof_predictions.npz` (`patient_id`, `t_abs_s`, `y_true`, `y_prob`) per model to compute exact **paired `1,000`-draw patient-clustered bootstrap `95%` CIs** against `P4A-01_CatBoost`.
