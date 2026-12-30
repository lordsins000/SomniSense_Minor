# A1 Academic Demonstration and Delivery Plan

**Status:** Proposed preparation plan; not a claim that the demonstration has been rehearsed or that all runtime checks are current. Historical research Phases 4A–6B are research milestones; A1 is the current academic demonstration-preparation task and is distinct from them. P1 verification remains formally blocked.

## Project overview and research objective

SOMNISENSE ADVANCED is a research platform for multimodal, quality-aware sleep-apnea screening analysis using respiratory audio and oxygen saturation, with backend workflow, inference, and simulator components. The academic objective is to demonstrate the evidence chain from provenance-controlled datasets and patient-disjoint evaluation through causal preprocessing, calibrated model output, quality handling, and a tenant-protected workflow. It is not a diagnostic product.

## Architecture and component responsibilities

- **Frontend:** researcher/patient-facing browser workflow, upload/session interaction and run/result visualization; see `docs/milestones/frontend/M1_E_FRONTEND_QUALIFICATION_FINAL_REPORT.md` and `docs/milestones/integration/M1_F3_FRONTEND_GATEWAY_REPORT.md` (verify exact report filename before presentation; repository evidence also includes `M1_F3_FRONTEND_GATEWAY_INTEGRATION_REPORT.md`).
- **Backend:** Spring Boot control plane for authentication, tenant/session/run orchestration, durable PostgreSQL queue, audit/consent, artifact metadata and internal service calls. Current documented backend endpoint is `127.0.0.1:8081`.
- **Database:** PostgreSQL with RLS and versioned schema. Canonical local DB is `127.0.0.1:5434` at V12; isolated M5/M6 runtime uses `127.0.0.1:5435`, V13, Flyway disabled. Demonstration must use only the isolated target and the approved runbook; do not migrate canonical V12.
- **Inference:** FastAPI model service at `127.0.0.1:8090`, one worker, strict runtime bundle verification before inference. GPU lease/fencing preserves serialized execution.
- **Simulator:** internal service at `127.0.0.1:8091`; deterministic synthetic playback with bounded volatile registry and singleton/single-process assumptions. Restart loses active playback state, which must be reinitialized.
- **Storage:** filesystem adapter is default behind existing `BlobStoragePort`; staged validation and verified promotion are documented in the M6-A durability specification. Crash/fsync durability is not claimed. Artifact cleanup is not implemented; reconciliation qualification is dry-run only.

Use `docs/architecture/ADVANCED_TARGET_ARCHITECTURE.md`, `docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md`, `docs/engineering/SOMNISENSE_ADVANCED_FINAL_PROJECT_HANDOFF.md`, and the current operations runbook as the architecture/run procedure evidence. Confirm endpoint availability and current software versions from a separately approved rehearsal; these ports are documented defaults, not proof that services are active.

## Research strategy and dataset scope

`docs/research/PHASE_6B_FINAL_RESEARCH_REPORT.md` reports Phase 6B evaluation on APSAA v2.0: 31 respiratory-eligible subjects, 802,150 valid 1 Hz evaluation seconds, and 187,606 positive seconds. `docs/research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md`, `docs/datasets/PHASE_5A_APSAA_AUDIT_REPORT.md`, and ScienceDB dataset audit documents define provenance and access conditions.

ScienceDB 19070 V5 is the historical ScienceDB 50-patient research cohort used in earlier phases; APSAA v2.0 is the Phase 6B primary cohort and should be presented as the later external/secondary research evaluation only as described in its report. Do not imply these datasets were merged, that a prospective clinical cohort exists, or that MESA was accessed. The dataset register and Phase 6B report state MESA access/clinical external validation remains pending/unverified. Keep patient-level splits, overlap and prior selection exposure caveats explicit; do not present overlapping windows as independent subjects.

## Frozen model and inference evidence

The frozen serving artifact is documented as `P6B_Hardened6B_DualPath_PlattCal_v1`; the associated SQE is SQE v1.0.1. Preserve both artifacts and their manifests/checksums. The Phase 6B report describes causal audio quality intelligence, SpO2/audio dual-path fusion, Platt calibration, operating regimes and 15 fault-injection scenarios. Runtime output is a screening probability/flag and quality/abstention information, not diagnostic subtype or definitive event localization.

