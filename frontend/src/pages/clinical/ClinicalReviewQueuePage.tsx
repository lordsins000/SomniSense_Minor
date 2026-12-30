import { useState } from 'react';
import { Link } from 'react-router';
import { ClipboardCheck, Eye, RefreshCw } from 'lucide-react';
import { useAuth } from '@/lib/auth';
import { useClinicalReviewQueueQuery } from '@/hooks/useClinicalWorkflow';
import type { ClinicalWorkflowStatus } from '@/types/api/p2';
import { ReportStatusBadge, WorkflowStatusBadge } from '@/components/clinical/WorkflowStatusBadge';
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
} from '@/components/ui';

const FILTER_OPTIONS: readonly { value: ClinicalWorkflowStatus | 'ALL'; label: string }[] = [
  { value: 'ALL', label: 'All statuses' },
  { value: 'AWAITING_DOCTOR_REVIEW', label: 'Awaiting review' },
  { value: 'UNDER_REVIEW', label: 'Under review' },
  { value: 'RETURNED_FOR_CORRECTION', label: 'Returned' },
  { value: 'APPROVED', label: 'Approved' },
  { value: 'RELEASED', label: 'Released' },
  { value: 'REJECTED', label: 'Rejected' },
];

export function ClinicalReviewQueuePage() {
  const { hasRole } = useAuth();
  const [statusFilter, setStatusFilter] = useState<ClinicalWorkflowStatus | 'ALL'>('ALL');
  const isDoctor = hasRole('clinician_reviewer');
  const queueQuery = useClinicalReviewQueueQuery(statusFilter, isDoctor || hasRole('researcher_analyst'));
  const summaryQueueQuery = useClinicalReviewQueueQuery('ALL', isDoctor || hasRole('researcher_analyst'));
  const allRows = Array.isArray(queueQuery.data) ? queueQuery.data : [];
  const summaryRows = Array.isArray(summaryQueueQuery.data) ? summaryQueueQuery.data : [];
  const summaryUnavailable = summaryQueueQuery.isLoading || summaryQueueQuery.isError;

  const awaitingCount = summaryRows.filter((i) => i.clinicalWorkflowStatus === 'AWAITING_DOCTOR_REVIEW').length;
  const underReviewCount = summaryRows.filter((i) => i.clinicalWorkflowStatus === 'UNDER_REVIEW').length;
  const releasedCount = summaryRows.filter((i) => i.clinicalWorkflowStatus === 'RELEASED').length;

  return (
    <div className="ss-fade-in space-y-6">
      <section className="flex flex-wrap items-end justify-between gap-4">
        <div className="space-y-1">
          <div className="flex items-center gap-2">
            <ClipboardCheck className="size-5 text-accent" aria-hidden="true" />
            <h1 className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
              {isDoctor ? 'Doctor Review Queue' : 'Review Tracking'}
            </h1>
          </div>
          <p className="max-w-2xl text-sm text-ink-secondary">
            {isDoctor
              ? 'Review assigned studies, inspect recording quality and P6B results, add notes, and approve, return, reject, or release reports.'
              : 'Track doctor review and participant-release progress separately from technical upload and AI status.'}
          </p>
        </div>
        <Button
          variant="outline"
          size="sm"
          loading={queueQuery.isFetching || summaryQueueQuery.isFetching}
          onClick={() => {
            void queueQuery.refetch();
            void summaryQueueQuery.refetch();
          }}
          leftIcon={<RefreshCw className="size-3.5" />}
        >
          Refresh
        </Button>
      </section>

      <div className="grid gap-4 sm:grid-cols-3">
        <Card>
          <CardHeader className="border-b-0 pb-1">
            <CardDescription>Awaiting review</CardDescription>
            <CardTitle className="text-2xl tabular-nums">{summaryUnavailable ? '—' : awaitingCount}</CardTitle>
          </CardHeader>
        </Card>
        <Card>
          <CardHeader className="border-b-0 pb-1">
            <CardDescription>Under active review</CardDescription>
            <CardTitle className="text-2xl tabular-nums">{summaryUnavailable ? '—' : underReviewCount}</CardTitle>
          </CardHeader>
        </Card>
        <Card>
          <CardHeader className="border-b-0 pb-1">
            <CardDescription>Released reports</CardDescription>
            <CardTitle className="text-2xl tabular-nums">{summaryUnavailable ? '—' : releasedCount}</CardTitle>
          </CardHeader>
        </Card>
      </div>

      <div className="flex flex-wrap gap-2" role="group" aria-label="Filter clinical workflow status">
        {FILTER_OPTIONS.map((opt) => (
          <Button
            key={opt.value}
            variant={statusFilter === opt.value ? 'secondary' : 'outline'}
            size="sm"
            aria-pressed={statusFilter === opt.value}
            onClick={() => setStatusFilter(opt.value)}
          >
            {opt.label}
          </Button>
        ))}
      </div>

      <Card>
        <CardHeader>
          <CardTitle className="text-base">Studies ({allRows.length})</CardTitle>
          <CardDescription>
            Completed AI processing never automatically approves or releases a report to a participant.
          </CardDescription>
        </CardHeader>
        <CardContent>
          {queueQuery.isLoading && <LoadingState label="Loading review queue" />}
          {queueQuery.isError && (
            <ErrorState
              title={queueQuery.error.title}
              description={queueQuery.error.message}
              code={queueQuery.error.code}
              onRetry={() => void queueQuery.refetch()}
            />
          )}
          {queueQuery.data && allRows.length === 0 && (
            <EmptyState
              icon={<ClipboardCheck className="size-8" aria-hidden="true" />}
              title="No studies match this filter"
              description={
                isDoctor
                  ? 'Assigned studies waiting for your review will appear here.'
                  : 'Submit a study for doctor review to track its status here.'
              }
            />
          )}
          {queueQuery.data && allRows.length > 0 && (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[640px] text-left text-sm">
                <thead>
                  <tr className="border-b border-border text-xs text-ink-muted">
                    <th className="py-2.5 pr-4 font-medium">Participant / Study</th>
                    <th className="py-2.5 pr-4 font-medium">Review Status</th>
                    <th className="py-2.5 pr-4 font-medium">Analysis</th>
                    <th className="py-2.5 pr-4 font-medium">Report</th>
                    <th className="py-2.5 pr-4 font-medium">Updated</th>
                    <th className="py-2.5 text-right font-medium">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {allRows.map((item) => (
                    <tr key={item.sessionId} className="hover:bg-subtle/40">
                      <td className="py-3 pr-4">
                        <div className="text-sm font-semibold text-ink">{item.patientPseudonym}</div>
                        <div className="text-xs text-ink-muted">{item.studyTitle ?? item.studyType}</div>
                      </td>
                      <td className="py-3 pr-4">
                        <WorkflowStatusBadge status={item.clinicalWorkflowStatus} />
                      </td>
                      <td className="py-3 pr-4 text-xs">
                        <Badge variant="neutral">
                          {item.predictionRunCount > 0 ? (item.latestRunStatus ?? 'RUN') : 'NO RUN'}
                        </Badge>
                        {item.predictionRunCount > 0 && (
                          <div className="mt-1 text-ink-muted tabular-nums">{item.predictionRunCount} run(s)</div>
                        )}
                      </td>
                      <td className="py-3 pr-4 text-xs">
                        {item.currentReportStatus ? (
                          <div className="flex items-center gap-1.5">
                            <ReportStatusBadge status={item.currentReportStatus} />
                            <span className="font-mono text-ink-muted">v{item.currentReportVersion}</span>
                          </div>
                        ) : (
                          <span className="text-ink-muted">Draft not started</span>
                        )}
                      </td>
                      <td className="py-3 pr-4 text-xs text-ink-muted tabular-nums">
                        {formatUtcTimestamp(item.clinicalStatusUpdatedAt ?? item.clinicalReviewSubmittedAt)}
                      </td>
                      <td className="py-3 text-right">
                        <Button asChild variant="outline" size="sm">
                          <Link to={`/clinical-review/${encodeURIComponent(item.sessionId)}`}>
                            <Eye className="mr-1.5 size-3.5" aria-hidden="true" />
                            Review Study
                          </Link>
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

export default ClinicalReviewQueuePage;
