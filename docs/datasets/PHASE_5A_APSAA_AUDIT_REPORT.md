# Phase 5A Audit Report — APSAA v2.0 (`APSAA.zip`)

**Date:** 2 December 2026  
**Archive:** `I:\SOMNISENSE_ADVANCED_DATA\APSAA.zip` (`3,927.43 MB`, `290` files)

---

## 1. Structure, Signals & Sampling Rates

- **Cohort Completeness:** `32 / 32` subjects contain all `9` expected files (`<id>.wav`, `Abdomen_EG.csv`, `Annotations.csv`, `Flow_EG.csv`, `Pulse_EG.csv`, `Snore_EG.csv`, `SpO2_EG.csv`, `Thermistor_EG.csv`, `Thorax_EG.csv`) plus `README.txt`.
- **Verified Rates:** `.wav` audio is **`4,000 Hz`** (`21,995.27–29,273.08 s`, `6.11–8.13 h`). `SpO2_EG.csv` and `Pulse_EG.csv` are **`3.0 Hz`** (`0` missing tokens across all `32` subjects); `Flow_EG.csv` is **`50.0 Hz`**.
- **Synchronization:** Polygraph CSVs and `.wav` share a synchronized full-night timeline (`Polygraph-Audio-Sync` referenced in `README.txt`).

---

## 2. Annotation Taxonomy & Target Mapping

Observed `Annotations.csv` event counts across `N = 32`:
- `Obstructive Apnea`: **`4,713`** (scored on `Nasal Flow`)
- `Hypopnea`: **`3,404`** (scored on `Nasal Flow`)
- `Central Apnea`: **`221`** (scored on `Nasal Flow`)
- `Mixed Apnea`: **`369`** (scored on `Nasal Flow`)
- `No Effort`: **`661`** (scored on `Thorax / Abdomen`)
- `Desaturation`: **`9,139`** (scored on `SpO2` — **MUST NOT** be mapped to respiratory events)
- `Snore`: **`5,950`** (scored on `Snore Pressure` — **MUST NOT** be mapped to respiratory events)

**Eligibility:** **`EXTERNAL_PHYSIOLOGICAL_VALIDATION`** (`3 Hz -> 1 Hz` causal decimation of `SpO2_EG` + `Pulse_EG`, mapping `Obstructive Apnea` + `Hypopnea` [`>= 10 s`] to binary `RESPIRATORY_EVENT` while masking/excluding `Central`/`Mixed` or testing them separately) and **`EXTERNAL_AUDIO_VALIDATION`** (`4 kHz` mono WAV).
