# Phase 5D — Nested Patient Split & Leakage Audit Report

**Date:** 3 December 2026  
**Cohort Scope:** `APSAA v2.0` (`N = 31` `SUPERVISED_RESPIRATORY_ELIGIBLE` pseudonyms; `ADV_APSAA_0019` excluded per alignment gate).  
**Sanitized Splits Manifest:** [`phase5d_nested_splits.json`](file:///I:/SOMNISENSE_ADVANCED_DATA/manifests/phase5d_nested_splits.json)  
**Leakage Guardrails:** `verify_nested_folds_disjoint` in [`multimodal_fusion.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/src/somnisense_advanced/models/multimodal_fusion.py) & [`test_phase5d_multimodal_fusion.py`](file:///C:/Users/LORD/Downloads/Advanced_Minor/SOMNISENSE_ADVANCED/tests/data/test_phase5d_multimodal_fusion.py)

---

## 1. Audited `4 × 4` Nested Partition Table

All `31` eligible subjects appear in **exact `1` outer held-out test fold**, and within each outer training partition `T_k`, all `23` or `24` patients appear in **exact `1` inner OOF validation fold**:

| Outer Fold | `N_train (T_k)` | `N_test (test_k)` | Inner Folds (`fit_j / val_j`) | Held-Out Outer Test Pseudonyms |
|---:|---:|---:|---|---|
| **`0`** | `23` | `8` | `17/6`, `17/6`, `17/6`, `18/5` | `ADV_APSAA_0001, 0007, 0009, 0012, 0016, 0022, 0026, 0029` |
| **`1`** | `23` | `8` | `17/6`, `17/6`, `17/6`, `18/5` | `ADV_APSAA_0002, 0008, 0010, 0014, 0018, 0023, 0027, 0031` |
| **`2`** | `24` | `7` | `18/6`, `18/6`, `18/6`, `18/6` | `ADV_APSAA_0003, 0005, 0011, 0015, 0021, 0024, 0028` |
| **`3`** | `23` | `8` | `17/6`, `17/6`, `17/6`, `18/5` | `ADV_APSAA_0004, 0006, 0013, 0017, 0020, 0025, 0030, 0032` |

---

## 2. Leakage Control Matrix

| Potential Leakage Vector | Control Applied | Verification Result |
|---|---|---|
| **In-Sample Base Audio Bias in Fusion Fit** | Inner `4`-fold patient-grouped cross-fitting trains `CausalAudioMelCNN1D` on `fit_j` (`~14` subfit + `~4` early-stop/Platt) -> predicts strictly unseen `val_j`. | **`0` in-sample audio seconds** used to train any fusion head. |
| **Phase 5B-02 Physiology Calibration Partition Mismatch** | Re-fit `P5D_Phys_Platt_Nested` slope/intercept strictly on `T_k` for each Phase 5D outer fold instead of reusing 32-patient Phase 5B-02 OOFs inside `T_k`. | **`0` outer-test exposure** in adapted physiological inputs. |
| **Scaler / Imputer / Mel Stats Leakage** | Outer mel `(mean, std)`, fusion `StandardScaler`, QC normalization, and Platt/CatBoost early stopping fitted strictly inside `T_k` (and inner `fit_j`). | Programmatic disjointness verified (`verify_nested_folds_disjoint`). |
| **Test-Set Alarm Threshold Selection** | `Max-F1`, `<= 10 FA/hr`, and `<= 5 FA/hr` hysteresis configs selected exclusively on `T_k` inner-OOF continuous `1 Hz` predictions. | Outer `test_k` evaluated **once**. |
| **Same-Patient Window Split Leakage** | Group splits operate exclusively at sorted unique patient pseudonym granularity (`StratifiedGroupKFold`). | Unit-tested in `test_nested_fold_disjointness_catches_leakage_and_passes_valid`. |
