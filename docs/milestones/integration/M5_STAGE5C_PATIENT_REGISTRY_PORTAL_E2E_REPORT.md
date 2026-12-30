# SOMNISENSE ADVANCED — M5 Stage 5C Patient Registry & Portal E2E Report

**Date:** 2026-12-11  
**Milestone:** M5 — Stage 5C (Patient Registry & Patient Portal End-to-End Integration)  
**Target Stack:** Stage 5A live services (`127.0.0.1:5173` -> `127.0.0.1:8081` -> `127.0.0.1:5435`, isolated PostgreSQL 19 V13, daemon `task-11803` `RUNNING`)  
**Overall Verdict:** **PASS WITH STAGE 5B PRESERVED CONDITIONS**

---

## 1. Executive Summary & Verdicts by Task

| Task | Scope | Verdict | Summary Evidence |
| :---: | :--- | :--- | :--- |
| 1 | Stage 5A & PG `:5435` Precheck | **PASS** | `task-11803` `RUNNING`, `http://127.0.0.1:5173/actuator/health` `200 UP`, `:5435` Flyway `13\|13`, canonical `:5434` untouched (`12\|12`) |
| 2 | Patient Creation, Search, Filter, Profile & Pre-Link Consent | **PASS** | `COHORT_PSEUDONYM_MISMATCH` (`400`), valid `APSAA_V2`/`MESA`/`SYNTHETIC_SIM` creations (`201`), global pseudonym uniqueness D3 across tenants (`409 PATIENT_PSEUDONYM_UNAVAILABLE`), `?cohortOrigin=MESA` / `SYNTHETIC_SIM` filtering, profile GET, cross-tenant `GET` -> `404` |
| 3 | Admin Linking, 1:1 Invariants & Revocation | **PASS** | Synthetic (`400 SYNTHETIC_PATIENT_PORTAL_FORBIDDEN`), non-patient role (`400`), cross-tenant user (`400`), non-admin caller (`403`) all blocked; active 1:1 linking (`200`), duplicate patient/user conflicts (`409 PATIENT_ALREADY_LINKED` / `USER_ALREADY_LINKED_TO_PATIENT`), revocation (`204`, `REVOKED`), immediate portal block (`403`), and relink (`200`) verified |
| 4 | Linked vs Unlinked Patient Portal Access | **PASS** | Unlinked user: `/patient/consent` `200 linked=false`, `/patient/summary` `403 PATIENT_PORTAL_LINK_REQUIRED`; linked without consent: `403 PORTAL_CONSENT_REQUIRED`; linked with `GRANTED`: `200` |
| 5 | Sanitized Summaries, Session Drilldown & Consent Withdrawal | **PASS** | `/patient/summary` (`sessionCount: 1`) and `/patient/summary/sessions/{id}` (`200`) return sanitized fields and non-clinical prototype disclaimers; `POST /patient/consent/withdraw` (`200 WITHDRAWN`) immediately blocks both summary endpoints (`403 PORTAL_CONSENT_REQUIRED`); re-grant preserves 3-event append-only history |
| 6 | Ownership, Tenant Isolation & Cross-Role Denial | **PASS** | Linked patient reading another patient's session returns `404`; cross-tenant portal request returns `403`; all 4 staff roles receive `403` on `/patient/summary` & `/patient/consent`; patient receives `403` on `/sessions/{id}`, `/streams`, `/quality`, `/patients/{id}` |
| 7 | Clinical/Raw Stream Data Exclusion | **PASS** | Regex/JSON scan confirms zero `ownerSubject`, `streams`, `sha256Hex`, `storageKey`, `storageUri`, `validAudioPct`, `featureQuantiles`, `modelTag`, `bundleSha256`, `ahi`, or diagnostic severity fields in patient portal JSON or DOM |
| 8 | Vite Proxy & Frontend UI/Accessibility Tests | **PASS** | Live Vite `:5173` proxy E2E + Vitest 3 suites / 13 tests PASS + isolated headless Chromium CDP E2E (`0` runtime errors, `0` HTTP 5xx, staff navigation hidden from patient, SPA `/patients` blocked `Role Access Restricted`) |
| 9 | Artifacts, Audits & Screenshots | **PASS** | 20 distinct Stage 5C `(actionType, outcome)` pairs in `audit_logs`; isolated Chromium PNG screenshots saved to session artifact directory |

