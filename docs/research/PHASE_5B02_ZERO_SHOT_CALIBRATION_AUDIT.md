# Phase 5B-02 Task A — APSAA Zero-Shot Calibration Shift Investigation

**Date:** 3 December 2026  
**Locked Reference:** `P4B-02 CausalCNN1D (SpO2-only)` (`APSAA N = 32` zero-shot vs `ScienceDB 19070 V5 N = 50` OOF)  
**Manifest:** [`phase5b02_calibration_and_annotation_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b02_calibration_and_annotation_audit.json)

---

## 1. Executive Separation: Discrimination vs. Calibration vs. Operating Point

- **Discrimination (`Ranking`) Transfers Reasonably Well:** `P4B-02` achieves pooled `1 Hz AUROC = 0.7835` (`0.7934` on source `19070`), `AUPRC = 0.4853` (`0.4887` on source), and **calibration slope = `1.0624`** (`0.9582` on source), proving that relative event log-odds ordering remains intact across cohorts.
- **Calibration (`Intercept`) Shifts Sharply:** Mean predicted probability on APSAA is **`0.3009`** against an empirical positive prevalence of **`0.2331`** (`+6.78 percentage points` excess), producing **`ECE = 0.06785`** (`8.5x` source `ECE = 0.00802`), `Brier = 0.1525` (`0.1350` source), `LogLoss = 0.4602` (`0.4213` source), and **`calibration-in-the-large` logit offset = `-0.4279`** (`logistic intercept = -0.3981` vs `-0.0734` source).
- **Operating Point Fails Under Fixed Source Thresholds:** Because predicted probabilities shift upward, `24.92%` of APSAA seconds cross `p >= 0.45` (`14.28%` on ScienceDB) and `20.04%` cross `p >= 0.50` (`11.16%` on ScienceDB), inflating hysteresis false alarms from **`8.204 FA/hr` -> `21.328 FA/hr`**.

---

## 2. Quantified Cross-Cohort Distribution & Reliability Comparison

| Metric / Feature | `ScienceDB 19070` OOF (`N = 50`, `1,559,348 s`) | `APSAA v2.0` Zero-Shot (`N = 32`, `826,060 s`) | Shift Diagnosis |
|---|---:|---:|---|
| **Clean Non-Event (`y=0`) $\text{SpO}_2$ Mean / SD / Med** | `92.957%` / `3.949%` / `94.0%` | `91.519%` clean patient mean / `92.00%` med *(patient range `84.32%–95.00%`)* | **APSAA rests `~1.5%–2.2%` lower**, triggering `-0.5 SD` under source standardization (`92.84%, 4.11%`). |
| **Predicted Score `p` Mean / SD / Median** | `0.2162` / `0.1888` / `0.1510` | `0.3009` / `0.2046` / `0.2677` | Global right-shift across non-events. |
| **Score `[p10, p25, p75, p90]`** | `[0.0343, 0.0626, 0.3234, 0.5213]` | `[0.0546, 0.1190, 0.4493, 0.6197]` | `p75` sits directly on frozen `t_enter = 0.45`. |
| **Logistic Slope / Intercept** | `0.9582` / `-0.0734` | **`1.0624` / `-0.3981`** | Near-unit slope; shift is primarily an additive logit offset (`-0.4279`). |
| **`ECE` / `MCE` (`10` bins)** | `0.00802` / `0.14572` | **`0.06785` / `0.15898`** | Overprediction across all bins `0.0–0.8`. |

### Reliability Curve Comparison (`10` Uniform Probability Bins)

| Bin | `19070` Mean Pred | `19070` Emp Pos Rate | `19070` Gap | `APSAA` Count (%) | `APSAA` Mean Pred | `APSAA` Emp Pos Rate | `APSAA` Gap |
|---|---:|---:|---:|---:|---:|---:|---:|
| `[0.0, 0.1)` | `0.0538` | `0.0518` | `0.0020` | `180,551` (`21.86%`) | `0.0589` | `0.0113` | `0.0476` |
| `[0.1, 0.2)` | `0.1466` | `0.1531` | `0.0065` | `135,541` (`16.41%`) | `0.1505` | `0.0935` | `0.0570` |
| `[0.2, 0.3)` | `0.2471` | `0.2397` | `0.0075` | `140,720` (`17.04%`) | `0.2493` | `0.2213` | `0.0280` |
| `[0.3, 0.4)` | `0.3468` | `0.3443` | `0.0026` | `116,012` (`14.04%`) | `0.3476` | `0.2894` | `0.0582` |
| `[0.4, 0.5)` | `0.4472` | `0.4557` | `0.0085` | `87,678` (`10.61%`) | `0.4473` | **`0.3424`** | **`0.1049`** |
| `[0.5, 0.6)` | `0.5490` | `0.5485` | `0.0006` | `69,717` (`8.44%`) | `0.5489` | **`0.4132`** | **`0.1357`** |
| `[0.6, 0.7)` | `0.6454` | `0.5913` | `0.0541` | `66,361` (`8.03%`) | `0.6493` | `0.5383` | `0.1110` |
| `[0.7, 0.8)` | `0.7368` | `0.6348` | `0.1019` | `29,280` (`3.54%`) | `0.7316` | `0.6296` | `0.1020` |
| `[0.8, 0.9)` | `0.8114` | `0.6656` | `0.1457` | `200` (`0.02%`) | `0.8090` | `0.6500` | `0.1590` |

---

## 3. Patient-Level Drivers, Signal Quality & Sleep-Stage Check (`N = 32`)

- **Clean $\text{SpO}_2$ Baseline Drives Overprediction:** Across `32` patients, median non-event $\text{SpO}_2$ correlates strongly and negatively with mean predicted probability (`Spearman r = -0.6841`, `p = 2e-5`; `Pearson r = -0.6847`).
- **False-Alarm Rate Correlates with Disease Severity & Mean Score:** `FA/hr` correlates with `obstructive_ahi` (`Spearman r = +0.4685`, `p = 0.00685`; `Pearson r = +0.5077`) and `mean_pred_prob` (`Spearman r = +0.4501`, `p = 0.00973`), whereas `SpO2` valid coverage (`91.08%–100.0%`) shows no significant linear relationship (`Spearman r = -0.1334`, `p = 0.467`) because APSAA probe dropouts are rare and short (`10,046` zero samples at `3 Hz` total).
- **Per-Patient Oracle Threshold Heterogeneity (Diagnostic Only):** Even if threshold is inspected per patient retrospectively (`1 Hz F1`), optimal cutoffs span `[0.200, 0.625]` (`median 0.312`, `IQR 0.225–0.381`), demonstrating substantial inter-patient severity and baseline variation across `N = 32`.
- **Sleep-Stage Availability Check:** Verified that `APSAA v2.0` is cardiorespiratory polygraphy containing **zero EEG channels and zero sleep-stage annotations (`W/N1/N2/N3/REM`)**; therefore, wake-vs-sleep (`W`/`N1`) false-alarm decomposition cannot be assessed on APSAA.
