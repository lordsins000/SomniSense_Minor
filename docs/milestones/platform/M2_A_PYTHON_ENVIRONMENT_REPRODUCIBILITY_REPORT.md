# SOMNISENSE ADVANCED — M2-A Python Dependency & Environment Reproducibility Report

- **Final Acceptance Verdict:** **`PASS`**
- **Milestone:** `M2-A` (Python Dependency & Environment Reproducibility Remediation)
- **Primary Role:** Principal AI Architect
- **Execution Date:** `2026-12-08`
- **Scope:** Independent, reproducible `uv` environments (`uv 0.13.9`, CPython `3.12.16`) for root research (`somnisense-advanced`), `inference_service` (`somnisense-inference-service`), and `simulator_service` (`somnisense-simulator-service`), eliminating the Windows-coupled `.pth` bridge while preserving `torch==2.11.0+cu128`, frozen P6B runtime artifacts, `SOMNISENSE Basic`, and all M1 database/research records.

---

## 1. Original Environment Findings

Pre-remediation inspection (`M2-G1` & `M2-A` pre-flight) established four reproducibility defects:
1. **`torch==2.11.0+cu128` undeclared in manifests/lockfiles:** Present in root `.venv` via out-of-band install, absent from [pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/pyproject.toml), [uv.lock](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/uv.lock), [inference_service/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/pyproject.toml), and [inference_service/uv.lock](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/uv.lock).
2. **Undocumented direct runtime imports in `inference_service`:** `inference_service/pyproject.toml` omitted `numpy`, `scipy`, `torch`, and `somnisense-advanced`.
3. **Windows-coupled `.pth` bridge:** `inference_service/.venv/Lib/site-packages/somnisense_research_bridge.pth` hardcoded Windows venv depth (`../../..`, `../../../../src`, `../../../../.venv/Lib/site-packages`) to borrow root packages.
4. **Shared `simulator_service` runtime:** `simulator_service` lacked its own `.venv`, `uv.lock`, and package installation metadata for `simulator/` (`somnisense_sim`), depending on `inference_service/.venv` and `PYTHONPATH=.;../simulator`.

---

## 2. Files Modified

- [pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/pyproject.toml) — added `setuptools` build system (`where = ["src"]`), pinned `"torch==2.11.0"`, and configured explicit `pytorch-cu128` (`win32`/`linux`) & `pytorch-cpu` (`darwin`) indexes.
- [uv.lock](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/uv.lock) — regenerated (`67` packages resolved, including `torch v2.11.0` / `v2.11.0+cu128` + CUDA 12.8 runtime libs).
- [inference_service/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/pyproject.toml) — added `setuptools` build system (`include = ["somnisense_inference*"]`), explicit direct dependencies (`numpy`, `scipy`, `torch==2.11.0`, editable `somnisense-advanced`), and platform-scoped `pytorch-cu128`/`pytorch-cpu` indexes.
- [inference_service/uv.lock](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/uv.lock) — regenerated (`91` packages resolved cleanly).
- [simulator/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator/pyproject.toml) *(created)* — clean `setuptools` PEP 621 package (`somnisense-sim`, zero third-party dependencies).
- [simulator_service/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/pyproject.toml) — added `setuptools` build system (`include = ["somnisense_sim_service*"]`) and editable dependency `somnisense-sim = { path = "../simulator", editable = true }`, removing `../simulator` from `[tool.pytest.ini_options] pythonpath`.
- [simulator_service/uv.lock](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/uv.lock) *(created)* — generated (`32` packages resolved, zero ML/NumPy/Torch packages).
- [M2_A_PYTHON_ENVIRONMENT_REPRODUCIBILITY_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M2_A_PYTHON_ENVIRONMENT_REPRODUCIBILITY_REPORT.md) *(this report)*.

*(Zero changes to Java backend, React frontend, Flyway `V1`–`V9`, Phase 4A–6B research source, SQE `v1.0.1`, runtime bundles, `SOMNISENSE Basic`, `README.md`, or `inference_service/README.md`.)*

---

## 3. Final Dependency and Lockfile Inventory

