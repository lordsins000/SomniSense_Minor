# M1-B1 RUNTIME BUNDLE QUALIFICATION REPORT
## Checkpoint Integrity, Cross-Fold Pairing, Strategy Comparison & Leakage Assessment

- **Date:** 4 December 2026
- **Workspace:** `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED`
- **Immutable Research Origin:** `I:\SOMNISENSE_ADVANCED_DATA\experiment_outputs\` (read-only; SHA-256 verified)
- **Approved Bundle Staging Root:** `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\` (`active_for_research = false`, `runtime_inference_enabled = false`)
- **Governance Anchor:** [ADR_001_ARCHITECTURE_RECONCILIATION.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/engineering/ADR_001_ARCHITECTURE_RECONCILIATION.md) Decision E & [PHASE_6B_FINAL_RESEARCH_REPORT.md](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/docs/research/PHASE_6B_FINAL_RESEARCH_REPORT.md)

---

## 1. Audited Artifact Inventory & SHA-256 Verification

All `27` runtime-required artifacts were inspected read-only at their original research locations, verified via intra-JSON cross-checksums (`weights_sha256`, `bounded_gate_sha256`, `dual_path_sha256`, canonical `payload_sha256`), copied to `I:\SOMNISENSE_ADVANCED_DATA\runtime_bundles\P6B_Hardened6B_DualPath_PlattCal_v1\artifacts\`, and re-verified via streaming SHA-256 + `torch.load(..., weights_only=True)`:

| Component | Source Origin | Size (B) | Verified SHA-256 | Notes |
|---|---|---:|---|---|
| `P4B-02` Manifest | `phase5b01/.../P4B-02/frozen_model_manifest.json` | 1,086 | `9c6988182093e729c3ad254c5d9199ebf5b5b71e47f30fa10ae1bb2a59c2b3c1` | Source cohort `ScienceDB_19070_V5` (`N=50`) |
| `P4B-02` Weights | `phase5b01/.../P4B-02/model_weights.pt` | 473,801 | `3e3dbad9c78b9a88b8624a7f2f7c6f944d722158ed6609b399d8ee46a3245688` | `CausalCNN1D` (`116,609` params, `in_channels=2`, `hidden=64`) |
| Fold 0 Audio CNN | `phase6a/checkpoints/fold_0/audio_mel_cnn.pt` | 228,625 | `4cb095cc22c93af3149e11d218f7a3cb8c0b5a429066b5d54a8d7cd688d2459c` | Distinct from `phase5d/checkpoints/fold_0` |
| Fold 0 Audio Meta | `phase6a/checkpoints/fold_0/audio_norm_and_cal.json` | 2,230 | `7d262e6c23bbc2335bddf97fca0f44edafc1238be972833fe4db79212032229f` | `aud_platt = (0.8470, +0.3307)` |
| Fold 0 BoundedGate | `phase6a/checkpoints/fold_0/bounded_gate_weights.pt` | 2,792 | `fe677a4f42cecf67f4d5372bd2c3f08924d98246cccb1e1b6e533a8c62e24ad2` | `g_max = 2.0`, `clip_threshold = 0.01` |
| Fold 0 DualPath | `phase6a/checkpoints/fold_0/dual_path_boundary_weights.pt` | 4,187 | `790b1f67388cf9c02c1c6546583ac492ca9910ca68b34a006f1ff59f355f0184` | `delta_max = 1.5` |
| Fold 0 Fusion Meta | `phase6a/checkpoints/fold_0/fusion_checkpoint_meta.json` | 1,261 | `9c773645533b79baf588aeb17cde6259233972fcbca5bc56b5addb027533528c` | `edge_mean[0] = -1.7948` |
| Fold 0 Platt Cal | `phase6b/checkpoints/fold_0/calibrator_platt.json` | 348 | `5fa434cabdb2b84070c3b4296e0dff0b78c7ba1f8b333c9aa35a49be7df04956` | `slope=0.8298, intercept=-0.1906` (`payload_sha256=d01e6c...`) |
| Fold 1 Audio CNN | `phase6a/checkpoints/fold_1/audio_mel_cnn.pt` | 228,625 | `791beca883afdeff51c9473f3a6e247a230f35467a6aa649ab56fb7ef47a7312` | Distinct `CausalAudioMelCNN1D` |
| Fold 1 Audio Meta | `phase6a/checkpoints/fold_1/audio_norm_and_cal.json` | 2,213 | `08af30fc52d93242186d23b11aaa6a5c06c91469cd36104a292075d38f372606` | `aud_platt = (1.0649, +0.8412)` |
| Fold 1 BoundedGate | `phase6a/checkpoints/fold_1/bounded_gate_weights.pt` | 2,792 | `b8d029a3c5edb9a9aa88fc69239efde11a3287f4560fc0e05f873891873b5c17` | Paired to Fold 1 |
| Fold 1 DualPath | `phase6a/checkpoints/fold_1/dual_path_boundary_weights.pt` | 4,187 | `c2302401328e77e909b381199f1349b9140831ae6c5246e3789e84f357cd3857` | `edge_mean[0] = -1.2778` |
| Fold 1 Fusion Meta | `phase6a/checkpoints/fold_1/fusion_checkpoint_meta.json` | 1,263 | `683fc7f1ad6cb3a3f92e0ddf2b50da80809d802fe29243a741fec9e18472af2e` | `qc_mean/std` Fold 1 train only |
| Fold 1 Platt Cal | `phase6b/checkpoints/fold_1/calibrator_platt.json` | 349 | `f133f465cb8a0def4186991026ffc37fbc54b2335d7eac240b3752a5442c2058` | `slope=0.8232, intercept=-0.2300` (`payload_sha256=e6baf6...`) |
| Fold 2 Audio CNN | `phase6a/checkpoints/fold_2/audio_mel_cnn.pt` | 228,625 | `295d212e127aabfba8e6b023db2e44a7f28acdc52fc7c5f823cd366f7a5c2d8c` | Distinct `CausalAudioMelCNN1D` |
| Fold 2 Audio Meta | `phase6a/checkpoints/fold_2/audio_norm_and_cal.json` | 2,227 | `bdfe680b6fc809990ce1a38c2445253c2fab6e8e70a1472dd10f91e8f5c0ffb0` | `aud_platt = (0.9020, -0.1386)` |
| Fold 2 BoundedGate | `phase6a/checkpoints/fold_2/bounded_gate_weights.pt` | 2,792 | `41d68e183821f7071eb008de9c299aedec92720f0e68933bd7c88c2c85401c91` | Paired to Fold 2 |
| Fold 2 DualPath | `phase6a/checkpoints/fold_2/dual_path_boundary_weights.pt` | 4,187 | `6341aa0cbd79fcb375b129ee0a662a006a14fc557f5ffb58ef85bc5e56a10152` | `edge_mean[0] = -1.4739` |
| Fold 2 Fusion Meta | `phase6a/checkpoints/fold_2/fusion_checkpoint_meta.json` | 1,259 | `02af6d5420446902c7223c095f7a881be74e105b11218b9c239d856797263f30` | `qc_mean/std` Fold 2 train only |
| Fold 2 Platt Cal | `phase6b/checkpoints/fold_2/calibrator_platt.json` | 347 | `710aafafcadb60f3775e0cc2af3799bb46f16b3ee88972d3378006765d113234` | `slope=0.7916, intercept=-0.3268` (`payload_sha256=e85183...`) |
| Fold 3 Audio CNN | `phase6a/checkpoints/fold_3/audio_mel_cnn.pt` | 228,625 | `f8e33f10429ef175a5d37abf46b6a319d106ad13088ec05042756a7c31e5c6de` | Distinct `CausalAudioMelCNN1D` |
| Fold 3 Audio Meta | `phase6a/checkpoints/fold_3/audio_norm_and_cal.json` | 2,220 | `c2fb7f81f854d5a42068a8cab10b034c30219f1caa63fddbb681b9bf97ef30d4` | `aud_platt = (0.9225, -0.2007)` |
| Fold 3 BoundedGate | `phase6a/checkpoints/fold_3/bounded_gate_weights.pt` | 2,792 | `621243537468b225976592af6f2a8509c6fc938f3bb8a6aeb7ba8f2a47adacad` | Paired to Fold 3 |
| Fold 3 DualPath | `phase6a/checkpoints/fold_3/dual_path_boundary_weights.pt` | 4,187 | `5b58da5e4f99579836a4a3f8d7175fa29be2146f2994989c1433c9c6984d9346` | `edge_mean[0] = -1.9922` |
| Fold 3 Fusion Meta | `phase6a/checkpoints/fold_3/fusion_checkpoint_meta.json` | 1,262 | `15f7ffa7e9b584e9cf29c5920c35280d8965209293997bee82b798b15f5194e0` | `qc_mean/std` Fold 3 train only |
| Fold 3 Platt Cal | `phase6b/checkpoints/fold_3/calibrator_platt.json` | 349 | `ff50f7fea95d4a6b939567d2af0bacebfd40fbb0dd71952edc34c93285ee817a` | `slope=0.6360, intercept=-0.2044` (`payload_sha256=a63ec2...`) |
| Hysteresis Map | `phase6b/checkpoints/hyst_platt_maxf1.json` | 4,250 | `cd1162094b5fcd3cb418b6f24cc9e93c8fef2f5094f591cc8fa2798e29c0b9ae` | 3 distinct configs across 31 APSAA test subjects |

**Deterministic Bundle Commitment (`bundle_sha256`):** `8c4b01697e95153748f55a6fc8c93f3fb1b5f14b391fb24a76343fa11eda7358`.

**Critical Provenance Finding:** Phase 6A `fold_0..3/audio_mel_cnn.pt` files are **not byte-identical** to `phase5d/checkpoints/fold_0..3/audio_mel_cnn.pt`. Each outer fold $k \in \{0,1,2,3\}$ forms a strictly coupled 6-file pipeline (`audio_mel_cnn.pt`, `audio_norm_and_cal.json`, `bounded_gate_weights.pt`, `dual_path_boundary_weights.pt`, `fusion_checkpoint_meta.json`, `calibrator_platt.json`) sharing a fixed global physiological anchor (`P4B-02`, trained on `ScienceDB_19070_V5`, `N=50` patients, `0` APSAA overlap).

---

## 2. Runtime Strategy Comparison & Leakage Assessment

| Criterion | Strategy A: Single-Fold (e.g., `fold_0`) | Strategy B: Paired 4-Fold Ensemble (`fold_0..3`) | Strategy C: Source-Refitted Full-APSAA Model |
|---|---|---|---|
| **APSAA Train/Test Overlap** | **SEVERE LEAKAGE on 23/31 APSAA patients** (valid OOF only for `8` Fold 0 test subjects) | **LEAKY if applied blindly to APSAA** (every APSAA subject lies in `3/4` training folds); **0% overlap** on unseen external / `SYNTHETIC_SIM` sessions | **LEAKAGE RISK on APSAA (`31/31` fit)**: 0 held-out APSAA patients remain for unbiased post-hoc calibration/evaluation |
| **Checkpoint & Normalization Pairing** | Strictly uses Fold $k$'s scalers (`mel_mean/std`, `qc_mean/std`, `edge_mean/std`), `aud_platt`, and `calibrator_platt` | Safe **ONLY** if each fold runs end-to-end internally through its own weights, scalers, and `calibrator_platt` before probability averaging $\bar{p}(t)=\frac{1}{4}\sum_{k=0}^3 p_k(t)$ | Requires newly trained single `AudioMelCNN` + `BoundedGate` + `DualPath` + calibration split/nested fit (none exist; `model_checkpoints/` empty) |
| **Calibration & Hysteresis Stability** | High fold variance (`Platt slope` `0.6360..0.8298`; `aud_platt slope` `0.8470..1.0649`) | Calibration is well-defined per fold; ensemble average spread shrinks logit variance, **but consensus hysteresis & ensemble calibration (`ECE`) are NOT yet empirically benchmarked** | Would eliminate multi-fold disagreement, **but** Charter §3 prohibits retraining without external evaluation cohort (`Phase 6C`) |
| **Compute & Memory Footprint** | 1x `P4B-02` + 1x fold (~`0.7 MB` weights total) | 1x `P4B-02` + 4x folds (~`1.4 MB` weights total; trivial RAM/CPU footprint, `< 200 ms` per full-night 1 Hz sequence batch) | 1x `P4B-02` + 1x unified fusion (`~0.7 MB` weights) |
| **Can Current Evidence Prove Generalization?** | **No** (discards 25% of training data; arbitrary fold bias) | **Partial / Conditionally Qualified:** zero leakage on unseen non-APSAA/synthetic inputs, **but pooled APSAA OOF metrics (`AUROC 0.8534`, `ECE 0.02677`) apply to single-fold OOF, NOT an unweighted 4-fold mean** | **No** — cannot be validated until an external cohort (`Phase 6C`) exists |
| **M1-B1 Decision** | **REJECTED** for general runtime | **SELECTED FOR BUNDLE SPECIFICATION (`active_for_research = false`)** paired with **strict outer-fold OOF routing for enrolled APSAA subjects (`ADV_APSAA_*`)** pending M1-B2 parity + synthetic/external benchmark | **DEFERRED** until post-M1-F / `Phase 6C` external cohort governance |

### Explicit Blocker Recorded
- Even with paired Strategy B (`paired_4fold_calibrated_prob_mean`), **the bundle remains non-active (`active_for_research = false`, `runtime_inference_enabled = false`)** until M1-B2:
  1. Reproduces frozen APSAA OOF predictions (`phase6b/P6B_Hardened6B_DualPath_PlattCal/oof_predictions.npz`) cleanly under `strict_outer_fold_oof_routing_only` (`N=31`),
  2. Verifies calibrated ensemble stability & abstention invariants across degraded/synthetic benchmark scenarios without claiming OOF parity as external clinical proof, and
  3. Reconciles fixed per-regime consensus hysteresis settings cleanly (notice in `hyst_platt_maxf1.json`, `fold_0` used `(1, 0.45, 0.30, 0, 10.0)`, `fold_1`/`fold_2` used `(1, 0.40, 0.25, 0, 10.0)`, and `fold_3` used `(1, 0.50, 0.35, 5, 10.0)`).
