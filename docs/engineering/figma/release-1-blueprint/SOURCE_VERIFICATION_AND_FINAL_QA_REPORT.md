# SOMNISENSE ADVANCED — Source Verification & Final QA Report (Release 1 Figma Blueprint)

**Date:** 2026-12-29  
**Final Status:** **`SOURCE_VERIFIED_WITH_DESIGN_LIMITATIONS`**  
**Prototype Framing:** Retrospective, **non-clinical research prototype** only. No clinical diagnosis, medical screening, treatment recommendation, clinical efficacy, independent clinical validation, or regulatory certification claims.

---

## 1. Local Workspace
`C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`

## 2. Repository & GitHub Identity
- **Local `origin` remote:** `https://github.com/lordsins000/somnisense-advanced.git`
- **Authenticated GitHub account (`gh auth status`):** `lordsins000`
- **Repositories found on `lordsins000`:**
  - `lordsins000/somnisense-advanced` (public, default branch `main`, pushed `2026-12-18T17:18:54Z`)
  - `lordsins000/SomniSense-Minor-Project-Final` (private, pushed `2026-11-30T16:19:26Z` — older predecessor)
  - `lordsins000/SomniSense` (public, pushed `2026-11-27T07:24:18Z` — older predecessor)
- **Intended repository `lordsins000/SomniSense_Minor`:** **Does NOT exist on GitHub (HTTP 404 Not Found).**

## 3. Local Branch & Exact HEAD SHA
- **Branch:** `phase1/p1-foundation-remediation`
- **HEAD SHA:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (`docs(ux1): record final live runtime qualification`)
- **Upstream tracking branch:** None configured.

## 4. Remote Default Branch & Relevant Branch HEADs (`lordsins000/somnisense-advanced`, 18 branches)
- **Default branch `main`:** `17af181e7e95d92a8fd565d2b08e971d9a6bb81b`
- **`ux1/product-experience-redesign`:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (**exact match to local HEAD**)
- **`integration/phase1-core-remediation`:** `72b8f5322c6c65f83deab872d6634b0125b23494`
- **`p2/p2-final-closure-readiness`:** `20f4fdb84e6237d49af500278bf4e27d5d7c9792`

## 5. Local-vs-Remote Source Comparison
- **GitHub `ux1/product-experience-redesign` commit equals local `HEAD` (`0e41300b...`).**
- **Local working tree is strictly newer than any remote branch** because it carries `112` modified tracked files and `345` untracked files (P1–P7, UX redesign, CSV reconciliation, T1/concurrency incident reports, and Figma drafts) not pushed to GitHub (`pushedAt: 2026-12-18`).
- **Authoritative Source of Truth used:** **Local working tree** at `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`.

## 6. Working-Tree State (At Start of Task)
- **Staged:** `0`
- **Modified tracked:** `112`
- **Untracked:** `345` (prior to creating `SOMNISENSE_RELEASE_1_FIGMA_HANDOFF.zip`)
- **Note:** Only files inside `docs/engineering/figma/` were updated/created in this assignment; zero application source, config, migration, model, or runtime files changed.

