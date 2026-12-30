import { describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router';
import { AuthContext, AuthProvider, type AuthContextValue } from '@/lib/auth';
import { ApiClientError } from '@/lib/api';
import { StudyReadinessPanel } from '@/components/recordings/StudyReadinessPanel';
import { AssetVersionHistoryCard } from '@/components/recordings/AssetVersionHistoryCard';
import { NotificationBellMenu } from '@/components/clinical/NotificationBellMenu';
import { PatientSummarySection } from '@/components/portal/PatientSummarySection';
import { TooltipProvider } from '@/components/ui';
import type { AuthSession, SomnisenseRole } from '@/types/api';
import type { AuthAdapter } from '@/lib/auth/authAdapter';

function makeAuth(
  status: AuthContextValue['status'],
  roles: readonly SomnisenseRole[],
  apiClient: Partial<AuthContextValue['apiClient']>,
): AuthContextValue {
  return {
    status,
    session:
      status === 'authenticated'
        ? {
            subject: 'actor-p6',
            displayName: 'Actor P6',
            roles,
            issuer: 'https://iss.local',
            issuedAtIso: '2026-12-25T00:00:00Z',
            expiresAtIso: '2026-12-25T01:00:00Z',
            authMode: 'bff-oidc',
          }
        : null,
    error: null,
    terminationReason: null,
    authMode: 'bff-oidc',
    authModeLabel: 'OIDC BFF',
    apiClient: apiClient as AuthContextValue['apiClient'],
    activeTenantId: '11111111-1111-1111-1111-111111111111',
    setActiveTenantId: vi.fn(),
    signInWithLocalDev: vi.fn().mockResolvedValue(true),
    signInWithOidc: vi.fn(),
    signOut: vi.fn(),
    clearError: vi.fn(),
    hasRole: (role) => roles.includes(role),
    hasAnyRole: (allowed) => allowed.some((r) => roles.includes(r)),
  };
}

function renderWithAuth(ui: React.ReactNode, auth: AuthContextValue) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return {
    qc,
    ...render(
      <QueryClientProvider client={qc}>
        <TooltipProvider>
          <AuthContext.Provider value={auth}>{ui}</AuthContext.Provider>
        </TooltipProvider>
      </QueryClientProvider>,
    ),
  };
}

