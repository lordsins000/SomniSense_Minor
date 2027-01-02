# SOMNISENSE ADVANCED — Documentation Index & Placement Guide

This file is the central index and permanent placement policy for project documentation under `docs/`.

---

## 1. Documentation Placement Rules

1. **All new project documentation and engineering reports must live under `docs/`.** Choose the category subdirectory that best matches the document's purpose (see Section 2).
2. **Never create arbitrary Markdown reports in the repository root.** The repository root is reserved strictly for:
   - `README.md` (project entry point)
   - `LICENSE`, `CONTRIBUTING.md`, `SECURITY.md`, `AGENTS.md` (standard root metadata / agent instructions)
   - Mandatory configuration files, dependency manifests, and lockfiles (`pyproject.toml`, `uv.lock`, `.env.example`, `.gitattributes`, `.gitignore`, `.python-version`, `docker-compose.yml`).
3. **Never duplicate existing documentation unnecessarily.** Update or extend an existing authoritative document when appropriate, or add a clearly named new file in the proper subdirectory.
4. **Never move source code, migrations, or configuration files into `docs/`.**
5. **Preserve historical documents and existing links.** Do not blindly relocate historical reports that other documents reference. Update this index and any relative links whenever a document is intentionally added or moved.

---

## 2. Category Mapping & Existing Directory Layout

| Category | Canonical Directory | Status | Contents / Purpose |
|---|---|---|---|
| **Architecture** | [`architecture/`](architecture/) | Active (`5` files + `database/`: `4` files) | System architecture designs, API contract catalog, backend target architecture, and authoritative `V1`–`V25` database schema package |
| **Engineering** | [`engineering/`](engineering/) | Active (`25` files) | ADRs, implementation plans, runbooks, setup guides, storage/bundle specs, and handoffs |
| **Collaboration & Onboarding** | [`engineering/collaboration/`](engineering/collaboration/) | Active (`3` files) | AI coding agent guide, consolidated development setup guide, and branch/review/CI policy |
| **Engineering & Verification Reports** | [`engineering/verification/`](engineering/verification/) | Active (`16` reports + `17` user-supplied `.webp` screenshots) | Point-in-time engineering, environment remediation, documentation-organization, and phase verification reports |
| **Security** | `security/` | Planned *(create on first doc)* | Security audits, threat models, vulnerability assessments, and hardening records *(current security/RLS specs also reside in `engineering/` and `quality_assurance/`)* |
| **Research** | [`research/`](research/) | Active (`55` files) | Phase 4–6B experimental evaluations, ablation logs, and methodology reports |
| **Datasets** | [`datasets/`](datasets/) | Active (`41` files) | Dataset access, provenance registers, cohort notes, and reader audits |
| **Milestones** | [`milestones/`](milestones/) | Active (`50` files across `frontend/`, `integration/`, `platform/`) | Completed milestone closeout reports (`frontend/`: `5`, `integration/`: `20`, `platform/`: `25`) |
| **Project Planning & Management** | [`planning/`](planning/) and [`project-management/`](project-management/) | Active (`9` + `1` files) | Roadmaps, acceptance gates, phase charters, closeout/commit reports, and prior organization record |
| **Testing & QA** | [`quality_assurance/`](quality_assurance/) | Active (`26` files + `6` historical + `34` UX redesign + `18` final closure screenshots) | Verification reports, test matrices, CI readiness, root-cause analyses, and UI screenshots |
| **Operations** | [`deployment/`](deployment/) *(or `operations/` on first dedicated ops doc)* | Active (`1` file) | Local runtime quickstart; operational runbooks currently live in `engineering/` (`LOCAL_OPERATIONS_RUNBOOK.md`, `KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`, `DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`) |
| **Releases** | `releases/` | Planned *(create on first release)* | Release notes, changelog snapshots, and release-readiness checklists |
| **Supporting Context** | [`academic/`](academic/), [`ethics/`](ethics/), [`ux/`](ux/) | Active (`1` file each) | Academic delivery plan, data governance / AI tool policy, and UX specification |

> **Note:** Planned subdirectories (`security/`, `releases/`, `operations/`) are intentionally not created as empty folders; create them when adding the first document of that type and update this table.

---

## 3. Recent & Key Reference Documents

