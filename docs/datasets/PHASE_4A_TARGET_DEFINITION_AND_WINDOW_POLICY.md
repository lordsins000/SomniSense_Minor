# Phase 4A Target Definition & Window Policy — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Authoritative Annotation Policy:** [`PHASE_3D_ANNOTATION_INTERPRETATION_ERRATUM.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/research/PHASE_3D_ANNOTATION_INTERPRETATION_ERRATUM.md)

---

## 1. Experiment Formulation & Window Geometry

- **Formulation:** **Causal sliding-window binary classification** (`RESPIRATORY_EVENT` vs. `NON_EVENT`) with stride-level probability traces enabling event-level reconstruction and bipartite `IoU` evaluation.
- **Candidate Window Durations Evaluated:** `15 s` (high resolution, truncates median `~20 s` events), **`30 s` (Primary)**, `60 s` (blends adjacent sleep epochs and normal/apneic breathing).
- **Primary Window & Stride:**
  - **Target Window:** **`W = 30.0 s`** (`[t0, t0 + 30.0)`), aligned in duration with `30 s` PSG sleep-stage epochs.
  - **Stride / Overlap:** **`S = 10.0 s`** (`20.0 s` overlap, `66.7%`), matching the AASM `10.0 s` minimum respiratory event duration so any valid event spans `>= 1` full stride step and `>= 1` window with `>= 10 s` overlap.
- **Causal Feature Context Boundary:**
  - Primary baseline extracts **strictly causal features `<= t_end = t0 + 30.0 s`**:
    - Baseline lookback context: `[t0 - 60.0, t0)` (`60 s` pre-window reference for baseline $\text{SpO}_2$/HR estimation).
    - Target window context: `[t0, t0 + 30.0)` (`30 s` current interval).
    - Extended trailing causal window: `[t0 - 30.0, t0 + 30.0)` (`60 s` causal window capturing $\text{SpO}_2$ nadir/slopes inside `<= t_end`).
  - *(Explicit Offline Sensitivity Note: Because peripheral $\text{SpO}_2$ desaturation frequently lags airflow reduction by `15–45 s`, a separate explicitly labelled **non-causal retrospective** sensitivity check evaluates `[t0, t0 + 60.0)` lookahead without ever mixing it into the causal wearable contract.)*

---

## 2. Target Assignment, Sub-10s Masking & Overlap Policy

Let $\mathcal{E}_{\ge 10}$ be the union of merged intervals from valid respiratory events (`HYPO` and `OSA` with `duration >= 10.0 s`, `13,423` events total), and let $\mathcal{E}_{< 10}$ be the union of the `32` sub-10-second event intervals (`is_sub_10s = True`, spanning `17` patients).

For a candidate window $W_i = [t_0, t_0 + 30.0)$:
1. Let $d_{\ge 10} = |W_i \cap \mathcal{E}_{\ge 10}|$ (seconds overlapping valid respiratory events) and $d_{< 10} = |W_i \cap \mathcal{E}_{< 10}|$.
2. **Positive (`1`, `RESPIRATORY_EVENT`):** $d_{\ge 10} \ge 10.0\text{ s}$ (`>= 33.3%` of window; equals the AASM minimum event duration).
3. **Negative (`0`, `NON_EVENT`):** $d_{\ge 10} = 0.0\text{ s}$ **AND** $d_{< 10} = 0.0\text{ s}$ (strict clean normal-breathing baseline; zero overlap with any valid or sub-10s annotated event).
4. **Ignore / Masked (`-1`, `IGNORE`):**
   - Boundary sliver windows with $0.0 < d_{\ge 10} < 10.0\text{ s}$ (prevents event-edge contamination of `NON_EVENT` targets).
   - Any window overlapping a sub-10s event ($d_{< 10} > 0.0\text{ s}$) when $d_{\ge 10} < 10.0\text{ s}$ (prevents relabeling the `32` sub-10s events as normal breathing).
   - Any window failing minimum signal coverage for the active modality experiment.
5. **Overlapping Event Pairs (`3` pairs, all `HYPO`–`HYPO` in `ADV_SDB_0005`, `0008`, `0016`):**
   - Binary task (`RESPIRATORY_EVENT` vs. `NON_EVENT`): Interval union remains `POSITIVE` (`1`).
   - Mutually exclusive `OSA` vs. `HYPO` subtype sensitivity (if evaluated): Overlapping spans are masked `AMBIGUOUS`.
   - Zero `CSA` or `MSA` capability is claimed (`0` annotations in cohort).

---

## 3. Minimum Window Coverage & Threshold Sensitivity

- **Primary Signal Coverage Requirement:**
  - `P4A-01` (`SpO2 + HR`) and `P4A-02` (`SpO2`-only): `spo2_valid_frac >= 0.70` inside `[t0, t0 + 30.0)` (`>= 21/30` valid `1 Hz` samples after bounded `<= 5 s` interpolation). `HR` missingness is preserved via `hr_valid_frac` and `hr_available` indicators, with a separate sensitivity run requiring `hr_valid_frac >= 0.70`.
  - `P4A-03` (`HR`-only): `hr_valid_frac >= 0.70` inside `[t0, t0 + 30.0)`.
  - `P4A-04` (`SpO2 + HR + Flow_DR` on `n = 34` cohort): `spo2_valid_frac >= 0.70` and `flow_valid_frac >= 0.70`.
- **Target Sensitivity Policy:** Report window class counts and baseline sensitivity across alternative overlap thresholds ($d_{\ge 10} \ge 10.0\text{ s}$ vs. $\ge 15.0\text{ s}$ / `50%` majority overlap, and boundary-inclusive $d_{\ge 10} > 0$).
