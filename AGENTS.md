# Repository Agent Instructions

This file defines mandatory workspace conventions for Codex, Antigravity, Claude Code, and other coding agents operating in `SOMNISENSE ADVANCED` (`SomniSense_Minor`).

## Mandatory Onboarding & Reference Guides

Before making edits, read:

- [`docs/engineering/collaboration/AI_AGENT_GUIDE.md`](docs/engineering/collaboration/AI_AGENT_GUIDE.md) — architecture overview, agent workflow, protected components, Git safety, and Project Lead authorization boundaries
- [`CONTRIBUTING.md`](CONTRIBUTING.md) — project restrictions, branching, commits, testing, and review rules
- [`SECURITY.md`](SECURITY.md) — secrets, dataset/participant privacy, frozen model protection, and disclosure policy
- [`docs/engineering/collaboration/DEVELOPMENT_SETUP.md`](docs/engineering/collaboration/DEVELOPMENT_SETUP.md) — current toolchain and runtime setup
- [`docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md`](docs/engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md) — branch/PR policy and actual CI workflow triggers

Core boundaries (summary): `SOMNISENSE Basic` remains frozen and separate; Release 1 is non-clinical research software; `P6B_Hardened6B_DualPath_PlattCal_v1` and `V1`–`V25` migrations remain frozen unless explicitly authorized; never commit secrets, `*_PRIVATE.json`, restricted datasets, or runtime DB/storage; simulator is not required for Release 1; never push to legacy `origin` (`lordsins000/somnisense-advanced`); Project Lead personal UAT is required before Release 1 approval.

## Documentation Placement Policy

Follow [`docs/README.md`](docs/README.md) for all documentation work:

1. **Always place new project documentation and reports under `docs/`.** Never create arbitrary Markdown reports, status dumps, audit memos, or handoff notes in the repository root.
2. **Choose the correct subdirectory by purpose:**
   - Architecture designs and API catalogs → `docs/architecture/`
   - Implementation plans, ADRs, specs, setup guides, runbooks → `docs/engineering/`
   - Engineering, environment-remediation, and verification reports → `docs/engineering/verification/`
   - Security audits, threat models, and hardening assessments → `docs/security/` (create when adding the first file)
   - Research experiments and evaluations → `docs/research/`
   - Dataset provenance, access registers, and audits → `docs/datasets/`
   - Milestone closeout reports → `docs/milestones/{frontend,integration,platform}/`
   - Roadmaps, charters, and project planning → `docs/planning/` or `docs/project-management/`
   - Testing, QA, root-cause, and qualification reports → `docs/quality_assurance/`
   - Deployment and operations runbooks → `docs/deployment/` (or `docs/operations/` when adding dedicated ops docs)
   - Release notes and checklists → `docs/releases/` (create when adding the first file)
3. **Preserve root-level repository files.** Keep only `README.md`, `LICENSE`, `CONTRIBUTING.md`, `SECURITY.md`, `AGENTS.md`, essential configuration files, dependency manifests, and lockfiles at the repository root. Do not relocate historical root files (such as `AUDIT_REPORT.md`) without checking existing references and obtaining approval.
4. **Do not duplicate existing documentation unnecessarily.** Prefer updating the authoritative document over creating competing copies.
5. **Keep indexes and links accurate.** Update `docs/README.md` and any affected relative links whenever adding or intentionally relocating documentation.
6. **Never move source code, migrations, or configuration files into `docs/`.**