- **Root historical audit (kept in place due to active cross-references):** [`../AUDIT_REPORT.md`](../AUDIT_REPORT.md) — referenced by [`academic/A1_DEMONSTRATION_AND_DELIVERY_PLAN.md`](academic/A1_DEMONSTRATION_AND_DELIVERY_PLAN.md) and [`quality_assurance/P1_FINAL_VERIFICATION_REPORT.md`](quality_assurance/P1_FINAL_VERIFICATION_REPORT.md).
- **Root project README:** [`../README.md`](../README.md)
- **Prior documentation organization record (2026-12-06):** [`project-management/DOCUMENTATION_ORGANIZATION_REPORT.md`](project-management/DOCUMENTATION_ORGANIZATION_REPORT.md)
- **P3.5 environment remediation report:** [`engineering/verification/P3.5_ENVIRONMENT_REMEDIATION_REPORT.md`](engineering/verification/P3.5_ENVIRONMENT_REMEDIATION_REPORT.md)
- **2026-12-24 documentation organization report:** [`engineering/verification/DOCUMENTATION_ORGANIZATION_REPORT.md`](engineering/verification/DOCUMENTATION_ORGANIZATION_REPORT.md)
- **P4 implementation & verification report:** [`engineering/verification/P4_IMPLEMENTATION_AND_VERIFICATION_REPORT.md`](engineering/verification/P4_IMPLEMENTATION_AND_VERIFICATION_REPORT.md)
- **P5 full application integration report:** [`engineering/verification/P5_FULL_APPLICATION_INTEGRATION_REPORT.md`](engineering/verification/P5_FULL_APPLICATION_INTEGRATION_REPORT.md)
- **P6 security, reliability & production hardening report:** [`engineering/verification/P6_SECURITY_RELIABILITY_HARDENING_REPORT.md`](engineering/verification/P6_SECURITY_RELIABILITY_HARDENING_REPORT.md)
- **P7 full-system verification & Release 1 acceptance report:** [`engineering/verification/P7_FULL_SYSTEM_VERIFICATION_AND_RELEASE_1_ACCEPTANCE_REPORT.md`](engineering/verification/P7_FULL_SYSTEM_VERIFICATION_AND_RELEASE_1_ACCEPTANCE_REPORT.md)
- **P7 Release 1 blocker closure & re-assessment report:** [`engineering/verification/P7_RELEASE_1_BLOCKER_CLOSURE_REPORT.md`](engineering/verification/P7_RELEASE_1_BLOCKER_CLOSURE_REPORT.md)
- **P7 external dependency acceptance report:** [`engineering/verification/P7_EXTERNAL_DEPENDENCY_ACCEPTANCE_REPORT.md`](engineering/verification/P7_EXTERNAL_DEPENDENCY_ACCEPTANCE_REPORT.md)
- **P7 defect remediation & test-suite alignment report:** [`engineering/verification/P7_DEFECT_REMEDIATION_AND_TEST_ALIGNMENT_REPORT.md`](engineering/verification/P7_DEFECT_REMEDIATION_AND_TEST_ALIGNMENT_REPORT.md)
- **P6B autonomous recovery & runtime acceptance report:** [`engineering/verification/P6B_AUTONOMOUS_RECOVERY_AND_RUNTIME_ACCEPTANCE_REPORT.md`](engineering/verification/P6B_AUTONOMOUS_RECOVERY_AND_RUNTIME_ACCEPTANCE_REPORT.md)
- **Release 1 final technical acceptance report:** [`engineering/verification/RELEASE_1_FINAL_TECHNICAL_ACCEPTANCE_REPORT.md`](engineering/verification/RELEASE_1_FINAL_TECHNICAL_ACCEPTANCE_REPORT.md)
- **Stage 2 local environment preparation report:** [`engineering/verification/LOCAL_ENVIRONMENT_PREPARATION_REPORT.md`](engineering/verification/LOCAL_ENVIRONMENT_PREPARATION_REPORT.md)
- **Consolidated Pre-UAT implementation & remediation report:** [`engineering/verification/CONSOLIDATED_PRE_UAT_IMPLEMENTATION_REPORT.md`](engineering/verification/CONSOLIDATED_PRE_UAT_IMPLEMENTATION_REPORT.md)
- **UX Redesign & Data Ingestion Reliability report:** [`engineering/verification/UX_AND_DATA_INGESTION_IMPLEMENTATION_REPORT.md`](engineering/verification/UX_AND_DATA_INGESTION_IMPLEMENTATION_REPORT.md)
- **Final UX, Data Ingestion & P6B Acceptance report:** [`engineering/verification/FINAL_UX_INGESTION_AND_P6B_ACCEPTANCE_REPORT.md`](engineering/verification/FINAL_UX_INGESTION_AND_P6B_ACCEPTANCE_REPORT.md)
- **Final Independent Verification Findings Closure report:** [`engineering/verification/FINAL_INDEPENDENT_FINDINGS_CLOSURE_REPORT.md`](engineering/verification/FINAL_INDEPENDENT_FINDINGS_CLOSURE_REPORT.md)
- **Project Directory Independence package (`2026-12-30`, C-drive self-reliance & local provisioning):** [`engineering/independence/PROJECT_DIRECTORY_INDEPENDENCE_REPORT.md`](engineering/independence/PROJECT_DIRECTORY_INDEPENDENCE_REPORT.md) · [`EXTERNAL_PATH_AND_DEPENDENCY_AUDIT.md`](engineering/independence/EXTERNAL_PATH_AND_DEPENDENCY_AUDIT.md) · [`ML_TRAINING_AND_VALIDATION_INVENTORY.md`](engineering/independence/ML_TRAINING_AND_VALIDATION_INVENTORY.md) · [`DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md`](engineering/independence/DATASET_LOCALIZATION_AND_PROVENANCE_REPORT.md) · [`P6B_LOCAL_ASSET_VERIFICATION.md`](engineering/independence/P6B_LOCAL_ASSET_VERIFICATION.md) · [`LOCAL_BOOTSTRAP_AND_REPRODUCIBILITY_GUIDE.md`](engineering/independence/LOCAL_BOOTSTRAP_AND_REPRODUCIBILITY_GUIDE.md) · [`PERSISTENT_LOCAL_RUNTIME_GUIDE.md`](engineering/independence/PERSISTENT_LOCAL_RUNTIME_GUIDE.md) · [`I_TO_C_ASSET_TRANSFER_LOG.md`](engineering/independence/I_TO_C_ASSET_TRANSFER_LOG.md) · [`GITHUB_ARTIFACT_PROVISIONING_GUIDE.md`](engineering/independence/GITHUB_ARTIFACT_PROVISIONING_GUIDE.md) · [`FINAL_INDEPENDENT_VERIFICATION_REPORT.md`](engineering/independence/FINAL_INDEPENDENT_VERIFICATION_REPORT.md) · [`FINAL_ACCEPTANCE_AND_PUBLICATION_READINESS_REPORT.md`](engineering/independence/FINAL_ACCEPTANCE_AND_PUBLICATION_READINESS_REPORT.md)
- **Authoritative database schema reference (`V1`–`V25` — historical, superseded by `V1`–`V31`):** [`architecture/DATABASE_SCHEMA_REFERENCE.md`](architecture/DATABASE_SCHEMA_REFERENCE.md)
- **Canonical database schema package (`V1`–`V31` post-M3):** [`architecture/database/README.md`](architecture/database/README.md) · [`SOMNISENSE_SCHEMA_V1_V31.sql`](architecture/database/SOMNISENSE_SCHEMA_V1_V31.sql) · [`SOMNISENSE_SCHEMA_V1_V31.dbml`](architecture/database/SOMNISENSE_SCHEMA_V1_V31.dbml) · [`schema_inventory_v1_v31.json`](architecture/database/schema_inventory_v1_v31.json) · [`DATABASE_RELATIONSHIP_MAP_V1_V31.md`](architecture/database/DATABASE_RELATIONSHIP_MAP_V1_V31.md) · [`DATABASE_DATA_DICTIONARY_V1_V31.md`](architecture/database/DATABASE_DATA_DICTIONARY_V1_V31.md) · [`DATABASE_ROLE_AND_RLS_MATRIX_V1_V31.md`](architecture/database/DATABASE_ROLE_AND_RLS_MATRIX_V1_V31.md) · [`DATABASE_SETUP_AND_SCHEMA_GUIDE_V1_V31.md`](architecture/database/DATABASE_SETUP_AND_SCHEMA_GUIDE_V1_V31.md) · [`SCHEMA_CHANGELOG_V1_V31.md`](architecture/database/SCHEMA_CHANGELOG_V1_V31.md) · [`SomniSense_Frontend_Database_Handoff_V1_V31.zip`](architecture/database/SomniSense_Frontend_Database_Handoff_V1_V31.zip)
- **Historical `V1`–`V25` database export (preserved unchanged):** [`SOMNISENSE_SCHEMA_V1_V25.sql`](architecture/database/SOMNISENSE_SCHEMA_V1_V25.sql) · [`DATABASE_RELATIONSHIP_MAP.md`](architecture/database/DATABASE_RELATIONSHIP_MAP.md) · [`schema_inventory_v1_v25.json`](architecture/database/schema_inventory_v1_v25.json)
- **Canonical agent instructions:** [`../AGENTS.md`](../AGENTS.md)
- **Collaboration & onboarding:** [`../CONTRIBUTING.md`](../CONTRIBUTING.md) · [`../SECURITY.md`](../SECURITY.md) · [`engineering/collaboration/AI_AGENT_GUIDE.md`](engineering/collaboration/AI_AGENT_GUIDE.md) · [`engineering/collaboration/DEVELOPMENT_SETUP.md`](engineering/collaboration/DEVELOPMENT_SETUP.md) · [`engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md`](engineering/collaboration/BRANCH_AND_REVIEW_POLICY.md)
- **Historical initial publication manifest (`429`-file baseline commit `94f6c7227d964553500cce60c2bbd9c3d238dea7`):** [`engineering/publication/GITHUB_PUBLICATION_MANIFEST.json`](engineering/publication/GITHUB_PUBLICATION_MANIFEST.json) *(do not validate historical snapshot hashes against subsequent commits)*
- **Professor ML training & dataset demonstration guide:** [`research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md`](research/ML_TRAINING_AND_DATASET_DEMONSTRATION_GUIDE.md)
- **M1 Secure Platform Foundation (`V26`–`V29`):** [`engineering/verification/M1_SECURE_PLATFORM_FOUNDATION_ACCEPTANCE_REPORT.md`](engineering/verification/M1_SECURE_PLATFORM_FOUNDATION_ACCEPTANCE_REPORT.md) · [`architecture/M1_PATIENT_DATA_DICTIONARY_AND_ROLE_MATRIX.md`](architecture/M1_PATIENT_DATA_DICTIONARY_AND_ROLE_MATRIX.md) · [`engineering/OIDC_AND_IDENTITY_LIFECYCLE.md`](engineering/OIDC_AND_IDENTITY_LIFECYCLE.md) · [`engineering/PATIENT_IDENTITY_VERIFICATION_AND_LINKING_WORKFLOW.md`](engineering/PATIENT_IDENTITY_VERIFICATION_AND_LINKING_WORKFLOW.md)
- **M2 Complete Application & AI Workflow (`V30`):** [`engineering/verification/M2_COMPLETE_APPLICATION_AND_AI_WORKFLOW_ACCEPTANCE_REPORT.md`](engineering/verification/M2_COMPLETE_APPLICATION_AND_AI_WORKFLOW_ACCEPTANCE_REPORT.md)
- **M3 Release 1 Backend Acceptance & Operational Readiness (`V31`):** [`engineering/verification/M3_RELEASE_1_BACKEND_ACCEPTANCE_REPORT.md`](engineering/verification/M3_RELEASE_1_BACKEND_ACCEPTANCE_REPORT.md) · [`architecture/openapi/somnisense-v1-openapi.json`](architecture/openapi/somnisense-v1-openapi.json) · [`architecture/FRONTEND_API_INTEGRATION_GUIDE.md`](architecture/FRONTEND_API_INTEGRATION_GUIDE.md) · [`engineering/TRANSACTIONAL_OUTBOX_AND_NOTIFICATION_RUNBOOK.md`](engineering/TRANSACTIONAL_OUTBOX_AND_NOTIFICATION_RUNBOOK.md) · [`engineering/DEPLOYMENT_AND_ENVIRONMENT_GUIDE.md`](engineering/DEPLOYMENT_AND_ENVIRONMENT_GUIDE.md) · [`operations/MONITORING_AND_ALERTING.md`](operations/MONITORING_AND_ALERTING.md)
