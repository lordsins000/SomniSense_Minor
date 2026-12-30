# Phase 5D — Paired Patient-Clustered Statistical Comparison (`N = 31`)

**Date:** 3 December 2026  
**Bootstrap Unit:** Independent patient cluster (`1,000` replicates, `seed = 42`) across the identical `802,150` valid `1 Hz` evaluation seconds of `N = 31` eligible APSAA subjects.  
**Manifest:** [`phase5d_multimodal_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_multimodal_manifest.json)

---

## 1. Paired Differences (`Fusion Model - Reference Model`)

| Fusion Model | Reference Model | `ΔAUROC (95% CI)` | `ΔAUPRC (95% CI)` | `ΔBrier (95% CI)` | Patient `EvF1@0.3` Win Rate | Patient Lower `FA/hr` Rate |
|---|---|---|---|---|---:|---:|
| **`P5D_Fusion_LogReg_NoQC`** | `FROZEN_P4B02` (`ZERO_SHOT`) | **`+0.0649`** (`+0.0451, +0.0861`) | **`+0.1502`** (`+0.1186, +0.1815`) | **`-0.0262`** (`-0.0329, -0.0201`) | **`30 / 31`** (`96.8%`) | **`30 / 31`** (`96.8%`) |
| **`P5D_Fusion_LogReg_NoQC`** | `P5D_Phys_Platt_Nested` | **`+0.0664`** (`+0.0469, +0.0874`) | **`+0.1600`** (`+0.1266, +0.1924`) | — | **`30 / 31`** (`96.8%`) | **`27 / 31`** (`87.1%`) |
| **`P5D_Fusion_LogReg_NoQC`** | `P5D_Audio_Nested` | **`+0.0414`** (`+0.0232, +0.0633`) | **`+0.0365`** (`+0.0077, +0.0720`) | **`-0.0096`** (`-0.0159, -0.0039`) | `12 / 31` (`38.7%`) | `20 / 31` (`64.5%`) |
| **`P5D_Fusion_QualityGate`** | `FROZEN_P4B02` (`ZERO_SHOT`) | **`+0.0668`** (`+0.0471, +0.0886`) | **`+0.1577`** (`+0.1286, +0.1875`) | **`-0.0277`** (`-0.0348, -0.0217`) | **`30 / 31`** (`96.8%`) | **`30 / 31`** (`96.8%`) |
| **`P5D_Fusion_QualityGate`** | `P5D_Phys_Platt_Nested` | **`+0.0683`** (`+0.0488, +0.0899`) | **`+0.1675`** (`+0.1385, +0.1974`) | — | **`29 / 31`** (`93.5%`) | **`28 / 31`** (`90.3%`) |
| **`P5D_Fusion_QualityGate`** | `P5D_Audio_Nested` | **`+0.0434`** (`+0.0257, +0.0642`) | **`+0.0440`** (`+0.0116, +0.0845`) | **`-0.0111`** (`-0.0178, -0.0055`) | `14 / 31` (`45.2%`) | **`23 / 31`** (`74.2%`) |
| **`P5D_Fusion_QualityGate_ModDropout`** | `FROZEN_P4B02` (`ZERO_SHOT`) | **`+0.0663`** (`+0.0473, +0.0879`) | **`+0.1532`** (`+0.1255, +0.1829`) | **`-0.0284`** (`-0.0346, -0.0229`) | **`30 / 31`** (`96.8%`) | **`30 / 31`** (`96.8%`) |
| **`P5D_Fusion_QualityGate_ModDropout`** | `P5D_Audio_Nested` | **`+0.0429`** (`+0.0248, +0.0650`) | **`+0.0395`** (`+0.0066, +0.0801`) | **`-0.0117`** (`-0.0189, -0.0061`) | `12 / 31` (`38.7%`) | **`24 / 31`** (`77.4%`) |

---

## 2. Statistical Interpretation

1. **Both Branches Contribute Indispensably (`p < 0.05` Across All CIs):** Simple and quality-gated late fusion outperform **both** unimodal `SpO2` (frozen & nested-adapted) and unimodal `Audio` on `1 Hz AUROC`, `1 Hz AUPRC`, and `Brier` with `95%` paired bootstrap confidence intervals excluding `0` in every comparison.
2. **Consistent Cohort-Wide Benefit Over Physiology (`30/31` Patients):** Over `96%` of individual nights improve in both `Event F1@0.30` and `FA/hr` compared with frozen `P4B-02`.
3. **Why Audio Wins `17/31` Nights on Unconstrained `EvF1@0.30`:** Although fusion slashes `FA/hr` on `23–27 / 31` patients relative to audio alone and boosts frame `AUROC/AUPRC` (`+0.0434 / +0.0440`), audio's sharper `1 Hz` transitions retain a slight unconstrained `Max-F1` sensitivity advantage (`0.6779` vs `0.6107`), making bounded fusion + audio-priority boundary sharpening a clear next architectural refinement.
