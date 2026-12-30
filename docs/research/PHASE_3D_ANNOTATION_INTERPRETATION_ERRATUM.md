# Phase 3D Annotation Interpretation Erratum — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Amends:** [`PHASE_3D_ANNOTATION_VALIDATION_REPORT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/datasets/PHASE_3D_ANNOTATION_VALIDATION_REPORT.md)  
**Preserved Numerical Findings (`N = 50`):** `13,455` events (`8,916` `HYPO`, `4,539` `OSA`, `0` `CSA`/`MSA`, `0` malformed), `32` sub-10s events (`0.24%`, min `0.9 s`), `3` overlapping event pairs, `88.54%` mean awake-interval vs `W`-stage agreement across `58,503` epochs, and `HYPO` (`n = 8,297` evaluable) median $\text{SpO}_2$ drop `2.0%` (`39.06% >= 3%`, `26.44% >= 4%`, `60.94% < 3%`) vs `OSA` (`n = 4,241` evaluable) median drop `6.0%`.

---

## Scientific Clarifications & Target-Handling Policies

1. **AASM Rule 1A Interpretation (`HYPO` Desaturation Distribution):**
   - **Clarification:** The observed finding that `60.94%` of evaluable `HYPO` events exhibit `< 3%` $\text{SpO}_2$ desaturation **supports, but does not independently prove**, AASM Rule 1A (airflow reduction + EEG arousal) scoring, because EEG arousal signals and nasal-pressure/thermistor scoring rules are not included in the released `ScienceDB 19070` CSVs.
2. **Awake-Interval vs. `W`-Stage Agreement (`88.54%`):**
   - **Clarification:** `88.54%` epoch-level agreement is the **measured** concordance across `1,278` `awake_intervals` and `58,503` `30 s` epochs. The previously proposed explanation (sub-30s micro-arousals or epoch-boundary straddling) is a plausible hypothesis, **not conclusively established** from the available 30 s stage labels alone.
3. **Explicit Target-Handling Policy for `32` Sub-10-Second Events:**
   - **Policy:** Flag all events with `event_duration < 10.0 s` (`is_sub_10s = True`). **Exclude** them from positive respiratory-event training targets and **mask** them out of negative/normal-breathing windows (`IGNORE` label) so they neither inflate false positives nor corrupt normal-breathing baselines.
4. **Explicit Event-Label Policy for `3` Overlapping Event Pairs:**
   - **Policy:** Retain both raw events in audit metadata (`overlapping_pair = True`); for single-label mutually exclusive window targets, assign priority `OSA > HYPO` on the overlapping span (or mask the `3` overlapping spans as `AMBIGUOUS` in strict event-boundary evaluation).
5. **No `CSA` / `MSA` Prediction Capability:**
   - **Policy:** Because `ScienceDB 19070 V5` contains `0` `CSA` and `0` `MSA` annotations (`8,916` `HYPO` + `4,539` `OSA` only), **no central (`CSA`) or mixed (`MSA`) sleep apnea prediction capability can be claimed** from models trained or evaluated on this cohort.
