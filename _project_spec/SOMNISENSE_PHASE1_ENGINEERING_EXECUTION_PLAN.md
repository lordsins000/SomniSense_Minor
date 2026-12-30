# SOMNISENSE ADVANCED — Phase 1 Engineering Execution Plan

**Plan version:** 1.0  
**Planning date:** 23 December 2026  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Status:** Planning baseline — **implementation not authorized**  
**Project authority:** Project Lead  
**Primary implementation agent (after authorization):** Antigravity  
**Independent engineering review:** Codex  
**System architecture / sequencing:** ChatGPT

---

## 1. Purpose and decision status

This plan converts the reconciled Phase 0C audit into a controlled, test-verifiable Phase 1 work programme. It is intended to be implementation-ready, but it is **not an instruction to begin implementation**.

Phase 0C found the application not ready for Release 1 and identified 27 unique findings (`F-001`–`F-027`). The reconciled register contains 2 Critical, 4 High, 11 Medium, 8 Low, 1 Planning Risk, 1 finding not verified as a defect, and 3 Informational findings. Phase 1 is limited to the identity, authorization, patient/study domain, reliability and foundational security work described below. Later phases retain responsibility for upload expansion, real model execution, clinical reporting/release and final packaging.

**Hard rule:** Until the Project Lead separately authorizes Phase 1 implementation, no code, schema, dependency, model, deployment or Git state may be changed. This plan authorizes documentation and review only.

## 2. Authoritative project boundaries

The following boundaries apply to every workstream:

1. The only approved development root is `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`. Do not access former project roots or the `I:` drive for project development, data, runtime or model assets.
2. SOMNISENSE Basic remains a separate frozen project. Do not copy its implementation or model into this application, merge it, retrain it or modify it.
3. The simulator is excluded from Release 1. Do not repair, extend, integrate, test as a product feature, or otherwise modify simulator code. Preserve it untouched.
4. Keep raw recordings private. Never commit recordings, patient records, restricted datasets, credentials, keys, certificates, `.env` files or local databases to GitHub.
5. Preserve existing Git branches, commits, tracked modifications and untracked files. No reset, clean, force-push, merge, cherry-pick, rebase, destructive checkout or broad deletion is permitted without separate authorization.
6. Do not apply migrations to a data-bearing database. Any approved schema work must be tested against an isolated disposable PostgreSQL environment; database execution remains a separate gate.
7. Do not claim diagnosis, AHI, severity classification, treatment recommendations, clinical validation, regulatory clearance, live monitoring or emergency-alert capability unless separately evidenced and approved. AI output remains decision support pending doctor review.

## 3. Approved architectural and product decisions

The following decisions have been approved by the Project Lead and are treated as the planning baseline:

| Area | Approved direction | Engineering consequence |
|---|---|---|
| Identity | Retain Keycloak OIDC with the existing backend-for-frontend (BFF) pattern. | Do not add a parallel local-password identity system. Reconcile account provisioning and lifecycle around the chosen OIDC flow. |
| Deployment topology | Prefer same-origin BFF architecture. | Avoid introducing cross-origin browser/API access by default. Confirm the actual TLS/reverse-proxy termination point before assigning CSP/HSTS responsibilities. |
| Admin | Administrative role only; no automatic clinical approval authority. | Admin privileges must not implicitly grant doctor review, report approval or release. |
| Doctor | Clinical oversight, authorized study review, clinician notes and approval/release responsibilities. | Clinical actions must be explicit, auditable and enforced by backend authorization. |
| Staff | Patient registration, study creation and recording uploads. | Staff may perform operational intake but cannot approve or release clinical reports by default. |
| Patient | Own permitted profile and released reports only. | No raw inference payloads, internal run states, model metadata, unapproved metrics, other-patient data or clinician-only notes. |
| Model | Retain P6B as the configured baseline pending final model approval. | Use the code-observed P6B contract for planning only; final model acceptance, source verification and asset transfer remain separately gated. |
| Synthetic data | Preserve existing synthetic-patient restrictions. | Do not weaken the current prohibition on synthetic/simulator-origin patient portal access to make a demo easier. |
| Data minimization | Collect the minimum necessary patient data. | Exact field list must be justified and reviewed before schema changes; do not add broad medical-history fields by assumption. |
| Workflow states | Keep technical processing status separate from clinical workflow/report status. | A completed inference run is not an approved report and must never cause patient release automatically. |
| Asset history | Use immutable asset versions and preserve historical analysis inputs. | Corrections must create new versions/runs; old assets and provenance must remain traceable. Detailed implementation is scheduled for a later phase. |
| External signed PDF | Defer optional doctor-uploaded external signed-PDF workflow. | Do not include `F-017b` in Phase 1 or the initial Release 1 critical path unless separately reopened. |
| Simulator | Excluded from development, repair and integration. | No simulator workstream or simulator-related product acceptance criteria. |

