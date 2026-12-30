# Phase 5A Audit Report — PSG-IPA (`psg-ipa-1.0.0.zip`)

**Date:** 2 December 2026  
**Archive:** `I:\SOMNISENSE_ADVANCED_DATA\psg-ipa-1.0.0.zip` (`2,250.88 MB`, `1,026` files)  
**License:** `CC BY 4.0` (`LICENSE.txt`)

---

## 1. Structure & EDF Channel Heterogeneity

- Organized into `4` annotation directories (`EEG_arousals`, `Limb_movements`, `Resp_events`, `Sleep_stages`: `255` files each) plus `RECORDS`, `subject-info.txt`, `SHA256SUMS.txt`, and `2` `.xml` quickcheck files.
- Sampling `20` signal `.edf` headers confirms all `20` contain `Resp nasal`, `Resp chest`, `Resp abdomen`, `SaO2`, and `ECG`, **while EEG montages differ across subjects** (`17` use `EEG C4-M1`, `3` use `EEG Cz-M1`) and `500` `.edf` files are EDF+ annotation-only files (`0` signal channels).
- `Resp_events/Annotations/` provides multi-scorer `.txt` logs (`Date, Time, Recording onset, Duration, Annotation, Linked channel`) enabling direct inter-scorer disagreement quantification.

**Eligibility:** **`ANNOTATION_ROBUSTNESS`** (inter-scorer agreement & annotation uncertainty quantification; not primary wearable `SpO2+HR` OOF validation).
