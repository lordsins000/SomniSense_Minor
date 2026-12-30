# Phase 3A Dataset Audit Protocol — ScienceDB 19070 V5

**Date:** 1 December 2026  
**Target Cohort:** ScienceDB `10.57760/sciencedb.19070` (`V5`, `5.0.0`) — **#1 Primary Multimodal Development Cohort**  
**Status:** **PREPARATION SPECIFICATION ONLY** (In-progress ~52.87 GiB download untouched; zero extraction or inspection executed in Phase 3A)  

---

## 1. Verified Pre-Inspection Baseline vs. Unverified Properties

| Property | Verified From Publication / ScienceDB JSON-LD | Awaiting Local Inspection (Post-Download) |
|---|---|---|
| **Version & Size** | `V5` (`5.0.0`), `56,765,563,368` B (~52.87 GiB), `381` files reported in publication | Exact archive format (`.zip`/`.tar`/`.rar`/`.7z`), compression ratio, and per-file SHA-256 |
| **Cohort Size** | `50` clinical patients (>400 hours) | Exact per-patient file completeness, demographics/AHI metadata schema |
| **Audio Sources** | Smartphone (`48 kHz` stereo) + Digital voice recorder (`16 kHz` mono) | Exact container/codec (WAV/MP3), bit depth, channel count, and whether V5 includes two distinct recorder sources/channels |
| **Physiology** | `SpO2` (`1 Hz`), `HR` (`1 Hz`), `Flow DR` (`1 Hz`, `36/50` patients) | Exact CSV/JSON column names, missingness patterns, value ranges, and flatline/dropout rates |
| **Annotations** | AASM OSA, CSA, MSA, hypopnea + sleep structure (JSON/CSV) | Exact JSON/CSV schema, AASM `3%` vs. `4%` hypopnea rule, epoch granularity, sub-10s events |
| **Synchronization** | Unified Beijing-time millisecond-precise timestamps | Actual clock-offset residuals, drift across phone/recorder/PSG, and `SpO2` circulatory lag |
| **Licence** | JSON-LD reports `CC BY 4.0`; `__NUXT__` & Phase 1/2 audit note `CC BY-NC-ND 4.0` | Inspect included `LICENSE`/`README` inside V5 archive; **enforce conservative `CC BY-NC-ND 4.0` until conclusively verified** |

---

## 2. Twelve-Point Local Inspection Protocol (Authorized Phase 3B Execution)

Execute strictly locally using `I:\SOMNISENSE_ADVANCED_DATA\` and Python `3.12.16` (`.venv`), keeping raw files immutable and logging sanitized outputs only to `I:\SOMNISENSE_ADVANCED_DATA\manifests\`:

1. **Archive Structure & File Integrity:** Compute `SHA-256` of downloaded archive(s) into `raw_checksum_ledger.json`. List archive entries without full extraction first; verify `I:\` retains `>= 220 GiB` free before staged extraction into `I:\SOMNISENSE_ADVANCED_DATA\raw\sciencedb_19070\extracted\` (or incremental per-patient batches).
2. **Patient & Recording Identification:** Map raw subject IDs to deterministic pseudonymized keys (`ADV_SDB_0001`–`ADV_SDB_0050`) stored only in `I:\...\manifests\`. Strip real calendar dates and hospital identifiers from all reports.
3. **Smartphone Audio Inspection:** Probe headers via `soundfile.info()` (streaming, zero full-file RAM load) to verify sample rate (`48 kHz` expected), channel count (stereo vs. mono), PCM subtype/codec, total duration, and sample-count parity against PSG duration.
4. **Both Digital Recorder Audio Sources:** Inventory all non-smartphone audio files per patient (verifying whether V5 provides one `16 kHz` voice-recorder stream or two distinct recorder sources/channels), logging format, sample rate, channel count, and duration parity.
5. **$\text{SpO}_2$ & Heart Rate Inspection:** Parse `1 Hz` physiological files; verify exact cadence, missing (`NaN`/null) fraction, out-of-range values ($\text{SpO}_2 \notin [50, 100]$, $\text{HR} \notin [30, 220]$), longest contiguous missing run, and flatline runs.
6. **Airflow Availability Across Patients:** Audit `Flow DR` presence, sampling rate, and valid-sample fraction across all 50 patients (reconciling against the published `36/50` availability).
7. **Sleep Annotations Inspection:** Parse sleep-structure files; record epoch duration, stage vocabulary (`W`, `N1`, `N2`, `N3`, `REM`, `UNKNOWN`), total sleep time (TST), and wake-to-sleep ratio per patient.
8. **Respiratory-Event Annotations Inspection:** Parse event JSON/CSV schemas; catalog distinct event labels (`OSA`, `CSA`, `MSA`, `Hypopnea`), duration distributions (flagging any `< 10.0 s` entries), overlapping/simultaneous event rules, and AASM `3%` vs. `4%` scoring indicators (`[UNRESOLVED-META-1]`).
9. **Missing Signals & Incomplete Recordings:** Build a per-patient completeness matrix across `(Smartphone Audio, Recorder Audio(s), SpO2, HR, Flow DR, Sleep Stages, Events)` classifying patients into full-multimodal vs. partial-modality tiers.
10. **Audio–Physiology Temporal Alignment:** Verify start/end timestamp alignment across smartphone audio, recorder audio(s), `1 Hz` $\text{SpO}_2$/HR, and PSG events; measure inter-device duration mismatch and empirically profile `SpO2` desaturation lag relative to event onset (`[UNRESOLVED-EVENT-2]`).
11. **Device-Specific Audio Quality:** Compute chunked per-recording acoustic quality metrics (estimated SNR floor, clipping fraction, zero-amplitude/dropout runs, spectral bandwidth) separately for smartphone vs. digital recorder sources.
12. **Patient-Level Cohort Completeness:** Produce a sanitized 50-patient cohort inventory manifest (`I:\SOMNISENSE_ADVANCED_DATA\manifests\sdb19070_cohort_inventory.json`) recording event counts, AHI distribution, and stratified fold-assignment eligibility prior to any modeling.

---

## 3. Governance & Privacy Gate

- **Zero External Upload:** Never transmit raw recordings, spectrograms, or participant-level tables to external AI services.
- **No Basic Reuse:** Inspect `19070` independently of SOMNISENSE Basic's `phase5b`/`phase7` outputs; disclose prior Basic physiological exposure in all downstream reports.
