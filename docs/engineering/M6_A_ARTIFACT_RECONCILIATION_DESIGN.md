# M6-A Artifact Reconciliation Design

**Status:** Proposed design only. Read-only inventory is the default. This document does not implement or authorize scanning, quarantine, recovery, or deletion.

**Purpose:** Define a conservative reconciliation model for filesystem artifacts that may be orphaned or inconsistent with database metadata. Preserve the filesystem adapter and `BlobStoragePort`; preserve V1–V13; do not access or migrate canonical PostgreSQL `:5434` (V12). Any future execution requires separate approval and an isolated, schema-compatible environment.

## 1. Safety invariants

1. Never delete an artifact with an active database reference or active lease/job.
2. Never automatically delete an ambiguous artifact.
3. Deletion remains disabled unless ownership, reference state, active job/lease state, age, and auditability are all verified.
4. Preserve evidence and provide a recovery path before any deletion is considered.
5. Default operation is read-only dry-run inventory. An inability to verify any condition is a stop condition, not permission to proceed.
6. Do not bypass application security/RLS with direct database manipulation. Reference checks must use an appropriately authorized, tenant-aware application/service boundary.

## 2. Inventory scope and recognized namespaces

Inventory operates only beneath the configured canonical storage root after confirming the root is accessible, stable, and not a symlink/junction. It must not follow links or traverse outside the root. Unknown names, invalid logical keys, unreadable entries, and changing files are recorded as unsafe/ambiguous and excluded from action.

| Namespace | Current purpose | Inventory treatment |
|---|---|---|
| `.staging/ingest_*.tmp` | Temporary input stream during upload/validation | Inventory metadata only. Current files have no persistent owner/heartbeat marker, so age alone cannot prove inactivity. Classify as ambiguous; never auto-delete under the current implementation. |
| `sessions/{sessionId}/streams/{assetId}_{streamKind}` | Committed raw stream assets | Compare the exact logical key to `stream_assets` references and session lifecycle. A referenced asset is retained. A file with no reference is a candidate only after all checks and grace periods. |
| `sessions/{sessionId}/runs/{runId}.npz` | Canonical inference timeline output | Compare exact key and digest to `prediction_runs.output_npz_uri` / output digest. Referenced output is retained. A path-shaped key alone does not prove ownership. |
| `sessions/{sessionId}/runs/{runId}/attempts/{attempt}_{generation}_{leaseToken}.npz` | Attempt-specific inference output before canonical promotion | Match session/run identity and execution state; check worker lease token, generation and expiry. Any active run/lease protects its attempt files. M5 reports that crash-interrupted attempts may remain here without automated GC. |
| Other paths beneath storage root | Unknown/future files | Classify as ambiguous or unsafe. Do not infer semantics or delete automatically. |

Runtime model bundles are configured under a separate bundles root and are outside this reconciliation scope. The root `.staging` directory must not be enumerated as if its contents were committed application artifacts.

## 3. Reference and active-work verification

Reference checking is exact-key based and read-only. For supported schema versions, the authorized application-side inventory query/service should resolve references from:

- `stream_assets.storage_uri` for source stream files, including owning session and lifecycle/purge metadata.
- `prediction_runs.output_npz_uri` and stored output digest for canonical run artifacts, including run status and lease fields.
- Any additional persisted blob-key columns introduced in an approved future schema, if applicable.

The inventory records the reference result and a consistent database snapshot/time. It must fail closed if tenant-scoped access is incomplete, the schema version is unsupported, the database is unavailable, or the result is inconsistent. No direct SQL/RLS bypass is permitted. V1–V13 are immutable; this design does not add a reconciliation table or migration.

An artifact is **active-protected** if any matching run is nonterminal (`QUEUED`, `LOADING_CHECKPOINTS`, `EXTRACTING_FEATURES`, `INFERRING`, `CALIBRATING`, or `POSTPROCESSING`), has a nonexpired `worker_lease_token` / `lease_expires_at`, or its key is involved in an active stage/commit operation. A current GPU lease whose owner identifies the run also protects related inference artifacts. A lease whose state cannot be verified is ambiguous and blocks action. Terminal status alone is insufficient if a current reference remains.

