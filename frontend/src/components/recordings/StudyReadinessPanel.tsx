import { useState } from 'react';
import { Link } from 'react-router';
import { AlertCircle, CheckCircle2, ClipboardCheck, Info, Send } from 'lucide-react';
import {
  useActiveModelRuntimeReadinessQuery,
  useStudyReadinessQuery,
  useSubmitStudyMutation,
} from '@/hooks/useStudyAssets';
import { STREAM_KIND_PLAIN_LABEL } from '@/lib/recordings/fileInspector';
import { Badge, Button, Card, CardContent, CardDescription, CardHeader, CardTitle, ErrorState, LoadingState } from '@/components/ui';

interface StudyReadinessPanelProps {
  sessionId: string;
  canModify: boolean;
}

function statusVariant(status: string): 'success' | 'warning' | 'danger' | 'neutral' {
  switch (status) {
    case 'PASS':
    case 'READY_FOR_PROCESSING':
      return 'success';
    case 'WARNING':
    case 'READY_WITH_WARNINGS':
    case 'INCOMPLETE':
      return 'warning';
    case 'ERROR':
    case 'BLOCKED':
      return 'danger';
    default:
      return 'neutral';
  }
}

function friendlyRequirement(req: string): string {
  switch (req) {
    case 'REQUIRED':
      return 'Required for P6B';
    case 'ACCEPTED_UNUSED':
      return 'Stored — not used by P6B';
    case 'OPTIONAL_UNUSED':
      return 'Optional — not used by P6B';
    default:
      return req.replace(/_/g, ' ');
  }
}

