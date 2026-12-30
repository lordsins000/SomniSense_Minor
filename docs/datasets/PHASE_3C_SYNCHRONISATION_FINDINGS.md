# Phase 3C Synchronisation Findings — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Scope:** 3-patient proof-of-concept (`ADV_SDB_0013`, `ADV_SDB_0001`, `ADV_SDB_0011`)  
**Policy:** No multimodal window generation until alignment validity is established.

---

## 1. Observed Timestamp & Duration Evidence

| Patient | JSON `record_start` (s) | PSG `SpO2` `abs_start` (s) | $\Delta = \text{PSG} - \text{record\_start}$ (s) | First Awake / Event (s) | Phone Dur (s) | Recorder Total Dur (s) | `Flow_DR` Dur (s) |
|---|---:|---:|---:|---|---:|---:|---:|
| `ADV_SDB_0013` | `77,696.0` | `81,896.0` | **`+4,200.0`** | `81,899.0` / `82,359.0` | `37,143.384` | `37,125.312` (`seg1+seg2`) | `32,910.0` |
| `ADV_SDB_0001` | `75,454.0` | `81,574.0` | **`+6,120.0`** | `81,583.0` / `81,888.0` | `22,257.920` | `27,625.728` (`seg1+seg2`) | *Absent* |
| `ADV_SDB_0011` | `79,260.0` | `80,220.0` | **`+960.0`** | `80,227.0` / `80,593.0` | *Absent* | `36,775.680` (`seg1+seg2`) | `35,850.0` |

**Audio RIFF Header Check:** All inspected WAVs contain `LIST/INFOISFT = Lavf61.1.100` (FFmpeg standardization) with **zero embedded `bext`/calendar-timestamp chunks**.

**Bounded 5-Minute 1-s RMS Cross-Correlation (`phone.wav` vs. `recorder_1.wav`):**
- `ADV_SDB_0013`: Peak correlation **`r = 0.5466` at `lag = -2 s`** (vs. `lag0 r = 0.0775`).
- `ADV_SDB_0001`: Peak correlation **`r = 0.8465` at `lag = -1 s`** (vs. `lag0 r = 0.7223`).

---

## 2. Classification of Alignment Conclusions

### A. Proven Timestamp Equivalence
1. **PSG CSVs (`SpO2`, `HR`, `Flow_DR`, `Sleep_Stage`) $\leftrightarrow$ JSON Events & Awake Intervals:** Proven to share the **same unwrapped seconds-from-midnight clock**. In all 3 patients, `SpO2`, `HR`, `Flow_DR`, and `Sleep_Stage` start at identical `abs_start`, and `awake_intervals[0][0]` (`+3 s`, `+9 s`, `+7 s` after PSG start) and `evnet_start` fall cleanly inside the PSG timeline.
2. **Pre-PSG `record_start` Offset:** `json.record_start` precedes PSG `abs_start` by exact integer minutes (`4,200 s = 70 min`, `6,120 s = 102 min`, `960 s = 16 min`). Comparing `phone`/`recorder` durations against PSG durations (`37,143 s - 32,910 s = 4,233 s` for `0013`; `36,776 s - 35,850 s = 926 s` for `0011`) indicates `record_start` marks the earlier start of audio capture prior to PSG onset.

### B. Estimated Alignment
- **`phone.wav` vs. `recorder_1.wav` Start Alignment:** Estimated within **`1–2 seconds`** at recording start based on 5-minute 1-s RMS cross-correlation (`best_lag = -2 s` for `0013`, `-1 s` for `0001`).

### C. Unresolved Alignment (Blocker Before Multimodal Windowing)
1. **Exact Audio-to-PSG Clock Drift & End-of-Night Alignment:** Because WAV headers carry zero embedded timestamps, it is **not yet proven** whether `phone.wav` and `recorder_1..N.wav` maintain `< 1 s` drift over 10 hours, nor whether `recorder_1 -> recorder_2` has a silent gap between segments (`18 s` difference between `phone` and `recorder_1+2` in `0013`).
2. **Truncated Audio Coverage (`ADV_SDB_0001`):** `phone.wav` (`22,258 s`) and `recorder_1+2` (`27,626 s`) terminate hours before PSG `SpO2`/`HR` (`35,190 s` after `+6,120 s` offset), requiring explicit **audio-unavailable masking** rather than zero-padding.

**Protocol Gate:** Multimodal window generation remains **blocked** until Phase 3D validates full-night audio-to-`Flow_DR`/acoustic-event envelope alignment (or recorder segment-boundary cross-correlation) across the cohort.