| Environment | Directory | Python | Locked / Installed Counts | Key Direct Dependencies Verified |
|---|---|---|---|---|
| **Root Research** | `.` (`.venv`) | `3.12.16` | `67` locked / `46` installed | `somnisense-advanced==0.1.0`, `torch==2.11.0+cu128`, `catboost==1.2.10`, `numpy==2.5.5`, `pandas==2.3.3`, `scipy==1.18.1`, `scikit-learn==1.9.1`, `soundfile==0.14.0`, `pyedflib==0.1.42`, `defusedxml==0.7.1`, `interpret-core==0.7.8`, `lxml==6.2.1`, `pytest==9.2.0` |
| **Inference Service** | `inference_service/` (`.venv`) | `3.12.16` | `91` locked / `68` installed | `somnisense-inference-service==0.1.0`, `somnisense-advanced==0.1.0` (editable), `torch==2.11.0+cu128`, `fastapi==0.165.1`, `uvicorn==0.55.0`, `pydantic==2.14.4`, `pydantic-settings==2.16.4`, `httpx==0.29.0`, `numpy==2.5.5`, `scipy==1.18.1`, `pytest==9.2.0` |
| **Simulator Service** | `simulator_service/` (`.venv`) | `3.12.16` | `32` locked / `30` installed | `somnisense-simulator-service==0.1.0`, `somnisense-sim==0.1.0` (editable), `fastapi==0.165.2`, `uvicorn==0.56.0`, `pydantic==2.14.4`, `pydantic-settings==2.16.4`, `httpx==0.29.0`, `pytest==9.2.0` (zero ML imports) |

---

## 4. Python Environment Separation

- **Three isolated `.venv` directories:** `.venv/`, `inference_service/.venv/`, and `simulator_service/.venv/` each install only their own locked dependency graph via `uv sync`.
- **Zero `.pth` bridge:** Recursive scan across `.venv`, `inference_service/.venv`, and `simulator_service/.venv` for `*somnisense*bridge*.pth` returned `0` files.
- **Zero `PYTHONPATH` needed:** Editable package metadata (`setuptools`) enables `python -m uvicorn somnisense_inference.main:app ...` and `python -m uvicorn somnisense_sim_service.main:create_app --factory ...` directly from repository root or service directories.

---

## 5. PyTorch / CUDA Verification

Verified inside clean `inference_service\.venv\Scripts\python.exe` (without `PYTHONPATH` or `.pth`):
- **Python Version:** `3.12.16`
- **PyTorch Version:** `2.11.0+cu128`
- **CUDA Status:** `torch.cuda.is_available() == True`
- **Detected GPU:** `NVIDIA GeForce RTX 5050 Laptop GPU`
- **Platform Indexes (`[[tool.uv.index]]`):**
  - `pytorch-cu128` (`https://download.pytorch.org/whl/cu128`, `explicit = true`) bound via `sys_platform == 'win32' or sys_platform == 'linux'`.
  - `pytorch-cpu` (`https://download.pytorch.org/whl/cpu`, `explicit = true`) bound via `sys_platform == 'darwin'`.

---

## 6. Shared-Package Installation Strategy

- **`somnisense-advanced` (`../`):** Packaged via `[build-system]` (`setuptools>=75.0`) + `[tool.setuptools.packages.find] where = ["src"]` and consumed by `inference_service` via `[tool.uv.sources] somnisense-advanced = { path = "..", editable = true }`.
- **`somnisense-sim` (`../simulator`):** Packaged cleanly via [simulator/pyproject.toml](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator/pyproject.toml) with zero runtime dependencies and consumed by `simulator_service` via `[tool.uv.sources] somnisense-sim = { path = "../simulator", editable = true }`, preserving ML-free isolation (`test_capacity_limit_and_zero_ml_imports`).

---

## 7. Clean-Install Verification Results

1. **Migration Safety:** Prior working `.venv` and `inference_service/.venv` were frozen (`m2a_pre_root_freeze.txt`, `m2a_pre_inf_freeze.txt`) and preserved as `.venv.m1_bak` / `inference_service/.venv.m1_bak` while fresh `.venv`s were created via `uv lock` + `uv sync`; backup directories were removed only after every check passed.
2. **Lockfile Consistency (`uv lock --check`):** Passed with exit code `0` across root (`67` packages in `2 ms`), `inference_service` (`91` packages in `3 ms`), and `simulator_service` (`32` packages in `3 ms`).
3. **Standalone Service Startups (without `PYTHONPATH`):**
   - `inference_service` (`:8090`, `--workers 1`): `GET /internal/v1/health` -> **`200`** (`status: "UP"`, `torch_version: "2.11.0+cu128"`, `torch_device: "cuda"`, `allow_pickle: false`, `inference_enabled: true`, `manifest_verified: true`, `artifact_count: 27`).
   - `simulator_service` (`:8091`, `create_app --factory`): `GET /internal/v1/health` -> **`200`** (`status: "UP"`, `contract_enforcement: "CONTRACT_A_RETROSPECTIVE"`, `active_playback_slots: 0`, `max_playback_slots: 32`).
   - Ports `8090` and `8091` confirmed `CLOSED` after verification.

