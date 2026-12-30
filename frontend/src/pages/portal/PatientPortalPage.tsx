import { useState } from 'react';
import { Link } from 'react-router';
import { FileText, HeartHandshake, Lock, ShieldCheck, UserRound } from 'lucide-react';
import { useOwnPatientConsentQuery } from '@/hooks';
import { useOwnReleasedReportsQuery } from '@/hooks/useClinicalWorkflow';
import { useAuth } from '@/lib/auth';
import { PatientConsentCard } from '@/components/portal';
import { PatientReleasedReportsSection } from '@/components/portal/PatientReleasedReportsSection';
import { cn } from '@/lib/cn';
import { Button, Card, CardContent, StatusBadge } from '@/components/ui';

type PortalTab = 'home' | 'reports' | 'participation' | 'privacy';

const TABS: readonly { id: PortalTab; label: string; icon: typeof HeartHandshake }[] = [
  { id: 'home', label: 'Home', icon: HeartHandshake },
  { id: 'reports', label: 'My Reports', icon: FileText },
  { id: 'participation', label: 'My Participation', icon: UserRound },
  { id: 'privacy', label: 'Consent & Privacy', icon: Lock },
];

export function PatientPortalPage() {
  const { session, hasRole } = useAuth();
  const [tab, setTab] = useState<PortalTab>('home');
  const isPatient = hasRole('patient');
  const consentQuery = useOwnPatientConsentQuery(isPatient);
  const consent = consentQuery.data;
  const isAllowed = isPatient && consent?.linked === true && consent.effectiveStatus === 'GRANTED';
  const reportsQuery = useOwnReleasedReportsQuery(isAllowed);
  const releasedCount = Array.isArray(reportsQuery.data) ? reportsQuery.data.length : 0;

  return (
    <div className="ss-fade-in space-y-6">
      <section className="ss-hero-surface rounded-2xl border border-border bg-panel p-5 shadow-xs sm:p-7">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="space-y-2">
            <div className="flex items-center gap-2">
              <span className="flex size-8 items-center justify-center rounded-lg bg-success-soft text-success">
                <HeartHandshake className="size-4" aria-hidden="true" />
              </span>
              <StatusBadge status="active" label="Participant Portal" />
            </div>
            <h1 className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
              Welcome back{session?.displayName ? `, ${session.displayName.split(' ')[0]}` : ''}.
            </h1>
            <p className="max-w-2xl text-sm leading-6 text-ink-secondary">
              Access reports explicitly released to you by a reviewing doctor and manage your data-sharing consent at any time.
            </p>
          </div>
          <Button asChild variant="outline" size="sm">
            <Link to="/settings">My Profile</Link>
          </Button>
        </div>
      </section>

      {/* Clean horizontal pill tab bar (never wraps icons above text) */}
      <nav aria-label="Participant portal sections" className="flex flex-wrap gap-2 pb-1">
        {TABS.map(({ id, label, icon: Icon }) => {
          const active = tab === id;
          return (
            <button
              key={id}
              type="button"
              aria-current={active ? 'page' : undefined}
              onClick={() => setTab(id)}
              className={cn(
                'inline-flex min-h-10 shrink-0 flex-row items-center gap-2 whitespace-nowrap rounded-lg border px-3.5 py-2 text-sm font-medium transition-colors',
                'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus',
                active
                  ? 'border-accent-border bg-accent-soft text-accent shadow-xs'
                  : 'border-border bg-panel text-ink-secondary hover:bg-subtle hover:text-ink',
              )}
            >
              <Icon className="size-4 shrink-0" aria-hidden="true" />
              <span>{label}</span>
            </button>
          );
        })}
      </nav>

      {tab === 'home' && (
        <div className="space-y-5">
          <div className="grid gap-4 sm:grid-cols-3">
            <Card>
              <CardContent className="p-5">
                <p className="text-xs font-medium text-ink-muted">Released reports</p>
                <p className="mt-1.5 text-3xl font-semibold text-ink tabular-nums">
                  {!isAllowed ? '—' : reportsQuery.isLoading ? '…' : reportsQuery.isError ? 'Unavailable' : releasedCount}
                </p>
                <p className="mt-1 text-xs text-ink-muted">Clinician-approved &amp; shared</p>
              </CardContent>
            </Card>
            <Card>
              <CardContent className="p-5">
                <p className="text-xs font-medium text-ink-muted">Sharing consent</p>
                <div className="mt-2">
                  <StatusBadge
                    status={consent?.effectiveStatus === 'GRANTED' ? 'active' : 'warning'}
                    label={consent?.effectiveStatus === 'GRANTED' ? 'Active' : consentQuery.isLoading ? 'Checking' : 'Not active'}
                  />
                </div>
                <p className="mt-2 text-xs text-ink-muted">You can withdraw anytime</p>
              </CardContent>
            </Card>
            <Card>
              <CardContent className="p-5">
                <p className="text-xs font-medium text-ink-muted">Account link</p>
                <div className="mt-2">
                  <StatusBadge
                    status={consent?.linked ? 'active' : 'planned'}
                    label={consent?.linked ? 'Connected' : consentQuery.isLoading ? 'Checking' : 'Pending link'}
                  />
                </div>
                <p className="mt-2 text-xs text-ink-muted">Managed by your study team</p>
              </CardContent>
            </Card>
          </div>

          {!consentQuery.isLoading && !consentQuery.isError && !consent?.linked && (
            <Card>
              <CardContent className="flex items-start gap-3 p-5">
                <Lock className="mt-0.5 size-5 shrink-0 text-status-warning-fg" aria-hidden="true" />
                <div>
                  <h2 className="text-base font-semibold text-ink">Portal account not yet linked</h2>
                  <p className="mt-1 text-sm text-ink-secondary">
                    Your administrator must link this sign-in to a participant record before reports and consent controls become available.
                  </p>
                </div>
              </CardContent>
            </Card>
          )}

          <Card>
            <CardContent className="flex flex-wrap items-center justify-between gap-4 p-5">
              <div>
                <h2 className="text-base font-semibold text-ink">View your released reports</h2>
                <p className="mt-1 text-sm text-ink-secondary">
                  Only reports reviewed, approved, and explicitly released by a doctor appear in your portal. Unreviewed automated outputs are never shown here.
                </p>
              </div>
              <Button variant="primary" size="sm" onClick={() => setTab('reports')}>
                Open My Reports
              </Button>
            </CardContent>
          </Card>

          <PatientConsentCard
            consent={consent}
            isLoading={consentQuery.isLoading}
            isFetching={consentQuery.isFetching}
            error={consentQuery.error}
            onRetry={() => void consentQuery.refetch()}
          />
        </div>
      )}

      {tab === 'reports' && (
        <PatientReleasedReportsSection
          enabled={isAllowed}
          linked={consent?.linked ?? false}
          effectiveConsentStatus={consent?.effectiveStatus}
          consentLoading={consentQuery.isLoading}
          consentError={consentQuery.isError}
        />
      )}

      {tab === 'participation' && (
        <div className="space-y-4">
          <Card>
            <CardContent className="space-y-3 p-5">
              <h2 className="text-base font-semibold text-ink">My Research Participation</h2>
              <p className="text-sm leading-6 text-ink-secondary">
                Your recordings are uploaded and verified by your authorized study team. After a reviewing doctor finishes their evaluation, released reports appear automatically under <strong>My Reports</strong>.
              </p>
              <dl className="grid gap-3 border-t border-border pt-3 text-xs sm:grid-cols-2">
                <div>
                  <dt className="text-ink-muted">Portal Account Link</dt>
                  <dd className="mt-1 font-medium text-ink">{consent?.linked ? 'Connected to research record' : 'Not yet linked'}</dd>
                </div>
                <div>
                  <dt className="text-ink-muted">Active Sharing Consent</dt>
                  <dd className="mt-1 font-medium text-ink">{consent?.effectiveStatus === 'GRANTED' ? 'Granted (active)' : 'Not active'}</dd>
                </div>
              </dl>
            </CardContent>
          </Card>
          <Card>
            <CardContent className="flex flex-wrap items-center justify-between gap-4 p-5">
              <div>
                <h2 className="font-semibold text-ink">Profile &amp; Account Identity</h2>
                <p className="mt-1 text-sm text-ink-secondary">Review the sign-in details connected to your participant account.</p>
              </div>
              <Button asChild variant="outline" size="sm">
                <Link to="/settings">View My Profile</Link>
              </Button>
            </CardContent>
          </Card>
        </div>
      )}

      {tab === 'privacy' && (
        <PatientConsentCard
          consent={consent}
          isLoading={consentQuery.isLoading}
          isFetching={consentQuery.isFetching}
          error={consentQuery.error}
          onRetry={() => void consentQuery.refetch()}
        />
      )}

      <div role="note" className="flex items-start gap-2.5 rounded-lg border border-border bg-subtle px-4 py-3 text-xs text-ink-secondary">
        <ShieldCheck className="mt-0.5 size-4 shrink-0 text-accent" aria-hidden="true" />
        <p className="leading-relaxed">
          <strong>Non-clinical research information.</strong> This portal does not provide medical advice, diagnosis, or emergency services. Please contact a qualified healthcare professional for medical decisions.
        </p>
      </div>
    </div>
  );
}

export default PatientPortalPage;
