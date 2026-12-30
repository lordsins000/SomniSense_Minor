# Phase 5A Audit Report — UCDDB (`raw/ucddb/`)

**Date:** 2 December 2026  
**Local Path:** `I:\SOMNISENSE_ADVANCED_DATA\raw\ucddb\`

---

## 1. Pilot vs. Full Reported Cohort

- `RECORDS` lists `50` entries (`25` overnight PSG subjects), whereas **only `2` pilot recordings (`ucddb002.rec`, `ucddb003.rec`)** plus `*_respevt.txt` and `*_stage.txt` are acquired locally.
- Phase 2 EDF header inspection (`phase2_sanitized_header_metadata.json`) confirmed `14` channels (`SpO2` `8 Hz`, `Sound` `8 Hz`, `Flow` `8 Hz`, `ECG` `128 Hz`, `EEG` `128 Hz`) with elapsed-second timestamps from redacted start times and legacy `1990s–2000s` scoring rules.

**Eligibility:** **`EXPLORATORY_ONLY`** until the remaining `23` subjects are acquired and scoring-rule harmonization is verified.