## 7. Source Areas Inspected (Read-Only)
- **Frontend:** `routes.tsx`, `config/navigation.ts`, `portalUtils.ts`, `styles/tokens.css`, `styles/index.css`, `AppShell.tsx`, `SidebarNav.tsx`, `TopHeader.tsx`, `NonClinicalBanner.tsx`, all active pages (`PortalEntryPage`, `PortalLoginPage`, `AccessRequiredPage`, `OverviewPage`, `PatientRegistryPage`, `RecordingsPage`, `RecordingDetailPage`, `SignalQualityPage`, `InferenceRunsPage`, `EventAnalysisPage`, `ClinicalReviewQueuePage`, `ClinicalStudyReviewPage`, `ResearchPage`, `PatientPortalPage`, `AdminGovernancePage`, `SettingsPage`, `GatewayAccessPage`, `SimulatorPage`, `PlannedModulePage`, `NotFoundPage`), admin/portal/recording/clinical UI components, `types/api/{index,p2,p4}.ts`, `lib/api/{csrf,env}.ts`, `lib/recordings/fileInspector.ts`.
- **Spring Boot Backend:** All **11 REST controllers (91 mapped handler methods)**, `SecurityConfig.java`, `OidcBffConfiguration.java`, `SessionAccessGuard.java`, `GlobalExceptionHandler.java`, `IdentityLifecycleService.java`, `SessionService.java`, `StudyAssetService.java`, `StudyReadinessService.java`, `AuthoritativeAssetResolver.java`, `RecordingInspectorService.java`, `StreamValidator.java`, `RecordingFinalizationService.java`, `InferenceOrchestrationService.java`, `ModelRuntimeReadinessService.java`, `ClinicalWorkflowStateMachine.java`, `ClinicalWorkflowService.java`, `ClinicalReportService.java`, `ClinicalReportPdfGenerator.java`, `PatientPortalSummaryService.java`.
- **Database Source (Declared Schema Only):** JPA entities + Flyway migrations `V1`–`V25` (no live DB queried).
- **FastAPI / ML Service:** `inference_service/somnisense_inference/{main,schemas,quality_audit,inference_engine,bundle,config,security,gpu_admission,audio_safety}.py`, `data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/bundle_manifest.json` (`27` artifacts + `bundle_manifest.json` = `28` files), plus optional `simulator_service` route inventory.
- **Incident Evidence:** `QUALITY_CHECK_500_ROOT_CAUSE_REPORT.md` & `FAILURE_AND_LIMITATION_REGISTER.md` (2026-12-28 T1 run `smoke-20261228-170334-db74ca`).

## 8. Previous-Documentation Errors Corrected
1. **Repository identity resolved:** Earlier draft stated Git identity was blocked (`CodexSandboxOffline` dubious ownership); resolved cleanly here with exact branch, HEAD SHA, GitHub account, and remote branch comparison.
2. **Spring handler count corrected:** Confirmed **91** mapped handler methods across **11** controllers (fixed from initial `90`).
3. **Discovered 3 concrete `system_admin` bugs (`BLK-05`):**
   - `AdminGovernancePage.tsx:59` & `ReviewerOversightPanel.tsx:125` link `system_admin` to `/patients` and `/recordings/:sessionId` (both blocked by `RequireRole`).
   - `system_admin`-only portal-user linking UI is mounted inside `/patients` (`PatientRegistryPage.tsx:241-254`), unreachable by pure `system_admin`.
   - `ReviewerOversightPanel.tsx:148` calls `DELETE /sessions/{id}/assignments/{sub}`, guarded by `canManageAssignments` (owner `researcher_analyst` ONLY → HTTP 403 for pure `system_admin`).
4. **Declared RLS defense-in-depth gap documented:** `ROLE_system_admin` policies remain on `recording_sessions` (incl. `study_notes`), `stream_assets`, `signal_quality_assessments`, `prediction_runs`, and `predicted_event_intervals` in `V12`/`V16` (HTTP layer blocks them).
5. **Expanded 4-layer CSV/JSON parity gaps (`BLK-02`):** Documented 500,000-row off-by-one (`RecordingInspectorService.java:523` vs `StreamValidator.java:255` & `quality_audit.py:228`), naive `split` vs RFC-4180 quoting, numeric literal differences, `[0,50)` silent model-grid masking, HR finalization mismatches, and JSON token-cap gap.
6. **`SQE v1.0.1` myth resolved (`BLK-11`):** Confirmed zero `SQE` symbol exists in Java/Python/bundle — UI display text only (`phase6b_qc_24_v1`).
7. **Core `/finalize` route location clarified:** Resides in `SimulatorController.java:34` (core Release 1 route, NOT optional simulator).
8. **Undefined CSS error tokens caught (`BLK-11`):** `status-error-*` (`PatientReleasedReportsSection.tsx:122`) and `text-danger` (`SettingsPage.tsx:297`, `TenantGovernancePanel.tsx:131`, `UserGovernancePanel.tsx:253`).
9. **P6B regime caveats confirmed (`BLK-12`):** All 4 consensus hysteresis regimes carry `"validated_for_unseen_runtime": false` in `bundle_manifest.json:122-146`.