describe('P6 Hardening Frontend Regression Tests', () => {
  it('StudyReadinessPanel handles error state with retry and tolerates partial payloads missing arrays', async () => {
    const user = userEvent.setup();
    let callCount = 0;
    const get = vi.fn().mockImplementation((path: string) => {
      if (path.endsWith('/readiness')) {
        callCount += 1;
        if (callCount === 1) {
          return Promise.reject(new Error('Backend readiness timeout'));
        }
        return Promise.resolve({
          sessionId: '22222222-2222-4222-8222-222222222222',
          activeModelTag: 'P6B_Hardened6B_DualPath_PlattCal_v1',
          technicalReadinessStatus: 'INCOMPLETE',
          clinicalWorkflowStatus: 'DRAFT',
          runtimeBundleVerified: false,
          runtimeBundleNote: 'Model bundle not provisioned.',
          crossFileAlignmentStatus: 'WARNING',
          crossFileAlignmentNote: 'Alignment pending.',
          canSubmitForProcessing: false,
          disclaimer: 'Research prototype only.',
          // Intentionally omit modalities and findings to verify partial-payload resilience
        });
      }
      if (path === '/models/active/runtime-readiness') {
        return Promise.resolve({
          ready: false,
          status: 'MODEL_RUNTIME_NOT_PROVISIONED',
          message: 'Runtime bundle missing.',
        });
      }
      return Promise.reject(new Error(`Unexpected GET ${path}`));
    });

    const auth = makeAuth('authenticated', ['researcher_analyst'], { get });
    renderWithAuth(
      <MemoryRouter>
        <StudyReadinessPanel sessionId="22222222-2222-4222-8222-222222222222" canModify />
      </MemoryRouter>,
      auth,
    );

    expect(await screen.findByText('Study readiness unavailable')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /Try again/i }));

    expect(await screen.findByText('P6B_Hardened6B_DualPath_PlattCal_v1')).toBeInTheDocument();
    expect(screen.getByText(/MODEL RUNTIME NOT PROVISIONED/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Submit for Processing/i })).toBeDisabled();
  });

  it('AssetVersionHistoryCard distinguishes API error from empty history and hides zero-version badge', async () => {
    const user = userEvent.setup();
    let fail = true;
    const get = vi.fn().mockImplementation(() => {
      if (fail) {
        return Promise.reject(new Error('Storage metadata unavailable'));
      }
      return Promise.resolve([]);
    });

    const auth = makeAuth('authenticated', ['researcher_analyst'], { get });
    renderWithAuth(
      <AssetVersionHistoryCard sessionId="22222222-2222-4222-8222-222222222222" canModify />,
      auth,
    );

    expect(await screen.findByText(/Unable to load asset version history/i)).toBeInTheDocument();
    expect(screen.queryByText(/0 version\(s\)/i)).not.toBeInTheDocument();

    fail = false;
    await user.click(screen.getByRole('button', { name: /Retry/i }));
    expect(await screen.findByText(/No versioned recordings uploaded yet/i)).toBeInTheDocument();
    expect(screen.getByText(/0 version\(s\)/i)).toBeInTheDocument();
  });

  it('NotificationBellMenu surfaces mark-read failure alert and allows retry; mounts zero calls when unauthenticated', async () => {
    const user = userEvent.setup();
    const unauthGet = vi.fn();
    renderWithAuth(
      <NotificationBellMenu />,
      makeAuth('unauthenticated', [], { get: unauthGet }),
    );
    expect(unauthGet).not.toHaveBeenCalled();

    let postCalls = 0;
    const get = vi.fn().mockImplementation((path: string) => {
      if (path === '/notifications/unread-count') return Promise.resolve({ unreadCount: 1 });
      if (path === '/notifications') {
        return Promise.resolve([
          {
            notificationId: '11111111-1111-4111-8111-111111111111',
            recipientRole: 'clinician_reviewer',
            notificationType: 'STUDY_SUBMITTED_FOR_REVIEW',
            sessionId: '22222222-2222-4222-8222-222222222222',
            reportId: null,
            title: 'Pending study review',
            message: 'Please review.',
            createdBySubject: 'staff-1',
            createdAt: '2026-12-25T00:00:00Z',
            readAt: null,
          },
        ]);
      }
      return Promise.reject(new Error(`Unexpected ${path}`));
    });
    const post = vi.fn().mockImplementation(() => {
      postCalls += 1;
      if (postCalls === 1) {
        return Promise.reject(new Error('Mark-read network failure'));
      }
      return Promise.resolve({
        notificationId: '11111111-1111-4111-8111-111111111111',
        readAt: '2026-12-25T00:05:00Z',
      });
    });

    renderWithAuth(
      <NotificationBellMenu />,
      makeAuth('authenticated', ['clinician_reviewer'], { get, post }),
    );

    const bell = await screen.findByRole('button', { name: /Notifications/i });
    await user.click(bell);
    const markBtn = await screen.findByRole('button', { name: 'Mark notification read' });
    await user.click(markBtn);
    expect(await screen.findByText('Unable to mark notification as read.')).toBeInTheDocument();

    // Retry succeeds
    await user.click(markBtn);
    await waitFor(() => expect(postCalls).toBe(2));
  });

  it('PatientSummarySection renders guidance directing patients to My reports when legacy summaries are disabled', () => {
    const disabledError = new ApiClientError({
      kind: 'http',
      status: 403,
      code: 'LEGACY_PATIENT_SUMMARY_DISABLED',
      title: 'Forbidden',
      message: 'Legacy AI summaries are disabled.',
      retryable: false,
    });
    renderWithAuth(
      <PatientSummarySection
        linked
        effectiveConsentStatus="GRANTED"
        consentLoading={false}
        consentError={null}
        summary={undefined}
        isLoading={false}
        isFetching={false}
        error={disabledError}
        onRetry={vi.fn()}
      />,
      makeAuth('authenticated', ['patient'], {}),
    );

    expect(screen.getByText('Legacy AI summaries are disabled')).toBeInTheDocument();
    expect(screen.getByText(/My reports tab/i)).toBeInTheDocument();
  });

  it('AuthProvider clears React Query cache on active-tenant switch and signOut', async () => {
    const user = userEvent.setup();
    const session: AuthSession = {
      subject: 'dual-1',
      displayName: 'Dual User',
      roles: ['researcher_analyst', 'clinician_reviewer'],
      issuer: 'https://iss.local',
      issuedAtIso: '2026-12-25T00:00:00Z',
      expiresAtIso: '2026-12-25T01:00:00Z',
      authMode: 'bff-oidc',
      tenantMemberships: [
        {
          membershipId: 'aaaa0000-0000-0000-0000-000000000001',
          tenantId: '11111111-1111-1111-1111-111111111111',
          tenantSlug: 'tenant-a',
          userId: 'bbbb0000-0000-0000-0000-000000000001',
          tenantRole: 'researcher_analyst',
          membershipStatus: 'ACTIVE',
          createdAt: '2026-12-25T00:00:00Z',
        },
        {
          membershipId: 'aaaa0000-0000-0000-0000-000000000002',
          tenantId: '99999999-9999-9999-9999-999999999999',
          tenantSlug: 'tenant-b',
          userId: 'bbbb0000-0000-0000-0000-000000000001',
          tenantRole: 'clinician_reviewer',
          membershipStatus: 'ACTIVE',
          createdAt: '2026-12-25T00:00:00Z',
        },
      ],
    };
    const adapter: AuthAdapter = {
      mode: 'bff-oidc',
      label: 'OIDC BFF',
      loadCurrentSession: vi.fn().mockResolvedValue(session),
      signIn: vi.fn(),
      signOut: vi.fn().mockResolvedValue(undefined),
    };

    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    qc.setQueryData(['sessions'], [{ sessionId: 'cached-session' }]);

    function Harness() {
      return (
        <AuthContext.Consumer>
          {(ctx) =>
            ctx ? (
              <div>
                <span data-testid="tenant">{ctx.activeTenantId ?? 'none'}</span>
                <span data-testid="status">{ctx.status}</span>
                <button
                  type="button"
                  onClick={() => ctx.setActiveTenantId('99999999-9999-9999-9999-999999999999')}
                >
                  Switch Tenant
                </button>
                <button type="button" onClick={() => ctx.signOut()}>
                  Sign Out Now
                </button>
              </div>
            ) : null
          }
        </AuthContext.Consumer>
      );
    }

    render(
      <QueryClientProvider client={qc}>
        <AuthProvider adapterOverride={adapter}>
          <Harness />
        </AuthProvider>
      </QueryClientProvider>,
    );

    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('authenticated'));
    expect(qc.getQueryData(['sessions'])).toBeDefined();

    await user.click(screen.getByRole('button', { name: 'Switch Tenant' }));
    expect(screen.getByTestId('tenant')).toHaveTextContent('99999999-9999-9999-9999-999999999999');
    expect(qc.getQueryData(['sessions'])).toBeUndefined();

    qc.setQueryData(['reports'], [{ reportId: 'cached-report' }]);
    await user.click(screen.getByRole('button', { name: 'Sign Out Now' }));
    await waitFor(() => expect(screen.getByTestId('status')).toHaveTextContent('unauthenticated'));
    expect(qc.getQueryData(['reports'])).toBeUndefined();
  });
});
