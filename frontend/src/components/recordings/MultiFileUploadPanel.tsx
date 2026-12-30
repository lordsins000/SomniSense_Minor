import { useRef, useState } from 'react';
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  FileUp,
  Info,
  RotateCcw,
  ShieldCheck,
  Trash2,
  UploadCloud,
} from 'lucide-react';
import { useMultiFileUploadMutation, useStudyAssetVersionsQuery } from '@/hooks/useStudyAssets';
import {
  inspectRecordingFile,
  MODEL_ROLE_LABEL,
  STREAM_KIND_PLAIN_LABEL,
  type ClientFileInspection,
} from '@/lib/recordings/fileInspector';
import { formatByteSize } from '@/lib/recordings/validation';
import type { FileUploadItemResult } from '@/types/api/p2';
import { Badge, Button, Card, CardContent, CardDescription, CardHeader, CardTitle } from '@/components/ui';

interface MultiFileUploadPanelProps {
  sessionId: string;
  canModify: boolean;
  onNeedsMapping?: () => void;
}

interface QueuedFileEntry {
  key: string;
  file: File;
  inspection: ClientFileInspection | null;
  inspecting: boolean;
}

interface VerifiedUploadResult extends FileUploadItemResult {
  persistedConfirmed: boolean;
  entryKey?: string;
}

function generateBatchIdempotencyKey(): string {
  if (typeof globalThis.crypto?.randomUUID === 'function') {
    return `batch-${globalThis.crypto.randomUUID()}`;
  }
  const bytes = new Uint8Array(16);
  globalThis.crypto.getRandomValues(bytes);
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
  return `batch-${hex}`;
}

function severityBadgeVariant(sev: ClientFileInspection['severity']): 'success' | 'warning' | 'danger' {
  if (sev === 'PASS') return 'success';
  if (sev === 'WARNING') return 'warning';
  return 'danger';
}

function MetadataChips({ info }: { info: ClientFileInspection }) {
  const chips: string[] = [formatByteSize(info.byteSize)];
  if (info.detectedFormat === 'WAV_PCM16' || info.detectedFormat === 'WAV_OTHER') {
    if (info.sampleRateHz) chips.push(`${info.sampleRateHz.toLocaleString()} Hz`);
    if (info.channels) chips.push(info.channels === 1 ? 'Mono (1 ch)' : `${info.channels} ch`);
    if (info.bitsPerSample) chips.push(`${info.bitsPerSample}-bit`);
    if (info.durationSeconds !== undefined) chips.push(`${info.durationSeconds.toFixed(1)} s`);
  } else if (info.detectedFormat === 'CSV') {
    if (info.delimiter) chips.push(info.delimiter);
    if (info.headers) chips.push(`${info.headers.length} cols`);
    if (info.dataRowCount !== undefined) chips.push(`${info.dataRowCount.toLocaleString()} rows`);
    if (info.rejectedRowCount && info.rejectedRowCount > 0) chips.push(`${info.rejectedRowCount} rejected rows`);
    if (info.detectedUnit) chips.push(`unit: ${info.detectedUnit}`);
    if (info.timestampFormat && info.timestampFormat !== 'UNKNOWN') chips.push(`time: ${info.timestampFormat}`);
    if (info.estimatedHz !== undefined) chips.push(`~${info.estimatedHz.toFixed(2)} Hz`);
    if (info.valueMin !== undefined && info.valueMax !== undefined) {
      chips.push(`range: ${info.valueMin.toFixed(1)}–${info.valueMax.toFixed(1)}`);
    }
  } else if (info.detectedFormat === 'JSON') {
    if (info.jsonRootType) chips.push(`JSON ${info.jsonRootType}`);
    if (info.eventCount !== undefined) chips.push(`${info.eventCount} event(s)`);
    chips.push(info.hasRelativeTimestamps ? 'relative timestamps found' : 'no relative timestamps');
  }

  return (
    <div className="mt-1.5 flex flex-wrap gap-1.5">
      {chips.map((c) => (
        <span
          key={c}
          className="rounded bg-subtle px-1.5 py-0.5 font-mono text-[10px] text-ink-secondary tabular-nums"
        >
          {c}
        </span>
      ))}
    </div>
  );
}

