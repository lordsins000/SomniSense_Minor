# Phase 5A Label Harmonization Matrix

**Date:** 2 December 2026  
**Reference Target:** `ScienceDB 19070 V5` (`>= 10 s` `OSA` + `HYPO` -> `RESPIRATORY_EVENT`; `0` `CSA`/`MSA`; `< 10 s` -> `IGNORE`)

| Dataset | Native Event Labels | Maps to `19070` Binary `RESPIRATORY_EVENT`? | Non-Mappable / Excluded Labels | Key Scoring / Resolution Caveat |
|---|---|---|---|---|
| **ScienceDB 19070** *(Ref)* | `OSA` (`4,529`), `HYPO` (`8,894`), `<10s` (`32`) | Reference (`1 Hz` + `30 s`) | `CSA`/`MSA` (`0`), `< 10 s` (`IGNORE`) | `60.94%` of `HYPO` have `< 3%` $\text{SpO}_2$ drop (Rule 1A). |
| **APSAA v2.0** | `Obstructive Apnea` (`4,713`), `Hypopnea` (`3,404`), `Central` (`221`), `Mixed` (`369`), `No Effort` (`661`), `Desaturation` (`9,139`), `Snore` (`5,950`) | **Yes** (`Obstructive Apnea + Hypopnea >= 10 s`; `Central/Mixed` tracked separately) | `Desaturation` & `Snore` **never** mapped to respiratory events | `3 Hz` `SpO2_EG`/`Pulse_EG` -> `1 Hz` causal decimation. |
| **PSG-IPA** | Multi-scorer `.txt` respiratory & arousal annotations | **Inter-scorer only** (`ANNOTATION_ROBUSTNESS`) | Non-respiratory limb/arousal events | Multiple scorers allow agreement/uncertainty bounds. |
| **UCDDB** | `respevt.txt` (`OSA`/`CSA`/`HYPO` legacy) | **Exploratory only** (`2/25` local) | Legacy R&K discrepancies | Only `2` subjects locally acquired. |
| **MIT-BIH SLPDB** | `.st` `30 s` epoch apnea/hypopnea tags | **Coarse `30 s` only** (`SO2`-present subset) | Records missing `SO2` (`slp32`) | Epoch-level `30 s` tags cannot match `1 Hz` boundaries. |
| **OSASUD** | `event`, `anomaly` (`DataFrame` columns) | **Pending isolated schema audit** | Unverified until allowlisted unpack | Stroke-unit clinical domain shift. |
