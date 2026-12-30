# Phase 5A External Dataset Gate Decision

**Date:** 2 December 2026  
**Scope:** Readiness of all `5` acquired external cohorts (`APSAA`, `PSG-IPA`, `UCDDB`, `SLPDB`, `OSASUD`)

---

## 1. Per-Dataset Readiness Decisions

| Dataset | Classification | Phase 5B Gate Decision | Conditions / Next Action |
|---|---|---|---|
| **1. APSAA v2.0** (`APSAA.zip`, `N=32`) | `EXTERNAL_PHYSIOLOGICAL_VALIDATION`, `EXTERNAL_AUDIO_VALIDATION` | **READY FOR PHASE 5B READER & ZERO-SHOT EVAL** | Implement streaming `APSAA` reader (`3 Hz -> 1 Hz` causal decimation), map `Obstructive Apnea + Hypopnea` only (never `Desaturation`/`Snore`), and verify timestamp alignment against `.wav`. |
| **2. PSG-IPA** (`psg-ipa-1.0.0.zip`, `N=20`) | `ANNOTATION_ROBUSTNESS` | **READY FOR INTER-SCORER AUDIT** | Build multi-scorer `.txt` + EDF reader (`CC BY 4.0`) to quantify inter-scorer respiratory onset/offset variance. |
| **3. UCDDB** (`raw/ucddb/`, `2/25` local) | `EXPLORATORY_ONLY` | **HOLD FOR FULL COHORT** | Pilot (`ucddb002`, `003`) verified; full `25`-subject acquisition required before external claims. |
| **4. MIT-BIH SLPDB** (`slpdb-1.0.0.zip`, `N=18`) | `COARSE_RESOLUTION_BENCHMARK` | **CONDITIONAL (COARSE `30 s` ONLY)** | Restrict strictly to `SO2`-present records and `30 s` epoch evaluation. |
| **5. OSASUD** (`dataset_OSAS.pickle`, `N=30`) | `DOMAIN_SHIFT_ANALYSIS` | **HOLD PENDING ALLOWLISTED UNPACK** | Execute isolated `pickle.Unpickler.find_class` allowlisted conversion to Parquet before any evaluation. |

**Phase 5B Multimodal Fusion Gate:** **HOLD** until `APSAA v2.0` external physiological (`SpO2 + HR`) zero-shot validation of `P4B-01` completes.
