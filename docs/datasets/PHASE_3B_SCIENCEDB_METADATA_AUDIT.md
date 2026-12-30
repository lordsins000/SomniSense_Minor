# Phase 3B ScienceDB 19070 Metadata & Signal Audit — SOMNISENSE ADVANCED

**Date:** 2 December 2026  
**Archive:** `I:\SOMNISENSE_ADVANCED_DATA\ScienceDB_19070.zip`  
**Verified SHA-256:** `f2436f12ce884988a64ce9e7b3269aac002e1ffdac8f145df0b9271e9d357992`  
**Sanitized Cohort Manifest:** `I:\SOMNISENSE_ADVANCED_DATA\manifests\sdb19070_cohort_inventory.json`  
**Audit Mode:** Strictly in-memory streaming via Python `3.12.16` `zipfile` (zero extraction, zero audio/spectrogram caches, zero execution of `osa_data_eng.py`, zero Basic reuse)

---

## 1. Archive Identity & Storage Posture (Task 1)

- **File Size & Readability:** `39,599,510,882` bytes (`36.880 GiB`) compressed, `56,765,563,368` bytes (`52.867 GiB`) uncompressed across `381` file entries (`380` under `Data/` across `50` patient folders + `1` root script `osa_data_eng.py`, `19,379` B). Readable cleanly via `zipfile.ZipFile` (`testzip() = PASS` from Phase 3A).
- **Storage Reserve Status:** Current `I:\` free space is `~198.82 GiB`, which remains `21.18 GiB` below the historical `220 GiB` reserve (explicitly preserved, not silently altered).

---

## 2. JSON & CSV Schema Audit (Task 2)

### 2.1 Respiratory Event & Awake JSONs (`50/50` files, `2,307,064` B)
- **Root Keys (`50/50` identical):** `['awake_intervals', 'events', 'record_start']`.
- **Event Object Keys (`13,455/13,455` identical):** `['event_duration', 'event_type', 'evnet_start', 'sleep_stage']` *(note archived field typo: **`evnet_start`** instead of `event_start`)*.
- **Event Classes Observed:** **`hypo`: `8,916`** (`66.27%`) and **`osa`: `4,539`** (`33.73%`) — **total `13,455` events**. Zero `csa` or `msa` labels appear in the V5 JSON annotations.
- **Event Duration Range:** Min **`0.9 s`** (sub-10s events present), median **`21.9 s`**, max **`126.0 s`**.
- **Awake Intervals:** **`1,278`** intervals across the 50 recordings.

### 2.2 Physiological & Sleep-Structure CSVs (`184` files, `179,822,529` B)

| Role | File Count | Patients | Exact Column Schema | Total Rows | CSV Empty/Nulls | Duplicate Timestamps |
|---|---:|---:|---|---:|---:|---:|
| **`spo2`** | `50` | `50/50` | `['relative position (hh:mm:ss.ms)', 'absolute position (hh:mm:ss.ms)', 'OSat ("%")']` | `1,594,660` | `0` | `0` |
| **`hr`** | `50` | `50/50` | `['relative position (hh:mm:ss.ms)', 'absolute position (hh:mm:ss.ms)', 'Heart Rate ("bpm")']` | `1,624,650` | `0` | `0` |
| **`airflow`** | `34` | **`34/50`** | `['relative position (hh:mm:ss.ms)', 'absolute position (hh:mm:ss.ms)', 'Flow_DR']` | `2,394,120` | `0` | `0` |
| **`sleep_structure`** | `50` | `50/50` | `['position (epoch)', 'absolute position (hh:mm:ss.ms)', 'Default Staging Set ("stage")']` | `58,503` | `29` empty `''` | `0` |

**Critical Discrepancies vs. Publication:**
1. **Airflow Availability:** V5 archive contains `Flow_DR` for **`34/50` patients**, not `36/50` as stated in the publication.
2. **Sleep-Stage Vocabulary (`58,503` 30-s epochs):** `W` (`14,401`), `N1` (`13,234`), `N2` (`20,971`), `N3` (`2,921`), `R` (`6,947`), and empty `''` (`29` epochs). Note `'R'` must be normalized to `'REM'` in the canonical ontology.
3. **Missingness Note:** `spo2`, `hr`, and `airflow` CSVs have `0` empty string cells, meaning sensor dropouts/artifacts may be encoded via sentinel numeric values or timestamp gaps (to be quantified on numeric value distributions in Phase 3C).

---

## 3. WAV Audio Header Inspection (Task 4)

Bounded `64 KB` RIFF/WAV header parsing across all **`146` WAV files** (`56,583,414,396` B):
- **Actual Format Across ALL `146` WAVs (`48` `phone` + `98` `recorder*`):** **`8,000 Hz`**, **`1` channel (mono)**, **`16-bit` linear PCM** (`audio_format_code = 1`, `byte_rate = 16,000` B/s).
- **Major Publication Discrepancy:** The *Scientific Data* publication described `48 kHz` stereo smartphone audio and `16 kHz` mono voice-recorder audio; **in the actual V5 archive, both smartphone and digital recorder WAVs are stored as `8,000 Hz` mono 16-bit PCM**.
- **Segmented Recorder Files:** `44` patients have `recorder_1` + `recorder_2` (and `3` patients have `_3`, `2` patients up to `_6`), plus `1` single `recorder.wav`; `5/50` patients lack recorder audio and `2/50` lack smartphone audio.
- **WAV Duration Range:** `0.00 h` (tiny/empty trailing segments) to `17.43 h`, median **`9.32 h`**.

---

## 4. Temporal Alignment & Cohort-Level Quality (Tasks 5 & 6)

- **Time Reference:** Physiological CSVs share `relative position (hh:mm:ss.ms)` and `absolute position (hh:mm:ss.ms)` (`HH:MM:SS(.fff)` format), while JSONs use `record_start` + `evnet_start` + `event_duration`.
- **Observed Duration Mismatches (Synchronization Risk):** Several patients (`ADV_SDB_0001`–`0006`, `0021`) show smartphone WAV durations of `5.92–6.18 h` against `8.41–10.91 h` $\text{SpO}_2$ recordings, while `ADV_SDB_0018` has `17.43 h` smartphone audio vs. `9.68 h` $\text{SpO}_2$. **Synchronization accuracy cannot be inferred from timestamp headers alone**; sample-level cross-correlation / offset verification must occur during Phase 3C canonical ingestion.
- **Recording Duration ($\text{SpO}_2$ CSVs, `N=50`):** `6.05 h` min, **`8.75 h` median**, `11.23 h` max.

---

## 5. Independent Ingestion Design (Task 7)

SOMNISENSE ADVANCED will implement a **fresh, standalone `sdb19070_reader` module** in Phase 3C without importing `osa_data_eng.py` or reusing any SOMNISENSE Basic code/models/scalers/imputers/thresholds:
1. **Streaming ZIP/Extracted Reader:** Stream `.json`, `.csv`, and `.wav` chunks per patient (`ADV_SDB_0001`–`ADV_SDB_0050`), validating `8,000 Hz` mono PCM headers and concatenating `recorder_1..N` segments with explicit gap/overlap logging.
2. **Defensive JSON/CSV Parser:** Handle `evnet_start` key spelling, normalize `'R' -> 'REM'`, flag `< 10.0 s` events (`min = 0.9 s`), and map sentinel values/timestamp gaps to explicit `NaN` rather than silent zero-fill.
3. **Prior Exposure Disclosure:** Disclose in all downstream modeling reports that SOMNISENSE Basic previously used the `1 Hz` $\text{SpO}_2$/HR streams of this 50-patient cohort.
