import { Link } from 'react-router';
import {
  Activity,
  ArrowRight,
  CheckCircle2,
  ClipboardCheck,
  Cpu,
  FileAudio,
  FlaskConical,
  ShieldAlert,
  ShieldCheck,
  Users,
} from 'lucide-react';
import { useModelsQuery, useSessionsQuery } from '@/hooks';
import { useClinicalReviewQueueQuery } from '@/hooks/useClinicalWorkflow';
import { useActiveModelRuntimeReadinessQuery } from '@/hooks/useStudyAssets';
import { useAuth } from '@/lib/auth';
import type { SomnisenseRole } from '@/types/api';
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
} from '@/components/ui';

interface ShortcutItem {
  path: string;
  title: string;
  description: string;
  icon: typeof FileAudio;
  roles: readonly SomnisenseRole[];
}

const SHORTCUTS: readonly ShortcutItem[] = [
  {
    path: '/recordings',
    title: 'Studies & Uploads',
    description: 'Create studies, upload WAV/CSV/JSON files, validate channels, and track readiness.',
    icon: FileAudio,
    roles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    path: '/patients',
    title: 'Participants',
    description: 'Manage pseudonymous participant records, portal links, and consent history.',
    icon: Users,
    roles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    path: '/clinical-review',
    title: 'Review Queue',
    description: 'Review assigned studies, author reports, approve, return, or release to participants.',
    icon: ClipboardCheck,
    roles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    path: '/signal-quality',
    title: 'Recording Quality',
    description: 'Inspect causal signal-quality assessments before running AI analysis.',
    icon: ShieldCheck,
    roles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    path: '/inference-runs',
    title: 'Processing Status',
    description: 'Dispatch verified P6B analysis runs and monitor execution progress.',
    icon: Cpu,
    roles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    path: '/event-analysis',
    title: 'Research Results',
    description: 'Inspect synchronized analysis timelines and event intervals.',
    icon: Activity,
    roles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    path: '/research',
    title: 'Research Models',
    description: 'View verified P6B bundle hashes, calibration lineage, and quality contracts.',
    icon: FlaskConical,
    roles: ['researcher_analyst', 'clinician_reviewer', 'ml_operator', 'system_admin'],
  },
  {
    path: '/admin',
    title: 'Administration',
    description: 'Manage users, roles, tenant memberships, participant links, and audit logs.',
    icon: ShieldAlert,
    roles: ['system_admin'],
  },
];

const WORKFLOW_STEPS = [
  'Participant',
  'Study Details',
  'Upload',
  'Validate',
  'Finalize',
  'Quality Check',
  'AI Analysis',
  'Results',
  'Review',
] as const;

