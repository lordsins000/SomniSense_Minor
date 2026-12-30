# SOMNISENSE ADVANCED — Runtime Bundle Provisioning & Verification Guide

- **Active Qualified Bundle ID:** `P6B_Hardened6B_DualPath_PlattCal_v1`
- **Canonical Bundle SHA-256:** `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
- **Canonical Calibrator SHA-256:** `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`
- **Artifact Count:** `27` files (`allow_pickle: false`, `weights_only: true`, zero `.pkl`/`.pickle`/`.joblib` files)

---

## 1. Environment Configuration

Set both storage and bundle roots using forward slashes (`/`) on Windows so Spring Boot (`.env[.properties]`) and Python (`pathlib.Path`) resolve identical locations:

```ini
SOMNISENSE_STORAGE_ROOT=I:/SOMNISENSE_ADVANCED_DATA/app_storage
SOMNISENSE_RUNTIME_BUNDLES_ROOT=I:/SOMNISENSE_ADVANCED_DATA/runtime_bundles
SOMNISENSE_ACTIVE_BUNDLE_ID=P6B_Hardened6B_DualPath_PlattCal_v1
```

On clean non-workstation hosts without an `I:` drive, point both variables to any writable directory (defaults: `./data/app_storage` and `./data/runtime_bundles`).

---

## 2. Expected Runtime Bundle Directory Structure

```text
<SOMNISENSE_RUNTIME_BUNDLES_ROOT>/
└── P6B_Hardened6B_DualPath_PlattCal_v1/
    ├── bundle_manifest.json
    └── artifacts/
        ├── hyst_platt_maxf1.json
        ├── p4b02/
        │   ├── frozen_model_manifest.json
        │   └── model_weights.pt
        ├── fold_0/
        │   ├── audio_mel_cnn.pt
        │   ├── audio_norm_and_cal.json
        │   ├── bounded_gate_weights.pt
        │   ├── dual_path_boundary_weights.pt
        │   ├── fusion_checkpoint_meta.json
        │   └── calibrator_platt.json
        ├── fold_1/ ... (same 6 files)
        ├── fold_2/ ... (same 6 files)
        └── fold_3/ ... (same 6 files)
```

---

## 3. Non-Destructive Provisioning & Safeguards

- **Never overwrite an existing verified bundle:** If `<SOMNISENSE_RUNTIME_BUNDLES_ROOT>/P6B_Hardened6B_DualPath_PlattCal_v1/bundle_manifest.json` already exists, verify its SHA-256 digests instead of re-generating or overwriting files.
- **Deterministic build from source research outputs (only on a new host holding cleared read-only `experiment_outputs/` and `manifests/`):**
  ```powershell
  inference_service\.venv\Scripts\python.exe -m somnisense_inference.scripts.build_runtime_bundle
  ```
  > **Portability Limitation (`build_runtime_bundle.py`):** While runtime services resolve `SOMNISENSE_STORAGE_ROOT` and `SOMNISENSE_RUNTIME_BUNDLES_ROOT` portably, the offline helper `inference_service/scripts/build_runtime_bundle.py` preserves `I:\SOMNISENSE_ADVANCED_DATA\...` as its CLI keyword defaults (`experiment_root`, `manifests_root`, `bundles_root`). On machines without `I:\`, invoke `build_bundle(experiment_root=Path(...), manifests_root=Path(...), bundles_root=Path(...))` explicitly rather than running `__main__` with defaults.
  Wait until verification completes, then confirm `active_for_research: true` and `runtime_inference_enabled: true` only after verifying exact SHA-256 parity (`8c4b0169...` and `30c8c8a2...`).
- **PostgreSQL `model_versions` registration:** `V6__register_qualified_p6b_model.sql` seeds the matching `model_tag`, `bundle_sha256`, and `calibrator_sha256` digests automatically via Flyway.

---

## 4. Verification & Fail-Closed Behavior

Run standalone offline cryptographic verification (zero modifications, fails closed on missing directory, tampered artifact, pickle file, or checksum mismatch):

```powershell
inference_service\.venv\Scripts\python.exe -c "
from pathlib import Path
from somnisense_inference.bundle import verify_runtime_bundle
summary = verify_runtime_bundle(Path('<SOMNISENSE_RUNTIME_BUNDLES_ROOT>'), 'P6B_Hardened6B_DualPath_PlattCal_v1')
assert summary.manifest_verified and summary.artifact_count == 27
print(summary.bundle_sha256)
"
```

When the bundle directory is missing or corrupt, `verify_runtime_bundle` raises `InternalSecurityError` (`500`) and `/internal/v1/health` degrades to `status="DEGRADED"` with `inference_enabled=false`.
