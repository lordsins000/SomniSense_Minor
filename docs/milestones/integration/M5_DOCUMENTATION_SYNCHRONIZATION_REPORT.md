# SOMNISENSE ADVANCED — M5 Documentation & Runbook Synchronization Report

**Date:** 2026-12-12  
**Milestone:** M5 Stage 5F Follow-Up — Documentation & Runbook Synchronization  
**Baseline Reference:** [M5 Stage 5F Final Acceptance Report](M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md) (`PASS WITH CONDITIONS`)  
**Scope:** Strictly limited to the seven authorized engineering/onboarding documents plus this synchronization report. Zero changes to source code, tests, configuration, migrations (`V1–V13`), frozen M1 artifacts, SOMNISENSE Basic, Git history, or PostgreSQL databases (`:5434` and `:5435`).  
**Verdict:** **`PASS`** *(Synchronized engineering docs and runbooks match verified M1–M5 implementation; canonical `:5434` V13 cutover and pre-existing design-plan updates remain intentionally separated.)*

---

## 1. Exact Changed-File Inventory

| # | Document Path | Summary of Verified Updates Applied |
|---|---|---|
| 1 | [`README.md`](../../../README.md) | Updated topology table (`11` nav views / `12` routes, `V1–V13`, `FORCE RLS`, OIDC BFF, durable queue + `primary_cuda_gpu`, `/internal/v1/cuda-status`, `--workers 1`), added M3–M5 governance & patient portal boundary summary, separated canonical `:5434` (`V12`) vs isolated `:5435` (`V13`), added mandatory `SPRING_FLYWAY_ENABLED=false` & `/actuator/health` vs `/actuator/health/readiness` guidance, and expanded docs index with M2–M5 & Keycloak links. |
| 2 | [`docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md`](../../engineering/LOCAL_OPERATIONS_RUNBOOK.md) | Distinguished canonical `:5434` (`V12`) vs isolated M5 `:5435` (`V13`), cross-linked `KEYCLOAK_LOCAL_OIDC_RUNBOOK.md` + 16 GB RAM co-residency note, updated Tier 2 (`_CUDA_EXECUTION_LOCK`, `GpuFencingTracker`, `X-GPU-Lease-Token`, `/internal/v1/cuda-status`), added `$env:SOMNISENSE_DB_PORT = "5435"` + `$env:SPRING_FLYWAY_ENABLED = "false"` + `Start-Process` wrapper note + `/actuator/health` DB readiness clarification in Tier 4, updated V13 restart recovery & orphan `attempts/` behavior, and expanded failure-mode table (`GPU_LEASE_BUSY`, `STORAGE_CHECKSUM_MISMATCH`, `PATIENT_PORTAL_LINK_REQUIRED`). |
| 3 | [`docs/engineering/DEVELOPER_HANDOFF_GUIDE.md`](../../engineering/DEVELOPER_HANDOFF_GUIDE.md) | Updated tier summary (`11` nav / `12` routes, `V1–V13`, OIDC/RLS, `SKIP LOCKED`, `primary_cuda_gpu`), added M3–M5 API endpoints & `/api/v1/patient/**` scalar-only portal invariants, corrected repo structure (`infra/keycloak/`, `22` backend test classes, `18` Vitest files, CDP browser E2E note), updated migration rules (`V1–V13` immutable, `V14+` additive only, `SPRING_FLYWAY_ENABLED=false`, uncommitted working tree beyond `cbee2b0`), and reconciled security/track ownership gates. |
| 4 | [`docs/engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`](../../engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md) | Distinguished `somnisense-advanced-postgres` (`:5434`, `V12`, `21` `FORCE RLS` tables) vs `somnisense-stage5-live-postgres` (`:5435`, `V13`, `23` `FORCE RLS` tables), documented single-disk (`DiskNumber 0`) backup limitation, updated drill verification queries (`V1–V13`, `FORCE RLS` table count, `users`/`tenants`/`audit_logs`), added `attempts/` crash-residue note, and documented gated canonical `:5434` V13 cutover prerequisites. |
| 5 | [`docs/engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md`](../../engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md) | Added `SOMNISENSE_DB_PORT`, `SPRING_FLYWAY_ENABLED` (`false` after migration), `SOMNISENSE_OIDC_*` / `OIDC_ISSUER_URI`, `SOMNISENSE_SESSION_COOKIE_NAME`, and `SOMNISENSE_INFERENCE_REQUEST_TIMEOUT_SECONDS` (`240`); replaced stale M1/M2 `NOT IMPLEMENTED` section with implemented M3–M5 controls vs remaining production/canonical gates (DB-aware readiness probe, orphaned `attempts/` GC, `PATCH /admin/tenants/{tenantId}/status`, live non-local OIDC validation, and `local-dev` JWT nuances). |
| 6 | [`docs/engineering/WINDOWS_11_DEVELOPER_SETUP.md`](../../engineering/WINDOWS_11_DEVELOPER_SETUP.md) | Added `SPRING_FLYWAY_ENABLED=false` & `:5435` vs `:5434` M5 DB distinction, updated backend (`V1–V13` Testcontainers, `22` Java test classes, Stage 3B/3C `9/9`) and frontend (`18` Vitest files, cached `chromium-1255` CDP note) expectations, and added Windows troubleshooting rows (`ddl-auto: validate` `:5434` `V12` mismatch, `cmd /c` quote stripping, 16 GB RAM co-residency guardrail). |
| 7 | [`docs/engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md`](../../engineering/PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md) | Reconciled document status from `NOT IMPLEMENTED` to `IMPLEMENTED IN M3-B / M3-C / M5 (V11–V13) — CANONICAL V13 CUTOVER & PRODUCTION DEPLOYMENT GATED`, added Section 0 implementation reconciliation table linking M3-B/M3-C/M5 reports, and preserved historical Section 1–2 design text with clear historical framing. |

