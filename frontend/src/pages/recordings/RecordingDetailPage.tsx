import { useState } from 'react';
import { Link, useParams } from 'react-router';
import {
  Activity,
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  ChevronDown,
  Cpu,
  Info,
  Lock,
  PlaySquare,
  RefreshCw,
  ShieldCheck,
} from 'lucide-react';
import type { SessionFinalizeResponse, StreamAssetResponse, StreamKind } from '@/types/api';
import { useFinalizeSessionMutation, useQualityAssessmentsQuery, useRunsQuery, useSessionDetailQuery } from '@/hooks';
import {
  useActiveModelRuntimeReadinessQuery,
  useStudyAssetVersionsQuery,
  useStudyReadinessQuery,
} from '@/hooks/useStudyAssets';
import { useAuth } from '@/lib/auth';
import { formatDurationSeconds, isValidUuid, STREAM_KINDS } from '@/lib/recordings';
import {
  FinalizeSessionDialog,
  ProvenanceBadge,
  ReviewerAssignmentsCard,
  StreamAssetCard,
} from '@/components/recordings';
import { MultiFileUploadPanel } from '@/components/recordings/MultiFileUploadPanel';
import { StudyReadinessPanel } from '@/components/recordings/StudyReadinessPanel';
import { AssetVersionHistoryCard } from '@/components/recordings/AssetVersionHistoryCard';
import { StudyWorkflowStepper } from '@/components/recordings/StudyWorkflowStepper';
import {
  Badge,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  ErrorState,
  LoadingState,
  StatusBadge,
} from '@/components/ui';