For source streams, any exact `stream_assets` reference protects the object regardless of session status. A purged/archived status does not itself authorize deletion; a separately approved retention transition and reference-handling policy would be needed. The current adapter cannot establish application-level ownership by itself.

## 4. Classification model

Each inventory row receives exactly one primary class:

| Class | Definition | Default action |
|---|---|---|
| **Referenced** | Exact database reference exists and its owner/digest can be read. | Retain; no cleanup action. Digest mismatch is additionally flagged as integrity failure. |
| **Unreferenced** | File exists, key belongs to a recognized namespace, complete reference search succeeded, no reference exists, ownership is independently confirmed, no active job/lease applies, and age/grace checks pass. | Report as a cleanup candidate only. This class does not itself authorize deletion. |
| **Missing** | Database reference exists but the expected file is absent or unreadable as a regular file. | Never delete or rewrite metadata automatically. Raise a repair/recovery incident and retain the reference/evidence. |
| **Ambiguous** | Ownership, reference result, active state, path semantics, age, or transaction outcome is uncertain; includes incomplete DB scans, active `.staging` possibility, orphan attempt with no matching run, and canonical object from uncertain commit outcome. | No mutation. Require investigation or supported recovery. |
| **Unsafe** | Path escapes root, link/reparse traversal, unsupported file type, invalid key, file changes during inventory, or access/permission anomaly. | Stop processing that item; emit a security/operations finding. Never open through or delete it. |

Missing DB references and orphan files must not be “repaired” by automatically inserting metadata: provenance, tenant ownership and intended content cannot be inferred safely from a filename or digest alone.

## 5. Age thresholds and grace periods

Age is a conservative eligibility filter, never proof that a file is unused. Use UTC timestamps and retain raw observed timestamps and filesystem precision. Proposed initial configuration (subject to review before implementation):

- **Minimum orphan age:** 7 days since the latest trustworthy filesystem modification/creation observation for committed artifacts and attempt files.
- **Stability interval:** the same candidate must appear with unchanged size, modification time, file identity where available, and digest across two read-only inventories at least 24 hours apart.
- **Quarantine/recovery hold:** if a future approved workflow moves an eligible orphan to quarantine, retain it for at least 30 days, preserve its original key and digest, and keep a reversible manifest before considering deletion.
- **`.staging` exception:** because current stage files have no durable owner marker or cross-process activity lease, do not automatically quarantine or delete `.staging` contents based on the 7-day threshold. Keep them ambiguous until a separately approved mechanism proves inactivity.

Thresholds must be configurable, documented in each run report, and may be increased. Decreasing them requires review. Clock skew, coarse timestamp resolution, or missing metadata makes the item ambiguous.

## 6. Dry-run report and evidence

The first and default mode produces a read-only report; it makes no filesystem or database writes. Per item record:

- Run ID, timestamp, operator/process identity, configured storage root identifier (never expose host path publicly), scan bounds and schema version.
- Logical key, namespace classification, safe relative path, size, creation/modification times, file identity where available, and observed SHA-256 when readable.
- Database reference result and owning session/run identifiers, lifecycle/job status, lease token fingerprint or redacted identifier, lease expiry, fencing generation, and read timestamp.
- Classification, reasons, age/grace eligibility, stability comparison, integrity status, and recommended next action.
- Enumeration/read errors and skipped or unsafe entries; report completeness must be explicit.

Reports must be append-only or stored in an access-controlled operational evidence location with integrity protection. Do not record internal service tokens, patient content, raw signal bytes, or absolute host paths in broadly visible logs. The current audit log is application/database oriented; it does not automatically audit arbitrary filesystem scans. A future executable workflow must define approved audit recording before any mutation.

