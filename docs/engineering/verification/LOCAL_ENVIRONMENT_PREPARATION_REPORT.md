# SOMNISENSE ADVANCED — Stage 2 Local Environment Preparation Report

**Date:** 2026-12-26  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch:** `phase1/p1-foundation-remediation`  
**Base HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792`  

---

## Executive Recommendation (GO / NO-GO)

| User Acceptance Scope | Recommendation | Basis |
|---|---|---|
| **Local recorded-study UAT (simulator disabled, `C:` defaults, synthetic/user-supplied WAV+CSV)** | **`GO`** | Disposable PG19 (`V1`–`V25`, `29/29` `FORCE RLS`), FastAPI `:8090` (`RTX 5050` CUDA, `28/28` P6B verified), Spring Boot `:8081` (`READY`, `executionAllowed=true`), and Vite `:5173` all launched, verified, and stopped cleanly with zero `I:` dependency. |
| **Real research dataset E2E inference (`APSAA v2.0` / `ScienceDB 19070`)** | **`NO-GO (PENDING)`** | Dataset license/terms verification (`APSAA`) and standalone CLI upload-format exporter (`3 Hz -> 1 Hz` `t_rel_s,spo2_pct` CSV) are not yet provisioned; `ScienceDB 19070` lacks verified sub-second alignment (`0/50`). Real research dataset inference was **not** executed. |
| **Personal User Acceptance / Clinical / Regulatory** | **NOT COMPLETE / NOT PERFORMED** | This stage prepares the local environment only. Personal UAT, clinical validation, and regulatory readiness remain unperformed. |

---

## 1. Baseline Preservation Evidence

| Item | Pre-Stage 2 | Post-Stage 2 |
|---|---|---|
| Branch | `phase1/p1-foundation-remediation` | `phase1/p1-foundation-remediation` |
| HEAD | `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` | `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06` |
| Original branch | `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` | Untouched |
| Staged / Modified / Untracked | `STAGED=0`, `MOD=77`, `UNTRACKED=247` | `STAGED=0`, `MOD=84`, `UNTRACKED=248` *(+1 new report)* |
| Flyway `V1`–`V25` migrations | `25` files, `MIG_DIFF=0` | `25` files, `MIG_DIFF=0` (untouched) |
| Preservation archives | `P1.0A_20261223_214405` (`True`), `_quarantine_P1.0C_20261223_220503` (`True`) | Untouched |
| Protected Docker containers | `:5434` (`somnisense-advanced-postgres`), `:5435` (`somnisense-stage5-live-postgres`), `:8088` (`somnisense-frontend-1` Basic) | Untouched (`:5434` healthy, `:5435` exited unchanged, Basic `:8088` healthy) |

---

## 2. Files Modified & Reasons

| File | Reason |
|---|---|
| [`scripts/runtime/RuntimeCommon.psm1`](../../../scripts/runtime/RuntimeCommon.psm1) | Changed `Get-DefaultRuntimeRoot` → `<repo>\data\local_runtime` and `Get-DefaultBundlesRoot` → `<repo>\data\runtime_bundles` (zero `I:` dependency; `F:` still blocked). |
| [`scripts/runtime/start-local.ps1`](../../../scripts/runtime/start-local.ps1) | Made simulator **disabled by default** (`-EnableSimulator` opt-in; sets `SOMNISENSE_SIMULATOR_ENABLED=false`; simulator venv & port `8091` not required); replaced hardcoded `V14`/`23` checks with dynamic `V1`–`V25` (`25/25`) and `force_rls == total_public_tables` (`29/29`) verification; added `-o` offline Maven classpath build; added explicit `SOMNISENSE_OIDC_ENABLED=false` & local-dev auth banner; checked FastAPI `/internal/v1/readiness`; updated container prefix to `somnisense-local-pg19-*`. |
| [`scripts/runtime/status-local.ps1`](../../../scripts/runtime/status-local.ps1) | Updated defaults to `C:` `data\local_runtime`; reports `Simulator : DISABLED` cleanly when not opted in; prints migration version and auth mode. |
| [`scripts/runtime/stop-local.ps1`](../../../scripts/runtime/stop-local.ps1) | Updated defaults to `C:` `data\local_runtime` and localized labels while preserving PID ownership checks and protected-port guards. |
| [`docs/deployment/LOCAL_RUNTIME_QUICKSTART.md`](../../deployment/LOCAL_RUNTIME_QUICKSTART.md) | Reconciled to `C:` defaults, simulator-disabled startup, `V1`–`V25` (`29/29` `FORCE RLS`), local-dev vs Keycloak `oidc-test` auth separation, recorded-study workflow, and troubleshooting. |
| [`docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md`](../LOCAL_OPERATIONS_RUNBOOK.md) | Reconciled topology table (`V1`–`V25` disposable PG19, simulator disabled by default, `2–5 s` health probe client), `C:` storage/bundle defaults, and manual backend startup snippet. |
| [`docs/engineering/KEYCLOAK_LOCAL_OIDC_RUNBOOK.md`](../KEYCLOAK_LOCAL_OIDC_RUNBOOK.md) | Updated scope boundary to reflect implemented `V1`–`V25` RLS/P1.3/P4/V25 baseline and documented separation from `start-local.ps1` local-dev auth. |
| [`docs/engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md`](../DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md) | Added disposable `V1`–`V25` (`29/29` `FORCE RLS`, `103` policies) runtime column and `SOMNISENSE_SCHEMA_V1_V25.sql` link while preserving protected `:5434` (`V12`) / `:5435` (`V13`) profiles. |
| [`docs/README.md`](../../README.md) | Indexed this report and updated `engineering/verification/` file count (`11` → `12`). |

*(No application source code, `V1`–`V25` migrations, `SOMNISENSE Basic`, or simulator product code were modified.)*

---

## 3. P6B Model Bundle Installation (`C:` Staging → `C:` Runtime)

Verified `_transfer_staging\P6B_Hardened6B_DualPath_PlattCal_v1` **first** via `somnisense_inference.bundle.load_verified_bundle_manifest` (zero `I:` access needed), then **copied** (never moved) to `data\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` and re-verified byte-for-byte:

| Field | Verified Value |
|---|---|
| Staging source | `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor\_transfer_staging\P6B_Hardened6B_DualPath_PlattCal_v1` |
| Installed runtime path | `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor\data\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1` |
| Git exclusion | `.gitignore:26:/data/` (both `data/runtime_bundles` and `data/local_runtime` ignored) |
| Model ID / Version | `P6B_Hardened6B_DualPath_PlattCal_v1` / `1.0.0` |
| File count & size | `28/28` (`1` `bundle_manifest.json` + `27` artifacts; `1,456,198` bytes) |
| `bundle_sha256` (`V6` match) | `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` |
| `calibrator_sha256` (`V6` match) | `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` |
| Parity check | `INSTALLED_VERIFIED=28/28` (size + SHA-256 identical on all `28` files) |

---

## 4. Final Local Runtime Architecture & Commands

| Tier | Endpoint | Default State | Auth / DB Role |
|---|---|---|---|
| **PostgreSQL 19 (disposable)** | `127.0.0.1:<dynamic>` (`somnisense-local-pg19-*`) | Started per run; removed on stop | Migrated `V1`–`V25` by `somnisense_migrator`; app uses `somnisense_app` (`NOSUPERUSER`, `NOBYPASSRLS`) |
| **Inference FastAPI** | `127.0.0.1:8090` | **ON** (`--workers 1`, CUDA RTX 5050 / CPU fallback) | Ephemeral `X-Internal-Service-Token` (`>= 16` chars, scoped only to `:8090` and `:8081`) |
| **Simulator FastAPI** | `127.0.0.1:8091` | **DISABLED** (`SOMNISENSE_SIMULATOR_ENABLED=false`) | Opt-in via `-EnableSimulator` only |
| **Spring Boot Gateway** | `127.0.0.1:8081` | **ON** (`-Xmx512m`, `profile=local`, `SPRING_FLYWAY_ENABLED=false`) | Local role-minting dev auth (`SOMNISENSE_OIDC_ENABLED=false`); Keycloak `oidc-test` run separately |
| **React + Vite UI** | `127.0.0.1:5173` | **ON** (zero backend secrets in env) | Proxies `/api`, `/dev-auth`, `/actuator/health` -> `127.0.0.1:8081` |

```powershell
# Start (simulator disabled, C: defaults, V1-V25 disposable PG19)
.\scripts\runtime\start-local.ps1

