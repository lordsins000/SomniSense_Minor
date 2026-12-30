# AI Coding Agent Guide

This guide defines mandatory operating rules for AI coding agents (**Codex**, **Antigravity**, **Claude Code**, and similar tools) working in **`SomniSense_Minor`** (`SOMNISENSE ADVANCED`). It complements the root [`AGENTS.md`](../../../AGENTS.md).

---

## 1. Required Reading Before Editing

Read these files before modifying any code, configuration, or documentation:

1. [`AGENTS.md`](../../../AGENTS.md) — mandatory workspace and documentation placement rules.
2. [`README.md`](../../../README.md) — current repository scope, baseline status, and provisioning overview.
3. [`CONTRIBUTING.md`](../../../CONTRIBUTING.md) — project restrictions, branching, commits, and review standards.
4. [`SECURITY.md`](../../../SECURITY.md) — secrets, privacy, model integrity, and disclosure rules.
5. [`docs/README.md`](../../README.md) — canonical documentation index and folder taxonomy.
6. [`docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md`](BRANCH_AND_REVIEW_POLICY.md) — branch/PR policy and actual CI triggers.
7. [`docs/engineering/collaboration/DEVELOPMENT_SETUP.md`](DEVELOPMENT_SETUP.md) — local toolchain, runtime modes, and test commands.

When touching specific subsystems, also inspect their authoritative references (for example [`docs/architecture/DATABASE_SCHEMA_REFERENCE.md`](../../architecture/DATABASE_SCHEMA_REFERENCE.md) for schema/RLS work or [`docs/engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`](../ENVIRONMENT_AND_SECURITY_CONFIGURATION.md) for security configuration).

---

## 2. Repository Architecture Overview

| Path | Responsibility |
|---|---|
| `backend/` | Java 25 / Spring Boot `4.2.0` API gateway, OIDC BFF, security/RLS context binding, durable queue & GPU lease orchestration, Flyway migrations `V1`–`V25`, Maven tests |
| `frontend/` | React `19` + TypeScript + Vite web application, TanStack Query data layer, role-scoped workspaces, Vitest tests |
| `src/somnisense_advanced/` | Shared Python `3.12` DSP, causal features, `SQE v1.0.1` quality gating, calibration, path resolution (`paths.py`), dual-path fusion architecture |
| `inference_service/` | FastAPI CUDA/CPU inference service (`--workers 1`), lazy SHA-256 bundle verification, quality audit wrapper, pytest suites |
| `simulator/` & `simulator_service/` | Optional playback simulator library and FastAPI wrapper (**disabled by default; not required for Release 1**) |
| `scripts/` | PowerShell bootstrap (`scripts/bootstrap/`) and persistent/disposable runtime lifecycle scripts (`scripts/runtime/`) |
| `infra/` | Keycloak OIDC test-realm bootstrap and PostgreSQL role/first-admin initialization templates |
| `tests/` | Python data/phase/CI tests, runtime script tests (`RuntimeScripts.Tests.ps1`), optional simulator tests |
| `.github/workflows/` | 10 GitHub Actions workflows (9 manual `workflow_dispatch`, 1 branch/PR-triggered `phase2-verification.yml`) |
| `docs/` & `_project_spec/` | Categorized architecture, engineering, research, dataset, QA, independence, publication, and specification docs |
| `data/` *(git-ignored)* | Externally provisioned P6B model bundle, research artifacts, pilot datasets, local runtime DB storage, state, and logs |

---

## 3. Standard Agent Workflow

1. **Inspect first:** Check current branch, `HEAD`, `git status`, and relevant files before planning edits. Never assume a clean working tree or stale summary facts.
2. **Plan minimal changes:** Keep changes narrowly scoped to the authorized task. Reuse existing code, services, and documents rather than duplicating functionality.
3. **Follow placement rules:** Put new project documentation strictly under the matching `docs/` subdirectory per [`docs/README.md`](../../README.md). Reserve the repo root for `README.md`, `LICENSE`, `CONTRIBUTING.md`, `SECURITY.md`, `AGENTS.md`, and required config/manifest files.
4. **Implement cleanly:** Preserve existing conventions, comments, RLS isolation, fail-closed defaults, and security checks. Never create helper/temp scripts inside the repository.
5. **Verify directly:** Run the tests, linters, link checks, JSON validators, and secret/path scans appropriate to the change. Report only actual observed command outputs; never claim unrun checks passed.
6. **Review scope & diff:** Confirm only authorized files changed, no restricted/untracked files were touched, and no secrets or personal workstation paths were introduced.
7. **Report honestly:** State exact modified files, verification results, remaining limitations, and blockers before stopping for Project Lead review.

