# Phase 4B.1 Environment Reproducibility Report

**Date:** 2 December 2026  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED`  
**Active Python / CUDA Environment:** Python `3.12.16` (`.venv/`), `torch==2.11.0+cu128`, `NVIDIA GeForce RTX 5050 Laptop GPU` (Driver/CUDA `13.5`)

---

## 1. Current Packaging State

- `pyproject.toml` and `uv.lock` declare CPU/tabular dependencies (`numpy==2.5.5`, `pandas==2.3.3`, `scipy==1.18.1`, `scikit-learn==1.9.1`, `catboost==1.2.10`, `interpret-core==0.7.8`, `pyedflib==0.1.42`, `soundfile==0.14.0`, `defusedxml==0.7.1`, `lxml==6.2.1`, `pytest==9.2.0`).
- `torch==2.11.0+cu128` was installed directly into `.venv/` via `uv pip install torch --index-url https://download.pytorch.org/whl/cu128` (required because default PyPI `torch` on Windows is CPU-only and RTX 5050 Blackwell `sm_120` requires CUDA `12.8+`).

---

## 2. Reproducible Windows Setup Procedure (Preserving Active `.venv/`)

1. **Step 1 — Base Environment Sync:**
   ```powershell
   uv sync
   ```
2. **Step 2 — Install Pinned CUDA PyTorch Wheel (`cu128`):**
   ```powershell
   uv pip install torch==2.11.0+cu128 --index-url https://download.pytorch.org/whl/cu128
   ```
3. **Step 3 — Verify CUDA & Causal Test Suite:**
   ```powershell
   uv run python -c "import torch; assert torch.cuda.is_available(); print(torch.__version__, torch.cuda.get_device_name(0))"
   uv run pytest -v
   ```

*(Recommendation for Phase 5B packaging: add an explicit `[[tool.uv.index]]` for `cu128` with `explicit = true` and optional `[project.optional-dependencies] cuda = ["torch==2.11.0"]` in `pyproject.toml` once external dataset audits conclude.)*
