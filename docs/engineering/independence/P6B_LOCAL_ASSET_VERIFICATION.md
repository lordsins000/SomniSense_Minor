# P6B Local Asset Verification

**Local Path:** `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/`  
**Asset Manifest:** [`ASSET_MANIFEST_SHA256.json`](../../../data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/ASSET_MANIFEST_SHA256.json)  
**Scope:** Read-only verification of the already-staged local bundle (no overwrite, no re-copy, zero weight/calibration changes).

---

## 1. Registered V6 vs. Verified Local Digest Commitments

| Metric | Registered / Expected (`V6`) | Verified Local Result | Match |
|---|---|---|---|
| **Bundle ID** | `P6B_Hardened6B_DualPath_PlattCal_v1` | `P6B_Hardened6B_DualPath_PlattCal_v1` | **PASS** |
| **Version** | `1.0.0` | `1.0.0` | **PASS** |
| **File Count** | `28` (`bundle_manifest.json` + `27` artifacts) | `28` (`1,456,198` bytes) | **PASS** |
| **Canonical `bundle_sha256`** | `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` | `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` | **PASS** |
| **Canonical 4-Fold Calibrator SHA-256** | `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` | `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` | **PASS** |
| **`bundle_manifest.json` File SHA-256** | — | `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5` | Recorded |
| **`artifacts/hyst_platt_maxf1.json` File SHA-256** | *(distinct from canonical 4-fold commitment above)* | `cd1162094b5fcd3cb418b6f24cc9e93c8fef2f5094f591cc8fa2798e29c0b9ae` | Recorded |

> **Note:** The registered `V6` calibrator commitment (`30c8c8a2...`) is the SHA-256 over the JSON array of the 4 per-fold `calibrator_payload_sha256` values — **not** the raw file hash of `hyst_platt_maxf1.json` (`cd116209...`). Both digests are recorded separately in `ASSET_MANIFEST_SHA256.json`.

---

## 2. Security & Safe-Load Checks

- **Manifest mismatches:** `0` / `27` artifacts
- **Pickle / joblib / dill files:** `0`
- **PyTorch `torch.load(..., map_location="cpu", weights_only=True)`:** **`13` / `13` `.pt` files passed** (`dict` state dicts only: `4` folds × `3` `.pt` files + `artifacts/p4b02/model_weights.pt`)
- **PowerShell `Test-ModelBundleIntegrity`:** `Verified = True` (`ArtifactCount = 27`)
- **Bundle builder reproducibility (`build_runtime_bundle.py --dry-run`):** Reproduced exact canonical `bundle_sha256 = 8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` strictly from local `data/research_artifacts/`
- **Live smoke runtime check (`smoke-20261230-082010-f4f981`):** FastAPI `:8090` reported `status=UP`, `readiness=UP`, `torchDevice=cuda` (`NVIDIA GeForce RTX 5050 Laptop GPU`, `torch 2.11.0+cu128`), `bundleVerified=true`

---

## 3. Non-Clinical Disclaimer

`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY` — verified bundle status establishes technical integrity only, not clinical validation or regulatory clearance.
