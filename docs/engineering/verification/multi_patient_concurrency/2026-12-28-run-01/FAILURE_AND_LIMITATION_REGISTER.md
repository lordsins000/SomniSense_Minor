# Failure and Limitation Register

| ID | Severity | Finding | Effect | Disposition |
|---|---|---|---|---|
| F-01 | High | T1 `POST /api/v1/sessions/{sessionId}/quality-check` returned HTTP 500 `INTERNAL_ERROR`. | No quality assessment persisted and no inference run was created; baseline failed before queue/GPU execution. | No retry; captured response and GET verification. |
| F-02 | Blocking gate | T1 did not pass its quality/inference gate. | T2 and T3 were not run. | Correctly stopped progression. Multi-patient concurrency remains unqualified. |
| F-03 | Evidence limitation | Backend logs did not show a diagnostic for the quality-check 500. | Root cause is unknown from retained runtime evidence. | Investigate in a new authorized smoke run. |
| F-04 | Runtime-script issue | `status-local.ps1`/`stop-local.ps1` parsed a UTC `DateTime` after string conversion as local time, reporting a 5.5-hour PID-start mismatch. | First guarded stop aborted without stopping/removing anything. | Exact task PIDs/names/command-line fragments were independently matched; existing ownership/graceful-stop helper was called with corrected in-memory time representation. No source or state file was changed. |
| F-05 | Not measured | No inference requests were dispatched. | Queue wait, execution latency, throughput, GPU concurrency, result association and duplicate-run behaviour were not exercised. | Metrics remain null/not applicable. |

No cross-patient data leak or overlapping inference was observed; neither was exercised by a completed inference run. Valid `ABSTAINED_FULL` was not observed and is not a software failure in this report.
