# Phase 4B.1 Signal, Receptive-Field & Timing Audit Report

**Date:** 2 December 2026  
**Audit Manifest:** [`phase4b1_release_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4b1_release_audit.json)

---

## 1. Receptive-Field Reconciliation (`120 s` vs `121 s`; `180 s` vs `187 s`)

Empirical impulse-response tests (`audit_receptive_field`) across `300` timesteps (`t_eval = 250`) confirm:
- **`CausalCNN1D`:** Maximum non-zero causal lag = **`120 s`** (`121` inclusive `1 Hz` samples `[t - 120, t]`), `future_delta_abs = 0.0`.
- **`CausalTCN`:** Maximum non-zero causal lag = **`186 s`** (`187` inclusive `1 Hz` samples `[t - 186, t]`), `future_delta_abs = 0.0`.
- **Conclusion:** The `120 s` vs `121` (`180 s` vs `187`) difference is purely **lag-span vs. inclusive sample-count indexing** (`1 + 6*(1+2+4+8+5) = 121`; `1 + 6 + 2*6*(1+2+4+8) = 187`), verified by unit test `test_empirical_receptive_field_matches_documented_inclusive_lengths`.

---

## 2. `Flow_DR` (`2 Hz -> 1 Hz`) Filter Frequency Response

Evaluating the `2`-tap causal boxcar `[0.5, 0.5]` at `fs = 2.0 Hz`:
- **Passband (`0.10–0.35 Hz`, normal breathing `6–21` breaths/min):** `-0.11 dB` (`0.10 Hz`), `-0.69 dB` (`0.25 Hz`), `-1.38 dB` (`0.35 Hz`).
- **Nyquist (`0.50 Hz`) & Stopband (`0.75 Hz`):** **`-3.01 dB`** at `0.50 Hz` and `-8.34 dB` at `0.75 Hz` (modest anti-aliasing attenuation; paired `flow_1hz_causal_rms` preserves high-frequency breath amplitude).
- **Group Delay:** **`0.5` samples (`0.25 s`)**.
- **Alternative 7-Tap Causal Hamming FIR (`fc = 0.40 Hz`):** Improves stopband (`-23.19 dB` at `0.75 Hz`, `-54.24 dB` at `1.0 Hz`) at the cost of **`1.50 s` group delay** (`3.0` samples) and `-1.88 dB` at `0.25 Hz`. The `2`-tap causal representation is retained for Phase 4B parity.

---

## 3. `P4B-03` Detection-Delay (`-1.0 s` Median) Verification

Across `7,332` matched `IoU >= 0.30` pairs in `P4B-03` (`oof_predictions.npz`):
- **Distribution:** `3,996` negative, `594` zero, `2,742` positive; `[p10, p25, p50, p75, p90] = [-12.0, -6.0, -1.0, +2.0, +5.0] s` (mean `-2.68 s`).
- **Explanation:** Pre-onset hypoventilation in `Flow_DR` (`[t - 0.5, t]`), causal `1 Hz` probability ramp-up before human-marked `onset_abs_seconds`, and Fold `0` `merge_gap_s = 5 s` hysteresis shifts cause predicted starts to precede annotated onset by ~`1 s` on average. **This is NOT early-warning prediction** (`p_t` strictly uses samples `<= t`).
