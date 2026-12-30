# Phase 3D Full-Cohort Alignment Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Cohort:** `ScienceDB_19070.zip` (`N = 50` patients, `0` extraction, `0` caches)  
**Sanitized Manifest:** `I:\SOMNISENSE_ADVANCED_DATA\manifests\phase3d_alignment_manifest.json`  

---

## 1. Phase 3C Execution Anomaly Root Cause (Section 4)

- **Exact Failed Operation:** Initial invocation of `phase3c_3patient_poc.py` via `uv run python` without `PYTHONPATH=src`.
- **Actual Exception & Exit Code:** `ModuleNotFoundError: No module named 'somnisense_advanced'` (exit code `1`).
- **Root Cause:** `pyproject.toml` configured `pythonpath = ["src"]` only under `[tool.pytest.ini_options]`, without an editable package install in `.venv`.
- **Impact on Rerun:** None — setting `$env:PYTHONPATH = "src"` resolved the import cleanly (`task-412`, exit code `0`).

---

## 2. Reader Refactor & Unit Test Verification (Section 5)

Refactored [`sciencedb19070.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/sciencedb19070.py) to eliminate misleading `is_ordered_contiguous` naming:
- Replaced with `has_complete_segment_indices` and `temporal_continuity_status` (`SINGLE_SEGMENT`, `FILENAME_ORDERED_TEMPORAL_UNVERIFIED`, `INCOMPLETE_OR_EMPTY_SEGMENTS`, `NO_SEGMENTS`), explicitly documenting that sequential filenames do **not** prove temporal continuity.
- Added `AffineClockModel` (`t_reference = offset_seconds + rate * t_audio`) and `compute_temporal_coverage(...)` without zero-padding missing intervals.
- Extended [`test_sciencedb19070_reader.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_sciencedb19070_reader.py) to **`10 passed in 0.24s`** (`uv run pytest -v`).

---

## 3. Full-Cohort Timestamp Audit (`N = 50`, Section 6)

| Relationship | Classification | Observed Evidence Across `N = 50` |
|---|---|---|
| **PSG CSVs (`SpO2`, `HR`, `Flow_DR`, `Sleep_Stage`) $\leftrightarrow$ JSON `evnet_start` / `awake_intervals`** | **Verified from Source & Supported by Local Data** | Identical unwrapped seconds-from-midnight clock; `0` timestamp gaps/overlaps in inspected physiological CSVs. |
| **JSON `record_start` vs. PSG `abs_start`** | **Supported by Local Data (with Midnight-Wrap Caveat)** | Across `46` pre-midnight PSG starts, $\Delta = \text{PSG} - \text{record\_start}$ ranges from `+960.0 s` (`16 min`) to `+8,460.0 s` (`141 min`), median `2,985.0 s` (`49.75 min`). In **`4` patients (`ADV_SDB_0007`, `0015`, `0041`, `0047`)**, raw $\Delta$ was negative (`-78,330 s` to `-73,110 s`) because `record_start` occurred before midnight (`~21:00–22:00`) while PSG started after midnight (`00:xx:xx`); adding `+86,400 s` reconciles $\Delta = +8,070\text{–}13,290\text{ s}$ (`audio_dur - psg_dur = +8,385\text{–}16,240 s`). |
| **Audio Start Exactness vs. `record_start`** | **Estimated / Partially Unresolved** | WAV headers carry `LIST/INFOISFT = Lavf61.1.100` with zero embedded timestamps; `record_start` aligns closely with pre-PSG audio lead-in, but sub-second audio-to-PSG clock offset is not directly encoded in WAV headers. |

---

## 4. Smartphone–Recorder Alignment & Affine Drift (`N = 43` Dual-Audio, Section 7)

Evaluated 5 distributed `600 s` windows (`beginning`, `early`, `middle`, `late`, `end`) across common duration:
- **Cross-Correlation Strength (`mean_r`, `n = 43`):** Min `0.2189`, **median `0.7581`**, max `0.8643`.
- **Lag Spread (`max_lag - min_lag` across reliable windows):** Min `0 s`, **median `14 s`**, max `79 s`.
- **Affine Clock Drift (`n = 41` with `>= 3` reliable windows):** `drift_ppm` ranges from `-2,288.07 ppm` to `+510.39 ppm`, **median `-328.90 ppm`** (~`11.8 s` cumulative drift over 10 hours). **A constant-offset assumption is rejected** for multi-hour alignment; affine drift modeling or local window re-alignment is required.

---

## 5. Recorder Segment Boundaries & Audio-to-`Flow_DR` Audit (Sections 8–9)

- **Recorder Segments (`N = 45` with recorder):** `1` patient has `1` segment, `41` have `2` segments, `1` has `3` segments (`ADV_SDB_0019`), `2` have `6` segments (`0049`, `0050`). **Critical Boundary Anomaly:** `ADV_SDB_0019` `recorder_1.wav` is **`0.128 s`** (`128 ms` ultra-short leading fragment) followed by `recorder_2` and `recorder_3`; `0` empty (`0`-byte) segments.
- **Audio-to-`Flow_DR` (`2 Hz` confirmed, `n = 31` evaluable):** `1 Hz` `|Flow_DR|` vs. `1 Hz` audio RMS yielded `mean_r` min `0.0847`, **median `0.2140`**, max `0.4749`. Because quiet laminar airflow poorly tracks room/acoustic RMS energy, `|Flow_DR|` envelope correlation alone cannot manufacture exact sub-second PSG-to-audio clock corrections.

---

## 6. Coverage, Missingness & Confidence Classification (Sections 10 & 12)

- **Physiological Missingness (`N = 50`):** `SpO2` missing fraction `0.0001–0.2236` (median `0.0032`); `HR` missing fraction `0.0000–0.9785` (median `0.0734`).
- **Confidence Classification (`N = 50`):**
  - `METADATA_CONFIRMED_AND_EMPIRICALLY_SUPPORTED` (`mean_r >= 0.40`, `lag_spread <= 5 s`, `coverage >= 90%`): **`9` patients** (`0002`, `0005`, `0006`, `0013`, `0020`, `0021`, `0028`, `0029`, `0032`)
  - `EMPIRICALLY_SUPPORTED_WITH_UNCERTAINTY` (dual-audio `mean_r >= 0.25` with drift `lag_spread > 5 s`): **`27` patients**
  - `PARTIAL_COVERAGE` (missing phone/recorder in `7` patients; `<90%` coverage in `1` patient `0001`; plus `4` midnight-wrap patients `0007`, `0015`, `0041`, `0047` flagged for `+86,400 s` anchor fix): **`12` patients**
  - `ALIGNMENT_AMBIGUOUS` (`mean_r < 0.25`): **`2` patients** (`ADV_SDB_0034`, `ADV_SDB_0035`)
  - `ALIGNMENT_UNVERIFIED`: **`0` patients**
