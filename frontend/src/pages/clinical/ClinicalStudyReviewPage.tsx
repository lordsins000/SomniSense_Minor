import { useState } from 'react';
import { Link, useParams } from 'react-router';
import {
  ArrowLeft,
  CheckCircle2,
  Download,
  FilePlus2,
  History,
  MessageSquarePlus,
  RefreshCw,
  Send,
  ShieldAlert,
  XCircle,
} from 'lucide-react';
import { useAuth } from '@/lib/auth';
import { downloadClinicalReportPdf } from '@/lib/api/p4Client';
import {
  useClinicalStudyReviewQuery,
  useClinicalWorkflowActions,
} from '@/hooks/useClinicalWorkflow';
import type { AiReviewDisposition, ClinicalReportResponse } from '@/types/api/p4';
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
  ErrorState,
  Input,
  Label,
  LoadingState,
} from '@/components/ui';

export function ClinicalStudyReviewPage() {
  const { sessionId } = useParams<{ sessionId: string }>();
  return <ClinicalStudyReviewWorkspace key={sessionId ?? 'none'} sessionId={sessionId} />;
}

interface ReportDraftFields {
  reportTitle: string;
  clinicalIndication: string;
  studyFindingsNotes: string;
  clinicianConclusion: string;
  recommendations: string;
  patientFacingSummary: string;
  aiDisposition: AiReviewDisposition;
}

const EMPTY_DRAFT: ReportDraftFields = {
  reportTitle: 'Sleep Study Clinical Report',
  clinicalIndication: '',
  studyFindingsNotes: '',
  clinicianConclusion: '',
  recommendations: '',
  patientFacingSummary: '',
  aiDisposition: 'NO_AI_RUN_AVAILABLE',
};

function draftFromReport(r: ClinicalReportResponse): ReportDraftFields {
  return {
    reportTitle: r.reportTitle,
    clinicalIndication: r.clinicalIndication ?? '',
    studyFindingsNotes: r.studyFindingsNotes ?? '',
    clinicianConclusion: r.clinicianConclusion ?? '',
    recommendations: r.recommendations ?? '',
    patientFacingSummary: r.patientFacingSummary ?? '',
    aiDisposition: r.aiReviewDisposition ?? 'NO_AI_RUN_AVAILABLE',
  };
}

