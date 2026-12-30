# Phase 5D — Fusion Architecture & Dataflow Specification

**Date:** 3 December 2026  
**Implementation:** [`multimodal_fusion.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion.py)  
**Unit & Causality Tests:** [`test_phase5d_multimodal_fusion.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_phase5d_multimodal_fusion.py)

---

## 1. Progressive Candidate Architecture Ladder (Minimal -> Gated)

Starting strictly with low-dimensional late fusion on aligned `1.0 Hz` branch probabilities and strictly `<= 30.0 s` causal QC signals:

| Candidate | Model Family | Input Contract (`1.0 Hz`) | Modality-Missingness Mechanism |
|---|---|---|---|
| **Baseline 1** | `FROZEN_P4B02` (`ZERO_SHOT`) | Raw `SpO2_EG` (`3 Hz -> 1 Hz` `hamming_fir7`, `RF = 120 s`) | Original Phase 4B channel mask |
| **Baseline 2** | `P5D_Phys_Platt_Nested` | Frozen `P4B-02` + outer-train Platt recalibration | Re-fit on outer `T_k` only |
| **Baseline 3** | `P5D_Audio_Nested` (`CausalAudioMelCNN1D`) | `40`-band `4 Hz` causal mel (`53.6k` params, `RF = 60.25 s`) | Outer-train fold normalization & Platt |
| **Candidate A1** | `P5D_Fusion_LogReg_NoQC` | `[z_p, z_a, m_p, m_a, m_p*m_a, z_p*z_a*both]` (`6` dims) | `safe_masked_logits` forces neutral `0.0` when `m=0` |
| **Candidate A2** | `P5D_Fusion_LogReg_QC` | Candidate A1 + `7` `<= 30 s` causal QC signals (`13` dims) | Standardizer/Imputer fit strictly on `T_k` |
| **Candidate B** | `P5D_Fusion_CatBoost` | Same `13`-dim contract (`depth=3`, `l2=10.0`, inner Platt) | Shallow tree interaction splits |
| **Candidate C** | `P5D_Fusion_QualityGate` | Additive positive gate `b + g_p(q)*m_p*z_p + g_a(q)*m_a*z_a` | `g_m = softplus(bias_m + w_m^T q_std) * m_m >= 0` |
| **Candidate D** | `P5D_Fusion_QualityGate_ModDropout` | Candidate C + structured dropout (`15%` audio, `15%` `SpO2`, `10%` QC noise) | Preserves clean fallback when either sensor drops out |

---

## 2. Exact `<= 30.0 s` Quality-Aware Input Contract (`FUSION_QC_COLUMNS`)

To prevent implicit long-tail leakage (`> 30 s` cascaded modulation states audited separately), fusion models ingest only single-stage trailing causal QC features (`<= 30.0 s` finite support):
1. `qc_clip_frac_30s`: Trailing `30 s` fraction of clipped PCM16 samples.
2. `qc_zero_frac_30s`: Trailing `30 s` exact-zero dropout fraction.
3. `qc_silent_frac_30s`: Trailing `30 s` subframes `< 1e-4` normalized RMS.
4. `qc_abrupt_jump_frac_30s`: Trailing `30 s` `|ΔdB| > 12 dB` step rate.
5. `qc_valid_support_frac_30s`: Trailing `30 s` affine-mapped audio validity fraction.
6. `db_30s_iqr_proxy`: Trailing `30 s` quantile dynamic range (`p90 - p10` dB).
7. `spo2_causal_30s_valid_frac`: Trailing `30 s` valid `SpO2_EG` fraction (`1 Hz`).

---

## 3. Nested Dataflow (`T_k` Inner Cross-Fitting -> Untouched `test_k`)

```
Outer Train Patients T_k (23-24 pts)
  ├──► 4-Fold Inner Splits (fit_j, val_j): train CausalAudioMelCNN on fit_j -> predict OOF p_audio_inner on val_j
  ├──► Combine p_audio_inner + Frozen P4B-02 + <=30s QC on T_k (5s stride)
  └──► Fit Fusion Heads (A1..D), Inner Platt Calibration & Hysteresis Thresholds (Max-F1, <=10 FA/hr, <=5 FA/hr)
                                       │
                                       ▼  (Zero Exposure of Outer Test Labels)
Outer Audio CNN trained on T_k ──► Predict test_k (7-8 pts) ──► Apply Frozen Fusion Head + Thresholds ONCE
```