export function MultiFileUploadPanel({
  sessionId,
  canModify,
  onNeedsMapping,
}: MultiFileUploadPanelProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  const queueRef = useRef<QueuedFileEntry[]>([]);
  const submittedCountRef = useRef(0);
  const [queue, setQueue] = useState<QueuedFileEntry[]>([]);
  const [batchIdempotencyKey, setBatchIdempotencyKey] = useState<string | null>(null);
  const [isDragging, setIsDragging] = useState(false);
  const [overallPercent, setOverallPercent] = useState<number | null>(null);
  const [results, setResults] = useState<VerifiedUploadResult[]>([]);
  const [queueNotice, setQueueNotice] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [verifyWarning, setVerifyWarning] = useState<string | null>(null);

  const uploadMutation = useMultiFileUploadMutation(sessionId);
  const versionsQuery = useStudyAssetVersionsQuery(sessionId, canModify);

  if (!canModify) {
    return null;
  }

  function commitQueue(next: QueuedFileEntry[]) {
    queueRef.current = next;
    setQueue(next);
  }

  async function addFiles(fileList: FileList | null) {
    if (!fileList || fileList.length === 0 || uploadMutation.isPending) return;
    // Compute additions purely outside setQueue updater so React StrictMode never double-fires inspections.
    const incoming = Array.from(fileList);
    const seen = new Set(queueRef.current.map((e) => e.key));
    const next = [...queueRef.current];
    const additions: QueuedFileEntry[] = [];
    let truncated = false;

    for (const f of incoming) {
      const key = `${f.name}:${f.size}:${f.lastModified}`;
      if (!seen.has(key)) {
        seen.add(key);
        if (next.length < 16) {
          const entry: QueuedFileEntry = { key, file: f, inspection: null, inspecting: true };
          next.push(entry);
          additions.push(entry);
        } else {
          truncated = true;
        }
      }
    }
    if (additions.length === 0) {
      if (truncated) {
        setQueueNotice('Maximum 16 files per batch; additional selected files were not queued.');
      }
      return;
    }

    commitQueue(next);
    setBatchIdempotencyKey(generateBatchIdempotencyKey());
    setQueueNotice(truncated ? 'Maximum 16 files per batch; additional selected files were not queued.' : null);

    // Inspect each newly added file read-only without blocking UI or leaving queue stuck on error
    for (const entry of additions) {
      let inspection: ClientFileInspection;
      try {
        inspection = await inspectRecordingFile(entry.file);
      } catch (err) {
        inspection = {
          fileName: entry.file.name,
          byteSize: entry.file.size,
          mimeType: entry.file.type || '(none)',
          detectedFormat: 'UNKNOWN',
          detectedStreamKind: null,
          modelRole: 'UNSUPPORTED',
          severity: 'ERROR',
          canUpload: false,
          finalizeCompatible: false,
          issues: [
            {
              code: 'CLIENT_INSPECT_ERROR',
              severity: 'ERROR',
              message: `Could not inspect file locally: ${err instanceof Error ? err.message : 'unexpected error'}.`,
              remediation: 'Check that the file is readable and not deeply malformed, then re-select it.',
            },
          ],
        };
      }
      const updated = queueRef.current.map((item) =>
        item.key === entry.key ? { ...item, inspection, inspecting: false } : item,
      );
      commitQueue(updated);
    }
  }

  function removeEntry(key: string) {
    if (uploadMutation.isPending) return;
    const next = queueRef.current.filter((q) => q.key !== key);
    commitQueue(next);
    setBatchIdempotencyKey(next.length > 0 ? generateBatchIdempotencyKey() : null);
  }

  function clearQueue() {
    if (uploadMutation.isPending) return;
    commitQueue([]);
    setBatchIdempotencyKey(null);
    setQueueNotice(null);
    setErrorMsg(null);
    setVerifyWarning(null);
  }

  const anyInspecting = queue.some((q) => q.inspecting);
  const uploadableEntries = queue.filter((q) => q.inspection?.canUpload === true);
  const blockedEntries = queue.filter((q) => q.inspection !== null && !q.inspection.canUpload);

  async function reconcilePersistence(rawResults: VerifiedUploadResult[], submittedCount: number) {
    const refreshed = await versionsQuery.refetch();
    if (refreshed.isError) {
      setVerifyWarning(
        'Upload finished, but refreshing the server asset list failed. Click Retry Refresh to confirm persistence.',
      );
      setResults(rawResults);
      return;
    }
    const persistedList = Array.isArray(refreshed.data) ? refreshed.data : [];
    const persistedIds = new Set(
      persistedList.map((a) => `${a.assetVersionId}:${a.sha256Hex.toLowerCase()}`),
    );
    const verifiedResults = rawResults.map((item) => {
      const av = item.assetVersion;
      const confirmed =
        av !== null &&
        persistedIds.has(`${av.assetVersionId}:${av.sha256Hex.toLowerCase()}`);
      return { ...item, persistedConfirmed: confirmed };
    });

    setVerifyWarning(null);
    setResults(verifiedResults);

    // Match results 1:1 by entryKey (handles backend-sanitized filenames & duplicate names cleanly).
    const confirmedKeys = new Set<string>();
    let allSucceededAndConfirmed = verifiedResults.length === submittedCount;
    for (const r of verifiedResults) {
      const ok =
        (r.status === 'ACCEPTED' || r.status === 'DUPLICATE_REPLAY' || r.status === 'NEEDS_MAPPING') &&
        r.persistedConfirmed;
      if (ok && r.entryKey) {
        confirmedKeys.add(r.entryKey);
      } else {
        allSucceededAndConfirmed = false;
      }
    }

    if (confirmedKeys.size > 0) {
      commitQueue(queueRef.current.filter((e) => !confirmedKeys.has(e.key)));
    }
    // Partial-batch safety: if ANY entry succeeded and was removed from the queue, the remaining
    // subset shifts indices (0..k). Clear/regenerate the batch key so retrying never collides with
    // oldKey:0 on the server (409 IDEMPOTENCY_KEY_PAYLOAD_MISMATCH).
    if (allSucceededAndConfirmed) {
      setBatchIdempotencyKey(null);
    } else if (confirmedKeys.size > 0) {
      setBatchIdempotencyKey(generateBatchIdempotencyKey());
    }
  }

  async function handleUpload() {
    if (uploadableEntries.length === 0 || uploadMutation.isPending || anyInspecting) return;
    const submittedEntries = [...uploadableEntries];
    setErrorMsg(null);
    setVerifyWarning(null);
    setOverallPercent(0);
    setResults([]);
    const idemKey = batchIdempotencyKey ?? generateBatchIdempotencyKey();
    if (!batchIdempotencyKey) {
      setBatchIdempotencyKey(idemKey);
    }

    try {
      const resp = await uploadMutation.mutateAsync({
        files: submittedEntries.map((e) => e.file),
        idempotencyKey: idemKey,
        onProgress: (ev) => {
          if (ev.percent !== null) setOverallPercent(ev.percent);
        },
      });

      const taggedResults: VerifiedUploadResult[] = resp.results.map((item, idx) => ({
        ...item,
        persistedConfirmed: false,
        entryKey: submittedEntries[idx]?.key,
      }));
      submittedCountRef.current = submittedEntries.length;
      setOverallPercent(100);
      await reconcilePersistence(taggedResults, submittedEntries.length);

      if (resp.needsMappingCount > 0 && onNeedsMapping) {
        onNeedsMapping();
      }
    } catch (err) {
      setOverallPercent(null);
      setErrorMsg(
        err instanceof Error
          ? `${err.message} Your queued files and retry key were kept safe.`
          : 'Upload failed. Your queued files and retry key were kept safe so you can retry safely.',
      );
    }
  }

  return (
    <Card id="study-upload-panel">
      <CardHeader>
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base">
              <UploadCloud className="size-4 text-accent" aria-hidden="true" />
              <span>Upload Study Recordings</span>
            </CardTitle>
            <CardDescription>
              Select or drag original WAV, CSV, or JSON files. We inspect headers, sample rates, timestamps, and units locally first — never altering your original data.
            </CardDescription>
          </div>
          <Badge variant="info" icon={<ShieldCheck className="size-3" />}>
            SHA-256 Verified
          </Badge>
        </div>

        {/* Truthful P6B model input contract summary */}
        <div className="mt-3 grid gap-2 pt-2 text-[11px] sm:grid-cols-2 lg:grid-cols-4">
          <div className="rounded-md border border-status-success-border/60 bg-status-success-bg/50 px-2.5 py-1.5 text-status-success-fg">
            <strong className="block">Audio (.wav)</strong>
            <span>Required for P6B · PCM16, 4–48 kHz</span>
          </div>
          <div className="rounded-md border border-status-success-border/60 bg-status-success-bg/50 px-2.5 py-1.5 text-status-success-fg">
            <strong className="block">SpO₂ (.csv)</strong>
            <span>Required for P6B · ~1 Hz, %</span>
          </div>
          <div className="rounded-md border border-border bg-subtle px-2.5 py-1.5 text-ink-secondary">
            <strong className="block">Heart Rate (.csv)</strong>
            <span>Stored only · not used by P6B</span>
          </div>
          <div className="rounded-md border border-border bg-subtle px-2.5 py-1.5 text-ink-secondary">
            <strong className="block">Annotations (.json)</strong>
            <span>Optional context · not used by P6B</span>
          </div>
        </div>
      </CardHeader>

      <CardContent className="space-y-4">
        <div
          role="region"
          aria-label="Recording dropzone"
          onDragOver={(e) => {
            e.preventDefault();
            if (!uploadMutation.isPending) setIsDragging(true);
          }}
          onDragLeave={() => setIsDragging(false)}
          onDrop={(e) => {
            e.preventDefault();
            setIsDragging(false);
            if (!uploadMutation.isPending) void addFiles(e.dataTransfer.files);
          }}
          className={`flex flex-col items-center justify-center rounded-xl border-2 border-dashed px-4 py-7 text-center transition-colors ${
            isDragging ? 'border-accent bg-accent-soft' : 'border-border-strong bg-subtle/70'
          }`}
        >
          <div className="mb-2.5 flex size-10 items-center justify-center rounded-full bg-panel text-accent shadow-xs">
            <FileUp className="size-5" aria-hidden="true" />
          </div>
          <p className="text-sm font-medium text-ink">Drag and drop recording files here</p>
          <p className="mt-1 text-xs text-ink-muted">
            Up to 16 files per batch · PCM16 WAV, UTF-8 physiological CSV, or JSON annotations
          </p>
          <input
            ref={inputRef}
            type="file"
            multiple
            disabled={uploadMutation.isPending}
            accept=".wav,.csv,.json,audio/wav,text/csv,application/json"
            onChange={(e) => {
              void addFiles(e.target.files);
              e.target.value = '';
            }}
            className="sr-only"
            aria-label="Choose recording files"
          />
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="mt-4"
            disabled={uploadMutation.isPending}
            onClick={() => inputRef.current?.click()}
          >
            Browse Files
          </Button>
        </div>

        {queue.length > 0 && (
          <div className="space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2 text-xs font-medium text-ink-secondary">
              <span>
                {queue.length} file(s) staged · {uploadableEntries.length} ready to upload
                {blockedEntries.length > 0 ? ` · ${blockedEntries.length} blocked` : ''}
              </span>
              <button
                type="button"
                disabled={uploadMutation.isPending}
                onClick={clearQueue}
                className="text-ink-muted hover:text-ink disabled:opacity-50"
              >
                Clear Queue
              </button>
            </div>

            <ul className="space-y-2.5" aria-label="Queued files preview">
              {queue.map((entry) => {
                const info = entry.inspection;
                return (
                  <li
                    key={entry.key}
                    className="rounded-lg border border-border bg-panel p-3.5 text-xs shadow-xs"
                  >
                    <div className="flex items-start justify-between gap-3">
                      <div className="min-w-0 flex-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="truncate text-sm font-semibold text-ink">{entry.file.name}</span>
                          {entry.inspecting ? (
                            <Badge variant="neutral">Inspecting…</Badge>
                          ) : info ? (
                            <>
                              <Badge variant={severityBadgeVariant(info.severity)}>
                                {info.severity === 'PASS' ? 'Ready' : info.severity === 'WARNING' ? 'Warning' : 'Blocked'}
                              </Badge>
                              <Badge variant={info.modelRole === 'REQUIRED_P6B' ? 'info' : 'neutral'}>
                                {info.detectedStreamKind
                                  ? STREAM_KIND_PLAIN_LABEL[info.detectedStreamKind]
                                  : MODEL_ROLE_LABEL[info.modelRole]}
                              </Badge>
                              {info.modelRole !== 'UNSUPPORTED' && info.modelRole !== 'NEEDS_MAPPING' && (
                                <span className="text-[11px] text-ink-muted">
                                  {MODEL_ROLE_LABEL[info.modelRole]}
                                </span>
                              )}
                            </>
                          ) : null}
                        </div>

                        {info && <MetadataChips info={info} />}

                        {info && info.headers && info.headers.length > 0 && (
                          <p className="mt-1.5 text-[11px] text-ink-muted">
                            Columns: <code className="font-mono text-ink-secondary">{info.headers.join(', ')}</code>
                          </p>
                        )}

                        {info && info.issues.length > 0 && (
                          <ul className="mt-2 space-y-1.5">
                            {info.issues.map((issue) => (
                              <li
                                key={issue.code}
                                className={`flex items-start gap-2 rounded-md px-2.5 py-1.5 ${
                                  issue.severity === 'ERROR'
                                    ? 'bg-status-danger-bg text-status-danger-fg'
                                    : 'bg-status-warning-bg text-status-warning-fg'
                                }`}
                              >
                                {issue.severity === 'ERROR' ? (
                                  <AlertCircle className="mt-0.5 size-3.5 shrink-0" aria-hidden="true" />
                                ) : (
                                  <AlertTriangle className="mt-0.5 size-3.5 shrink-0" aria-hidden="true" />
                                )}
                                <div>
                                  <p className="font-medium">{issue.message}</p>
                                  <p className="opacity-90">How to fix: {issue.remediation}</p>
                                </div>
                              </li>
                            ))}
                          </ul>
                        )}
                      </div>

                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        disabled={uploadMutation.isPending}
                        onClick={() => removeEntry(entry.key)}
                        aria-label={`Remove ${entry.file.name}`}
                      >
                        <Trash2 className="size-3.5" />
                      </Button>
                    </div>
                  </li>
                );
              })}
            </ul>

            {overallPercent !== null && uploadMutation.isPending && (
              <div className="space-y-1" role="status" aria-live="polite">
                <div className="flex justify-between text-xs text-ink-secondary">
                  <span>Uploading &amp; verifying server persistence…</span>
                  <span className="font-mono tabular-nums">{overallPercent}%</span>
                </div>
                <div className="h-2 w-full overflow-hidden rounded-full bg-subtle">
                  <div
                    className="h-full bg-accent transition-all"
                    style={{ width: `${Math.min(100, Math.max(0, overallPercent))}%` }}
                  />
                </div>
              </div>
            )}

            <div className="flex flex-wrap items-center gap-2 pt-1">
              <Button
                type="button"
                variant="primary"
                size="sm"
                disabled={uploadableEntries.length === 0 || anyInspecting}
                loading={uploadMutation.isPending}
                leftIcon={errorMsg ? <RotateCcw className="size-3.5" /> : undefined}
                onClick={() => void handleUpload()}
              >
                {errorMsg ? 'Retry with Same Key' : `Upload ${uploadableEntries.length} Ready File(s)`}
              </Button>
              {blockedEntries.length > 0 && uploadableEntries.length > 0 && (
                <span className="text-[11px] text-ink-muted">
                  Blocked files will remain queued and will not be uploaded.
                </span>
              )}
            </div>
          </div>
        )}

        {queueNotice && (
          <div role="status" className="flex items-start gap-2 rounded-md border border-status-warning-border bg-status-warning-bg px-3 py-2 text-xs text-status-warning-fg">
            <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>{queueNotice}</span>
          </div>
        )}

        {errorMsg && (
          <div role="alert" className="flex items-start gap-2 rounded-md border border-status-danger-border bg-status-danger-bg px-3 py-2.5 text-xs text-status-danger-fg">
            <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>{errorMsg}</span>
          </div>
        )}

        {verifyWarning && (
          <div role="status" className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-status-warning-border bg-status-warning-bg px-3 py-2.5 text-xs text-status-warning-fg">
            <div className="flex items-start gap-2">
              <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
              <span>{verifyWarning}</span>
            </div>
            <Button
              type="button"
              variant="outline"
              size="sm"
              loading={versionsQuery.isFetching}
              disabled={versionsQuery.isFetching}
              onClick={() => void reconcilePersistence(results, submittedCountRef.current)}
            >
              Retry Refresh
            </Button>
          </div>
        )}

        {results.length > 0 && (
          <div className="space-y-2" aria-live="polite">
            <p className="text-xs font-semibold text-ink">Server Validation &amp; Persistence Summary</p>
            <ul className="space-y-2" aria-label="Upload validation results">
              {results.map((item, i) => {
                const av = item.assetVersion;
                return (
                  <li
                    key={item.entryKey ?? `${item.originalFilename}:${i}`}
                    className="rounded-lg border border-border bg-panel px-3.5 py-2.5 text-xs"
                  >
                    <div className="flex flex-wrap items-center gap-2">
                      {item.status === 'ACCEPTED' && item.persistedConfirmed ? (
                        <CheckCircle2 className="size-4 text-status-success-fg" aria-hidden="true" />
                      ) : item.status === 'DUPLICATE_REPLAY' && item.persistedConfirmed ? (
                        <Info className="size-4 text-status-info-fg" aria-hidden="true" />
                      ) : (
                        <AlertCircle className="size-4 text-status-warning-fg" aria-hidden="true" />
                      )}
                      <span className="font-semibold text-ink">{item.originalFilename}</span>
                      <Badge
                        variant={
                          item.status === 'ACCEPTED'
                            ? item.persistedConfirmed ? 'success' : 'warning'
                            : item.status === 'DUPLICATE_REPLAY'
                              ? item.persistedConfirmed ? 'info' : 'warning'
                              : item.status === 'NEEDS_MAPPING'
                                ? 'warning'
                                : 'danger'
                        }
                      >
                        {item.status === 'ACCEPTED' && item.persistedConfirmed
                          ? `Persisted · v${av?.versionNumber ?? '?'}`
                          : item.status.replace('_', ' ')}
                      </Badge>
                    </div>
                    <p className="mt-1 text-ink-secondary">{item.message}</p>
                    {av && (
                      <div className="mt-1.5 flex flex-wrap gap-2 font-mono text-[10px] text-ink-muted">
                        <span>{av.streamKind ? STREAM_KIND_PLAIN_LABEL[av.streamKind] : 'Unmapped'}</span>
                        <span>SHA-256: {av.sha256Hex.slice(0, 12)}…</span>
                        {av.sampleRateHz !== null && <span>{av.sampleRateHz} Hz</span>}
                        {av.durationSeconds !== null && <span>{av.durationSeconds.toFixed(1)} s</span>}
                        <span>{item.persistedConfirmed ? 'Server record verified' : 'Awaiting list refresh'}</span>
                      </div>
                    )}
                  </li>
                );
              })}
            </ul>
          </div>
        )}
      </CardContent>
    </Card>
  );
}
