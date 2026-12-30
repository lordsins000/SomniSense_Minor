# SOMNISENSE ADVANCED — Figma Ready-to-Design Checklist

**Source Baseline:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (+ local uncommitted working tree).  
**Final Blueprint Status:** `SOURCE_VERIFIED_WITH_DESIGN_LIMITATIONS` (NOT unqualified Release 1 acceptance — see `SOURCE_VERIFICATION_AND_FINAL_QA_REPORT.md`).

---

## 1. Screen Readiness Classification

### A. Ready for Full Figma Design (14 Screens)
- [x] **SCR-01** `/` — Portal Entry (`PortalEntryPage`)
- [x] **SCR-02** `/admin/login` — Staff Sign-In (`PortalLoginPage` — SSO primary; label dev dialog clearly)
- [x] **SCR-03** `/user/login` — Participant Sign-In (`PortalLoginPage` — SSO primary)
- [x] **SCR-04** `/access-required` — Workspace Access Not Assigned (`AccessRequiredPage`)
- [x] **SCR-05** `/workspace` — Role-Adaptive Dashboard (`OverviewPage`)
- [x] **SCR-07** `/recordings` — Studies & Uploads Directory + `CreateSessionDialog` (`RecordingsPage`)
- [x] **SCR-11** `/event-analysis` — Research Results / Event Analysis (`EventAnalysisPage`)
- [x] **SCR-12** `/clinical-review` — Clinical Review Queue (`ClinicalReviewQueuePage`)
- [x] **SCR-13** `/clinical-review/:sessionId` — Study Review & Report Editor + Clinician PDF (`ClinicalStudyReviewPage`)
- [x] **SCR-14** `/research` — Research Models & Provenance (read-only) (`ResearchPage`)
- [x] **SCR-15** `/patient-portal` — Participant Portal (4 tabs, released-only + patient PDF) (`PatientPortalPage`)
- [x] **SCR-17** `/settings` — Account & Settings (staff + simplified patient) (`SettingsPage`)
- [x] **SCR-18** `/gateway-access` — Gateway Session Utility (secondary) (`GatewayAccessPage`)
- [x] **SCR-20** `*` — Not Found Fallback (`NotFoundPage`)

### B. Ready for Annotated / Provisional Wireframes Only (4 Screens — Carry Explicit Blocker Labels)
- [ ] **SCR-06** `/patients` — Design full researcher flow; annotate **BLK-05** (admin portal-linking UI currently unreachable inside `/patients`) and **BLK-06** (confirm clinician create/consent policy).
- [ ] **SCR-08** `/recordings/:sessionId` — Design complete guided workflow; annotate **BLK-01** (SpO₂ positional col 0/1; column pickers stored for provenance only) and **BLK-02** (4-layer CSV/JSON nuances + `<50%` silent masking in model grid).
- [ ] **SCR-09** `/signal-quality` — Design full eligibility/inspector UI including **HTTP 500 `INTERNAL_ERROR` failure state** (**BLK-03** T1 unresolved); replace `"SQE v1.0.1"` label with `phase6b_qc_24_v1` (**BLK-11**).
- [ ] **SCR-10** `/inference-runs` — Design full dispatch/polling/`ABSTAINED_FULL`/`FAILED` states; do NOT add retry countdown ETA (**BLK-15**); annotate all 4 operating regimes as unvalidated for unseen runtime (**BLK-12**).

### C. Partially Blocked on Backend / Route Alignment (1 Screen)
- [ ] **SCR-16** `/admin` — `Users & Roles`, `Tenants` (read/create/bind), and `Audit Logs` tabs are ready. **BLOCKED parts:** (1) omit broken links to `/patients` & `/recordings/:id`; (2) flag `Reviewer Oversight` revoke button as broken (`403` for pure `system_admin`, **BLK-05**); (3) label missing `Patient Links` tab, suspend-tenant toggle, membership status toggle, and force-revoke-sessions as `"API/Design Proposal — Not Wired"` (**BLK-05**, **BLK-10**).

