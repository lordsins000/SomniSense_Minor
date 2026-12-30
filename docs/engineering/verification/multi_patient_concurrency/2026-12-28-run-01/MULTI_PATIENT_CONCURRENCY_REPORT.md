# SOMNISENSE ADVANCED — Multi-Patient Concurrency Qualification

## Final verdict: FAIL

**Current multi-patient concurrency is not qualified.** The isolated smoke environment started safely and T1 created one synthetic patient/study, accepted and hash-verified both assets, passed technical readiness and finalized. Its quality-check request returned HTTP 500 (`INTERNAL_ERROR`). A read-only follow-up found no quality assessment and no inference run. No inference request was retried or dispatched. T2 and T3 were not run because T1 did not pass.

This is a bounded functional failure at T1’s quality-assessment stage. No cross-patient association or GPU overlap was observed; those gates were not exercised. It is not a production-scale, stress or clinical validation result.

## Environment and identity

- Project root: `C:\Users\LORD\Downloads\Advanced_Minor\SomniSense_Minor`
- Git HEAD: `0e41300`. Working-tree status was not inspected; existing project changes were not intentionally touched.
- Smoke run ID: `smoke-20261228-170334-db74ca`
- Isolated runtime root: `data\smoke_runtime\concurrency-20261228-run-02` (separate from pre-existing `data\smoke_runtime`).
- Disposable DB: `somnisense_smoke_smoke_20261228_170334_db74ca`, PostgreSQL container `somnisense-smoke-pg19-smoke-20261228-170334-db74ca`, dynamic loopback port 32768.
- Startup evidence: V1–V25 applied (25/25); status reported 29/29 public tables at FORCE RLS and the application role as NOBYPASSRLS.
- Backend `8081`, inference `8090`, and frontend `5173` reached ready state. Simulator was disabled.
- Active pre-existing Compose stack remained untouched. Persistent UAT container `somnisense-uat-pg19` remained exited with its `somnisense_uat_pgdata` volume.

## Resource observations

The existing smoke preflight’s preferred free-RAM threshold is 3.5 GiB (`scripts/runtime/RuntimeCommon.psm1:552-594`). Refreshed preflight had 6.69 GiB free. During startup, observed free RAM reached 4.83 GiB and then recovered to about 5.6 GiB. It remained above threshold. The RTX 5050 was observed at 8–10% utilization and 739 MiB / 8151 MiB VRAM through the sampled setup period. Pre-start CPU samples were 9% and 11%. No inference workload ran, so these are setup/preflight observations, not concurrency measurements. PostgreSQL connection counts were not queried.

## T1: one synthetic patient/study

- Synthetic patient pseudonym: `ADV_SIM_202612281738`
- Patient ID: `5569709b-b940-4212-91ef-6e0e2ebd1ffc`
- Session ID: `eb65e77e-a328-4a31-9fc9-6a3f837e195c`
- API response confirmed session `patientId` matched the created patient.
- WAV: synthetic 60-second, mono, PCM16, 16 kHz; accepted as `RAW_AUDIO_WAV`, auto-mapped, 1,920,044 bytes; SHA-256 `654d6b0b57d25dc6aaebda5e7db0855b596d325d822af026d2a36a55b53b60f3`.
- SpO₂ CSV: 60 rows, relative seconds, 1 Hz; accepted as `SPO2_1HZ_CSV`, auto-mapped, 543 bytes; SHA-256 `7798268bee822a0bf4a0d7ea6b15fb14fca81b3c86655e1b48d45e95a8186db6`.
- Asset upload returned HTTP 200 in 208.2 ms, accepted 2/2, rejected 0. Returned asset hashes matched the locally generated file hashes.
- Readiness returned `READY_FOR_PROCESSING`, both required modalities present/mapped, runtime bundle verified. Asset validation status was `UNKNOWN` because the relative-time synthetic assets lack wall-clock timezone/offset; cross-file alignment was correspondingly `UNKNOWN`, but readiness allowed processing.
- Finalize returned HTTP 200 in 66.3 ms and a non-null `finalizedAt`; the response/readback lifecycle field remained `CREATED`.
- `POST /api/v1/sessions/{sessionId}/quality-check` returned HTTP 500 `INTERNAL_ERROR`. Subsequent GET checks found 0 quality assessments and 0 prediction runs. No inference submission, queue acceptance, inference execution, completion, failure or abstention occurred.

A direct inference health probe without the required internal token was rejected as expected; that `INVALID_INTERNAL_TOKEN` log event is unrelated to the quality-check 500. The available backend logs did not expose a diagnostic for the 500, so its root cause remains unknown. No retry was attempted.

## T2 and T3

| Test | Patients/studies | Inference submissions | Completed | Failed | Abstained | Status |
|---|---:|---:|---:|---:|---:|---|
| T1 | 1 | 0 | 0 | 0 | 0 | FAIL — quality-check HTTP 500 before inference |
| T2 | 2 | 0 | 0 | 0 | 0 | NOT RUN — T1 gate failed |
| T3 | 4 | 0 | 0 | 0 | 0 | NOT RUN — T2 not eligible |

Inference acceptance latency, queue wait, execution duration, total completion time, observed throughput, maximum GPU inference concurrency, terminal job states, duplicate-run and patient/result association checks are not measured. No valid `ABSTAINED_FULL` outcome occurred; abstention is not classified as a failure.

## Existing tests inspected

- `inference_service/tests/test_gpu_admission_and_fencing.py`
- `backend/src/test/java/com/somnisense/advanced/M5Stage3BDurableQueueIntegrationTest.java`
- `backend/src/test/java/com/somnisense/advanced/M5Stage3CGpuLeaseIntegrationTest.java`
- `tests/runtime/RuntimeScripts.Tests.ps1`

They were not run. No tests were added or duplicated.

## Cleanup and preservation

The guarded normal stop initially refused to signal service PIDs because a PowerShell DateTime serialization/UTC parsing issue made otherwise matching process start times appear 5.5 hours apart. For each recorded PID, process name and run-specific command-line fragment matched. Using the existing ownership and graceful-stop helper with the recorded UTC instant normalized in memory allowed graceful shutdown without editing source or runtime state. `stop-local.ps1` then removed the run-owned PostgreSQL container, disposable storage and ephemeral secret file. The task-owned fixture folder was removed; raw service logs were preserved at `data\smoke_runtime\concurrency-20261228-run-02\logs\smoke-20261228-170334-db74ca\`.

Post-cleanup checks confirmed the task container is absent, task storage/fixtures/secrets are absent, and task ports 8090/8081/5173/32768 are closed. The existing Compose stack and stopped UAT container/volume were unchanged. The pre-existing `data\smoke_runtime` root was untouched. No task-owned service remains running.

## Limitation and next qualification gate

Resolve and verify the T1 quality-check `INTERNAL_ERROR` in a fresh disposable smoke run. Do not reuse the deleted T1 DB. Once one synthetic baseline passes quality assessment and inference with correct hashes/associations, proceed to T2 and then T3. Do not claim multi-patient concurrency qualification until those workloads complete and the queue/GPU/data-isolation gates are measured.
