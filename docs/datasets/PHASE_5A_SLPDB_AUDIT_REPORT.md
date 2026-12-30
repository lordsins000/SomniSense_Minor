# Phase 5A Audit Report — MIT-BIH PSG / SLPDB (`slpdb-1.0.0.zip`)

**Date:** 2 December 2026  
**Archive:** `I:\SOMNISENSE_ADVANCED_DATA\slpdb-1.0.0.zip` (`663.08 MB`, `115` files)

---

## 1. WFDB Headers, Signal Availability & Epoch Resolution

- Contains `18` WFDB `.hea`/`.dat`/`.ecg`/`.st` recordings (`1989–1990`).
- **Missing `SO2` in Subset:** Header inspection shows `slp66`, `slp60`, `slp61` include `SO2` (`250 Hz` frame rate), whereas `slp32` (`ECG, BP, C4-A1, nasal, chest, EOG, EMG`) **lacks `SO2`**.
- **Coarse `30 s` Annotations:** `.st` files encode `30 s` epoch-level sleep/apnea tags, **not** second-level onset/offset boundaries comparable to `ScienceDB 19070`.

**Eligibility:** **`COARSE_RESOLUTION_BENCHMARK`** (`30 s` epoch-level evaluation on the `SO2`-present subset only; zero `1 Hz` boundary equivalence claims).
