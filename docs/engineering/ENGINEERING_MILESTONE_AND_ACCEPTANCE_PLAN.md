# ENGINEERING MILESTONE AND ACCEPTANCE PLAN — SOMNISENSE ADVANCED

- **Scope:** Unified FastAPI integration design, Python/Java/Node dependency & environment manifest, multi-layer testing strategy, prioritized implementation sequence, and **First Safe End-to-End Implementation Milestone (M1)**.
- **Strict Non-Interference:** All engineering deliverables build alongside the research library (`backend/`, `frontend/`, `inference_service/`, `simulator/`) while leaving frozen research baselines, Phase 6B files/experiments, and `SOMNISENSE Basic` untouched.

---

## 1. FastAPI Model Integration Boundaries (`inference_service/`)

A dedicated internal Python service (`inference_service/`, running cleanly inside the pinned Python `3.12.16` `.venv` on port `8090`, bound to `127.0.0.1` or Docker bridge network, enforcing **`X-Internal-Service-Token` via `hmac.compare_digest`** and canonical path containment inside `I:\SOMNISENSE_ADVANCED_DATA\app_storage\` and `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\`) wraps existing `src/somnisense_advanced/` modules without modifying research behavior:

1. **Model Loading & Integrity Boundary:**
   - **Bundle Directory Contract (Separate From `phase6b/checkpoints/`):** Export a read-only runtime bundle (copying + re-verifying SHA-256 checksums into e.g. `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_Ens4_v1\`) pinning:
     - `P4B-02`: `frozen_model_manifest.json` + `model_weights.pt` (`CausalCNN1D`, `in_channels=2`, `RF=121 s`), loaded via an explicit wrapper around `load_frozen_causal_artifact(..., weights_only=True)` that adds pre-resolve symlink rejection, bundle directory containment, and **external SHA-256 verification against DB `model_versions.bundle_sha256`**.
     - `AudioMelCNN` (`fold_0..3`): `audio_mel_cnn.pt` + `audio_norm_and_cal.json` (`40` Mel bins @ `4000 Hz`, `RF=60.25 s`, loaded via pre-resolve symlink guard + `weights_only=True` + external SHA-256 verification).
     - `Phase 6A Fusion` (`fold_0..3`): `load_phase6a_fusion_checkpoint(...)` (`BoundedQualityGateFusion` + `DualPathBoundaryFusion`, symlink + SHA-256 + `weights_only=True`).
     - `Phase 6B Calibrator` (`fold_0..3`): `load_phase6b_calibrator_json(...)` (pure JSON `"schema_version": "1.0.0"`, `allow_nan=False`, symlink + canonical SHA-256 check).
     - `HysteresisConfig`: pinned global operating regime presets (`MAXF1`, `FA_LE_10`, `FA_LE_5`, `FA_LE_5_CONSERVATIVE`) stored in the runtime bundle manifest JSON for unseen/synthetic sessions (not APSAA-only `hyst_platt_maxf1.json`).
   - **Wait-free CPU/GPU Safety:** Default to `torch.device("cpu")` or bounded `cuda:0` micro-batching (`no_grad()`, chunked overnight WAV decoding via `soundfile` <= 60 s blocks) staying well within **16 GB RAM / 8 GB VRAM**.
2. **Exact Runtime Inference Pipeline (`POST /internal/v1/infer`):**
   - Enforce canonical URI containment inside `app_storage\`, validate WAV RIFF header + stream length via `parse_wav_header_bytes`, apply causal affine alignment when `sync_slope != 1.0` or `sync_intercept_s != 0.0`, and resample causally to **`4000 Hz` mono float32** if input rate differs (rejecting `< 4000 Hz`).
   - Run `extract_causal_audio_quality_6b(audio_norm, valid_mask_1hz, cfg=CausalAudioConfig(sample_rate_hz=4000), include_mel_4hz=True)`. Guard `mel_4hz is None` cleanly (`if n_1hz == 0: return ABSTAINED_FULL`).
   - Standardize `SpO2` (`[50.0, 100.0] -> float32` + mask + `spo2_causal_30s_valid_frac` via `_causal_trailing_valid_frac`) and compute `CausalCNN1D` `p_phys`.
   - Map the exact **30-second** QC columns (`[qc6b_clip_frac_30s_rail, qc6b_zero_frac_30s, qc6b_silent_frac_30s, qc6b_abrupt_jump_frac_30s, qc6b_valid_support_frac_30s, qc6b_db_iqr_30s, spo2_causal_30s_valid_frac]`, *never* the 1 s first-6 slice) -> `7`-col `qc_matrix`. Apply `evaluate_audio_quality_rule_mask(..., R6/R7)` -> `audio_mask_safe`.
   - Evaluate `DualPathBoundaryFusion.predict_safe(...)`, apply `FittedCalibrator6B.transform(...)` **strictly on `valid_pred_mask` indices** when `len > 0` and not full-abstention under `CALIBRATED_TRAIN_ONLY` (then re-apply `abstain_mask=True` so `np.nan`/empty inputs never hit `_validate_probs_1d`), reconstruct events with `reconstruct_events_from_1hz_probs`, serialize extended runtime timeline `.npz` (`t_rel_s`, `spo2_1hz`, `probs`, `abstain_mask`, `gate_phys`, `gate_audio`, `phys_mask_effective`, `audio_mask_effective`, `allow_pickle=False`) atomically, and return summary (`hard_quality_masked_reasons`, `max_gate_audio_observed`, event intervals) + SHA-256.

---

## 2. Dependency & Environment Additions Required

| Component | Additions Needed (Do Not Break Existing Research Lock) |
|---|---|
| **Python `.venv` (`pyproject.toml` `[project.optional-dependencies]` -> `app`)** | **1.** Formally reconcile `torch==2.11.0+cu128` installation guide cleanly. **2.** Add optional `[app]` dependency group: `fastapi>=0.115`, `uvicorn[standard]>=0.32`, `pydantic>=2.9`, `python-multipart>=0.0.12`, `httpx>=0.27` (for simulator & E2E tests). |
| **Spring Boot `backend/` (`Java 21`)** | Vendor `mvnw.cmd` + `.mvn/wrapper/`, Spring Boot **`4.2.0`** parent, `webmvc`, `security` + `security-oauth2-resource-server`, `data-jpa`, `validation`, `actuator`, `jackson` (Jackson 3), `flyway` + `flyway-database-postgresql` (`12.11.0`), PostgreSQL JDBC (`42.7.14`), Springdoc OpenAPI (`3.2.1`), Testcontainers (`2.0.5`). |
| **Frontend `frontend/` (`Node v26.13.1`, `npm 11.20.0`)** | `react`, `react-dom`, `react-router-dom`, `recharts`, `lucide-react`, `vite`, `@vitejs/plugin-react`, `typescript`, `tailwindcss`, `vitest`, `@playwright/test`. |
| **Compose & Local Config (`docker-compose.app.yml`)** | PostgreSQL (`16-alpine` or `17-alpine`, port `5434:5432`, volume `somnisense_advanced_pgdata`), `.env.example` (never commit `.env`), internal shared-secret / OIDC issuer config, environment-configured storage root (`I:\SOMNISENSE_ADVANCED_DATA\app_storage\` Windows dev / mounted container path in Docker; logical keys only in DB). |

---

## 3. Comprehensive Testing & Integration Strategy

| Layer | Test Suite & Gate Requirement |
|---|---|
| **1. Python ML Core (Existing)** | `uv run pytest -v` (`64` passing tests) must stay green with zero regressions (`allow_pickle=False`, `0.0 s` lookahead causality, SHA-256). |
| **2. FastAPI Inference Tests** | FastAPI `TestClient`: (a) `R6` masks synthetic noise drowning to `audio_effective_pct == 0%`; (b) dual-missing input returns `ABSTAINED_FULL`, `abstain_pct == 100.0`, `probs = null`; (c) empty/truncated `< 1 s` WAV handled cleanly without `mel_4hz is None` crash; (d) tampered model SHA-256 rejected `500 / CHECKSUM_MISMATCH`. |
| **3. PostgreSQL & Flyway Integration** | Testcontainers PostgreSQL running `V1..V3`: assert `somnisense_app` cannot `UPDATE` or `DELETE` `audit_logs` (`trg_audit_logs_immutable`), `sync_slope <= 0` rejected, `offset_rel_s <= onset_rel_s` rejected, invalid pseudonym rejected. |
| **4. Spring Boot API + Security** | `@SpringBootTest` + `MockMvc`: assert `clinician_reviewer` gets `403` on all `POST`/`PUT` routes and `403` on unassigned `session_id` (BOLA check), `400` on `RAW_AUDIO_WAV` non-RIFF payload, `202` + async completion on valid run, denied attempt creates `DENY` audit row. |
| **5. Frontend + Full-Stack E2E** | Vitest component tests (`MultimodalTimelineChart` verifies `probs[i] === null` renders abstention band cleanly without connecting across null gap) + Playwright headless E2E driving `Virtual Simulator -> Spring Boot -> Postgres -> FastAPI -> React timeline render`. |

---

## 4. Prioritized Implementation Sequence (and Milestone 1 Definition)

1. **Step 0 — Environment & Repo Prep (Zero Code Risk):** Pin `[project.optional-dependencies].app` (`fastapi`, `uvicorn`, `httpx`), verify Node 26 + Vite build smoke test, stand up isolated `somnisense_advanced` PostgreSQL Compose service (`:5434`).
2. **Step 1 — Database & Spring Boot Control Plane (`backend/`):** Flyway `V1`–`V3`, entities/repositories, RBAC + `session_reviewer_assignments` BOLA guard, `audit_logs`, `/api/v1/sessions` + streaming `PUT .../streams/...` + `GET /api/v1/models`.
3. **Step 2 — FastAPI Model Runtime Wrapper (`inference_service/`):** Read-only bundle loader (`P4B-02` + `P6A/P6B` `DualPath` Platt + `R6`/`R7`), `/internal/v1/health`, `/internal/v1/quality-audit`, `/internal/v1/infer`, `/internal/v1/timeline-slice`.
4. **Step 3 — Virtual Simulator (`simulator/`):** Implement deterministic `4000 Hz` WAV + `1 Hz` SpO₂ generators for `sim_normal_sleep`, `sim_obstructive_apnea`, `sim_noise_drowning`, and `sim_dual_missing_abstain`, plus CLI/HTTP pusher to Spring Boot.
5. **Step 4 — React Non-Clinical UI (`frontend/`):** Auth shell + RoleGuard, `SessionsListPage`, `RunReviewDetailPage` (synchronized 4-track Recharts timeline + abstention shading + gate trajectories), `SimulatorConsolePage`, `ModelRegistryPage`, `AdminAuditPage`.
6. **Step 5 — End-to-End Integration, Security & Code Reviews:** Run full multi-service QA suite (`pytest`, `mvnw test`, `npm test`, Playwright E2E) + `security-auditor` + `independent-code-reviewer`.

---

## 5. First Safe End-to-End Implementation Milestone (**Milestone 1 — "Audited Synthetic Replay MVP"**)

Define **Milestone 1 (M1)** as the narrowest vertical slice proving real architecture, security, DB, FastAPI inference, simulator, and UI integration without risking premature live-streaming complexity or clinical claims:

- **In Scope for M1:**
  1. **PostgreSQL + Flyway (`V1..V3`)** running cleanly on `:5434` with `somnisense_app` role isolation and `trg_audit_logs_immutable`.
  2. **Spring Boot Gateway** with fail-closed OIDC/JWT (`@Profile("local")` opt-in dev auth), RBAC + `#runId`/`#sessionId` BOLA guards, `GET/POST /api/v1/sessions`, `PUT/DELETE .../assignments`, streaming `PUT /streams/{SPO2_1HZ_CSV, RAW_AUDIO_WAV}` (`SHA-256` + header check), `POST .../quality-check` & `GET .../quality`, `POST /api/v1/simulator/scenarios`, `GET/POST .../runs` (`202` async orchestrator), `GET /runs/{id}`, `GET /events`, `GET /timeline` (windowed slice), `POST/GET /models`, `GET /audit-logs`.
  3. **FastAPI Inference Service (`InferenceProviderPort`):** Enforces `X-Internal-Service-Token`, logical-key path containment, calibrated-mask transform guard, and extended `.npz` persistence (`allow_pickle=False`) targeting a deterministic Runtime Bundle Spec (blocked on external cohort bundle parity validation before production predictions — zero fabricated inference inside Spring Boot).
  4. **Virtual Simulator (Batch Mode A via `/api/v1/simulator/scenarios`)** running `3` core scenarios (`sim_obstructive_apnea`, `sim_noise_drowning`, `sim_dual_missing_abstain` at `5–10 min` duration) into Spring Boot cleanly.
  5. **React Frontend (Minimal 4 Views):** `SessionsListPage` (showing `SYNTHETIC_SIM` badge), `SimulatorConsolePage`, `RunReviewDetailPage` (rendered synchronized `SpO2`, `probs` + `abstain_mask` null bands, `gate_phys`/`gate_audio`, and detected event table), and `NonClinicalBanner`.
- **Explicitly Deferred Until M2+:** Live second-by-second Mode B WebSocket/SSE streaming (`CONTRACT_B_STREAMING`), full OIDC external Identity Provider federation (`Keycloak`/`Auth0` replacing local signed JWT issuer), `90`-day scheduled automated MinIO/S3 KMS purge cron, and `clinician_reviewer` multi-reviewer batch triage workflows.
- **M1 Acceptance Criteria:**
  1. `sim_noise_drowning` triggers `R6` masking (`audio_effective_pct == 0%`, `gate_audio == 0.0` observed in React chart).
  2. `sim_dual_missing_abstain` transitions run to `ABSTAINED_FULL`, `abstain_pct == 100.0`, and React displays explicit abstention region without fake `0.5` probability lines.
  3. `clinician_reviewer` token is blocked (`403`) on `POST` and unassigned sessions, writing `DENY` row in immutable `audit_logs`.
  4. Zero Phase 6B research files, frozen baselines, or `SOMNISENSE Basic` containers/volumes are touched or dependent.