## 4. Repository and release policy

The Project Lead has approved the destination policy for future GitHub work:

- New personal-account repository name: **`SomniSense_Minor`**.
- Owner: the user's personal GitHub account.
- Do not use the previous repository, any team/organization repository, or any other remote as the publication destination.
- Repository creation has **not** been performed. The new repository must not be described as existing until verified.
- Future branches, commits, pushes and releases for this project must target the new personal repository once it has been created and separately authorized for use.

The current audit's branch/commit figures are a Phase 0C snapshot, not a permanent current-state guarantee. Before selecting a baseline, perform a fresh read-only inventory of the local branch, `HEAD`, remotes (redacting credentials), tracked modifications, untracked files and ancestry against candidate refs. The 6 pre-existing modified tracked files and all untracked material reported during Phase 0C must be accounted for individually. No content may be silently discarded or overwritten.

**Baseline decision gate:** provide the Project Lead with a short evidence table showing candidate source refs, exact commits, clean/dirty status, changes unique to each candidate, and a recommended baseline. Do not merge or create an implementation branch until separately authorized. Do not push to the new repository as part of this planning stage.

## 5. Phase 1 scope

### Included

- Root-cause investigation and correction of the confirmed storage test error (`F-008`).
- Keycloak OIDC BFF and account-lifecycle reconciliation (`F-004`).
- Release 1 role/permission mapping and least-privilege enforcement (`F-005`, `F-015a`, `F-015b`).
- Active-tenant role scoping in the frontend (`F-013`).
- Revocation/session hygiene (`F-016`).
- Patient domain requirements with minimum necessary fields and approved account linking (`F-006`).
- Tenant-scoped patient search and bounded pagination (`F-026`).
- Study metadata and separation of technical and clinical lifecycle states (`F-027`).
- Review of tenant-scoped uniqueness implications (`F-014`), without assuming a schema change before approval.
- Rate limiting and deployment-matched security configuration (`F-011a`, `F-011b`).
- Patient-portal containment: remove access to unapproved run summaries and internal processing metadata (`F-002`, `F-024`); patient-facing report delivery itself remains in a later phase.
- Defense-in-depth review of patient portal projection context (`F-012`).
- Targeted backend, frontend, authorization, tenant-isolation and regression verification.

### Explicitly deferred

| Deferred work | Planned phase / reason |
|---|---|
| Clinician-friendly multi-file upload, channel detection, guided mapping, model-aware readiness panel and preflight metadata (`C.9 A–H`) | Phase 2. Preserve original files and the current verified parsing contract while designing the expanded pipeline. |
| Immutable asset replacement/versioning and correction/re-analysis workflow (`F-025`) | Phase 2. Phase 1 defines the domain boundary only; do not implement upload replacement here. |
| Orphan-blob reconciliation (`F-018`) and authorized original binary download (`F-017a`) | Phase 2. |
| Python 3.12 environment creation, `uv sync`, frontend dependency installation and model runtime provisioning | Separate environment/dependency authorization; not part of this plan's execution. |
| Copying or transferring the 28-file P6B runtime bundle (`F-003`) | Separate model-source and copy-only-transfer authorization. |
| Real inference, model parity and inference-runtime verification | Phase 3, after approved runtime setup and verified assets. |
| Report entities, report versioning, clinician notes, review queue, approve/return/release, PDF generation and notifications (`F-001`) | Phase 4. Phase 1 establishes identity/domain foundations and blocks premature patient disclosure. |
| Optional external signed-PDF upload (`F-017b`) | Deferred by Project Lead decision. |
| Full Patient/Doctor/Staff/Admin dashboard redesign and UX polish | Later role-dashboard phase; Phase 1 changes only what is required for authorization correctness and clear navigation. |
| Dockerfile or deployment-topology changes | Separate deployment-modification authorization. |
| Simulator repair, features, integration or acceptance tests | Excluded from Release 1. Preserve untouched. |

## 6. Ordered work programme

