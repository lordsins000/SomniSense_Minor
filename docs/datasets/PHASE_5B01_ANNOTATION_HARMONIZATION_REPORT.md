# Phase 5B-01 APSAA Annotation Harmonization & Taxonomy Shift Report

**Date:** 2 December 2026  
**Cohort:** `APSAA.zip` (`N = 32`, `24,457` raw annotations)  
**Audit Manifests:** [`phase5b01_apsaa_validation.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_validation.json), [`phase5b01_apsaa_sync_and_filter_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_sync_and_filter_audit.json)

---

## 1. Exact Label Taxonomy & Duration Audit (`N = 32`)

| Raw `Event_Name` (`Annotations.csv`) | Total Count | `< 10.0 s` Count | Clipped at End | Mapped Role (`Phase 5B-01`) | Harmonization Rule |
|---|---:|---:|---:|---|---|
| **`Obstructive Apnea`** | `4,713` | `0` | `3` | **`OBSTRUCTIVE_RESPIRATORY_EVENT` (`y = 1`)** | Positive respiratory target inside `[0, T_1hz)` with `cov30 >= 0.70`. |
| **`Hypopnea`** | `3,404` | `0` | `4` | **`OBSTRUCTIVE_RESPIRATORY_EVENT` (`y = 1`)** | Positive respiratory target inside `[0, T_1hz)` with `cov30 >= 0.70` (`2` self-overlapping OA/Hypo pairs merged cleanly). |
| **`Central Apnea`** | `221` | `0` | `0` | **`IGNORE` (`y = -1`)** *(Excluded / Tracked Separately)* | Never treated as `y = 0` negative unless overlapping valid OA/Hypo (`0` overlaps observed). |
| **`Mixed Apnea`** | `369` | `0` | `0` | **`IGNORE` (`y = -1`)** *(Excluded / Tracked Separately)* | Never treated as `y = 0` negative unless overlapping valid OA/Hypo (`0` overlaps observed). |
| **`Desaturation`** | `9,139` | `859` | `6` | **`NEVER POSITIVE`** (`y = 0` if clean) | Oxygen desaturation event only — **never** mapped to respiratory apnea/hypopnea. |
| **`Snore`** | `5,950` | `1,299` | `5` | **`NEVER POSITIVE`** (`y = 0` if clean) | Acoustic snore event — **never** mapped to respiratory apnea/hypopnea. |
| **`No Effort`** | `661` | `308` | `0` | **`NEVER POSITIVE`** (`y = 0` if clean) | Effort-loss marker — **never** becomes positive without respiratory annotation. |

- **Evaluation Tensor Totals (`1 Hz`):** Across `234.951 h` (`845,824` seconds), `826,060` seconds pass valid coverage without `Central`/`Mixed` masking (`192,539` positive `y = 1` [`23.31%`], `633,521` negative `y = 0`), covering **`8,114` positive `Obstructive Apnea + Hypopnea` events** (`4,712` OA, `3,402` Hypopnea; of the `7` trailing obstructive events clipped at recording end, `3` retain `< 10.0 s` inside `[0, T_1hz)` and are placed into the sub-10s `IGNORE` mask).
- **Why Masking `Central` + `Mixed` (`590` events) Is Mandatory:** Evaluating frozen detectors across all covered `1 Hz` seconds *without* masking `Central`/`Mixed` triggers **`524 / 590` (`88.8%`)** overlap with `P4B-01` and **`522 / 590` (`88.5%`)** overlap with `P4B-02`. Because oximetry cannot separate central from obstructive effort without respiratory belts, masking prevents artificial false-alarm inflation (`+2.28 FA/hr`).

---

## 2. Quantified Scoring-Rule & Population Differences (`APSAA` vs `ScienceDB 19070`)

| Dimension | `ScienceDB 19070 V5` (`N = 50`, China PSG) | `APSAA v2.0` (`N = 32`, Spain Polygraphy) |
|---|---|---|
| **Scoring System** | Full Type-I PSG (`EEG` present; AASM Rule 1A arousal hypopneas) | Cardiorespiratory polygraphy (`No EEG`; desaturation-anchored hypopnea scoring) |
| **Hypopneas with `< 3%` $\text{SpO}_2$ Drop** | **`60.94%`** (`median drop = 2.0%`) | **`4.70%`** (`160 / 3,402`; **`median drop = 7.0%`**) |
| **`OSA` with `< 3%` $\text{SpO}_2$ Drop** | Minority (`median drop = 6.0%`) | **`2.97%`** (`140 / 4,712`; **`median drop = 12.0%`**) |
| **`Central` / `Mixed` Events** | `0` annotated | **`590`** (`221` Central, `369` Mixed -> masked `-1`) |
| **Hypopnea-to-OSA Ratio** | `1.96 : 1` (`8,894 HYPO` / `4,529 OSA`) | **`0.72 : 1`** (`3,404 HYPO` / `4,713 OSA`) |

**Scientific Warning:** `APSAA` scoring criteria are **not identical** to `ScienceDB 19070`. Because polygraphy lacks EEG arousals, APSAA `Hypopnea` events exhibit deep desaturations (`median 7.0%`, `95.3% >= 3%` drop) compared to `ScienceDB 19070` (`60.94% < 3%`), which explains why zero-shot `any-overlap recall` rises to **`88.88%–89.19%`** on APSAA while lower baseline `SpO2` (`90.65%` vs `92.84%`) causes elevated uncalibrated false-alarm rates (`~20–21 FA/hr`).
