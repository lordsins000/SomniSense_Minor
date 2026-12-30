import { Link } from 'react-router';
import {
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Circle,
  Lock,
} from 'lucide-react';
import { cn } from '@/lib/cn';
import { Badge, Button, Card, CardContent } from '@/components/ui';

export type StepState = 'done' | 'current' | 'warning' | 'blocked' | 'upcoming';

export interface WorkflowStepItem {
  id: string;
  label: string;
  state: StepState;
  detail: string;
}

export interface StudyWorkflowStepperProps {
  sessionId: string;
  patientPseudonym: string;
  hasAssets: boolean;
  assetCount: number;
  needsMappingCount: number;
  validationReady: boolean;
  validationBlockedReason?: string | null;
  isFinalized: boolean;
  hasQualityCheck: boolean;
  qualityPassLabel?: string | null;
  hasCompletedRun: boolean;
  runStatusLabel?: string | null;
  runtimeReady: boolean;
  clinicalWorkflowStatus?: string | null;
  canModify: boolean;
  onFocusUpload?: () => void;
  onTriggerFinalize?: () => void;
}

function stepBadgeClasses(state: StepState): string {
  switch (state) {
    case 'done':
      return 'border-status-success-border bg-status-success-bg text-status-success-fg';
    case 'current':
      return 'border-accent bg-accent-soft text-accent ring-2 ring-accent/20';
    case 'warning':
      return 'border-status-warning-border bg-status-warning-bg text-status-warning-fg';
    case 'blocked':
      return 'border-status-danger-border bg-status-danger-bg text-status-danger-fg';
    default:
      return 'border-border bg-subtle text-ink-muted';
  }
}