### P1.0 — Pre-implementation readiness and preservation gate

**Purpose:** Establish a safe, reproducible starting point before any implementation branch or data/schema operation is touched.

**Tasks**
- Reconfirm the exact approved C: workspace and repository root locally.
- Capture fresh read-only evidence: branch, `HEAD`, sanitized remotes, `git status --short`, tracked diff inventory, untracked file inventory, candidate refs and commit ancestry.
- Reconcile the 6 pre-existing modified tracked files noted by Phase 0C and all untracked files; classify each as preserve, carry forward, archive after approval, or unrelated. Do not move/delete anything during the inventory.
- Reconfirm the authoritative specification archive hash (`8CFFFFE6A956DDB61931D2E83AFEF7248BE67C58090CF1FB2722C685C26A131F`) against the local file before implementation planning is finalized.
- Establish the new personal GitHub repository only when the Project Lead separately authorizes repository creation. Verify owner, exact name, privacy, empty/initial state and remote URL before connecting it.
- Produce a baseline recommendation and a change-preservation map. No branch mutation or history rewrite in this gate.

**Exit evidence**
- Exact current local state captured.
- Every existing modification/untracked file accounted for.
- Recommended implementation base selected with evidence and approved by the Project Lead.
- New repository destination verified if/when created.
- No existing work discarded and no GitHub push performed.

### P1.1 — Storage reliability diagnosis (`F-008`)

**Purpose:** Resolve the confirmed `AtomicFilesystemPromotionTest` error without assuming the root cause.

**Tasks**
- Reproduce the exact failing test in the authorized local environment and record the full exception chain, OS/filesystem context and test conditions.
- Instrument/inspect the `IOException` path in `LocalFilesystemBlobStorageAdapter` so the underlying cause is preserved in diagnostics; do not mask the exception while investigating.
- Test atomic-promotion behavior under concurrent readers and writers using isolated temporary files/directories, not live patient assets.
- Determine whether the issue is application logic, filesystem semantics, test synchronization, file-handle lifetime or another reproducible cause. Record hypotheses separately from proven causes.
- Implement the smallest root-cause fix only after evidence establishes the cause.

**Acceptance**
- The original failure is reproducible before the fix or its non-reproducibility is explained with evidence.
- Root cause and fix are documented; the original exception cause is not silently discarded.
- Concurrent readers observe only complete old or complete new content—never a partial canonical payload.
- The targeted storage suite passes on the supported Windows environment and relevant CI operating systems.
- No unrelated storage semantics, retention behavior or file permissions are changed.

### P1.2 — Identity, account lifecycle and role authorization (`F-004`, `F-005`, `F-013`, `F-015a`, `F-015b`, `F-016`)

**Purpose:** Make the backend authorization model match the approved Admin / Doctor / Staff / Patient product roles while retaining Keycloak OIDC BFF.

**Tasks**
- Map existing internal roles to the approved product roles using the actual permission matrix and endpoint inventory. Do not map by name alone.
- Keep Keycloak as the identity provider and the BFF as the browser-facing security boundary. Do not introduce a second local-password system.
- Specify and verify the account lifecycle around secure administrator provisioning of doctor/staff accounts, activation/deactivation, role assignment, tenant membership, session expiry and revocation. Patient identity must be explicitly linked to a patient record through a trusted process; never infer the link from matching name/email alone.
- Ensure Admin can administer accounts/workspace settings but does not inherit clinical review, patient-record editing or approval/release rights merely because it is Admin.
- Ensure Staff can register patients, create studies and perform intake/upload operations within its authorized tenant; Staff cannot approve or release reports by default.
- Ensure Doctor can access only authorized/assigned patient and study records and owns clinical review/approval/release actions.
- Ensure Patient can access only the explicitly linked patient's own permitted profile and released report artifacts.
- Correct frontend role derivation so it uses the active tenant membership/context only; do not merge permissions from other tenant memberships (`F-013`). Backend authorization remains authoritative.
- Restrict `GET /api/v1/models` and equivalent internal registry information from Patient accounts (`F-015b`). Review all `system_admin` clinical permissions and remove privileges inconsistent with the approved Admin-only role (`F-015a`).
- Add explicit session-revocation hygiene for platform-role and tenant-membership revocations (`F-016`), consistent with the existing JDBC session model.
- Preserve the existing Keycloak OIDC BFF, CSRF and server-side session protections. Treat local-development identity shortcuts as test/local-only and ensure they cannot become a production authentication path.

