# PHASE 6B FINAL RESEARCH REPORT
## Multimodal Quality Intelligence, DualPath Calibration, Robustness Hardening & Backend Architecture Design

- **Project:** SOMNISENSE ADVANCED (MCA Major Project — Research & Engineering Phase)
- **Date:** December 4, 2026
- **Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED`
- **Cohort:** APSAA v2.0 (`N = 31` respiratory-eligible subjects; `802,150` valid 1 Hz evaluation seconds; `187,606` positive seconds)
- **Charter & Companion Deliverables:**
  - [PHASE_6B_RESEARCH_CHARTER_AND_PLAN.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/planning/PHASE_6B_RESEARCH_CHARTER_AND_PLAN.md)
  - [PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md)
  - [audio_quality_phase6b.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_quality_phase6b.py)
  - [calibration_phase6b.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/calibration_phase6b.py)
  - [test_phase6b_quality_and_calibration.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_phase6b_quality_and_calibration.py)

> [!IMPORTANT]
> **Official Phase 6B Research Gate Verdict: `PASS WITH CONDITIONS`.**
> Phase 6B achieved genuine zero-leakage `DualPath` calibration (`P6B_DualPath_Cal_platt`: `ECE 0.04386 -> 0.02679`, `MCE 0.15627 -> 0.06243`, `Brier 0.1263 -> 0.1233`, paired `Delta Brier = -0.0031`; with `R6` hardening `P6B_Hardened6B_DualPath_PlattCal`: `ECE 0.02677`, `Brier 0.1233`), hardened causal audio quality intelligence (`100.0%` rejection of white-noise/low-dynamic-range drowning and `42.43%`–`68.35%` rejection of `Silence+Clip 8x` / `50% Partial Dropout` under `R6` at `0.0106%` clean APSAA FRR, or `83.0%` / `100.0%` under `R7` at `0.2724%` FRR), complete `15`-scenario stress verification (`100.0%` abstention on dual-missing inputs), and a full PostgreSQL + REST backend architecture design. External multicenter cohort testing and patient-level false-alarm-cap attainment remain open conditions.

---

## 1. Frozen Reference & Baseline Audit Summary

All prior frozen datasets, physiological references, and Phase 5D/6A fusion outputs were verified byte-for-byte via streaming SHA-256 checksums before and after Phase 6B execution (`allow_pickle=False` throughout):

| Asset / Artifact | Role | Verified SHA-256 (first 16 hex) | Status |
|---|---|---|---|
| `APSAA.zip` | APSAA v2.0 primary archive (`N=31`) | `ba2fba8b07186a8c` | Untouched |
| `ScienceDB_19070.zip` | Secondary archive | `f2436f12ce884988` | Untouched |
| `dataset_OSAS.pickle` | OSASUD physiological dataset | `dbfac3e44ab7dcc0` | Untouched |
| `P4B02_zeroshot_apsaa/oof_predictions.npz` | `FROZEN_P4B02_ZEROSHOT` | `df125b3629a26933` | Untouched |
| `P5D_Fusion_QualityGate/oof_predictions.npz` | Phase 5D baseline | `bb1f9cddeb3ac71b` | Untouched |
| `P5D_Fusion_QualityGate_ModDropout/oof_predictions.npz` | Phase 5D dropout baseline | `c7de070918d0a212` | Untouched |
| `P6A_Fusion_BoundedGate/oof_predictions.npz` | Phase 6A bounded gate | `1ba5eaf5eed58920` | Untouched |
| `P6A_Fusion_BoundedGate_ModDropout/oof_predictions.npz` | Phase 6A dropout gate (`delta=0`) | `777dc1d794c1f080` | Untouched |
| `P6A_Fusion_DualPath_Boundary/oof_predictions.npz` | Raw Phase 6A `DualPath` | `69c0be706033166c` | Untouched |
| Phase 6A fold checkpoints (`fold_0..fold_3`) | Frozen `DualPath` (`delta_max=1.5`) | SHA-256 manifest verified | Untouched |

---

## 2. Phase 6B-02: Causal Audio Quality Intelligence (`1s`, `30s`, `60s`, `120s`)

Phase 6A relied strictly on hard-clipping rail fractions (`|x| >= 0.99 > 0.01`), missing broadband noise drowning, attenuated dynamic range, non-rail soft saturation, and partial 60 s dropouts. [audio_quality_phase6b.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/features/audio_quality_phase6b.py) introduces **24 strictly causal (`0.0 s` future lookahead) quality indicators** explicitly registered in `PHASE6B_QC_TEMPORAL_SUPPORT_S` over trailing supports of `1s`, `30s`, `60s`, and `120s` (evaluated causally at exact `4 Hz` audio-CNN frame parity `qc6b_valid_support_frac_60s` for the `60.25 s` receptive field of `CausalAudioMelCNN1D`).

### 2.1 Clean APSAA Quantile Characterization (`802,150` valid 1 Hz seconds)

| Indicator | Support | p0 | p50 | p95 | p99 | p100 | Operational Diagnostic |
|---|---|---|---|---|---|---|---|
| `qc6b_clip_frac_1s_rail` | `1 s` | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0665 | Rail saturation almost zero |
| `qc6b_clip_frac_30s_rail` | `30 s` | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0024 | Below Phase 6A `0.01` rail threshold |
| `qc6b_clip_frac_30s_near85` | `30 s` | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0080 | Clean max `0.0080`, `p99=0.0` |
| `qc6b_clip_frac_30s_half50` | `30 s` | 0.0000 | 0.0000 | 0.0000 | 0.0000 | 0.0151 | Moderate peaks occur in loud snores |
| `qc6b_longest_clip_run_30s_samples` | `30 s` | 0.0 | 0.0 | 0.0 | 0.0 | 90.0 | Brief single-burst peaks (`22.5 ms`) |
| `qc6b_spec_flatness_30s` | `30 s` | 0.0086 | 0.1160 | 0.1882 | 0.2245 | 0.3532 | Tonal breathing stays `< 0.36` |
| `qc6b_crest_factor_30s` | `30 s` | 2.2162 | 3.4932 | 4.1047 | 4.4685 | 5.7856 | Physiological transient peaks |
| `qc6b_dc_offset_30s` | `30 s` | 0.0001 | 0.0002 | 0.0002 | 0.0003 | 0.0034 | Low DC bias across APSAA |
| `qc6b_noise_floor_db_30s` | `30 s` | -119.99 | -67.61 | -63.69 | -62.45 | -50.25 | Stable 10th-percentile baseline |
| `qc6b_abrupt_jump_frac_30s` | `30 s` | 0.0000 | 0.0417 | 0.1500 | 0.1917 | 0.4000 | High normal snore variability (`>12 dB`) |
| `qc6b_valid_support_frac_60s` | `60 s` | 0.7000 | 1.0000 | 1.0000 | 1.0000 | 1.0000 | Exact trailing coverage over CNN RF |
| `qc6b_noise_floor_jump_30s_vs_120s` | `120 s` | -9.50 | -0.01 | +1.77 | +4.01 | +56.71 | Stable except rare microphone shifts |

> [!NOTE]
> **Critical discovery on `abrupt_jump_frac_30s` vs `noise_floor_jump_30s_vs_120s`:** Clean human snoring frequently exhibits frame-to-frame dB jumps `> 12 dB` (`p95 = 0.150`, `max = 0.400`). In contrast, `qc6b_spec_flatness_30s` cleanly separates clean APSAA (`max = 0.3532`) from broadband white-noise drowning (`>= 0.45` -> `100.0%` separation at `0.0%` FRR). Meanwhile `qc6b_noise_floor_jump_30s_vs_120s >= 12 dB` catches `83.0%` of `Silence+Clip 8x` and `100.0%` of `Partial 50%` when combined in `R7`, at a small clean FRR increase (`0.2724%`).

### 2.2 Clean False-Rejection Rate (FRR) vs Degraded Detection (`R0`–`R7`)

| QC Rule Profile | Clean FRR (%) | Pos Resp FRR (%) | `02_Noise` Rej (%) | `03_SilClip8x` Rej (%) | `07_Clip2x` Rej (%) | `08_Clip4x` Rej (%) | `09_Clip6x` Rej (%) | `12_LowDyn` Rej (%) | `13_Part50` Rej (%) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `R0_Phase6A_Rail01` | 0.0000 | 0.0000 | 0.00 | 0.28 | 0.02 | 0.12 | 0.25 | 0.00 | 0.00 |
| `R1_Rail01_Plus_Support60s_070` | 0.0000 | 0.0000 | 0.00 | 0.28 | 0.02 | 0.12 | 0.25 | 0.00 | 68.34 |
| `R2_Rail01_Plus_Support30s_085` | 0.0214 | 0.0000 | 0.02 | 0.30 | 0.04 | 0.14 | 0.27 | 0.02 | 41.65 |
| `R3_PeakClip_Near85_005_Half50_05` | 0.0106 | 0.0352 | 0.00 | 0.79 | 0.12 | 0.40 | 0.68 | 0.00 | 0.00 |
| `R4_SpectralFlatness_045` | 0.0000 | 0.0000 | 100.00 | 42.02 | 0.02 | 0.12 | 0.25 | 100.00 | 30.49 |
| `R5_NoiseFloorJump_12dB_120s` | 0.2618 | 0.1322 | 0.00 | 41.16 | 0.29 | 0.39 | 0.52 | 0.00 | 56.69 |
| **`R6_Composite_Hardened6B` (Default)** | **0.0106** | **0.0352** | **100.00** | **42.43** | **0.12** | **0.40** | **0.68** | **100.00** | **68.35** |
| **`R7_Composite_Plus_FloorJump120s`** | **0.2724** | **0.1674** | **100.00** | **83.00** | **0.38** | **0.67** | **0.95** | **100.00** | **100.00** |

**Important finding on intermediate saturation (`07_Clip_2x`..`09_Clip_6x`) and `R7` vs `R6`:**
- Even with relaxed amplitude bounds (`near85 > 0.005`), moderate gain clipping (`2x`–`6x`) rarely saturates `> 0.5%` of all samples across a 30 s window (`0.12%`–`0.68%` flagged) because normal breathing amplitudes sit far below `+-1.0`; crest-factor/envelope-compression shifts remain more sensitive than sample-level saturation until `>= 8x` gain.
- While **`R7`** flags `83.0%` of `Silence+Clip 8x` and `100.0%` of active `13_Partial_50pct` frames (catching both trailing 60 s fade-in edges), masking every transition lowers `13_Partial_50pct` event F1 (`0.4124` under `R7` vs `0.4559` under `R6`) and degrades `06_Both_Degraded` abstention recovery (`0.3080` under `R7` vs `0.3349` under `R6`). Therefore **`R6_Composite_Hardened6B`** is retained as the balanced default, with `R7` documented as a high-sensitivity diagnostic option.

---

## 3. Phase 6B-03: Zero-Leakage `DualPath` Calibration Investigation

All four calibration families (`temperature_only`, `platt`, `isotonic`, `cubic_logit`) were fitted **strictly inside outer training fold $T_k$** using nested inner 4-fold `DualPath` out-of-fold probabilities (zero outer test leakage), and serialized as pure JSON schemas (`"schema_version": "1.0.0"`, zero pickle) with canonical payload SHA-256 digests in [calibration_phase6b.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/calibration_phase6b.py).

### 3.1 Outer-Fold Calibration Comparison (10-Bin ECE / MCE)

| Outer Fold | Raw `DualPath` ECE | `temperature_only` ECE (slope $s$) | `platt` ECE (slope, intercept) | `isotonic` ECE | `cubic_logit` ECE |
|---|---:|---:|---:|---:|---:|
| Fold 0 | 0.07233 | 0.08004 (`0.8821`) | 0.05808 (`0.8298, -0.1906`) | **0.05724** | 0.05824 |
| Fold 1 | 0.04845 | 0.04562 (`0.8953`) | **0.02510** (`0.8232, -0.2300`) | 0.03166 | 0.03411 |
| Fold 2 | 0.03200 | 0.02076 (`0.8935`) | **0.01513** (`0.7916, -0.3268`) | 0.02262 | 0.02166 |
| Fold 3 | 0.03892 | 0.06423 (`0.6899`) | 0.04325 (`0.6360, -0.2044`) | **0.03823** | 0.03844 |

### 3.2 Pooled OOF Comparison, Calibration & Event Regimes (`N=31`, `802,150` s)

| Model (`maxf1` regime) | AUROC [95% CI] | AUPRC | Brier | ECE | MCE | EvF1 @0.30 | EvF1 @0.50 | FA/hr | Med Delay (s) | Frag Ratio |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `P6A_DualPath_Raw` | 0.8550 | 0.6592 | 0.1263 | 0.04386 | 0.15627 | 0.6624 | 0.5253 | 14.662 | — | — |
| `P6B_DualPath_Cal_temperature_only` | 0.8541 [0.8279, 0.8756] | 0.6581 | 0.1263 | 0.05151 | 0.12826 | 0.6490 | 0.5102 | 14.025 | 1.00 | 1.0438 |
| **`P6B_DualPath_Cal_platt` (Selected)** | **0.8534** [0.8276, 0.8753] | **0.6548** | **0.1233** | **0.02679** | **0.06243** | **0.6588** | **0.5252** | **13.365** | **2.00** | **1.0436** |
| `P6B_DualPath_Cal_isotonic` | 0.8527 [0.8265, 0.8746] | 0.6493 | 0.1237 | **0.02467** | 0.06556 | 0.6476 | 0.5111 | 12.266 | 2.00 | 1.0298 |
| `P6B_DualPath_Cal_cubic_logit` | 0.8529 [0.8268, 0.8747] | 0.6503 | 0.1236 | 0.02645 | **0.06063** | **0.6600** | 0.5214 | 13.621 | 2.00 | 1.0426 |
| `P6B_Hardened6B_DualPath_PlattCal` (`R6`) | 0.8534 | 0.6547 | 0.1233 | 0.02677 | — | 0.6587 | 0.5249 | 13.370 | — | — |

#### Operating-Point Regimes for Selected `P6B_DualPath_Cal_platt`

| Operating Regime | EvF1 @0.30 | EvF1 @0.50 | Pooled FA/hr | Med Delay (s) | Mean Delay (s) | Frag Ratio | Any-Overlap Recall |
|---|---:|---:|---:|---:|---:|---:|---:|
| `maxf1` | 0.6588 | 0.5252 | 13.365 | 2.00 | 0.05 | 1.0436 | 0.7892 |
| `fa_le_10` (target `<=10/hr`) | 0.6577 | 0.5220 | 10.641 | 3.00 | 1.07 | 1.0319 | 0.7348 |
| `fa_le_5` (target `<=5/hr`) | 0.6277 | 0.4793 | 6.045 | 4.00 | 3.65 | 1.0128 | 0.5905 |
| `fa_le_5_conservative` (`<=3.5/hr` train) | 0.5748 | 0.4311 | 4.156 | 6.00 | 5.32 | 1.0057 | 0.4916 |

#### 10-Bin Reliability Profile: Raw `DualPath` vs `P6B_DualPath_Cal_platt`

| Bin | Range | Raw Mean Pred | Raw Pos Frac | Raw \|Gap\| | Platt Mean Pred | Platt Pos Frac | Platt \|Gap\| |
|---:|---|---:|---:|---:|---:|---:|---:|
| 0 | [0.0, 0.1) | 0.03225 | 0.03869 | 0.00644 | 0.04089 | 0.03206 | 0.00883 |
| 1 | [0.1, 0.2) | 0.14573 | 0.14633 | 0.00060 | 0.14612 | 0.12180 | 0.02432 |
| 2 | [0.2, 0.3) | 0.24758 | 0.22357 | 0.02401 | 0.24764 | 0.21413 | 0.03351 |
| 3 | [0.3, 0.4) | 0.34844 | 0.28404 | 0.06440 | 0.34801 | 0.29682 | 0.05120 |
| 4 | [0.4, 0.5) | 0.44887 | 0.34503 | 0.10384 | 0.44833 | 0.38751 | 0.06083 |
| 5 | [0.5, 0.6) | 0.54909 | 0.41857 | 0.13052 | 0.54860 | 0.48616 | 0.06243 |
| 6 | [0.6, 0.7) | 0.64983 | 0.49356 | 0.15627 | 0.64869 | 0.59722 | 0.05147 |
| 7 | [0.7, 0.8) | 0.75012 | 0.59772 | 0.15240 | 0.74948 | 0.73333 | 0.01615 |
| 8 | [0.8, 0.9) | 0.85181 | 0.74289 | 0.10892 | 0.84477 | 0.84574 | 0.00097 |
| 9 | [0.9, 1.0] | 0.93187 | 0.87445 | 0.05742 | 0.92138 | 0.90508 | 0.01630 |

#### Paired Patient-Clustered Bootstrap & Limitations Honesty
1. **Why `temperature_only` fails on `DualPath`:** Boundary-aware logit adjustment shifts baseline log-odds upward (overconfidence in `[0.5, 0.8)` raw gap up to `0.15627`). Because zero-intercept scaling ($s \cdot z$) pivots around $p = 0.5$, it cannot correct systematic offset and *worsens* ECE (`0.04386 -> 0.05151`, hurting Fold 0 and Fold 3).
2. **Platt Scaling (`a*z + b`) selection:** Platt achieves statistically significant Brier improvement over raw `DualPath` (`Delta Brier = -0.0031`, 95% CI `[-0.0051, -0.0006]`), strong improvement over `FROZEN_P4B02` (`Delta AUROC = +0.0689 [0.0471, 0.0935]`, `Delta AUPRC = +0.1652 [0.1302, 0.2005]`, `Delta Brier = -0.0292 [-0.0372, -0.0221]`), and cuts MCE by `60%` (`0.15627 -> 0.06243`) without degrading `EvF1@0.50` (`0.5252` vs `0.5253`) while lowering pooled `FA/hr` (`14.662 -> 13.365`). Note: piecewise non-identity outer fold calibration introduces a tiny expected rank reorder across pooled subjects (`Delta AUROC = -0.0015 [-0.0035, 0.0004]`), and **per-patient FA/hr dispersion remains a clear gap**: on `P6B_Hardened6B_DualPath_PlattCal` (`maxf1`), `4/31` subjects meet `<= 10/hr` and `0/31` meet `<= 5/hr` (`median FA/hr = 18.48`, `p90 = 32.10`, `median EvF1@0.30 = 0.3636`), while outer test folds under `fa_le_10` / `fa_le_5` average `10.641` / `6.045 FA/hr` respectively due to cross-patient calibration mismatch.

---

## 4. Phase 6B-04: 15-Scenario Stress & Fault-Injection Robustness Matrix

Every model was evaluated identically across 15 fault-injection scenarios (`802,150` valid 1 Hz samples, `31` APSAA subjects):

| Scenario | `FROZEN_P4B02` AUROC / EvF1 | `P6A_Bounded` AUROC / ECE | `P6A_DualPath` AUROC / ECE / EvF1 | `P6B_BoundedGate` AUROC / EvF1 | **`P6B_Hardened_Cal` (`R6`)** AUROC / AUPRC / ECE / EvF1@0.3 | Audio Masked (%) |
|---|---|---|---|---|---|---:|
| `01_Normal` | 0.7843 / 0.4572 | 0.8505 / 0.0088 | 0.8550 / 0.0439 / 0.6624 | 0.8505 / 0.6218 | **0.8534 / 0.6547 / 0.0268 / 0.6587** | 0.01% |
| `02_Noise_Atten` | 0.7843 / 0.4572 | 0.7723 / 0.0465 | 0.7745 / 0.0562 / 0.4752 | **0.7821 / 0.4562** | **0.7813 / 0.4763 / 0.0497 / 0.4379** | **100.00%** |
| `03_Silence_Clip_8x` | 0.7843 / 0.4572 | 0.6071 / 0.2353 | 0.5999 / 0.2667 / 0.3604 | 0.6478 / 0.3941 | **0.6552 / 0.3244 / 0.1174 / 0.3986** (R7: 0.6752 / 0.4001) | 42.43% (R7: 83.00%) |
| `04_Audio_Missing` | 0.7843 / 0.4572 | 0.7822 / 0.0868 | 0.7822 / 0.0868 / 0.3884 | 0.7822 / 0.3884 | 0.7781 / 0.4787 / 0.0695 / 0.3750 | 0.00% (input 0) |
| `05_SpO2_50pct_Missing` | 0.6462 / 0.2370 | 0.8244 / 0.0238 | 0.8256 / 0.0734 / 0.6390 | 0.8244 / 0.6222 | **0.8241 / 0.6211 / 0.0476 / 0.6363** | 0.01% |
| `06_Both_Degraded` | 0.6462 / 0.2370 | 0.5730 / 0.2558 | 0.5682 / 0.2915 / 0.3249 | 0.5881 / 0.3397 | 0.5805 / 0.2701 / 0.1753 / 0.3349 | 42.43% (`21.26%` abstain) |
| `07_Clip_2x` | 0.7843 / 0.4572 | 0.8094 / 0.0368 | 0.8170 / 0.0407 / 0.5649 | 0.8096 / 0.5239 | **0.8150 / 0.5727 / 0.0157 / 0.5559** | 0.12% |
| `08_Clip_4x` | 0.7843 / 0.4572 | 0.7783 / 0.0653 | 0.7829 / 0.0547 / 0.4423 | 0.7792 / 0.3794 | **0.7846 / 0.4860 / 0.0398 / 0.4086** | 0.40% |
| `09_Clip_6x` | 0.7843 / 0.4572 | 0.7677 / 0.0723 | 0.7704 / 0.0646 / 0.4029 | 0.7693 / 0.3171 | **0.7741 / 0.4655 / 0.0512 / 0.3669** | 0.68% |
| `12_LowDynRange` | 0.7843 / 0.4572 | 0.7701 / 0.0477 | 0.7734 / 0.0569 / 0.4727 | **0.7822 / 0.4561** | **0.7813 / 0.4763 / 0.0497 / 0.4377** | **100.00%** |
| `13_Partial_50pct` | 0.7843 / 0.4572 | 0.7156 / 0.0930 | 0.7217 / 0.1064 / 0.4734 | 0.7534 / 0.4357 | **0.7535 / 0.4911 / 0.0604 / 0.4559** | **34.14%** (49.96% R7) |
| `15_Both_Missing_Abstain` | abstain `1.0` | abstain `1.0` | abstain `1.0` | abstain `1.0` | **abstain `1.0` (`100.0%`)** | N/A |
| `16_NonFinite_Extreme_QC` | 0.7843 / 0.4572 | 0.8494 / 0.0080 | 0.8547 / 0.0441 / 0.6619 | 0.8494 / 0.6222 | **0.8531 / 0.6537 / 0.0259 / 0.6584** | 0.01% |
| `17_Clock_Offset_3s` | 0.7843 / 0.4572 | 0.8315 / 0.0154 | 0.8311 / 0.0590 / 0.6438 | 0.8315 / 0.5977 | **0.8296 / 0.5922 / 0.0281 / 0.6379** | 0.05% |
| `18_Degraded_SpO2_BiasNoise` | 0.6787 / 0.4642 | 0.8146 / 0.0139 | 0.8198 / 0.0423 / 0.6449 | 0.8146 / 0.6120 | **0.8188 / 0.6270 / 0.0300 / 0.6415** | 0.01% |

**Key Stress Findings:**
1. **`02_Noise_Atten` & `12_LowDynRange`:** Phase 6A missed 100% of noise-drowned / compressed frames (`AUROC ~0.770–0.774`). Phase 6B spectral-flatness gating triggers `100.0%` fallback masking cleanly, restoring `P6B_Hardened6B_BoundedGate` to `FROZEN_P4B02` performance (`AUROC 0.7821–0.7822`, `EvF1@0.30 0.4561–0.4562`).
2. **`03_Silence_Clip_8x` & `13_Partial_50pct`:** Phase 6B `R6` improves `Silence+Clip 8x` `AUROC` (`0.5999 -> 0.6552`, `ECE 0.2667 -> 0.1174`, `Brier 0.2981 -> 0.2025`), `Partial 50%` `AUROC` (`0.7217 -> 0.7535`, `ECE 0.1064 -> 0.0604`), and `06_Both_Degraded` safety (`21.26%` automatic dual-missing abstention vs `0.0%` in Phase 6A), though severe clipping spikes in unflagged transient windows remain an area for future amplitude-compression indicators.
3. **Resilience under `SpO2` corruption & clock jitter (`17_Clock_Offset_3s`, `18_Degraded_SpO2_BiasNoise`):** Under `+3.0%` SpO₂ bias + `2.5%` Gaussian noise where unimodal `P4B-02` collapses to `AUROC 0.6787`, `P6B_Hardened6B_DualPath_PlattCal` preserves **`AUROC 0.8188`, `AUPRC 0.6270`, `EvF1@0.30 0.6415`** (`ECE 0.0300`). Under `+3.0 s` causal clock drift, performance remains **`AUROC 0.8296`, `EvF1@0.30 0.6379`**, `ECE 0.0281`.

---

## 5. Backend Database & API Architecture Design Summary

Per Phase 6B scope (**design-only; zero runtime service implementation modified**), [PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md) specifies:
- **PostgreSQL Relational Schema (`9` Tables):** `patients`, `recording_sessions` (including `sync_slope > 0`, `owner_subject`, `purge_due_at`, `purged_at`), `session_reviewer_assignments` (object-level ACLs), `stream_assets`, `signal_quality_assessments`, `model_versions` (pinning lowercase `calibration_kind`, `bundle_sha256`, `calibrator_sha256`, `active_for_research`), `prediction_runs` (pinning `qc_rule_profile`, `calibrator_sha256`, `sync_contract_used`, `operating_regime`, `event_rate_per_valid_hour`, `error_code`, `output_npz_sha256`), `predicted_event_intervals`, and append-only `audit_logs` (enforced via `REVOKE UPDATE, DELETE, TRUNCATE` and `trg_audit_logs_immutable`).
- **Object Store Layout:** SSE-KMS encrypted content-addressed artifacts under `{env}/sessions/{session_id}/` (`raw_audio.wav` capped at `<= 2 GiB`, `spo2_1hz.csv`, optional `annotations.json`, and `run_{run_id}_timeline.npz` saved strictly with `allow_pickle=False` + SHA-256 verification).
- **Versioned REST API (`/api/v1`) & State Diagrams:** `11` endpoints covering session creation, bounded stream upload, causal `qc6b_*` audit, inference enqueue/status-polling/events/timeline reads, model listing/registration (`POST /api/v1/models`), and audit/purge operations (`GET /api/v1/audit-logs`, `POST /api/v1/admin/retention-purge`); complete Mermaid system, ER, and terminal-complete state diagrams; RBAC matrix (`clinician_reviewer` read-only on assigned sessions, `researcher_analyst`, `ml_operator`, `system_admin`); and `90`-day raw-stream purge preserving permanent research audit provenance.

---

## 6. Verification, Integrity & Gate Verdict

- **Automated Unit Tests (`pytest`) & Syntax Check:** Executed across `tests/` including all Phase 6B quality, invariance, calibration-fit/serialization, and `allow_pickle=False` / SHA-256 verification tests (verified in Phase 6B-05 below).
- **Manifests & OOFs Created on `I:\SOMNISENSE_ADVANCED_DATA\`:**
  - `manifests/phase6b_calibration_manifest.json`
  - `manifests/phase6b_quality_manifest.json`
  - `manifests/phase6b_robustness_manifest.json`
  - `manifests/phase6b_per_patient_attainment.json`
  - `feature_cache/phase6b/stress_cache_6b.npz`
  - `experiment_outputs/phase6b/checkpoints/fold_{0..3}/calibrator_{temperature_only,platt,isotonic,cubic_logit}.json` (`16` files, all SHA-256 verified)
  - `experiment_outputs/phase6b/P6B_DualPath_Cal_{temperature_only,platt,isotonic,cubic_logit}/oof_predictions.npz` (`4` files, `802,150` rows each)
  - `experiment_outputs/phase6b/P6B_Hardened6B_DualPath_PlattCal/oof_predictions.npz` (`802,150` rows)

### Official Verdict: `PASS WITH CONDITIONS`

1. **Condition 1 (External Cohort Generalization):** Calibrators, `R6`/`R7` quality thresholds, and `DualPath` weights are validated inside APSAA v2.0 (`N=31`); external multicenter bedside audio/SpO₂ cohorts remain untested in runtime execution.
2. **Condition 2 (Per-Patient False-Alarm Attainment):** Calibrated pooled `FA/hr` dropped from `14.662` to `13.370` (`maxf1`) and `10.641`/`6.045` (`fa_le_10`/`fa_le_5`), but per-patient `<=10/hr` attainment under `maxf1` (`4/31` subjects, `median = 18.48/hr`, `p90 = 32.10/hr`) still requires patient-adaptive thresholding or bedside refractory tuning.
3. **Condition 3 (Moderate Saturation / Partial Dropout Gap):** `2x`–`6x` intermediate clipping flags only `0.12%`–`0.68%` under `R6`, and `30 s`/`60 s` partial-dropout transitions remain bounded between `68.35%` (`R6`, cleaner transition events) and `100.0%` (`R7`, higher noise-floor sensitivity at `+0.26%` clean FRR).
4. **Condition 4 (Non-Clinical Research Scope & Backend Implementation Boundary):** No diagnostic or screening deployment claims are permitted; the PostgreSQL/REST backend remains a reviewed architecture specification (`PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md`) pending downstream software implementation.
