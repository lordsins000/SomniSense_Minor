# Phase 6A — Missing-Modality & Extended Degradation Robustness Report

**Date:** 3 December 2026  
**Manifest:** [`phase6a_robustness_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_robustness_manifest.json)

---

## 1. End-to-End 16-Scenario Degradation, Dropouts & Abstention Matrix (`APSAA N = 31`)

All corruptions streamed causally from raw `4 kHz` PCM16 audio / physiological masks through saved fold checkpoints (`zero` test tuning):

| Stress Scenario | `BoundedGate_ModDropout` (`AUC / AP / EvF1@0.3 / FA`) | `DualPath_Boundary` (`AUC / EvF1@0.3 / EvF1@0.5`) | `Old Softplus max_ga` -> **`Bounded max_ga`** | `Clip Mask %` / `Abstain %` |
|---|---|---|---|---|
| **01. Normal (`Audio + SpO2`)** | **`0.8505 / 0.6436 / 0.6061 / 12.30`** | **`0.8550 / 0.6656 / 0.5352`** | `7.469` -> **`2.000`** | `0.00%` / `0.00%` |
| **02. Noise + Attenuated Audio (`0.15x+σ0.04`)** | `0.7723 / 0.4533 / 0.4643 / 17.18` | `0.7745 / 0.4753 / 0.2317` | `0.842` -> **`1.108`** | `0.00%` / `0.00%` |
| **03. Silence + Clipping (`33% + 8x`)** | `0.6071 / 0.3071 / 0.3574 / 31.79` | `0.5999 / 0.3502 / 0.1637` | `25.281` -> **`2.000`** | `0.28%` / `0.00%` |
| **04. Audio Missing (`a_mask = 0`)** | **`0.7842 / 0.4854 / 0.4767 / 21.48`** | `0.7842 / 0.4935 / 0.2445` | `0.000` -> **`0.000`** | `0.00%` / `0.00%` |
| **05. `SpO2` 50% Missing (Probe Lift)** | **`0.8244 / 0.6191 / 0.6149 / 13.95`** | **`0.8256 / 0.6466 / 0.5324`** | `7.789` -> **`2.000`** | `0.00%` / `0.00%` |
| **06. Both Degraded (`SilClip8x + HalfSpO2`)** | `0.5730 / 0.2827 / 0.3239 / 29.90` | `0.5682 / 0.3198 / 0.1504` | `26.087` -> **`2.000`** | `0.28%` / `0.13%` (`0.17%` q) |
| **07. Clip `2x` Intermediate** | `0.8094 / 0.5617 / 0.5386 / 11.47` | `0.8170 / 0.5674 / 0.4082` | `7.747` -> **`2.000`** | `0.02%` / `0.00%` |
| **08. Clip `4x` Intermediate** | `0.7783 / 0.4898 / 0.4163 / 9.81` | `0.7829 / 0.4330 / 0.2376` | `8.098` -> **`2.000`** | `0.12%` / `0.00%` |
| **09. Clip `6x` Intermediate** | `0.7677 / 0.4714 / 0.3664 / 8.84` | `0.7704 / 0.3832 / 0.1964` | `8.098` -> **`2.000`** | `0.25%` / `0.00%` |
| **10. Gradual Clipping Ramp (`1x->10x`)** | `0.7721 / 0.4768 / 0.4019 / 9.93` | `0.7761 / 0.4256 / 0.2345` | `7.469` -> **`2.000`** | `0.17%` / `0.00%` |
| **11. Abrupt Clipping Onset & Recovery** | `0.8421 / 0.6249 / 0.5904 / 12.80` | `0.8469 / 0.6467 / 0.5016` | `7.469` -> **`2.000`** | `0.14%` / `0.00%` |
| **12. Low Dynamic Range (`0.08x + σ0.015`)** | `0.7701 / 0.4502 / 0.4512 / 16.87` | `0.7734 / 0.4728 / 0.2273` | `0.842` -> **`1.108`** | `0.00%` / `0.00%` |
| **13. Partial Audio `50%` Dropout** | `0.7156 / 0.4793 / 0.4525 / 17.84` | `0.7217 / 0.4902 / 0.3078` | `8.181` -> **`2.000`** | `0.00%` / `0.00%` |
| **14. Abrupt `SpO2` Dropout (Second Half)** | **`0.8309 / 0.6244 / 0.6145 / 14.07`** | **`0.8307 / 0.6498 / 0.5316`** | `7.469` -> **`2.000`** | `0.00%` / `0.00%` |
| **15. Both Modalities Missing (`Abstain`)** | **`Abstain Rate = 1.0000` (`NaN` out)** | **`Abstain Rate = 1.0000`** | `0.000` -> **`0.000`** | `0.00%` / **`100.00%`** |
| **16. Non-Finite & Extreme QC (`±inf, 1e9`)** | **`0.8463 / 0.6366 / 0.6159 / 12.67`** | **`0.8524 / 0.6658 / 0.5360`** | `10.606` -> **`2.000`** | `0.00%` / `0.00%` |

---

## 2. Key Safety Verifications & Residual Failure Modes

1. **Missing-Modality & Non-Finite Immunity:** Complete audio failure (`Scenario 04`) preserves exact zero audio gate (`ga = 0.0`) and recovers full `FROZEN_P4B02` performance (`AUROC = 0.7842`). Complete `50%` or abrupt `SpO2` dropouts (`Scenarios 05 & 14`) stay at `AUROC = 0.824–0.831` and `EvF1@0.50 = 0.532` (`DualPath`). Injecting `NaN`, `+inf`, and `-1e9` QC corruptions (`Scenario 16`) preserves `0.8463 AUROC` (`max_ga = 2.0`) with zero `NaN` propagation.
2. **Explicit Abstention Verified:** Scenario `15` triggers **`100.00%` abstention** cleanly instead of emitting fabricated scores.
3. **Exposed Residual Vulnerabilities (`Scenarios 03, 06, 13`):** Neither sub-1% gain-amplified clipping (`03_Silence_Clip_8x` triggers `>= 0.01` clip mask on only `0.28%` of rows -> `AUROC = 0.6071`) nor alternating `60 s` missing audio boundaries (`13_Partial_Audio_50pct_Drop`, where `60 s` zeroed gaps stay inside `CausalAudioMelCNN1D`'s `60.25 s` receptive field upon resumption -> `AUROC = 0.7156`) are caught solely by `qc_clip_frac_30s >= 0.01`. Enforcing `min_audio_support >= 0.70` and step-jump/gain-shift masks is required in Phase 6B.
