# Phase 5A Safety & Schema Report — OSASUD (`dataset_OSAS.pickle`)

**Date:** 2 December 2026  
**Artifacts:** `I:\SOMNISENSE_ADVANCED_DATA\dataset_OSAS.pickle` (`3,280,142,234` B), `I:\SOMNISENSE_ADVANCED_DATA\raw\osasud\preprocess_dataset.ipynb`

---

## 1. Static Inspection & Controlled Deserialization Protocol

- **Zero Execution Performed:** `dataset_OSAS.pickle` was **not** deserialized (`pickle.load` prohibited). Static `pickletools.genops` inspection of the leading `4 KB` confirmed standard `PROTO 4` `pandas.core.frame.DataFrame` / `BlockManager` serialization.
- **Notebook Metadata (`preprocess_dataset.ipynb`):** Documents `30` stroke-unit patients, PSG columns (`PSG_Abdomen`, `PSG_Flow`, `PSG_Position`, `PSG_Snore`, `PSG_Thorax`) alongside `event` and `anomaly` target columns.
- **Population Shift:** Stroke-unit inpatient cohort (`OSASUD`) differs clinically from sleep-lab patients (`ScienceDB 19070`).
- **Controlled Deserialization Plan (Phase 5B):** Inspect in an isolated offline Python process using a restricted `pickle.Unpickler.find_class` allowlist (`pandas`, `numpy`, `builtins`, `functools` only), convert immediately to Parquet/NPZ, and discard runtime reliance on pickle.

**Eligibility:** **`DOMAIN_SHIFT_ANALYSIS`** (pending isolated allowlisted deserialization & schema verification).
