# Phase 6A — Causality, Receptive-Field & Synchronization Report

**Date:** 3 December 2026  
**Code Verified:** [`multimodal_fusion_phase6a.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion_phase6a.py), [`cross_cohort_audio.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/cross_cohort_audio.py)  
**Test Suite:** [`test_phase6a_fusion_hardening.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_phase6a_fusion_hardening.py)

---

## 1. Preserved Dual Synchronization Contracts

Phase 6A preserves strict separation between offline causal evaluation and live real-time clocking:

| Contract | Definition | Phase 6A Usage | Status / Boundary |
|---|---|---|---|
| **Contract A — Retrospective-Causal** | Whole-night `APSAA` offline affine clock map `(slope, intercept_s)` (`12` segments per recording) paired with strictly `0.0 s`-lookahead causal DSP (`30 s` STFT/QC, `60.25 s` mel-CNN, `120 s` `SpO2`-CNN) and strictly causal fusion (`<= t`). | **Primary `APSAA v2.0` (`N = 31`) Benchmark** (`BoundedGate`, `AudioPriority`, `DualPath_Boundary`) | Validated retrospective research benchmark (`ADV_APSAA_0019` excluded); not a live streaming claim. |
| **Contract B — Streaming-Compatible** | Parameters pre-fitted or computed exclusively over `[0, t]` past samples (`0` future frames/stats). | **Task E Streaming Audio Normalization** (`600 s` causal trailing robust scaling `[t - 600 s, t]` evaluated on `ScienceDB`) | Acoustic relative normalization verified `0.0 s`-future-invariant (`test_cross_cohort_causal_trailing_normalization_and_unlabeled_scaler`); real-time `WAV<->PSG` streaming drift estimation remains deferred to future work. |

---

## 2. Causality Guarantees Verified Across Phase 6A Additions

1. **`BoundedQualityGateFusion` & `apply_hard_safety_masks`:** Operates point-wise on `t` using strictly `<= 30.0 s` causal single-stage `FUSION_QC_COLUMNS`; no future normalization statistics or non-causal smoothing.
2. **`build_causal_audio_edge_features` & `DualPathBoundaryFusion`:** Edge features (`dz_1s`, `z - mean_3s`, `z - mean_10s`, `mean_3s`) reset cleanly across `audio_mask_effective == 0` boundaries (`10.0 s` max lookback), followed by left-padded `CausalConv1d(k = 5, pad = 4)` (`14.0 s` cumulative causal edge support, **`0.0 s` future lookahead**). Verified end-to-end against simultaneous `PCM16` + `SpO2` mutations after `t = 60 s` (`atol = 1e-6`).
3. **`reconstruct_events_audio_priority_causal`:** Terminates events solely from `[t - 2 s, t]` safe audio confidence and current multimodal confidence (`0.0 s` lookahead; never pulls event onsets backward using future audio).
4. **No Patient Leakage:** Strict `4 × 4` patient-grouped outer/inner disjointness from [`phase5d_nested_splits.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_nested_splits.json) enforced via `verify_nested_folds_disjoint`; zero test respiratory labels touched in any training, normalization, threshold selection, or ScienceDB adaptation step.
