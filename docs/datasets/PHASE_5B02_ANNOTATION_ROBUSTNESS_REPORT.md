# Phase 5B-02 Task E — APSAA Annotation Robustness & `No Effort` Semantics Report

**Date:** 3 December 2026  
**Archive:** `I:\SOMNISENSE_ADVANCED_DATA\APSAA.zip` (`N = 32`, `24,457` annotations)  
**Audit Manifest:** [`phase5b02_calibration_and_annotation_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b02_calibration_and_annotation_audit.json)

---

## 1. Exhaustive Label-Mapping Verification (`32 / 32` Subjects)

| Raw Label | Count | `< 10.0 s` | Verified Target Role | Justification |
|---|---:|---:|---|---|
| **`Obstructive Apnea`** | `4,713` | `0` | **`y = 1` (Positive)** | Primary obstructive apnea event (`4,712` evaluable; `3` trailing clipped, `1` < `10 s` post-clip). |
| **`Hypopnea`** | `3,404` | `0` | **`y = 1` (Positive)** | Primary obstructive/flow-limited hypopnea (`3,402` evaluable; `4` trailing clipped, `2` < `10 s` post-clip). |
| **`Central Apnea`** | `221` | `0` | **`y = -1` (`IGNORE`)** | Central physiology outside obstructive-only oximetry claim; `0` overlaps with OA/Hypopnea. |
| **`Mixed Apnea`** | `369` | `0` | **`y = -1` (`IGNORE`)** | Mixed effort pattern; masked `-1` so desaturations neither reward nor penalize detector. |
| **`Desaturation`** | `9,139` | `859` | **Never independently positive** | Secondary oximetry feature (`y = 0` unless coinciding with respiratory event). |
| **`Snore`** | `5,950` | `1,299` | **Never independently positive** | Acoustic snoring marker only (`y = 0` unless coinciding with respiratory event). |
| **Sub-10s Post-Clip & OOB** | `3` post-clip | — | **`y = -1` (`IGNORE`) & Clipped** | `7` partially OOB obstructive events clipped cleanly at `[0, T_1hz)`; `3` reduced `< 10.0 s` placed in `sub10` mask. |
| **`No Effort`** | `661` | `308` | **Never positive; audited below** | Dedicated interval-overlap & `Thorax_EG` audit executed across all `32` subjects. |

---

## 2. Empirical `No Effort` (`661` Events / `7,288` Seconds) Investigation

Cross-referencing all `661` `No Effort` intervals against respiratory and effort channels confirms:
1. **Heavy Co-Occurrence with `Central` / `Mixed` & `Hypopnea`:**
   - `574 / 661` intervals overlap `Central Apnea` or `Mixed Apnea` (already masked `y = -1`).
   - `58 / 661` overlap `Hypopnea`, `1 / 661` overlaps `Obstructive Apnea`, `364` overlap `Desaturation`, and `22` overlap `Snore`.
   - In total, **`6,893 / 7,288` `1 Hz` seconds (`94.58%`)** of `No Effort` already coincide with annotated respiratory events.
2. **Isolated Unmasked `No Effort` Intervals (`28 / 661` Events, `395` Seconds):**
   - Only **`395` seconds (`0.0623%`** of APSAA's `633,521` clean negative seconds) fall outside all annotated respiratory events while carrying a `No Effort` mark.
   - `Thorax_EG` RMS inside those isolated `395 s` segments has a median ratio of **`0.4889x` (`IQR: 0.3324–0.8766`)** relative to clean breathing, indicating genuine reduced respiratory-belt excursion (uncertain physiological/unscored hypoventilation or central pause).
3. **Impact on Frozen `P4B-02` Metrics (Sensitivity Check):**
   - Masking all `No Effort` intervals to `y = -1` (`IGNORE`) moves zero-shot `P4B-02` `Event F1@0.30` from **`0.4520` -> `0.4513`** (`-0.0007`) and `FA/hr` from **`21.328` -> `21.404`** (`+0.076 FA/hr`, solely from the `-0.06%` evaluation-hours denominator shrink).

**Decision:** Keep the locked Phase 5B-01 benchmark unchanged (zero-shot provenance preserved) while recording that `No Effort` must **never** map to `y = 1` and, for cleanest future APSAA target hygiene, isolated `No Effort` spans (`395 s`) represent uncertain reduced-effort states rather than verified normal breathing (`IGNORE` option recommended if retraining or adapting on APSAA).
