# Dataset Localization and Provenance Report

**Canonical Manifest:** [`data/datasets/DATASET_MANIFEST.json`](../../../data/datasets/DATASET_MANIFEST.json)  
**Drive Headroom Observed:** `C:` `64.31 GB` free before transfer (`65.77 GB` free post-cleanup check); `I:` `88.61 GB` free.  
**Transfer Policy:** `COPY ONLY` — zero originals moved, modified, or deleted on `I:\`.

---

## 1. Localized Assets (Under `data/datasets/` — Safe, Licensed, Non-Pickle)

| Dataset ID | Local Path | License | Files | Total Bytes | Status |
|---|---|---|---|---|---|
| **`UCDDB_PILOT`** | `data/datasets/ucddb_pilot/` | `ODC-By v1.0` | `8` (`RECORDS`, `SHA256SUMS.txt`, `ucddb002`/`ucddb003` `.rec` + `_respevt.txt` + `_stage.txt`) | `~60.12 MB` | `LOCALIZED_AND_SHA256_VERIFIED` |
| **`OSASUD_PROCESSED_NPZ`** | `data/datasets/osasud_processed/` | `CC0` | `2` (`osasud_1hz_tabular.npz`, `preprocess_dataset.ipynb`) | `~3.40 MB` | `LOCALIZED_AND_SHA256_VERIFIED` |

*(Exact per-file sizes and SHA-256 digests are recorded in `data/datasets/DATASET_MANIFEST.json` and [`I_TO_C_ASSET_TRANSFER_LOG.md`](./I_TO_C_ASSET_TRANSFER_LOG.md).)*

---

## 2. Excluded External Archives (Documented Rationale)

| Dataset ID | Archive on `I:\` | Size | License Verified? | Why Excluded From `C:` |
|---|---|---|---|---|
| **`SCIENCEDB_19070_V5`** | `ScienceDB_19070.zip` | `39.60 GB` | `CC BY-NC-ND 4.0` (conservative) | Exceeds safe headroom on `C:` (`64.31 GB` free) once extracted; no derivative redistribution. |
| **`APSAA_V2_0`** | `APSAA.zip` | `3.93 GB` (`7.66 GB` uncomp.) | **`LICENSE_UNVERIFIED_IN_ARCHIVE`** | Direct inspection of `README.txt` confirms Jaén ethics approval & written consent, **but zero license/redistribution string exists inside the archive**. |
| **`OSASUD_RAW_PICKLE`** | `dataset_OSAS.pickle` | `3.28 GB` | `CC0` | Rejected under zero-pickle security policy; safe non-pickle `osasud_1hz_tabular.npz` localized instead. |
| **`PSG_IPA_1_0_0`** | `psg-ipa-1.0.0.zip` | `2.25 GB` (`2.75 GB` uncomp.) | `CC BY 4.0` (`LICENSE.txt` verified in zip) | Optional inter-scorer cohort; not needed for P6B inference or Release 1 acceptance. |
| **`SLPDB_1_0_0`** | `slpdb-1.0.0.zip` | `0.66 GB` | Not bundled in zip | Optional MIT-BIH PhysioNet archive; not needed for P6B inference. |

### Private Pseudonym Maps (Explicitly Excluded)

All `3` private mapping files on `I:\SOMNISENSE_ADVANCED_DATA\manifests\` were **excluded** from both `data/` and GitHub provisioning:
- `apsaa_pseudonym_map_PRIVATE.json` (`1,355` B)
- `osasud_pseudonym_map_PRIVATE.json` (`1,062` B)
- `sdb19070_pseudonym_map_PRIVATE.json` (`1,390` B)

Verified by `check-project-independence.ps1`: `no_private_maps_in_data = PASS (0 files)`.