---

## 2. Live API & End-to-End Integration Evidence (`127.0.0.1:5173`)

### 2.1 Patient Registry, Cohort Validation, Filtering & Decision D3

- **Invalid pseudonym/cohort pair:** `POST /api/v1/patients` (`ADV_SIM_20285` with `APSAA_V2`) -> `400 COHORT_PSEUDONYM_MISMATCH`.
- **Valid tenant-scoped creations (`default_research_tenant`):**
  - `P1`: `8ba3b520-a7c2-405e-8501-9c53cce1f85c` (`ADV_APS_20285`, `APSAA_V2`, `portalEligible: true`) -> `201`
  - `P2`: `245e2fe8-c185-4bf7-8c14-144a2d00b548` (`ADV_MESA_20285`, `MESA`, `portalEligible: true`) -> `201`
  - `P_SIM`: `037d073c-9254-4530-95f8-4d0fedea28e3` (`ADV_SIM_20285`, `SYNTHETIC_SIM`, `portalEligible: false`) -> `201`
- **Global pseudonym uniqueness (M3-C Decision D3):** Attempting to register `ADV_APS_20285` in `stage5b_tenant_b` as Tenant B researcher `stage5c.t2res` -> `409 PATIENT_PSEUDONYM_UNAVAILABLE`.
- **Cohort filtering & tenant isolation:**
  - `GET /api/v1/patients` (`stage5c.researcher`, `T1`) -> `200` (`6` Tenant A records; excludes Tenant B `1c0b95f6-3093-46e6-84d0-2cefba72ce1c`).
  - `GET /api/v1/patients?cohortOrigin=MESA` -> `200` (`1` matching record: `ADV_MESA_20285`).
  - `GET /api/v1/patients?cohortOrigin=SYNTHETIC_SIM` -> `200` (`1` matching record: `ADV_SIM_20285`).
  - `GET /api/v1/patients/{p1Id}` -> `200`; cross-tenant `GET /api/v1/patients/{pT2Id}` from Tenant A -> `404`.
- **Pre-link / synthetic consent guards:**
  - `POST /api/v1/patients/{p1Id}/consent` (`GRANTED`) prior to active user link -> `409 PATIENT_PORTAL_LINK_REQUIRED`.
  - `POST /api/v1/patients/{pSimId}/consent` (`GRANTED`) -> `400 SYNTHETIC_PATIENT_PORTAL_FORBIDDEN`.

### 2.2 Admin 1:1 Patient-User Link Lifecycle

- **Denied linking probes:**
  - Linking `P_SIM` to `stage5c.patuser1` -> `400 SYNTHETIC_PATIENT_PORTAL_FORBIDDEN`.
  - Linking `P1` to `stage5c.researcher` (lacks `patient` tenant role) -> `400 PATIENT_ROLE_MEMBERSHIP_REQUIRED`.
  - Linking `P1` (Tenant A) to `stage5c.t2pat` (Tenant B-only `patient` role) -> `400 PATIENT_ROLE_MEMBERSHIP_REQUIRED`.
  - Linking attempt by non-admin `stage5c.researcher` -> `403`.
- **Valid 1:1 linking & conflict invariants:**
  - `PUT /api/v1/admin/patients/{p1Id}/user-links/{pat1UserId}` (`stage5c.admin`) -> `200` (`linkStatus: ACTIVE`).
  - Second user to `P1` (`PUT .../p1Id/user-links/{pat2UserId}`) -> `409 PATIENT_ALREADY_LINKED`.
  - Second patient to `pat1UserId` (`PUT .../p2Id/user-links/{pat1UserId}`) -> `409 USER_ALREADY_LINKED_TO_PATIENT`.
  - Overview & per-patient link queries (`GET /api/v1/admin/patient-links`, `GET /api/v1/admin/patients/{p1Id}/user-links`) -> `200`.
- **Revocation & re-link verification (`P2` <-> `stage5c.patuser2`):**
  - `DELETE /api/v1/admin/patients/{p2Id}/user-links/{pat2UserId}` -> `204`; link status reflects `REVOKED`.
  - Subsequent `GET /api/v1/patient/summary` (`stage5c.patuser2`) -> `403 PATIENT_PORTAL_LINK_REQUIRED`.
  - Re-linking (`PUT`) -> `200 ACTIVE`.

