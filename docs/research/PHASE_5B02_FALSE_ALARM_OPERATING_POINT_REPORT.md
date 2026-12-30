# Phase 5B-02 Task C — False-Alarm vs. Detection Trade-Off Report

**Date:** 3 December 2026  
**Cohort:** `APSAA v2.0` (`N = 32`, `229.461` evaluation hours, `8,114` evaluable obstructive events)  
**Manifest:** [`phase5b02_adaptation_and_sensitivity.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b02_adaptation_and_sensitivity.json)

---

## 1. Held-Out Operating-Point Frontier (`TARGET_DOMAIN_ADAPTED`, Platt OOF, `merge_gap = 0 s`)

| Smooth (`s`) | `(t_enter, t_exit)` | `EvSens@0.3` | `EvPrec@0.3` | `EvF1@0.3` | `EvF1@0.5` | `FA/hr@0.3` | Delay (`s`) | Frag Ratio | AnyHit (`%`) | Patients `FA<=10` (`%`) | Patients `FA<=5` (`%`) | Patients `Sens>=0.40` (`%`) |
|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| `1` | `(0.35, 0.20)` | `0.4396` | `0.4273` | `0.4334` | `0.1948` | `20.831` | `3.0` | `1.1612` | `89.67%` | `9.4%` (`3/32`) | `0.0%` (`0/32`) | `46.9%` |
| `1` | `(0.40, 0.25)` | **`0.5011`** | `0.4643` | **`0.4820`** | `0.2326` | `20.448` | `5.0` | `1.1502` | `84.69%` | `12.5%` (`4/32`) | `3.1%` (`1/32`) | **`62.5%`** |
| `1` | `(0.45, 0.30)` | `0.4818` | `0.4814` | **`0.4816`** | **`0.2369`** | `18.352` | `6.0` | `1.1149` | `77.15%` | `18.8%` (`6/32`) | `6.2%` (`2/32`) | `56.2%` |
| `1` | `(0.50, 0.35)` | `0.4236` | `0.4942` | `0.4562` | `0.2213` | `15.327` | `8.0` | `1.0792` | `67.50%` | `31.2%` (`10/32`) | `12.5%` (`4/32`) | `34.4%` |
| `1` | `(0.55, 0.40)` | `0.3471` | `0.5119` | `0.4137` | `0.1860` | `11.701` | `8.0` | `1.0501` | `55.40%` | `53.1%` (`17/32`) | `18.8%` (`6/32`) | `21.9%` |
| `1` | `(0.60, 0.45)` | `0.2395` | **`0.5123`** | `0.3264` | `0.1312` | **`8.062`** | `9.0` | `1.0276` | `39.34%` | **`68.8%` (`22/32`)** | `43.8%` (`14/32`) | `12.5%` |
| `1` | `(0.65, 0.50)` | **`0.1203`** | `0.4969` | **`0.1937`** | `0.0641` | **`4.306`** | `10.0` | `1.0130` | `20.83%` | `93.8%` (`30/32`) | **`68.8%` (`22/32`)** | **`0.0%` (`0/32`)** |
| `1` | `(0.70, 0.55)` | `0.0338` | `0.4676` | `0.0630` | `0.0145` | `1.360` | `11.0` | `1.0039` | `6.29%` | `100.0%` | `90.6%` (`29/32`) | `0.0%` |
| `5` | `(0.45, 0.30)` | `0.4206` | `0.4366` | `0.4285` | `0.1915` | `19.193` | `6.0` | `1.1312` | `75.23%` | `15.6%` | `9.4%` | `37.5%` |

---

## 2. Calibration-Fold Constrained Operating Points & Feasibility Findings

- **Strict Calibration-Fold Selection (`TARGET_DOMAIN_ADAPTED`):**
  - **`Max-F1`:** `Event F1@0.30 = 0.4763` (`EvSens = 0.4802`, `EvPrec = 0.4725`, `FA/hr = 18.953`); only `15.6%` (`5 / 32`) achieve `FA <= 10` and `6.2%` (`2 / 32`) achieve `FA <= 5`.
  - **`Constrained FA <= 10/hr`:** Cohort achieves `8.062 FA/hr` (`68.8%` `<= 10/hr`, `43.8%` `<= 5/hr`), but **`Event Sensitivity` drops by half (`0.4802 -> 0.2397`)**, `Detection Delay` increases (`+6.0 -> +9.0 s`), and only `12.5%` (`4 / 32`) maintain `EvSens >= 0.40`.
  - **`Constrained FA <= 5/hr`:** Cohort achieves `4.306 FA/hr` (`68.8%` `<= 5/hr`, `93.8%` `<= 10/hr`), but **`Event Sensitivity` collapses to `0.1203`** (`AnyHit 20.83%`, `EvF1@0.30 = 0.1937`, **`0 / 32` patients reach `EvSens >= 0.40`**).
- **Root Cause:** Smooth `1 s` hysteresis (`smooth_s=1`) uniformly outperforms `smooth_s=5` (which blurs event boundaries and depresses `EvF1@0.30`). Because `SpO2`-only trajectories lack breathing-phase onset cues and exhibit baseline hypoxemia fluctuations in APSAA, raising `t_enter >= 0.60` suppresses false alarms only by discarding moderate events. **`< 5 FA/hr` cannot be met clinically or operationally with `SpO2` alone.**