**Acceptance**
- A documented role/permission matrix covers each protected endpoint and object type.
- Backend tests prove both allowed and denied behavior for each role, including cross-tenant and wrong-patient negative cases.
- Admin cannot approve/release a report or read clinical content by virtue of Admin alone.
- Staff cannot perform doctor-only review/approval/release actions.
- Patient cannot enumerate patients, access another patient's assets, retrieve raw run payloads or query model-registry metadata.
- Frontend role visibility follows the selected active tenant, but hiding controls is never treated as authorization.
- Role or membership revocation takes effect according to the documented session policy.
- Keycloak logout/session expiry behavior is tested end to end or explicitly marked not verified where the necessary local service setup is not yet authorized.

### P1.3 — Patient and study domain foundation (`F-006`, `F-014`, `F-026`, `F-027`)

**Purpose:** Support multiple recorded studies per patient with the minimum necessary patient information and explicit operational/clinical workflow context.

**Tasks**
- Prepare a field-level patient data proposal. For every field, state purpose, required/optional status, permitted reader/editor roles, retention considerations and whether it is truly needed for Release 1. Do not add broad medical-history fields or sensitive identifiers without a documented purpose.
- Keep Patient separate from login identity. Preserve an explicit patient-account link and do not rely on name/email matching.
- Add/update patient create, view and edit contracts only for the approved roles and minimum field set.
- Design tenant-scoped patient search by only the approved identifiers. Add bounded server-side pagination, deterministic ordering, maximum page-size caps and safe search-term escaping. Preserve PostgreSQL RLS as a second enforcement layer; do not rely on frontend filters.
- Review the current global `patient_pseudonym` uniqueness rule (`F-014`). Produce a recommendation on whether uniqueness should be tenant-scoped; do not treat an existence-disclosure exploit as demonstrated, and do not change the constraint until the Project Lead approves the exact behavior.
- Specify the minimum required study metadata, including the study occurrence date/time and timezone, relevant study/protocol label, ordering/assigned clinician reference where applicable, creator and concise study notes only where needed.
- Preserve one Patient → many Studies. Every study must reference one patient and remain within the authorized tenant.
- Separate technical status (upload/validation/queue/inference completion or failure) from clinical workflow status (for example, awaiting doctor review, returned for correction, approved, released). Define allowed transitions, actor permissions and audit events independently.
- Keep all historical run and input-asset references immutable. Phase 1 may define the relationship but must not implement asset replacement or re-analysis mechanics (Phase 2).

**Acceptance**
- Field-level patient data dictionary and study metadata contract approved before schema edits.
- Multiple studies per patient are supported without overwriting previous study or report history.
- Patient search is tenant-scoped, permission-checked, paginated and bounded.
- Duplicate detection follows the approved tenant-scoped identifier policy.
- Technical processing status cannot be mistaken for clinical approval/release status.
- Study state transitions are validated server-side and recorded with actor/time where required.
- Migration proposal preserves existing data, indexes, constraints and tenant RLS. Any actual migration file edit or database execution waits for the separate migration authorization gate.

### P1.4 — Security hardening and tenant-boundary assurance (`F-011a`, `F-011b`, `F-012`)

**Purpose:** Close foundational security gaps while preserving the selected same-origin BFF design.

**Tasks**
- Design bounded rate limiting / brute-force protections for applicable authentication-adjacent and sensitive application endpoints (`F-011a`). Decide which controls belong in Keycloak, the BFF/backend or the edge proxy; avoid duplicate or bypassable limits.
- Keep browser/API traffic same-origin through the BFF/reverse-proxy arrangement. Do not add permissive wildcard CORS. Only introduce explicit CORS entries if a separately approved deployment topology requires them.
- Identify the actual TLS termination point. Apply production CSP/HSTS and secure-cookie requirements at the correct layer; preserve the known local-loopback HTTP exception only in the local profile (`F-011b`, `F-022`).
- Review the patient-portal projection context and retain explicit tenant/patient binding. Apply the defense-in-depth improvement in `F-012` only if it preserves the existing authorization semantics.
- Ensure logs and audit events record security-relevant actions without recording secrets, tokens, raw audio, unnecessary clinical data or patient payloads.

