# Phase 6A — Cross-Cohort Acoustic Robustness & Adaptation Report

**Date:** 3 December 2026  
**Module:** [`cross_cohort_audio.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/cross_cohort_audio.py)  
**Cross-Cohort Manifest:** [`phase6a_cross_cohort_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase6a_cross_cohort_manifest.json)

---

## 1. Strict Cohort Separation Governance

- `APSAA v2.0` (`N = 31`, close-mic smartphone audio, verified affine sync) remains the **only** supervised `1 Hz` multimodal cohort.
- `ScienceDB 19070 V5` (`N = 50`, far-field `-4.86` dBFS ambient room floor, `0/50` verified sub-second PSG alignment) and `OSASUD` (`N = 30`, stroke-unit monitor, `no` raw microphone audio) are **never pooled** into APSAA training.

---

## 2. `ScienceDB 19070 V5`: Zero-Shot vs. Causal Relative vs. Unlabeled Target Adaptation

Using `APSAA` coarse `30 s` bags (`24,976` bags, `36.55%` pos) to predict **genuinely untouched `N = 11` metadata-anchored ScienceDB coarse `30 s` bags** (`10,382` bags, `34.23%` pos), while keeping unsupervised normalization fit strictly restricted to the **`11` unanchored `RELATIVE_AUDIO_ALIGNMENT_ONLY` patients** (`14,466` unlabeled `30 s` intervals, `0` respiratory labels touched):

| Evaluation Regime (`Untouched N = 11 Anchored ScienceDB`, `30 s` Bags) | Target Labels Read | Target Data Used | `Pooled AUROC` | `Pooled AUPRC` | `Patient AUROC Med (IQR)` |
|---|---|---|---:|---:|---|
| **1. Source-Only Zero-Shot (`Raw` Features)** | None | None | `0.5929` | `0.4397` | `0.6051 (0.5683–0.6900)` |
| **2. Source-Only (`Spectral Shape` Only, No dB Level)** | None | None | `0.5862` | `0.4142` | `0.6152 (0.5767–0.6876)` |
| **3. Streaming-Compatible `600 s` Causal Trailing Norm** | None | None (`[<= t]` only) | **`0.7386`** | **`0.6213`** | `0.5834 (0.5206–0.6858)` |
| **4. Unsupervised Unlabeled `N=11` Affine Scale** | None | Unlabeled `N=11` Only | `0.6157` | `0.4256` | **`0.6188`** `(0.5941–0.6707)` |
| **5. Hybrid `600 s` Causal + Unlabeled `N=11` Scale** | None | Unlabeled `N=11` Only | `0.7366` | `0.6080` | `0.5617 (0.5306–0.6813)` |
| **6. Reference Upper Bound (`In-Domain N=11` 4-Fold CV)** | Anchored CV | Anchored CV | `0.6854` | `0.5549` | — |

### Scientific Interpretation (`Pooled` vs. `Within-Patient` Divergence)
1. **Why Causal Trailing Scaling Jumps `Pooled AUROC` (`0.5929 -> 0.7386`) Without Target Data:** Subtracting strictly trailing `[t - 600 s, t]` median offsets removes the massive `-7.13 -> -4.86` dBFS baseline room offset while normalizing dispersion cleanly boosts cross-patient AHI severity separation (`0.7386 AUROC` / `0.6213 AUPRC`).
2. **Honest Within-Patient Discrimination Limit (`0.58–0.62`):** Within individual nights, median patient AUROC stays near `0.5834` under causal trailing scaling and peaks at `0.6188` under unlabeled target affine alignment — reflecting true room-noise compression (`2.2 dB` IQR vs `14.7 dB` in APSAA) and coarse `30 s` unaligned labels (`no` `1 Hz` event claim).

---

## 3. `OSASUD` Stroke-Unit Stress Test (`N = 30`, Safe `osasud_1hz_tabular.npz` Only)

Evaluated strictly from `allow_pickle=False` [`osasud_1hz_tabular.npz`](file:///I:/SOMNISENSE_ADVANCED_DATA/processed/osasud/osasud_1hz_tabular.npz) (`961,357` rows across `30` patients; `122,252` `OSA/HYPO` rows, `23,188` excluded `CSA/MSA` rows; `805,219` clean Task B valid rows, `13.60%` positive; **zero** raw microphone audio):
- **Audio Missing Safety Verified:** `BoundedQualityGateFusion` (`4`-fold mean under `audio_mask = 0`) maintains **`gate_audio = 0.000000`** everywhere (`max gate_phys = 1.8485`) and triggers explicit **`13.79%` abstention** cleanly whenever `SpO2` probe dropouts occur simultaneously.
- **Fallback Parity & Clinical Domain Gap:** Zero-shot `FROZEN_P4B02` achieves `AUROC = 0.7403`, `AUPRC = 0.2753`, `Brier = 0.1119`; Phase 6A `BoundedGate (audio_mask = 0)` closely matches fallback at **`AUROC = 0.7395`, `AUPRC = 0.2737`, `Brier = 0.1149`**. `OSASUD` remains strictly an acute stroke-unit stress test, not general sleep-laboratory validation.