---

## 2. Verification Results

- **Relative Markdown Link Verification:** Automated check across all 7 edited documents plus [M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md](M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md) and this synchronization report confirmed **`0` broken relative links**.
- **Secret Hygiene Verification:** Regex credential/token scan across all updated documents confirmed **`0` leaked tokens, passwords, or private keys**.
- **Java / API Symbol & Route Consistency:** Verified controller/service class names (`OidcBffConfiguration`, `RlsTransactionConfiguration`, `SecurityConfig`, `TenantContextJpaTransactionManager`, `DbContextHolder`, `PatientPortalSummaryService`, `DurableInferenceQueueService`, `IdentityLifecycleService`, `GovernanceAdminController`, `PatientController`, `PatientPortalController`), React routes (`frontend/src/app/routes.tsx`, `navigation.ts`), and endpoints match actual repository code.
- **Boundary & Scope Check (`git status` / file mtimes):** Only the 7 authorized documentation files and this report were modified/created during the synchronization task. Zero modifications to source code, tests, configs, `V1–V13` SQL files, frozen M1 bundles, `.env`, or Git history. PostgreSQL `:5434` (`12|12`) and `:5435` (`13|13`) were not accessed or altered.

---

## 3. Unresolved Out-of-Scope Documentation Gaps

The following items sit intentionally outside the 7-file authorization boundary and were **not** modified:

1. **Historical Pre-Implementation Architecture & Planning Specs:** [`API_AND_DATA_CONTRACT_PLAN.md`](../../engineering/API_AND_DATA_CONTRACT_PLAN.md), [`BACKEND_IMPLEMENTATION_PLAN.md`](../../engineering/BACKEND_IMPLEMENTATION_PLAN.md), [`DATABASE_DESIGN_AND_MIGRATION_PLAN.md`](../../engineering/DATABASE_DESIGN_AND_MIGRATION_PLAN.md), [`FRONTEND_IMPLEMENTATION_PLAN.md`](../../engineering/FRONTEND_IMPLEMENTATION_PLAN.md), and [`PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md`](../../architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md) remain frozen historical M1 planning documents; normalizing them requires separate authorization or explicit `[HISTORICAL]` headers.
2. **M5 Stage 2–4 Platform Reports (`docs/milestones/platform/`):** Detailed M5 Stage 2–4 records live in session logs and [M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md](M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md) rather than standalone Stage 2/3A/3B/3C/4 markdown reports under `docs/milestones/platform/`.
3. **Non-Portable Links in Historical Docs:** Earlier M2/M3 milestone docs (e.g., `M3_C_I2_FAILURE_DIAGNOSIS_REPORT.md`) still retain workstation-specific `file:///C:/Users/LORD/...` links outside this 7-file scope.
4. **Canonical V13 Cutover & Optional Production Hardening:** Applying `V13` to `:5434`, configuring `management.endpoint.health.group.readiness.include=readinessState,db`, adding `attempts/` orphan GC, exposing `PATCH /api/v1/admin/tenants/{tenantId}/status`, and running a live non-`local-dev` Keycloak OIDC smoke pass remain gated for dedicated approval.
