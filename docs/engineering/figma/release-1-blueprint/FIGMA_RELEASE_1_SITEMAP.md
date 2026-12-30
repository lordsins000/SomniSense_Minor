# SOMNISENSE ADVANCED — Release 1 Figma Sitemap & Route Inventory

**Source Baseline:** Local working tree `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch / HEAD:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` (+ `112` modified tracked, `345` untracked uncommitted files)  
**GitHub Cross-Check:** `origin` (`https://github.com/lordsins000/somnisense-advanced.git`, `ux1/product-experience-redesign` = `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`, pushed `2026-12-18T17:18:54Z`). `lordsins000/SomniSense_Minor` does not exist on GitHub (HTTP 404).  
**Primary Route Source:** `frontend/src/app/routes.tsx` (lines 1–247), `frontend/src/config/navigation.ts` (lines 1–257), `frontend/src/pages/portalUtils.ts` (lines 1–6).  
**Prototype Framing:** Retrospective, **non-clinical research prototype** only. No diagnosis, screening, treatment recommendation, clinical validation, or regulatory certification claims.

---

## 1. Release 1 Route Taxonomy Summary

| Category | Count | Routes |
|---|---:|---|
| Public / Authentication Entry | 4 | `/`, `/admin/login`, `/user/login`, `/access-required` |
| Core Staff / Research / Clinical Workspace | 10 | `/workspace`, `/patients`, `/recordings`, `/recordings/:sessionId`, `/signal-quality`, `/inference-runs`, `/event-analysis`, `/clinical-review`, `/clinical-review/:sessionId`, `/research` |
| Participant Portal | 1 | `/patient-portal` (4 client-side tabs: `home`, `reports`, `participation`, `privacy`) |
| Administration / Governance | 1 | `/admin` (4 client-side tabs: `users`, `tenants`, `assignments`, `audit`) |
| Shared Account / Utility | 2 | `/settings`, `/gateway-access` |
| Optional / Excluded from Primary Release 1 | 1 | `/simulator` (`advancedOnly: true`; separate service disabled by default) |
| Fallback / Error Handling | 1 | `*` (`NotFoundPage`), plus root `errorElement` (`ROUTER_ERROR`) |
| Planned Route Slots in `NAV_ITEMS` | 0 | `NAV_ITEMS.filter(item => item.availability === 'planned')` currently returns `[]` (`PlannedModulePage.tsx` unused at runtime) |

**Total concrete React Router paths in `createAppRoutes()`:** **19 named routes + `*` fallback**.

---

## 2. Complete Route Inventory Table

