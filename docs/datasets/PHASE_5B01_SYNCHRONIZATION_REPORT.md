# Phase 5B-01 APSAA Empirical Synchronization Audit Report

**Date:** 2 December 2026  
**Cohort:** `APSAA.zip` (`N = 32` subjects, `234.954 h` total)  
**Audit Manifest:** [`phase5b01_apsaa_sync_and_filter_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_sync_and_filter_audit.json)

---

## 1. Clock Conventions & Duration Parity (`32 / 32` Subjects)

- **Audio WAV Origin:** `t = 0.0 s` at sample `0`, `4,000 Hz` mono PCM_16, duration `21,995.27–29,273.08 s`.
- **Polygraph CSV Origins:** Single-column sample vectors at nominal rates (`50 / 10 / 3 Hz`) starting at `t = 0.0 s`. Sample-count durations match `.wav` durations within half a sample across `32 / 32` nights (`SpO2_EG`/`Pulse_EG` diff: `-0.166 s` to `+0.158 s`; `Flow_EG`/`Thorax_EG`/`Abdomen_EG` diff: `-0.008 s` to `+0.009 s`; `Snore_EG`/`Thermistor_EG`: `-0.034 s` to `+0.035 s`).
- **Annotation Convention (`Annotations.csv`):** `Start_Time` uses elapsed `hh:mm:ss` (`"00:00:18"` to `"07:29:50"`) relative to recording start `00:00:00`, with **`0` midnight-rollover faults** and **`0` non-monotonic start timestamps** across all `32` subjects. Only `18` trailing events (`7` obstructive respiratory events) extend past recording end (`4.65–102.28 s` overshoot) and are clipped/masked at signal end.

---

## 2. Independent Empirical Cross-Correlation & Alignment Checks

Rather than accepting `Polygraph-Audio-Sync` metadata claims unverified, full-night cross-correlation and event-conditional signal tests were executed across all `32 / 32` subjects:

| Pair / Domain | Empirical Metric (`[min, p25, median, p75, max]` across `N = 32`) | Sync Confidence | Engineering Implication |
|---|---|---|---|
| **Annotations ↔ `Flow_EG`** | Lag of `-Flow_RMS` vs `Obstructive Apnea + Hypopnea` mask: **`[-1.0, 0.0, 0.0, 0.0, 0.0] s`** (`r = 0.10–0.65`); in-event/clean flow RMS ratio median **`0.281x`** (`0.087–0.554x`) | **HIGH** *(Exact polygraph clock)* | Validated `0.0 s` event-to-physiology origin. |
| **Annotations ↔ `Snore_EG` & `Desaturation` ↔ `SpO2_EG`** | `Snore_EG` vs `Snore` ann lag: `[-8.5, -0.3, -0.2, -0.18, +0.2] s`; `SpO2` drop (`p <= median`) vs OA onset lag: **median `+27.5 s`** *(physiological transit lag)*; in-desat `SpO2` diff median **`-1.13%`** | **HIGH** *(Shared polygraph clock)* | All `7` polygraph CSVs + `Annotations.csv` share one hardware clock. |
| **Audio (`WAV`) ↔ `Snore_EG` (`10 Hz`)** | Lag `WAV log-RMS` vs `|Snore_EG|` (full night): **`[-4.80, -2.40, -1.90, -1.25, +0.30] s`** (`peak r = 0.10–0.64`, `median r = 0.368`, vs `lag-0 r ~ 0.00` in most nights!) | **MEDIUM (Coarse-Only Ready)** | **Residual `-4.8` to `+0.3 s` offset (`WAV` precedes polygraph pressure envelope / cannula delay by `~1.9 s` median).** |
| **Audio (`WAV`) Intra-Night Clock Drift (`Last 1/3 - First 1/3`)** | `lag(t3) - lag(t1)` across all `32 / 32` nights: **`[-1.40, -0.83, -0.70, -0.67, -0.50] s`** | **QUANTIFIED SYSTEMATIC DRIFT** | Consistent **`~ -40 ppm`** (`~ -0.70 s` over 2/3 night ≈ `-1.0 s` full night) clock-rate skew across **100%** of recordings. |
| **Audio (`WAV`) ↔ `SpO2_EG` / `Pulse_EG` / `Flow_EG`** | Shared polygraph clock relative to `WAV` envelope & `WAV` RMS ratio during `Snore` annotations (median **`1.655x`**, `0.88–10.23x`; lag vs `Snore` ann: **`[-5.0, -3.02, -2.3, -1.58, +0.1] s`**) | **COARSE-HORIZON ONLY (`>= 10–30 s`)** | Insufficient for uncalibrated sub-second (`<= 1 s`) audio-to-polygraphy frame alignment without affine lag+rate calibration. |

### Key Conclusions

1. **Phase 5B-01 Physiological Track (`SpO2_EG` + `Pulse_EG` + `Annotations.csv`):** Completely unaffected by audio-to-polygraphy drift (`0.0 s` lag on the shared polygraph clock).
2. **Future Audio / Multimodal Fusion Track:** `APSAA` audio synchronization is far tighter than `ScienceDB 19070` (`<= 5 s` vs multi-minute ambiguity) and **ready for coarse-horizon (`>= 10–30 s`) / MIL audio modeling**, but sub-second (`1 Hz`) early fusion requires prior per-recording affine `(offset + ~40 ppm rate)` correction against `Snore_EG`.
