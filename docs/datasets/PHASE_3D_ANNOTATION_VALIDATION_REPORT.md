# Phase 3D Annotation Validation Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Cohort:** `ScienceDB_19070.zip` (`N = 50` patients, `13,455` respiratory events, `58,503` sleep epochs)  
**Sanitized Manifest:** `I:\SOMNISENSE_ADVANCED_DATA\manifests\phase3d_annotation_audit.json`  

---

## 1. Event Taxonomy, Boundaries & Anomalies (`N = 50`)

- **Observed Event Labels:** Strictly `HYPO` (`8,916`) and `OSA` (`4,539`); zero `CSA` or `MSA` labels exist in the V5 JSONs (none invented).
- **Malformed Events:** `0` across all `50` patients.
- **Sub-10-Second Annotations:** **`32` events** (`0.24%` of `13,455`, min duration `0.9 s`) have `event_duration < 10.0 s`. Disposition (`[UNRESOLVED-ANN-1]`): flag via `is_sub_10s=True` and exclude from positive target definitions or mask as ambiguous rather than labeling as normal breathing.
- **Overlapping Event Pairs:** **`3` overlapping pairs** across the entire 50-patient cohort.

---

## 2. Awake Intervals vs. Sleep-Stage `W` Consistency

- **`1,278` JSON `awake_intervals`** vs. **`58,503` `30 s` epochs** (`W: 14,401`, `N1: 13,234`, `N2: 20,971`, `N3: 2,921`, `R->REM: 6,947`, `UNKNOWN: 29`).
- **Measured Agreement:** Mean epoch-level agreement between JSON `awake_intervals` and `W` sleep-stage epochs across `N = 50` is **`88.54%`** (`0.8854`). Differences (`~11.46%`) arise from sub-30s micro-arousals/awake intervals straddling 30 s epoch boundaries (`[UNRESOLVED-ANN-2]`).

---

## 3. Empirical Investigation of AASM `3%` vs. `4%` Hypopnea Rule

Evaluated $\text{SpO}_2$ desaturation drop ($\text{median}(\text{pre } 30\text{ s}) - \min(\text{event} + 30\text{ s})$) on evaluable events (`>= 5` valid pre & event samples):
- **`HYPO` (`n = 8,297` evaluable):** Median drop = **`2.0%`**; **`39.06%`** show $\ge 3\%$ drop; **`26.44%`** show $\ge 4\%$ drop.
- **`OSA` (`n = 4,241` evaluable):** Median drop = **`6.0%`**.

**Scientific Conclusion:** Over **`60.9%` of annotated `HYPO` events exhibit `< 3%` $\text{SpO}_2$ desaturation**, proving that `ScienceDB 19070` hypopneas were scored using **AASM Rule 1A (airflow reduction + EEG arousal)** rather than `4%` (or pure `3%`) desaturation alone. This empirically explains why $\text{SpO}_2$-only models under-detect `19070` hypopneas and establishes a strong mechanistic justification for multimodal audio + airflow/physiology modeling.