export function StudyReadinessPanel({ sessionId, canModify }: StudyReadinessPanelProps) {
  const readinessQuery = useStudyReadinessQuery(sessionId, true);
  const runtimeQuery = useActiveModelRuntimeReadinessQuery(true);
  const submitMutation = useSubmitStudyMutation(sessionId);
  const [submitMsg, setSubmitMsg] = useState<string | null>(null);
  const [submitErr, setSubmitErr] = useState<string | null>(null);

  if (readinessQuery.isLoading) {
    return <LoadingState label="Checking study readiness…" />;
  }

  if (readinessQuery.isError) {
    return (
      <ErrorState
        title="Study readiness unavailable"
        description={readinessQuery.error instanceof Error ? readinessQuery.error.message : 'Unable to load study readiness.'}
        code="READINESS_UNAVAILABLE"
        onRetry={() => void readinessQuery.refetch()}
      />
    );
  }

  if (!readinessQuery.data) {
    return null;
  }

  const r = readinessQuery.data;
  const modalities = Array.isArray(r.modalities) ? r.modalities : [];
  const findings = Array.isArray(r.findings) ? r.findings : [];
  const liveRuntimeMatches =
    runtimeQuery.data !== undefined &&
    runtimeQuery.data.ready === true &&
    runtimeQuery.data.manifestVerified === true &&
    runtimeQuery.data.executionAllowed === true &&
    runtimeQuery.data.modelTag === r.activeModelTag;
  const runtimeReady = r.runtimeBundleVerified && (runtimeQuery.data ? liveRuntimeMatches : true);

  async function handleSubmit() {
    setSubmitMsg(null);
    setSubmitErr(null);
    try {
      const resp = await submitMutation.mutateAsync();
      setSubmitMsg(resp.message);
    } catch (err) {
      setSubmitErr(err instanceof Error ? err.message : 'Unable to submit study.');
    }
  }

  return (
    <Card>
      <CardHeader>
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div>
            <CardTitle className="text-base">Study Readiness &amp; Input Checklist</CardTitle>
            <CardDescription>
              Verified input status for active model <code className="font-mono text-xs">{r.activeModelTag}</code>
            </CardDescription>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant={statusVariant(r.technicalReadinessStatus ?? 'UNKNOWN')}>
              {(r.technicalReadinessStatus ?? 'UNKNOWN').replace(/_/g, ' ')}
            </Badge>
            <Badge variant="neutral">Review: {(r.clinicalWorkflowStatus ?? 'DRAFT').replace(/_/g, ' ')}</Badge>
          </div>
        </div>
      </CardHeader>
      <CardContent className="space-y-4">
        {/* Live runtime status derived consistently from backend study readiness + model runtime probe */}
        {runtimeReady ? (
          <div className="flex items-start gap-2 rounded-md border border-status-success-border/70 bg-status-success-bg/60 px-3 py-2 text-xs text-status-success-fg">
            <CheckCircle2 className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>
              <strong>P6B Model Runtime Ready:</strong> Verified bundle is loaded and ready for analysis.
            </span>
          </div>
        ) : runtimeQuery.data ? (
          <div className="flex items-start gap-2 rounded-md border border-status-warning-border bg-status-warning-bg px-3 py-2 text-xs text-status-warning-fg">
            <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>
              <strong>Model Runtime: {(runtimeQuery.data.status ?? 'UNKNOWN').replace(/_/g, ' ')}</strong> —{' '}
              {runtimeQuery.data.modelTag === r.activeModelTag
                ? runtimeQuery.data.message
                : r.runtimeBundleNote}
            </span>
          </div>
        ) : runtimeQuery.isError ? (
          <div className="flex items-start gap-2 rounded-md border border-status-warning-border bg-status-warning-bg px-3 py-2 text-xs text-status-warning-fg">
            <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>Live model runtime readiness could not be verified. Retry refresh before running analysis.</span>
          </div>
        ) : (
          <div className="flex items-start gap-2 rounded-md border border-status-info-border bg-status-info-bg px-3 py-2 text-xs text-status-info-fg">
            <Info className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>{r.runtimeBundleNote || 'Checking live model runtime readiness…'}</span>
          </div>
        )}

        <div className="grid gap-2.5 sm:grid-cols-2">
          {modalities.map((m) => {
            const label = STREAM_KIND_PLAIN_LABEL[m.streamKind] ?? m.streamKind;
            return (
              <div
                key={m.streamKind}
                className="flex items-center justify-between gap-2 rounded-lg border border-border bg-subtle/70 px-3.5 py-2.5 text-xs"
              >
                <div className="min-w-0 space-y-0.5">
                  <p className="truncate font-semibold text-ink">{label}</p>
                  <p className="text-ink-muted tabular-nums">
                    {friendlyRequirement(m.requirement ?? 'UNKNOWN')}
                    {m.durationSeconds != null ? ` · ${m.durationSeconds.toFixed(1)} s` : ''}
                    {m.currentVersionNumber != null ? ` · v${m.currentVersionNumber}` : ''}
                  </p>
                </div>
                <Badge
                  variant={
                    m.present
                      ? statusVariant(m.validationStatus)
                      : m.requirement === 'REQUIRED'
                        ? 'danger'
                        : 'neutral'
                  }
                >
                  {m.present
                    ? m.validationStatus
                    : m.requirement === 'REQUIRED'
                      ? 'MISSING'
                      : 'OPTIONAL'}
                </Badge>
              </div>
            );
          })}
        </div>

        <div className="rounded-lg border border-border bg-panel px-3.5 py-2.5 text-xs">
          <div className="flex flex-wrap items-center gap-2">
            <span className="font-semibold text-ink">Time alignment check:</span>
            <Badge variant={statusVariant(r.crossFileAlignmentStatus)}>{r.crossFileAlignmentStatus}</Badge>
          </div>
          <p className="mt-1 text-ink-secondary">{r.crossFileAlignmentNote}</p>
        </div>

        {findings.length > 0 && (
          <ul className="space-y-1.5 text-xs">
            {findings.map((f, idx) => (
              <li
                key={`${f.code}:${idx}`}
                className="flex items-start gap-2 rounded-md border border-border bg-panel px-3 py-2"
              >
                <AlertCircle
                  className={`mt-0.5 size-3.5 shrink-0 ${f.severity === 'ERROR' ? 'text-status-danger-fg' : 'text-status-warning-fg'}`}
                  aria-hidden="true"
                />
                <div>
                  <span className="font-medium text-ink">{f.message}</span>
                  <span className="block text-ink-muted">{f.remediation}</span>
                </div>
              </li>
            ))}
          </ul>
        )}

        {submitMsg && (
          <div className="flex items-center gap-2 rounded-md border border-status-success-border bg-status-success-bg px-3 py-2 text-xs text-status-success-fg">
            <CheckCircle2 className="size-4 shrink-0" aria-hidden="true" />
            <span>{submitMsg}</span>
          </div>
        )}
        {submitErr && <p role="alert" className="text-xs text-status-danger-fg">{submitErr}</p>}

        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border pt-3">
          <p className="text-[11px] text-ink-muted">{r.disclaimer}</p>
          <div className="flex flex-wrap items-center gap-2">
            <Button asChild variant="outline" size="sm">
              <Link to={`/clinical-review/${encodeURIComponent(sessionId)}`}>
                <ClipboardCheck className="mr-1.5 size-3.5" aria-hidden="true" />
                Doctor Review
              </Link>
            </Button>
            {canModify &&
              (r.clinicalWorkflowStatus === 'DRAFT' || r.clinicalWorkflowStatus === 'UPLOADED') && (
                <Button
                  type="button"
                  variant="primary"
                  size="sm"
                  disabled={!r.canSubmitForProcessing || submitMutation.isPending}
                  loading={submitMutation.isPending}
                  onClick={() => void handleSubmit()}
                  leftIcon={<Send className="size-3.5" />}
                >
                  Submit for Processing
                </Button>
              )}
          </div>
        </div>
      </CardContent>
    </Card>
  );
}
