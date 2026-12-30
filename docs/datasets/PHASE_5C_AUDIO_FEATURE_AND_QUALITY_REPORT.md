# Phase 5C-C — Acoustic Feature Engineering & Signal-Quality Report

**Date:** 3 December 2026  
**Implementation:** [`audio_causal.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_causal.py), [`audio_baselines.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/audio_baselines.py)  
**Feature Cache (`I:`):** `apsaa_causal_audio_features.npz` (`61` features @ `30 s` & `10 s` + masks across `N = 32`), `apsaa_eligible_mel4hz.npz` (`40`-band `4 Hz` causal log-mel across `N = 31` eligible subjects)  
**Manifest:** [`phase5c_experiment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_experiment_manifest.json)

---

## 1. Dual Acoustic Representation Architecture (`40–1,900 Hz` Nyquist-Safe)

1. **Handcrafted + Signal-Quality Tabular Set (`61` Strictly Causal Features per `1.0 s` Step):**
   - **Short-Time Frame (`2.0 s`, `12` features):** `log_rms_short`, `zcr_short`, `spec_centroid_short`, `spec_bw_short`, `spec_rolloff_short`, `spec_flatness_short`, `spec_entropy_short`, `spec_flux_short`, and physiological frequency-band energy fractions (`40–150 Hz`, `150–450 Hz`, `450–1000 Hz`, `1000–1900 Hz`).
   - **Coarse Horizon Summary (`30.0 s` primary / `10.0 s` sensitivity, `28` features):** Trailing `mean`/`std` of `log_rms` & spectral descriptors, causal `dB` percentiles (`p10`, `p50`, `p90`, `p90–p10`), local surge contrast (`short_minus_h_log_rms`), linear energy slope (`log_rms_h_slope`), causal amplitude-modulation powers (`mod_breath_pow_h`, `mod_apnea_pow_h`, `mod_ratio_apnea_breath`), and snore-burst periodicity (`snore_burst_frac_h`, `snore_burst_onsets_h`, `snore_burst_mean_dur_s`).
   - **Cepstral (`16` features):** First `8` orthonormal DCT-II MFCCs (`mfcc_0..7` averaged over `2.0 s` short and `h` horizon).
   - **Causal Signal-Quality Indicators (`5` features, non-diagnostic):** `qc_clip_frac_h`, `qc_zero_frac_h`, `qc_silent_frac_h`, `qc_abrupt_jump_frac_h` (`> 12 dB` subframe steps), and `qc_valid_support_frac_h`.
2. **Learned Compact Representation (`CausalAudioMelCNN1D`):**
   - `40`-band `4 Hz` causal log-mel spectrograms fed into a `53,569`-parameter dilated causal 1D-CNN (`CausalConv1d` left-padding only, dilations `1, 2, 4, 8, 15`, `ChannelLayerNorm`, `RTX 5050` bounded `480 s` chunks, fold-train-only `(mean, std)` normalization).

---

## 2. Empirical Feature Importance & Physical Interpretation (`Fold 0` CatBoost)

Top predictors driving held-out `P5C_Audio_CatBoost_30s` discrimination of obstructive apnea/hypopnea (`N = 31` APSAA):

| Rank | Feature (`30 s` Causal Horizon) | Importance (%) | Physical Mechanism |
|---:|---|---:|---|
| `1` | **`mod_apnea_pow_30s`** | **`16.305`** | Ultra-low-frequency (`0.008–0.06 Hz`) cyclic pause-and-recovery modulation power. |
| `2` | **`mod_ratio_apnea_breath`** | **`8.135`** | Apnea-cycle vs steady breathing (`0.15–0.45 Hz`) modulation balance. |
| `3` | **`db_30s_p10`** | **`5.949`** | Hypoventilation / quiescent floor energy inside trailing `30 s` window. |
| `4` | **`spec_centroid_30s_std`** | **`4.323`** | Spectral instability across silence -> arousal recovery gasps. |
| `5` | **`mfcc_5_30s_mean`** | `3.804` | Coarse vocal-tract / turbulent airway envelope shape. |
| `6` | **`mfcc_0_short`** | `3.733` | Instantaneous `2.0 s` wideband log-mel energy level. |
| `7` | **`short_minus_30s_log_rms`** | **`3.281`** | Short-term acoustic collapse/recovery relative to trailing `30 s` baseline. |
| `8` | **`qc_abrupt_jump_frac_30s`** | `3.159` | Sudden post-apneic gasp / body-movement acoustic transitions. |
| `9–10` | `spec_centroid_short` / `zcr_30s_std` | `2.997` / `2.915` | Instantaneous air-turbulence brightness and waveform zero-crossing shifts. |

**Key Distinction:** Periodic snoring counts (`snore_burst_frac_30s`) are secondary to slow breathing-modulation collapse and quiet-floor drops—consistent with `CausalMelCNN`'s strongest performance occurring in **non-snoring seconds (`AUROC = 0.8127`, `AUPRC = 0.6405`)**.

---

## 3. Signal-Quality Error Sensitivity (`N = 31` Held-Out)

- Across APSAA's relatively clean `4 kHz` polygraph audio (`snr_proxy_db = 10.26–32.38 dB`), patient `CausalMelCNN` `FA/hr` shows a weak non-significant negative trend with `snr_proxy_db` (`Spearman r = -0.3234`, `p = 0.0760`), while `Event F1@0.30` is stable across both `snr_proxy_db` (`r = +0.1536`, `p = 0.409`) and sync correlation strength (`r = +0.1464`, `p = 0.432`).
