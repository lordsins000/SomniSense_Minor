# Phase 3E Alignment Eligibility Matrix — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Source Manifest:** [`phase3e_absolute_alignment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase3e_absolute_alignment_manifest.json)

---

## 1. Cohort-Level Eligibility Summary (`N = 50`)

| Research / Engineering Use Case | Eligible Cohort | Excluded / Restricted | Required Guardrails |
|---|---:|---|---|
| **Physiological-Only Supervised (`SpO2` + `HR` + `Sleep_Stage`)** | **50 / 50** | `0` | Preserve `'-'` as `NaN` (no zero-padding); mask high `HR` missingness (`up to 97.85%`); exclude `32` sub-10s events from positive targets. |
| **Physiological-Only with `Flow_DR` Ablation** | **34 / 50** | `16` missing `Flow_DR` | `2 Hz` sampling confirmed; identical PSG clock verified. |
| **Audio-Only Unsupervised / Self-Supervised / Acoustic QC** | **50 / 50** (with device masks) | `0` (`48` phone, `45` recorder) | Handle `ADV_SDB_0019` `0.128 s` leading segment; flag `11` truncated `phone.wav` recordings (`< 90%` PSG). |
| **Smartphone–Recorder Relative Synchronization** | **41 / 43** dual-audio | `2` (`0034`, `0035`) + `7` single-device | Use `AffineClockModel` (`t_ref = offset + rate * t_audio`) on `29` drift-affected recordings (`lag_spread > 5 s`). |
| **Strict Sub-Second Audio–PSG Supervised Windows** | **0 / 50** | **50 / 50** | **Blocked:** `0 / 50` have verified sample-zero audio timestamps or unambiguous `Flow_DR` anchoring. |
| **Coarse-Horizon (`>= 30–60 s`) / Bag-Level MIL Audio+PSG Exploration** | **11 / 50** (or **7 / 50** full dual-audio) | `39 / 50` (or `43 / 50`) | Restricted to `METADATA_ANCHORED_WITH_QUANTIFIED_UNCERTAINTY` (`7` full dual-audio: `0007`*, `0013`, `0020`, `0028`, `0029`, `0032`, `0041`*; `4` recorder-primary with truncated phone: `0002`, `0005`, `0006`, `0021`), with `+86,400 s` unwrap on `*` and explicit offset-jitter tolerance. |

---

## 2. Special-Handling Patient Groups

- **Midnight-Rollover Unwrap Required (`n = 4`):** `ADV_SDB_0007`, `ADV_SDB_0015`, `ADV_SDB_0041`, `ADV_SDB_0047` (`record_start` pre-midnight, `psg_start` post-midnight; apply `+86,400 s` via `unwrap_psg_minus_record_start`).
- **Truncated `phone.wav` (`< 90%` PSG coverage, `n = 11`):** `ADV_SDB_0001`, `0002`, `0003`, `0004`, `0005`, `0006`, `0021`, `0022`, `0023`, `0024`, `0025` (`21,299–22,257 s`).
- **Single-Device Audio Only (`n = 7`):** Recorder-only (`0011`, `0017`); Phone-only (`0012`, `0022`, `0023`, `0024`, `0025`).
- **Segmented Recorder Boundary Anomaly (`n = 1`):** `ADV_SDB_0019` (`recorder_1.wav` = `0.128 s`).
- **Ambiguous Dual-Audio Alignment (`n = 2`):** `ADV_SDB_0034`, `ADV_SDB_0035` (`mean_r < 0.25`, `lag_spread >= 110 s`).
