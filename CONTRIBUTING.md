# Contributing to SomniSense Minor

Thank you for contributing to **SOMNISENSE ADVANCED** (`SomniSense_Minor`). Before opening a branch or pull request, review this guide together with [`README.md`](README.md), [`SECURITY.md`](SECURITY.md), [`docs/engineering/collaboration/DEVELOPMENT_SETUP.md`](docs/engineering/collaboration/DEVELOPMENT_SETUP.md), and [`docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md`](docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md).

If you are using an AI coding agent (Codex, Antigravity, Claude Code, or similar), also read [`AGENTS.md`](AGENTS.md) and [`docs/engineering/collaboration/AI_AGENT_GUIDE.md`](docs/engineering/collaboration/AI_AGENT_GUIDE.md).

---

## 1. Non-Negotiable Project Boundaries

Every contribution—human or AI-assisted—must respect these rules:

- **Non-clinical research software:** SOMNISENSE ADVANCED Release 1 is strictly a non-clinical academic research prototype (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`). Do not introduce clinical diagnosis, screening, alerting, or treatment claims.
- **SOMNISENSE Basic isolation:** `SOMNISENSE Basic` remains frozen and separate. Do not modify or mix its source, containers, ports, or databases with this repository.
- **Frozen model bundle (`P6B`):** `P6B_Hardened6B_DualPath_PlattCal_v1` and `SQE v1.0.1` are frozen. Do not modify weights, calibration, inference contracts, or retrain/recalibrate any model without explicit Project Lead authorization.
- **No claims of full training reproducibility:** Do not claim full train-from-scratch reproducibility; top-level PyTorch training CLI runners/loops and large raw cohorts are not part of this repository.
- **Privacy & restricted assets:** Never commit, attach, or share private pseudonym maps (`*_PRIVATE.json`), raw participant recordings, restricted datasets, runtime databases, local storage (`data/`), credentials, or `.env` files.
- **Database migration integrity:** Preserve Flyway migration history `V1`–`V25`. Never edit, delete, or reorder an existing migration; schema changes require explicit authorization and append-only migrations (`V26+`).
- **Simulator boundary:** The optional playback simulator (`simulator/`, `simulator_service/`) is disabled by default and is **not** required for Release 1. Do not introduce simulator dependencies into Release 1 workflows.
- **Release 1 gate:** Project Lead personal user acceptance testing (UAT) remains mandatory before Release 1 approval.

---

## 2. Contributor Onboarding

1. **Read the core docs:** [`README.md`](README.md), [`SECURITY.md`](SECURITY.md), [`docs/README.md`](docs/README.md), and [`docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md`](docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md).
2. **Set up your local workstation:** Follow [`docs/engineering/collaboration/DEVELOPMENT_SETUP.md`](docs/engineering/collaboration/DEVELOPMENT_SETUP.md). Remember that the source repository alone does not include git-ignored `/data/` runtime assets (P6B model bundle, `ASSET_MANIFEST_SHA256.json`, `DATASET_MANIFEST.json`, and licensed pilot datasets).
3. **Verify environment health:** Run `.\scripts\bootstrap\check-prerequisites.ps1` and, once external assets are provisioned, `.\scripts\bootstrap\verify-dependencies.ps1`.
4. **Use synthetic data only:** Never use real or restricted participant recordings in issues, PRs, screenshots, or automated tests.

---

## 3. Branching & Pull Request Workflow

The current integration baseline (and repository default branch) is **`phase1/p1-foundation-remediation`**.

Create a focused branch from `phase1/p1-foundation-remediation` using descriptive prefixes:

- `feature/dashboard-ui`
- `feature/documentation`
- `fix/backend-validation`
- `research/model-evaluation`

### Pull Request Steps

1. Keep each PR narrowly scoped to one logical change.
2. Place new documentation strictly under the matching subdirectory of `docs/` per [`docs/README.md`](docs/README.md). Do not add ad-hoc Markdown reports to the repository root.
3. Run relevant local checks (Section 5) and record the exact commands and observed outputs in the PR description.
4. Confirm no secrets, local paths, runtime files, or restricted assets are staged (`git diff --cached --name-only`).
5. Open a pull request targeting `phase1/p1-foundation-remediation` for **Project Lead review**.
6. Address review comments with follow-up commits rather than rewriting shared history. Do not merge without explicit Project Lead approval.

> **Personal-Repository Access Note:** `lordsins000/SomniSense_Minor` is a private **personal** GitHub repository. GitHub personal repositories do not offer fine-grained read-only collaborator roles (invited collaborators receive write access). Collaboration discipline therefore relies on PR-based workflows, Project Lead review, and explicit authorization boundaries.

---

## 4. Commit Conventions

Use clear Conventional Commits formatting:

- `feat:` — new user-facing or API capability
- `fix:` — bug fix or defect remediation
- `docs:` — documentation, runbooks, onboarding guides
- `test:` — new or updated automated tests
- `refactor:` — structural code improvement without behavior change
- `chore:` — maintenance, build, or tooling updates

Keep commit messages concise, imperative, and accurate. Do not include secrets, personal data, or claims of unrun checks.

---

## 5. Testing Expectations

Run the checks that cover your changes before opening a PR (see [`docs/engineering/collaboration/DEVELOPMENT_SETUP.md`](docs/engineering/collaboration/DEVELOPMENT_SETUP.md) for full details):

| Area Changed | Expected Local Checks |
|---|---|
| **Backend (`backend/`)** | `.\mvnw.cmd test-compile` and targeted unit tests (or full `.\mvnw.cmd test` with Docker Desktop running for Testcontainers PostgreSQL 19 suites) |
| **Frontend (`frontend/`)** | `npm run typecheck`, `npm run lint`, `npm test`, and `npm run build` |
| **Python / Inference (`src/`, `inference_service/`, `tests/`)** | `pytest` on `tests/data` and `inference_service/tests` inside `inference_service\.venv` |
| **PowerShell runtime / bootstrap (`scripts/`)** | `tests/runtime/RuntimeScripts.Tests.ps1` (or direct `RuntimeCommon` assertions) and `.\scripts\runtime\check-project-independence.ps1` |
| **Documentation (`*.md`, `docs/`)** | Verify relative Markdown links, JSON validity, secret/workstation-path scan, and `docs/README.md` index updates |

> **CI Status Honesty:** Of the 10 workflows under `.github/workflows/`, 9 are manual (`workflow_dispatch` only) and `phase2-verification.yml` triggers only on `phase2/**`, `p3/**`, `p4-p5/**`, `main`, and `integration/**`. Pull requests targeting `phase1/p1-foundation-remediation` do **not** currently trigger automatic CI, so attaching honest local verification output is required.

---

## 6. Code Review Standards & Project Lead Responsibilities

Reviewers check for:

- Correctness, security, multi-tenant RLS isolation, and fail-closed error handling.
- Strict adherence to non-clinical scope, frozen P6B/migration boundaries, and privacy rules.
- Minimal, maintainable changes with matching tests and accurate documentation.
- Zero unverified claims, leaked secrets, or workstation-specific hardcoded paths.

The **Project Lead** (`@lordsins000`) holds final authority for:

- Pull request approvals and merges into the integration baseline.
- Any database migration beyond `V25` or changes to security/authorization policy.
- Any model, calibration, dataset, or runtime-bundle decision.
- Repository visibility, collaborator access, release tagging, and Release 1 UAT sign-off.

---

## 7. Historical Publication Baseline Notice

[`docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json`](docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json) records the **initial 429-file publication baseline** committed at `94f6c7227d964553500cce60c2bbd9c3d238dea7`. Do not overwrite its 428 historical canonical blob hashes when modifying files in subsequent commits, and do not validate those historical snapshot hashes against later commits.
