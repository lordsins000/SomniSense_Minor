import { useState } from 'react';
import { Download, FileCheck2, ShieldAlert } from 'lucide-react';
import { useAuth } from '@/lib/auth';
import { downloadOwnReleasedReportPdf } from '@/lib/api/p4Client';
import { useOwnReleasedReportsQuery } from '@/hooks/useClinicalWorkflow';
import { formatUtcTimestamp } from '@/lib/patients/validation';
import {
  Badge,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  EmptyState,
  ErrorState,
  LoadingState,
  StatusBadge,
} from '@/components/ui';

export interface PatientReleasedReportsSectionProps {
  enabled: boolean;
  linked?: boolean;
  effectiveConsentStatus?: string;
  consentLoading?: boolean;
  consentError?: boolean;
}

export function PatientReleasedReportsSection({
  enabled,
  linked = false,
  effectiveConsentStatus,
  consentLoading = false,
  consentError = false,
}: PatientReleasedReportsSectionProps) {
  const { apiClient } = useAuth();
  const reportsQuery = useOwnReleasedReportsQuery(enabled);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);
  const [downloadError, setDownloadError] = useState<string | null>(null);

  const handleDownloadPdf = async (reportId: string, versionNumber: number) => {
    setDownloadError(null);
    setDownloadingId(reportId);
    try {
      await downloadOwnReleasedReportPdf(apiClient, reportId, versionNumber);
    } catch (err) {
      setDownloadError(
        err instanceof Error ? err.message : 'Unable to download the report PDF right now. Please try again.',
      );
    } finally {
      setDownloadingId(null);
    }
  };

  if (consentLoading) {
    return (
      <Card>
        <CardHeader><CardTitle>Doctor-released clinical reports</CardTitle></CardHeader>
        <CardContent><LoadingState label="Verifying portal access" /></CardContent>
      </Card>
    );
  }

  if (consentError) {
    return (
      <Card>
        <CardHeader><CardTitle>Doctor-released clinical reports</CardTitle></CardHeader>
        <CardContent>
          <ErrorState
            title="Unable to verify portal consent"
            description="Could not verify your account link and consent status right now. Please try refreshing."
            code="CONSENT_CHECK_FAILED"
          />
        </CardContent>
      </Card>
    );
  }

  if (!enabled) {
    return (
      <Card>
        <CardHeader><CardTitle>Doctor-released clinical reports</CardTitle></CardHeader>
        <CardContent>
          <EmptyState
            icon={<FileCheck2 className="size-8" aria-hidden="true" />}
            title={!linked ? 'Portal account not yet linked' : 'Sharing consent required'}
            description={
              !linked
                ? 'Contact your study administrator to link your account before released reports appear here.'
                : effectiveConsentStatus === 'WITHDRAWN'
                  ? 'Portal sharing consent is withdrawn. Released reports remain hidden until consent is active.'
                  : 'Active PORTAL_SUMMARY_READ consent is required before released reports appear here.'
            }
          />
        </CardContent>
      </Card>
    );
  }

  return (
    <Card>
      <CardHeader>
        <div className="flex items-center gap-2">
          <FileCheck2 className="size-4 text-accent" aria-hidden="true" />
          <CardTitle>Doctor-released clinical reports</CardTitle>
        </div>
        <CardDescription>
          Only report versions explicitly approved and released by your assigned clinician appear here. Drafts, pending reviews, and raw analysis runs are never shown as clinical approvals.
        </CardDescription>
      </CardHeader>
      <CardContent className="space-y-4">
        {reportsQuery.isLoading && <LoadingState label="Loading released reports" />}
        {reportsQuery.isError && (
          <ErrorState
            title="Unable to load released reports"
            description={reportsQuery.error.message}
            code={reportsQuery.error.code}
            onRetry={() => void reportsQuery.refetch()}
          />
        )}
        {downloadError && (
          <div role="alert" className="rounded-md border border-status-error-border bg-status-error-bg px-3 py-2 text-xs text-status-error-fg">
            {downloadError}
          </div>
        )}
        {reportsQuery.data && reportsQuery.data.length === 0 && (
          <EmptyState
            icon={<FileCheck2 className="size-8" aria-hidden="true" />}
            title="No clinician-released reports yet"
            description="When a doctor approves and explicitly releases a report for your study, it will appear here with a downloadable PDF copy."
          />
        )}
        {reportsQuery.data && reportsQuery.data.length > 0 && (
          <div className="space-y-4">
            {reportsQuery.data.map((r) => (
              <article key={r.reportId} className="space-y-3 rounded-lg border border-border bg-panel p-4">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <StatusBadge status="active" label="Released by clinician" />
                      <Badge variant="neutral" mono>v{r.versionNumber}</Badge>
                      {!r.currentVersion && <Badge variant="warning">Prior version</Badge>}
                    </div>
                    <h3 className="mt-2 text-base font-semibold text-ink">{r.reportTitle}</h3>
                    <p className="text-xs text-ink-muted">
                      {r.studyTitle ?? 'Sleep Study'} • Released {formatUtcTimestamp(r.releasedAt)}
                    </p>
                  </div>
                  {r.pdfAvailable && (
                    <Button
                      variant="outline"
                      size="sm"
                      loading={downloadingId === r.reportId}
                      onClick={() => void handleDownloadPdf(r.reportId, r.versionNumber)}
                      leftIcon={<Download className="size-3.5" />}
                    >
                      Download PDF
                    </Button>
                  )}
                </div>

                {r.patientFacingSummary && (
                  <div className="rounded-md border border-border bg-subtle p-3 text-sm">
                    <p className="text-xs font-semibold text-ink-muted uppercase">Clinician summary for you</p>
                    <p className="mt-1 whitespace-pre-wrap text-ink">{r.patientFacingSummary}</p>
                  </div>
                )}
                {r.clinicianConclusion && (
                  <div className="text-sm">
                    <p className="text-xs font-semibold text-ink-muted uppercase">Clinician conclusion</p>
                    <p className="mt-1 whitespace-pre-wrap text-ink">{r.clinicianConclusion}</p>
                  </div>
                )}
                {r.recommendations && (
                  <div className="text-sm">
                    <p className="text-xs font-semibold text-ink-muted uppercase">Recommendations</p>
                    <p className="mt-1 whitespace-pre-wrap text-ink">{r.recommendations}</p>
                  </div>
                )}

                <div className="flex flex-wrap items-center gap-4 border-t border-border pt-2 text-[11px] text-ink-muted">
                  <span>Approved by: <strong className="text-ink">{r.approvedBySubject ?? '—'}</strong></span>
                  <span>Released by: <strong className="text-ink">{r.releasedBySubject ?? '—'}</strong></span>
                  {r.pdfSha256 && <span className="font-mono">PDF SHA-256: {r.pdfSha256.slice(0, 16)}…</span>}
                </div>
              </article>
            ))}
          </div>
        )}
        <div role="note" className="flex items-start gap-2 rounded-md border border-status-warning-border bg-status-warning-bg px-3 py-2 text-xs text-status-warning-fg">
          <ShieldAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <p>Reports listed here represent explicit clinician review and release. Contact your clinic with any clinical questions.</p>
        </div>
      </CardContent>
    </Card>
  );
}
