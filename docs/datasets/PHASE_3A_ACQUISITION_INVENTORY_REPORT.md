# Phase 3A Acquisition Inventory & Integrity Audit Report — SOMNISENSE ADVANCED

**Audit Date:** 2 December 2026  
**Data Root:** `I:\SOMNISENSE_ADVANCED_DATA\`  
**Sanitized Manifest:** `I:\SOMNISENSE_ADVANCED_DATA\manifests\phase3a_acquisition_inventory.json`  
**Audit Mode:** Strictly read-only (zero extraction, zero `.pickle` deserialization, zero script execution, zero modifications to raw files or Phase 2 `raw_checksum_ledger.json`)  

---

## 1. Stage A — Storage Audit (`C:` and `I:` Only; `F:` Untouched)

| Drive | Label | Filesystem | Total Capacity | Used Capacity | Free Space (Bytes) | Free Space (GiB) | Status vs. `220 GiB` `I:` Reserve |
|---|---|---|---:|---:|---:|---:|---|
| `C:\` | `Windows` | NTFS | `322,836,623,360` B (`300.66 GiB`) | `191,207,104,512` B (`178.08 GiB`) | `131,629,518,848` | **`122.59 GiB`** | Meets `>= 100 GiB` `C:` floor |
| `I:\` | `INVENTORY` | NTFS | `270,582,935,552` B (`252.00 GiB`) | `57,097,580,544` B (`53.18 GiB`) | `213,485,355,008` | **`198.82 GiB`** | **`21.18 GiB` BELOW `220 GiB` reserve** *(explicitly reported; reserve not silently altered)* |

---

## 2. Stage B & E — File Inventory, Stability & Integrity Verification

All 5 newly acquired files in `I:\SOMNISENSE_ADVANCED_DATA\` were verified stable (zero byte changes across 2-second stability sampling, no `.crdownload`/`.part`/`.tmp` extensions):

| Candidate | Relative Path | Size (Bytes) | Modified | Type | SHA-256 | Integrity / Test |
|---|---|---:|---|---|---|---|
| **ScienceDB `19070` V5** | `ScienceDB_19070.zip` | `39,599,510,882` (`36.880 GiB`) | `2026-12-02 02:20:56` | ZIP | `f2436f12ce884988a64ce9e7b3269aac002e1ffdac8f145df0b9271e9d357992` | **`VERIFIED_INTACT`** (`zipfile.testzip() = PASS`) |
| **APSAA v2.0** | `APSAA.zip` | `3,927,427,834` (`3.658 GiB`) | `2026-12-01 23:46:37` | ZIP | `ba2fba8b07186a8c86b6b2d52708f139068a353912c21453108a4f7aebf16877` | **`VERIFIED_INTACT`** (`zipfile.testzip() = PASS`) |
| **PSG-IPA v1.0.0** | `psg-ipa-1.0.0.zip` | `2,250,875,014` (`2.096 GiB`) | `2026-12-01 23:39:31` | ZIP | `de3172991cbdc3efa90e1246fc59758c45748880a31a55bd949eea7e29d1db22` | **`VERIFIED_INTACT`** (`zipfile.testzip() = PASS`) |
| **MIT-BIH PSG (`slpdb`)** | `slpdb-1.0.0.zip` | `663,076,626` (`0.618 GiB`) | `2026-12-02 00:12:23` | ZIP | `a0f819784f824b31a568afa7120e8ebb555a8fa4678f2353e8426a7a187b0d6f` | **`VERIFIED_INTACT`** (`zipfile.testzip() = PASS`) |
| **OSASUD** | `dataset_OSAS.pickle` | `3,280,142,234` (`3.055 GiB`) | `2026-12-01 23:49:58` | Pickle Binary | `dbfac3e44ab7dcc0b05e68657b7dd90b21b8c47e8a23a8378bc10de9b81a343d` | **`VERIFIED_BYTES_NOT_DESERIALIZED`** (exact match to expected `3,280,142,234` B) |

- **Existing Phase 2 Raw Files (`raw_checksum_ledger.json`):** Re-verified **`9/9` files** (`63,036,510` B: `8` UCDDB 2-subject pilot files + `1` OSASUD companion notebook) with `0` failures, strictly outside Git.
- *(Note: `7-Zip` CLI was not installed; Python `3.12.16` `zipfile` central-directory inspection and non-extracting in-memory CRC32 `testzip()` were used instead.)*

---

## 3. Stage C & D — Archive Metadata & Dataset-Specific Findings

| Archive | Entries | Uncompressed Bytes | Structure & File Types | Safety / Path Audit | Dataset-Specific Findings |
|---|---:|---:|---|---|---|
| **`ScienceDB_19070.zip`** | `381` | `56,765,563,368` (`52.867 GiB`) | `Data/` (`380` files across `50` second-level patient folders) + `<root>` (`1` file); `.wav` (`146`, `56.58 GB`), `.csv` (`184`, `179.8 MB`), `.json` (`50`, `2.31 MB`), `.py` (`1`, `19,379` B) | `0` duplicates, `0` suspicious paths, `0` nested archives; `1` script (`osa_data_eng.py`) | **Exact byte match** to ScienceDB V5 (`56,765,563,368` B) & `50` patient folders. Inert text inspection of `osa_data_eng.py` confirms class `OSAData` parsing mobile phone, dictaphone, events, SpO2, HR, and optional airflow. |
| **`APSAA.zip`** | `290` | `7,658,546,412` (`7.133 GiB`) | `32` subject folders (`9` files each = `288`) + `<root>` (`2` files); `.wav` (`32`, `6.77 GB`), `.csv` (`257`, `891.9 MB`), `.txt` (`1`, `2,850` B) | `0` duplicates, `0` suspicious paths, `0` scripts, `0` nested archives | Confirmed **`32` subject folders** with synchronized `.wav` audio and `.csv` polygraphy/annotation files. |
| **`psg-ipa-1.0.0.zip`** | `1,026` | `2,749,550,640` (`2.561 GiB`) | Root `psg-ipa-...-1.0.0/`: `Resp_events/` (`255` files), `Sleep_stages/` (`255`), `EEG_arousals/` (`255`), `Limb_movements/` (`255`), plus `LICENSE.txt`, `RECORDS`, `SHA256SUMS.txt`, `subject-info.txt`, `2` `.xml` quickcheck files | `0` duplicates, `0` suspicious paths, `0` scripts, `0` nested archives | **Respiratory subset (`Resp_events/`)** = `255` files, **`619,331,354` bytes (`0.577 GiB`)** uncompressed (`~22.5%` of full archive). |
| **`slpdb-1.0.0.zip`** | `115` | `663,056,564` (`0.618 GiB`) | Root `mit-bih-polysomnographic-database-1.0.0/`: `18` `.dat` (`662.0 MB`), `.hea`, `.ecg`, `.st`, `.st-`, `.xws`, `ANNOTATORS`, `RECORDS`, `SHA256SUMS.txt`, `README.st`, `dbcal`, `slpdb.shtml`, `wfdbcal` | `0` duplicates, `0` suspicious paths, `0` scripts, `0` nested archives | Standard MIT-BIH Polysomnographic Database structure confirmed (`18` record sets). |

---

## 4. Stage F — Storage Planning & Selective Extraction Strategy

1. **Actual Compressed Storage (5 new files):** `49,721,032,590` B (**`46.306 GiB`**).
2. **Total Uncompressed Storage (all 4 ZIPs):** `67,836,716,984` B (**`63.178 GiB`**).
3. **Additional Extraction Requirement & Projected `I:\` Free Space (`213,485,355,008` B / `198.82 GiB` baseline):**
   - Extracting **`ScienceDB_19070.zip`** (`52.867 GiB`): `I:\` free -> **`145.96 GiB`**. *(Recommend incremental extraction: `.json`/`.csv` metadata `~182 MB` first, then patient `.wav` batches into derived caches.)*
   - + **`APSAA.zip`** (`7.133 GiB`): `I:\` free -> **`138.82 GiB`**.
   - + **`psg-ipa-1.0.0.zip` (`Resp_events/` + root index only, `~0.577 GiB`)**: `I:\` free -> **`138.25 GiB`** (saves `~1.98 GiB` vs. full archive).
   - + **`slpdb-1.0.0.zip`** (`0.618 GiB`, extract only if justified): `I:\` free -> **`137.63 GiB`**.
   - **`dataset_OSAS.pickle` (`3.055 GiB`):** Already on disk; isolate conversion in a dedicated task (`~3–4 GiB` temporary workspace overhead when converting to Parquet/NPZ).
   - **All 4 ZIPs extracted simultaneously (retaining ZIPs):** `I:\` free -> **`135.65 GiB`**, leaving `~135 GiB` for spectrogram caches, feature caches, and model checkpoints (all operations remain below the historical `220 GiB` reserve due to the `46.31 GiB` of acquired archives already on `I:\`).
