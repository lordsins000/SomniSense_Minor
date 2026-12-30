# M1-B1 RUNTIME BUNDLE SPECIFICATION
## Deterministic `bundle_manifest.json` Schema & Artifact Registry (`P6B_Hardened6B_DualPath_PlattCal_v1`)

- **Date:** 4 December 2026
- **Bundle Root:** `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\`
- **Manifest Path:** `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\bundle_manifest.json`
- **Reproducible Builder:** [build_runtime_bundle.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/scripts/build_runtime_bundle.py)
- **Cryptographic Verifier:** [bundle.py](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/inference_service/somnisense_inference/bundle.py)

---

## 1. Bundle Declaration Contract (`schema_version = "1.0.0"`)

Every approved runtime bundle MUST be a self-contained directory containing zero symlinks, zero pickle/joblib files (`.pkl`, `.pickle`, `.joblib`), relative `artifacts/` paths only, and a canonical `bundle_manifest.json` declaring:

1. **Identity & Activation State:**
   - `bundle_id`: `"P6B_Hardened6B_DualPath_PlattCal_v1"`
   - `bundle_version`: `"1.0.0"`
   - `qualification_status`: `"M1B1_SPECIFIED_PENDING_M1B2_PARITY"`
   - `active_for_research`: `false` (fail-closed until M1-B2 verification gate passes)
   - `runtime_inference_enabled`: `false`
   - `bundle_sha256`: deterministic SHA-256 of compact JSON over sorted `(relative_path, sha256)` pairs across all `27` artifacts (`8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`).

2. **Input, Feature & Preprocessing Contracts (`preprocessing_version = "phase6b_causal_1hz_4hz_v1"`):**
   - **Physiological Input (`P4B-02`):** `sample_rate_hz = 1.0`, channels `["spo2_z", "spo2_valid_mask"]`, `scaler_stats.spo2 = [92.83652267565792, 4.108088049122461]`.
   - **Audio Input:** `PCM16_LE_WAV`, mono canonical `4000 Hz`, `subframe_s = 0.25` (`4 Hz`), `n_mels = 40`, `f_min_hz = 40.0`, `f_max_hz = 1900.0`, causal RF `60.25 s`.
   - **Exact 7-Column Fusion QC Order (`fusion_qc_columns`):**
     1. `qc_clip_frac_30s` ← `qc6b_clip_frac_30s_rail`
     2. `qc_zero_frac_30s` ← `qc6b_zero_frac_30s`
     3. `qc_silent_frac_30s` ← `qc6b_silent_frac_30s`
     4. `qc_abrupt_jump_frac_30s` ← `qc6b_abrupt_jump_frac_30s`
     5. `qc_valid_support_frac_30s` ← `qc6b_valid_support_frac_30s`
     6. `db_30s_iqr_proxy` ← `qc6b_db_iqr_30s`
     7. `spo2_causal_30s_valid_frac` ← `spo2_causal_30s_valid_frac`
   - **All 24 Quality Indicators (`qc_24_feature_temporal_supports_s`):** Exact supports `1.0 s`, `30.0 s`, `60.0 s`, and `120.0 s` matching `PHASE6B_QC_TEMPORAL_SUPPORT_S`.

3. **Quality Rule Profiles (`quality_rule_profiles`):**
   - `R0_Phase6A_Rail01`: `clip_rail_30s_max = 0.01`
   - `R6_Composite_Hardened6B` (Default): `clip_rail_30s_max = 0.01`, `clip_near85_30s_max = 0.005`, `clip_half50_30s_max = 0.05`, `spec_flatness_30s_max = 0.45`, `min_support_60s = 0.70`
   - `R7_Composite_Plus_FloorJump120s`: `R6` + `noise_floor_jump_max_db = 12.0`

4. **Calibration, Aggregation & Synchronization Policies:**
   - `calibration_policy`: `"platt"`, strict per-fold inner-OOF pure JSON (`calibrator_platt.json`), verified against `payload_sha256`.
   - `aggregation_policy`:
     - `apsaa_enrolled_subjects`: `"strict_outer_fold_oof_routing_only"` (`test_apsaa_pids` isolation)
     - `unseen_external_or_synthetic_subjects`: `"paired_4fold_calibrated_prob_mean_pending_validation"` (`forbid_weight_averaging = true`, `forbid_cross_fold_calibrator_mixing = true`)
   - `sync_contract`: `supported = ["CONTRACT_A_RETROSPECTIVE"]`, `experimental_unvalidated = ["CONTRACT_B_LIVE_UNVALIDATED"]`

5. **Execution Environment Pin (`environment`):**
   - `python = "3.12.16"`, `torch = "2.11.0+cu128"`, `numpy = "2.5.5"`, `scipy = "1.18.1"`, `scikit_learn = "1.9.1"`, `soundfile = "0.14.0"`, `allow_pickle = false`, `weights_only = true`.

---

## 2. Cryptographic Verification Sequence (`verify_runtime_bundle`)

1. Reject any bundle ID containing `/`, `\`, or `..`.
2. Resolve `{bundle_id}/bundle_manifest.json` via canonical path containment without following symlinks.
3. Validate required schema keys and exact match of `fusion_qc_columns` against `somnisense_advanced.models.multimodal_fusion.FUSION_QC_COLUMNS`.
4. Reject any `.pkl`, `.pickle`, or `.joblib` artifact entry unconditionally.
5. Verify byte size and streaming SHA-256 (`hmac.compare_digest`) for every declared artifact (`27/27`).
6. Recompute `bundle_sha256` and check intra-JSON cross-hashes (`P4B-02` `weights_sha256`, per-fold `audio_norm_and_cal.weights_sha256`, `fusion_checkpoint_meta.checksums`, and canonical `calibrator_platt.payload_sha256`).
