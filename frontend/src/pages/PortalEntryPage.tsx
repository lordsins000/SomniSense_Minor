import { Link, Navigate } from 'react-router';
import { ArrowRight, BriefcaseBusiness, CheckCircle2, HeartHandshake, Microscope, ShieldCheck } from 'lucide-react';
import { useOptionalAuth } from '@/lib/auth';
import { Button, Card, CardContent } from '@/components/ui';
import { homeForRoles } from './portalUtils';

export function PortalEntryPage() {
  const auth = useOptionalAuth();
  if (auth?.status === 'authenticated' && auth.session) {
    return <Navigate to={homeForRoles(auth.session.roles)} replace />;
  }

  return (
    <main className="ss-hero-surface flex min-h-screen flex-col justify-center bg-canvas px-4 py-10 text-ink sm:px-6 lg:py-16">
      <div className="ss-fade-in mx-auto w-full min-w-0 max-w-5xl">
        <header className="mb-10 text-center sm:mb-12">
          <div className="mx-auto mb-5 flex size-14 items-center justify-center rounded-2xl border border-accent-border bg-accent-soft text-accent shadow-sm">
            <Microscope className="size-7" aria-hidden="true" />
          </div>
          <p className="text-xs font-semibold tracking-[0.2em] text-accent uppercase">
            SOMNISENSE ADVANCED
          </p>
          <h1 className="mt-3 break-words text-3xl font-semibold tracking-tight text-ink sm:text-4xl lg:text-[2.75rem]">
            Sleep-study research, made clear.
          </h1>
          <p className="mx-auto mt-3 max-w-xl break-words text-base leading-relaxed text-ink-secondary">
            Choose your portal to sign in. Your workspace tools automatically match your assigned account role.
          </p>
        </header>

        <div className="grid min-w-0 gap-6 md:grid-cols-2">
          <Card className="group min-w-0 overflow-hidden border-border shadow-sm transition-all hover:border-accent-border hover:shadow-md">
            <CardContent className="flex h-full flex-col p-6 sm:p-8">
              <div className="mb-5 flex size-12 items-center justify-center rounded-xl border border-accent-border bg-accent-soft text-accent">
                <BriefcaseBusiness className="size-6" aria-hidden="true" />
              </div>
              <h2 className="text-xl font-semibold text-ink">Research &amp; Care Team</h2>
              <p className="mt-2 break-words text-sm leading-6 text-ink-secondary">
                For researchers, doctors, ML analysts, and administrators managing studies, uploads, P6B analysis, review queues, and governance.
              </p>
              <ul className="mt-5 space-y-2 text-xs text-ink-secondary">
                <li className="flex items-center gap-2">
                  <CheckCircle2 className="size-3.5 shrink-0 text-accent" aria-hidden="true" />
                  <span>Guided multi-file study upload &amp; validation</span>
                </li>
                <li className="flex items-center gap-2">
                  <CheckCircle2 className="size-3.5 shrink-0 text-accent" aria-hidden="true" />
                  <span>Doctor review, approval &amp; controlled release</span>
                </li>
              </ul>
              <Button
                asChild
                variant="primary"
                className="mt-7 min-h-11 w-full"
                rightIcon={<ArrowRight className="size-4" />}
              >
                <Link to="/admin/login">Continue to staff sign in</Link>
              </Button>
            </CardContent>
          </Card>

          <Card className="group min-w-0 overflow-hidden border-border shadow-sm transition-all hover:border-status-success-border hover:shadow-md">
            <CardContent className="flex h-full flex-col p-6 sm:p-8">
              <div className="mb-5 flex size-12 items-center justify-center rounded-xl border border-status-success-border bg-success-soft text-success">
                <HeartHandshake className="size-6" aria-hidden="true" />
              </div>
              <h2 className="text-xl font-semibold text-ink">Participant Portal</h2>
              <p className="mt-2 break-words text-sm leading-6 text-ink-secondary">
                For research participants viewing clinician-released reports and managing data-sharing consent.
              </p>
              <ul className="mt-5 space-y-2 text-xs text-ink-secondary">
                <li className="flex items-center gap-2">
                  <CheckCircle2 className="size-3.5 shrink-0 text-success" aria-hidden="true" />
                  <span>Released-only report access &amp; PDF downloads</span>
                </li>
                <li className="flex items-center gap-2">
                  <CheckCircle2 className="size-3.5 shrink-0 text-success" aria-hidden="true" />
                  <span>Transparent consent withdrawal at any time</span>
                </li>
              </ul>
              <Button
                asChild
                variant="secondary"
                className="mt-7 min-h-11 w-full"
                rightIcon={<ArrowRight className="size-4" />}
              >
                <Link to="/user/login">Continue to participant sign in</Link>
              </Button>
            </CardContent>
          </Card>
        </div>

        <footer className="mx-auto mt-10 flex max-w-3xl items-start justify-center gap-2.5 rounded-lg border border-border bg-panel/90 px-5 py-3.5 text-xs leading-5 text-ink-muted shadow-xs">
          <ShieldCheck className="mt-0.5 size-4 shrink-0 text-accent" aria-hidden="true" />
          <p>
            <strong>Non-clinical research platform.</strong> SOMNISENSE ADVANCED is not a medical device and does not provide diagnosis, treatment recommendations, or emergency care.
          </p>
        </footer>
      </div>
    </main>
  );
}
