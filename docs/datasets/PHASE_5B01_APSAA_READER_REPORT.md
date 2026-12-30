# Phase 5B-01 APSAA Streaming Reader & Dataset Governance Report

**Date:** 2 December 2026  
**Archive:** `I:\SOMNISENSE_ADVANCED_DATA\APSAA.zip` (`3,927,427,834` B; SHA-256 verified before and after: `ba2fba8b07186a8c86b6b2d52708f139068a353912c21453108a4f7aebf16877`)  
**Reader Module:** [`apsaa.py`](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/apsaa.py) (`ApsaaReader`)  
**Sanitized Manifests:** [`phase5b01_apsaa_validation.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_validation.json), [`phase5b01_apsaa_sync_and_filter_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_sync_and_filter_audit.json)

---

## 1. Licensing, Ethics & Governance Verification

- **`README.txt` Audit:** `APSAA.zip` contains `README.txt` (`2,850` B) documenting full-night recordings (`N = 32` subjects) collected between September 2021 and April 2022 at the Sleep Unit of Dr. Sagaz Hospital in Jaén, Spain, approved by the Provincial Research Ethics Committee of Jaén with written informed consent from all participants.
- **License Terms & Local Containment:** No `LICENSE.txt` or SPDX file is bundled inside `APSAA.zip`. Under [`DATA_GOVERNANCE_AND_AI_TOOL_POLICY.md`](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/ethics/DATA_GOVERNANCE_AND_AI_TOOL_POLICY.md) and [`DATASET_ACCESS_AND_PROVENANCE_REGISTER.md`](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md), `APSAA v2.0` is restricted to local, non-commercial academic evaluation with zero redistribution of raw or derived patient data and zero external uploads.
- **Pseudonymization & Raw Immutability:** `ensure_apsaa_pseudonym_map` deterministically maps all `32` archive folders to `ADV_APSAA_0001`–`ADV_APSAA_0032` inside `I:\SOMNISENSE_ADVANCED_DATA\manifests\apsaa_pseudonym_map_PRIVATE.json` (kept strictly outside Git). All streaming reads occur in memory directly from `APSAA.zip` with zero extraction on disk.

---

## 2. Streaming Reader Architecture & Verified Cohort Completeness

- **Archive Coverage (`32 / 32`):** Every subject folder contains all `9` required files (`<id>.wav`, `Abdomen_EG.csv`, `Annotations.csv`, `Flow_EG.csv`, `Pulse_EG.csv`, `Snore_EG.csv`, `SpO2_EG.csv`, `Thermistor_EG.csv`, `Thorax_EG.csv`).
- **Sampling Rate Header (`Polygraph_Sampling_Rates.csv`):** `Abdomen_EG = 50 Hz`, `Flow_EG = 50 Hz`, `Thorax_EG = 50 Hz`, `Snore_EG = 10 Hz`, `Thermistor_EG = 10 Hz`, `SpO2_EG = 3 Hz`, `Pulse_EG = 3 Hz`.
- **Audio WAV Headers (`parse_wav_header_bytes`):** All `32 / 32` WAV files are valid `4,000 Hz`, `1`-channel (`mono`), `PCM_16` audio totaling `234.954 h` (`21,995.27–29,273.08 s` per night).
- **CSV Schema & Missing Tokens:** Every physiological CSV uses a single `Signal` column with `0` non-numeric tokens across all `32` subjects. Sensor dropouts appear explicitly as integer `0.0` (`10,046` samples in `SpO2_EG`, `12,768` samples in `Pulse_EG`), which the reader masks to `NaN` via physiological range gates prior to causal decimation.
- **Verification:** `6 / 6` unit tests pass in [`test_apsaa_reader_and_zeroshot.py`](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_apsaa_reader_and_zeroshot.py), and full-cohort ingestion completed on `32 / 32` subjects totaling `234.951 h` at `1 Hz` (`826,060` valid evaluation seconds).
