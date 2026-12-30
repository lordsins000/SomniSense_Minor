# FRONTEND IMPLEMENTATION PLAN (REACT + VITE + TYPESCRIPT)

- **Scope:** Standalone React SPA under `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED\frontend\` providing a **strictly non-diagnostic research & clinician-reviewer UI** communicating exclusively with the Spring Boot `/api/v1` gateway.
- **Confirmed Local Toolchain:** `node v26.13.1`, `npm 11.20.0` (`pnpm` absent -> standardize on `npm ci` + `package-lock.json`). Zero shared source files or runtime dependencies with `SOMNISENSE Basic`.

---

## 1. Frontend Architecture & Directory Layout (`frontend/`)

```text
frontend/
├── package.json, package-lock.json
├── vite.config.ts, tsconfig.json, index.html
├── tailwind.config.js / postcss.config.js
└── src/
    ├── main.tsx, App.tsx
    ├── api/             (typed fetch/axios client, OIDC/dev-JWT bearer injection, ProblemDetail error mapper)
    ├── types/           (TypeScript contracts mirroring OpenAPI DTOs: Session, RunSummary, TimelineSlice, EventInterval, QualitySummary)
    ├── auth/            (AuthContext, RoleGuard: clinician_reviewer vs researcher_analyst vs ml_operator vs system_admin)
    ├── components/
    │   ├── layout/      (NonClinicalBanner, AppShell, RoleBadge, NavRail)
    │   ├── charts/      (MultimodalTimelineChart, GateTrajectoryChart, Spo2AndMaskStrip, AbstentionBandLayer)
    │   ├── quality/     (QcRuleBreakdownPanel, QcQuantileTable24)
    │   ├── simulator/   (ScenarioPresetPicker, FaultInjectionControls, StreamingProgressCard)
    │   └── common/      (DataTable, JsonDigestBadge, StatusPill, EmptyState)
    └── pages/
        ├── LoginPage.tsx
        ├── SessionsListPage.tsx         (Cohort badges incl. Tier-3 SYNTHETIC_SIM isolation)
        ├── SessionIngestPage.tsx        (Upload SpO2 CSV + 4000 Hz PCM16 WAV, run causal QC)
        ├── RunWorkbenchPage.tsx         (Launch / poll run, regime selector, R6/R7 profile, Platt status)
        ├── RunReviewDetailPage.tsx      (Interactive synchronized timeline + event intervals + gate telemetry)
        ├── SimulatorConsolePage.tsx     (Drive Virtual Simulator -> ingest -> inspect)
        ├── ModelRegistryPage.tsx        (Verified SHA-256 bundles; ml_operator registration form)
        └── AdminAuditPage.tsx           (Append-only audit logs + 90-day purge trigger; system_admin)
