# Phase 6A — Audio Clipping & Quality Safety Verification Report

**Date:** 3 December 2026  
**Robustness Manifest:** [`phase6a_robustness_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_robustness_manifest.json)  
**Safety Helper:** `apply_hard_safety_masks` in [`multimodal_fusion_phase6a.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion_phase6a.py)

---

## 1. Hard Audio Safety Condition (`qc_clip_frac_30s >= 0.01`)

When `qc_clip_frac_30s >= 0.01` (or when `qc_clip_frac_30s` is non-finite), `apply_hard_safety_masks` forces `audio_mask_effective = 0.0`:
1. `safe_masked_logits` enforces `z_aud = 0.0` (invariant to arbitrary corrupted `p_audio` in `[0, 1]` or `NaN` when masked).
2. `BoundedQualityGateFusion` enforces `gate_audio = g_a * 0.0 = 0.0`.
3. `SpO2` (`phys_mask_effective`) continues operating independently; if `SpO2` is simultaneously unavailable, `abstain_mask = True` triggers explicit abstention.

### Trailing Interval & Boundary Hangover Behavior (`Experiment A vs. Experiment B`)
Because `qc_clip_frac_30s` is a **strictly causal trailing `30.0 s` (`120` `4 Hz` subframes) average** of PCM16 saturation (`|sample| >= 32767/32768 - 1e-5`), onset and recovery timing depends strictly on whether clipping hits `>= 1%` of samples inside the `30 s` window:
- **Experiment A — Manifest Scenario 11 (`11_Abrupt_Clip_Onset_Recovery`, sub-rail `*10 + 0.4` gain + DC shift over `[50%..60%)` of APSAA nights):** Because APSAA quiet baseline audio sits near `-7.13` RMS (`~0.0008`), `*10 + 0.4` shifts amplitude to `~0.408` and touches `±1.0` rails only during rare snore peaks (`0.14%` of night seconds). Consequently, [`phase6a_robustness_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_robustness_manifest.json) records `"abrupt_clip_recovery_trace"` with **`median_onset_trigger_delay_s = 2562.0 s`** (`IQR 2004–2746 s`) and **`median_trailing_hangover_s_after_clean_resumes = 0.0 s`** because `qc_clip_frac_30s >= 0.01` rarely triggers inside `[50%..60%)`.
- **Experiment B — Synthetic Full-Rail Clipping Burst (`t in [60, 120)` s, `500x` full-rail saturation at `4 kHz`):** When true sample saturation occurs across the burst:
  - Clean prefix `t = 58, 59`: `qc_clip_frac_30s = 0.0` -> `audio_mask_effective = 1.0`.
  - Clipping enters at `t = 60 s`: **`qc_clip_frac_30s = 0.0281 >= 0.01`** -> **immediate `0 s` boundary masking**. Peaks at `0.8419` (`t = 119`).
  - Clean audio resumes at `t = 120 s`: `qc_clip_frac_30s` decays across the trailing `30 s` window (`0.8140` at `t=120`, `0.1126` at `t=145`, **`0.0284` at `t=148`**) and restores **`audio_mask_effective = 1.0` at `t = 149` (`0.0 < 0.01`) — a verified `29.0 s` trailing hangover interval**.
- **Scope:** When full-rail clipping triggers `qc_clip_frac_30s >= 0.01`, the hard cutoff protects a **trailing `<= 30 s` interval**, verified end-to-end in `test_hard_clip_mask_zeroes_audio_contribution_and_traces_onset_recovery`.

---

## 2. Empirical Clipping Severity Ladder & Critical Threshold Finding

Evaluated end-to-end across all `31` outer test patients through raw causal STFT/mel extractors and Phase 6A checkpoints (`0` test-label leakage):

| Scenario | Old `max_ga` (`Softplus`) | New `max_ga` (`Bounded`) | `Clip Masked %` (`>=0.01`) | Old `AUROC` | **`BoundedDrop` `AUROC`** | `EvF1@0.30` | `FA/hr` |
|---|---:|---:|---:|---:|---:|---:|---:|
| **`01_Normal`** | `7.4686` | **`2.0000`** | `0.00%` | `0.8510` | **`0.8505`** | `0.6061` | `12.297` |
| **`07_Clip_2x_Intermediate`** | `7.7473` | **`2.0000`** | `0.02%` | `0.8105` | **`0.8094`** | `0.5386` | `11.471` |
| **`08_Clip_4x_Intermediate`** | `8.0976` | **`2.0000`** | `0.12%` | `0.7799` | **`0.7783`** | `0.4163` | `9.806` |
| **`09_Clip_6x_Intermediate`** | `8.0976` | **`2.0000`** | `0.25%` | `0.7668` | **`0.7677`** | `0.3664` | `8.841` |
| **`10_Gradual_Clip_Ramp`** | `7.4686` | **`2.0000`** | `0.17%` | `0.7722` | **`0.7721`** | `0.4019` | `9.927` |
| **`11_Abrupt_Clip_Onset_Rec`** | `7.4686` | **`2.0000`** | `0.14%` | `0.8415` | **`0.8421`** | `0.5904` | `12.800` |
| **`03_Silence_Clip_8x`** | **`25.2814`** | **`2.0000`** | `0.28%` | `0.5605` | **`0.6071`** | `0.3574` | `31.788` |
| **`16_NonFinite_Extreme_QC`** | **`10.6064`** | **`2.0000`** | `0.00%` | `0.8469` | **`0.8463`** | `0.6159` | `12.665` |

### Critical Engineering Finding (`Silence+Clip 8x` Sub-1% Saturation)
1. **Gate Explosion Eliminated:** Bounding `g_m <= 2.0` removes the extreme `25.28x` softplus spike and recovers `+0.0466 AUROC` (`0.5605 -> 0.6071`) under `Silence+Clip 8x`.
2. **Why `qc_clip_frac_30s >= 0.01` Alone Is Not Sufficient Under Quiet-Room `8x` Gain:** Because clean APSAA audio sits near `-7.13` normalized log-RMS (`~0.0008` amplitude), multiplying by `8x` (`~0.0064` RMS) saturates `>= 1.0` rails in only **`0.28%`** of `30 s` windows (loud snore bursts), while silently shifting all remaining unmasked seconds by `+2.08` log-units plus `33%` silence steps (`mean_ga = 1.4999`). Similarly, Scenario 11's quiet gain+DC shift (`*10 + 0.4`) only reached rail clipping `0.14%` of the time. Phase 6B hardening must pair `qc_clip_frac_30s >= 0.001–0.01` with **gain-shift / step-jump (`qc_abrupt_jump_frac_30s`) and `min_audio_support >= 0.70` OOD gating**.
