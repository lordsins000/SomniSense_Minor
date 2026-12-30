# Phase 5C-B — Causal Audio Preprocessing Specification

**Date:** 3 December 2026  
**Implementation:** [`audio_causal.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_causal.py), [`audio_sync.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/audio_sync.py), [`apsaa.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/apsaa.py)  
**Causality Tests:** [`test_phase5c_causal_audio_features.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_phase5c_causal_audio_features.py)

---

## 1. Immutability, Streaming & Sampling Preservation

- Raw archives (`APSAA.zip`, `ScienceDB_19070.zip`) remain immutable (`0` extraction). Audio is streamed via bounded `iter_wav_chunks` (`PCM_16` -> `float32 / 32768.0`).
- **Native Rates Preserved:** APSAA (`4,000 Hz`, mono) and ScienceDB (`8,000 Hz`, mono) are processed directly at native sample rates without unnecessary resampling.
- **Cross-Cohort Bandwidth Alignment:** Spectral and `40`-band triangular Mel filterbanks span **`40.0–1,900.0 Hz`** cleanly inside APSAA's `2,000 Hz` Nyquist bound, enabling compatible feature semantics on `8,000 Hz` ScienceDB streams without aliasing or artificial upsampling.

---

## 2. Strict `0.0 s` Future-Lookahead Framing & Affine Time Mapping

1. **Affine Polygraph Grid Resampling (`resample_audio_onto_reference_1hz_timeline`):**
   - For APSAA `SUPERVISED_RESPIRATORY_ELIGIBLE` recordings (`N = 31`), raw audio samples are mapped linearly onto exact `1 Hz` integer polygraph sample blocks via `t_audio = (t_poly - intercept_s) / slope`.
   - Any polygraph second requiring samples outside `[0, N_audio - 1]` is explicitly masked invalid (`valid_mask_1hz[k] = 0.0`), never zero-padded or wrapped.
   - Because `intercept_s` has median `+1.194 s` (`WAV` leads `Snore_EG`), polygraph time `t_poly` queries audio samples slightly earlier in raw WAV time (`t_audio <= t_poly`).
2. **Causal `4 Hz` Subframe STFT & Trailing Windows (`CausalAudioConfig`):**
   - Each integer `1.0 s` bucket `[k, k+1)` is partitioned into `4` non-overlapping right-aligned subframes of `0.25 s` (`1,000` samples @ `4 kHz`, padded to `n_fft = 1024`; `2,000` samples @ `8 kHz`, `n_fft = 2048`), windowed with a `0.25 s` Hann window.
   - **Short Acoustic Frame (`short_frame_s = 2.0 s`):** Right-aligned trailing `8`-subframe causal average (`[t - 2.0 s, t]`).
   - **Primary Coarse Horizon (`primary_horizon_s = 30.0 s`):** Trailing `120`-subframe (`30.0 s`) causal statistics, quantiles (`10th/50th/90th` dB), OLS slope, causal envelope modulation (`0.15–0.45 Hz` breathing cadence vs `0.008–0.06 Hz` apnea-cycle power), and snore-burst heuristics.
   - **Sensitivity Horizon (`sensitivity_horizon_s = 10.0 s`):** Trailing `40`-subframe (`10.0 s`) causal aggregation evaluated exclusively where affine LOOCV alignment max residual `<= 1.1 s`.
3. **Training-Fold-Only Normalization Guarantee:**
   - **Zero full-night normalization** (`mean`/`std`) is applied in preprocessing. Local relative energy contrast (`short_minus_30s_log_rms`, trailing `dB_p50 + 6 dB` burst threshold) depends solely on `<= 30 s` causal history. Global scaling/imputation (`StandardScaler`, `SimpleImputer`, mel channel mean/std) is computed strictly on outer training fold patients.

---

## 3. Verified Unit & Causal Invariance Checks

- `test_causal_audio_features_strict_zero_future_lookahead_invariance`: Adversarially mutates all audio samples at `t >= 60.0 s` -> verifies all `61` feature columns `[0..59]` (`t <= 60.0 s`) and all `240` `4 Hz` log-mel frames remain **bit-identical** (`np.array_equal`), while `t >= 60.0 s` diverges as expected.
- `test_affine_resample_boundary_masking_and_snore_qc_detection`: Verifies exact edge invalidation (`valid_mask_1hz[:2] == 0.0` when `intercept_s = 2.0 s`), synthetic clipping (`qc_clip_frac_h > 0.01`), dead-zero silence (`qc_silent_frac_h > 0.80`), and snore burst flagging.
