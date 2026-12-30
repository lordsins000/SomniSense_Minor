# Phase 3C Annotation Harmonisation — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Scope:** Canonical schema & unresolved scoring questions from 3-patient inspection + Phase 3B cohort audit

---

## 1. Observed Annotation Structure

| Dimension | `ADV_SDB_0013` | `ADV_SDB_0001` | `ADV_SDB_0011` | Cohort (`N=50`, Phase 3B) |
|---|---:|---:|---:|---:|
| **Events (`JSON`)** | `165` (`HYPO: 159`, `OSA: 6`) | `86` (`HYPO: 85`, `OSA: 1`) | `209` (`HYPO: 136`, `OSA: 73`) | `13,455` (`HYPO: 8,916`, `OSA: 4,539`) |
| **CSA / MSA Labels** | `0` | `0` | `0` | `0` *(never invented)* |
| **`evnet_start` Typo** | `165 / 165` | `86 / 86` | `209 / 209` | `13,455 / 13,455` |
| **Sub-10s Events** | `0` | `0` | `0` | Present (`min = 0.9 s`) |
| **Overlapping Events** | `0` | `0` | `0` | To verify across all 50 |
| **Awake Intervals** | `10` | `23` | `19` | `1,278` |
| **Sleep Stages (`30 s`)** | `1,098` (`R->REM: 159`, `"": 1`) | `1,174` (`R->REM: 141`, `"": 1`) | `1,196` (`R->REM: 164`, `"": 1`) | `58,503` (`R->REM: 6,947`, `"": 29`) |

---

## 2. Canonical Representation Rules Implemented in Reader

1. **Event Labels:** Preserve `raw_event_type` (`"hypo"`, `"osa"`) and map to canonical `HYPO` / `OSA` without inventing `CSA`/`MSA`.
2. **Start & Duration:** Parse `evnet_start` (fallback `event_start`) as `onset_abs_seconds` (unwrapped seconds from midnight on PSG clock) and compute `offset_abs_seconds = onset_abs_seconds + event_duration`. Flag `is_sub_10s = (duration < 10.0)` rather than silently dropping sub-10s annotations.
3. **Sleep Stages:** Normalize `R -> REM` and empty `"" -> UNKNOWN` at the reader boundary while preserving `raw_stage`. Note all 3 inspected patients end with a single `""` trailing epoch (`last` row).
4. **Missing Physiology:** Map `"-"` and `""` strictly to `np.nan` (never `0.0`).

---

## 3. Unresolved Scoring & Harmonisation Questions

- **[UNRESOLVED-META-1]:** Exact AASM hypopnea desaturation rule (`3% + arousal` vs. `4%`) used to score `19070` `HYPO` events is not encoded inside the JSON files.
- **[UNRESOLVED-ANN-1]:** Disposition of sub-10s annotated events (`0.9 s <= dur < 10.0 s`) during window/event target construction (exclude as ambiguous vs. mask from negatives).
- **[UNRESOLVED-ANN-2]:** Reconciliation of `awake_intervals` in JSON against `W` epochs in `sleep_stage.csv` (whether `awake_intervals` strictly equals contiguous `W` blocks or includes micro-awakenings/sensor-off intervals).
