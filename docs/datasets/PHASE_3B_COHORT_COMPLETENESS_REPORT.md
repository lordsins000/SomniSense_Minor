# Phase 3B Cohort Completeness Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Cohort:** `ScienceDB 10.57760/sciencedb.19070` (`V5`, `N = 50` patients)  
**Privacy:** Pseudonymized IDs (`ADV_SDB_0001`–`ADV_SDB_0050`) only; raw-to-pseudonym mapping (`sdb19070_pseudonym_map_PRIVATE.json`) stored exclusively under `I:\SOMNISENSE_ADVANCED_DATA\manifests\` outside Git. Zero real calendar dates included.

---

## 1. Cohort-Level Modality Availability Summary (`N = 50` Patients)

| Modality / Annotation | Available Patients | Coverage | Notes |
|---|---:|---:|---|
| **$\text{SpO}_2$ (`1 Hz` CSV)** | `50 / 50` | `100%` | Duration `6.05–11.23 h` (median `8.75 h`) |
| **Heart Rate (`1 Hz` CSV)** | `50 / 50` | `100%` | `1,624,650` total rows |
| **Sleep Structure (`30 s` CSV)** | `50 / 50` | `100%` | `58,503` epochs (`29` empty `''`) |
| **Respiratory Events (`JSON`)** | `50 / 50` | `100%` | `13,455` events (`8,916` `hypo`, `4,539` `osa`; `0` `csa`/`msa`) |
| **Smartphone Audio (`8 kHz` mono WAV)** | `48 / 50` | `96%` | Missing in `ADV_SDB_0011`, `ADV_SDB_0017` |
| **Digital Recorder Audio (`8 kHz` mono WAV)** | `45 / 50` | `90%` | Missing in `ADV_SDB_0012`, `ADV_SDB_0022`–`0025`; split `_1.._6` chunks |
| **Dual Audio (`Smartphone + Recorder`)** | `43 / 50` | `86%` | Full dual-device acoustic coverage |
| **Airflow (`Flow_DR` CSV)** | `34 / 50` | `68%` | Missing in `16` patients (`36/50` in paper vs. `34/50` in V5) |
| **Malformed Metadata Files** | `0 / 380` | `0%` | Zero unparseable JSONs, CSVs, or WAV headers |

---

## 2. Pseudonymized 50-Patient Completeness Matrix

| Pseudonym ID | Phone WAVs | Recorder WAVs | Airflow (`Flow_DR`) | $\text{SpO}_2$ / HR / Sleep / Events | $\text{SpO}_2$ Dur (h) | Phone Dur (h) | Recorder Dur (h) | Events | Malformed |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `ADV_SDB_0001` | 1 | 2 | No | Yes | 9.77 | 6.18 | 7.67 | 86 | 0 |
| `ADV_SDB_0002` | 1 | 2 | No | Yes | 9.99 | 5.92 | 10.62 | 574 | 0 |
| `ADV_SDB_0003` | 1 | 1 | No | Yes | 8.70 | 6.18 | 9.32 | 229 | 0 |
| `ADV_SDB_0004` | 1 | 2 | No | Yes | 8.48 | 5.92 | 10.69 | 38 | 0 |
| `ADV_SDB_0005` | 1 | 2 | No | Yes | 9.74 | 6.18 | 11.50 | 435 | 0 |
| `ADV_SDB_0006` | 1 | 2 | No | Yes | 8.41 | 6.18 | 10.52 | 280 | 0 |
| `ADV_SDB_0007` | 1 | 2 | No | Yes | 6.96 | 10.49 | 10.48 | 58 | 0 |
| `ADV_SDB_0008` | 1 | 2 | No | Yes | 11.23 | 11.50 | 11.50 | 319 | 0 |
| `ADV_SDB_0009` | 1 | 2 | No | Yes | 10.84 | 10.86 | 10.85 | 306 | 0 |
| `ADV_SDB_0010` | 1 | 2 | No | Yes | 8.38 | 11.33 | 11.32 | 227 | 0 |
| `ADV_SDB_0011` | 0 | 2 | Yes | Yes | 7.80 | 0.00 | 10.22 | 209 | 0 |
| `ADV_SDB_0012` | 1 | 0 | No | Yes | 9.30 | 10.44 | 0.00 | 89 | 0 |
| `ADV_SDB_0013` | 1 | 2 | Yes | Yes | 8.67 | 10.32 | 10.31 | 165 | 0 |
| `ADV_SDB_0014` | 1 | 2 | Yes | Yes | 9.65 | 11.23 | 11.22 | 220 | 0 |
| `ADV_SDB_0015` | 1 | 2 | Yes | Yes | 6.85 | 11.36 | 11.35 | 203 | 0 |
| `ADV_SDB_0016` | 1 | 2 | Yes | Yes | 10.04 | 10.53 | 10.52 | 122 | 0 |
| `ADV_SDB_0017` | 0 | 2 | Yes | Yes | 7.66 | 0.00 | 11.82 | 322 | 0 |
| `ADV_SDB_0018` | 1 | 2 | Yes | Yes | 9.68 | 17.43 | 11.67 | 155 | 0 |
| `ADV_SDB_0019` | 1 | 3 | Yes | Yes | 8.96 | 10.61 | 10.60 | 303 | 0 |
| `ADV_SDB_0020` | 1 | 2 | Yes | Yes | 6.05 | 10.34 | 10.34 | 503 | 0 |
| `ADV_SDB_0021` | 1 | 2 | No | Yes | 10.91 | 6.18 | 15.93 | 165 | 0 |
| `ADV_SDB_0022` | 1 | 0 | No | Yes | 10.09 | 6.18 | 0.00 | 221 | 0 |
| `ADV_SDB_0023` | 1 | 0 | No | Yes | 8.31 | 6.18 | 0.00 | 314 | 0 |
| `ADV_SDB_0024` | 1 | 0 | No | Yes | 7.51 | 6.18 | 0.00 | 221 | 0 |
| `ADV_SDB_0025` | 1 | 0 | No | Yes | 11.03 | 6.18 | 0.00 | 203 | 0 |
| `ADV_SDB_0026` | 1 | 2 | Yes | Yes | 11.14 | 11.57 | 11.56 | 481 | 0 |
| `ADV_SDB_0027` | 1 | 2 | Yes | Yes | 8.01 | 10.45 | 10.45 | 455 | 0 |
| `ADV_SDB_0028` | 1 | 2 | Yes | Yes | 8.64 | 10.23 | 10.23 | 184 | 0 |
| `ADV_SDB_0029` | 1 | 2 | Yes | Yes | 8.52 | 10.11 | 10.10 | 81 | 0 |
| `ADV_SDB_0030` | 1 | 2 | Yes | Yes | 8.53 | 13.48 | 13.47 | 419 | 0 |
| `ADV_SDB_0031` | 1 | 2 | Yes | Yes | 9.03 | 12.77 | 12.77 | 122 | 0 |
| `ADV_SDB_0032` | 1 | 2 | Yes | Yes | 8.80 | 9.76 | 9.76 | 104 | 0 |
| `ADV_SDB_0033` | 1 | 2 | Yes | Yes | 9.29 | 10.88 | 10.87 | 341 | 0 |
| `ADV_SDB_0034` | 1 | 2 | Yes | Yes | 7.06 | 10.67 | 11.27 | 270 | 0 |
| `ADV_SDB_0035` | 1 | 2 | Yes | Yes | 10.55 | 11.28 | 10.66 | 455 | 0 |
| `ADV_SDB_0036` | 1 | 2 | Yes | Yes | 10.06 | 10.75 | 10.75 | 136 | 0 |
| `ADV_SDB_0037` | 1 | 2 | Yes | Yes | 10.23 | 11.72 | 11.72 | 397 | 0 |
| `ADV_SDB_0038` | 1 | 2 | Yes | Yes | 9.08 | 15.43 | 15.42 | 381 | 0 |
| `ADV_SDB_0039` | 1 | 2 | Yes | Yes | 8.49 | 11.25 | 11.23 | 403 | 0 |
| `ADV_SDB_0040` | 1 | 2 | Yes | Yes | 9.38 | 10.55 | 10.54 | 198 | 0 |
| `ADV_SDB_0041` | 1 | 2 | Yes | Yes | 7.57 | 9.90 | 9.90 | 260 | 0 |
| `ADV_SDB_0042` | 1 | 2 | Yes | Yes | 7.29 | 14.21 | 14.21 | 342 | 0 |
| `ADV_SDB_0043` | 1 | 2 | Yes | Yes | 9.27 | 10.57 | 10.56 | 55 | 0 |
| `ADV_SDB_0044` | 1 | 2 | Yes | Yes | 9.76 | 10.79 | 10.77 | 221 | 0 |
| `ADV_SDB_0045` | 1 | 2 | Yes | Yes | 10.61 | 11.21 | 11.20 | 429 | 0 |
| `ADV_SDB_0046` | 1 | 2 | Yes | Yes | 7.30 | 11.14 | 11.14 | 277 | 0 |
| `ADV_SDB_0047` | 1 | 2 | Yes | Yes | 7.55 | 10.10 | 10.09 | 231 | 0 |
| `ADV_SDB_0048` | 1 | 2 | Yes | Yes | 6.61 | 9.88 | 9.87 | 397 | 0 |
| `ADV_SDB_0049` | 1 | 6 | Yes | Yes | 7.59 | 10.52 | 10.51 | 317 | 0 |
| `ADV_SDB_0050` | 1 | 6 | Yes | Yes | 7.61 | 10.86 | 10.85 | 532 | 0 |