# Optional custom C: paths or simulator opt-in
.\scripts\runtime\start-local.ps1 -RuntimeRoot "C:\path\to\runtime" -BundlesRoot "C:\path\to\bundles"
.\scripts\runtime\start-local.ps1 -EnableSimulator

# Check live status
.\scripts\runtime\status-local.ps1
.\scripts\runtime\status-local.ps1 -Json

# Clean shutdown (removes disposable PG19 & ephemeral secrets; preserves logs/app_storage)
.\scripts\runtime\stop-local.ps1
```

---

## 5. Verification Results (Bounded Live Run)

- **PowerShell syntax parser:** `SYNTAX_OK` on `RuntimeCommon.psm1`, `start-local.ps1`, `status-local.ps1`, `stop-local.ps1`.
- **Docker daemon:** `29.10.2` healthy.
- **Disposable PG19 (`local-20261226-112433-47009e`):** `127.0.0.1:32768`; `FLYWAY_APPLIED=25 TARGET=25 SUCCESS=true` (`00:00.980s`); **`29/29` `FORCE RLS`**; `somnisense_app` = `false:false` (`NOSUPERUSER`, `NOBYPASSRLS`).
- **FastAPI Inference (`:8090`):** `UP`, `readiness=UP`, `torchDevice=cuda` (`NVIDIA GeForce RTX 5050 Laptop GPU`, `torch 2.11.0+cu128`), `bundleVerified=true`, `cudaBusy=false`.
- **Simulator (`:8091`):** **`DISABLED`** (`PORT_8091_LISTENING=False`, `status-local.ps1` reported `enabled=false, status="DISABLED"`).
- **Spring Boot (`:8081`):** `health=UP`, `readiness=UP`; `GET /api/v1/models/active/runtime-readiness` returned:
  - `ready=true`, `status="READY"`, `modelTag="P6B_Hardened6B_DualPath_PlattCal_v1"`, `bundleSha256="8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358"`, `runtimeBundlePresent=true`, `manifestVerified=true`, `executionAllowed=true`.
- **Frontend (`:5173`):** `GET /` = `200`, proxy `/actuator/health` = `UP`.
- **Shutdown & cleanup:** `stop-local.ps1` stopped frontend/backend/inference, removed disposable PG19 container, deleted transient secrets file, preserved logs under `data\local_runtime\logs\local-20261226-112433-47009e\`, and left all four ports closed (`PORT_5173=CLOSED`, `PORT_8081=CLOSED`, `PORT_8090=CLOSED`, `PORT_8091=CLOSED`; note `:8081` briefly lingered during TCP socket teardown immediately after `Stop-Process` and cleared within seconds).
- **Keycloak `26.8.2` OIDC BFF:** Verified on the identical backend JAR (`17/17` passed) in [`RELEASE_1_FINAL_TECHNICAL_ACCEPTANCE_REPORT.md`](RELEASE_1_FINAL_TECHNICAL_ACCEPTANCE_REPORT.md); intentionally not launched concurrently with CUDA `:8090` due to single-host RAM headroom (`0.8 GiB` free physical RAM warning during live run, `15.41 GiB` pagefile free).

---

## 6. Research Dataset Readiness Findings (`C:` Documentation & Code Inspection)

**Application & P6B runtime input contracts (verified from `quality_audit.py`):**
- **`RAW_AUDIO_WAV`:** RIFF/WAVE, `PCM_16`, `1` or `2` channels, `4,000–48,000 Hz`, frame-aligned non-truncated data chunk.
- **`SPO2_1HZ_CSV`:** Positional 2-column UTF-8 CSV with header row; col 0 = strictly increasing finite non-negative relative seconds (`0 <= t_rel <= 172,799`); col 1 = numeric SpO2 `%` (`50.0`–`100.0` valid; missing tokens mapped to `NaN`); mapped causally via `ceil(t_csv)` onto 1 Hz grid (`MAX_CSV_ROWS = 500,000`).

| Dataset | Authorization & License Status | Input Contract Compatibility | Existing Reader / Exporter | Ready for App Upload? |
|---|---|---|---|---|
| **APSAA v2.0** (`N=32`, `I:\...\APSAA.zip`) | Publication verified; **verify dataset `README.txt` license/consent terms** before research-dataset UAT | `31/32` verified (`ADV_APSAA_0019` excluded: `ALIGNMENT_UNCERTAIN`). WAV is **`4,000 Hz` mono `PCM_16`** (exact match!). `SpO2_EG.csv` is **`3.0 Hz`** (needs causal `3 Hz -> 1 Hz` decimation preserving `t_rel_s`, units, affine sync `+33.68..+66.23 ppm`). | [`src/somnisense_advanced/data/readers/apsaa.py`](../../../src/somnisense_advanced/data/readers/apsaa.py) exists (`CAUSAL_3HZ_TO_1HZ_FIR7`, streams from `I:`), **no standalone CLI upload-CSV exporter yet**. | **Not yet** (needs license confirmation + small export script to produce uploadable `t_rel_s,spo2_pct` CSV + provenance sidecar) |
| **ScienceDB `19070` V5** (`N=50`) | Primary cohort; conservative **`CC BY-NC-ND 4.0`** enforced; prior Basic physiological exposure disclosed | `8 kHz` mono `PCM_16` WAV + `1 Hz` SpO2, **but `0/50` verified sub-second alignment** (`48` `LABEL_INDEPENDENT_ONLY`, `2` `ALIGNMENT_UNCERTAIN`), compressed `~5.3–5.4 dB` SNR. | [`src/somnisense_advanced/data/readers/sciencedb19070.py`](../../../src/somnisense_advanced/data/readers/sciencedb19070.py) exists, **no upload exporter**. | **No** (alignment gate not satisfied for supervised multimodal runs) |
| **UCDDB** (`2/25` pilot), **OSASUD** (`pickle` hold), **PSG-IPA**, **SLPDB**, **MESA** (deferred) | Varying (`ODC-By`, `CC0`, `CC BY 4.0`, NSRR DUA pending) | **No broadband mic audio** (`8–10 Hz` snore only or absent). | Pilot/metadata inspection only (`OSASUD` not deserialized). | **No** (physiological/annotation secondary roles only) |

No original research datasets were modified, copied, or passed through inference.

---

## 7. Known Limitations & Remaining Blockers

1. **Low free physical RAM warning** (`0.8 GiB` free physical / `15.41 GiB` pagefile free during live run): avoid running Keycloak `oidc-test` simultaneously with CUDA `:8090` unless closing other desktop apps.
2. **Real research dataset export gap:** Needs explicit license confirmation (`APSAA v2.0` `README.txt`) and a read-only CLI exporter converting a chosen authorized subject into uploadable `RAW_AUDIO_WAV` + causal 1 Hz `SPO2_1HZ_CSV` with preserved timing, units, and provenance (including `ADV_APSAA_0019` exclusion enforcement).
3. **Ephemeral DB per `start-local.ps1` session:** Data uploaded during a session lives in `somnisense-local-pg19-*` and is removed on `stop-local.ps1` (while `logs\` and `app_storage\` are preserved under `data\local_runtime\`). Add a dedicated persistent local UAT DB option later only if cross-restart persistence is desired.
4. **`:8081` TCP teardown timing:** Right after `Stop-Process`, Windows briefly reports `:8081` as `LISTEN` before clearing to `CLOSED`.

**No commits, pushes, merges, rebases, remote changes, deployments, `V1`–`V25` edits, `SOMNISENSE Basic` changes, simulator product work, or P8 work performed. Stopping as instructed.**
