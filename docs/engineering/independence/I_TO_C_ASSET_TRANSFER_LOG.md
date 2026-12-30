# I: to C: Asset Transfer Log

**Mode:** `COPY_ONLY_SOURCE_PRESERVED` (zero originals moved, modified, or deleted on `I:\`)  
**Source Root:** `I:\SOMNISENSE_ADVANCED_DATA`  
**Destination Root:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor\data`  
**Executed At (UTC):** `2026-12-30T08:16:24.002043+00:00`  
**Pre-Edit File Backup:** `_preservation_backup/independence_pre_edit_20261230_081619` (`12` files backed up with SHA-256 manifest before any edits)

---

## 1. Transfer Summary

| Metric | Value |
|---|---|
| **Files copied & SHA-256 verified** | **`120`** (`all_hashes_match = True`) |
| **Total bytes verified** | **`188,365,449`** bytes (`~179.64 MiB`) |
| **Files skipped (policy exclusion)** | **`3`** (`*_PRIVATE.json` pseudonym maps) |
| **P6B runtime bundle** | Already present & verified on `C:` (`28` files, `1,456,198` bytes) — **not overwritten** |
| **Disk headroom (`C:` / `I:`)** | `C:` `64.31 GB` free pre-transfer (`65.77 GB` post-check); `I:` `88.61 GB` free |

---

## 2. Category Breakdown

| Category | Source Subdirectory | Destination Subdirectory | Files | Purpose / License |
|---|---|---|---|---|
| **`dataset_pilot_ucddb`** | `I:\...\raw\ucddb\` | `data/datasets/ucddb_pilot/` | `8` | `ODC-By v1.0` 2-subject pilot + `RECORDS` + `SHA256SUMS.txt` |
| **`dataset_processed_osasud_npz`** | `I:\...\processed\osasud\osasud_1hz_tabular.npz` | `data/datasets/osasud_processed/` | `1` | `CC0` non-pickle 1 Hz tabular subset |
| **`dataset_notebook_osasud`** | `I:\...\raw\osasud\preprocess_dataset.ipynb` | `data/datasets/osasud_processed/` | `1` | `CC0` provenance notebook |
| **`research_experiment_outputs`** | `I:\...\experiment_outputs\` | `data/research_artifacts/experiment_outputs/` | `75` | Project-owned P4B/P5/P6A/P6B checkpoints & OOF `.npz` (enables local `build_runtime_bundle.py`) |
| **`research_manifests`** | `I:\...\manifests\` *(non-private)* | `data/research_artifacts/manifests/` | `35` | Project-owned manifests (`phase5d_nested_splits.json`, `phase6b_calibration_manifest.json`, etc.) |

---

## 3. Excluded Files (Not Copied)

| Source Path | Reason |
|---|---|
| `I:\SOMNISENSE_ADVANCED_DATA\manifests\apsaa_pseudonym_map_PRIVATE.json` | `private_pseudonym_map_excluded` |
| `I:\SOMNISENSE_ADVANCED_DATA\manifests\osasud_pseudonym_map_PRIVATE.json` | `private_pseudonym_map_excluded` |
| `I:\SOMNISENSE_ADVANCED_DATA\manifests\sdb19070_pseudonym_map_PRIVATE.json` | `private_pseudonym_map_excluded` |

Large archives (`ScienceDB_19070.zip`, `APSAA.zip`, `dataset_OSAS.pickle`, `psg-ipa-1.0.0.zip`, `slpdb-1.0.0.zip`) were intentionally not copied; see [`DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md`](./DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md).

> **Note:** Complete per-file SHA-256 pairs for all `120` transferred files are stored in the transfer execution record (`transfer_log_verified.json`) and summarized in [`project_asset_manifest.json`](./project_asset_manifest.json) and [`data/datasets/DATASET_MANIFEST.json`](../../../data/datasets/DATASET_MANIFEST.json).