Reported Phase 6B pooled OOF metrics for `P6B_Hardened6B_DualPath_PlattCal` (`R6`) include AUROC 0.8534, AUPRC 0.6547, Brier 0.1233, ECE 0.02677, EvF1@0.30 0.6587, EvF1@0.50 0.5249 and pooled FA/hr 13.370. In the selected Platt-calibrated comparison table, the closely related `P6B_DualPath_Cal_platt` reports AUROC 0.8534 (95% CI 0.8276–0.8753), AUPRC 0.6548, Brier 0.1233, ECE 0.02679, EvF1@0.50 0.5252 and pooled FA/hr 13.365. Label which model row each result comes from; do not conflate them. Reported per-patient false-alarm limits remain unmet (4/31 at <=10/hr, 0/31 at <=5/hr in the stated regime). The final serialized model was refit on the full ScienceDB cohort and was not evaluated on an untouched internal holdout; external multicenter and prospective clinical validation remain open.

For the live demonstration, use the exact model bundle validated by runtime manifests. Historical metrics are research-report results, not a fresh runtime benchmark. Do not modify model weights or SQE to prepare slides.

## End-to-end demonstration sequence

1. State research/non-clinical disclaimer, dataset provenance and evaluation caveats.
2. Show architecture/data flow and service boundaries without exposing credentials, tokens, patient identifiers or raw data.
3. Start the approved isolated environment using `docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md`; verify readiness and confirm isolated PostgreSQL `:5435` with Flyway disabled. Do not use canonical `:5434`.
4. Authenticate using the documented local or approved test account; demonstrate tenant context and role-limited UI/API behavior with synthetic identities.
5. Initialize deterministic simulator playback and show synthetic audio/SpO2 inputs and quality conditions. If simulator restarts, reinitialize playback.
6. Create/finalize a synthetic recording session; display artifact metadata/integrity and queue state without opening or exporting sensitive artifacts.
7. Submit inference; show accepted/queued/active/completed states, bounded progress, correlation-safe logs/metrics, and serialized GPU lease behavior.
8. Show result probability/flag, quality/abstention signals, event timeline if present, model tag, and limitations. Explain threshold regime and false-alarm tradeoff.
9. Show consent/audit and tenant-isolation evidence using approved synthetic fixtures.
10. Close with failures/limitations, no clinical decision use, and future evaluation work.

## Inputs and expected outputs

Use only synthetic simulator fixtures or explicitly approved de-identified sample material. Recommended demo cases: clean synthetic respiration/SpO2; controlled audio degradation; partial/missing modality to show quality degradation/abstention; and an invalid/tampered artifact to demonstrate rejection only if this behavior has a current focused test and is safe to show. Do not stage real patient data for convenience.

Expected outputs should be described as observable workflow results rather than promised clinical findings: authenticated session/run, durable queue status, validated artifact metadata, inference status, model version, calibrated screening score/flag, quality indicators or abstention, event/timeline output where available, and audit record. Keep displayed identities synthetic and ensure logs/metrics have no patient/tenant/session/run/request identifiers.

## Security and tenant isolation

M3/M5 evidence documents OIDC/BFF and local authentication, roles, tenant-scoped database context, V12 RLS policies and governance audit. Use synthetic users in separate tenants and show one permitted access plus one rejected cross-tenant access only from existing approved integration evidence or a safely rehearsed fixture. Do not weaken RLS or expose actuator internals. Never place secrets or tokens in slides/screenshots. Current P1 startup safety verification is blocked, so use no new live DB configuration until its safety checks pass and the exact approved isolated configuration is reviewed.

## Known limitations and accepted conditions