**Acceptance**
- Rate-limit behavior is deterministic, bounded and covered by tests; legitimate workflows are not silently locked out.
- Same-origin requests work; untrusted origins are not allowed by default.
- Production security headers/cookies are verified at the actual TLS boundary; local-only exceptions cannot leak into production configuration.
- Tenant and patient object access is denied by backend checks even when the caller guesses identifiers or bypasses the UI.
- Audit logging is useful for attribution and review while minimizing sensitive payload exposure.

### P1.5 — Patient-portal containment and clinical guardrails (`F-002`, `F-024`, `F-012`)

**Purpose:** Enforce the approved rule that patients see their own profile and released reports only.

**Tasks**
- Remove or deny patient-facing access to raw analysis-run summaries, intermediate processing states, failure states, model operating regime, calibration status, synchronization metadata and other internal execution details (`F-024`).
- Do not expose completed AI metrics directly as a patient-facing result without a report object, explicit doctor review and release (`F-002`).
- Until the reporting/release subsystem exists in Phase 4, make patient-facing report/run endpoints return no unapproved run information. The safe interim behavior is denial or a profile-only response—not a provisional display of analysis output.
- Keep patient access bound to the explicit patient-account link, tenant scope and current consent/authorization rules.
- Preserve synthetic/simulator-origin portal restrictions. Do not weaken DB triggers, application checks or account-link rules to create a synthetic patient login demo.

**Acceptance**
- Patient API responses expose no unapproved analysis run, internal state, model metadata, clinician-only note or raw inference result.
- Patient can access only the linked patient's own profile and, once Phase 4 exists, only explicitly released report artifacts.
- A report cannot become patient-visible through inference completion, job status or an Admin action alone.
- Negative tests cover guessed IDs, cross-tenant IDs, wrong patient links, unreleased reports and synthetic-origin patients.
- The absence of the reporting subsystem is represented honestly; the interim portal does not fabricate reports or show inference metrics as reports.

### P1.6 — Consolidated verification and closeout

**Purpose:** Prove the Phase 1 foundation works as a whole before proceeding to recorded-asset work.

**Verification matrix**
- Backend unit tests for services, authorization guards, account lifecycle, patient/study validation, state transitions and rate limiting.
- Repository/API tests for tenant-scoped search and bounded pagination.
- PostgreSQL RLS and negative authorization tests using an isolated disposable database, only after database-test execution has been authorized.
- Frontend tests for active-tenant role selection, protected routes and denied/empty/loading/error states.
- Windows storage reliability regression suite for `F-008`.
- Integration tests for Keycloak OIDC BFF/session behavior, or explicit NOT VERIFIED status if the required local identity service has not been approved/started.
- Security regression checks for Patient access, Admin/Doctor/Staff separation, CSRF, session revocation, same-origin configuration and patient portal containment.
- A change inventory: files changed, migrations added (if separately authorized), commands run, exact exit codes, test counts, known skips and environmental limits.

**Acceptance**
- All in-scope Phase 1 tests pass, or each remaining failure is documented with severity, evidence and a blocked/unverified classification.
- No test uses a data-bearing database or restricted patient recordings.
- Existing migration history, model files, lockfiles and deployment configuration remain unchanged unless their specific gate was authorized.
- Independent Codex review returns PASS or records actionable findings; Antigravity resolves review findings before the closeout decision.
- Project Lead receives a Phase 1 closeout report and explicitly accepts or rejects progression to Phase 2.

## 7. Approval gates and current status

| Gate | Required authorization / evidence | Current status |
|---|---|---|
| Architectural defaults | Role, auth, patient-access and workflow direction | **Approved** — recorded in this plan. |
| Phase 1 plan | Review this execution plan and its acceptance criteria | **Submitted for review**. |
| Phase 1 implementation | Explicit authorization to modify application source code | **Not authorized**. |
| GitHub destination | Create/verify personal repository `SomniSense_Minor` | Destination policy **approved**; repository **not yet created/verified**. |
| Git baseline / branch operations | Fresh read-only comparison and Project Lead selection of the base; separate approval for branch or history mutations | **Pending**. |
| Database schema/migrations | Approve exact migration proposal and separately authorize any database execution | **Pending**. No migration edit or execution authorized. |
| P6B model | Final model approval, source identification and copy-only transfer authorization for all 28 files with SHA-256 verification | P6B retained as configured baseline; final approval and transfer **pending**. |
| Dependency/environment setup | Authorize frontend dependency installation and Python 3.12 / `uv` environment setup | **Pending**. |
| Deployment changes | Approve Dockerfile/Compose, proxy, TLS or deployment configuration edits | **Pending**. |
| Simulator | Release 1 simulator development/repair/integration | **Excluded**. |
| External signed PDF | Optional doctor-uploaded external PDF workflow | **Deferred**. |