## 9. Ten Deliverables Created / Updated (`docs/engineering/figma/release-1-blueprint/`)
1. `FIGMA_RELEASE_1_SITEMAP.md`
2. `FIGMA_SCREEN_BY_SCREEN_BLUEPRINT.md`
3. `FIGMA_FIELD_AND_COMPONENT_CATALOG.md`
4. `FIGMA_INTERACTION_AND_STATE_SPECIFICATION.md`
5. `FIGMA_ROLE_BASED_WORKFLOW_MAP.md`
6. `FIGMA_REPORT_AND_PDF_DESIGN_SPEC.md`
7. `FIGMA_DESIGN_SYSTEM_SPEC.md`
8. `FIGMA_UNRESOLVED_QUESTIONS_AND_BLOCKERS.md`
9. `FIGMA_BACKEND_TRACEABILITY_MATRIX.md`
10. `FIGMA_READY_TO_DESIGN_CHECKLIST.md`

Plus this report (`SOURCE_VERIFICATION_AND_FINAL_QA_REPORT.md`) and handoff archive `docs/engineering/figma/SOMNISENSE_RELEASE_1_FIGMA_HANDOFF.zip` (containing all 10 deliverables + this report + `00_READ_ME_FIRST.md`).

## 10. Screen Inventory & Coverage
- **19 named React routes + `*` fallback = 20 entries (`SCR-01` through `SCR-20`).**
- `NAV_ITEMS` contains **0** `planned` entries (`PlannedModulePage.tsx` unused at runtime).
- Optional `/simulator` (`SCR-19`) is documented as **excluded from primary Release 1**.

## 11. Field / API / Permission Traceability Coverage
- All **91 Spring Boot controller handlers** + **8 FastAPI internal inference endpoints** traced to DTOs, guards, services, entities/tables, and source line ranges.
- All persisted vs. computed vs. DTO-only vs. backend-hidden fields distinguished explicitly.
- Patient-safe PDF vs. clinician PDF omission matrix verified field-by-field (`ClinicalReportPdfGenerator.java:49-206`, `P4Dtos.java:219-242`).

## 12. Design-System Verification
- All **60** unique hex color values verified verbatim against `frontend/src/styles/tokens.css` (Light + Dark).
- Typography, radii, shadows, motion, reduced-motion, layout dimensions, UI primitives, and breakpoints extracted directly from source.
- External TweakCN URL (`https://tweakcn.com/themes/cmmea3qbd000004jvb99v39cd`) could not be fetched offline; **source `tokens.css` takes precedence**.

## 13. Independent QA Findings & Fixes
An independent read-only QA subagent (`independent-code-reviewer`, verdict **`APPROVE WITH NOTES`**) checked all 10 deliverables against live source and found **0 Critical, 0 High, 2 Medium, and 3 Low** defects — **all 5 reconciled prior to packaging**:
- Fixed Spring handler count `90` → `91`.
- Added third undefined `text-danger` location (`UserGovernancePanel.tsx:253`).
- Normalized all `BLOCKER-XX` prefixes to canonical `BLK-XX`.
- Corrected exact line citations in `main.py`, `AuthController.java`, `IdentityLifecycleService.java`, `PatientReleasedReportsSection.tsx`, `SettingsPage.tsx`, `TenantGovernancePanel.tsx`, `SignalQualityPage.tsx`, `PatientRegistryPage.tsx`, `V12`/`V16`, `StreamValidator.java`, `StudyAssetService.java`, `ClinicalReportPdfGenerator.java`, and `ClinicalReportService.java`.
- Added backend US Letter (`612×792 pt`, `48 pt` horizontal margins) PDF note.