### 2.3 Portal Access, Sanitized Summaries, Consent Withdrawal & Isolation

- **Research sessions created for portal verification:**
  - `P1` session: `e06da009-aec4-462b-93b5-6f7097c016a0` (`ADV_APS_20285`)
  - `P2` session: `c0754e01-2aca-4cf2-9d13-9d88f9e18afe` (`ADV_MESA_20285`)
- **Portal state progression (`stage5c.patuser1` -> `P1`):**
  - Unlinked user (`stage5c.patunlinked`): `/patient/consent` -> `200 linked=false`, `/patient/summary` -> `403 PATIENT_PORTAL_LINK_REQUIRED`.
  - Linked `stage5c.patuser1` before consent -> `/patient/summary` -> `403 PORTAL_CONSENT_REQUIRED`.
  - After `POST /api/v1/patients/{p1Id}/consent` (`GRANTED`, policy `m5-portal-consent-v1`) -> `201 GRANTED`:
    - `GET /api/v1/patient/consent` -> `200`, `effectiveStatus: GRANTED`.
    - `GET /api/v1/patient/summary` -> `200`, `sessionCount: 1`, `sessions[0].sessionId: e06da009-aec4-462b-93b5-6f7097c016a0`, `nonClinicalDisclaimer: "NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY"`.
    - `GET /api/v1/patient/summary/sessions/{sP1Id}` -> `200`.
    - `GET /api/v1/patient/summary/sessions/{sP2Id}` (other patient's session) -> `404`.
  - **Consent withdrawal (`POST /api/v1/patient/consent/withdraw`):** -> `200`, `effectiveStatus: WITHDRAWN`. Subsequent `GET /patient/summary` and `GET /patient/summary/sessions/{sP1Id}` immediately failed closed (`403 PORTAL_CONSENT_REQUIRED`).
  - **Consent re-grant:** `POST /api/v1/patients/{p1Id}/consent` (`GRANTED`) -> `201`, append-only `history.Count = 3` (`GRANTED`, `WITHDRAWN`, `GRANTED`), `/patient/summary` restored (`200`).
- **Payload sanitization check:** Inspected `PatientPortalSummaryResponse` and `PatientSessionSummaryResponse` payloads for `ownerSubject`, `streams`, `sha256Hex`, `storageKey`, `storageUri`, `validAudioPct`, `validSpo2Pct`, `clippedMaskedPct`, `featureQuantiles`, `modelTag`, `bundleSha256`, `calibratorSha256`, `artifactUri`, `ahi`, `probabilities`, `severity`, `diagnosis`, `audioPath`, `spo2Path` -> `0` matches (`summaryClean=True`, `detailClean=True`).
- **Cross-role & cross-tenant enforcement:**
  - `researcher_analyst`, `system_admin`, `clinician_reviewer`, and `ml_operator` calling `GET /api/v1/patient/summary` -> all `403`.
  - `stage5c.patuser1` calling `/sessions/{sP1Id}`, `/sessions/{sP1Id}/streams`, `/sessions/{sP1Id}/quality`, `/patients/{p1Id}` -> all `403`.
  - `stage5c.patuser1` calling `/api/v1/patient/summary` with `X-Tenant-ID: <Tenant B>` -> `403`.

### 2.4 Audit Trail Coverage

`GET /api/v1/audit-logs?limit=200` confirmed 20 distinct `(actionType, outcome)` pairs attributed to `stage5c.*` actors:
`AUDIT_LOG_QUERY:ALLOW`, `PATIENT_SUMMARY_READ:ALLOW`, `PATIENT_SUMMARY_READ:DENY`, `PATIENT_CONSENT_GRANTED:ALLOW`, `PATIENT_CONSENT_WITHDRAWN:ALLOW`, `PATIENT_CONSENT_READ:ALLOW`, `PATIENT_CONSENT_WRITE:DENY`, `SESSION_CREATE:ALLOW`, `ADMIN_PATIENT_USER_LINK:ALLOW`, `ADMIN_PATIENT_USER_LINK:DENY`, `ADMIN_PATIENT_USER_LINKS_READ:ALLOW`, `ADMIN_PATIENT_USER_REVOKE:ALLOW`, `PATIENT_READ:ALLOW`, `PATIENT_LIST:ALLOW`, `PATIENT_CREATE:ALLOW`, `ADMIN_TENANT_ROLE_GRANT:ALLOW`, `ADMIN_TENANT_ROLE_REVOKE:ALLOW`, `ADMIN_TENANTS_LIST:ALLOW`, `HTTP_GET:DENY`, `HTTP_PUT:DENY`.

---

## 3. Frontend UI, Accessibility & Isolated Chromium Verification

### 3.1 Vitest + Testing Library + Axe-Core Suite

Executed in `frontend/` (`npm.cmd exec vitest -- run src/test/patientRegistryAndPortalWorkflow.test.tsx src/test/accessibilityAxe.test.tsx src/test/appShellAndRouting.test.tsx`):
- `src/test/appShellAndRouting.test.tsx`: **4/4 passed**
- `src/test/accessibilityAxe.test.tsx`: **3/3 passed**
- `src/test/patientRegistryAndPortalWorkflow.test.tsx`: **6/6 passed**
- **Total:** **3 files passed, 13 tests passed** (`9.58s`).

### 3.2 Live Isolated Headless Chromium CDP E2E (`http://127.0.0.1:5173`)

Using cached Playwright Chromium (`chromium-1255\chrome.exe`) with an isolated temporary profile directory under session scratch (personal Chrome profile untouched, zero dependencies installed):
1. Signed in as `stage5c.admin` (`system_admin`) -> navigated to **Patient Registry** (`/patients`), verified cohort entries (`ADV_SIM_20285` marked `Synthetic Excluded`, `ADV_MESA_20285` / `ADV_APS_20285` marked `Portal Eligible`) and selected `ADV_APS_20285` (`REAL_RECORDING` + Non-Clinical Prototype Boundary); captured `stage5c_patient_registry.png`; signed out cleanly (`No Active Auth Session`).
2. Signed in as `stage5c.patuser1` (`patient`) -> navigated to **Patient Portal** (`/patient-portal`), verified `PORTAL_SUMMARY_READ: GRANTED`, `ACTIVE 1:1 LINK`, 3 consent history events, `Non-Clinical Notice`, and `Personal Session Summaries`; captured `stage5c_patient_portal.png`.
3. Verified patient sidebar navigation contains only `Overview`, `Patient Portal`, and `Settings` (staff/admin/registry/recordings/simulator links omitted).
4. Navigated via client-side SPA history push to `/patients` -> verified `Role Access Restricted` rendered immediately (`PATIENT_STAFF_ROUTE_BLOCKED=true`); signed out cleanly.
5. **Browser telemetry:** `BROWSER_ERRORS=[]`, `HTTP_5XX=[]`.

---

## 4. Preserved Conditions from Stage 5B

The following conditions documented in [M5_STAGE5B_AUTHENTICATION_RBAC_REPORT.md](M5_STAGE5B_AUTHENTICATION_RBAC_REPORT.md) remain open and unchanged (Stage 5C introduced no regressions and required no source/migration edits):

1. **`chrome_devtools` MCP unavailability:** Host Chrome remote debugging (`DevToolsActivePort`) remains unconfigured; Stage 5C resolved live UI verification using isolated Playwright Chromium CDP without touching the user's personal Chrome profile.
2. **Missing tenant-status governance endpoint:** `GovernanceAdminController` still exposes `GET/POST /api/v1/admin/tenants` without a `PATCH /admin/tenants/{tenantId}/status` HTTP endpoint.
3. **`local-dev` cross-tenant multi-role authority refresh nuance:** `IdentityLifecycleService.java#L529-L530` retains JWT role claims on Spring Security `Authentication` for `somnisense-local-dev` users holding non-empty distinct roles across tenants, while service checks and V12 RLS still fail closed (`403`/`404`).
4. **Natural 900s local JWT clock expiration & stateless `local-dev` logout:** Valid local-dev JWTs remain accepted until 900s `exp` unless suspended (`403 ACCOUNT_SUSPENDED`).
