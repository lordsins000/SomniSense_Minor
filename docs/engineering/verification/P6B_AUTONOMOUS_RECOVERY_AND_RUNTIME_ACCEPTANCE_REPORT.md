# SOMNISENSE ADVANCED — P6B Recovery & Real-Runtime Acceptance Report

**Date:** 2026-12-25  
**Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`  
**Branch:** `phase1/p1-foundation-remediation`  
**Base HEAD:** `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`  
**Preserved Original Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792`  
**Authorized Data Source (`I:`):** `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\` *(copy-only; originals untouched)*  
**Staged Runtime Destination (`C:`):** `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor\_transfer_staging\P6B_Hardened6B_DualPath_PlattCal_v1\` *(excluded locally via `.git/info/exclude`)*  

**P6B Recovery Outcome:** **`PASS` (`28/28` authoritative files copied & SHA-256 verified)**  
**AI Runtime Acceptance Status:** **`PASS` (`RTX 5050` CUDA, CPU fallback, FastAPI, fail-closed, `M1C4` `3/3`, `M1C5` `2/2`)**  
**Model Qualification:** **`M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE` (`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`)**  
**Release 1 Technical Acceptance:** **`PASS WITH CONDITIONS`** *(see Section 7 for carried-forward re-run & operational notes)*

> *Note: This report supersedes the earlier pre-`I:`-authorization C-only blocker snapshot in this same file.*

---

## 1. Registered Commitments & Canonical Bundle Verification

| Field | Authoritative Commitment (`V6`) | Observed Result | Match |
|---|---|---|---|
| Model tag / bundle ID | `P6B_Hardened6B_DualPath_PlattCal_v1` | `P6B_Hardened6B_DualPath_PlattCal_v1` | YES |
| Bundle version | `1.0.0` | `1.0.0` | YES |
| File count | `28` (`bundle_manifest.json` + `27` artifacts: `13` `.pt` + `15` `.json`) | `28` (`13` `.pt` + `15` `.json`) | YES |
| Total size | `1,456,198` bytes | `1,456,198` bytes | YES |
| Bundle SHA-256 | `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` | `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358` | YES |
| Calibrator SHA-256 | `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` | `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34` | YES |
| `qualification_status` | Qualified non-clinical research prototype | `M1B2_QUALIFIED_NON_CLINICAL_RESEARCH_PROTOTYPE` | YES |
| `active_for_research` / `runtime_inference_enabled` | `true` / `true` | `true` / `true` | YES |
| `manifest_verified` | `true` | `true` | YES |
| Safe PyTorch deserialization | `weights_only=True`, zero pickle files | `13/13` `.pt` loaded cleanly (`ALL_PT_WEIGHTS_ONLY_OK=True`); `0` `.pkl`/`.pickle`/`.joblib` | YES |

---

## 2. Complete 28-File Copy-Only Inventory (`I:` → `C:` Staging)

All `28` files were verified byte-for-byte (`Length` and SHA-256 `Match=True`) between `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\` and `_transfer_staging\P6B_Hardened6B_DualPath_PlattCal_v1\`. Originals on `I:` were not moved or deleted.

| Relative Path | Bytes | SHA-256 (`src == dst`) |
|---|---:|---|
| `artifacts/fold_0/audio_mel_cnn.pt` | `228625` | `4cb095cc22c93af3149e11d218f7a3cb8c0b5a429066b5d54a8d7cd688d2459c` |
| `artifacts/fold_0/audio_norm_and_cal.json` | `2230` | `7d262e6c23bbc2335bddf97fca0f44edafc1238be972833fe4db79212032229f` |
| `artifacts/fold_0/bounded_gate_weights.pt` | `2792` | `fe677a4f42cecf67f4d5372bd2c3f08924d98246cccb1e1b6e533a8c62e24ad2` |
| `artifacts/fold_0/calibrator_platt.json` | `348` | `5fa434cabdb2b84070c3b4296e0dff0b78c7ba1f8b333c9aa35a49be7df04956` |
| `artifacts/fold_0/dual_path_boundary_weights.pt` | `4187` | `790b1f67388cf9c02c1c6546583ac492ca9910ca68b34a006f1ff59f355f0184` |
| `artifacts/fold_0/fusion_checkpoint_meta.json` | `1261` | `9c773645533b79baf588aeb17cde6259233972fcbca5bc56b5addb027533528c` |
| `artifacts/fold_1/audio_mel_cnn.pt` | `228625` | `791beca883afdeff51c9473f3a6e247a230f35467a6aa649ab56fb7ef47a7312` |
| `artifacts/fold_1/audio_norm_and_cal.json` | `2213` | `08af30fc52d93242186d23b11aaa6a5c06c91469cd36104a292075d38f372606` |
| `artifacts/fold_1/bounded_gate_weights.pt` | `2792` | `b8d029a3c5edb9a9aa88fc69239efde11a3287f4560fc0e05f873891873b5c17` |
| `artifacts/fold_1/calibrator_platt.json` | `349` | `f133f465cb8a0def4186991026ffc37fbc54b2335d7eac240b3752a5442c2058` |
| `artifacts/fold_1/dual_path_boundary_weights.pt` | `4187` | `c2302401328e77e909b381199f1349b9140831ae6c5246e3789e84f357cd3857` |
| `artifacts/fold_1/fusion_checkpoint_meta.json` | `1263` | `683fc7f1ad6cb3a3f92e0ddf2b50da80809d802fe29243a741fec9e18472af2e` |
| `artifacts/fold_2/audio_mel_cnn.pt` | `228625` | `295d212e127aabfba8e6b023db2e44a7f28acdc52fc7c5f823cd366f7a5c2d8c` |
| `artifacts/fold_2/audio_norm_and_cal.json` | `2227` | `bdfe680b6fc809990ce1a38c2445253c2fab6e8e70a1472dd10f91e8f5c0ffb0` |
| `artifacts/fold_2/bounded_gate_weights.pt` | `2792` | `41d68e183821f7071eb008de9c299aedec92720f0e68933bd7c88c2c85401c91` |
| `artifacts/fold_2/calibrator_platt.json` | `347` | `710aafafcadb60f3775e0cc2af3799bb46f16b3ee88972d3378006765d113234` |
| `artifacts/fold_2/dual_path_boundary_weights.pt` | `4187` | `6341aa0cbd79fcb375b129ee0a662a006a14fc557f5ffb58ef85bc5e56a10152` |
| `artifacts/fold_2/fusion_checkpoint_meta.json` | `1259` | `02af6d5420446902c7223c095f7a881be74e105b11218b9c239d856797263f30` |
| `artifacts/fold_3/audio_mel_cnn.pt` | `228625` | `f8e33f10429ef175a5d37abf46b6a319d106ad13088ec05042756a7c31e5c6de` |
| `artifacts/fold_3/audio_norm_and_cal.json` | `2220` | `c2fb7f81f854d5a42068a8cab10b034c30219f1caa63fddbb681b9bf97ef30d4` |
| `artifacts/fold_3/bounded_gate_weights.pt` | `2792` | `621243537468b225976592af6f2a8509c6fc938f3bb8a6aeb7ba8f2a47adacad` |
| `artifacts/fold_3/calibrator_platt.json` | `349` | `ff50f7fea95d4a6b939567d2af0bacebfd40fbb0dd71952edc34c93285ee817a` |
| `artifacts/fold_3/dual_path_boundary_weights.pt` | `4187` | `5b58da5e4f99579836a4a3f8d7175fa29be2146f2994989c1433c9c6984d9346` |
| `artifacts/fold_3/fusion_checkpoint_meta.json` | `1262` | `15f7ffa7e9b584e9cf29c5920c35280d8965209293997bee82b798b15f5194e0` |
| `artifacts/hyst_platt_maxf1.json` | `4250` | `cd1162094b5fcd3cb418b6f24cc9e93c8fef2f5094f591cc8fa2798e29c0b9ae` |
| `artifacts/p4b02/frozen_model_manifest.json` | `1086` | `9c6988182093e729c3ad254c5d9199ebf5b5b71e47f30fa10ae1bb2a59c2b3c1` |
| `artifacts/p4b02/model_weights.pt` | `473801` | `3e3dbad9c78b9a88b8624a7f2f7c6f944d722158ed6609b399d8ee46a3245688` |
| `bundle_manifest.json` | `19317` | `daba4d9094ef4f597068159baee8b4614981835faab23262af65b5cfc92176d5` |

*Total:* **`28/28` verified, `1,456,198` bytes.** Secret/PII scan over all JSON files found `0` credentials, API keys, tokens, or host paths (only pseudonymous enrolled ID `ADV_APSAA_0019` in `bundle_manifest.json`).

---

## 3. Genuine RTX 5050 CUDA, CPU Fallback & FastAPI Verification

Executed via `inference_service\.venv\Scripts\python.exe` (`Python 3.12.16`, `torch 2.11.0+cu128`, CUDA `12.8`, `NVIDIA GeForce RTX 5050 Laptop GPU`) on a deterministic synthetic 120 s multimodal session (`ADV_SIM_9001`, `SYNTHETIC_SIM`, `CONTRACT_A_RETROSPECTIVE`, `R6_Composite_Hardened6B`, `MAXF1`, `CALIBRATED_TRAIN_ONLY`):

| Metric | CUDA (`RTX 5050`) | CPU Fallback |
|---|---|---|
| `/internal/v1/health` | `200 UP` (`torch_device: cuda`, `inference_enabled: true`) | `200 UP` (`torch_device: cpu`, `inference_enabled: true`) |
| `/internal/v1/readiness` | `200 UP` | `200 UP` |
| `/internal/v1/quality-audit` | `200 OK` | `200 OK` |
| `/internal/v1/infer` | `200 OK` | `200 OK` |
| `/internal/v1/timeline-slice` | `200 OK` (`120` points, `120` finite) | `200 OK` (`120` points, `120` finite) |
| Latency (`elapsed_ms`) | `14734.3` ms *(cold start incl. CUDA init + bundle load)* | `348.49` ms *(post-load CPU run)* |
| Peak CUDA allocated | `1.75` MB | `0.0` MB |
| `aggregation_policy` / folds | `paired_4fold_calibrated_prob_mean`, `[0, 1, 2, 3]` | `paired_4fold_calibrated_prob_mean`, `[0, 1, 2, 3]` |
| `valid_phys_pct` / `valid_audio_pct` / `effective_audio_pct` | `100.0` / `100.0` / `100.0` | `100.0` / `100.0` / `100.0` |
| `output_npz_sha256` | `5bc05f7e8bc2ee0c5f790943abe4c77f3ce963da61faed0837afbd6b157cabc0` | `f34cacabbc494fdb3f9408fd1fda79446b84090b3b9c7b2b9825cff6c09f3d3a` |
| `bundle_sha256` & `calibrator_sha256` | Both match `V6` exactly | Both match `V6` exactly |

**CUDA vs. CPU Numerical Consistency:** `both_finite_points = 120`, `nan_mask_identical = true`, **`max_abs_prob_diff = 5.5e-05`**.

### Fail-Closed Security Checks
| Check | Result |
|---|---|
| Missing bundle (`NONEXISTENT_BUNDLE`) | `REJECTED:404:ASSET_NOT_FOUND` |
| Path traversal (`../P6B_Hardened6B_DualPath_PlattCal_v1`) | `REJECTED:400:INVALID_BUNDLE_ID` |
| Length-changed artifact tamper (`hyst_platt_maxf1.json` + 1 byte) | `REJECTED:500:ARTIFACT_SIZE_MISMATCH` |
| Same-length 1-bit flip tamper (`hyst_platt_maxf1.json`) | `REJECTED:500:ARTIFACT_CHECKSUM_MISMATCH` |
| Missing `X-Internal-Service-Token` HTTP | `401` |
| Missing bundle `/internal/v1/readiness` HTTP | `503` |

---

## 4. Real Java Readiness Defects Found & Fixed

Running `M1C4EndToEndWorkflowIntegrationTest` and `M1C5HardeningIntegrationTest` exposed **two genuine backend defects** preventing real P6B inference from dispatching even when the verified 28-file bundle was staged and FastAPI was healthy:

1. **`ModelRuntimeReadinessService.evaluateReadiness()` never returned `READY`:** Even with the manifest present and `somnisense.inference.enabled=true`, it always returned `RUNTIME_BUNDLE_UNVERIFIED` (`executionAllowed=false`).
   - **Fix:** Added `FastApiInferenceClient.fetchRuntimeHealth()` calling `GET /internal/v1/health` (returning `null` on disabled/unreachable/non-2xx/conversion errors, with a sanitized status-only `WARN` log on `401`/`403` and zero token/body logging) and `ModelRuntimeReadinessService.isVerifiedByInferenceService(...)` enforcing `status == "UP"`, `inference_enabled`, `manifest_verified`, `active_for_research`, `runtime_inference_enabled`, `verification_error == null`, `artifact_count > 0`, exact `bundle_id` match, 64-hex format check, and constant-time `MessageDigest.isEqual` digest verification against DB `bundle_sha256`.
2. **`model_versions` RLS returned `0` rows outside a transaction:** `evaluateReadiness()` was invoked outside a read-only transaction in `InferenceOrchestrationService` and `StudyAssetController`, so PostgreSQL RLS hid `model_versions`, leaving `bundleSha` blank (`EXPECTED_SHA_BLANK`).
   - **Fix:** Injected `@Nullable PlatformTransactionManager` (4-arg `@Autowired` constructor; backward-compatible 2- and 3-arg constructors preserved) into `ModelRuntimeReadinessService` to execute only the single `model_versions` lookup inside a short `readOnly` transaction before calling FastAPI.

### Test Alignment in `M1C4` & `M1C5`
- Passed `somnisense.inference.runtime-bundles-root` via `@DynamicPropertySource` in both suites.
- Updated `M1C4:524` (when `:8090` is killed) to assert the P3/P6 synchronous fail-closed `503 RUNTIME_BUNDLE_UNVERIFIED` with `0` queued runs (and retained post-recovery real P6B completion check).
- Updated stale `ROLE_system_admin` `prediction_runs` contexts in `M1C4` (`:733,738,753`) and `M1C5` (`:439,463,486`) to `ROLE_researcher_analyst` matching `V16` `F-015a` least-privilege RLS.
- Updated `M1C5` (`:453,494`) trigger substring check to match `V20__p3_asset_to_inference_bridge_and_provenance.sql:91` verbatim (`Cannot modify immutable configuration, asset snapshot, or quality lineage`).

---

## 5. Independent Reviews & Remediation (Iteration 1 → 2)

| Reviewer | Initial Verdict | Findings & Disposition |
|---|---|---|
| **P6B Security Auditor** (`security-auditor`) | `PASS WITH CONDITIONS` (`0` Crit/High, `2` Med, `2` Low) | **Fixed:** (M1) Moved `runtimeReadinessService.evaluateReadiness()` outside `readTx.execute(...)` in `ClinicalWorkflowService.getStudyReviewDetail()` so no JDBC connection is held across HTTP I/O; (M2) Added `/_transfer_staging/` to `.git/info/exclude`; (L3) Added sanitized status-only `WARN` on `401`/`403` in `fetchRuntimeHealth()`; (L4) Added `appProperties.inference() != null`, `active_for_research()`, `verification_error() == null`, and 64-hex SHA-256 guards. |
| **P6B Independent Code Reviewer** (`independent-code-reviewer`) | `REQUEST CHANGES` (`2` Warnings, `3` Notes) | **Fixed:** (W1) Same `ClinicalWorkflowService` DB-connection-across-HTTP fix; (W2) Caught `RestClientException | HttpMessageConversionException` in `fetchRuntimeHealth()` so malformed/non-JSON responses fail closed; (N3) Switched to `org.jspecify.annotations.Nullable`; (N5) Updated stale message text from `/internal/v1/readiness` to `/internal/v1/health`. *(N4: FastAPI 30 s health cache acknowledged; `/internal/v1/infer` re-verifies before execution.)* |

*Note: Reviewer subagents were not re-dispatched for a second pass after applying these targeted fixes; all fixes were re-verified by the full offline unit suite and both real-runtime integration suites below.*

---

## 6. Verification Results (Final Post-Fix Run)

| Suite | Result | Duration / Notes |
|---|---|---|
| Offline backend unit suites (`25` classes) | **`161/161` PASSED** (`0` fail, `0` err, `0` skip) | `18.435 s` (JDK 25 Mockito javaagent; sandboxed) |
| `M1C4EndToEndWorkflowIntegrationTest` (`@Tag("real-runtime")`) | **`3/3` PASSED** (`0` fail, `0` err, `0` skip) | `25.33 s` — real Postgres 19 + Simulator `:8091` + FastAPI `:8090` + RTX 5050 + P6B bundle + provenance/BOLA/tamper/fail-closed |
| `M1C5HardeningIntegrationTest` (`@Tag("real-runtime")`) | **`2/2` PASSED** (`0` fail, `0` err, `0` skip) | `9.424 s` — pre-allocation audio safety guards, real P6B inference, V9/V20 lineage immutability, orphan recovery |
| Combined `@Tag("real-runtime")` | **`5/5` PASSED** (`BUILD SUCCESS`) | `37.804 s` |

Sample observed completed real-runtime prediction run (`M1C5`):
- `modelTag`: `P6B_Hardened6B_DualPath_PlattCal_v1`
- `bundleSha256`: `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`
- `calibratorSha256`: `30c8c8a2d3e16862e33d9e3729097e08c47bf70242481c8e56aca9e29fa7fd34`
- `jobStatus`: `COMPLETED` (`outputNpzSha256`: `cd42977aa43560eef21afa5a6e68a401292eb20de2b4cf4cb267a84ffa0a526c`)
- `audioActivePct`: `88.0`, `spo2ActivePct`: `100.0`, `meanGatePhys`: `1.447744`, `meanGateAudio`: `1.75886`, `maxGateAudioObserved`: `1.999821`

*Carried-forward baselines (not re-run after today's 3-file Java readiness edit):* `22/22` non-P6B Testcontainers suites (`91/91`), live Keycloak 26.8.2 OIDC BFF Playwright E2E (`17/17`), Frontend (`typecheck`/`lint`/Vitest `21/21` `114/114`/build), and Python `pytest` (`33` passed).

---

## 7. Release 1 Readiness Conditions & Final Git State

**Conditions carried forward:**
1. `fetchRuntimeHealth()` still shares `fastApiRestClient` (`240 s` read timeout); consider a dedicated `2–5 s` probe client timeout in a future hardening pass (DB pool exhaustion is already mitigated because `ClinicalWorkflowService` now probes outside `readTx`).
2. Re-run the `22` non-P6B Testcontainers suites and `17/17` Keycloak OIDC BFF E2E after these readiness changes if required for formal sign-off.
3. FastAPI caches bundle health for `30 s` (`_BUNDLE_HEALTH_TTL_SECONDS = 30.0`); `/internal/v1/infer` re-verifies before executing.
4. All predictions remain strictly **`NON_CLINICAL_RESEARCH_PROTOTYPE_ONLY`**.

**Git & Preservation State:**
- **Branch / HEAD:** `phase1/p1-foundation-remediation` @ `0e41300b1f607e44ea54c4fc2c4216bc9ae41c06`
- **Original Branch:** `p2/p2-final-closure-readiness` @ `20f4fdb84e6237d49af500278bf4e27d5d7c9792` (untouched)
- **Working Tree:** `STAGED=0`, `MOD=76`, `UNTRACKED=246`, `MIG_DIFF=0` (`V1`–`V25` untouched), `VER_DOCS=10`
- **Local Exclusion:** `.git/info/exclude:50:/_transfer_staging/` verified (`git check-ignore -v _transfer_staging`)
- **Preservation Archives:** `P1.0A_20261223_214405` and `_quarantine_P1.0C_20261223_220503` present and untouched.
- **No commits, pushes, merges, rebases, remote changes, `V1`–`V25` edits, simulator changes, `SOMNISENSE Basic` access, or P8 work performed. Stopping as instructed.**