An approval for one gate must not be interpreted as approval for another. In particular, approving this plan does not authorize migrations, installs, model transfer, deployment edits, GitHub creation or Phase 1 implementation.

## 8. Risk register and controls

| Risk | Consequence | Control |
|---|---|---|
| Dirty working tree or stale baseline mishandled | Loss of prior work or accidental use of an unsuitable base | Read-only inventory; file-by-file preservation map; explicit baseline approval; no destructive Git operations. |
| Role names mapped without endpoint-level review | Privilege escalation or blocked clinical workflows | Backend endpoint/permission matrix plus positive and negative tests per role and tenant. |
| Admin inherits clinical permissions | Unauthorized clinical approval or disclosure | Separate administrative and clinical permission sets; backend tests proving Admin cannot approve/release. |
| Inference state exposed to patients | Patients see unreviewed/internal AI information | Suppress patient run summaries until a released-report contract exists; test non-completed and completed-but-unreleased states. |
| Excessive patient data collection | Unnecessary privacy/security exposure | Field-by-field necessity review; minimum data set; no speculative demographic/medical-history columns. |
| Migration damages existing data or tenant RLS | Data loss or cross-tenant exposure | Migration proposal first; isolated disposable PostgreSQL validation; separate approval before execution. |
| Model/runtime files are absent or wrong | False inference readiness or untraceable outputs | Keep P6B configured only; verify source and 28 file hashes before separately authorized transfer; never fabricate inference success. |
| CORS/security headers configured at wrong layer | Broken deployment or weakened browser protections | Same-origin BFF default; confirm TLS termination and proxy ownership before edits. |
| Synthetic restriction relaxed for demo convenience | Accidental mixing of demo and patient workflows | Preserve existing synthetic-origin portal block; develop tests that assert the restriction. |

## 9. Definition of Phase 1 complete

Phase 1 may be marked **PASS** only when all of the following are true:

1. The approved Git baseline and preservation map are recorded, and no prior user work has been lost.
2. The storage test error has an evidence-backed root cause and verified fix, or a documented independent blocker accepted by the Project Lead.
3. Keycloak OIDC BFF remains the single identity path; account lifecycle and role mapping match the approved product roles.
4. Backend authorization enforces Admin / Doctor / Staff / Patient responsibilities and tenant/patient object boundaries.
5. Active-tenant frontend role scoping is corrected and backend tests prove it is not the security boundary.
6. Patient data fields are minimized and approved; patient search is tenant-scoped and paginated; study metadata and workflow-state contracts are explicit.
7. Technical processing states are separate from clinical approval/release states.
8. Patients cannot see raw runs, internal processing metadata or unapproved AI metrics; synthetic-patient restrictions remain intact.
9. Security hardening is verified for rate limiting, session revocation and the selected same-origin deployment boundary to the extent the authorized environment permits.
10. The full in-scope test/review evidence and a Phase 1 closeout report are accepted by the Project Lead.

Passing Phase 1 does **not** mean Release 1 is ready. Upload expansion, verified real inference, doctor reporting/approval/release and final end-to-end acceptance remain later-phase requirements.

## 10. Immediate next action

Review this plan as the Phase 1 planning baseline. Once accepted, the first operational activity should be the **read-only P1.0 baseline and preservation inventory**. Only after that inventory is reviewed should the Project Lead authorize the specific implementation increments and separately gated operations.

---

## Source traceability

This plan is derived primarily from:

- `AUDIT_REPORT.md`, Phase 0B/0C reconciliation addendum: Sections C.2–C.10, especially the reconciled register, findings `F-001`–`F-027`, model assessment, updated remediation roadmap, unresolved decisions and clinician-friendly upload requirements.
- `SOMNISENSE_ADVANCED_NEW_CHAT_HANDOFF.md`: Release 1 product workflow, scope, architecture direction, domain requirements, identity/security requirements, model-contract guardrails, Git/publication policy and human/data protection rules.
- Project Lead decisions recorded in the current conversation: approved architectural defaults and the new personal GitHub destination policy.

Where this plan is more specific than the audit, it describes proposed execution sequencing and acceptance checks—not evidence that the capability already exists or that implementation has been authorized.
