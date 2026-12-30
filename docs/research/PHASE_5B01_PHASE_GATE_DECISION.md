# Phase 5B-01 Gate Decision — APSAA Reader & Zero-Shot Physiological Validation

**Date:** 2 December 2026  
**Scope:** Independent readiness verdicts across APSAA reader, signal compatibility, zero-shot models, audio synchronization, and Phase 5B multimodal fusion.

---

## 1. Itemized Gate Decisions (A–G)

| Dimension | Decision | Evidence & Conditions |
|---|---|---|
| **A. APSAA physiological reader readiness** | **PASS (READY)** | [`apsaa.py`](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/apsaa.py) verified across `32 / 32` subjects (`234.951 h`), zero extraction, SHA-256 unchanged, `0` non-numeric tokens, explicit `0.0` dropout masking, causal `hamming_fir7` (`0.0 s` lookahead), and `6 / 6` unit tests passing. |
| **B. `Pulse_EG` compatibility with `P4B-01` `HR` input** | **CONDITIONAL (INFERIOR ZERO-SHOT TRANSFER)** | `Pulse_EG` is genuine pulse rate in BPM (`mean 65.06` vs ScienceDB `65.23`), NOT a pulse waveform; however, oximeter coupling (`99.91%` co-dropouts with `SpO2 == 0`) and smoothing shift cause `P4B-01` (`SpO2 + Pulse_EG`) to perform significantly worse zero-shot than `P4B-02` (`SpO2` only) (`ΔAUROC = -0.0228`, `ΔAUPRC = -0.0337`, `p < 0.05`). |
| **C. APSAA zero-shot `P4B-01` eligibility** | **CONDITIONAL / DEGRADED ZERO-SHOT** | Evaluated strictly zero-shot (`AUROC 0.7608`, `AUPRC 0.4520`, `Event F1@0.3 0.3517`, `20.17 FA/hr`). Not approved for clinical or uncalibrated operating-point deployment due to `-2.18%` `SpO2` baseline shift and `Pulse_EG` domain shift. |
| **D. APSAA `SpO2`-only `P4B-02` eligibility** | **PASS (PREFERRED EXTERNAL PHYSIOLOGICAL BENCHMARK)** | Outperforms `P4B-01` on every discrimination, calibration, and event metric (`AUROC 0.7835 [0.7509–0.8125]`, `AUPRC 0.4853 [0.4220–0.5389]`, `Brier 0.1525`, `Event F1@0.3 0.4520`), though fixed source thresholds still yield `21.33 FA/hr` without cohort recalibration. |
| **E. Audio-to-physiology synchronization readiness** | **PASS FOR COARSE (`>= 10–30 s`) / HOLD FOR SUB-SECOND (`<= 1 s`)** | `Flow_EG <-> Annotations` share `0.0 s` median lag on the polygraph clock (`HIGH`), whereas `WAV <-> Snore_EG` reveals `-4.8` to `+0.3 s` (`median -1.9 s`) residual lag PLUS monotonic `-0.70 s` (`-0.50` to `-1.40 s`) early-to-late intra-night clock drift (`32 / 32` nights). Coarse MIL/window modeling is ready; sub-second alignment requires per-night affine correction. |
| **F. APSAA audio research readiness** | **READY (NON-COMMERCIAL LOCAL RESEARCH ONLY)** | `32 / 32` `4,000 Hz` mono `PCM_16` WAVs verified (`234.954 h`), `README.txt` ethics/consent confirmed, `0` corrupt headers, and `WAV` RMS surges cleanly during `Snore` intervals (`1.655x` median). Strictly local, zero redistribution. |
| **G. Phase 5B multimodal fusion readiness** | **PASS FOR COARSE-HORIZON (`>= 10–30 s`) / MIL MULTIMODAL TRACK ONLY** | External physiological validation on `APSAA v2.0` is now complete, `19070` remains the primary development cohort with quantified alignment bounds (`Phase 3E`), and `APSAA` provides a verified external synchronized cohort (`<= 5 s` residual skew). Sub-second early fusion stays on **HOLD** unless per-night affine drift correction is validated. |

---

## 2. Exact Next Research Milestone

**Next Milestone — Phase 5B-02 (Target Calibration & External Robustness Audit OR Acoustic / Coarse-Horizon Audio-Baseline Scoping):**
1. **Before multimodal fusion:** Quantify patient-level target-cohort calibration/threshold sensitivity of `P4B-02` (`SpO2`-only) on `APSAA` without contaminating the locked zero-shot benchmark, and complete the remaining Phase 5A-held cohorts (`PSG-IPA` inter-scorer bounds + `OSASUD` isolated allowlisted Parquet unpack).
2. **Parallel Stage (First Authorized Acoustic Step):** Perform **`APSAA` + `ScienceDB 19070` Unimodal Causal / Coarse-Window (`>= 10–30 s`) Audio Feature & Baseline Modeling** under strict `0.0 s` future lookahead and per-recording gain normalization before any multimodal fusion.