export function StudyWorkflowStepper({
  sessionId,
  patientPseudonym,
  hasAssets,
  assetCount,
  needsMappingCount,
  validationReady,
  validationBlockedReason,
  isFinalized,
  hasQualityCheck,
  qualityPassLabel,
  hasCompletedRun,
  runStatusLabel,
  runtimeReady,
  clinicalWorkflowStatus,
  canModify,
  onFocusUpload,
  onTriggerFinalize,
}: StudyWorkflowStepperProps) {
  const wf = clinicalWorkflowStatus ?? 'DRAFT';
  const reviewStarted =
    wf === 'AWAITING_DOCTOR_REVIEW' ||
    wf === 'UNDER_REVIEW' ||
    wf === 'RETURNED_FOR_CORRECTION' ||
    wf === 'APPROVED' ||
    wf === 'RELEASED' ||
    wf === 'REJECTED';
  const reviewDone = wf === 'APPROVED' || wf === 'RELEASED';

  const steps: WorkflowStepItem[] = [
    { id: 'participant', label: 'Participant', state: 'done', detail: patientPseudonym },
    { id: 'details', label: 'Study Details', state: 'done', detail: 'Created' },
    {
      id: 'upload',
      label: 'Upload',
      state: hasAssets ? 'done' : 'current',
      detail: hasAssets ? `${assetCount} file(s)` : 'Add WAV + SpO₂',
    },
    {
      id: 'validation',
      label: 'Validation',
      state: !hasAssets
        ? 'upcoming'
        : needsMappingCount > 0
          ? 'warning'
          : validationReady
            ? 'done'
            : 'blocked',
      detail: !hasAssets
        ? 'Pending upload'
        : needsMappingCount > 0
          ? `${needsMappingCount} to map`
          : validationReady
            ? 'Ready'
            : 'Fix issues',
    },
    {
      id: 'finalization',
      label: 'Finalization',
      state: isFinalized
        ? 'done'
        : validationReady && hasAssets
          ? 'current'
          : 'upcoming',
      detail: isFinalized ? 'Locked' : 'Lock inputs',
    },
    {
      id: 'quality',
      label: 'Quality Check',
      state: hasQualityCheck ? 'done' : isFinalized ? 'current' : 'upcoming',
      detail: hasQualityCheck ? (qualityPassLabel ?? 'Assessed') : 'Run SQE',
    },
    {
      id: 'analysis',
      label: 'AI Analysis',
      state: hasCompletedRun
        ? 'done'
        : isFinalized && hasQualityCheck
          ? runtimeReady
            ? 'current'
            : 'warning'
          : 'upcoming',
      detail: hasCompletedRun
        ? 'Completed'
        : runStatusLabel ?? (runtimeReady ? 'P6B ready' : 'Check runtime'),
    },
    {
      id: 'results',
      label: 'Results',
      state: hasCompletedRun ? 'done' : 'upcoming',
      detail: hasCompletedRun ? 'View timeline' : 'Awaiting run',
    },
    {
      id: 'review',
      label: 'Review',
      state: reviewDone ? 'done' : reviewStarted ? 'current' : hasCompletedRun ? 'current' : 'upcoming',
      detail: wf.replace(/_/g, ' ').toLowerCase(),
    },
  ];

  // Determine the single clearest "Next Action" prompt
  let nextTitle = 'Study complete';
  let nextDescription = 'This study has a completed doctor-reviewed report.';
  let nextTone: 'info' | 'warning' | 'danger' | 'success' = 'success';
  let nextAction: React.ReactNode = (
    <Button asChild variant="outline" size="sm" rightIcon={<ArrowRight className="size-3.5" />}>
      <Link to={`/clinical-review/${encodeURIComponent(sessionId)}`}>Open Report &amp; Review</Link>
    </Button>
  );

  if (!hasAssets) {
    nextTone = 'info';
    nextTitle = 'Step 3 of 9 — Upload your recording files';
    nextDescription = 'Add both required files: Respiratory Audio (PCM16 WAV) and Oxygen Saturation (1 Hz SpO₂ CSV). Heart Rate CSV and JSON annotations are optional and not consumed by P6B.';
    nextAction = canModify && onFocusUpload ? (
      <Button variant="primary" size="sm" onClick={onFocusUpload} rightIcon={<ArrowRight className="size-3.5" />}>
        Go to Upload
      </Button>
    ) : null;
  } else if (needsMappingCount > 0) {
    nextTone = 'warning';
    nextTitle = 'Step 4 of 9 — Confirm channel mapping';
    nextDescription = `${needsMappingCount} uploaded file(s) need manual channel or column confirmation before this study can be finalized.`;
    nextAction = canModify && onFocusUpload ? (
      <Button variant="secondary" size="sm" onClick={onFocusUpload}>
        Review File Mapping
      </Button>
    ) : null;
  } else if (!validationReady) {
    nextTone = 'danger';
    nextTitle = 'Step 4 of 9 — Resolve required input issues';
    nextDescription = validationBlockedReason ?? 'Upload both valid Respiratory Audio (WAV) and SpO₂ (1 Hz CSV) files to unlock finalization.';
    nextAction = canModify && onFocusUpload ? (
      <Button variant="primary" size="sm" onClick={onFocusUpload}>
        Upload Corrected File
      </Button>
    ) : null;
  } else if (!isFinalized) {
    nextTone = 'info';
    nextTitle = 'Step 5 of 9 — Finalize study inputs';
    nextDescription = 'Required WAV and SpO₂ files passed validation. Finalize to lock immutable SHA-256 checksums and enable quality checks and P6B analysis.';
    nextAction = canModify && onTriggerFinalize ? (
      <Button variant="primary" size="sm" onClick={onTriggerFinalize} leftIcon={<Lock className="size-3.5" />}>
        Finalize Recording
      </Button>
    ) : null;
  } else if (!hasQualityCheck) {
    nextTone = 'info';
    nextTitle = 'Step 6 of 9 — Run recording quality assessment';
    nextDescription = 'Finalized inputs are locked. Run the signal quality check before starting P6B analysis.';
    nextAction = (
      <Button asChild variant="primary" size="sm" rightIcon={<ArrowRight className="size-3.5" />}>
        <Link to={`/signal-quality?sessionId=${encodeURIComponent(sessionId)}`}>Run Quality Check</Link>
      </Button>
    );
  } else if (!hasCompletedRun) {
    nextTone = runtimeReady ? 'info' : 'warning';
    nextTitle = 'Step 7 of 9 — Run P6B analysis';
    nextDescription = runtimeReady
      ? 'Quality check is complete and the verified P6B runtime is ready. Start analysis to generate synchronized results.'
      : 'Quality check is complete, but the P6B inference runtime is not currently reporting READY.';
    nextAction = (
      <Button asChild variant="primary" size="sm" rightIcon={<ArrowRight className="size-3.5" />}>
        <Link to={`/inference-runs?sessionId=${encodeURIComponent(sessionId)}`}>Open AI Analysis</Link>
      </Button>
    );
  } else if (!reviewDone) {
    nextTone = 'info';
    nextTitle = reviewStarted ? 'Step 9 of 9 — Doctor review in progress' : 'Steps 8–9 — Inspect results & submit for doctor review';
    nextDescription = reviewStarted
      ? `Current review workflow status: ${wf.replace(/_/g, ' ')}. Open the review workspace to add notes, approve, return, or release.`
      : 'P6B analysis completed with verified provenance. Explore the results timeline or send the study to a doctor for review.';
    nextAction = (
      <div className="flex flex-wrap gap-2">
        <Button asChild variant="outline" size="sm">
          <Link to={`/event-analysis?sessionId=${encodeURIComponent(sessionId)}`}>View Results</Link>
        </Button>
        <Button asChild variant="primary" size="sm" rightIcon={<ArrowRight className="size-3.5" />}>
          <Link to={`/clinical-review/${encodeURIComponent(sessionId)}`}>Doctor Review</Link>
        </Button>
      </div>
    );
  }

  const nextBorder =
    nextTone === 'danger'
      ? 'border-status-danger-border bg-status-danger-bg/60'
      : nextTone === 'warning'
        ? 'border-status-warning-border bg-status-warning-bg/60'
        : nextTone === 'success'
          ? 'border-status-success-border bg-status-success-bg/60'
          : 'border-accent-border bg-accent-soft/60';

  return (
    <Card as="section" aria-label="Guided study workflow" className="overflow-hidden">
      <CardContent className="space-y-4 p-4 sm:p-5">
        <div className="overflow-x-auto pb-1">
          <ol className="flex min-w-max items-stretch gap-1.5" aria-label="Study progress steps">
            {steps.map((step, index) => (
              <li
                key={step.id}
                aria-current={step.state === 'current' ? 'step' : undefined}
                className="flex items-center gap-1.5"
              >
                <div
                  className={cn(
                    'flex min-w-[6.5rem] flex-col rounded-md border px-2.5 py-2 text-left transition-colors',
                    stepBadgeClasses(step.state),
                  )}
                >
                  <div className="flex items-center gap-1.5 text-[11px] font-semibold">
                    {step.state === 'done' ? (
                      <CheckCircle2 className="size-3.5 shrink-0" aria-hidden="true" />
                    ) : step.state === 'warning' || step.state === 'blocked' ? (
                      <AlertTriangle className="size-3.5 shrink-0" aria-hidden="true" />
                    ) : (
                      <Circle className="size-3 shrink-0" aria-hidden="true" />
                    )}
                    <span className="truncate">{index + 1}. {step.label}</span>
                  </div>
                  <span className="mt-0.5 truncate pl-5 text-[10px] opacity-85">{step.detail}</span>
                </div>
                {index < steps.length - 1 && (
                  <ArrowRight className="size-3 shrink-0 text-ink-muted" aria-hidden="true" />
                )}
              </li>
            ))}
          </ol>
        </div>

        <div className={cn('flex flex-wrap items-center justify-between gap-3 rounded-lg border px-4 py-3', nextBorder)}>
          <div className="min-w-0 flex-1 space-y-0.5">
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant={nextTone === 'info' ? 'info' : nextTone}>Next Step</Badge>
              <p className="text-sm font-semibold text-ink">{nextTitle}</p>
            </div>
            <p className="text-xs leading-relaxed text-ink-secondary">{nextDescription}</p>
          </div>
          {nextAction && <div className="shrink-0">{nextAction}</div>}
        </div>
      </CardContent>
    </Card>
  );
}
