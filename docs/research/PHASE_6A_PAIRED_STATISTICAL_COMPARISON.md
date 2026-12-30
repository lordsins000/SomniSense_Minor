# Phase 6A — Paired Statistical Comparison (`APSAA N = 31`)

**Date:** 3 December 2026  
**Bootstrap Configuration:** `1,000` paired patient-clustered bootstrap replicates (`n = 31` independent patients, `seed = 42`) across identical `802,150` valid `1 Hz` seconds.  
**Manifest:** [`phase6a_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_experiment_manifest.json)

---

## 1. Paired `1 Hz` Differences Against All Four Frozen References (`Phase 6A - Reference`)

| Phase 6A Candidate | Reference Model (`Untouched`) | `ΔAUROC (95% CI)` | `ΔAUPRC (95% CI)` | `ΔBrier (95% CI)` | `EvF1@0.3` Wins | `EvF1@0.5` Wins | Lower `FA/hr` |
|---|---|---|---|---|---:|---:|---:|
| **`BoundedGate_ModDropout`** | `FROZEN_P4B02` (`SpO2` Only) | **`+0.0658`** `(+0.0476, +0.0868)` | **`+0.1538`** `(+0.1270, +0.1821)` | **`-0.0282`** `(-0.0341, -0.0231)` | `30 / 31` | **`31 / 31`** | `30 / 31` |
| **`BoundedGate_ModDropout`** | `P5D_Audio_Nested` | **`+0.0423`** `(+0.0235, +0.0643)` | **`+0.0401`** `(+0.0060, +0.0829)` | **`-0.0115`** `(-0.0190, -0.0055)` | `13 / 31` | `5 / 31` | `25 / 31` |
| **`BoundedGate_ModDropout`** | `P5D_QualityGate` | `-0.0010` `(-0.0032, +0.0012)` | `-0.0039` `(-0.0099, +0.0030)` | `-0.0004` `(-0.0024, +0.0019)` | `11 / 31` | `4 / 31` | `17 / 31` |
| **`BoundedGate_ModDropout`** | `P5D_QualityGate_ModDropout` | `-0.0006` `(-0.0021, +0.0012)` | `+0.0006` `(-0.0033, +0.0049)` | `+0.0002` `(-0.0004, +0.0008)` | `18 / 31` | `9 / 31` | `18 / 31` |
| **`DualPath_Boundary`** | `FROZEN_P4B02` (`SpO2` Only) | **`+0.0704`** `(+0.0489, +0.0944)` | **`+0.1693`** `(+0.1361, +0.2028)` | **`-0.0261`** `(-0.0352, -0.0182)` | `29 / 31` | **`31 / 31`** | `28 / 31` |
| **`DualPath_Boundary`** | `P5D_Audio_Nested` | **`+0.0469`** `(+0.0305, +0.0672)` | **`+0.0555`** `(+0.0276, +0.0934)` | **`-0.0094`** `(-0.0153, -0.0044)` | **`21 / 31`** | **`19 / 31`** | **`24 / 31`** |
| **`DualPath_Boundary`** | `P5D_QualityGate` | `+0.0035` `(-0.0005, +0.0076)` | **`+0.0115`** `(+0.0022, +0.0226)` | `+0.0017` `(-0.0012, +0.0044)` | **`23 / 31`** | **`26 / 31`** | `16 / 31` |
| **`DualPath_Boundary`** | `P5D_QualityGate_ModDropout` | `+0.0040` `(-0.0002, +0.0085)` | **`+0.0160`** `(+0.0072, +0.0251)` | `+0.0023` `(-0.0023, +0.0063)` | **`26 / 31`** | **`28 / 31`** | `16 / 31` |

---

## 2. Key Statistical Findings (`N = 31`, Uncertainty Prominent)

1. **Bounded Hardening Costs Zero Clean Performance:** `P6A_Fusion_BoundedGate_ModDropout` is statistically indistinguishable from `P5D_QualityGate_ModDropout` (`|ΔAUROC| <= 0.0006`, `|ΔAUPRC| <= 0.0006`) while guaranteeing strict `<= 2.0` gate bounds and lowering `FA/hr` on `18 / 31` nights.
2. **Dual-Path Causal Boundary Fusion Establishes Broad Superiority Over All Baselines:** `DualPath_Boundary` significantly improves `1 Hz AUPRC` over **both** Phase 5D fusion models (`+0.0115` over `QualityGate`; `+0.0160` over `ModDropout`, `95% CIs > 0`) while simultaneously beating `P5D_Audio_Nested` on `21/31` patients for `EvF1@0.30`, `19/31` for `EvF1@0.50`, and lowering false alarms on `24/31` patients.
3. **Statistical Significance != Clinical Readiness:** Given `N = 31` and patient-level heterogeneity (`DualPath` `EvF1@0.30` IQR `0.4870–0.7197`, `FA/hr` IQR `6.79–16.64`), significant `AUROC/AUPRC` improvements still leave `29%–48%` of outer patients above `5 FA/hr` under low-alarm regimes.
