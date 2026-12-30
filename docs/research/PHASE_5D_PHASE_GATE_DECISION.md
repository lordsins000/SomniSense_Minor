# Phase 5D Gate Decision — Strictly Causal Multimodal Fusion (`APSAA N = 31`)

**Date:** 3 December 2026  
**Compliance Statement:** Zero clinical-readiness or early-warning claims. Retrospective-causal synchronization contract (`Contract A`) applies; live streaming self-calibration (`Contract B`) is deferred. All prior frozen Phase 4A/4B/5B-01/5B-02/5C outputs, `APSAA.zip`, `ScienceDB_19070.zip`, and `dataset_OSAS.pickle` remain untouched.  
**Authoritative Manifests:** [`phase5d_multimodal_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_multimodal_manifest.json), [`phase5d_nested_splits.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_nested_splits.json), [`phase5d_robustness_and_alarm_budget.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_robustness_and_alarm_budget.json)

---

## 1. Phase 5D Completion Checklist (Criteria 1–12)

| Criterion | Verdict | Verified Basis |
|---|---|---|
| **1–2. Nested Patient Splits & Matched Grid** | **PASS** | Strict `4 × 4` nested CV (`N = 31`, `ADV_APSAA_0019` excluded); `0` outer/inner overlap (`verify_nested_folds_disjoint`); `0` `P4B-02` coverage gaps or label mismatches across `802,150` seconds (`7,812` events). |
| **3. Causal Sync & Effective RF Audit** | **PASS WITH CLARIFICATION** | Documented `Contract A` vs `Contract B`; audited `mod_apnea_pow_30s` cascaded RF (`89.50 s`, peak `0.0223 Hz`); excluded cascaded >`30 s` features from fusion (`FUSION_QC_COLUMNS <= 30.0 s`); verified end-to-end multimodal `0.0 s` future-mutation invariance. |
| **4–5. Frozen Preservation & Paired Comparison** | **PASS** | Paired `1,000`-draw patient bootstrap proves `P5D_Fusion_QualityGate` (`AUROC = 0.8515`, `AUPRC = 0.6477`, `Brier = 0.1247`) significantly beats **both** `FROZEN_P4B02` (`ΔAUROC = +0.0668`, `ΔAUPRC = +0.1577`; `30/31` patient wins) and `P5D_Audio_Nested` (`ΔAUROC = +0.0434`, `ΔAUPRC = +0.0440`, `23/31` lower FA). `ModDropout` cuts `ECE` to `0.00701`. |
| **6–7. Alarm Budgets & Patient Heterogeneity** | **PARTIAL / RESEARCH PROGRESS** | Under `fa_le_5` inner selection, fusion preserves **`3.5x–4.7x` higher sensitivity** (`0.3639–0.4834`) than `SpO2`-only (`0.1030`), reaching `4.147 FA/hr` (`CatBoost`) and `5.350 FA/hr` (`ModDropout`), yet ~`35%–52%` of patients still exceed `5 FA/hr` (`No` clinical alarm readiness claimed). |
| **8. Degradation & Missing-Modality Robustness** | **PASS WITH EXPOSED VULNERABILITY** | `QualityGate_ModDropout` safely falls back under `Audio_Missing` (`AUROC 0.7817`, `ga = 0.0`) and `Reduced_SpO2_50%` (`0.8254`, `EvF1 0.6109`) where `LogReg_QC` collapses (`0.5255`), **but exposed an unbounded-`softplus` gate spike (`ga = 8.261`, `AUROC 0.5605`) under severe `8x` unseen clipping**. |
| **9–12. Tests, Reviews & Integrity** | **PASS** | `51 passed` pytest suite (`5` Phase 5D tests), independent code review (`PASS WITH NOTES`; `±inf`/shape QC guards fixed & re-tested), security review (`SECURED`), zero `F:`, zero commits/remotes, untouched archives verified. |

---

## 2. Final Phase 5D Verdict & Next Research Milestone

**Phase 5D Decision:** **PASS WITH CONDITIONS — VALIDATED MULTIMODAL SYNERGY INSIDE `APSAA v2.0` (`N = 31`), HOLD ON CLINICAL DEPLOYMENT & CROSS-COHORT GENERALIZATION**

### Required Conditions & Exact Next Research Milestone
Do **not** claim clinical alarm readiness or cross-cohort generalization yet. Execute **Phase 6A — Bounded-Gate Hardening, Per-Patient Operating-Point Calibration & External Cross-Cohort Acoustic/Multimodal Adaptation**:
1. **Fix the Stress-Exposed Gate Defect:** Replace unbounded `softplus` gate output with sigmoid-bounded positive weighting (`g_m <= 2.0`) plus explicit hard audio-masking when `qc_clip_frac_30s >= 0.01`, re-verifying against `Silence+Clip` degradation.
2. **Preserve Audio Edge Localization Inside Fusion:** Combine `P4B-02` + `Audio` via causal temporal logit smoothing / boundary-preserving dual-branch architecture so fusion keeps **`EvF1@0.50 >= 0.51`** (Audio level) while maintaining **`<= 5–10 FA/hr`**.
3. **Bridge Cross-Cohort Shift:** Develop device-invariant/SNR-normalized causal audio representations before cross-testing fusion models on `ScienceDB 19070` (`5.4 dB` room SNR) and `OSASUD` (`N = 30`, stroke-unit stress test).
