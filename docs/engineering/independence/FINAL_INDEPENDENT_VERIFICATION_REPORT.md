# Final Independent Verification Report

**Date:** `2026-12-30`  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Final Verdict:** **`C_DRIVE_INDEPENDENT_WITH_RESEARCH_DATA_LIMITATIONS`**

---

## 1. Automated Verification Evidence Matrix

| Check / Suite | Command / Target | Result |
|---|---|---|
| **Project Independence Check (post-fix)** | `scripts\runtime\check-project-independence.ps1` | **PASS (6/6)** — `0` active external paths, `0` reparse points, P6B `27` artifacts verified, `5/5` Python roots contained, `0` `*PRIVATE*` files, `0` pickle files |
| **Dependency Verification (post-fix)** | `scripts\bootstrap\verify-dependencies.ps1` | **PASS (13/13)** — all lockfiles, venvs, manifests, P6B SHA-256 & cal, runtime imports |
| **Prerequisite Check** | `scripts\bootstrap\check-prerequisites.ps1` | **PASS (10/10)** — Java `25.0.5.1`, Node `v26.13.1`, Python `3.12.16`, `uv 0.13.9`, Docker `29.10.2`, `postgres:19.0-alpine3.23`, RTX 5050 CUDA (`torch 2.11.0+cu128`), `C: 65.77 GB` free |
| **Non-Destructive Setup** | `scripts\bootstrap\setup-project.ps1` | **PASS (exit 0)** |
| **PowerShell AST Parse (post-fix)** | `Parser::ParseFile` across all `8` runtime/bootstrap scripts | **PASS (8/8)** |
| **RuntimeCommon Contract Assertions** | `16` assertions (protected ports, `F:` rejection, missing bundle, local P6B full hash, process ownership, idempotency) | **PASS (16/16)** |
| **Legacy External Root Rejection** | `Resolve-ApprovedLocalPath "C:\SOMNISENSE_ADVANCED_DATA\foo"` | **PASS (`True` — rejected)** |
| **Python Hardening Checks (post-fix)** | `paths.resolve_dataset_path` (`F:foo`, `f:bar`, `F:\bad`, `\\srv\share`, `../esc`, `C:relative`) + `build_runtime_bundle.build_bundle` (`../evil`, `a/b`, `a\b`, `a:b`, `""`) | **PASS (11/11 rejected with `ValueError`)** |
| **Fresh-Copy Path Isolation** | `SOMNISENSE_PROJECT_ROOT=<temp>` -> `describe_configured_roots()` | **PASS (`FRESH_COPY_ROOTS_OK`)** |
| **New Mode & Port Guards (post-fix)** | `stop-local.ps1 -Mode local` vs `uat` state; `start-local.ps1 -Mode local -LocalDbPort 5440`; `start-local.ps1 -Mode uat -UatDbPort 5442` | **PASS (`OWNERSHIP_MISMATCH`, `PORT_CONFLICT`, `PORT_CONFLICT`)** |
| **Bundle Builder Dry Run** | `build_runtime_bundle.py --dry-run` (local `data/research_artifacts/`) | **PASS** — reproduced exact `bundle_sha256=8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` |
| **P6B Safe-Load Check** | `torch.load(..., weights_only=True)` on all `13` `.pt` files | **PASS (13/13), 0 pickle files, 0 manifest mismatches** |
| **Python ML/Data/Reader Tests** | `pytest -q tests\data` | **PASS (`64 passed in 27.24s`)** |
| **Inference Service Tests** | `pytest -q inference_service\tests` | **PASS (`34 passed, 1 warning in 43.50s`)** |
| **Backend Fail-Closed Security Test** | `mvnw.cmd -o test -Dtest=SecurityConfigFailClosedTest` (JDK 25 Mockito agent) | **PASS (`8/8`, `0` failures/errors/skipped)** |
| **Live Controlled Smoke Runtime** | `start-local.ps1 -Mode smoke` -> `status-local.ps1 -Json` -> `stop-local.ps1 -Mode smoke` (`smoke-20261230-082010-f4f981`) | **PASS** — `25/25` `V1`–`V25`, `29/29 FORCE RLS`, `NOBYPASSRLS`, `secretAclOk=true`, inference `UP` on `cuda` (`bundleVerified=true`), backend `UP`/`readiness=UP`, frontend `reachable=true`/`proxyHealth=UP`, simulator `DISABLED`, `0` warnings, graceful stop, `LEFTOVER_SMOKE_CONTAINERS=0`, `a46154c9` removed, all `6` protected containers untouched (`Up 24 minutes (healthy)`) |