---

## 8. Test Results and Inference Parity Evidence

All three Python regression suites passed cleanly after final packaging edits (`228 / 228` tests, `0` failures, `0` skipped):

| Suite | Command | Result | Scope & Parity Evidence |
|---|---|---|---|
| **Root Research Suite** | `.\.venv\Scripts\python.exe -m pytest -q` | **`207 passed`** (`25.92 s`) | Pre-edit baseline (`207 passed` in `39.60 s`) matched cleanly across all Phase 4A–6B research modules and `tests/simulator/`. |
| **Inference Service Suite** | `.\.venv\Scripts\python.exe -m pytest -q` (`inference_service/`) | **`17 passed`**, `1` Starlette `httpx2` warning (`51.80 s`) | Covers bundle verification/tamper rejection, exact Phase 6B SQE parity, causal prefix invariance, APSAA OOF vs Strategy B 4-fold ensemble routing, and 15-scenario stress matrix. |
| **Simulator Service Suite** | `.\.venv\Scripts\python.exe -m pytest -q` (`simulator_service/`) | **`4 passed`**, `1` Starlette `httpx2` warning (`2.26 s`) | Covers fail-closed startup, auth/inspection/traversal, deterministic `ManualClock` playback + `spo2: None` + restart `404`, and capacity + zero-ML-import subprocess isolation. |

---

## 9. Frozen Bundle and Research-Data Integrity Checks

- **Direct Bundle Load Check (`inference_service/.venv`, CUDA):**
  - Loaded `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` via `load_verified_bundle_manifest` + `_BundleCache().get_or_load(..., torch.device('cuda'))` with `allow_pickle=False`.
  - Verified `BUNDLE_VERIFIED: True`, `ARTIFACTS: 27`, `bundle_sha256: 8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, `all_calibrators_commitment_sha256: 30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`.
- **Database Baseline Preservation (`somnisense-advanced-postgres`):** Confirmed unchanged (`sessions = 4`, `assets = 5`, `qc_rows = 3`, `runs = 3`, `events = 0`).

---

## 10. Rollback Procedure

To revert to the exact pre-M2-A packaging state:
1. Restore tracked manifests/lockfiles (`git checkout -- pyproject.toml uv.lock inference_service/pyproject.toml inference_service/uv.lock simulator_service/pyproject.toml` and remove untracked `simulator/pyproject.toml`, `simulator_service/uv.lock`).
2. Re-sync `.venv` and `inference_service/.venv` from restored `uv.lock` (or reinstall exact frozen versions from `m2a_pre_root_freeze.txt` / `m2a_pre_inf_freeze.txt` via `uv pip install`) and recreate `somnisense_research_bridge.pth` if needed.

---

## 11. Remaining Limitations

- **Deferred Documentation Updates (`M2-B` Scope):** `README.md`, `inference_service/README.md` (which still describes the legacy `.pth` workaround and `--no-sync` command), and `.env.example` portable storage/bundle path remediation are intentionally deferred to `M2-B`.
- **Single-Host Workstation Storage Defaults:** Hardcoded `I:\SOMNISENSE_ADVANCED_DATA\` defaults in `config.py` / `application-local.yml` remain untouched per M2-A scope (`M2-B` target).
- **Non-CUDA Hosts:** `darwin` resolves `torch==2.11.0` CPU wheels via `pytorch-cpu` index; Linux CPU-only hosts without CUDA GPUs still require runtime fallback or `--extra` customization if smaller CPU-only images are desired in CI.

---

## 12. Final Acceptance Verdict

**Verdict: `PASS`** — Every M2-A acceptance criterion is met: all three Python environments install cleanly and independently via `uv sync`, every direct dependency and `torch==2.11.0+cu128` is explicitly declared and locked, the `.pth` bridge is eliminated, CUDA RTX 5050 inference loads the frozen 27-artifact P6B bundle safely (`allow_pickle=False`), `simulator_service` runs independently via its `create_app` factory with zero ML dependencies, `228/228` Python regression tests pass, and all frozen research/bundle/DB assets remain untouched.
