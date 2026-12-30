# Phase 4B Temporal Target Contract — Causal `1 Hz` Event Detection

**Date:** 2 December 2026  
**Cohort:** `ScienceDB 19070 V5` (`N = 50` patients; `N = 34` with `Flow_DR`)  
**Status:** **LOCKED CONTRACT PRIOR TO TRAINING**

---

## 1. Temporal Representation & Inference Contract

| Parameter | Locked Phase 4B Specification | Rationale |
|---|---|---|
| **Input Sampling Frequency** | **`1.0 Hz`** (`SpO2`, `HR`, missingness masks; causal `Flow_DR` in `P4B-03`) | Native rate of `SpO2` & `HR`; avoids upsampling artifacts. |
| **Sequence Receptive Field (`RF`)** | **`120 s`** (`[t - 119 s, t]`) for `P4B-01..03`; **`180 s`** for `P4B-04` TCN | Covers pre-event baseline (`~60 s`) + median respiratory cycle + oximetry response within `<= t`. |
| **Prediction Timestamp** | **`t`** (every `1.0 s` along each patient's unwrapped PSG clock) | Real-time-at-current-timestamp detection (**never** pre-onset early warning). |
| **Output Frequency** | **`1.0 Hz`** (`p_t in [0, 1]`) | Fine-grained `1 s` temporal resolution for hysteresis, fragmentation, and `IoU` evaluation. |
| **Causality Constraint** | **`strict_causal=True` (`0.0 s` future sample lookahead)** | Output at `t` depends strictly on inputs `<= t` (no future interpolation, no bidirectional layers). |
| **Sequence Boundary Handling** | Zero cross-patient concatenation; state resets at patient boundaries and `SpO2` gaps `> 60 s` | Eliminates cross-patient leakage and stale hidden-state carry-over across long dropouts. |

---

## 2. Per-Timestamp Target & Masking Rules (`1 Hz`, `[t, t + 1.0)`)

Let $\mathcal{E}_{\ge 10}$ be the merged interval union of valid (`duration >= 10.0 s`) `HYPO` (`8,894`) and `OSA` (`4,529`) events inside `SpO2` coverage (`13,261` covered events: `8,759` `HYPO`, `4,502` `OSA`), and $\mathcal{E}_{< 10}$ be the `32` sub-10s event intervals (`22` `HYPO`, `10` `OSA`).

For each `1 Hz` timestamp `t` within `[spo2_start, spo2_end)`:
1. **Valid Local Coverage Gate:** Causal trailing `30 s` `SpO2` valid fraction `spo2_causal_30s_valid_frac(t) >= 0.70` (using raw/causally-masked `SpO2` only, zero future interpolation).
   - Timestamps failing `spo2_causal_30s_valid_frac < 0.70` or outside `[spo2_start, spo2_end)` (including the `162` post-`SpO2` trailing events) are **masked (`IGNORE = -1`)** and never become negative examples.
2. **Positive Target (`y_t = 1`):** `t` falls inside $\mathcal{E}_{\ge 10}$ AND passes the valid local coverage gate.
3. **Sub-10s Masked Interval (`y_t = -1`, `IGNORE`):** `t` falls inside $\mathcal{E}_{< 10}$ and not inside $\mathcal{E}_{\ge 10}$ (excluded from both positives and negatives).
4. **Negative Target (`y_t = 0`):** `t` passes the valid local coverage gate and falls outside both $\mathcal{E}_{\ge 10}$ and $\mathcal{E}_{< 10}$.
5. **No `CSA`/`MSA` Claims:** Binary `RESPIRATORY_EVENT` (`1`) vs `NON_EVENT` (`0`) only (`0` `CSA`/`MSA` labels exist).

---

## 3. Mapping Between Phase 4A (`30 s / 10 s`) and Phase 4B (`1 Hz`)

- **Why not copy `30 s` window targets verbatim?** Phase 4A assigned `y = 1` to `[w_start, w_end)` whenever valid overlap `>= 10 s`, masking `0 < ov < 10 s` slivers. At `1 Hz`, `y_t` is exact per-second event occupancy, giving unambiguous onset/offset timestamps and direct hysteresis-based event reconstruction.
- **Matched Reporting:** Phase 4B reports (i) **primary `1 Hz` OOF & event-level metrics** (`IoU >= 0.30` & `0.50`, `FA/hr`, `Detection Delay`, `Fragmentation Ratio`) AND (ii) **exact Phase 4A-compatible `5`-fold patient partitions** so comparisons with `P4A-01_CatBoost` (`0.8665` AUROC, `0.7518` AUPRC, `0.5050` Event F1, `15.988 FA/hr`) share identical held-out patient folds.
- **Event Onset/Offset & Lag Interpretation:** Because peripheral $\text{SpO}_2$ desaturation lags respiratory airflow obstruction by `15–45 s`, causal `SpO2+HR` detection naturally exhibits a positive **detection delay** relative to PSG airflow onset; `P4B-03` (`+ Flow_DR`) explicitly isolates instantaneous airflow onset responsiveness on `N = 34`.
