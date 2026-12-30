# Phase 5B-01 Source Model & Signal Compatibility Report (`P4B-01` & `APSAA`)

**Date:** 2 December 2026  
**Source Models Frozen:** `P4B-01` (`CausalCNN1D`, `spo2_hr`, `117,505` params) & `P4B-02` (`CausalCNN1D`, `spo2_only`, `116,609` params)  
**Audit Manifests:** [`phase5b01_apsaa_validation.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_validation.json), [`phase5b01_apsaa_sync_and_filter_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_sync_and_filter_audit.json)

---

## 1. Part A — Phase 4B Checkpoint Inspection & Controlled Source Refit

- **Checkpoint Inspection Result:** `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\phase4b\` stores only compressed `oof_predictions.npz` vectors and summary JSON manifests (`P4B-01`–`P4B-05`); PyTorch `.pt` state dicts and per-fold `(mean, std)` scalers were not serialized during Phase 4B CV.
- **Preservation & Controlled Source Refit (ScienceDB 19070 V5 Only, `N = 50`):**
  - All `6` Phase 4B `oof_predictions.npz` SHA-256 checksums were snapshotted before and after Phase 5B-01 and remained `100%` unchanged.
  - Using `I:\SOMNISENSE_ADVANCED_DATA\feature_cache\phase4b\causal_1hz_cohort.npz` (`N = 50` patients, `0` APSAA exposure), both `CausalCNN1D` models were fitted with the exact Phase 4B configuration (`AdamW`, `lr = 1e-3`, `weight_decay = 1e-4`, `batch_size = 64`, `chunk_len = 360 s`, `warmup_len = 120 s`, `stride = 180 s`, `seed = 42`, `8,685` chunks, `11` epochs matching the Phase 4B outer-fold median `[12, 9, 12, 8, 11]` / `[12, 7, 11, 10, 11]`).
  - **Frozen Parameters & Hysteresis:**
    - **`P4B-01` (`spo2_hr`, `[spo2_std, spo2_mask, hr_std, hr_mask]`):** `spo2 = (92.8365%, 4.1081%)`, `hr = (65.2339 bpm, 11.2841 bpm)`, `HysteresisConfig(smooth_s=1, t_enter=0.40, t_exit=0.25, merge_gap_s=0, min_dur_s=10.0)`. Source train convergence (`19.1 s`): `loss = 0.38323`, in-sample `1 Hz` `AUROC = 0.8391`, `AUPRC = 0.5999`. Weights SHA-256: `4c9f3ab3...015dd1a`.
    - **`P4B-02` (`spo2_only`, `[spo2_std, spo2_mask]`):** `spo2 = (92.8365%, 4.1081%)`, `HysteresisConfig(smooth_s=1, t_enter=0.45, t_exit=0.30, merge_gap_s=0, min_dur_s=10.0)`. Source train convergence (`14.11 s`): `loss = 0.41217`, in-sample `1 Hz` `AUROC = 0.8093`, `AUPRC = 0.5350`. Weights SHA-256: `3e3dbad9...245688`.
  - Both artifacts were frozen under `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\phase5b01\frozen_source_models\` using pure tensor serialization reloaded exclusively with `torch.load(..., weights_only=True)` + SHA-256 verification before evaluating any APSAA subject.

---

## 2. Part B — Cross-Cohort Signal Semantics & Critical `Pulse_EG` Audit (`N = 32`)

| Signal Dimension | ScienceDB `19070` V5 (`N = 50`, `1 Hz`) | APSAA v2.0 (`N = 32`, `3 Hz` Raw Valid) | Compatibility Verdict |
|---|---|---|---|
| **Blood Oxygen (`SpO2` / `SpO2_EG`)** | Mean `92.84%`, SD `4.11%`; quantiles `[75, 85, 92, 94, 95, 96, 97]%`; valid `77.64%–99.99%` | Mean `90.65%`, SD `4.91%`; quantiles `[71, 81, 89, 92, 94, 96, 97]%`; valid `91.08%–100.0%` (`10,046` `0.0` dropouts; `147` real severe drops `< 50%` down to `44%` in `ADV_APSAA_0020`/`0031`) | **Unit-Compatible (`%`), `-2.18%` Baseline Shift** *(APSAA rests lower than ScienceDB, inflating fixed-threshold false alarms under frozen normalization)* |
| **Cardiac Rate (`HR` vs `Pulse_EG`)** | Mean `65.23 bpm`, SD `11.28 bpm`; quantiles `[41, 48, 58, 65, 72, 84, 98]` bpm; valid `1.66%–100.0%` (`17` patients `< 80%`) | `README.txt`: *"Pulse rate, measured in beats per minute"*; integer BPM; mean `65.06 bpm`, SD `9.70 bpm`; quantiles `[48, 51, 58, 64, 71, 82, 91]` bpm; valid `88.04%–100.0%` | **Same Physical Unit (`BPM`, NOT a raw pulse waveform), Conditional Sensor Compatibility** |

### Why `Pulse_EG` Is Not Unconditionally Equivalent to ScienceDB `HR`

1. **Sensor Coupling & Dropout Correlation:** In APSAA, `10,037 / 10,046` (`99.91%`) of `SpO2_EG == 0.0` dropouts co-occur identically with `Pulse_EG == 0.0` because both derive from the pulse oximeter, whereas ScienceDB `HR` drops out independently of `SpO2`.
2. **Smoothing & Quantization Dynamics:** `Pulse_EG` exhibits only `13.18%` sample-to-sample integer changes at `3 Hz` (`~2.5 s` typical oximeter hold), smoothing transient tachycardia bursts compared to ECG/PSG `HR` (`std 9.70` vs `11.28 bpm`, narrower `p01–p99` `[48, 91]` vs `[41, 98]`).
3. **Zero-Shot Empirical Verdict:** Paired `1,000`-draw patient-clustered bootstrap on APSAA (`N = 32`) shows `P4B-01` (`SpO2 + Pulse_EG`) underperforms `P4B-02` (`SpO2`-only) across all metrics (`ΔAUROC = -0.0228 [-0.0343, -0.0111]`, `ΔAUPRC = -0.0337 [-0.0546, -0.0139]`, `ΔBrier = +0.0080 [+0.0039, +0.0119]`). Consequently, **`P4B-02` (`SpO2`-only) is the superior, recommended zero-shot physiological baseline on APSAA.**