function ClinicalStudyReviewWorkspace({ sessionId }: { sessionId: string | undefined }) {
  const { apiClient, hasRole } = useAuth();
  const detailQuery = useClinicalStudyReviewQuery(sessionId);
  const actions = useClinicalWorkflowActions(sessionId ?? '');

  const isDoctor = hasRole('clinician_reviewer');
  const isStaff = hasRole('researcher_analyst');

  const [doctorSubject, setDoctorSubject] = useState('');
  const [workflowNote, setWorkflowNote] = useState('');
  const [noteText, setNoteText] = useState('');
  const [actionError, setActionError] = useState<string | null>(null);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);

  const [attestation, setAttestation] = useState('');
  const [rejectReason, setRejectReason] = useState('');
  // Stores user edits keyed by target reportId (or 'new'); null means show server draft verbatim (zero cascading setState effects)
  const [draftOverride, setDraftOverride] = useState<{ targetKey: string; fields: ReportDraftFields } | null>(null);

  const currentReportData: ClinicalReportResponse | undefined = detailQuery.data?.reports.find((r) => r.currentVersion);
  const isEditableDraft =
    currentReportData !== undefined &&
    (currentReportData.reportStatus === 'DRAFT' || currentReportData.reportStatus === 'UNDER_REVIEW');
  const targetKey = isEditableDraft && currentReportData ? currentReportData.reportId : 'new';
  const baseFields: ReportDraftFields =
    isEditableDraft && currentReportData ? draftFromReport(currentReportData) : EMPTY_DRAFT;
  const activeFields: ReportDraftFields =
    draftOverride && draftOverride.targetKey === targetKey ? draftOverride.fields : baseFields;

  const {
    reportTitle,
    clinicalIndication,
    studyFindingsNotes,
    clinicianConclusion,
    recommendations,
    patientFacingSummary,
    aiDisposition,
  } = activeFields;

  const updateDraftField = <K extends keyof ReportDraftFields>(key: K, value: ReportDraftFields[K]) => {
    setDraftOverride({
      targetKey,
      fields: {
        ...activeFields,
        [key]: value,
      },
    });
  };

  if (detailQuery.isLoading) {
    return <LoadingState label="Loading clinical study review" />;
  }
  if (detailQuery.isError || !detailQuery.data) {
    return (
      <ErrorState
        title={detailQuery.error?.title ?? 'Study review unavailable'}
        description={detailQuery.error?.message ?? 'Unable to load study review.'}
        code={detailQuery.error?.code}
        onRetry={() => void detailQuery.refetch()}
        action={
          <Button asChild variant="outline" size="sm">
            <Link to="/clinical-review">Back to queue</Link>
          </Button>
        }
      />
    );
  }

  const detail = detailQuery.data;
  const currentReport: ClinicalReportResponse | undefined = detail.reports.find((r) => r.currentVersion);
  const canEditReport =
    isDoctor &&
    currentReport !== undefined &&
    (currentReport.reportStatus === 'DRAFT' || currentReport.reportStatus === 'UNDER_REVIEW');

  const canCreateNewReport =
    isDoctor &&
    !canEditReport &&
    (detail.clinicalWorkflowStatus === 'AWAITING_DOCTOR_REVIEW' ||
      detail.clinicalWorkflowStatus === 'UNDER_REVIEW' ||
      detail.clinicalWorkflowStatus === 'IN_REVIEW');

  const runAction = async (fn: () => Promise<unknown>, afterSuccess?: () => void) => {
    setActionError(null);
    try {
      await fn();
      setWorkflowNote('');
      setNoteText('');
      afterSuccess?.();
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Action failed.');
    }
  };

  const handleDownloadPdf = async (r: ClinicalReportResponse) => {
    setActionError(null);
    setDownloadingId(r.reportId);
    try {
      await downloadClinicalReportPdf(apiClient, detail.sessionId, r.reportId, r.versionNumber);
    } catch (err) {
      setActionError(err instanceof Error ? err.message : 'Unable to download report PDF.');
    } finally {
      setDownloadingId(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Button asChild variant="ghost" size="sm">
          <Link to="/clinical-review">
            <ArrowLeft className="mr-1.5 size-3.5" aria-hidden="true" />
            Back to Clinical Review
          </Link>
        </Button>
        <Button
          variant="outline"
          size="sm"
          loading={detailQuery.isFetching}
          onClick={() => void detailQuery.refetch()}
          leftIcon={<RefreshCw className="size-3.5" />}
        >
          Refresh
        </Button>
      </div>

      <section className="space-y-2">
        <div className="flex flex-wrap items-center gap-2">
          <WorkflowStatusBadge status={detail.clinicalWorkflowStatus} />
          <Badge variant="neutral" mono>Tech: {detail.lifecycleStatus}</Badge>
          <Badge variant="neutral" mono>v{detail.workflowVersion}</Badge>
        </div>
        <h1 className="font-mono text-2xl font-semibold text-ink">
          {detail.patientPseudonym} — {detail.studyTitle ?? detail.studyType}
        </h1>
        <p className="text-xs text-ink-muted">
          Owner: {detail.ownerSubject} • Assigned Doctor: {detail.assignedDoctorSubject ?? 'Unassigned'} •
          AI runs persisted: {detail.predictionRunCount}
        </p>
      </section>

      {!detail.aiInferenceAvailable && (
        <div role="note" className="flex items-start gap-2 rounded-md border border-status-warning-border bg-status-warning-bg px-4 py-3 text-xs text-status-warning-fg">
          <ShieldAlert className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <p>{detail.aiAvailabilityNotice}</p>
        </div>
      )}

      {actionError && (
        <div role="alert" className="rounded-md border border-status-danger-border bg-status-danger-bg px-4 py-3 text-xs text-status-danger-fg">
          {actionError}
        </div>
      )}

      {/* Workflow Transitions */}
      <Card>
        <CardHeader>
          <CardTitle>Workflow Actions</CardTitle>
          <CardDescription>
            Allowed next actions are strictly enforced by the server-side clinical state machine and your assigned role.
          </CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          <div className="grid gap-3 sm:grid-cols-2">
            {detail.allowedNextActions.includes('SUBMIT_FOR_REVIEW') && isStaff && (
              <div>
                <Label htmlFor="assigned-doctor">Assigned doctor subject</Label>
                <Input
                  id="assigned-doctor"
                  value={doctorSubject}
                  onChange={(e) => setDoctorSubject(e.target.value)}
                  placeholder="e.g., dr-smith"
                />
              </div>
            )}
            <div>
              <Label htmlFor="workflow-note">Transition rationale / note</Label>
              <Input
                id="workflow-note"
                value={workflowNote}
                onChange={(e) => setWorkflowNote(e.target.value)}
                placeholder="Required for return, cancel, or revision"
              />
            </div>
          </div>

          <div className="flex flex-wrap gap-2">
            {detail.allowedNextActions.includes('SUBMIT_FOR_REVIEW') && (
              <Button
                size="sm"
                loading={actions.submitForReview.isPending}
                onClick={() =>
                  void runAction(() =>
                    actions.submitForReview.mutateAsync({
                      assignedDoctorSubject: doctorSubject || undefined,
                      note: workflowNote || undefined,
                      expectedWorkflowVersion: detail.workflowVersion,
                    }),
                  )
                }
              >
                <Send className="mr-1.5 size-3.5" /> Submit for Doctor Review
              </Button>
            )}
            {detail.allowedNextActions.includes('START_REVIEW') && (
              <Button
                size="sm"
                loading={actions.startReview.isPending}
                onClick={() =>
                  void runAction(() =>
                    actions.startReview.mutateAsync({
                      note: workflowNote || undefined,
                      expectedWorkflowVersion: detail.workflowVersion,
                    }),
                  )
                }
              >
                Start Doctor Review
              </Button>
            )}
            {detail.allowedNextActions.includes('RETURN_FOR_CORRECTION') && (
              <Button
                variant="outline"
                size="sm"
                disabled={!workflowNote.trim()}
                loading={actions.returnForCorrection.isPending}
                onClick={() =>
                  void runAction(() =>
                    actions.returnForCorrection.mutateAsync({
                      note: workflowNote,
                      expectedWorkflowVersion: detail.workflowVersion,
                    }),
                  )
                }
              >
                Return for Correction
              </Button>
            )}
            {detail.allowedNextActions.includes('RESUBMIT') && (
              <Button
                size="sm"
                loading={actions.resubmit.isPending}
                onClick={() =>
                  void runAction(() =>
                    actions.resubmit.mutateAsync({
                      note: workflowNote || undefined,
                      expectedWorkflowVersion: detail.workflowVersion,
                    }),
                  )
                }
              >
                Resubmit After Correction
              </Button>
            )}
            {detail.allowedNextActions.includes('CANCEL') && (
              <Button
                variant="outline"
                size="sm"
                disabled={!workflowNote.trim()}
                loading={actions.cancel.isPending}
                onClick={() =>
                  void runAction(() =>
                    actions.cancel.mutateAsync({
                      note: workflowNote,
                      expectedWorkflowVersion: detail.workflowVersion,
                    }),
                  )
                }
              >
                Cancel Submission
              </Button>
            )}
            {detail.allowedNextActions.includes('REQUEST_REVISION') && (
              <Button
                variant="outline"
                size="sm"
                disabled={!workflowNote.trim()}
                loading={actions.requestRevision.isPending}
                onClick={() =>
                  void runAction(() =>
                    actions.requestRevision.mutateAsync({
                      note: workflowNote,
                      expectedWorkflowVersion: detail.workflowVersion,
                    }),
                  )
                }
              >
                Request New Report Revision
              </Button>
            )}
          </div>
        </CardContent>
      </Card>

      {/* Doctor Report Authoring / Editing */}
      {isDoctor && (
        <Card>
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <CardTitle>Clinical Report Editor</CardTitle>
              {currentReport && canEditReport && draftOverride !== null && draftOverride.targetKey === currentReport.reportId && (
                <Button variant="outline" size="sm" onClick={() => setDraftOverride(null)}>
                  Reset to saved v{currentReport.versionNumber}
                </Button>
              )}
            </div>
            <CardDescription>
              Clinician-entered conclusions are persisted separately from any model-generated research analysis snapshot.
            </CardDescription>
          </CardHeader>
          <CardContent className="space-y-4">
            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <Label htmlFor="rep-title">Report Title</Label>
                <Input id="rep-title" value={reportTitle} onChange={(e) => updateDraftField('reportTitle', e.target.value)} />
              </div>
              <div>
                <Label htmlFor="rep-disp">AI Review Disposition</Label>
                <select
                  id="rep-disp"
                  className="mt-1 flex h-10 w-full rounded-md border border-border bg-panel px-3 py-2 text-sm text-ink"
                  value={aiDisposition}
                  onChange={(e) => updateDraftField('aiDisposition', e.target.value as AiReviewDisposition)}
                >
                  <option value="NO_AI_RUN_AVAILABLE">No AI run available</option>
                  <option value="REVIEWED_AGREED">Reviewed — agreed with research data</option>
                  <option value="REVIEWED_MODIFIED">Reviewed — modified conclusions</option>
                  <option value="REVIEWED_OVERRIDDEN">Reviewed — overridden AI data</option>
                  <option value="REVIEWED_INSUFFICIENT_QUALITY">Reviewed — insufficient signal quality</option>
                </select>
              </div>
            </div>

            <div>
              <Label htmlFor="rep-ind">Clinical Indication</Label>
              <textarea
                id="rep-ind"
                rows={2}
                className="mt-1 w-full rounded-md border border-border bg-panel p-2.5 text-sm text-ink"
                value={clinicalIndication}
                onChange={(e) => updateDraftField('clinicalIndication', e.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="rep-findings">Study Findings & Notes (Internal Clinician)</Label>
              <textarea
                id="rep-findings"
                rows={3}
                className="mt-1 w-full rounded-md border border-border bg-panel p-2.5 text-sm text-ink"
                value={studyFindingsNotes}
                onChange={(e) => updateDraftField('studyFindingsNotes', e.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="rep-conclusion">Clinician Conclusion (Required for Approval)</Label>
              <textarea
                id="rep-conclusion"
                rows={3}
                className="mt-1 w-full rounded-md border border-border bg-panel p-2.5 text-sm text-ink"
                value={clinicianConclusion}
                onChange={(e) => updateDraftField('clinicianConclusion', e.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="rep-rec">Recommendations</Label>
              <textarea
                id="rep-rec"
                rows={2}
                className="mt-1 w-full rounded-md border border-border bg-panel p-2.5 text-sm text-ink"
                value={recommendations}
                onChange={(e) => updateDraftField('recommendations', e.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="rep-patient">Patient-Facing Summary (Shown Upon Explicit Release)</Label>
              <textarea
                id="rep-patient"
                rows={3}
                className="mt-1 w-full rounded-md border border-border bg-panel p-2.5 text-sm text-ink"
                value={patientFacingSummary}
                onChange={(e) => updateDraftField('patientFacingSummary', e.target.value)}
              />
            </div>

            <div className="flex flex-wrap gap-2">
              {canCreateNewReport && (
                <Button
                  size="sm"
                  loading={actions.createReport.isPending}
                  onClick={() =>
                    void runAction(() =>
                      actions.createReport.mutateAsync({
                        reportTitle,
                        clinicalIndication: clinicalIndication || undefined,
                        studyFindingsNotes: studyFindingsNotes || undefined,
                        clinicianConclusion: clinicianConclusion || undefined,
                        recommendations: recommendations || undefined,
                        patientFacingSummary: patientFacingSummary || undefined,
                        aiReviewDisposition: aiDisposition,
                      }),
                      () => setDraftOverride(null),
                    )
                  }
                  leftIcon={<FilePlus2 className="size-3.5" />}
                >
                  Create New Report Version
                </Button>
              )}
              {canEditReport && currentReport && (
                <Button
                  size="sm"
                  loading={actions.updateReport.isPending}
                  onClick={() =>
                    void runAction(() =>
                      actions.updateReport.mutateAsync({
                        reportId: currentReport.reportId,
                        body: {
                          reportTitle,
                          clinicalIndication: clinicalIndication || undefined,
                          studyFindingsNotes: studyFindingsNotes || undefined,
                          clinicianConclusion: clinicianConclusion || undefined,
                          recommendations: recommendations || undefined,
                          patientFacingSummary: patientFacingSummary || undefined,
                          aiReviewDisposition: aiDisposition,
                          expectedVersionLock: currentReport.versionLock,
                        },
                      }),
                      () => setDraftOverride(null),
                    )
                  }
                >
                  Save Draft v{currentReport.versionNumber}
                </Button>
              )}
            </div>

            {canEditReport && currentReport && detail.allowedNextActions.includes('APPROVE') && (
              <div className="grid gap-3 border-t border-border pt-4 sm:grid-cols-2">
                {draftOverride !== null && draftOverride.targetKey === currentReport.reportId && (
                  <p role="alert" className="sm:col-span-2 rounded-md border border-status-warning-border bg-status-warning-bg px-3 py-2 text-xs text-status-warning-fg">
                    Save or reset your unsaved draft edits before approving so the locked report matches your changes.
                  </p>
                )}
                <div className="space-y-2">
                  <Label htmlFor="rep-attest">Approval attestation</Label>
                  <Input
                    id="rep-attest"
                    value={attestation}
                    onChange={(e) => setAttestation(e.target.value)}
                    placeholder="Optional clinician sign-off note"
                  />
                  <Button
                    size="sm"
                    disabled={draftOverride !== null && draftOverride.targetKey === currentReport.reportId}
                    loading={actions.approveReport.isPending}
                    onClick={() =>
                      void runAction(() =>
                        actions.approveReport.mutateAsync({
                          reportId: currentReport.reportId,
                          body: {
                            attestation: attestation || undefined,
                            expectedVersionLock: currentReport.versionLock,
                            expectedWorkflowVersion: detail.workflowVersion,
                          },
                        }),
                        () => setAttestation(''),
                      )
                    }
                    leftIcon={<CheckCircle2 className="size-3.5" />}
                  >
                    Approve & Lock Report v{currentReport.versionNumber}
                  </Button>
                </div>

                <div className="space-y-2">
                  <Label htmlFor="rep-reject">Rejection reason</Label>
                  <Input
                    id="rep-reject"
                    value={rejectReason}
                    onChange={(e) => setRejectReason(e.target.value)}
                    placeholder="Required to reject"
                  />
                  <Button
                    variant="outline"
                    size="sm"
                    disabled={!rejectReason.trim()}
                    loading={actions.rejectReport.isPending}
                    onClick={() =>
                      void runAction(() =>
                        actions.rejectReport.mutateAsync({
                          reportId: currentReport.reportId,
                          body: {
                            reason: rejectReason,
                            expectedVersionLock: currentReport.versionLock,
                            expectedWorkflowVersion: detail.workflowVersion,
                          },
                        }),
                        () => setRejectReason(''),
                      )
                    }
                    leftIcon={<XCircle className="size-3.5" />}
                  >
                    Reject Report v{currentReport.versionNumber}
                  </Button>
                </div>
              </div>
            )}

            {isDoctor &&
              currentReport?.reportStatus === 'APPROVED' &&
              detail.allowedNextActions.includes('RELEASE') && (
                <div className="border-t border-border pt-4">
                  <Button
                    size="sm"
                    loading={actions.releaseReport.isPending}
                    onClick={() =>
                      void runAction(() =>
                        actions.releaseReport.mutateAsync({
                          reportId: currentReport.reportId,
                          body: {
                            expectedVersionLock: currentReport.versionLock,
                            expectedWorkflowVersion: detail.workflowVersion,
                          },
                        }),
                      )
                    }
                    leftIcon={<Send className="size-3.5" />}
                  >
                    Explicitly Release v{currentReport.versionNumber} to Patient Portal
                  </Button>
                </div>
              )}
          </CardContent>
        </Card>
      )}

      {/* Version History */}
      <Card>
        <CardHeader>
          <div className="flex items-center gap-2">
            <History className="size-4 text-accent" aria-hidden="true" />
            <CardTitle>Report Version History ({detail.reports.length})</CardTitle>
          </div>
          <CardDescription>Approved and released versions are immutable. Corrections create new versions.</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          {detail.reports.length === 0 && (
            <p className="text-sm text-ink-muted">No clinical report versions created yet.</p>
          )}
          {detail.reports.map((r) => (
            <article key={r.reportId} className="space-y-3 rounded-lg border border-border bg-subtle/40 p-4 text-xs">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-2">
                  <Badge variant="neutral" mono>v{r.versionNumber}</Badge>
                  <ReportStatusBadge status={r.reportStatus} />
                  {r.currentVersion && <Badge variant="neutral">Current</Badge>}
                  <span className="font-semibold text-ink">{r.reportTitle}</span>
                </div>
                {r.pdfAvailable && (
                  <Button
                    variant="outline"
                    size="sm"
                    loading={downloadingId === r.reportId}
                    onClick={() => void handleDownloadPdf(r)}
                    leftIcon={<Download className="size-3.5" />}
                  >
                    PDF
                  </Button>
                )}
              </div>

              <div className="grid gap-3 md:grid-cols-2">
                <div className="rounded-md border border-border bg-panel p-3">
                  <p className="font-semibold text-ink-muted uppercase">Clinician conclusion</p>
                  <p className="mt-1 whitespace-pre-wrap text-ink">{r.clinicianConclusion ?? 'Not entered yet.'}</p>
                  {r.patientFacingSummary && (
                    <>
                      <p className="mt-2 font-semibold text-ink-muted uppercase">Patient-facing summary</p>
                      <p className="mt-1 whitespace-pre-wrap text-ink">{r.patientFacingSummary}</p>
                    </>
                  )}
                </div>

                <div className="rounded-md border border-border bg-panel p-3">
                  <p className="font-semibold text-ink-muted uppercase">AI Research Provenance (Separate)</p>
                  {r.aiOutputSnapshot ? (
                    <dl className="mt-1 space-y-1 text-ink-secondary">
                      <div>Model: <span className="font-mono text-ink">{r.aiOutputSnapshot.modelTag ?? '—'}</span></div>
                      <div>Job Status: <span className="font-mono text-ink">{r.aiOutputSnapshot.jobStatus}</span></div>
                      <div>Output SHA: <span className="font-mono">{r.aiOutputSnapshot.outputNpzSha256?.slice(0, 16) ?? '—'}</span></div>
                    </dl>
                  ) : (
                    <p className="mt-1 text-ink-muted">No AI prediction run attached (clinician-only review).</p>
                  )}
                  <p className="mt-2 text-[11px] text-ink-muted">
                    Linked assets in snapshot: {r.assetSnapshot.length}
                  </p>
                </div>
              </div>

              <div className="flex flex-wrap gap-4 text-[11px] text-ink-muted">
                <span>Created by {r.createdBySubject} ({formatUtcTimestamp(r.createdAt)})</span>
                {r.approvedBySubject && <span>Approved by {r.approvedBySubject} ({formatUtcTimestamp(r.approvedAt)})</span>}
                {r.releasedBySubject && <span>Released by {r.releasedBySubject} ({formatUtcTimestamp(r.releasedAt)})</span>}
                {r.reportSha256 && <span className="font-mono">SHA-256: {r.reportSha256.slice(0, 16)}…</span>}
              </div>
            </article>
          ))}
        </CardContent>
      </Card>

      {/* Clinical Notes & Audit Trail */}
      <Card>
        <CardHeader>
          <CardTitle>Audit Trail & Clinical Notes ({detail.events.length})</CardTitle>
        </CardHeader>
        <CardContent className="space-y-4">
          {isDoctor && (
            <div className="flex flex-wrap gap-2">
              <Input
                value={noteText}
                onChange={(e) => setNoteText(e.target.value)}
                placeholder="Add immutable clinical review note..."
                className="flex-1"
              />
              <Button
                variant="outline"
                size="sm"
                disabled={!noteText.trim()}
                loading={actions.addNote.isPending}
                onClick={() =>
                  void runAction(() =>
                    actions.addNote.mutateAsync({ note: noteText }),
                  )
                }
                leftIcon={<MessageSquarePlus className="size-3.5" />}
              >
                Add Note
              </Button>
            </div>
          )}

          {detail.events.length === 0 ? (
            <p className="text-sm text-ink-muted">No clinical workflow events recorded yet.</p>
          ) : (
            <ul className="space-y-2 text-xs">
              {detail.events.map((ev) => (
                <li key={ev.eventId} className="rounded-md border border-border bg-subtle/40 p-3">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-mono font-semibold text-ink">{ev.eventType}</span>
                    <span className="text-ink-muted">{formatUtcTimestamp(ev.createdAt)}</span>
                  </div>
                  {(ev.fromStatus || ev.toStatus) && (
                    <p className="mt-1 text-ink-secondary">
                      {ev.fromStatus ?? '—'} → {ev.toStatus ?? '—'}
                    </p>
                  )}
                  {ev.clinicalNote && <p className="mt-1 whitespace-pre-wrap text-ink">{ev.clinicalNote}</p>}
                  <p className="mt-1 text-[11px] text-ink-muted">
                    {ev.actorSubject} ({ev.actorRole})
                  </p>
                </li>
              ))}
            </ul>
          )}
        </CardContent>
      </Card>
    </div>
  );
}

export default ClinicalStudyReviewPage;
