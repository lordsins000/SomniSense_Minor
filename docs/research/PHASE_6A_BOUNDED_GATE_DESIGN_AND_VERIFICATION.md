# Phase 6A — Bounded Quality-Gate Design & Verification

**Date:** 3 December 2026  
**Implementation:** [`multimodal_fusion_phase6a.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion_phase6a.py) (`BoundedQualityGateFusion`, `FittedBoundedQualityGateFusion`, `apply_hard_safety_masks`)  
**Unit & Safety Tests:** [`test_phase6a_fusion_hardening.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_phase6a_fusion_hardening.py)  
**Experiment Manifest:** [`phase6a_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_experiment_manifest.json)

---

## 1. Architectural Redesign Over Phase 5D Softplus Gate

Phase 5D `QualityAwareGatedFusion` computed $g_m(q) = \text{softplus}(b_m + w_m^\top q_{\text{std}}) \cdot m_m$. Under unseen quality stress (`Silence+Clip 8x`, `±inf`), extrapolated `softplus` reached **`ga = 25.2814`** (and `7.4686` even on clean APSAA QC corners).

Phase 6A replaces `softplus` in `BoundedQualityGateFusion` (`17` trainable parameters for `7` `<= 30 s` QC inputs) with bounded sigmoid gating:

$$g_m(q) = g_{\max} \cdot \sigma(\text{bias}_m + W_m^\top \operatorname{clip}(q_{\text{std}}, -6, 6)) \cdot m_{m,\text{eff}}, \quad g_{\max} = 2.0$$

```
SpO2 Logit z_p ──► safe_masked_logits(m_p_eff) ──► * g_p(q) in [0, 2.0] ─┐
                                                                        ├──► + out_bias ──► Valid & Abstain Mask
Audio Logit z_a ─► hard clip/QC mask(m_a_eff) ───► * g_a(q) in [0, 2.0] ┘
```

### Invariant Numerical & Structural Protections
1. **Strict Upper Bound (`0.0 <= g_m <= 2.0`):** `sigmoid` prevents explosion for any finite or extreme adversarial weight/QC input (`1e12`, `-1e12`).
2. **Pre-Fusion Hard Audio Clipping Gate:** `apply_hard_safety_masks` zeroes `audio_mask_effective` whenever `qc_clip_frac_30s >= 0.01` or non-finite.
3. **NaN / ±Inf & Dimensional Guards:** Non-finite QC values map to `0.0`; invalid tensor ranks (`ndim != 1` or wrong column count), non-finite available probabilities, or non-positive/non-finite `qc_std` raise `ValueError`; zero-length inference arrays return typed `(0,)` outputs cleanly.
4. **Explicit Dual-Missing Abstention:** When `m_p_eff == 0` and `m_a_eff == 0`, `predict_safe` outputs `abstain_mask = True`, `valid_pred_mask = False`, and `probs_abstain = NaN` rather than fabricating a risk score.

---

## 2. Clean APSAA Preservation (`N = 31`, `802,150` Valid `1 Hz` Seconds)

| Model | `max_ga` (`Normal`) | `1 Hz AUROC` | `1 Hz AUPRC` | `Brier` | `ECE` | `EvF1@0.30` | `FA/hr` |
|---|---:|---:|---:|---:|---:|---:|---:|
| **`P5D_Fusion_QualityGate_ModDropout`** *(Ref)* | `7.4686` | `0.8510` | `0.6428` | `0.1241` | `0.00701` | `0.6042` | `12.589` |
| **`P6A_Fusion_BoundedGate`** (`g_max=2.0`) | `2.0000` | `0.8520` | `0.6483` | `0.1247` | `0.02179` | `0.6196` | `12.759` |
| **`P6A_Fusion_BoundedGate_ModDropout`** | `2.0000` | `0.8505` | `0.6436` | **`0.1243`** | **`0.00880`** | `0.6061` | **`12.297`** |

Bounding the gate preserves statistical equivalence cleanly against frozen `P5D_ModDropout` (`ΔAUROC = -0.0006 [-0.0021, +0.0012]`, `ΔAUPRC = +0.0006 [-0.0033, +0.0049]`) while eliminating all clean-night and stress-night gate amplification spikes (`old max_ga 7.47–26.09 -> 2.0000`).