*(Note: `data\smoke_runtime\r\0a5eb516` from `2026-12-26` predates this task and was left untouched. `Pester 3.4.0` failed with console-buffer `Access is denied` inside the non-interactive sandbox, so all `RuntimeCommon` assertions were executed directly.)*

---

## 2. Independent Code Review (`64c0a91e-8e98-4a28-8783-3c6ab60f21fb`)

- **Verdict:** **`APPROVE WITH NOTES`** (**0** BLOCKER defects; pre-edit backup `12/12` SHA-256 verified).
- **Fixes Applied Post-Review:**
  1. **WARNING #1 (Symmetric port guard):** `start-local.ps1` now guards both `-Mode local -LocalDbPort == $UatDbPort` and `-Mode uat -UatDbPort == $LocalDbPort` (verified).
  2. **WARNING #2 (Drive-relative & prefix rejection):** `paths.py` now rejects `^[Ff]:` everywhere and `^[A-Za-z]:` in `resolve_dataset_path` (verified). Explicit `SOMNISENSE_DATASETS_ROOT` opt-in overrides remain intentionally allowed if an operator explicitly mounts external archival datasets.
  3. **WARNING #3 (Mode-mismatch stop guard):** `stop-local.ps1` rejects explicit `-Mode` mismatching recorded `runtime-state.json` mode with `OWNERSHIP_MISMATCH` (verified).
  4. **WARNING #4 (Short calibrator hash guard):** `verify-dependencies.ps1` guards `.Substring(0, 12)` against empty `CalibratorSha256` (verified).
  5. **WARNING #5 (`C:`-only policy decision):** Kept intentionally in `Resolve-ApprovedLocalPath` as explicit Windows acceptance-workstation safety policy; `<repo>\data` containment is enforced strictly.
  6. **NOTEs addressed:** Added `local_runtime` to `Remove-DisposableSmokeStorage` protection regex, added `bundle_id` validation in `build_runtime_bundle.py`, removed silent `catch {}` and silent venv-missing skip in `check-project-independence.ps1`, tightened Java version regex in `check-prerequisites.ps1`, removed unused `$envExample` in `setup-project.ps1`, and updated stale `UAT`-only comments/warnings.

- **Deferred Minor Follow-Ups (out of scope for this diff):**
  - `scripts/runtime/check-storage-integrity.ps1` supports `uat` and `smoke` only (extend to `local` if operators need automated orphan auditing on `local_runtime`).
  - `start-local.ps1` retains the JSON field name `uatCredFile` in `runtime-state.json` for backward compatibility.
  - Pre-existing `simulator_service` lockfile minor drift (`fastapi 0.165.2` vs `0.165.1`, `uvicorn 0.56.0` vs `0.55.0`), T1 QC HTTP 500 (`2026-12-28`, inconclusive), and `phase2-verification.yml` not yet executing `tests/data` / `inference_service/tests`.

---

## 3. Non-Clinical & Preservation Attestation

- **Scope:** Technical directory-independence and local-provisioning verification only. **Not** clinical validation or regulatory clearance (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`).
- **Git Writes:** Zero (`staged=0`, no commits/pushes/pulls/merges/rebases/remote changes).
- **`I:\` Originals:** Read-only `COPY ONLY`; zero deletions, moves, or modifications.