---

## 4. Protected Components & Prohibited Changes

Do **not** modify, delete, bypass, or repurpose any of the following without explicit Project Lead authorization:

- **Frozen `P6B` model & `SQE v1.0.1`:** `P6B_Hardened6B_DualPath_PlattCal_v1` weights, calibration, `bundle_manifest.json`, `ASSET_MANIFEST_SHA256.json`, inference contract, or SHA-256 verification gates. Never retrain, recalibrate, or disable hash verification.
- **Database migrations `V1`–`V25`:** Never edit, delete, rename, or reorder existing Flyway migrations. Schema changes must be explicitly authorized and append-only (`V26+`).
- **`SOMNISENSE Basic`:** Frozen and completely separate. Never modify its files, containers, or ports (`:8088`).
- **Protected runtime databases/ports:** `:5434` (`V12` canonical), `:5435` (`V13` isolated), and persistent `uat`/`local` volumes unless explicitly requested.
- **Preservation & excluded local files:** Never delete, overwrite, or stage local preservation backups, transfer staging dirs, or the local excluded/held untracked files documented in [`GITHUB_PUBLICATION_MANIFEST.json`](../publication/GITHUB_PUBLICATION_MANIFEST.json).
- **Historical publication manifest entries:** `GITHUB_PUBLICATION_MANIFEST.json` records the **initial 429-file baseline** committed at `94f6c7227d964553500cce60c2bbd9c3d238dea7`. Preserve its 428 original canonical blob hashes; do **not** validate those historical snapshot hashes against files edited in later commits.
- **CI workflows & tests:** Do not weaken assertions, disable security checks, or alter `.github/workflows/` during unrelated tasks.

---

## 5. Dataset, Model & Product Restrictions

Always preserve these project rules in code, docs, and generated summaries:

- SOMNISENSE ADVANCED Release 1 is **non-clinical research software** (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`)—never make clinical diagnosis, screening, or treatment claims.
- Do **not** claim full train-from-scratch model reproducibility (top-level PyTorch training CLI runners/loops and large raw cohorts are absent).
- Never publish or paste private pseudonym maps (`*_PRIVATE.json`), raw participant recordings, restricted datasets (`ScienceDB_19070.zip`, `APSAA.zip`), pickle archives (`dataset_OSAS.pickle`), runtime DBs, credentials, or `.env` secrets.
- Never access unrelated personal directories or external local data drives unless the Project Lead explicitly authorizes it for a specific task.
- Treat the playback simulator as optional and **not** required for Release 1.
- Never mark Release 1 approved or complete without Project Lead personal UAT.

---

## 6. Git Safety & Project Lead Authorization Boundaries

- **Target remote only:** `somnisense-minor` (`https://github.com/lordsins000/SomniSense_Minor.git`).
- **Legacy remote prohibited:** **Never** push to `origin` (`lordsins000/somnisense-advanced.git`).
- **No broad or destructive Git commands:** Never run `git push --all`, `--mirror`, `--tags`, `--force`, `git reset --hard`, `git clean`, `git stash` (without authorization), or amend/rebase published commits.
- **Explicit staging only:** Stage exact file paths—never use blind `git add .` or `git add -A` when untracked excluded/held files exist.
- **Require explicit Project Lead authorization before:**
  - Committing or pushing outside an explicitly authorized task.
  - Creating/deleting branches, tags, releases, or changing the default branch.
  - Changing GitHub repository visibility, settings, or collaborator access.
  - Modifying database migrations (`V26+`), RLS/auth security policy, frozen model assets, or CI workflows.
  - Publishing model weights or dataset archives anywhere.