export function OverviewPage() {
  const auth = useAuth();
  const isResearcher = auth.hasRole('researcher_analyst');
  const isDoctor = auth.hasRole('clinician_reviewer');
  const isAdmin = auth.hasRole('system_admin');
  const isMl = auth.hasRole('ml_operator');

  const canSeeSessions = auth.hasAnyRole(['researcher_analyst', 'clinician_reviewer']);
  const canSeeModels = auth.hasAnyRole(['researcher_analyst', 'clinician_reviewer', 'ml_operator', 'system_admin']);

  const sessions = useSessionsQuery(canSeeSessions);
  const models = useModelsQuery(canSeeModels);
  const reviewQueue = useClinicalReviewQueueQuery('ALL', canSeeSessions);
  const runtimeQuery = useActiveModelRuntimeReadinessQuery(canSeeModels);

  const greeting = auth.session?.displayName?.split(' ')[0] ?? 'Welcome';
  const shortcuts = SHORTCUTS.filter((item) => auth.hasAnyRole(item.roles));

  const pendingReviews = (reviewQueue.data ?? []).filter(
    (item) => item.clinicalWorkflowStatus === 'AWAITING_DOCTOR_REVIEW' || item.clinicalWorkflowStatus === 'UNDER_REVIEW',
  ).length;
  const releasedCount = (reviewQueue.data ?? []).filter(
    (item) => item.clinicalWorkflowStatus === 'RELEASED',
  ).length;
  const finalizedCount = (sessions.data ?? []).filter((s) => s.finalizedAt !== null).length;
  const runtimeReady = runtimeQuery.data?.ready === true;

  const headline = isAdmin && !isResearcher && !isDoctor
    ? 'Administration Dashboard'
    : isDoctor && !isResearcher
      ? 'Doctor Review Dashboard'
      : isMl && !isResearcher && !isDoctor
        ? 'Research & Model Operations'
        : `${greeting}, ready for your next study.`;

  const subtitle = isAdmin && !isResearcher && !isDoctor
    ? 'Manage accounts, roles, tenants, participant links, and immutable audit logs. Clinical review actions remain separated by role policy.'
    : isDoctor && !isResearcher
      ? 'Review assigned studies, inspect recording quality and P6B results, and control report approvals and participant release.'
      : isMl && !isResearcher && !isDoctor
        ? 'Monitor registered research models, live P6B runtime readiness, calibration metadata, and technical provenance.'
        : 'Follow the guided study workflow from participant setup through validated uploads, P6B analysis, and doctor review.';

  return (
    <div className="ss-fade-in space-y-6">
      <section className="ss-hero-surface rounded-2xl border border-border bg-panel px-5 py-7 shadow-xs sm:px-8 sm:py-8">
        <div className="flex flex-wrap items-center gap-2">
          <Badge variant="info">
            {isAdmin && !isResearcher && !isDoctor
              ? 'Administrator Workspace'
              : isDoctor && !isResearcher
                ? 'Doctor Workspace'
                : isMl && !isResearcher && !isDoctor
                  ? 'ML Analyst Workspace'
                  : 'Research Workspace'}
          </Badge>
          {runtimeQuery.data && (
            <Badge variant={runtimeReady ? 'success' : 'warning'} icon={runtimeReady ? <CheckCircle2 className="size-3" /> : undefined}>
              P6B Runtime: {runtimeReady ? 'Ready' : runtimeQuery.data.status}
            </Badge>
          )}
        </div>

        <h1 className="mt-3 text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
          {headline}
        </h1>
        <p className="mt-2 max-w-2xl text-sm leading-6 text-ink-secondary">{subtitle}</p>

        <div className="mt-6 flex flex-wrap gap-3">
          {isResearcher && (
            <Button asChild variant="primary" rightIcon={<ArrowRight className="size-4" />}>
              <Link to="/recordings">Open Studies &amp; Uploads</Link>
            </Button>
          )}
          {isDoctor && (
            <Button asChild variant={isResearcher ? 'secondary' : 'primary'} rightIcon={<ArrowRight className="size-4" />}>
              <Link to="/clinical-review">Open Review Queue</Link>
            </Button>
          )}
          {isAdmin && (
            <Button asChild variant={!isResearcher && !isDoctor ? 'primary' : 'secondary'} rightIcon={<ArrowRight className="size-4" />}>
              <Link to="/admin">Open Administration</Link>
            </Button>
          )}
          {isMl && !isResearcher && !isDoctor && (
            <Button asChild variant="primary" rightIcon={<ArrowRight className="size-4" />}>
              <Link to="/research">Inspect P6B Models</Link>
            </Button>
          )}
        </div>
      </section>

      <section aria-label="Workspace summary metrics" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {canSeeSessions && (
          <Card>
            <CardHeader className="border-b-0 pb-1">
              <CardDescription>Accessible studies</CardDescription>
              <CardTitle className="text-3xl tabular-nums">
                {sessions.isLoading ? '—' : sessions.error ? 'N/A' : sessions.data?.length ?? 0}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-ink-muted">
              {sessions.isSuccess ? `${finalizedCount} finalized` : 'Visible to your account'}
            </CardContent>
          </Card>
        )}

        {canSeeSessions && (
          <Card>
            <CardHeader className="border-b-0 pb-1">
              <CardDescription>Pending review</CardDescription>
              <CardTitle className="text-3xl tabular-nums">
                {reviewQueue.isLoading ? '—' : reviewQueue.error ? 'N/A' : pendingReviews}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-ink-muted">
              Awaiting or under doctor review
            </CardContent>
          </Card>
        )}

        {canSeeSessions && (
          <Card>
            <CardHeader className="border-b-0 pb-1">
              <CardDescription>Released reports</CardDescription>
              <CardTitle className="text-3xl tabular-nums">
                {reviewQueue.isLoading ? '—' : reviewQueue.error ? 'N/A' : releasedCount}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-ink-muted">
              Visible to linked participants
            </CardContent>
          </Card>
        )}

        {canSeeModels && (
          <Card>
            <CardHeader className="border-b-0 pb-1">
              <CardDescription>Research models</CardDescription>
              <CardTitle className="text-3xl tabular-nums">
                {models.isLoading ? '—' : models.error ? 'N/A' : models.data?.length ?? 0}
              </CardTitle>
            </CardHeader>
            <CardContent className="pt-0 text-xs text-ink-muted">
              {runtimeReady ? 'Active P6B bundle verified' : 'Check model registry for status'}
            </CardContent>
          </Card>
        )}
      </section>

      {isResearcher && (
        <Card as="section" aria-labelledby="guided-flow-heading">
          <CardHeader className="pb-3">
            <CardTitle id="guided-flow-heading" className="text-sm font-semibold">
              Guided Study Workflow
            </CardTitle>
            <CardDescription className="text-xs">
              Open any study to follow every step from participant setup to doctor review in one place.
            </CardDescription>
          </CardHeader>
          <CardContent className="pb-4">
            <ol className="flex flex-wrap items-center gap-1.5 text-xs">
              {WORKFLOW_STEPS.map((label, idx) => (
                <li key={label} className="flex items-center gap-1.5">
                  <span className="inline-flex items-center gap-1.5 rounded-full border border-border bg-subtle px-2.5 py-1 font-medium text-ink-secondary">
                    <span className="flex size-4 items-center justify-center rounded-full bg-accent-soft text-[10px] font-semibold text-accent">
                      {idx + 1}
                    </span>
                    {label}
                  </span>
                  {idx < WORKFLOW_STEPS.length - 1 && (
                    <ArrowRight className="size-3 shrink-0 text-ink-muted" aria-hidden="true" />
                  )}
                </li>
              ))}
            </ol>
          </CardContent>
        </Card>
      )}

      {(sessions.error || models.error || reviewQueue.error || runtimeQuery.error) && (
        <ErrorState
          title="Some workspace information could not be loaded"
          description="Retry the affected section or check your connection and account access."
          code="WORKSPACE_DATA_UNAVAILABLE"
          onRetry={() => {
            if (canSeeSessions) {
              void sessions.refetch();
              void reviewQueue.refetch();
            }
            if (canSeeModels) {
              void models.refetch();
              void runtimeQuery.refetch();
            }
          }}
        />
      )}
      {(sessions.isFetching || models.isFetching) && !sessions.data && !models.data && (
        <LoadingState label="Updating workspace information…" />
      )}

      <section aria-labelledby="tasks-heading">
        <div className="mb-3">
          <h2 id="tasks-heading" className="text-base font-semibold text-ink">
            Your workspace tools
          </h2>
          <p className="mt-0.5 text-xs text-ink-muted">
            Select a module available to your assigned account role.
          </p>
        </div>
        <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
          {shortcuts.map(({ path, title, description, icon: Icon }) => (
            <Link
              key={path}
              to={path}
              className="group rounded-lg focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              <Card className="h-full transition-all group-hover:border-accent-border group-hover:shadow-sm">
                <CardContent className="flex h-full items-start gap-4 p-5">
                  <span className="flex size-10 shrink-0 items-center justify-center rounded-lg border border-accent-border/60 bg-accent-soft text-accent">
                    <Icon className="size-5" aria-hidden="true" />
                  </span>
                  <span className="min-w-0">
                    <span className="font-semibold text-ink">{title}</span>
                    <span className="mt-1 block text-xs leading-5 text-ink-secondary">{description}</span>
                    <span className="mt-3 inline-flex items-center text-xs font-medium text-accent">
                      Open <ArrowRight className="ml-1 size-3.5 transition-transform group-hover:translate-x-0.5" aria-hidden="true" />
                    </span>
                  </span>
                </CardContent>
              </Card>
            </Link>
          ))}
        </div>
      </section>
    </div>
  );
}
