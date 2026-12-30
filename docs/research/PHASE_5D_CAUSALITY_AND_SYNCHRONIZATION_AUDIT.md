# Phase 5D — Causality, Receptive-Field & Synchronization Audit

**Date:** 3 December 2026  
**Scope:** Independent pre-fusion verification of (1) APSAA synchronization inference contract, (2) end-to-end multimodal future-sample invariance, and (3) Section 7 empirical receptive-field audit of `mod_apnea_pow_30s`.

---

## 1. Synchronization Contract Classification (`APSAA N = 31`)

We explicitly separate offline clock calibration from causal online execution:

| Inference Contract | Definition | Phase 5D Status | Practical Boundary |
|---|---|---|---|
| **Contract A — Retrospective-Causal Inference** | Uses per-recording offline affine map `(slope, intercept_s)` fit from `12` segments (`WAV <-> Snore_EG`, `LOOCV RMSE = 0.000–0.357 s`), followed by strictly `0.0 s`-lookahead DSP and inference at every `t`. | **ACTIVE BENCHMARK CONTRACT** | Validated offline retrospective evaluation on `N = 31` (`ADV_APSAA_0019` excluded); startup seconds mapped `< 0.0 s` audio index are masked `valid = 0.0`. |
| **Contract B — Live Streaming-Compatible Inference** | Clock parameters fixed prior to sleep or updated strictly from `[0, t]` past signals only. | **NOT CLAIMED / FUTURE WORK** | Real-time streaming deployment must either share hardware ADC clocking (`slope = 1.0`) or use an adaptive causal tracker over `[0, t]`. |

---

## 2. Empirical Effective Receptive-Field Audit (`mod_apnea_pow_30s`, Section 7)

Inspecting `src/somnisense_advanced/features/audio_causal.py` lines 299–320 revealed **three cascaded `120`-tap (`30.0 s` @ `4 Hz`) causal moving averages**:
1. `env_demean = log_rms_sub - _causal_trailing_mean(log_rms_sub, 120)` (`120` taps = `30.0 s`).
2. `mod_apnea = _causal_trailing_mean(env_demean, 16) - _causal_trailing_mean(env_demean, 120)` (`+119` lagged taps -> `59.75 s`).
3. `mod_apnea_pow = _causal_trailing_mean(mod_apnea ** 2, 120)` (`+119` lagged taps -> **`358` subframes = `89.50 s`** exact inclusive causal history).

### Empirical Filter & Perturbation Verification (`t_eval = 150 s`, `4,000 Hz`)

| Feature / Module | Theoretical Max Support | Mutate `<= t - 30 s` | Mutate `<= t - 60 s` | Mutate `<= t - 89 s` | Mutate `<= t - 90 s` | Effective Frequency Passband |
|---|---:|---:|---:|---:|---:|---|
| **`mod_apnea_pow_30s`** | **`89.50 s`** (`358` @ `4 Hz`) | `Δ = 4.02e-1` | `Δ = 1.20e-1` | `Δ = 3.20e-8` | **`0.000e+00`** | Peak **`0.0223 Hz` (`T = 44.9 s`)**, `-3 dB` `[0.0141, 0.0323] Hz`; attenuates `0.25 Hz` breathing (`gain = 0.042`). |
| **`mod_breath_pow_30s`** | **`61.50 s`** (`246` @ `4 Hz`) | Non-zero | Non-zero (`60 s`) | `0.000e+00` | `0.000e+00` | `0.15–0.45 Hz` causal envelope bandpass (`2`-tap minus `8`-tap). |
| **`log_rms_30s_mean` & `qc_*_frac_30s`** | **`30.00 s`** (`120` @ `4 Hz`) | **`0.000e+00`** | `0.000e+00` | `0.000e+00` | `0.000e+00` | Exact single-stage `30.00 s` finite-impulse trailing window. |
| **`CausalAudioMelCNN1D`** | **`60.25 s`** (`241` @ `4 Hz`) | — | Non-zero (`60 s`) | `0.000e+00` | `0.000e+00` | Left-padded dilated causal 1D CNN (`d = 1, 2, 4, 8, 15`). |
| **`FROZEN_P4B02` (`CausalCNN1D`)** | **`120.00 s`** (`120` @ `1 Hz`) | — | — | — | — | Strict `120 s` causal physiological receptive field. |

**Terminology Clarification (Frozen Phase 5C Preserved Unchanged):** `mod_apnea_pow_30s` remains **100% strictly causal (`0.0 s` future lookahead)** and physically valid for `~31–71 s` apnea-cycle modulation, but `_30s` designates only its *final* `30 s` power-integration stage rather than a strict `30 s` rectangular finite-impulse horizon (`89.50 s` actual cascaded support). Phase 5D excludes `mod_apnea_pow_30s` from fusion QC inputs, using solely verified `<= 30.0 s` single-stage QC signals (`FUSION_QC_COLUMNS`).

---

## 3. End-to-End Multimodal Causality Test Verification

`test_end_to_end_multimodal_future_sample_causality_invariance` adversarially mutates both raw `4 kHz` PCM16 audio and raw `1 Hz` `SpO2` after `t = 60.0 s`:
- All `P4B-02` `SpO2` logits, `CausalAudioMelCNN1D` audio logits, `7` `<= 30 s` QC features, and `QualityAwareGatedFusion` outputs at `t <= 60.0 s` remain **`<= 1e-6` identical**.
- No full-night normalization, centered STFTs, or future-informed gap interpolation occur anywhere in inference.
