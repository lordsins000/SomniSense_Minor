# Phase 4B.1 Streaming Inference Benchmark Report

**Date:** 2 December 2026  
**Hardware:** `Intel i7-14650HX` (CPU) & `NVIDIA GeForce RTX 5050 Laptop GPU` (`8,151 MiB` VRAM)  
**Benchmark Mode:** Batch-1 rolling `1 Hz` causal window (`128 s` for CNN/GRU, `192 s` for TCN; `10` warmup calls + `200` timed calls)

---

## 1. Per-Second Streaming Latency & Memory (`Batch = 1`)

| Architecture (`Device`) | Window | Warmup (`10` calls) | `p50` (`ms`) | `p95` (`ms`) | `max` (`ms`) | CPU Traced Peak (`KB`) | GPU Peak Alloc (`MB`) |
|---|---:|---:|---:|---:|---:|---:|---:|
| **`CausalCNN1D` (CPU)** | `128 s` | `13.79 ms` | **`1.587 ms`** | **`2.723 ms`** | `3.328 ms` | `6.00` | — |
| **`CausalCNN1D` (CUDA)** | `128 s` | `908.86 ms` | **`1.103 ms`** | **`1.303 ms`** | `29.919 ms` | `5.93` | `0.744` |
| **`CausalTCN` (CPU)** | `192 s` | `26.55 ms` | `2.544 ms` | `3.872 ms` | `4.176 ms` | `6.36` | — |
| **`CausalTCN` (CUDA)** | `192 s` | `94.97 ms` | `1.794 ms` | `3.012 ms` | `4.783 ms` | `6.36` | `1.360` |
| **`CausalGRU` (CPU)** | `128 s` | `72.34 ms` | `6.967 ms` | `12.471 ms` | `18.418 ms` | `6.24` | — |
| **`CausalGRU` (CUDA)** | `128 s` | `281.70 ms` | `0.466 ms` | `0.649 ms` | `1.005 ms` | `5.89` | `25.111` |

*(Full-night batch inference remains separately reported: `18.67 ms` GPU / `101.78 ms` CPU for `CausalCNN1D`; `14.33 ms` / `118.55 ms` for `CausalTCN`; `40.17 ms` / `1,449.72 ms` for `CausalGRU`.)*

**Conclusion:** All three architectures operate well below the `1,000 ms` `1 Hz` real-time budget in batch-1 streaming (`p95 <= 2.72 ms` CPU / `1.30 ms` GPU for `CausalCNN1D`).
