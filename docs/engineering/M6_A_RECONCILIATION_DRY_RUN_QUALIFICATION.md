# M6-A Reconciliation Dry-Run Qualification

**Status:** Isolated dry-run prototype qualification completed for the tested Windows environment. This document records test evidence only. It does not implement or authorize production reconciliation, quarantine, or deletion.

## Scope and method

`ArtifactReconciliationDryRunQualificationTest` contains a test-only scanner prototype exercised against JUnit temporary directories. Each fixture is synthetic and outside the configured SOMNISENSE storage root. Reference and active-job/lease data come from an in-memory read-only provider; the harness has no JDBC client, mutation API, cleanup operation, or service integration. The existing `BlobStoragePort` and filesystem adapter were not changed.

The prototype walks without following file links, computes SHA-256 and size for regular files, compares exact logical keys with the supplied reference snapshot, and classifies rows as Referenced, Unreferenced, Missing, Ambiguous, or Unsafe. It uses the A3 proposed 7-day minimum age and 24-hour two-inventory stability interval. `.staging` and unknown namespaces remain Ambiguous. A candidate is Unreferenced only when both inventories are complete and size, modification time, and digest match.

## Qualification cases prepared

The test class has seven JUnit test methods:

1. Exact reference, absent referenced file, unknown namespace, and stable eligible candidate classification.
2. Incomplete reference snapshot fail-closed behavior and active run/lease protection of canonical and attempt artifacts.
3. Minimum age, two-inventory interval, and content-change invalidation of stability.
4. `.staging` ambiguity and symlink classification as Unsafe, when the host permits symlink creation.
5. Logical-key traversal rejection by `LocalFilesystemBlobStorageAdapter`.
6. Incomplete filesystem enumeration, no actionable partial result, repeatability, and a fresh harness instance using the prior inventory snapshot.
7. Dry-run tree snapshot comparison: directories are represented by relative paths and entry types; files by relative paths, size, modification time, and SHA-256. Entries are sorted before comparison for deterministic results. The test also verifies a single read-only mock-provider call.

## Verified execution and result

Verified Windows PowerShell Maven evidence dated December 12, 2026, covers these focused test classes:

| Test class | Passed |
|---|---:|
| `ArtifactReconciliationDryRunQualificationTest` | 7 |
| `AtomicFilesystemPromotionTest` | 3 |
| `FilesystemBlobStorageContractTest` | 5 |
| `M5Stage3BDurableQueueUnitTest` | 3 |
| **Total** | **18** |

**Result:** 18 tests passed, 0 failures, 0 errors, 0 skipped. Maven reported **BUILD SUCCESS** in **2.522 seconds**. This verifies the selected cases on that host; it does not broaden filesystem-provider, crash-durability, database consistency, or production-reconciliation guarantees.

## Evidence limits and unresolved requirements

- This is a deterministic prototype, not production reconciliation. It does not read either PostgreSQL database, exercise the authorized tenant-aware reference boundary, or prove reference snapshot isolation/completeness.
- Active-work protection is a mock set of logical run keys. Production must correlate queue state, worker leases/fencing generations, GPU lease ownership, and in-flight stage/commit operations through a consistent authorized read path.
- The prototype retains referenced files without checking their recorded digest against on-disk content. Integrity mismatch reporting and reference-to-owner validation remain required integration behavior.
- Restart repeatability passes a prior in-memory report into a new harness instance. Durable inventory manifests, authenticated report storage, audit records, and crash-resumable recovery are not implemented or qualified.
- The synthetic scanner does not prove Windows junction/reparse-point handling, concurrent scan/write races, filesystem identity stability, permission edge cases, or atomic quarantine. Filesystem root validation and production namespace interpretation need platform-specific review.
- `.staging` has no ownership marker and remains permanently ambiguous under this prototype. No deletion, quarantine, copying, metadata write, or production scan is performed.
- No production coordination mechanism exists in the current `BlobStoragePort` for preventing new references or commits during a future cleanup. As required by A3, design and approval of such coordination precedes any mutating workflow.

## Safety and recommendation

The harness is strictly dry-run and deliberately has no mutation path. Keep automated cleanup disabled. Platform-specific reparse-point and race qualification, an authorized reference/lease snapshot, audit evidence, and a cross-instance maintenance claim remain required before any production integration. No A5 work is included.
