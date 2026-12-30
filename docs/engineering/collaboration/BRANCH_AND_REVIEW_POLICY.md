# Branch and Review Policy

This document defines the branching model, pull request review requirements, release strategy, and actual CI verification rules for **`SomniSense_Minor`** (`https://github.com/lordsins000/SomniSense_Minor`).

---

## 1. Current Integration Baseline

- **Current published integration & default branch:** `phase1/p1-foundation-remediation`
- **Target remote:** `somnisense-minor` (`https://github.com/lordsins000/SomniSense_Minor.git`)
- **Legacy remote (DO NOT PUSH):** `origin` (`lordsins000/somnisense-advanced.git`)
- **Repository visibility:** `PRIVATE` (do not change without explicit Project Lead authorization)

No additional permanent branches are created or renamed during onboarding, and the default branch remains `phase1/p1-foundation-remediation` until the Project Lead explicitly authorizes a promotion to `main`.

---

## 2. Feature Branch Conventions

Always branch from `phase1/p1-foundation-remediation` using short, descriptive names:

| Prefix | Use For | Example |
|---|---|---|
| `feature/` | New application capabilities or documentation packages | `feature/dashboard-ui`, `feature/documentation` |
| `fix/` | Bug fixes and validation/security remediations | `fix/backend-validation` |
| `research/` | Research evaluation, documentation, or analysis (never modifying frozen P6B without authorization) | `research/model-evaluation` |

Do not commit directly to `phase1/p1-foundation-remediation` without Project Lead authorization. Do not reuse stale branch names or push unrelated work in the same branch.

---

## 3. Pull Request & Review Requirements

1. Open a pull request targeting `phase1/p1-foundation-remediation`.
2. Provide a concise summary covering:
   - What changed and why.
   - Exact local verification commands run and observed pass/fail outputs.
   - Confirmation that no secrets, private pseudonym maps, restricted datasets, runtime DBs, or local storage files were included.
   - Confirmation that frozen P6B assets, `V1`–`V25` migrations, and `SOMNISENSE Basic` were untouched (or link explicit Project Lead authorization if in scope).
3. **Project Lead Review Required:** Every PR requires review and explicit approval from the Project Lead (`@lordsins000`) before merge.
4. **No History Rewriting:** Avoid force-pushes, rebasing shared branches, or amending commits already pushed to the remote.
5. **Personal-Repository Collaborator Note:** Because `lordsins000/SomniSense_Minor` is a private **personal** GitHub repository, invited collaborators receive write access rather than fine-grained read-only permissions. Contributors must follow this PR-and-review policy strictly rather than relying on repository permissions to block accidental pushes.

---

## 4. Integration & Stable-Release Strategy

- **Day-to-day integration:** Accepted PRs merge into `phase1/p1-foundation-remediation` under Project Lead oversight.
- **Future `main` / Release 1 promotion:** Promoting a commit to `main` or tagging Release 1 requires:
  1. Completion and sign-off of **Project Lead personal UAT**.
  2. Verified `V1`–`V25` runtime evidence across backend, frontend, PostgreSQL 19 `FORCE RLS`, and externally provisioned P6B inference.
  3. Accurate non-clinical disclaimers (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`) and explicit acknowledgement of remaining limitations (no clinical validation, no full train-from-scratch claim, simulator not required for Release 1).
  4. Explicit Project Lead authorization before creating tags, releases, or changing the default branch.
- **Publication hygiene:** Never publish `--all`, `--mirror`, or `--tags`, and never attach P6B weights or datasets as releases without explicit Project Lead authorization.

---

## 5. CI Requirements (Actual Existing Workflows Only)

Do not assume pull requests run automatic CI on `phase1/p1-foundation-remediation`. The actual triggers in `.github/workflows/` are:

| Workflow File | Trigger | Scope |
|---|---|---|
| `phase2-verification.yml` | `workflow_dispatch`; `push` on `phase2/**`, `p3/**`, `p4-p5/**`; `pull_request` on `main`, `integration/**`, `phase2/**` | Ubuntu PG19 Java regression, `V1`–`V14` canonical blob checksums, Windows runner checks |
| `p0-new9-verification.yml` | `workflow_dispatch` only | Historical P0 NEW-9 verification |
| `p1-independent-verification.yml` | `workflow_dispatch` only | Historical P1 startup/config safety verification |
| `p2-qb-verification.yml` | `workflow_dispatch` only | Historical P2-QB retry policy verification |
| `p2-qc-stage1-qualification.yml` | `workflow_dispatch` only | Historical P2-QC stage 1 qualification |
| `p2-qc-stage2-verification.yml` | `workflow_dispatch` only | Historical P2-QC stage 2 verification |
| `p2-qc-v14-verification.yml` | `workflow_dispatch` only | Historical V14 retry schema verification |
| `p2-qd-verification.yml` | `workflow_dispatch` only | Historical P2-QD heartbeat/recovery verification |
| `p2-qe-verification.yml` | `workflow_dispatch` only | Historical P2-QE failure matrix verification |
| `p2-qf-verification.yml` | `workflow_dispatch` only | Historical P2-QF regression (`V1`–`V14`, 23 `FORCE RLS`) |

**Current PR requirement:** Because **none** of the existing workflows trigger automatically on `pull_request` targeting `phase1/p1-foundation-remediation`, contributors must attach verified local test outputs (backend, frontend, Python, runtime scripts, or docs link/JSON/secret checks) matching the files changed. Do not report historical `P2-QF` (`V1`–`V14`) CI runs as current `V1`–`V25` verification.

---

## 6. Historical Publication Manifest Policy

[`docs/engineering/publication/GITHUB_PUBLICATION_MANIFEST.json`](../publication/GITHUB_PUBLICATION_MANIFEST.json) captures the **initial 429-file publication baseline** committed at `94f6c7227d964553500cce60c2bbd9c3d238dea7`. Its 428 canonical Git blob hashes must remain preserved as historical provenance and must **not** be validated against files modified in subsequent commits.