### D. Excluded from Primary Release 1 (1 Screen)
- [x] **SCR-19** `/simulator` — Optional playback sandbox, disabled by default (`SOMNISENSE_SIMULATOR_ENABLED=false`). Do not place in primary Release 1 navigation or flows.

---

## 2. Designer Pre-Flight Verification Checklist

- [ ] **Non-clinical disclaimers present:** Portal entry footer, `NonClinicalBanner` on every authenticated screen, `EventAnalysisPage` (`"Not polysomnographic AHI"`), `PatientPortalPage`, and both PDF footers.
- [ ] **P6B input contract consistent everywhere:**
  - `RAW_AUDIO_WAV` = Required (model input)
  - `SPO2_1HZ_CSV` = Required (model input; comma-delimited, col 0 = `t_rel_s`, col 1 = `spo2_pct` `[0, 100]%`, `< 50%` masked in model grid)
  - `HR_1HZ_CSV` = Accepted / **stored-only (NOT consumed by P6B)**
  - `ANNOTATIONS_JSON` = Optional / **stored-only (NOT consumed by P6B)**
- [ ] **No invented features:** Zero patient self-upload, zero live IoT monitoring, zero model training/upload/activation, zero password reset/MFA/role-switcher, zero AHI/severity gauges, zero inline PDF preview viewer.
- [ ] **Design tokens match `tokens.css`:** Light (`#f3f6f9`, `#ffffff`, `#0b4f6c`, `#0f766e`) and Dark (`#09111a`, `#101b28`, `#5cc3e6`, `#2dd4bf`); use `status-danger-*` (NOT undefined `status-error-*` / `text-danger`, **BLK-11**).
- [ ] **Accessibility baked in:** Icon + label on every status badge, `tabular-nums`, keyboard focus ring (`2px`), horizontal-scroll mobile tables, `Escape` closes modals/drawers, reduced motion noted, **actual rendered contrast verified in Figma**.
- [ ] **Two separate PDF frames:** Clinician PDF (5 sections incl. AI provenance + asset manifest) vs. Patient-Safe PDF (strictly omits `clinicalIndication`, `studyFindingsNotes`, `aiReviewDisposition`, AI provenance, asset manifest, `approvalAttestation`, rejection/creator metadata).
- [ ] **No fake green validation semantics:** Green means operation succeeded / file check passed — never implies clinical diagnosis or regulatory validation.
- [ ] **Every screen covers key states:** Loading, empty, populated, validation error, API/500 error, 403, 401/expired, optimistic-lock 409 (where applicable), and retry.

---

## 3. Frontend Developer Handoff Notes

1. **Always call relative `/api/v1/**` Spring Boot routes** — never expose FastAPI internal ports (`8090`/`8091`) or `X-Internal-Service-Token` to browser code.
2. **Send `X-XSRF-TOKEN`** from `XSRF-TOKEN` cookie on unsafe BFF requests; send `X-Tenant-ID` for explicit tenant/D2 admin scope.
3. **Pass optimistic locks** (`expectedWorkflowVersion`, `expectedVersionLock`) on every clinical workflow/report mutation and handle `409` gracefully.
4. **Fix tracked CSS/route defects during implementation sprint:** `status-error-*` → `status-danger-*` (`PatientReleasedReportsSection.tsx:122`), `text-danger` → `text-status-danger-fg` (`SettingsPage.tsx:297`, `TenantGovernancePanel.tsx:131`, `UserGovernancePanel.tsx:253`), `"SQE v1.0.1"` → `phase6b_qc_24_v1`, and `BLK-05` admin links/revoke/patient-link tab.
5. **Do not claim live DB/RLS, Keycloak OIDC, T1–T3 concurrency, or clinical validation** without fresh authorized runtime evidence.
