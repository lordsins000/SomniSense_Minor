# Phase 4B.1 Release Gate Decision

**Date:** 2 December 2026  
**Verdict:** **`PHASE 4B.1 RELEASE AUDIT — PASS`**

- All `6` Phase 4B OOF `oof_predictions.npz` artifacts and `phase4b_temporal_results.json` / `phase4b_paired_comparisons.json` manifests are verified, preserved, and unchanged.
- Reproducible Windows CUDA setup (`torch==2.11.0+cu128`), inclusive receptive-field parity (`121 s` / `187 s`), `Flow_DR` filter response, `-1.0 s` delay explanation, `Wake`/`N1` denominator separation, `task-877` teardown evidence, and batch-1 streaming latency (`p95 = 2.72 ms` CPU / `1.30 ms` GPU) are all verified.
- **`P4B-01` (`CausalCNN1D`, `117,505` params)** is frozen as the authoritative causal wearable-like physiological reference for Phase 5A external dataset audits.