- P1 remains blocked: two Windows filesystem security tests errored at `Path.toRealPath()` in the local execution environment; independent CI workflow has been prepared but not run. M4 Testcontainers verification also remains outstanding unless separate accepted evidence is formally recorded.
- Queue retry default is one attempt (`maxAttempts=1`); P2 NEW-6/NEW-7 remediation is only planned. A transient failure may terminate a run; worker recovery is startup-oriented, not a demonstrated periodic recovery guarantee.
- M6-A does not prove power-loss durability, fsync persistence or provider-independent atomic visibility; dry-run reconciliation is not deletion/recovery automation.
- M6-B simulator registry is volatile and single-process. Restart loses active playback.
- M6-C has lightweight telemetry, but metrics/logging remain local and limited; no remote exporter/tracing.
- Multi-instance backend qualification is deferred unless performed on a separate CI/remote environment; never run two backend JVMs simultaneously on the workstation. GPU concurrency remains one.
- Academic limitations include retrospective cohort sizes, OOF evaluation and full-cohort final refit caveat, no untouched internal holdout for final weights, per-patient false-alarm dispersion, external cohort/clinical validation gaps, and no diagnostic/event subtype claim.

## Demonstration readiness checklist

- [ ] P1 closure evidence reviewed; unresolved conditions explicitly accepted before a public demo.
- [ ] Approved isolated DB identity/port verified; canonical V12 `:5434` untouched; Flyway disabled for ordinary `:5435` runtime.
- [ ] Runbook rehearsal completed; liveness/readiness and internal service health verified without exposing secrets.
- [ ] Model/SQE bundle versions and hashes verified against approved manifest.
- [ ] Single backend JVM, single inference worker, one GPU execution; no workstation multi-instance run.
- [ ] Simulator fixture replay deterministic and reinitialization procedure rehearsed.
- [ ] Synthetic accounts/input data only; tenant isolation and audit demonstration validated.
- [ ] Failure fallback, timeout, inference unavailable and clean shutdown steps rehearsed.
- [ ] Screenshots/logs scrubbed; no tokens, patient payload, raw physiology, sensitive identifiers or private paths.
- [ ] Backup/restore and recovery claims limited to evidence actually collected.
- [ ] Slides distinguish historical phases, platform milestones, verified tests and proposed work.
- [ ] Non-clinical disclaimer appears in slides and demonstration UI/context.

## Evidence and screenshot collection

Collect only after an approved rehearsal: architecture diagram; isolated-profile/port and readiness screen with secrets redacted; synthetic upload/session and queue progression; inference result with model tag and quality status; tenant authorization denial/allowance from existing test-backed behavior; sanitized audit/log/metrics snapshots; simulator deterministic playback and capacity/restart behavior; and test reports with exact counts. Preserve original test reports securely; share only redacted copies. Label research metric screenshots with cohort, model row, operating regime, evaluation unit and report date. Do not screenshot raw patient signals, tokens, DB credentials or unredacted paths.

## Suggested presentation structure

1. Problem statement, motivation and non-clinical scope.
2. Dataset provenance, cohort design and target definition.
3. Historical Phases 4A–6B research path and what each result does/does not prove.
4. Frozen architecture/model/SQE and causal quality-aware inference pipeline.
5. Evaluation design, pooled and patient-level metrics, calibration and fault injection.
6. Limitations and threats to validity.
7. Platform architecture and security/tenant isolation.
8. Live synthetic end-to-end demonstration.
9. Reliability conditions, P1/P2 status and operational safeguards.
10. Conclusions and future MCA major-project work.

## Source references

- `docs/research/PHASE_6B_FINAL_RESEARCH_REPORT.md`
- `docs/research/PHASE_6A_PHASE_GATE_DECISION.md`
- `docs/research/PHASE_5D_MULTIMODAL_RESEARCH_PROTOCOL.md`
- `docs/research/DATASET_ACCESS_AND_PROVENANCE_REGISTER.md`
- `docs/research/BASELINE_MODEL_AND_TARGET_AUDIT.md`
- `docs/architecture/ADVANCED_TARGET_ARCHITECTURE.md`
- `docs/architecture/PHASE_6B_BACKEND_ARCHITECTURE_DESIGN.md`
- `docs/engineering/SOMNISENSE_ADVANCED_FINAL_PROJECT_HANDOFF.md`
- `docs/engineering/LOCAL_OPERATIONS_RUNBOOK.md`
- `docs/milestones/integration/M5_STAGE5F_FINAL_ACCEPTANCE_REPORT.md`
- `docs/milestones/integration/M6_FINAL_ACCEPTANCE_REPORT.md`
- `docs/quality_assurance/P1_FINAL_VERIFICATION_REPORT.md`
- `docs/quality_assurance/P2_IMPLEMENTATION_AND_ACCEPTANCE_PLAN.md`
