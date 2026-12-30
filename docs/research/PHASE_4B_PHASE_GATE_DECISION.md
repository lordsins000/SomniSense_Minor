# Phase 4B Phase Gate Decision — Causal Physiological Temporal Modeling

**Date:** 2 December 2026  
**Scope:** Causal `1 Hz` temporal models (`P4B-01`–`P4B-05`) on `ScienceDB 19070 V5` (`N = 50`)

---

## 1. Modality-Specific Phase-Gate Decisions

| Track | Decision | Evidence & Conditions |
|---|---|---|
| **A. Causal Wearable-Like Physiological Detection (`SpO2 + HR`, `P4B-01`)** | **PASS (RECOMMENDED REFERENCE)** | `CausalCNN1D` (`117,505` params, `0.0 s` lookahead, `18.67 ms` GPU / `101.78 ms` CPU per night) reaches `Event F1@0.3 = 0.5958` (`+0.0908` vs `P4A-01_CatBoost`) and cuts `FA/hr` by `44.2%` (`15.988 -> 8.915 FA/hr`). |
| **B. Causal `SpO2 + HR + Flow_DR` PSG-Rich Ablation (`P4B-03`, `N = 34`)** | **PASS (BENCHMARK COMPLETE)** | `1 Hz` causal 2-tap `Flow_DR` achieves `1 Hz AUROC = 0.8673`, `AUPRC = 0.6436`, `Event F1@0.3 = 0.7017`, `Event F1@0.5 = 0.6060` (`+0.1433` paired `ΔEvent-F1` over matched `SpO2+HR`). |
| **C. External Cohort Validation (`APSAA`, `OSASUD`, `PSG-IPA`, `UCDDB`, `SLPDB`)** | **HOLD (AUDIT REQUIRED NEXT)** | Zero external claims permitted until dedicated cohort readers, label taxonomies (`Desaturation`/`Snore` vs `OSA`/`HYPO`), and sampling-rate audits complete in Phase 5A. |
| **D. Multimodal Audio–Physiology Fusion** | **HOLD (CONDITIONAL PHASE 5B)** | Deferred to coarse-horizon (`>= 30–60 s`) / MIL designs on Phase 3E `METADATA_ANCHORED` subjects + synchronized `APSAA v2.0` after external physiological validation. |
| **E. Clinical Deployment / Early-Warning Claims** | **BLOCKED (RESEARCH ONLY)** | Prior `19070` exposure in Basic, `N = 50` single-cohort bounds, `0` `CSA`/`MSA` labels, and real-time-at-`t` (non-early-warning) contract forbid clinical claims. |
