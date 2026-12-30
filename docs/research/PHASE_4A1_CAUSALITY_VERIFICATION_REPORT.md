# Phase 4A.1 Strict Causality Verification Report

**Date:** 2 December 2026  
**Implementation:** [`physiological.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/physiological.py) (`strict_causal` parameter)  
**Verification Test:** `test_strict_causal_mode_blocks_5s_gap_lookahead_across_w_end` in [`test_phase4a_physiological_pipeline.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_phase4a_physiological_pipeline.py)

---

## 1. Investigation of `<= 5.0 s` Bounded-Interpolation Lookahead

In the Phase 4A reference pipeline (`strict_causal=False`), `preprocess_physiological_series` interpolates internal gaps `<= 5.0 s` across each patient's series before window slicing. When a `<= 5.0 s` gap straddles `w_end` (with right-hand valid sample at `t_right in [w_end, w_end + 5.0 s)`), interpolated samples inside `[w_end - 5.0 s, w_end)` depend on `t_right >= w_end`.

Across all `159,343` sliding windows in `ScienceDB 19070` (`N = 50`):
- **`SpO2` `<= 5 s` gap straddling `w_end`:** **`79` windows (`0.0496%`)**.
- **`HR` `<= 5 s` gap straddling `w_end`:** **`465` windows (`0.2918%`)**.

---

## 2. Comparison of Inference Policies

| Policy | Future Sample Dependency | Inference Latency | Empirical Scope / Behavior |
|---|---|---|---|
| **A. Existing Bounded Interpolation (`strict_causal=False`)** | Up to `<= 5.0 s` past `w_end` on straddling gaps | **`5.0 s`** effective causal delay (`w_end + 5.0 s`) | Affects `0.05%` (`SpO2`) and `0.29%` (`HR`) of `19070` windows; preserved for Phase 4A baseline reproducibility. |
| **B. Strictly Causal Mode (`strict_causal=True`)** | **Zero** (`0.0 s` past `w_end`) | **`0.0 s`** at `w_end` | Reverts any interpolated sample whose right bracket `>= i1` (`w_end`) to `NaN` for that window; verified bit-for-bit invariant to future perturbations. |
| **C. Explicitly Delayed Retrospective Policy** | Uses `> w_end` (e.g., `+30 s` oximetry nadir window) | **`+30.0 s`** (offline/delayed) | Must **never** be labeled instantaneous or strictly causal; reserved for explicitly marked offline ablations only. |

---

## 3. Detection Timing Terminology Contract

- **Real-time-at-window-end detection:** Evaluating `[t0, t0 + 30 s)` at `t_end = t0 + 30 s` using only `<= t_end` (`strict_causal=True`, `0.0 s` latency; or `strict_causal=False` with documented `5.0 s` bounded-interpolation latency).
- **Retrospective event detection:** Evaluating with lookahead beyond `w_end` (e.g. post-event $\text{SpO}_2$ nadir).
- **Prediction before event onset (early warning):** Forecasting an event *before* `onset_abs_seconds` — **NOT** claimed by Phase 4A or Phase 4B detection models.