| # | Route | Screen ID | Component | Layout Shell | Auth Guard | Allowed Roles (Frontend `routes.tsx`) | Sidebar Group / Label | Release 1 Scope |
|---:|---|---|---|---|---|---|---|---|
| 1 | `/` | SCR-01 | `PortalEntryPage` | Portal entry (no sidebar/header/banner) | Public (redirects authenticated users via `homeForRoles`) | All (unauthenticated entry) | Hidden (Welcome) | **In Scope — Core** |
| 2 | `/admin/login` | SCR-02 | `PortalLoginPage (portal="staff")` | Portal entry (no sidebar/header/banner) | Public (redirects authenticated users) | All (staff sign-in entry) | Hidden (Portal access) | **In Scope — Core** |
| 3 | `/user/login` | SCR-03 | `PortalLoginPage (portal="participant")` | Portal entry (no sidebar/header/banner) | Public (redirects authenticated users) | All (participant sign-in entry) | Hidden (Portal access) | **In Scope — Core** |
| 4 | `/access-required` | SCR-04 | `AccessRequiredPage` | Portal entry (no sidebar/header/banner) | Public (reached when account has no role) | Any | Hidden | **In Scope — Core** |
| 5 | `/workspace` | SCR-05 | `OverviewPage` | `AppShell` (Banner + Sidebar + TopHeader) | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `system_admin` | `workspace` / Dashboard | **In Scope — Core** |
| 6 | `/patients` | SCR-06 | `LazyPatientRegistryPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` *(NOTE: excludes `system_admin`! See BLK-05)* | `studies` / Participants | **In Scope — Core** *(with admin-link mismatch)* |
| 7 | `/recordings` | SCR-07 | `LazyRecordingsPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` | `studies` / Studies & Uploads | **In Scope — Core** |
| 8 | `/recordings/:sessionId` | SCR-08 | `LazyRecordingDetailPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` *(writes: owning `researcher_analyst` only)* | Nested under Studies & Uploads ("Study Workspace") | **In Scope — Core** *(T1 QC & mapping caveats)* |
| 9 | `/signal-quality` | SCR-09 | `LazySignalQualityPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` *(POST quality-check: owning `researcher_analyst` only)* | `analysis` / Recording Quality | **In Scope — Core** *(T1 HTTP 500 blocker)* |
| 10 | `/inference-runs` | SCR-10 | `LazyInferenceRunsPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` *(POST runs: owning `researcher_analyst` only)* | `analysis` / Processing Status | **In Scope — Core** |
| 11 | `/event-analysis` | SCR-11 | `LazyEventAnalysisPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` (read-only) | `analysis` / Research Results | **In Scope — Core** |
| 12 | `/clinical-review` | SCR-12 | `LazyClinicalReviewQueuePage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` | `analysis` / Review Queue | **In Scope — Core** |
| 13 | `/clinical-review/:sessionId` | SCR-13 | `LazyClinicalStudyReviewPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer` *(doctor actions: assigned `clinician_reviewer` only)* | Nested under Review Queue ("Study Review & Report") | **In Scope — Core** |
| 14 | `/research` | SCR-14 | `LazyResearchPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `system_admin` (read-only) | `research` / Research Models | **In Scope — Core** |
| 15 | `/patient-portal` | SCR-15 | `LazyPatientPortalPage` | `AppShell` (patient-only sidebar) | `ProtectedRoute` + `RequireRole` | `patient` | `workspace` / My Portal | **In Scope — Core** |
| 16 | `/admin` | SCR-16 | `LazyAdminGovernancePage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `system_admin` | `governance` / Administration | **In Scope — Core** *(partial panel coverage; BLK-05)* |
| 17 | `/settings` | SCR-17 | `LazySettingsPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | All 5 roles (`SOMNISENSE_ROLES`); patient-only sees simplified view | `governance` / Account & Settings (patient: "Account") | **In Scope — Core** |
| 18 | `/gateway-access` | SCR-18 | `LazyGatewayAccessPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | All 5 roles (`SOMNISENSE_ROLES`) | Not in sidebar (secondary diagnostic route) | **In Scope — Secondary / Utility** |
| 19 | `/simulator` | SCR-19 | `LazySimulatorPage` | `AppShell` | `ProtectedRoute` + `RequireRole` | `researcher_analyst` | `research` / Optional Simulator (`advancedOnly: true`, collapsed by default) | **Excluded from Primary Release 1** *(Optional / Disabled by Default)* |
| 20 | `*` | SCR-20 | `NotFoundPage` | `AppShell` | None (inside root shell) | All | Hidden | **In Scope — Utility Fallback** |

---

## 3. Navigation Architecture (`AppShell.tsx`, `SidebarNav.tsx`, `TopHeader.tsx`)

```mermaid
flowchart TD
    Root["/ (PortalEntryPage)"] --> StaffLogin["/admin/login"]
    Root --> PatLogin["/user/login"]
    StaffLogin -->|"authenticated staff"| Workspace["/workspace (OverviewPage)"]
    PatLogin -->|"authenticated patient"| Portal["/patient-portal"]
    StaffLogin -->|"no role assigned"| AccessReq["/access-required"]
    PatLogin -->|"no role assigned"| AccessReq

    Workspace --> Patients["/patients"]
    Workspace --> Recordings["/recordings"]
    Recordings --> RecDetail["/recordings/:sessionId"]
    RecDetail --> QC["/signal-quality?sessionId=..."]
    RecDetail --> Runs["/inference-runs?sessionId=..."]
    RecDetail --> Results["/event-analysis?sessionId=..."]
    Workspace --> ClinQueue["/clinical-review"]
    ClinQueue --> ClinDetail["/clinical-review/:sessionId"]
    Workspace --> Research["/research"]
    Workspace --> Admin["/admin"]
    Workspace --> Settings["/settings"]
    Portal --> Settings
    Settings -.->|"secondary"| Gateway["/gateway-access"]
    Workspace -.->|"advancedOnly, excluded"| Sim["/simulator"]
```

