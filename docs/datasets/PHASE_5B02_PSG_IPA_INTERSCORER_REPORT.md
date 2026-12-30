# Phase 5B-02 Task F — `PSG-IPA` Inter-Scorer Respiratory Disagreement Report

**Date:** 3 December 2026  
**Dataset:** `I:\SOMNISENSE_ADVANCED_DATA\psg-ipa-1.0.0.zip` (`CC BY 4.0`, PhysioNet `10.13026/esx0-nw71`)  
**Scope:** Full respiratory annotation set (`Resp_events/Annotations/`: `5` subjects `SN1`–`SN5` × [`12` manual + `12` semiauto + `1` auto] = `125` `.txt` files)  
**Manifest:** [`phase5b02_psgipa_interscorer.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b02_psgipa_interscorer.json)

---

## 1. Cohort-Wide Inter-Scorer Agreement (`330` Manual Pairs & `60` Manual–Auto Pairs)

Total respiratory annotations parsed across all `125` files: `Obstructive apnea = 5,033`, `Hypopnea = 3,774`, `Central apnea = 2,293`, `Mixed apnea = 1,217`, `Central hypopnea = 176`, `RERA = 3`.

| Comparison Tier (`5` Subjects) | Pairs (`N`) | Pairwise `F1` Any Overlap (`Mean ± SD`) | Pairwise `F1 @ IoU>=0.3` (`Mean / Med`) | Pairwise `F1 @ IoU>=0.5` (`Mean / Med`) | `|ΔOnset|` `Med / p90 / Mean` (`s`) | `|ΔOffset|` `Med / p90 / Mean` (`s`) | `|ΔDur|` `Med / p90 / Mean` (`s`) | Matched Type Agree (`%`) |
|---|---:|---|---|---|---|---|---|---:|
| **`Manual vs Manual`** | `330` | **`0.6685 ± 0.2183`** | **`0.6587 / 0.6545`** | **`0.6241 / 0.5921`** | `1.50 / 5.50 / 2.44` | `0.90 / 3.40 / 1.70` | `2.20 / 7.50 / 3.42` | **`81.81%`** |
| **`Semiauto vs Semiauto`** | `330` | `0.7346 ± 0.1788` | `0.7293 / 0.7074` | `0.6889 / 0.6609` | `0.00 / 2.80 / 1.06` | `0.00 / 1.30 / 0.68` | `0.00 / 4.85 / 1.54` | `85.16%` |
| **`Manual vs Auto`** | `60` | `0.5986 ± 0.2189` (`med 0.5446`) | `0.5875 / 0.5439` | `0.5318 / 0.4544` | `1.70 / 8.64 / 3.37` | `0.71 / 3.56 / 1.83` | `2.47 / 11.49 / 4.71` | `70.20%` |

---

## 2. Per-Subject Disagreement & Event-Type Confusion Breakdown

| Subject | `Manual` Event Count Range (`12` Scorers) | `Manual F1@0.30` | `Manual F1@0.50` | `|ΔOnset| Med / p90` (`s`) | `|ΔDur| Med / p90` (`s`) | Type Match (`%`) |
|---|---|---:|---:|---|---|---:|
| **`SN1`** | `27–38` | `0.8164` | `0.8069` | `1.0 / 3.7` | `2.0 / 6.0` | `82.28%` |
| **`SN2`** | `8–33` *(4x scorer spread)* | `0.5135` | `0.4572` | `1.5 / 4.6` | `2.8 / 11.8` | `63.58%` |
| **`SN3`** | `273–341` | **`0.9424`** | **`0.9355`** | `1.5 / 5.5` | `2.1 / 6.9` | `81.51%` |
| **`SN4`** | `1–38` | **`0.4835`** | **`0.4326`** | `2.1 / 6.59` | `4.0 / 16.3` | `78.77%` |
| **`SN5`** | `25–101` | `0.5379` | `0.4883` | `1.7 / 6.0` | `2.8 / 11.53` | `90.45%` |

- **Primary Event-Type Disagreements (`Manual vs Manual`, `26,015` matched pairs):**
  - `Mixed apnea <-> Obstructive apnea`: `1,758` pairs (`6.76%`).
  - `Hypopnea <-> Obstructive apnea`: `846` pairs (`3.25%`).
  - `Central apnea <-> Obstructive apnea`: `824` pairs (`3.17%`).
  - `Central apnea <-> Mixed apnea`: `712` pairs (`2.74%`).
  - `Central hypopnea <-> Hypopnea`: `428` pairs (`1.65%`).

---

## 3. Research Benchmark Interpretation for SOMNISENSE ADVANCED

1. **Human Inter-Scorer Ceiling on Boundary Localization:** Even across `12` human technologists reviewing full Type-I PSG (`EEG + Flow + Efforts + SaO2`), mean pairwise `F1@0.30` is **`0.6587`** (`0.4835`–`0.9424` across subjects) and `|ΔOnset|` spans `1.5–5.5 s` (`90th` percentile). This contextualizes why wearable oximetry localization (`P4B-02` `EvF1@0.30 = 0.5577` on `19070`, `P4B-03 +Flow_DR = 0.7017`) cannot exceed human PSG boundary determinism at `IoU >= 0.50`.
2. **Label Subtyping Caution:** `18.19%` of matched respiratory pairs disagree on subtype (`Obstructive` vs `Mixed` vs `Central` vs `Hypopnea`), reinforcing our binary obstructive-event grouping in external validation unless dual respiratory-effort belts (`Thorax/Abdomen`) are explicitly modeled.
3. **Usage Scope:** `PSG-IPA` (`N = 5` respiratory subset, `20` total EDFs) serves strictly as an **inter-scorer uncertainty & robustness reference**, not an external training or primary wearable validation cohort.
