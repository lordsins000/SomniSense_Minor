# Phase 5B-02 Task F — `OSASUD` Static Inspection, Controlled Conversion & Schema Report

**Date:** 3 December 2026  
**Raw Source:** `I:\SOMNISENSE_ADVANCED_DATA\dataset_OSAS.pickle` (`3,280,142,234` B; SHA-256 unchanged: `dbfac3e44ab7dcc0b05e68657b7dd90b21b8c47e8a23a8378bc10de9b81a343d`)  
**Audited Safe Output:** `I:\SOMNISENSE_ADVANCED_DATA\processed\osasud\osasud_1hz_tabular.npz` (`3,221,969` B, verified `allow_pickle=False`)  
**Manifest:** [`phase5b02_osasud_schema_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5b02_osasud_schema_audit.json)

---

## 1. Stage 1 — Full-File Static Pickle Opcode Audit (Zero Execution)

Before any deserialization, a custom `O(1)`-RAM streaming scanner read every opcode from byte `0` to byte `3,280,142,234` (`end_of_file_reached = true`, `error = null`, `2,978,284,079` B raw array payloads skipped safely):
- **Total `STACK_GLOBAL` Opcodes:** **`15`** across the entire `3.28 GB` file (`0` `os`, `sys`, `subprocess`, `eval`, `exec`, `socket`, `builtins.getattr`, or `importlib` symbols).
- **Complete Resolved Allowlist (`15` Exact Globals):** `pandas.core.frame.DataFrame`, `pandas.core.internals.managers.BlockManager`, `pandas.core.internals.blocks.new_block`, `pandas.core.arrays.boolean.{BooleanArray,BooleanDtype}`, `pandas.core.arrays.datetimes.DatetimeArray`, `pandas.core.indexes.base.{_new_Index,Index}`, `pandas.core.indexes.numeric.Int64Index`, `pandas._libs.arrays.__pyx_unpickle_NDArrayBacked`, `numpy.core.multiarray._reconstruct`, `numpy.{ndarray,dtype}`, `builtins.slice`, and `functools.partial`.
- **Stage 2 — Disposable Offline Conversion:** In an isolated `-I` subprocess using a strict `pickle.Unpickler.find_class` allowlist permitting **only** those exact `15` symbols (mapping legacy pandas 1.x `Int64Index -> pd.Index` and `new_block -> pandas._libs.internals._unpickle_block`), the `1 Hz` tabular signals and labels were immediately written to compressed `osasud_1hz_tabular.npz` (`allow_pickle=False`), dropping raw calendar timestamps and storing relative seconds (`t_rel_s`) mapped to `ADV_OSASUD_0001`–`ADV_OSASUD_0030` (`osasud_pseudonym_map_PRIVATE.json` strictly outside Git).

---

## 2. Verified `OSASUD` Schema, Signal Coverage & Clinical Domain Shift (`N = 30`)

- **Dimensions:** `961,357` `1 Hz` rows × `18` columns across `30` acute/subacute stroke-unit patients (`4.058–11.910 h` per night; `0` non-monotonic or duplicate timestamps; uniform `1.0 s` row spacing).
- **Columns & Sampling:**
  - `1 Hz` tabular scalars: `HR(bpm)` (`99.63%` valid), `SpO2(%)` (`86.21%` valid; range across patients `27.27%–99.99%`), `PI(%)`, `RR(rpm)`, `PVCs(/min)`.
  - Labels: `event` & `anomaly` (`boolean`).
  - Packed object arrays per `1 s` row (sampled & verified): `signal_pleth`, `signal_ecg_i`, `signal_ecg_ii`, `signal_ecg_iii` (`80` samples/s = `80 Hz`), `PSG_Flow` (`20 Hz`), `PSG_Abdomen`/`PSG_Position`/`PSG_Snore`/`PSG_Thorax` (`10 Hz`). *(Note: `preprocess_dataset.ipynb` confirms `No EEG`.)*

### Quantitative Clinical & Taxonomy Shift vs. `ScienceDB 19070` / `APSAA`

| Dimension | `ScienceDB 19070` (`N=50`) | `APSAA v2.0` (`N=32`) | `OSASUD` Stroke Unit (`N=30`) |
|---|---|---|---|
| **$\text{SpO}_2$ Mean / SD / Median** | `92.84%` / `4.11%` / `94.0%` | `90.65%` / `4.91%` / `92.0%` | **`95.48%` / `2.88%` / `96.0%`** *(patient means `89.81%–98.41%`)* |
| **$\text{SpO}_2$ Valid Coverage** | `77.64%–99.99%` | `91.08%–100.0%` | **`86.21%` pooled** (`2` patients `< 40%`: `27.27%`, `34.3%`) |
| **`HR` Mean / SD / Median** | `65.23` / `11.28` / `65.0` bpm | `65.06` / `9.70` / `64.0` bpm | `64.68` / **`14.30`** / `62.0` bpm (`99.63%` valid) |
| **Respiratory Event Runs (`1 Hz` rows)** | `4,529` OSA, `8,894` HYPO, **`0` CSA/MSA** | `4,713` OSA, `3,404` HYPO, `590` CSA/MSA (`6.8%`) | **`2,033` OSA** (`44,217 s`), **`3,561` HYPO** (`78,035 s`), **`588` CSA** (`10,828 s`) + **`426` MSA** (`12,360 s`) (**`15.3%` CSA/MSA**) |

**Suitability Verdict:** **`SCHEMA VERIFIED — STRESS-TEST ONLY (DO NOT POOL OR TREAT AS GENERAL SLEEP LAB).`** Acute stroke-unit physiology combines elevated resting `SpO2` (`95.48%`, consistent with clinical supplemental $O_2$/ward monitoring), substantial probe dropout (`13.8%` cohort missingness), and `15.3%` central/mixed apnea events (`1,014 / 6,608`). `UCDDB` remains `EXPLORATORY_ONLY` (`2 / 25` local), and `SLPDB` remains a coarse `30 s` benchmark (`SO2`-present subset only).