```

---

## 2. Core Pages, Visual Components & Strict Safety Rendering

1. **Mandatory Non-Clinical Boundary UI (`NonClinicalBanner`):** Persistent top banner (`"NON-CLINICAL RESEARCH PROTOTYPE ONLY — NOT FOR DIAGNOSTIC OR SCREENING USE"`) rendered across every view alongside `run.research_disclaimer`. Zero clinical "AHI diagnosis" labels—strictly `"Predicted Event Rate (/valid hr)"`.
2. **Role-Scoped Navigation (`RoleGuard`):**
   - `clinician_reviewer`: Read-only access to assigned sessions & `RunReviewDetailPage` (hides upload, trigger run, simulator launch, model registration, and admin audit controls).
   - `researcher_analyst`: Full session ingestion, QC triggering, run execution, and simulator console.
   - `ml_operator`: Model registry inspection & `POST /api/v1/models` bundle registration.
   - `system_admin`: Append-only audit viewer (`GET /api/v1/audit-logs`) and `90`-day raw-object retention purge control (`POST /api/v1/admin/retention-purge`).
3. **Synchronized Multimodal Timeline (`RunReviewDetailPage` & `MultimodalTimelineChart`):**
   - Requests bounded slices (`start_s`, `end_s`, `step_s` e.g. `1 s` per `30–60 min` zoom window or `10 s` overview) from `GET /api/v1/runs/{run_id}/timeline`—never downloads multi-hundred-MB WAVs or full-night arrays into browser memory.
   - **Four synchronized stacked tracks (Recharts):**
     1. **`SpO2 (%)` + Valid Mask Strip:** Highlights missing/out-of-range gaps (`phys_mask_effective == 0`).
     2. **Calibrated Probability & Event Shaded Intervals:** Renders `probs[]` with **`ReferenceArea` gray/amber hatch whenever `abstain_mask[t] === true` (`probs[t] === null`)**—**never** interpolates across abstained regions or plots neutral `0.5` as confidence! Overlays hysteresis event markers `[onset_rel_s, offset_rel_s)`.
     3. **Quality-Gate Trajectory (`gate_phys`, `gate_audio` in `[0, g_max=2.0]`):** Shows exact `gate_audio == 0.0` fallback whenever `R6`/`R7` masks corrupted audio (`02_Noise_Atten`, `12_LowDynRange`, `13_Partial_50pct`).
     4. **Modality Status Track:** Binary strips for `phys_mask_effective` and `audio_mask_effective` plus hover tooltip citing active `hard_quality_masked_reasons`.
4. **QC Audit Panel (`QcRuleBreakdownPanel`):**
   - Fetches session quality via `GET /api/v1/sessions/{session_id}/quality` (readable by owning `researcher_analyst` and assigned `clinician_reviewer`) and displays `valid_audio_pct`, `valid_spo2_pct`, `clipped_masked_pct`, and key `feature_quantiles` (`qc6b_spec_flatness_30s`, `qc6b_clip_frac_30s_rail`, `qc6b_clip_frac_30s_near85`, `qc6b_valid_support_frac_60s`, `qc6b_noise_floor_jump_30s_vs_120s`) directly against `R6`/`R7` thresholds so operators understand *why* audio was gated off.

---

## 3. Required Dependencies (`package.json`) & API Client Strategy

- **Core Runtime:** `react` (`^19.x`), `react-dom`, `react-router-dom`, `recharts` (timeline & gate trajectories), `lucide-react` (icons), `clsx` / `tailwind-merge`.
- **Build & Tooling:** `vite`, `@vitejs/plugin-react`, `typescript`, `tailwindcss`, `@tailwindcss/vite`, `eslint`, `vitest`, `@testing-library/react`, `@playwright/test` (Milestone E2E smoke).
- **Node 26 Compatibility Check:** Verify `@vitejs/plugin-react` + `tailwindcss` clean `npm run build` inside Node `v26.13.1` as Milestone 0 pre-flight check (pin Vite `6.x`/`7.x` or LTS `.nvmrc` if any native addon warns on Node 26).
- **Polling Strategy:** `RunWorkbenchPage` polls `GET /api/v1/runs/{run_id}` with exponential/capped backoff (`1500 ms` -> `3000 ms`) stopping automatically on terminal states `COMPLETED`, `ABSTAINED_FULL`, or `FAILED`.

---

## 4. Frontend Risks & Mitigations

| Risk | Mitigation |
|---|---|
| Rendering 28,800+ `1 Hz` SVG points freezes browser DOM | Default overview queries `step_s=10` (2,880 points across 8 hours) and fetches `step_s=1` strictly on `<= 1800 s` zoom windows |
| Plotting `probs=null` abstention gaps with misleading `0.5` line | Strictly type `probs: (number | null)[]` and `spo2_1hz: (number | null)[]`, set Recharts `connectNulls={false}`, and layer `abstain_mask` shading explicitly |
| Tier-3 Synthetic simulator sessions mistaken for real patient PSG | Prominent amber `SYNTHETIC_SIM — NON-CLINICAL TEST DATA` badge derived strictly from `cohort_origin` on session & run headers |