## 14. Unresolved Blockers Summary
See `FIGMA_UNRESOLVED_QUESTIONS_AND_BLOCKERS.md` (`BLK-01` through `BLK-15`), led by:
- **`BLK-03` (Critical — Release Gate):** 2026-12-28 T1 `POST /api/v1/sessions/{sessionId}/quality-check` HTTP 500 `INTERNAL_ERROR` (`INCONCLUSIVE`; T2/T3 skipped; `GlobalExceptionHandler` logs no stack trace).
- **`BLK-01` (High):** User-selected column mappings not honored by `StreamValidator`/`quality_audit.py` (positional col 0/1).
- **`BLK-02` (High):** 4-layer CSV/JSON validation discrepancies (500k off-by-one, quoting, numeric literals, `[0,50)` masking, HR finalization, JSON token cap).
- **`BLK-05` (High):** `system_admin` broken links, unreachable patient-link UI, 403 on reviewer revoke, and `V12`/`V16` RLS defense-in-depth gap.

## 15. Screens Fully Ready for Figma (14)
`SCR-01` (`/`), `SCR-02` (`/admin/login`), `SCR-03` (`/user/login`), `SCR-04` (`/access-required`), `SCR-05` (`/workspace`), `SCR-07` (`/recordings`), `SCR-11` (`/event-analysis`), `SCR-12` (`/clinical-review`), `SCR-13` (`/clinical-review/:sessionId`), `SCR-14` (`/research`), `SCR-15` (`/patient-portal`), `SCR-17` (`/settings`), `SCR-18` (`/gateway-access`), `SCR-20` (`*`).

## 16. Screens Ready Only for Annotated / Provisional Wireframes (4)
`SCR-06` (`/patients`), `SCR-08` (`/recordings/:sessionId`), `SCR-09` (`/signal-quality`), `SCR-10` (`/inference-runs`).

## 17. Screens Blocked / Excluded (2)
- **Partially blocked on backend/route alignment (1):** `SCR-16` (`/admin` — Reviewer Oversight revoke 403, missing Patient Links tab, unexposed suspend/revoke APIs).
- **Excluded from primary Release 1 (1):** `SCR-19` (`/simulator` — optional, disabled by default).

## 18. Exact Verification Limitations
- **Not runtime verified in this task:** No application services, databases, Docker containers, Keycloak OIDC/BFF login/logout/CSRF flows, migrations, GPU/CPU inference, PDF downloads, or T1–T3 concurrency tests were executed.
- **Live DB / RLS state:** Only declared Flyway `V1`–`V25` SQL files on disk were read (`V15`–`V25` untracked in Git; no repo-level historical hash manifest predating 2026-12-26).
- **External Downloads ZIPs (`BLK-13`):** Filenames in `C:\Users\LORD\Downloads\` were visible, but reading contents outside the workspace was blocked by the terminal sandbox (`UnauthorizedAccessException`).
- **TweakCN external URL & rendered WCAG contrast:** URL not fetched offline; rendered contrast ratios must be checked inside Figma/browser tooling.
- **Clinical / regulatory validation:** Not performed and not claimed.

## 19. Protected State Confirmation
No frontend, backend, FastAPI, entity, migration (`V1`–`V25`), P6B/SQE artifact, dataset, model weight, Docker container, service, persistent UAT record/volume, or Git configuration/history was modified. Zero Git write operations (`stage`, `commit`, `push`, `pull`, `merge`, `rebase`, `checkout`, `reset`, `stash`) or `safe.directory` changes were executed. Only documentation deliverables under `docs/engineering/figma/` were written.
