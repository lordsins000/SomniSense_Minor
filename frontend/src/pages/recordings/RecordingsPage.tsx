import { useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router';
import { ArrowRight, FileAudio, FolderPlus, Info, RefreshCw, Search } from 'lucide-react';
import type { CohortOrigin } from '@/types/api';
import { useSessionsQuery } from '@/hooks';
import { useAuth } from '@/lib/auth';
import { COHORT_ORIGINS, formatDurationSeconds } from '@/lib/recordings';
import { CreateSessionDialog, ProvenanceBadge } from '@/components/recordings';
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
  Input,
  Label,
  LoadingState,
} from '@/components/ui';

type FinalizationFilter = 'ALL' | 'FINALIZED' | 'UNFINALIZED';

export function RecordingsPage() {
  const navigate = useNavigate();
  const { hasRole } = useAuth();
  const canCreateSessions = hasRole('researcher_analyst');

  const sessionsQuery = useSessionsQuery(true);
  const [createDialogOpen, setCreateDialogOpen] = useState(false);
  const [searchText, setSearchText] = useState('');
  const [cohortFilter, setCohortFilter] = useState<'ALL' | CohortOrigin>('ALL');
  const [finalizationFilter, setFinalizationFilter] = useState<FinalizationFilter>('ALL');

  const allSessions = useMemo(() => sessionsQuery.data ?? [], [sessionsQuery.data]);

  const filteredSessions = useMemo(() => {
    const query = searchText.trim().toLowerCase();
    return allSessions.filter((session) => {
      if (cohortFilter !== 'ALL' && session.cohortOrigin !== cohortFilter) return false;
      const isFinalized = session.finalizedAt !== null;
      if (finalizationFilter === 'FINALIZED' && !isFinalized) return false;
      if (finalizationFilter === 'UNFINALIZED' && isFinalized) return false;
      if (query.length > 0) {
        return (
          session.patientPseudonym.toLowerCase().includes(query) ||
          session.sessionId.toLowerCase().includes(query) ||
          session.ownerSubject.toLowerCase().includes(query)
        );
      }
      return true;
    });
  }, [allSessions, cohortFilter, finalizationFilter, searchText]);

  const hasActiveFilter =
    searchText.trim().length > 0 || cohortFilter !== 'ALL' || finalizationFilter !== 'ALL';

  return (
    <div className="ss-fade-in space-y-6">
      <section aria-labelledby="recordings-heading" className="space-y-3">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div className="space-y-1">
            <h1 id="recordings-heading" className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
              Studies &amp; Uploads
            </h1>
            <p className="max-w-2xl text-sm text-ink-secondary">
              Create a new study, upload and validate recording files, and guide each study through quality checks, P6B analysis, and doctor review.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              loading={sessionsQuery.isFetching}
              onClick={() => void sessionsQuery.refetch()}
              leftIcon={<RefreshCw className="size-3.5" />}
            >
              Refresh
            </Button>

            {canCreateSessions && (
              <Button
                variant="primary"
                size="sm"
                onClick={() => setCreateDialogOpen(true)}
                leftIcon={<FolderPlus className="size-4" />}
              >
                New Study
              </Button>
            )}
          </div>
        </div>

        {!canCreateSessions && (
          <div className="flex items-start gap-2 rounded-md border border-status-info-border bg-status-info-bg px-3.5 py-2.5 text-xs text-status-info-fg">
            <Info className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <span>
              Read-only view: creating studies, uploading files, and finalizing require an owning researcher account.
            </span>
          </div>
        )}
      </section>

      <Card as="section" aria-labelledby="filters-heading">
        <CardHeader className="pb-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <CardTitle id="filters-heading" className="text-sm font-semibold">Filter Studies</CardTitle>
              <CardDescription className="text-xs">Search by participant ID, study ID, or owner.</CardDescription>
            </div>
            {sessionsQuery.isSuccess && (
              <Badge variant="neutral" mono>
                {filteredSessions.length} of {allSessions.length}
              </Badge>
            )}
          </div>
        </CardHeader>
        <CardContent>
          <div className="grid gap-4 md:grid-cols-3">
            <div className="space-y-1.5">
              <Label htmlFor="recordings-search">Search</Label>
              <div className="relative">
                <Search className="pointer-events-none absolute top-2.5 left-3 size-4 text-ink-muted" aria-hidden="true" />
                <Input
                  id="recordings-search"
                  className="pl-9"
                  value={searchText}
                  onChange={(e) => setSearchText(e.target.value)}
                  placeholder="Participant ID or study…"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="recordings-cohort-filter">Source Cohort</Label>
              <select
                id="recordings-cohort-filter"
                value={cohortFilter}
                onChange={(e) => setCohortFilter(e.target.value as 'ALL' | CohortOrigin)}
                className="flex h-9 w-full rounded-md border border-border-control bg-panel px-3 py-1.5 text-sm text-ink shadow-xs focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
              >
                <option value="ALL">All Cohorts</option>
                {COHORT_ORIGINS.map((cohort) => (
                  <option key={cohort} value={cohort}>{cohort}</option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="recordings-finalized-filter">Study Status</Label>
              <select
                id="recordings-finalized-filter"
                value={finalizationFilter}
                onChange={(e) => setFinalizationFilter(e.target.value as FinalizationFilter)}
                className="flex h-9 w-full rounded-md border border-border-control bg-panel px-3 py-1.5 text-sm text-ink shadow-xs focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
              >
                <option value="ALL">All States</option>
                <option value="UNFINALIZED">Open / Unfinalized</option>
                <option value="FINALIZED">Finalized (Locked)</option>
              </select>
            </div>
          </div>
        </CardContent>
      </Card>

      {sessionsQuery.isLoading && (
        <LoadingState label="Loading studies" description="Fetching studies visible to your account." />
      )}

      {sessionsQuery.isError && (
        <ErrorState
          title={sessionsQuery.error.title}
          description={sessionsQuery.error.message}
          code={sessionsQuery.error.code}
          onRetry={() => void sessionsQuery.refetch()}
        />
      )}

      {sessionsQuery.isSuccess && filteredSessions.length === 0 && (
        <EmptyState
          icon={<FileAudio className="size-5" />}
          title={hasActiveFilter ? 'No studies match your filters' : 'No studies created yet'}
          description={
            hasActiveFilter
              ? 'Try clearing or adjusting your search criteria.'
              : canCreateSessions
                ? 'Start a new study to upload audio and SpO₂ recordings.'
                : 'No studies are currently shared with your account.'
          }
          action={
            hasActiveFilter ? (
              <Button
                variant="outline"
                size="sm"
                onClick={() => {
                  setSearchText('');
                  setCohortFilter('ALL');
                  setFinalizationFilter('ALL');
                }}
              >
                Clear Filters
              </Button>
            ) : canCreateSessions ? (
              <Button
                variant="primary"
                size="sm"
                onClick={() => setCreateDialogOpen(true)}
                leftIcon={<FolderPlus className="size-4" />}
              >
                New Study
              </Button>
            ) : undefined
          }
        />
      )}

      {sessionsQuery.isSuccess && filteredSessions.length > 0 && (
        <section aria-labelledby="sessions-list-heading" className="space-y-3">
          <h2 id="sessions-list-heading" className="text-base font-semibold text-ink">
            Studies ({filteredSessions.length})
          </h2>

          <ul role="list" className="space-y-2.5">
            {filteredSessions.map((session) => {
              const isFinalized = session.finalizedAt !== null;
              return (
                <li key={session.sessionId}>
                  <Card className="transition-all hover:border-accent-border hover:shadow-sm">
                    <CardContent className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between">
                      <div className="min-w-0 space-y-1.5">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="text-sm font-semibold text-ink">{session.patientPseudonym}</span>
                          <ProvenanceBadge cohortOrigin={session.cohortOrigin} />
                          <Badge variant={isFinalized ? 'success' : 'info'}>
                            {isFinalized ? 'Finalized' : 'Open for Uploads'}
                          </Badge>
                        </div>

                        <p className="text-xs text-ink-muted tabular-nums">
                          Duration: {formatDurationSeconds(session.durationSeconds)} · Created{' '}
                          {new Date(session.ingestedAt).toLocaleString()} · Owner:{' '}
                          <span className="font-mono text-ink-secondary">{session.ownerSubject}</span>
                        </p>
                      </div>

                      <Button
                        asChild
                        variant="outline"
                        size="sm"
                        className="shrink-0 self-start sm:self-center"
                        rightIcon={<ArrowRight className="size-3.5" />}
                      >
                        <Link to={`/recordings/${session.sessionId}`}>Open Study</Link>
                      </Button>
                    </CardContent>
                  </Card>
                </li>
              );
            })}
          </ul>
        </section>
      )}

      {canCreateSessions && (
        <CreateSessionDialog
          open={createDialogOpen}
          onOpenChange={setCreateDialogOpen}
          onCreated={(created) => {
            void navigate(`/recordings/${created.sessionId}`);
          }}
        />
      )}
    </div>
  );
}
