# Phase 4A Phase Gate Decision — Physiological-Only Preprocessing & Baselines

**Date:** 2 December 2026  
**Scope:** Physiological-only pipeline (`SpO2`, `HR`, optional `Flow_DR`) on `ScienceDB 19070 V5` (`N = 50`)  
**Phase 4A Verdict:** **`PHASE 4A — PASS`**

---

## 1. Acceptance Verification Checklist

| Requirement | Status | Evidence |
|---|---|---|
| Verified PSG reference clock & midnight rollover fix | **PASS** | `0 / 50` monotonic errors; `4` midnight-rollover nights (`0007`, `0015`, `0041`, `0047`) reconciled via per-signal `unwrap_psg_minus_record_start`. |
| Zero-filling prohibition & `NaN` missingness preservation | **PASS** | `'-'` -> `np.nan`; `2,436` `HR > 220 bpm` artifacts masked; `<= 5.0 s` bounded internal-gap interpolation only (caveat explicitly documented). |
| Annotation erratum target policies enforced | **PASS** | `32` `< 10 s` events excluded from positives & masked (`-1`) from negatives; `3` overlapping pairs merged as binary union; `0` `CSA`/`MSA` claims. |
| Patient-grouped nested CV & train-only imputation | **PASS** | `5x4` nested `StratifiedGroupKFold` (`1,000`-draw patient-clustered bootstrap); `SimpleImputer(keep_empty_features=True)` + `StandardScaler` fold-isolated. |
| Required experiments `P4A-01`..`P4A-05` complete | **PASS** | `LogReg`, `CatBoost`, and `EBM` evaluated; `TabPFN` feasibility documented & deferred cleanly. |
| Unit/integration tests & independent/security reviews | **PASS** | `18/18` pytest tests pass (`3.06 s`); `independent-code-reviewer` blocker/warnings fixed & verified; `security-auditor` returned **PASS**. |
| Raw archive untouched & boundary compliance | **PASS** | `ScienceDB_19070.zip` untouched; `0` audio/multimodal caches or checkpoints; zero Basic reuse; `0` Git commits/remotes. |

---

## 2. Recommended Next Research Milestone (**Phase 4B**)

1. **Temporal Sequence Modeling on Physiological Signals (`SpO2 + HR`):** Evaluate lightweight causal `1D-CNN / TCN / BiGRU` or post-processing hysteresis/smoothing on the `1 Hz` physiological timeline to reduce false alarms (`~16 FA/hr -> < 5–8 FA/hr`) and improve `IoU >= 0.50` boundary localization without breaching the causal contract.
2. **External Physiological Robustness (`APSAA v2.0`, `OSASUD`, `PSG-IPA`, `UCDDB`):** Freeze the Phase 4A `19070` baseline and prepare external cross-cohort evaluation pipelines (respecting cohort scoring-rule and population shifts, e.g., `OSASUD` stroke-unit domain shift).
3. **Conditional Multimodal Track (`Phase 4C`):** Only after Phase 4A/4B physiological baselines are locked, evaluate **coarse-horizon (`>= 30–60 s`) or bag-level MIL** audio+physiology fusion on the Phase 3E `11` `METADATA_ANCHORED_WITH_QUANTIFIED_UNCERTAINTY` cohort + synchronized `APSAA v2.0`.