export function RecordingDetailPage() {
  const { sessionId } = useParams<{ sessionId: string }>();
  const { session: authSession, hasRole } = useAuth();
  const [finalizeDialogOpen, setFinalizeDialogOpen] = useState(false);
  const [finalizeResult, setFinalizeResult] = useState<SessionFinalizeResponse | null>(null);
  const [finalizeLock] = useState(() => {
    let locked = false;
    return {
      tryAcquire(): boolean {
        if (locked) return false;
        locked = true;
        return true;
      },
      release(): void {
        locked = false;
      },
    };
  });

  const validUuid = isValidUuid(sessionId);
  const detailQuery = useSessionDetailQuery(sessionId, validUuid);
  const assetVersionsQuery = useStudyAssetVersionsQuery(sessionId ?? '', validUuid);
  const readinessQuery = useStudyReadinessQuery(sessionId ?? '', validUuid);
  const runtimeQuery = useActiveModelRuntimeReadinessQuery(validUuid);
  const qcQuery = useQualityAssessmentsQuery(sessionId, validUuid);
  const runsQuery = useRunsQuery(sessionId, { enabled: validUuid });
  const finalizeMutation = useFinalizeSessionMutation();

  if (!validUuid) {
    return (
      <div className="space-y-4">
        <h1 className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
          Invalid Study Identifier
        </h1>
        <ErrorState
          title="Malformed Study UUID"
          description="The requested study identifier is not a valid UUID."
          code="INVALID_SESSION_ID"
          action={
            <Button asChild variant="outline" size="sm">
              <Link to="/recordings">
                <ArrowLeft className="size-3.5" aria-hidden="true" />
                <span>Back to Studies</span>
              </Link>
            </Button>
          }
        />
      </div>
    );
  }

  if (detailQuery.isLoading) {
    return (
      <div className="space-y-4">
        <h1 className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
          Study Workspace
        </h1>
        <LoadingState
          label="Loading study details and verifying recordings"
          description="Fetching metadata, asset versions, readiness checks, and workflow progress."
        />
      </div>
    );
  }

  if (detailQuery.isError) {
    return (
      <div className="space-y-4">
        <h1 className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
          Study Unavailable
        </h1>
        <ErrorState
          title={detailQuery.error.title}
          description={detailQuery.error.message}
          code={detailQuery.error.code}
          onRetry={() => void detailQuery.refetch()}
          action={
            <Button asChild variant="outline" size="sm">
              <Link to="/recordings">
                <ArrowLeft className="size-3.5" aria-hidden="true" />
                <span>Back to Studies</span>
              </Link>
            </Button>
          }
        />
      </div>
    );
  }

  const record = detailQuery.data;
  if (!record) return null;

  const recordStreams: readonly StreamAssetResponse[] = record.streams;
  const streamByKind = new Map<StreamKind, StreamAssetResponse>();
  for (const stream of recordStreams) {
    streamByKind.set(stream.streamKind, stream);
  }

  const assetStatusLoaded = assetVersionsQuery.isSuccess && readinessQuery.isSuccess;
  const assetVersions = Array.isArray(assetVersionsQuery.data) ? assetVersionsQuery.data : [];
  const currentVersions = assetVersions.filter((a) => a.isCurrent);
  const usesVersionedAssets = assetStatusLoaded && assetVersions.length > 0;
  const readiness = readinessQuery.data;
  const needsMappingCount =
    readiness?.pendingMappingAssets?.length ??
    currentVersions.filter((a) => a.mappingStatus === 'NEEDS_MAPPING').length;

  const isOwnerResearcher =
    hasRole('researcher_analyst') &&
    authSession !== null &&
    record.ownerSubject === authSession.subject;
  const isFinalized = record.finalizedAt !== null;
  const isArchivedOrFailed =
    record.lifecycleStatus === 'FAILED' || record.lifecycleStatus === 'ARCHIVED';
  const canIngestOrFinalize = isOwnerResearcher && !isFinalized && !isArchivedOrFailed;

  const activeFinalizeResult =
    finalizeResult !== null && finalizeResult.sessionId === record.sessionId
      ? finalizeResult
      : null;

  const hasChecksumMismatch = recordStreams.some((s) => !s.checksumVerified);
  const hasPlayableChecksumMismatch = recordStreams.some(
    (s) => (s.streamKind === 'RAW_AUDIO_WAV' || s.streamKind === 'SPO2_1HZ_CSV') && !s.checksumVerified,
  );

  // Authoritative resolution matching AuthoritativeAssetResolver.java:
  // If ANY row exists in study_asset_versions, study_asset_versions is the SOLE source of truth.
  // Fail closed when assetVersionsQuery or readinessQuery is still loading or errored.
  const hasPrimarySensorLegacy =
    streamByKind.has('RAW_AUDIO_WAV') || streamByKind.has('SPO2_1HZ_CSV');
  const hasPrimarySensorAuthoritative = !assetStatusLoaded
    ? false
    : usesVersionedAssets
      ? currentVersions.some(
          (v) =>
            (v.streamKind === 'RAW_AUDIO_WAV' || v.streamKind === 'SPO2_1HZ_CSV') &&
            (v.mappingStatus === 'AUTO_MAPPED' || v.mappingStatus === 'USER_CONFIRMED') &&
            v.validationStatus !== 'ERROR',
        )
      : hasPrimarySensorLegacy;

  const readinessAllowsSubmit = !assetStatusLoaded
    ? false
    : usesVersionedAssets
      ? Boolean(readiness?.canSubmitForProcessing)
      : hasPrimarySensorLegacy;

  const meetsFinalizePrerequisites =
    assetStatusLoaded &&
    record.syncContract === 'CONTRACT_A_RETROSPECTIVE' &&
    record.durationSeconds > 0 &&
    hasPrimarySensorAuthoritative &&
    (!usesVersionedAssets || readinessAllowsSubmit);

  const qcAssessments = Array.isArray(qcQuery.data) ? qcQuery.data : [];
  const hasQualityCheck = qcAssessments.length > 0;
  const runs = Array.isArray(runsQuery.data) ? runsQuery.data : [];
  const hasCompletedRun = runs.some((r) => r.jobStatus === 'COMPLETED' || r.jobStatus === 'ABSTAINED_FULL');
  const latestRunStatus = runs[0]?.jobStatus ?? null;
  const runtimeReady = runtimeQuery.data?.ready === true;

  const refreshAll = () => {
    void detailQuery.refetch();
    void assetVersionsQuery.refetch();
    void readinessQuery.refetch();
    void runtimeQuery.refetch();
    void qcQuery.refetch();
    void runsQuery.refetch();
  };

  const focusMappingHistory = () => {
    document.getElementById('asset-version-history')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  const handleConfirmFinalize = () => {
    if (finalizeMutation.isPending || !canIngestOrFinalize || !finalizeLock.tryAcquire()) return;
    void finalizeMutation
      .mutateAsync(record.sessionId)
      .then((res) => {
        setFinalizeResult(res);
        setFinalizeDialogOpen(false);
        refreshAll();
      })
      .catch(() => {
        // Error remains visible inside FinalizeSessionDialog
      })
      .finally(() => {
        finalizeLock.release();
      });
  };

  const focusUpload = () => {
    document.getElementById('study-upload-panel')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  return (
    <div className="ss-fade-in space-y-6">
      {/* Clean Study Header */}
      <section aria-labelledby="detail-heading" className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <Button asChild variant="ghost" size="sm">
            <Link to="/recordings">
              <ArrowLeft className="size-3.5" aria-hidden="true" />
              <span>Back to Studies</span>
            </Link>
          </Button>
          <Button
            variant="outline"
            size="sm"
            loading={detailQuery.isFetching || assetVersionsQuery.isFetching}
            onClick={refreshAll}
            leftIcon={<RefreshCw className="size-3.5" />}
          >
            Refresh
          </Button>
        </div>

        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="space-y-1.5">
            <div className="flex flex-wrap items-center gap-2">
              <ProvenanceBadge cohortOrigin={record.cohortOrigin} />
              <StatusBadge
                status={isFinalized ? 'active' : 'planned'}
                label={isFinalized ? 'Finalized (Locked)' : 'Draft / Open for Uploads'}
              />
            </div>
            <h1 id="detail-heading" className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
              {record.patientPseudonym}
            </h1>
            <p className="text-xs text-ink-muted tabular-nums">
              Duration: {formatDurationSeconds(record.durationSeconds)} · Created {new Date(record.ingestedAt).toLocaleDateString()}
              {record.finalizedAt ? ` · Finalized ${new Date(record.finalizedAt).toLocaleString()}` : ''}
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            {isFinalized && (
              <>
                <Button asChild variant="outline" size="sm">
                  <Link to={`/signal-quality?sessionId=${encodeURIComponent(record.sessionId)}`}>
                    <ShieldCheck className="size-3.5" aria-hidden="true" />
                    <span>Quality Check</span>
                  </Link>
                </Button>
                <Button asChild variant="outline" size="sm">
                  <Link to={`/inference-runs?sessionId=${encodeURIComponent(record.sessionId)}`}>
                    <Cpu className="size-3.5" aria-hidden="true" />
                    <span>AI Analysis</span>
                  </Link>
                </Button>
                <Button asChild variant="outline" size="sm">
                  <Link to={`/event-analysis?sessionId=${encodeURIComponent(record.sessionId)}`}>
                    <Activity className="size-3.5" aria-hidden="true" />
                    <span>Results</span>
                  </Link>
                </Button>
              </>
            )}
          </div>
        </div>
      </section>

      {/* Fail-closed error banner when authoritative version/readiness queries fail */}
      {(assetVersionsQuery.isError || readinessQuery.isError) && (
        <ErrorState
          title="Could Not Verify Authoritative Recording Versions"
          description="Finalization and legacy edits stay locked until versioned asset and readiness records load cleanly."
          code="ASSET_STATE_UNAVAILABLE"
          onRetry={refreshAll}
        />
      )}

      {/* Guided 9-Step Workflow Bar & Next Action */}
      <StudyWorkflowStepper
        sessionId={record.sessionId}
        patientPseudonym={record.patientPseudonym}
        hasAssets={usesVersionedAssets ? currentVersions.length > 0 : assetStatusLoaded && recordStreams.length > 0}
        assetCount={usesVersionedAssets ? currentVersions.length : assetStatusLoaded ? recordStreams.length : 0}
        needsMappingCount={needsMappingCount}
        validationReady={readinessAllowsSubmit}
        validationBlockedReason={
          !assetStatusLoaded
            ? 'Loading authoritative file version and readiness state…'
            : readiness?.missingRequiredChannels?.length
              ? `Missing required input(s): ${readiness.missingRequiredChannels.join(', ')}.`
              : readiness?.findings?.find((f) => f.severity === 'ERROR')?.message ?? null
        }
        isFinalized={isFinalized}
        hasQualityCheck={hasQualityCheck}
        qualityPassLabel={hasQualityCheck ? `${qcAssessments.length} check(s)` : null}
        hasCompletedRun={hasCompletedRun}
        runStatusLabel={latestRunStatus}
        runtimeReady={runtimeReady}
        clinicalWorkflowStatus={readiness?.clinicalWorkflowStatus ?? null}
        canModify={canIngestOrFinalize && assetStatusLoaded}
        onFocusUpload={needsMappingCount > 0 ? focusMappingHistory : focusUpload}
        onTriggerFinalize={() => {
          finalizeMutation.reset();
          setFinalizeDialogOpen(true);
        }}
      />

      {!isOwnerResearcher && (
        <div className="flex items-start gap-2 rounded-md border border-status-info-border bg-status-info-bg px-3.5 py-2.5 text-xs text-status-info-fg">
          <Info className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>
            Read-only view: uploading files and finalizing require the study owner (
            <code className="font-mono">{record.ownerSubject}</code>) with researcher role.
          </span>
        </div>
      )}

      {isOwnerResearcher && isArchivedOrFailed && !isFinalized && (
        <div className="flex items-start gap-2 rounded-md border border-status-warning-border bg-status-warning-bg px-3.5 py-2.5 text-xs text-status-warning-fg">
          <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <span>
            This study is <code className="font-mono">{record.lifecycleStatus}</code>; further uploads and finalization are disabled.
          </span>
        </div>
      )}

      {hasChecksumMismatch && (
        <ErrorState
          title="Stored Recording Failed Integrity Verification"
          description="One or more legacy stream assets failed SHA-256 verification. Inspect details below before relying on this study."
          code="CHECKSUM_MISMATCH"
        />
      )}

      {activeFinalizeResult && (
        <div
          role="status"
          aria-live="polite"
          className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-status-success-border bg-status-success-bg px-3.5 py-2.5 text-xs text-status-success-fg"
        >
          <div className="flex items-center gap-2">
            <CheckCircle2 className="size-4 shrink-0" aria-hidden="true" />
            <span className="font-medium">
              {activeFinalizeResult.idempotentReplay
                ? 'Finalization already recorded (idempotent replay verified).'
                : 'Study finalized and recording checksums locked.'}
            </span>
          </div>
          <Badge variant="success" mono>{activeFinalizeResult.provenance}</Badge>
        </div>
      )}

      {/* Single Primary Upload + Readiness + Immutable Version History Flow */}
      <MultiFileUploadPanel
        key={`upload-${record.sessionId}`}
        sessionId={record.sessionId}
        canModify={canIngestOrFinalize}
        onNeedsMapping={focusMappingHistory}
      />

      <StudyReadinessPanel
        key={`readiness-${record.sessionId}`}
        sessionId={record.sessionId}
        canModify={canIngestOrFinalize}
      />

      {/* Authoritative Finalization Card */}
      {!isFinalized && (
        <Card as="section" aria-labelledby="finalize-heading">
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <CardTitle id="finalize-heading" className="text-base">Finalize Study</CardTitle>
                <CardDescription>
                  Locks your validated recordings with SHA-256 checksums before quality checks and P6B analysis.
                </CardDescription>
              </div>
              <Badge variant={meetsFinalizePrerequisites ? 'success' : 'warning'}>
                {meetsFinalizePrerequisites ? 'Ready to Finalize' : 'Waiting on Prerequisites'}
              </Badge>
            </div>
          </CardHeader>
          <CardContent className="space-y-3">
            <ul className="space-y-1.5 text-xs text-ink-secondary">
              <li className="flex items-center gap-2">
                <Badge variant={record.syncContract === 'CONTRACT_A_RETROSPECTIVE' ? 'success' : 'warning'}>
                  {record.syncContract === 'CONTRACT_A_RETROSPECTIVE' ? 'Met' : 'Blocked'}
                </Badge>
                <span>Retrospective recording contract confirmed</span>
              </li>
              <li className="flex items-center gap-2">
                <Badge variant={record.durationSeconds > 0 ? 'success' : 'warning'}>
                  {record.durationSeconds > 0 ? 'Met' : 'Blocked'}
                </Badge>
                <span>Positive study duration ({formatDurationSeconds(record.durationSeconds)})</span>
              </li>
              <li className="flex items-center gap-2">
                <Badge variant={hasPrimarySensorAuthoritative && readinessAllowsSubmit ? 'success' : 'warning'}>
                  {hasPrimarySensorAuthoritative && readinessAllowsSubmit ? 'Met' : 'Blocked'}
                </Badge>
                <span>
                  {usesVersionedAssets
                    ? 'Required WAV audio & 1 Hz SpO₂ CSV validated in asset versions'
                    : 'At least one primary sensor recording uploaded'}
                </span>
              </li>
            </ul>
            {canIngestOrFinalize && (
              <div className="flex flex-wrap items-center gap-3 pt-1">
                <Button
                  variant="primary"
                  size="sm"
                  disabled={!meetsFinalizePrerequisites || finalizeMutation.isPending}
                  loading={finalizeMutation.isPending}
                  onClick={() => {
                    finalizeMutation.reset();
                    setFinalizeDialogOpen(true);
                  }}
                  leftIcon={<Lock className="size-3.5" />}
                >
                  Finalize Recording
                </Button>
                {!meetsFinalizePrerequisites && (
                  <span className="text-xs text-ink-muted">
                    Resolve the items marked Blocked above to unlock finalization.
                  </span>
                )}
              </div>
            )}
          </CardContent>
        </Card>
      )}

      <AssetVersionHistoryCard
        key={`versions-${record.sessionId}`}
        sessionId={record.sessionId}
        canModify={canIngestOrFinalize}
      />

      <ReviewerAssignmentsCard
        key={record.sessionId}
        sessionId={record.sessionId}
        canManageAssignments={isOwnerResearcher}
      />

      {/* Technical Details & Legacy Pre-P2 Single-Stream Panel tucked cleanly out of the ordinary path */}
      <details className="rounded-lg border border-border bg-panel px-5 py-3 shadow-xs">
        <summary className="flex cursor-pointer items-center justify-between gap-2 text-sm font-medium text-ink-secondary hover:text-ink">
          <span>Technical details &amp; identifiers</span>
          <ChevronDown className="size-4 text-ink-muted" aria-hidden="true" />
        </summary>
        <div className="mt-4 space-y-4 border-t border-border pt-4">
          <dl className="grid gap-3 text-xs sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <dt className="text-ink-muted">Study Session UUID</dt>
              <dd className="mt-0.5 break-all font-mono text-ink">{record.sessionId}</dd>
            </div>
            <div>
              <dt className="text-ink-muted">Participant UUID</dt>
              <dd className="mt-0.5 break-all font-mono text-ink">{record.patientId}</dd>
            </div>
            <div>
              <dt className="text-ink-muted">Owner Subject</dt>
              <dd className="mt-0.5 font-mono text-ink">{record.ownerSubject}</dd>
            </div>
            <div>
              <dt className="text-ink-muted">Authoritative Input Source</dt>
              <dd className="mt-0.5 font-mono text-ink">
                {!assetStatusLoaded
                  ? 'LOADING / UNAVAILABLE'
                  : usesVersionedAssets
                    ? 'STUDY_ASSET_VERSIONS'
                    : 'LEGACY_STREAM_ASSETS'}
              </dd>
            </div>
            <div>
              <dt className="text-ink-muted">Sync Contract</dt>
              <dd className="mt-0.5 font-mono text-ink">{record.syncContract}</dd>
            </div>
            <div>
              <dt className="text-ink-muted">Sync Slope / Intercept</dt>
              <dd className="mt-0.5 font-mono text-ink tabular-nums">
                {record.syncSlope ?? 1.0} / {record.syncInterceptS ?? 0.0} s
              </dd>
            </div>
            <div>
              <dt className="text-ink-muted">Lifecycle Status</dt>
              <dd className="mt-0.5 font-mono text-ink">{record.lifecycleStatus}</dd>
            </div>
            <div>
              <dt className="text-ink-muted">Disclaimer Code</dt>
              <dd className="mt-0.5 break-all font-mono text-ink">{record.researchDisclaimer}</dd>
            </div>
          </dl>

          {isOwnerResearcher &&
            isFinalized &&
            !isArchivedOrFailed &&
            !hasPlayableChecksumMismatch &&
            hasPrimarySensorLegacy && (
              <div>
                <Button asChild variant="outline" size="sm">
                  <Link to={`/simulator?sessionId=${encodeURIComponent(record.sessionId)}`}>
                    <PlaySquare className="size-3.5" aria-hidden="true" />
                    <span>Open Optional Simulator (legacy assets)</span>
                  </Link>
                </Button>
              </div>
            )}
        </div>
      </details>

      {/* Legacy Single-Stream Assets: only prominent for historical pre-P2 sessions without versioned uploads */}
      <details
        open={assetStatusLoaded && !usesVersionedAssets && recordStreams.length > 0}
        className="rounded-lg border border-border bg-panel px-5 py-3 shadow-xs"
      >
        <summary className="flex cursor-pointer items-center justify-between gap-2 text-sm font-medium text-ink-secondary hover:text-ink">
          <span>
            Legacy single-stream uploads (pre-P2 compatibility · {recordStreams.length} registered)
          </span>
          <ChevronDown className="size-4 text-ink-muted" aria-hidden="true" />
        </summary>
        <div className="mt-4 space-y-4 border-t border-border pt-4">
          {usesVersionedAssets && (
            <div className="flex items-start gap-2 rounded-md border border-status-info-border bg-status-info-bg px-3 py-2 text-xs text-status-info-fg">
              <Info className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
              <span>
                This study uses immutable <strong>versioned asset uploads</strong> above as its sole authoritative source of truth. Legacy single-stream entries are ignored for finalization, quality checks, and P6B inference once versioned assets exist.
              </span>
            </div>
          )}
          <div className="space-y-4">
            {STREAM_KINDS.map((kind) => (
              <StreamAssetCard
                key={`${record.sessionId}:${kind}`}
                sessionId={record.sessionId}
                streamKind={kind}
                asset={streamByKind.get(kind)}
                canModify={assetStatusLoaded && !usesVersionedAssets && isOwnerResearcher && !isArchivedOrFailed}
                isFinalized={isFinalized}
              />
            ))}
          </div>
        </div>
      </details>

      {canIngestOrFinalize && (
        <FinalizeSessionDialog
          open={finalizeDialogOpen}
          onOpenChange={setFinalizeDialogOpen}
          patientPseudonym={record.patientPseudonym}
          sessionId={record.sessionId}
          isPending={finalizeMutation.isPending}
          error={finalizeMutation.error}
          onConfirm={handleConfirmFinalize}
        />
      )}
    </div>
  );
}
