# Phase 4B.1 Final Release Audit Report

**Date:** 2 December 2026  
**Scope:** Independent verification of locked Phase 4B experiments (`P4B-01`, `P4B-02`, `P4B-01_Matched34`, `P4B-03`, `P4B-04`, `P4B-05`)  
**Audit Manifest:** [`phase4b1_release_audit.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase4b1_release_audit.json)

---

## 1. Scientific Interpretation & Locked Reference Summary

1. **Event F1 vs. Any-Overlap Recall (`P4B-01` vs `P4A-01_CatBoost`):** `P4B-01` (`CausalCNN1D`, `SpO2+HR`) improves `Event F1@0.3` (`0.5050 -> 0.5958`), `Event F1@0.5` (`0.3648 -> 0.4300`), and cuts false alarms by `44.2%` (`15.988 -> 8.915 FA/hr`), **at the cost of lower any-overlap recall (`88.76% -> 69.68%`)** because non-desaturating hypopneas (`60.94% < 3%` drop) do not cross hysteresis onset without airflow cues.
2. **Causal `HR` Contribution (`P4B-01` vs `P4B-02`):** Adding `HR` significantly improves `1 Hz` `AUROC` (`+0.0178`), `AUPRC` (`+0.0419`), `Brier` (`-0.0059`), and `Event F1@0.3` (`+0.0391`), while modestly increasing false alarms (`8.204 -> 8.915 FA/hr`, paired `ΔFA/hr = +0.713`).
3. **`Flow_DR` PSG-Rich Ablation (`P4B-03` vs `P4B-01_Matched34`, `N = 34`):** `Flow_DR` substantially improves event detection (`Event F1@0.3`: `0.5604 -> 0.7017`, `+0.1433` paired; `AnyHit`: `71.09% -> 87.19%`), **while increasing `FA/hr` (`10.341 -> 13.849`)** relative to the matched wearable-like baseline. **`P4B-03` is strictly a PSG-rich research ablation, not a wearable-like result.**
4. **Architecture Comparison (`TCN` & `GRU` vs `1D-CNN`):** Neither `P4B-04` (`CausalTCN`, `ΔEvent-F1 = -0.0010`) nor `P4B-05` (`CausalGRU`, `ΔEvent-F1 = +0.0096`) demonstrates statistically significant Event-F1 improvement over `P4B-01` `CausalCNN1D` (all paired `95%` CIs cross zero).
5. **Historical Phase 4A & Clinical Boundaries:** No paired bootstrap comparison with historical `P4A-01_CatBoost` is claimed because its `oof_prob` vectors were not persisted (`phase4a_baseline_results.json` preserved untouched). Zero clinical or early-warning claims are permitted.

---

## 2. `task-877` Process Teardown & Wake/`N1` Metric Consistency

- **`task-877` Exit Code `1` Investigation:** [`task-877.log`](file:///C:/Users/LORD/.gemini/antigravity/brain/87027c2e-bceb-4dd7-ac0b-aee20a1c0350/.system_generated/tasks/task-877.log) (`593` bytes, `20:18:49`) printed complete metrics for both `P4B-04` and `P4B-05` and wrote both `oof_predictions.npz` artifacts and `phase4b_temporal_results.json` (`29,338` B, `20:18:49`) with zero Python tracebacks prior to process teardown. The exit code `1` occurred during Windows WDDM/CUDA context teardown; all 6 `.npz` and JSON outputs reloaded cleanly with `allow_pickle=False` in `task-892` and post-review verification (`exit code 0`).
- **Wake/`N1` False-Positive Denominator Reconciliation:** Phase 4A reported `% of 30 s negative windows` (`W`: `21.89%` [`4,747 / 21,684`, `~60.23` window-hrs]; `N1`: `43.56%` [`6,240 / 14,324`, `~39.79` window-hrs]), whereas Phase 4B reported `% of 1 Hz negative seconds` (`W`: `8.97%` [`20,684 / 230,663 s`, `64.07` hrs]; `N1`: `22.30%` [`61,148 / 274,236 s`, `76.18` hrs]). These denominators are **not identical** (`N1` has many boundary-sliver windows masked in Phase 4A) and are now explicitly separated.
