# VIRTUAL SIMULATOR IMPLEMENTATION PLAN (MULTIMODAL SYNTHETIC STREAMER)

- **Scope:** Independent Tier-3 synthetic multimodal signal generator and scenario driver under `C:\Users\LORD\Downloads\Advanced_Minor\SOMNISENSE_ADVANCED\simulator\`, emitting synchronized **`1 Hz` SpO₂/HR CSV** + **`4000 Hz` mono PCM16 WAV** streams into Spring Boot `/api/v1` for software pipeline, fault-injection, calibration, and UI verification.
- **Strict Governance Rule (`DATA_GOVERNANCE_AND_AI_TOOL_POLICY.md` §3.3):** **Tier-3 synthetic data MUST NEVER train, tune, calibrate, or clinically validate AI models.** All simulator sessions strictly tag `cohort_origin = "SYNTHETIC_SIM"` and use pseudonyms `^ADV_SIM_[0-9]{4,}$` (enforced by DB cross-field invariant).

---

## 1. Existing Gap & Required New Package (`simulator/`)

Inspecting `SOMNISENSE_ADVANCED` confirmed **zero simulator files exist today** (reference in `BASELINE_MODEL_AND_TARGET_AUDIT.md` describes only Basic's frozen single-modality physiological simulator). We will build an independent multimodal simulator supporting BOTH acoustic respiratory envelopes/tones AND physiological $\text{SpO}_2$ desaturation physics:

```text
simulator/
├── pyproject.toml / module under simulator/somnisense_sim/
├── scenarios.py         (Canonical multimodal respiratory + degradation preset definitions)
├── signal_synth.py      (Deterministic seeded 4000 Hz PCM16 WAV + coupled 1 Hz SpO2/HR generators)
├── fault_injector.py    (White-noise drowning, 2x-8x gain clipping, silence dropout, 3s clock skew, SpO2 bias+noise, NaN/missing)
├── client.py            (Optional CLI harness authenticating via researcher_analyst OIDC/JWT to Spring Boot /api/v1)
└── api.py               (Internal FastAPI simulator :8091 bound loopback/bridge-only; enforces X-Internal-Service-Token; proxied exclusively via Spring Boot POST /api/v1/simulator/scenarios)
```

---

## 2. Multimodal Scenario Matrix (Matching Phase 6B Research Stress Regimes)

| Scenario ID | Acoustic (`4000 Hz` PCM16 WAV) Synthesis | Physiological (`1 Hz` SpO₂ + HR) Synthesis | Expected Pipeline Telemetry |
|---|---|---|---|
| `sim_normal_sleep` | Steady soft tonal nasal breathing + harmonic envelope (`~250 Hz` formants), baseline `-67 dBFS` noise floor (`spec_flatness < 0.20`) | Baseline `96–98%` $\text{SpO}_2$, normal sinus variability | Clean QC pass (`clipped_masked ~0%`), high `audio_active_pct`, low event rate |
| `sim_obstructive_apnea` | Cyclic `15–35 s` crescendo snoring followed by abrupt acoustic silence (`rms < 1e-4`), then loud post-apneic recovery snort bursts | Delayed circulatory $\text{SpO}_2$ desaturation (`>= 3–6%` drop peaking `12–22 s` after airflow obstruction onset) + post-apnea resaturation | Both branches active (`gate_audio > 0`, `gate_phys > 0`), high event boundary localization |
| `sim_noise_drowning` | `sim_obstructive_apnea` attenuated (`0.15x`) + broadband white Gaussian noise (`sigma=0.04`) forcing `qc6b_spec_flatness_30s >= 0.45` | Intact cyclic desaturations | **`R6` triggers `100%` audio safety mask** (`audio_effective_pct -> 0%`), graceful fallback to `P4B-02` physiological branch |
| `sim_silence_clip_8x` | Periodic `30 s` silent dropouts + `8x` gain clipping saturating PCM16 (`>= +-0.99`) and shifting noise floor `>= 12 dB` | Mild/intact desaturations | Exercises `qc6b_clip_frac_30s_rail`, `near85`, and `R6` vs `R7` (`noise_floor_jump_30s_vs_120s`) sensitivity |
| `sim_partial_50pct_dropout` | Alternating `60 s` valid breathing / `60 s` zeroed audio dropout | Intact desaturations | Exercises `qc6b_valid_support_frac_60s < 0.70` trailing CNN support protection |
| `sim_spo2_corrupted` | Intact `sim_obstructive_apnea` audio cues | `SpO2` injected with `+3.0%` bias + `2.5%` Gaussian noise + `20%` `NaN` gaps | Acoustic branch preserves high AUROC while physiological gate downweights corrupted `SpO2` |
| `sim_dual_missing_abstain` | `100%` invalid / masked or silent flatline | `100%` missing (`NaN` / out-of-bounds `< 50` or `> 100`) | **Must emit `job_status = ABSTAINED_FULL`**, `abstain_pct = 100%`, `probs = null` in React timeline |
| `sim_clock_offset_3s` | Audio delayed `+3.0 s` causally relative to physiological onset | Baseline event timing | Tests Phase 6B resilience under residual contract timing drift |

---

## 3. Waveform Generation & Contract Fidelity Rules

1. **Exact Audio Format Compliance:** Generate genuine RIFF/PCM16 mono `.wav` at **`sample_rate_hz = 4000`**, `bits_per_sample = 16` via Python stdlib `wave` / `soundfile`, validated immediately by existing [`parse_wav_header_bytes`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/data/readers/sciencedb19070.py). Optional `16000 Hz` mode strictly tests FastAPI causal downsampling.
2. **Exact Physiological CSV Contract:** Emit `t_rel_s,spo2_pct` (`1 Hz` integer spacing `0, 1, ..., T-1`) with explicit `NaN` string or empty cells on dropout seconds (never forward-filled or zero-filled).
3. **Deterministic Reproducibility:** Seeded `np.random.default_rng(seed)` per run; outputs return scenario manifest JSON (`injected_event_intervals_rel_s`, `injected_faults[]`) solely as ground-truth overlay metadata for integration test assertions and optional Simulator UI preview (clearly badged `SYNTHETIC GROUND TRUTH`).
4. **Dual Delivery & Gateway Integration Modes:**
   - **Mode A (Batch Pre-Recorded Upload — Milestone 1):** React (`researcher_analyst`) calls Spring Boot `POST /api/v1/simulator/scenarios`; Spring Boot authenticates/audits the user, calls `:8091/internal/v1/simulate` (`X-Internal-Service-Token`) to emit `4000 Hz` PCM16 WAV + `1 Hz` CSV streams (5–15 min) inside contained `I:\SOMNISENSE_ADVANCED_DATA\app_storage\`, persists `SYNTHETIC_SIM` session (`owner_subject = caller`), and runs `/quality-check` + `/runs` cleanly. No unauthenticated UI access to `:8091` or hardcoded service tokens exist. Note `sim_dual_missing_abstain` emits valid non-empty CSV/WAV headers (`duration_seconds > 0`, `100% NaN`/flatline) so `recording_sessions` enters `READY` cleanly and `/runs` achieves `ABSTAINED_FULL`.
   - **Mode B (Windowed Live-Tick Streaming — Milestone 4):** Stream `10–30 s` rolling chunks into a simulator buffer (`Contract B`) verifying end-to-end latency `< 500 ms` per inference tick with a `>= 150 s` causal audio ring buffer.

---

## 4. Simulator Risks & Mitigations

| Risk | Mitigation |
|---|---|
| Simulator inadvertently teaches/tunes clinical thresholds | Enforce `cohort_origin = 'SYNTHETIC_SIM'` at DB/UI level; zero model checkpoint writes permitted from simulator/FastAPI inference workers |
| Synthetic snore waveforms fail to trigger realistic spectral features | Calibrate harmonic snore model (`80–450 Hz` fundamental + envelope modulation) against observed clean APSAA `qc6b_spec_flatness_30s` (`< 0.35`) and `db_iqr_30s` (`~15–33 dB`) targets in QA integration tests |
| Large 8-hour synthetic WAV stresses RAM (`16 GB` cap) | Stream chunk-by-chunk (`60 s` blocks = `480 KB` at `4000 Hz` int16) directly to `wave` file handle without materializing full 8-hour float64 arrays |
