# M1-B1 MODEL VALIDATION PROTOCOL
## Parity, Abstention, Ensemble Generalization & Promotion Gates (Pre-M1-B2 Activation)

- **Date:** 4 December 2026
- **Scope:** Mandatory verification protocol governing promotion of `P6B_Hardened6B_DualPath_PlattCal_v1` from `M1B1_SPECIFIED_PENDING_M1B2_PARITY` (`active_for_research = false`) to M1-B2 research runtime execution.

---

## 1. Mandatory Scientific & Engineering Rules

1. **Zero Data Leakage:**
   - Enrolled APSAA v2.0 subjects (`ADV_APSAA_0001..0032`) MUST ONLY be evaluated via `strict_outer_fold_oof_routing_only` (each subject routed strictly to its held-out `test_apsaa_pids` fold $k$). Multi-fold ensemble inference is **strictly forbidden** on any subject belonging to a fold's training set.
   - Paired 4-fold mean probabilities $\bar{p}(t) = \frac{1}{4}\sum_{k=0}^{3} p_k(t)$ MAY ONLY execute on external non-APSAA cohorts or `SYNTHETIC_SIM` scenarios.
2. **Non-Overstatement of APSAA OOF Results:**
   - APSAA nested OOF benchmarks (`AUROC 0.8534`, `AUPRC 0.6547`, `Brier 0.1233`, `ECE 0.02677`, `EvF1@0.30 0.6587`, `FA/hr 13.370`) represent cross-validated OOF performance on `31` subjects under single-fold per-patient models — **NOT** independent external clinical validation and **NOT** empirical proof of 4-fold ensemble calibration.
3. **Abstention Preservation (`NaN` / `null` Guarantee):**
   - Dual-missing windows (`phys_mask_effective == 0` AND `audio_mask_effective == 0`) MUST output `abstain_mask[i] = True`, `probs_abstain[i] = NaN` in `.npz` (`allow_pickle=False`), and `probs[i] = null` across Spring Boot / React JSON (`/timeline`). Neutral `0.5` fill must NEVER render as a valid confidence prediction.

---

## 2. Required Promotion Gates for M1-B2 (`InferenceProviderPort` Enablement)

`active_for_research` in PostgreSQL `model_versions` and `bundle_manifest.json` MUST remain `false` until ALL five gates below execute and pass cleanly in M1-B2:

| Gate | Requirement | Acceptance Criterion |
|---|---|---|
| **Gate B2-1 (OOF Bit-Parity)** | Replay APSAA `N=31` via FastAPI `strict_outer_fold_oof_routing_only` against frozen `P6B_Hardened6B_DualPath_PlattCal/oof_predictions.npz` | Max absolute logit/probability drift $\le 10^{-5}$; exact identical dual-missing abstention mask and `R6` hard-masked reasons (`0` discrepancy) |
| **Gate B2-2 (Artifact & Tamper Security)** | Negative security suite on `POST /internal/v1/infer` | Rejects tampered `.pt`/`.json` SHA-256, `../` escape, symlinks, `.pkl` artifacts, non-`NaN` invalid floats, and `weights_only=False` unconditionally |
| **Gate B2-3 (Causality Invariance)** | Mutate audio and SpO₂ samples strictly after split $t_0$ through end-to-end FastAPI pipeline | Output probabilities & gate telemetry on `[0, t_0]` match truncated `[0, t_0]` input identically (`max diff <= 1e-6`) |
| **Gate B2-4 (Ensemble & Hysteresis Stability Check)** | Benchmark `paired_4fold_calibrated_prob_mean` across `15`-scenario stress + `SYNTHETIC_SIM` suite with explicit fixed consensus `HysteresisConfig` per operating regime | `100.0%` abstention under `15_Both_Missing_Abstain`; `>= 99%` audio noise masking under `R6`; deterministic seeded output bit-reproducibility across repeat runs; documented consensus hysteresis parameters (replacing patient-varying CV lookup) |
| **Gate B2-5 (End-to-End Spring Boot Persistence)** | Enable `InferenceProviderPort` (`WebClient`/`RestClient` + `@Async` `ThreadPoolTaskExecutor`, `X-Internal-Service-Token`, `allow_pickle=False` `.npz` + PostgreSQL `prediction_runs` / `predicted_event_intervals`) | Passes Java integration tests, concurrency/timeout/orphan-recovery tests, Security Audit (`SECURED`), and Independent Code Review (`PASS`) |

---

## 3. External Validation Boundary (`Phase 6C`)

- Completion of Gates `B2-1..B2-5` qualifies the system ONLY for **controlled prototype & synthetic simulation research (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`)**.
- Independent external multicenter cohort validation (`Phase 6C`, prospective/held-out patient bedside audio + SpO₂ with verified `Contract A/B` timing) remains an explicit prerequisite before any broader performance generalization claim or hardware trial.
