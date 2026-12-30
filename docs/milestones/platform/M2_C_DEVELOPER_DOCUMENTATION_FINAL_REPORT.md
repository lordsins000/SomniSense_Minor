# SOMNISENSE ADVANCED — M2-C Developer Documentation, Operational Runbooks & Team Handoff Report

- **Final Acceptance Verdict:** **`PASS`**
- **Milestone:** `M2-C` (Developer Documentation, Operational Runbooks & Team Handoff)
- **Primary Role:** Principal AI Architect
- **Execution Date:** `2026-12-08`
- **Scope:** Consolidate verified M1, M2-A, and M2-B implementation details into authoritative onboarding documentation, five-service local runbooks, environment/security configuration guidance, PostgreSQL backup/restore procedures, runtime-bundle integration, and team handoff governance—strictly as documentation-only changes with zero edits to source code, runtime config, Flyway migrations, models, bundles, or `SOMNISENSE Basic`.

---

## 1. Documents Created and Modified

| Artifact | Action | Purpose & Owner Scope |
|---|---|---|
| [README.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/README.md) | Modified | Replaced frozen Phase-1-only content with completed M1 + M2-A/B architecture, five-service topology, setup, startup, health checks, shutdown, and canonical docs index |
| [WINDOWS_11_DEVELOPER_SETUP.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/WINDOWS_11_DEVELOPER_SETUP.md) | Created | Verified Windows 11 toolchain matrix (`Java 25`, `Node 26`, `uv 0.13.9`, `CPython 3.12.16`, `Docker 29.9.3`), `.env` creation, clean 3-env `uv sync`, Maven/npm setup, troubleshooting |
| [LOCAL_OPERATIONS_RUNBOOK.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md) | Created & Corrected | Single-parent PowerShell orchestration (`Start-Process` child windows) with least-privilege scoped transient tokens/flags, exact CWDs, startup commands (`--workers 1`, `create_app --factory`, `local` `:8081` vs `:8080` conflict), health checks, reverse shutdown, error table |
| [ENVIRONMENT_AND_SECURITY_CONFIGURATION.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/ENVIRONMENT_AND_SECURITY_CONFIGURATION.md) | Created | `.env.example` vs `.env`, `SOMNISENSE_STORAGE_ROOT`/`RUNTIME_BUNDLES_ROOT`/`ACTIVE_BUNDLE_ID`, fail-closed `false` flags, transient distinct tokens, `local` vs `prod`, browser boundary & unimplemented OIDC/RLS boundary |
| [DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md) | Created | `somnisense-advanced-postgres` identification, `pg_dump -Fc`, `pg_restore --list`, isolated disposable `somnisense_restore_drill`, trigger/storage precautions, `NEVER docker compose down -v` warning |
| [DEVELOPER_HANDOFF_GUIDE.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/DEVELOPER_HANDOFF_GUIDE.md) | Created | Repo map, coding/testing conventions, Git discipline, Flyway `V10+` & `V7`/`V9` trigger rules, preservation invariants, security responsibilities, 5-track team breakdown, PR/defect workflow |
| [RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/RUNTIME_BUNDLE_PROVISIONING_AND_VERIFICATION_GUIDE.md) | Updated | Added explicit documentation of `build_runtime_bundle.py`'s `I:\SOMNISENSE_ADVANCED_DATA` default CLI args and non-`I:` invocation syntax |
| [inference_service/README.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/README.md) | Updated | Removed obsolete `.pth` bridge / `--no-sync` workaround; documented M2-A `uv sync`, `--workers 1`, CUDA Torch `2.11.0+cu128`, and `18`-test pytest suite |
| [simulator_service/README.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/simulator_service/README.md) | Created | Documented independent `uv sync`, ML-free `somnisense-sim` editable packaging, `create_app --factory` / `python -m somnisense_sim_service.main` startup, and `5`-test pytest suite |
| [M2_C_DEVELOPER_DOCUMENTATION_FINAL_REPORT.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/milestones/platform/M2_C_DEVELOPER_DOCUMENTATION_FINAL_REPORT.md) | Created | This M2-C qualification and handoff summary report |

---

## 2. Documentation Structure

All canonical engineering runbooks reside cleanly under `docs/engineering/`, linked from root [README.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/README.md) and scoped to avoid duplicate or conflicting copies:
- Root entry point: `README.md`
- Detailed setup, operations, security, bundle provisioning, backup/restore, and team handoff: `docs/engineering/*.md`
- Scoped service quickstarts: `inference_service/README.md`, `simulator_service/README.md`
- Milestone qualification history: `docs/milestones/{frontend,integration,platform}/`

---

## 3. Verified Installation, Startup & Shutdown Commands

Every documented command matches observed manifests, Python entry points, `docker-compose.yml`, `frontend/vite.config.ts`, `frontend/package.json`, `backend/pom.xml`, and `application*.yml`:
- Python: `uv sync` (`uv 0.13.9`, CPython `3.12.16`) independently across `.`, `inference_service/`, and `simulator_service/`.
- Inference `:8090`: `inference_service\.venv\Scripts\python.exe -m uvicorn somnisense_inference.main:app --host 127.0.0.1 --port 8090 --workers 1`.
- Simulator `:8091`: `simulator_service\.venv\Scripts\python.exe -m somnisense_sim_service.main` (or `... -m uvicorn somnisense_sim_service.main:create_app --factory --host 127.0.0.1 --port 8091`).
- Backend `:8081`: `.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local -Dspring-boot.run.jvmArguments="-Xmx512m"` (avoiding Windows port `8080` conflict).
- Frontend `:5173`: `npm run dev` (`vite.config.ts` strict `:5173` proxy to `:8081`).

