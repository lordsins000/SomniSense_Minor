# Phase 5B-01 Causal `3 Hz -> 1 Hz` Resampling Report

**Date:** 2 December 2026  
**Implementation:** `causal_decimate_3hz_to_1hz` in [`apsaa.py`](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/apsaa.py)  
**Audit Manifest:** [`phase5b01_apsaa_sync_and_filter_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b01_apsaa_sync_and_filter_audit.json)

---

## 1. Empirical `3 Hz` Spectrum & Sample-Hold Structure (`N = 32`)

- **Out-of-Band Energy (`>= 0.50 Hz`, above `1.0 Hz` Nyquist):** Empirical Welch PSD across APSAA subjects shows **`0.647%`** (`0.00647`) of `SpO2_EG` variance and **`0.463%`** (`0.00463`) of `Pulse_EG` variance lie in `[0.50, 1.50] Hz`.
- **Sample-Hold Dynamics:** `SpO2_EG` changes value on only `8.34%` of `3 Hz` transitions (`~4 s` average oximeter hold), and `Pulse_EG` on `13.18%` (`~2.5 s` hold).

---

## 2. Candidate Causal Filter Design (`0.0 s` Future Lookahead)

Target grid sample `t_k = k.0 s` (`3 Hz` index `i = 3k`) consumes exclusively samples at indices `<= 3k`:

| Candidate Filter | Taps / Window Span | Min Coeff (Overshoot Risk) | `0.10 Hz` | `0.35 Hz` | `0.50 Hz` | `0.75 Hz` | `1.00 Hz` | Group Delay (`s`) |
|---|---|---|---:|---:|---:|---:|---:|---:|
| **`drop_1tap`** *(raw subsample)* | `1` (`0.0 s`) | `1.000` (None) | `0.00 dB` | `0.00 dB` | `0.00 dB` | `0.00 dB` | `0.00 dB` | **`0.000 s`** |
| **`boxcar_3tap`** (`[1/3, 1/3, 1/3]`) | `3` (`[t-0.67s, t]`) | `+0.333` (None) | `-0.13 dB` | `-1.63 dB` | `-3.52 dB` | `-9.54 dB` | `-240.0 dB` | **`0.333 s`** |
| **`hamming_fir7`** *(Selected Primary)* | `7` (`[t-2.0s, t]`) | **`+0.00675` (None)** | **`-0.22 dB`** | **`-2.70 dB`** | **`-5.56 dB`** | **`-12.84 dB`** | **`-24.23 dB`** | **`1.000 s`** |
| `hamming_fir9` (`fc = 0.40 Hz`) | `9` (`[t-2.67s, t]`) | `-0.00152` (Ringing) | `-0.28 dB` | `-3.60 dB` | `-7.67 dB` | `-19.42 dB` | `-45.51 dB` | `1.333 s` |
| `butter2_iir` (`fc = 0.40 Hz`) | IIR (causal) | Non-linear phase | `-0.01 dB` | `-1.91 dB` | `-5.83 dB` | `-14.22 dB` | — | `~0.622 s` *(non-linear)* |

- **Primary Selection Rationale (`hamming_fir7`):** Strictly non-negative symmetric weights (`[0.006751, 0.066391, 0.246451, 0.360815, 0.246451, 0.066391, 0.006751]`) prevent Gibbs ringing or overshoot above `100%` `SpO2`, deliver exact integer `1.000 s` (`3.0` samples) causal group delay with linear phase inside its `[t - 2.0 s, t]` window, and attenuate aliasing bands by `-12.84 dB` (`0.75 Hz`) and `-24.23 dB` (`1.0 Hz`).
- **Missing-Sample Propagation & Boundary Rule:** Every sample outside `[50, 100]%` `SpO2` or `[25, 220] bpm` `Pulse` (`0.0` probe dropouts and `147` extreme `< 50%` samples) is marked invalid (`NaN`, `mask_3hz = 0`) prior to filtering. At `t_k = k`, normalized masked convolution divides by active tap weight mass `w_sum` and outputs valid `1 Hz` values **only** if `mask_3hz[3k] == 1` AND `w_sum >= 0.50` (`t = 0 s` boundary and the first `1 s` after any dropout recovery are masked out as `NaN`/`0.0`, preventing edge-tail amplification or gap bridging).
- **Future-Sample Invariance:** Unit tests in [`test_apsaa_reader_and_zeroshot.py`](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_apsaa_reader_and_zeroshot.py) verify exact `0.0` delta at `t <= t_cut` when mutating all `3 Hz` samples at `3 * t_cut + 1` onward across all three modes.

---

## 3. Empirical Decimation Sensitivity on Zero-Shot APSAA (`N = 32`)

| Resampling Mode | Group Delay | `P4B-01` `AUROC` | `P4B-01` `AUPRC` | `P4B-01` `EvF1@0.3` | `P4B-02` `AUROC` | `P4B-02` `AUPRC` | `P4B-02` `EvF1@0.3` |
|---|---:|---:|---:|---:|---:|---:|---:|
| **`hamming_fir7`** *(Primary)* | `1.000 s` | `0.7608` | `0.4520` | `0.3517` | `0.7835` | `0.4853` | `0.4520` |
| **`boxcar_3tap`** | `0.333 s` | `0.7663` | `0.4614` | `0.3621` | `0.7873` | `0.4933` | `0.4662` |
| **`drop_1tap`** | `0.000 s` | `0.7689` | `0.4661` | `0.3685` | `0.7887` | `0.4966` | `0.4746` |

**Interpretation:** Unsmoothed `drop_1tap` preserves exact step transitions matching the unsmoothed `1 Hz` integer training traces of `ScienceDB 19070` (`+0.0052` to `+0.0081 AUROC`, `+0.0226` `P4B-02 Event F1@0.30` over `hamming_fir7`) because `< 0.65%` high-frequency oximetry energy produces negligible aliasing while `1.0 s` FIR smoothing slightly softens transitions. Both conservative anti-aliased `hamming_fir7` (`primary`) and zero-delay `drop_1tap` confirm consistent cross-cohort behavior without altering conclusions.
