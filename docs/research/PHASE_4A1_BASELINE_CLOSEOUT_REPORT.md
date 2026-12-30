# Phase 4A.1 Baseline Closeout Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Preserved Baseline Manifest:** [`phase4a_baseline_results.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4a_baseline_results.json)

---

## 1. Baseline Verification & Discrepancy Audit

Cross-checking all 7 Phase 4A reports against [`phase4a_baseline_results.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4a_baseline_results.json), [`phase4a_cohort_quality_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4a_cohort_quality_manifest.json), and `ScienceDB_19070.zip`:
1. **Metric Parity:** All reported pooled `AUROC`, `AUPRC`, `Brier`, `Tuned F1`, `95%` patient-clustered bootstrap CIs, `Event F1`, `FA/hr`, `P4A-05` sleep-stage metrics, and window counts (`159,343` raw; `140,522` `P4A-01/02`; `114,306` `P4A-03`; `92,224` `P4A-04`) match `phase4a_baseline_results.json` exactly.
2. **Resolved Event-Count Discrepancy:** [`PHASE_4A_DATA_QUALITY_AND_COHORT_REPORT.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/datasets/PHASE_4A_DATA_QUALITY_AND_COHORT_REPORT.md) previously left an unresolved `4,507+?` placeholder for valid `OSA` events. Direct streaming verification confirmed:
   - **Valid (`>= 10.0 s`, `13,423`):** `8,894` `HYPO` + `4,529` `OSA` (`0` `CSA`/`MSA`).
   - **Sub-10s (`< 10.0 s`, `32`):** `22` `HYPO` + `10` `OSA`.
   - **Covered by `SpO2` recording span (`13,261`):** `8,759` `HYPO` + `4,502` `OSA` (`162` trailing events [`135` `HYPO`, `27` `OSA`] occur after `SpO2` stops in `0007`, `0017`, `0018`).
3. **Saved OOF Prediction Gap:** `phase4a_baseline_results.json` persisted aggregate/summary metrics without per-window/per-patient `oof_prob` arrays (`Has per_patient: False`), precluding post-hoc paired bootstrap CIs without retraining (see [`PHASE_4A1_PAIRED_STATISTICAL_COMPARISON.md`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/research/PHASE_4A1_PAIRED_STATISTICAL_COMPARISON.md)).

---

## 2. False-Alarm & Event-Localization Analysis (`P4A-01_CatBoost`)

At the inner-CV tuned operating point (`mean_threshold = 0.340`), `P4A-01_CatBoost` (`N = 50`, `442.9` PSG hours) yields `13,953` predicted events, `88.76%` any-overlap recall, `Event F1 = 0.5050` (`IoU >= 0.30`), `0.3648` (`IoU >= 0.50`), and **`15.988 FA/hr`** (`7,082` unmatched `FP` events, `19,052` `FP` windows):
1. **`N1` + `W` Stage Dominance (`57.67%` of all FP windows):** `N1` contributes `6,240` FP windows (`32.75%`), `N2` `5,266` (`27.64%`), `W` `4,747` (`24.92%`, `AUPRC = 0.1675`), `REM` `2,408` (`12.64%`), `N3` `293` (`1.54%`), `UNKNOWN` `98` (`0.51%`).
2. **Oximetry Delay Boundary Shift:** Peripheral $\text{SpO}_2$ nadir lags event onset by `15–45 s`, shifting `10 s` predicted cores past GT event offset (`AnyHit = 88.76%` vs `IoU >= 0.30 = 51.81%` vs `IoU >= 0.50 = 37.43%`), converting ~`4,900` touched GT events into simultaneous unmatched `FP` + missed `FN` pairs.
3. **Single-Window Spike Fragmentation:** Unsmoothed `10 s` core runs emit isolated single-window triggers without hysteresis or gap-bridging.

**Validation-Only Post-Processing Policy for Phase 4B:** Tune operating threshold, hysteresis `(t_enter, t_exit)`, and minimum-duration/gap-merge rules **strictly inside inner CV folds** (never on outer held-out test patients); do not claim `FA/hr` reductions until measured in Phase 4B.
