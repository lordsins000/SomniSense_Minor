# Phase 3E Absolute Audio-to-PSG Alignment Report — ScienceDB 19070 V5

**Date:** 2 December 2026  
**Cohort:** `ScienceDB_19070.zip` (`N = 50` patients, `146` WAV files, `0` extraction, `0` caches)  
**Sanitized Manifest:** [`phase3e_absolute_alignment_manifest.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase3e_absolute_alignment_manifest.json)  
**Reader & Classifier:** [`sciencedb19070.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/sciencedb19070.py)

---

## 1. Executive Summary

Across all `50` patients in `ScienceDB 19070 V5`, **sub-second absolute audio-to-PSG alignment cannot be verified for any patient (`0 / 50`)**. While the PSG physiological clock (`SpO2`, `HR`, `Flow_DR`, `Sleep_Stage`) and JSON annotations share a `100%` consistent unwrapped seconds-from-midnight reference, and while smartphone-to-recorder *relative* synchronization is empirically strong across `41 / 43` dual-audio recordings, neither file metadata nor `Flow_DR` physiological cross-correlation establishes an exact sample-zero PSG timestamp for `phone.wav` or `recorder.wav`.

---

## 2. What Is Verified, Estimated, Uncertain, and Not Identifiable

| Component | Status | Observed Evidence (`N = 50`) |
|---|---|---|
| **PSG Reference Clock** (`SpO2`, `HR`, `Flow_DR`, `Sleep_Stage`, JSON `events` / `awake_intervals`) | **Verified** | `0 / 50` start-time mismatches across physiological CSVs and sleep-stage epochs; identical unwrapped seconds-from-midnight clock. |
| **JSON `record_start` Semantics** | **Verified Structure / Uncertain Audio Sample-Zero** | `0 / 50` fractional seconds (strictly 1 s integer); `48 / 50` non-zero `mod 60`; `50 / 50` unwrapped `(psg_start - record_start)` values are **exact multiples of `30.0 s`** (`+480 s` to `+13,290 s`), including `4` midnight-rollover cases (`ADV_SDB_0007`, `0015`, `0041`, `0047`) requiring `+86,400 s` unwrap. No device attribution (`phone` vs `recorder`). |
| **WAV Header Timestamps** | **Verified Absent** | `146 / 146` WAV files contain strictly `fmt `, `LIST` (`INFO:ISFT = Lavf61.1.100`), and `data` chunks — **zero** `bext`, `iXML`, or embedded sample-zero timestamps. |
| **Smartphone–Recorder Relative Sync** | **Verified Relative Only (`41 / 43`)** | Dual-audio `mean_r`: `0.2189–0.8643` (median `0.7581`); `beginning` window relative lag: `-8 s` to `+19 s` (`26 / 43` have `|lag| > 1 s`); `phone` vs `recorder` durations differ by `> 5 s` in `42 / 43` patients (`-35,084 s` to `+20,720 s`). Both devices cannot share an exact `record_start` sample-zero. |
| **Audio-to-`Flow_DR` Empirical Anchor** | **Insufficient / Ambiguous** | Across `31` non-wrap evaluable `Flow_DR` patients: `mean_r = 0.0847–0.4749` (median `0.2140`), `lag_spread = 0–108 s` (median `39.0 s`, only `5 / 31 <= 5 s`). Across `3` unwrapped midnight-wrap `Flow_DR` patients (`0015`, `0041`, `0047`): `mean_r = 0.2642–0.3622`, `second_peak_ratio = 0.55–0.96`, `lag_spread = 84–109 s`. |
| **Per-Device Drift Relative to PSG** | **Not Identifiable** | Only *relative* smartphone-to-recorder drift (`median -328.90 ppm`, `lag_spread 0–79 s`) is observable; individual device drift relative to PSG cannot be isolated from available signals or metadata. |

---

## 3. Reassessment of Phase 3D `METADATA_CONFIRMED_AND_EMPIRICALLY_SUPPORTED` (`n = 9`)

In Phase 3D, `9` patients (`ADV_SDB_0002`, `0005`, `0006`, `0013`, `0020`, `0021`, `0028`, `0029`, `0032`) were classified as `METADATA_CONFIRMED_AND_EMPIRICALLY_SUPPORTED` based on dual-audio `mean_r >= 0.40`, `lag_spread <= 5 s`, and `>= 90%` combined coverage. Phase 3E reassessment demonstrates that **none of these `9` patients have verified absolute audio-to-PSG alignment**:
- All `9` lack embedded WAV timestamps and have non-zero `beginning` phone-vs-recorder lag (`-3 s` to `+1 s`).
- `4` of the `9` (`ADV_SDB_0002`, `0005`, `0006`, `0021`) have truncated `phone.wav` recordings (`21,299–22,257 s`, `< 90%` of PSG duration), with `15,596–35,084 s` duration discrepancy versus `recorder.wav`.
- Accordingly, Phase 3E reclassifies these `9` patients (plus `2` midnight-wrap low-drift patients `0007`, `0041`) as **`METADATA_ANCHORED_WITH_QUANTIFIED_UNCERTAINTY`**, preserving the historical Phase 3D manifest unchanged.

---

## 4. Phase 3E Cohort Classification (`N = 50`)

| Phase 3E Classification | Count | Patients | Meaning for Absolute Audio–PSG Alignment |
|---|---:|---|---|
| `ABSOLUTE_AUDIO_PSG_ALIGNMENT_VERIFIED` | **0** | None | Independent sample-zero timestamp or strong unambiguous `Flow_DR` anchor (`mean_r >= 0.60`, `spread <= 2 s`) absent across cohort. |
| `METADATA_ANCHORED_WITH_QUANTIFIED_UNCERTAINTY` | **11** | `0002`, `0005`, `0006`, `0007`*, `0013`, `0020`, `0021`, `0028`, `0029`, `0032`, `0041`* | Coarse `record_start` anchor (`+86,400 s` unwrap for `*`) + low dual-audio drift (`<= 5 s`), **with unverified ±few-second device-start offset** (`4` have truncated phone). |
| `RELATIVE_AUDIO_ALIGNMENT_ONLY` | **29** | `0003`, `0004`, `0008`–`0010`, `0014`, `0015`*, `0016`, `0018`, `0019`, `0026`, `0027`, `0030`, `0031`, `0033`, `0036`–`0040`, `0042`–`0046`, `0047`*, `0048`–`0050` | Dual-audio relative sync supported (`mean_r >= 0.25`), but `lag_spread > 5 s` (`6–79 s`) leaves absolute PSG alignment unverified across the night. |
| `PARTIAL_AUDIO_COVERAGE` | **8** | `0001`, `0011`, `0012`, `0017`, `0022`–`0025` | Missing `phone` (`0011`, `0017`), missing `recorder` (`0012`, `0022`–`0025`), or `< 90%` combined coverage (`0001`); absolute PSG alignment also unresolved. |
| `ABSOLUTE_ALIGNMENT_UNRESOLVED` | **0** (residual) | *(Applies to `50/50` at sub-second precision)* | Mutually exclusive residual class is `0` because all `50` fall into the classes above; `absolute_psg_subsecond_verified = False` for all `50/50`. |
| `ALIGNMENT_AMBIGUOUS` | **2** | `0034`, `0035` | Dual-audio relative sync failed (`mean_r = 0.2189`, `0.2402`; `lag_spread = 110 s`, `213 s`). |