### Key Shell Rules (Source-Verified)
1. **Portal-Entry Shell** (`AppShell.tsx:16,45-47`): `/`, `/admin/login`, `/user/login`, and `/access-required` render WITHOUT `NonClinicalBanner`, `SidebarNav`, or `TopHeader`.
2. **Authenticated Shell** (`AppShell.tsx:49-101`): Renders `NonClinicalBanner` (full-width warning strip) above flex row containing fixed desktop sidebar (`--sidebar-width: 16.5rem`, hidden `< 1024px`) or `MobileNavDrawer` (`< 1024px`), plus sticky `TopHeader` (`--topbar-height: 3.75rem`) with breadcrumb, `NotificationBellMenu` (hidden for `system_admin` & `ml_operator`), theme toggle (`light`/`dark`), and `SessionStatusControl` (`compact` below `1440px`).
3. **Patient-Only Isolation in Sidebar** (`SidebarNav.tsx:29-42`): When user holds `patient` and zero staff roles, sidebar shows **only** `My Portal` (`/patient-portal`) and `Account & Settings` (`/settings` under heading `"Account"`). Advanced Tools toggle is hidden.
4. **Post-Login Redirect (`portalUtils.ts:1-6`)**: Any staff role (`researcher_analyst`, `clinician_reviewer`, `ml_operator`, `system_admin`) → `/workspace`; `patient` only → `/patient-portal`; zero roles → `/access-required`.
5. **Known Navigation / Role-Guard Broken Links (MUST NOT Be Replicated Blindly in Figma):**
   - `AdminGovernancePage.tsx:59` renders `<Link to="/patients">Patient Registry</Link>` for `system_admin`, which is blocked by `RequireRole` (`RECORDINGS_ALLOWED_ROLES` excludes `system_admin`).
   - `ReviewerOversightPanel.tsx:125` renders `<Link to="/recordings/${a.sessionId}">` for `system_admin`, also blocked by `RequireRole`.
   - `PatientProfileAndConsentPanel.tsx` and `AdminPatientLinksOverviewCard.tsx` contain `system_admin`-only portal-user linking controls mounted **inside `/patients`**, which pure `system_admin` cannot open. Tracked in `BLK-05`.
   - `NotFoundPage.tsx:29` and `PlannedModulePage.tsx:47` link to `/` (`PortalEntryPage`), which redirects authenticated users to their home workspace — harmless, though label says `"Return to Overview"`.

---

## 4. Explicitly Out-of-Scope / Not-Implemented Screens (Do Not Design for Release 1)

| Feature / Concept | Why Excluded |
|---|---|
| Patient self-upload of recordings | Hospital/research operator model only; backend forbids `patient` on `/api/v1/sessions/**`. |
| Home IoT / live home monitoring / streaming ingestion (`CONTRACT_B_STREAMING`) | `inference_engine.py:314-319` & `RecordingFinalizationService.java` accept `CONTRACT_A_RETROSPECTIVE` only. |
| Model training, fine-tuning, weight upload, or model activation UI | P6B bundle is frozen/read-only; no write endpoints exist on `/api/v1/models`. |
| Password reset, self-registration, MFA setup, provider picker, or role-switcher screens | Auth uses Keycloak OIDC BFF SSO (or loopback `local-dev` token dialog in local dev profile only). Zero self-service account screens exist. |
| PSG AHI / diagnostic severity / clinical treatment screens | Prototype outputs predicted event rate per valid hour (NOT polysomnographic AHI) and research disclaimers. |
| Simulator-led primary workflow (`/simulator`) | Optional playback service (`SOMNISENSE_SIMULATOR_ENABLED=false` by default; `501 SIMULATOR_SERVICE_DISABLED` when off). Note: `POST /api/v1/sessions/{sessionId}/finalize` lives inside `SimulatorController.java:34` but IS a core Release 1 route. |
| Admin-only tenant status toggle / session revocation / dedicated patient-links tab | Backend endpoints exist (`GovernanceAdminController`), but dedicated UI controls/tabs are missing from `/admin`. Tracked in `BLK-10`. |
| Planned module screens (`PlannedModulePage.tsx`) | Zero `planned` items exist in `NAV_ITEMS`. |
