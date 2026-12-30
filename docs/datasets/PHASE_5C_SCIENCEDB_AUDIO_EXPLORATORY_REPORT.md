# Phase 5C-E — `ScienceDB 19070 V5` Isolated Audio Exploratory Report (`EXPLORATORY ONLY`)

**Date:** 3 December 2026  
**Governance Status:** **`LABEL_INDEPENDENT_ONLY` Cohort (`48/50` + `2/50` `ALIGNMENT_UNCERTAIN`; `0/50` Sub-Second Supervised Eligible)** — Strictly isolated from `APSAA v2.0`, zero pooling, zero sub-second PSG label claims.  
**Manifests:** [`phase5c_audio_availability_and_sync.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_audio_availability_and_sync.json), [`phase5c_sciencedb_exploratory.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5c_sciencedb_exploratory.json)

---

## 1. Cohort-Wide Audio Quality & Feature Distribution Shift (`40–1,900 Hz` Shared Band)

Cross-checking `ScienceDB 19070` (`8,000 Hz` recorder streams across `22` sampled nights: all `11` Phase 3E `METADATA_ANCHORED` + `11` `RELATIVE_AUDIO_ALIGNMENT_ONLY`) against `APSAA v2.0` (`4,000 Hz` close-mic polygraph audio):

| Causal `30 s` Acoustic Feature (`40–1,900 Hz`) | `APSAA v2.0` Median (`IQR`) | `ScienceDB 19070` Recorder Median (`IQR`) | Cross-Cohort Shift Finding |
|---|---:|---:|---|
| **`log_rms_30s_mean`** | `-7.1270` (`-7.419` to `-6.792`) | **`-4.8647`** (`-7.108` to `-4.704`) | Higher ambient floor in digital room recorder (`+2.26` log-units). |
| **`db_30s_iqr_proxy` (`p90–p10 dB`)** | **`14.719 dB`** (`7.386–24.153`) | **`2.221 dB`** (`1.491–5.699`) | **`6.6x` narrower dynamic range** (`LOW_DYNAMIC_RANGE` noise floor). |
| **`log_rms_30s_std`** | `0.7740` (`0.445–1.101`) | `0.1464` (`0.075–0.355`) | **`5.3x` smaller envelope variability**. |
| **`mod_breath_pow_30s`** | `0.3102` (`0.098–0.722`) | **`0.0102`** (`0.002–0.068`) | **`30x` attenuated cyclic breathing modulation**. |
| **`mod_apnea_pow_30s`** | `0.1083` (`0.043–0.247`) | **`0.0066`** (`0.002–0.023`) | **`16x` attenuated apnea-cycle modulation**. |
| **`snore_burst_frac_30s`** | `0.1417` (`0.058–0.250`) | **`0.0000`** (`0.000–0.067`) | Most `30 s` windows remain below `+6 dB` SNR trigger threshold. |
| **`spec_centroid_30s_mean`** (`Hz`) | `301.84` (`255.3–369.4`) | `298.80` (`233.9–392.0`) | Frequency center agrees; amplitude dynamics differ markedly. |

---

## 2. Anchored `N = 11` Sub-Cohort Coarse `30 s` Exploratory Check (`NOT SUPERVISED BENCHMARK`)

Evaluating non-overlapping `30 s` coarse bags (`10,382` valid bags, positive prevalence `34.23%`, bag occupancy `>= 10 s`, mapped solely via coarse `record_start` anchor on the `11` Phase 3E `METADATA_ANCHORED_WITH_QUANTIFIED_UNCERTAINTY` patients, carrying unverified `±few s` device-start uncertainty):

- **In-Domain `4`-Fold Patient-Grouped `CatBoost_30s` (`N = 11`):** **`AUROC = 0.7006`**, **`AUPRC = 0.5499`** (substantial above-chance signal `0.3423`, even under `2.2 dB` `30 s` dynamic range and coarse anchoring).
- **Direct Zero-Shot `APSAA -> ScienceDB` (`CatBoost_30s`, `N = 11`):** **`AUROC = 0.6148`**, **`AUPRC = 0.4330`** (`-0.0858 AUROC` drop due to the `16x–30x` modulation-amplitude shift and ambient noise floor).

### Conclusion on `ScienceDB 19070` Audio Role
1. **`0 / 50` sub-second verified alignment** prevents using `ScienceDB 19070` for frame-level (`1 Hz`) audio training or early fusion.
2. Far-field room-recorder dynamic range compression (`2.2 dB` median `30 s` IQR vs `14.7 dB` in APSAA) means **blindly pooling APSAA + ScienceDB or transferring unnormalized energy thresholds fails**. Future ScienceDB audio use requires device-specific ambient noise normalization or self-supervised / MIL representation learning strictly separated from `1 Hz` PSG fusion.
