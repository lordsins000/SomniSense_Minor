# Phase 5B-02 Task D — `APSAA` Causal `3 Hz -> 1 Hz` Resampling Sensitivity Report

**Date:** 3 December 2026  
**Declared Primary Preprocessing:** `hamming_fir7` (`7`-tap non-negative Hamming FIR, `fc = 0.40 Hz @ 3 Hz`, `1.000 s` group delay, `0.0 s` lookahead)  
**Model:** Frozen zero-shot `P4B-02 CausalCNN1D (SpO2-only)` (`N = 32` subjects; zero label shifting applied)  
**Manifest:** [`phase5b02_adaptation_and_sensitivity.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b02_adaptation_and_sensitivity.json)

---

## 1. Sensitivity Comparison Across Strictly Causal Decimation Modes

| Filter Mode | Group Delay (`s`) | Valid `1 Hz` Seconds | `1 Hz AUROC (95% CI)` | `1 Hz AUPRC (95% CI)` | `Brier` | `LogLoss` | `EvSens@0.3` | `EvPrec@0.3` | `EvF1@0.3` | `EvF1@0.5` | `FA/hr@0.3` | Delay (`Med / Mean s`) | Frag Ratio |
|---|---:|---:|---|---|---|---|---:|---:|---:|---:|---:|---|---:|
| **`hamming_fir7`** *(Primary)* | `1.000` | `826,060` | `0.7835` (`0.7509–0.8125`) | `0.4853` (`0.4220–0.5389`) | `0.1525` | `0.4602` | `0.4681` | `0.4370` | `0.4520` | `0.2098` | `21.328` | `+3.0 / +0.30` | `1.1631` |
| **`boxcar_3tap`** | `0.333` | `826,984` | `0.7873` (`0.7556–0.8151`) | `0.4933` (`0.4301–0.5473`) | `0.1513` | `0.4576` | `0.4848` | `0.4490` | `0.4662` | `0.2247` | `21.017` | `+4.0 / +0.30` | `1.1590` |
| **`drop_1tap`** | `0.000` | `827,576` | `0.7887` (`0.7569–0.8161`) | `0.4966` (`0.4329–0.5503`) | `0.1508` | `0.4568` | `0.4977` | `0.4537` | `0.4746` | `0.2340` | `21.154` | `+4.0 / +0.31` | `1.1565` |

---

## 2. Engineering & Spectral Interpretation

1. **Temporal Alignment & Support Boundary Differences:**
   - `hamming_fir7` introduces `1.000 s` linear causal group delay and requires `w_sum >= 0.50` support weight, masking `t = 0 s` and the first `1 s` after `SpO2 == 0` probe recovery (`1,516` fewer valid `1 Hz` boundary seconds than `drop_1tap`: `826,060` vs `827,576`, `0.18%` difference).
   - Mean matched detection delay at `IoU >= 0.30` remains practically identical across all three (`+0.30 s` for `hamming_fir7`/`boxcar_3tap` vs `+0.31 s` for `drop_1tap`), because smoothing slightly shifts which boundary triggers cross `t_enter = 0.45` (`+3.0 s` vs `+4.0 s` median).
2. **Domain-Match Mechanism:** Because `99.35%` of `SpO2_EG` spectral variance is below `0.50 Hz`, out-of-band aliasing is negligible. Unsmoothed `drop_1tap` scores slightly higher (`+0.0052 AUROC`, `+0.0226 EvF1@0.30`) purely because `P4B-02` was trained on unsmoothed `1 Hz` integer values in `ScienceDB 19070`.
3. **Policy Compliance:** Per strict experimental governance, **`hamming_fir7` remains locked** as the declared Phase 5B-01/5B-02 primary preprocessing configuration; `boxcar_3tap` and `drop_1tap` are documented strictly as sensitivity bounds rather than post-hoc filter selection on APSAA.