---

## 4. Environment, Bundle & Security Consistency

- Documented `SOMNISENSE_STORAGE_ROOT` and `SOMNISENSE_RUNTIME_BUNDLES_ROOT` portable defaults (`./data/*`), Windows forward-slash convention for Spring `.env[.properties]`, and fail-closed `false` flags (`SOMNISENSE_INFERENCE_ENABLED`, `SOMNISENSE_SIMULATOR_ENABLED`) alongside distinct transient `>= 16`-char internal tokens.
- Corrected [LOCAL_OPERATIONS_RUNBOOK.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md) to use a single parent PowerShell orchestration session (`Start-Process` child console windows) so ephemeral tokens (`$tokInf`, `$tokSim`) and transient enablement flags propagate reliably across separate service processes with least-privilege scoping (Inference gets `SOMNISENSE_INTERNAL_SERVICE_TOKEN` only; Simulator gets `SOMNISENSE_SIMULATOR_SERVICE_TOKEN` only; Spring Boot gets both matching tokens and both `ENABLED=true` flags; Vite launches after clearing all four transient keys) without persisting secrets to `.env` or printing them in logs.
- Preserved `P6B_Hardened6B_DualPath_PlattCal_v1` identity (`27` artifacts, bundle SHA-256 `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`, calibrator SHA-256 `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`), safe loading (`allow_pickle: false`, `weights_only: true`), non-overwriting provisioning, and `build_runtime_bundle.py`'s `I:\` CLI default limitation.
- Explicitly documented incomplete multi-tenant/production readiness (`PRODUCTION_READINESS_RLS_AND_OIDC_SPEC.md`: OIDC `aud`/PKCE and PostgreSQL RLS `NOT IMPLEMENTED`) and prohibited clinical diagnostic usage.

---

## 5. Backup, Restoration & Team Handoff Coverage

- [DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/DATABASE_BACKUP_AND_RESTORE_RUNBOOK.md) covers `pg_dump -Fc`, `pg_restore --list`, disposable `somnisense_restore_drill` verification, blob consistency, `docker compose stop postgres`, and the prominent **`NEVER run docker compose down -v`** rule (zero destructive restorations executed).
- [DEVELOPER_HANDOFF_GUIDE.md](file:///c:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/DEVELOPER_HANDOFF_GUIDE.md) establishes the 5-track team ownership model without inventing user names or permissions, plus Flyway `V1`–`V9` immutability triggers (`V1`, `V7`, `V9`) and test gates (`207` + `18` + `5` + `23` + `79`).

---

## 6. Link, Command & Secret Hygiene Verification

Automated script run across all `10` created/updated Markdown deliverables:
- `DOCS_CHECKED=10 TOTAL_LINKS=47 BROKEN=0 SECRET_LEAKS=0` (`0` broken local links; `0` `.env` password/secret/token strings exposed in any file).
- Toolchain versions (`Java OpenJDK 25.0.5.1+2-LTS`, `Node v26.13.1`, `npm 11.20.0`, `git 2.56.0.windows.4`, `uv 0.13.9`, `Docker 29.9.3`, `Docker Compose v5.7.1`) directly verified via CLI immediately prior to publication.
- Controlled Windows PowerShell 5.1 `Start-Process` child-process environment verification using synthetic 48-char ephemeral tokens (`inf_sha256_12=0ba8e0c42593`, `sim_sha256_12=97b45bc5035f`, `distinct=True`, zero secret values printed or persisted):
  - `INFERENCE_CHILD`: `inf_set=True` (`48` chars, matching `0ba8e0c42593`), `sim_set=False`, `inf_enabled=None`, `sim_enabled=None`.
  - `SIMULATOR_CHILD`: `inf_set=False`, `sim_set=True` (`48` chars, matching `97b45bc5035f`), `inf_enabled=None`, `sim_enabled=None`.
  - `SPRING_BOOT_CHILD`: `inf_set=True` (`0ba8e0c42593`), `sim_set=True` (`97b45bc5035f`), `inf_enabled=true`, `sim_enabled=true`.
  - `FRONTEND_CHILD`: `inf_set=False`, `sim_set=False`, `inf_enabled=None`, `sim_enabled=None`.

---

## 7. Remaining Limitations

- Live multi-host deployment, production OIDC provider setup, PostgreSQL RLS migration (`V10+`), and `build_runtime_bundle.py` CLI flag parameterization remain out of M2-C documentation-only scope.

---

## 8. Git Status & Preservation Evidence

`git status --short` confirms documentation-only changes in M2-C (`README.md`, `inference_service/README.md`, `simulator_service/README.md`, `docs/engineering/*`, `docs/milestones/platform/M2_C_DEVELOPER_DOCUMENTATION_FINAL_REPORT.md`); zero application code, config, lockfile, Flyway migration (`V1`–`V9`), frozen model/bundle, research dataset, database record, or `SOMNISENSE Basic` asset was altered.

---

## 9. Final Milestone Verdict

**Verdict: `PASS`** — Root and engineering documentation accurately reflect the completed M1 + M2-A/B baseline, all 5 services have verified startup/health/shutdown procedures, environment/bundle/backup/handoff rules are complete, `47/47` Markdown links resolve cleanly, and `0` secrets or invented commands exist.