## 7. Recovery options before deletion

Deletion is the last option and outside this design task. Before an approved cleanup workflow, recovery options should include:

1. Reverify SHA-256 and restore a missing/corrupt referenced file from a known-good backup paired with the database snapshot.
2. If a result is staged and a valid active run still owns it, allow the existing fenced worker/publication flow to complete; never promote by filename alone.
3. For an unreferenced but potentially valuable artifact, preserve a verified copy and its manifest in an approved recovery location before any quarantine action.
4. For ambiguous database/filesystem state, retain both sides and route to manual review; do not rewrite references or delete either side.
5. For missing artifacts, keep the database reference and record an incident until a verified restore or separately approved lifecycle action resolves it.

The workstation’s storage and database backup set must remain paired. Existing backup guidance states filesystem artifacts must be restored alongside the PostgreSQL dump and records that local backup copies may share one physical disk; this is not off-device disaster recovery.

## 8. Race prevention for any future mutation

A dry-run report becomes stale as soon as jobs or files change. A future mutating workflow must revalidate each candidate immediately before action and prevent new use while acting:

1. Acquire a per-artifact maintenance claim/lock recognized by all writers, or use an application-controlled transactional claim that safely blocks new references and commits. A process-local mutex is insufficient across backend instances.
2. In a short authorized database transaction, recheck exact references, active run state, worker lease token/generation/expiry, session retention state, and schema support. Abort if any reference or uncertainty exists.
3. Recheck file identity, size, timestamp and SHA-256; reject a file that changed since inventory.
4. Quarantine using a same-filesystem atomic move to a deterministic reversible key; do not delete immediately. If atomic move is unsupported, fail closed.
5. Record result and audit evidence. Release the claim only after the file state and database state are reconciled.
6. After the hold period, require a fresh dry-run and explicit approval before irreversible deletion. Do not delete if the maintenance claim, DB check, audit write, or postcondition verification fails.

The current `BlobStoragePort` has no lock, quarantine, reference-aware deletion, or durable reconciliation claim. Therefore, safe automated mutation cannot be enabled using the current port alone; its extension or coordination policy requires a separately approved design without altering this specification’s read-only default.

## 9. Restart safety, repeatability, and M5 constraints

- A dry-run scan is idempotent and repeatable: it changes no artifact, metadata, run, lease, or audit state. Repeated reports may differ as files/jobs change; diffs are evidence, not deletion authorization.
- Interrupted scans are discarded as incomplete reports and restarted read-only. Partial enumeration must never produce an actionable “unreferenced” classification.
- Future quarantine must be resumable and reversible from a durable manifest; restart must revalidate all safety conditions rather than trust a prior report.
- Preserve M5’s finding that attempt `.npz` files can remain after interrupted inference and are ignored by canonical reads. Do not claim the orphan condition is resolved.
- Preserve single inference worker, serialized GPU execution, queue leases/fencing, tenant isolation/RLS, and service authorization. Do not change V1–V13 or touch canonical `:5434` V12.
- This document specifies no cleanup execution, object store, schema migration, retention policy activation, or production readiness.

## 10. Open risks and decisions before implementation

1. Current `.staging` files lack durable ownership/activity markers; automatic cleanup must stay disabled for them.
2. Filesystem/database operations are not one transaction; some orphans may reflect crashed writes or committed moves preceding DB rollback.
3. Current adapter verifies paths and digests but does not provide cross-process locks, immutable files, fsync durability, or reference-aware deletion.
4. There is no reconciliation database API/report schema or audit mechanism for inventory today. Define the authorized application-layer read path and audit destination before implementation.
5. The canonical database remains V12 while M5 runtime qualification used isolated V13. Reconciliation execution requires an explicitly selected compatible isolated environment; it must not infer permission to migrate or query either shared database.
6. The proposed 7-day / 24-hour / 30-day thresholds are conservative starting values for review, not empirically validated retention periods or authorization to delete.

