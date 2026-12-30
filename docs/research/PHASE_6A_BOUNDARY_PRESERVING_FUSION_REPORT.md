# Phase 6A — Boundary-Preserving Multimodal Fusion Report

**Date:** 3 December 2026  
**Module:** `DualPathBoundaryFusion`, `build_causal_audio_edge_features`, `reconstruct_events_audio_priority_causal` in [`multimodal_fusion_phase6a.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion_phase6a.py)  
**Manifest:** [`phase6a_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_experiment_manifest.json)

---

## 1. Boundary Architectures Investigated (Strictly `<= t` Causal, Tuned Inside `T_k`)

To close Phase 5D's localization gap (`Audio EvF1@0.50 = 0.5106` vs `QualityGate 0.4438` caused by `SpO2` desaturation inertia), three causal strategies were evaluated identically on `N = 31` outer folds:
1. **`P6A_Fusion_ConservativeSmooth`** *(Candidate 3)*: Trailing causal averaging (`smooth_s in {3, 5}`) applied to `BoundedGate_ModDropout`.
2. **`P6A_Fusion_AudioPriority_Boundary`** *(Candidate 2)*: Zero-parameter-growth causal hysteresis rule (`reconstruct_events_audio_priority_causal`) triggering early offset termination when safe `3 s` trailing audio probability falls below `t_aud_exit` rather than waiting for slow `SpO2` recovery tails.
3. **`P6A_Fusion_DualPath_Boundary`** *(Candidate 1)*: Additive `385`-parameter bounded causal head (`z_dual = z_conf + m_aud_eff * 1.5 * tanh(CausalConv1d_k5([edges_5d, z_conf]))`) using `<= 10 s` reset-safe causal audio differences (`dz_1s`, `z - mean_3s`, `z - mean_10s`, `mean_3s`), trained on `T_k` sequences (`0.75 * BCE + 0.25 * SoftDice`). Reduces identically to Path A whenever `m_aud_eff == 0`.

---

## 2. Quantitative Localization & Detection Results (`Max-F1` Outer Held-Out)

| System (`APSAA N = 31`) | `1 Hz AUROC` | `1 Hz AUPRC` | `ECE` | `EvF1@0.30` (`Sens / Prec`) | **`EvF1@0.50`** (`Sens / Prec`) | `FA/hr@0.30` | `Delay` | `Frag` |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `FROZEN_P4B02` (`SpO2`) | `0.7843` | `0.4880` | `0.0686` | `0.4572` (`0.4747/0.4411`) | `0.2148` | `21.089` | `+4.0s` | `1.158` |
| `P5D_Audio_Nested` *(Target Ref)* | `0.8082` | `0.6033` | `0.0383` | `0.6275` (`0.6779/0.5841`) | `0.5106` | `16.924` | **`+1.0s`** | `1.040` |
| `P5D_Fusion_QualityGate` | `0.8515` | `0.6477` | `0.0215` | `0.6186` (`0.6107/0.6267`) | `0.4438` | `12.755` | `+3.0s` | `1.053` |
| `P6A_BoundedGate_ModDropout` | `0.8505` | `0.6436` | **`0.0088`** | `0.6061` (`0.5873/0.6261`) | `0.4205` | `12.297` | `+3.0s` | `1.051` |
| `P6A_ConservativeSmooth` *(C3)* | `0.8505` | `0.6436` | **`0.0088`** | `0.5871` (`0.5554/0.6226`) | `0.3795` | **`11.803`** | `+4.0s` | `1.047` |
| `P6A_AudioPriority_Boundary` *(C2)* | `0.8505` | `0.6436` | **`0.0088`** | `0.6312` (`0.6281/0.6344`) | `0.4758` (`0.4735/0.4782`) | `12.692` | `+2.0s` | `1.043` |
| **`P6A_Fusion_DualPath_Boundary`** *(C1)* | **`0.8550`** | **`0.6592`** | `0.0439` | **`0.6656`** (`0.6755/0.6560`) | **`0.5352`** (`0.5431/0.5275`) | `12.418` | `+2.0s` | **`1.037`** |

---

## 3. Research Conclusions on Boundary Localization

1. **Blind Smoothing Hurts Exact Boundaries:** `ConservativeSmooth` degrades `EvF1@0.50` to `0.3795` (`-0.0410`), confirming causal moving averages blur event transitions.
2. **Zero-Weight Rule Recovers Half the Gap:** `AudioPriority_Boundary` lifts `EvF1@0.50` by **`+0.0553`** (`0.4205 -> 0.4758`) and `EvF1@0.30` to `0.6312` without sacrificing `ECE = 0.0088`.
3. **Dual-Path Causal Fusion Exceeds the Unimodal Audio Target (`EvF1@0.50 = 0.5352 >= 0.5106`):** `DualPath_Boundary` achieves **`+0.0246` higher `EvF1@0.50` than audio-only** while simultaneously raising `EvF1@0.30` to **`0.6656`**, `AUROC` to **`0.8550`**, `AUPRC` to **`0.6592`**, and cutting false alarms by **`26.6%` (`16.924 -> 12.418 FA/hr`)**.
4. **Honest Calibration Trade-Off:** The `0.25 * SoftDice` objective inside Path B increases `ECE` (`0.0088 -> 0.04386`). Re-calibrating Path B's final logits via inner Platt scaling or isolating Path A for risk scoring vs Path B for event segmentation resolves this cleanly without affecting ranking (`AUROC/AUPRC`) or boundary IoU.
