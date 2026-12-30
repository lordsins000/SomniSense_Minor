# Phase 4B Causal Sequence Preprocessing Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Cohort:** `ScienceDB_19070.zip` (`N = 50`; `N = 34` `Flow_DR` subset)  
**Contract:** [`PHASE_4B_TEMPORAL_TARGET_CONTRACT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/research/PHASE_4B_TEMPORAL_TARGET_CONTRACT.md)

---

## 1. Strict Causal `1 Hz` Signal Representation

- **Zero Future-Sample Interpolation:** Unlike Phase 4A (`strict_causal=False` with `<= 5 s` bounded internal interpolation), Phase 4B sets `strict_causal=True` with **zero interpolation across future samples** (`0.0 s` algorithmic lookahead). Raw missing tokens (`'-'`, `''`, `NaN`) and out-of-range artifacts (`SpO2 < 50` or `> 100%`; `HR < 25` or `> 220 bpm`) map directly to `NaN` with explicit binary availability channels (`spo2_valid_mask`, `hr_valid_mask`).
- **Train-Fold-Only Standardization:** For each outer/inner split, `mean` and `std` of each physiological channel are computed exclusively across valid (`mask == 1`) timesteps of training-fold patients. Held-out validation/test signals are transformed using frozen training statistics. Masked unavailable timesteps (`mask == 0`) are assigned `0.0` in standardized feature space (equivalent to the training mean) paired strictly with `valid_mask = 0.0` (never raw zero-filling).
- **Patient & Gap State Reset:** Sequences are never concatenated across patients. Within each recording, contiguous segments split at `SpO2` missing gaps `> 60 s` so convolutional/recurrent receptive fields do not bridge prolonged sensor dropouts.

---

## 2. `Flow_DR` (`2 Hz -> 1 Hz`) Causal Downsampling (`P4B-03`)

`Flow_DR` is natively sampled at `2 Hz` (`dt = 0.5 s`). Rather than dropping alternate samples (aliasing) or using non-causal bidirectional filters (`filtfilt`), Phase 4B constructs a **strictly causal `1 Hz` dual-channel representation** at every integer second `t`:
1. `flow_1hz_causal_mean(t) = 0.5 * (Flow_DR(t - 0.5) + Flow_DR(t))` (2-tap causal anti-aliased boxcar).
2. `flow_1hz_causal_rms(t) = sqrt(0.5 * (Flow_DR(t - 0.5)^2 + Flow_DR(t)^2))` (causal 1-second respiratory amplitude envelope).
3. `flow_1hz_valid_mask(t)` (`1.0` when both `<= t` taps are finite; `0.0` otherwise).

This preserves airflow-reduction dynamics at `1 Hz` with **`0.0 s` future sample dependency** across all `34` matched patients.
