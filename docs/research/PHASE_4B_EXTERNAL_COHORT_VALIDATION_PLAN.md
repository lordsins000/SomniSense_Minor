# Phase 4B External Cohort Validation & Harmonization Plan

**Date:** 2 December 2026  
**Policy:** Keep every cohort's evaluation **strictly distinct** (zero blind concatenation; zero external-validation claims until source signals, timestamps, and scoring rules are audited and harmonized). No new downloads required.

---

## 1. Acquired External Cohorts Inventory (`I:\SOMNISENSE_ADVANCED_DATA\`)

| Cohort | Local Artifact | Observed Structure / Size | Signals & Annotations Observed | Key Harmonization & Risk Notes |
|---|---|---|---|---|
| **APSAA v2.0** | `APSAA.zip` (`3,927.43 MB`, `290` files) | `32` subject folders (`.wav` + `8` `.csv` each) + `README.txt` | Synchronized `.wav`, `SpO2_EG.csv`, `Pulse_EG.csv`, `Flow_EG.csv`, `Thermistor_EG.csv`, `Abdomen_EG.csv`, `Snore_EG.csv`, `Annotations.csv` (`Event_Name`: `Snore`, `Desaturation`, etc.) | **Verify sampling rate** of `Signal`-only CSVs against `.wav`/duration; `Annotations.csv` uses `Desaturation`/`Snore` rather than `19070` `HYPO`/`OSA` AASM Rule 1A labels — **label-taxonomy shift**. |
| **OSASUD** | `dataset_OSAS.pickle` | Stroke-unit clinical cohort (`N = 30` per Phase 1/2 register) | Physiological + clinical OSA labels (not yet deserialized; requires isolated schema inspection) | **Clinical population shift** (stroke-unit patients vs `19070` sleep-lab cohort); inspect safely without leaking into `19070` training. |
| **PSG-IPA** | `psg-ipa-1.0.0.zip` (`2,250.88 MB`, `1,026` files) | `520` `.edf`, `503` `.txt`, `2` `.xml` | Multi-scorer EEG arousal + respiratory annotations | Ideal for **inter-scorer agreement** sensitivity rather than raw wearable `SpO2+HR` parity; verify channel names and EDF headers first. |
| **UCDDB** | Existing pilot (`N = 25` cohort, `2` pilot subjects audited in Phase 2) | PhysioNet EDF + scoring files | Full PSG signals + `respevt` annotations | Verify `SpO2` / `HR` availability, sampling rates (`1–128 Hz`), and AASM/R&K scoring-rule differences (`1990s–2000s` rules). |
| **MIT-BIH PSG** | `slpdb-1.0.0.zip` (`663.08 MB`, `115` files) | `18` WFDB `.hea`/`.dat`/`.ecg`/`.st` (`1990` cohort) | `250 Hz` `ECG`, `BP`, `EEG (C3-O1)`, `Resp (nasal/abdomen)`, `SV`, `SO2` | Legacy `1990` cohort with `SO2` calibration/averaging differences and `.st` epoch-level apnea tags (`30 s` resolution); useful for coarse robustness only. |

---

## 2. Staged Cohort Audit Protocol (Before Any External Metric Claims)

1. **Read-Only Metadata & Schema Audit:** Build dedicated streaming readers per cohort (`APSAA`, `PSG-IPA`, `UCDDB`, `SLPDB`) verifying exact `Hz`, missing-value tokens, timestamp alignment, and label taxonomies.
2. **Label-Harmonization Mapping:** Explicitly document where external labels (`APSAA` `Desaturation`, `SLPDB` `30 s` `.st`, `OSASUD` stroke-unit labels) diverge from `ScienceDB 19070` `OSA`/`HYPO` Rule 1A targets.
3. **Zero-Shot & Fine-Tuned Distinct Reporting:** Report `19070 -> Cohort X` zero-shot performance separately per cohort alongside calibration drift (`Brier` / `LogLoss`) and `FA/hr`.
