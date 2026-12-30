# Phase 5A External Dataset Master Audit

**Date:** 2 December 2026  
**Policy:** All `5` external cohorts remain strictly isolated from `ScienceDB 19070 V5`; zero blind concatenation, zero training, zero new downloads.  
**Audit Manifest:** [`phase5a_external_datasets_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5a_external_datasets_audit.json)

---

## 1. Shared External Dataset Contract Matrix

| Cohort | Provenance & License | Subjects / Files | Signals & Sampling Rates | Timestamp & Sync Confidence | Missingness & Quality | Reader Status | Eligibility Classification |
|---|---|---|---|---|---|---|---|
| **APSAA v2.0** (`APSAA.zip`) | Dr. Sagaz Hosp., Jaén, Spain (`2021–2022`); verify dataset license terms (`README.txt` ethics/consent) | `32` subjects (`290` files; `32/32` complete) | `.wav` (`4,000 Hz`), `SpO2_EG`/`Pulse_EG` (`3.0 Hz`), `Flow_EG` (`50.0 Hz`), `Thermistor_EG`, `Abdomen_EG`, `Thorax_EG`, `Snore_EG` | `hh:mm:ss` relative to synchronized audio/polygraph start (**HIGH** sync confidence) | `0` missing tokens in `SpO2_EG` / `Pulse_EG`; `21,995–29,273 s` durations | **Planned Phase 5B Reader** | **`EXTERNAL_PHYSIOLOGICAL_VALIDATION`** & **`EXTERNAL_AUDIO_VALIDATION`** |
| **PSG-IPA** (`psg-ipa-1.0.0.zip`) | PhysioNet; **`CC BY 4.0`** (`LICENSE.txt`) | `20` PSG `.edf`s + `500` annotation `.edf`/`.txt` across `4` tasks (`1,026` files) | `ECG`, `EEG` (`17` `C4-M1`, `3` `Cz-M1`), `EOG`, `EMG`, `Resp nasal/chest/abdomen`, `SaO2` | `Recording onset` (s) + `Duration` (s) | Heterogeneous EEG channels (`C4-M1` vs `Cz-M1`) | **Planned Phase 5B Reader** | **`ANNOTATION_ROBUSTNESS`** |
| **UCDDB** (`raw/ucddb/`) | St. Vincent's Univ. Hosp. / PhysioNet; Open/PhysioNet | `50` entries in `RECORDS` (`25` nights); **`2` pilot `.rec` local** (`ucddb002`, `003`) | `14`-ch EDF (`SpO2` `8 Hz`, `Sound` `8 Hz`, `Flow` `8 Hz`, `ECG` `128 Hz`, `EEG` `128 Hz`) | Elapsed seconds from redacted recording start | Only `2 / 25` recordings acquired locally | **Pilot Inspected (Phase 2)** | **`EXPLORATORY_ONLY`** *(until full cohort acquired)* |
| **MIT-BIH PSG** (`slpdb-1.0.0.zip`) | Beth Israel Hosp. / PhysioNet (`1989–1990`) | `18` WFDB records (`115` files) | `250 Hz` `ECG`, `BP`, `EEG`, `Resp`, `SV`; **`SO2` absent in some records** (e.g. `slp32`) | Legacy WFDB `0.033 Hz` (`30 s`) `.st` epoch tags | Legacy `1989–1990` R&K scoring; variable `SO2` presence | **Metadata Inspected** | **`COARSE_RESOLUTION_BENCHMARK`** *(on `SO2`-present subset only)* |
| **OSASUD** (`dataset_OSAS.pickle`) | Stroke-unit clinical cohort (`3.28 GB` pickle + `.ipynb`) | `30` stroke-unit patients (per Phase 2 register) | `PSG_Abdomen`, `PSG_Flow`, `PSG_Position`, `PSG_Snore`, `PSG_Thorax`, `SpO2`/`HR`/`ECG` | Row/index aligned per patient in `DataFrame` | **Static inspection only** (`pickletools` `PROTO 4`); not deserialized | **Not Deserialized (Safety Hold)** | **`DOMAIN_SHIFT_ANALYSIS`** *(pending isolated deserialization)* |
