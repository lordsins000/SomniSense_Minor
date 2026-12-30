# Phase 3E Phase Gate Decision — Modality-Specific Readiness

**Date:** 2 December 2026  
**Scope:** Absolute audio-to-PSG alignment verification for `ScienceDB 19070 V5` (`N = 50`)

---

## 1. Modality-Specific Phase-Gate Decisions

| Track | Decision | Rationale & Conditions |
|---|---|---|
| **A. Physiological-Only Supervised Preprocessing** | **PASS (READY)** | `50 / 50` patients share a `100%` verified PSG clock (`SpO2`, `HR`, `Sleep_Stage`, JSON events; `34 / 50` `Flow_DR`). Preserve `'-'` as `NaN`; apply explicit `sub_10s` and overlapping-pair target policies. |
| **B. Audio-Only Signal-Processing Readiness** | **PASS WITH CONDITIONS** | Streaming PCM decoding verified (`146 / 146` WAVs). Must handle `ADV_SDB_0019` `0.128 s` leading segment, `11` truncated `phone.wav` recordings, and `7` single-device patients without zero-padding. |
| **C. Audio-Only PSG-Supervised Training Readiness** | **HOLD / BLOCKED FOR SUB-SECOND LOCALIZATION** *(Conditional for Coarse/MIL Only)* | `0 / 50` patients have verified absolute audio-to-PSG sample-zero timestamps. Sub-second event-onset supervision from audio alone is scientifically invalid without an independent clock anchor. |
| **D. Smartphone–Recorder Relative-Alignment Readiness** | **PASS WITH CONDITIONS** | `41 / 43` dual-audio patients achieve reliable relative synchronization (`median r = 0.7581`) using `AffineClockModel` (`median drift = -328.90 ppm`). Exclude `ADV_SDB_0034`, `0035` (`ALIGNMENT_AMBIGUOUS`). |
| **E. Multimodal Audio–Physiology Supervised Window Generation** | **BLOCKED FOR STRICT ALIGNED WINDOWS** *(Conditional Restricted-Cohort / Coarse-Horizon MIL Only)* | Cannot guarantee sub-second or `<= 5 s` audio-to-PSG window alignment across the `50`-patient cohort (`0 / 50` `ABSOLUTE_AUDIO_PSG_ALIGNMENT_VERIFIED`). |

---

## 2. Recommended Defensible Research & Experimental Strategy

1. **Immediate Phase 4A Milestone (Unimodal Physiological Baseline):** Proceed first with **Physiological-Only Supervised Preprocessing & Baseline Modeling** (`N = 50` `SpO2` + `HR`, plus `34 / 50` `Flow_DR` ablation) where the PSG clock is `100%` verified.
2. **Restricted-Cohort / Coarse-Horizon Multimodal Design (Phase 4B):** Do **not** train sub-second audio-to-PSG frame-aligned models on `ScienceDB 19070` alone. For multimodal audio + physiology experiments, use **coarse-horizon (`>= 30–60 s`) or bag-level Multiple Instance Learning (MIL)** on the `11` `METADATA_ANCHORED_WITH_QUANTIFIED_UNCERTAINTY` patients (or the `7` non-truncated full dual-audio subset `0007`*, `0013`, `0020`, `0028`, `0029`, `0032`, `0041`*), explicitly incorporating random offset-jitter augmentation (`±10–30 s`) and cross-cohort validation on datasets with native synchronized audio-PSG clocks (e.g., `APSAA v2.0`).
