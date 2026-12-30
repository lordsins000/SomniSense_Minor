import { describe, expect, it, vi } from 'vitest';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter, Route, Routes } from 'react-router';
import { AuthContext, type AuthContextValue } from '@/lib/auth';
import { NotificationBellMenu } from '@/components/clinical/NotificationBellMenu';
import { PatientReleasedReportsSection } from '@/components/portal/PatientReleasedReportsSection';
import { ClinicalStudyReviewPage } from '@/pages/clinical/ClinicalStudyReviewPage';
import { TooltipProvider } from '@/components/ui';
import type { SomnisenseRole } from '@/types/api';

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
            subject: 'actor-1',
            displayName: 'Actor One',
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

function withProviders(ui: React.ReactNode, auth: AuthContextValue) {
  const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return (
    <QueryClientProvider client={qc}>
      <TooltipProvider>
        <AuthContext.Provider value={auth}>{ui}</AuthContext.Provider>
      </TooltipProvider>
    </QueryClientProvider>
  );
}

describe('P5 Clinical Workflow, Notifications & Patient Released Reports Integration', () => {
  it('NotificationBellMenu transitions cleanly from system_admin to clinician_reviewer without hook-order errors and closes on Escape', async () => {
    const user = userEvent.setup();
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
            title: 'Study submitted for doctor review',
            message: 'A sleep study is awaiting your clinical review.',
            createdBySubject: 'staff-1',
            createdAt: '2026-12-25T00:00:00Z',
            readAt: null,
          },
        ]);
      }
      return Promise.reject(new Error(`Unexpected GET ${path}`));
    });
    const post = vi.fn().mockResolvedValue({
      notificationId: '11111111-1111-4111-8111-111111111111',
      readAt: '2026-12-25T00:05:00Z',
    });

    const qc = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    const adminAuth = makeAuth('authenticated', ['system_admin'], { get, post });
    const { rerender } = render(
      <QueryClientProvider client={qc}>
        <TooltipProvider>
          <AuthContext.Provider value={adminAuth}>
            <NotificationBellMenu />
          </AuthContext.Provider>
        </TooltipProvider>
      </QueryClientProvider>,
    );

    expect(screen.queryByRole('button', { name: /Notifications/i })).not.toBeInTheDocument();
    expect(get).not.toHaveBeenCalled();

    // Flip role across render — verifies R1 hook-order fix
    const doctorAuth = makeAuth('authenticated', ['clinician_reviewer'], { get, post });
    rerender(
      <QueryClientProvider client={qc}>
        <TooltipProvider>
          <AuthContext.Provider value={doctorAuth}>
            <NotificationBellMenu />
          </AuthContext.Provider>
        </TooltipProvider>
      </QueryClientProvider>,
    );

    const bell = await screen.findByRole('button', { name: /Notifications/i });
    expect(bell).toHaveAttribute('aria-expanded', 'false');
    await user.click(bell);
    expect(bell).toHaveAttribute('aria-expanded', 'true');
    expect(await screen.findByText('Study submitted for doctor review')).toBeInTheDocument();

    await user.keyboard('{Escape}');
    await waitFor(() => {
      expect(screen.queryByRole('region', { name: 'Workflow notifications' })).not.toBeInTheDocument();
    });
  });

  it('PatientReleasedReportsSection renders explicit error, unlinked, withdrawn, and released-report states', async () => {
    const get = vi.fn().mockResolvedValue([
      {
        reportId: '33333333-3333-4333-8333-333333333333',
        sessionId: '22222222-2222-4222-8222-222222222222',
        patientPseudonym: 'ADV_APSAA_1001',
        studyTitle: 'Overnight Study',
        studyType: 'OVERNIGHT_PSG',
        recordingStartedAt: '2026-12-20T22:00:00Z',
        recordingTimezone: 'UTC',
        versionNumber: 1,
        currentVersion: true,
        reportTitle: 'Released Report v1',
        patientFacingSummary: 'Clinician reviewed your study.',
        clinicianConclusion: 'Fixture conclusion.',
        recommendations: 'Follow up with clinic.',
        approvedBySubject: 'dr-1',
        approvedAt: '2026-12-24T11:00:00Z',
        releasedBySubject: 'dr-1',
        releasedAt: '2026-12-24T11:05:00Z',
        reportSha256: 'a'.repeat(64),
        pdfSha256: 'b'.repeat(64),
        pdfByteSize: 1024,
        pdfAvailable: true,
        clinicalDisclaimer: 'Released by clinician.',
      },
    ]);
    const patAuth = makeAuth('authenticated', ['patient'], { get });

    // Consent error state (P4 post-review fix)
    const { rerender } = render(
      withProviders(
        <PatientReleasedReportsSection enabled={false} consentError />,
        patAuth,
      ),
    );
    expect(screen.getByText('Unable to verify portal consent')).toBeInTheDocument();
    expect(get).not.toHaveBeenCalled();

    // Unlinked state
    rerender(
      withProviders(
        <PatientReleasedReportsSection enabled={false} linked={false} />,
        patAuth,
      ),
    );
    expect(screen.getByText('Portal account not yet linked')).toBeInTheDocument();

    // Withdrawn state
    rerender(
      withProviders(
        <PatientReleasedReportsSection enabled={false} linked effectiveConsentStatus="WITHDRAWN" />,
        patAuth,
      ),
    );
    expect(screen.getByText(/withdrawn/i)).toBeInTheDocument();

    // Enabled released state
    rerender(
      withProviders(
        <PatientReleasedReportsSection enabled linked effectiveConsentStatus="GRANTED" />,
        patAuth,
      ),
    );
    expect(await screen.findByText('Released Report v1')).toBeInTheDocument();
    expect(screen.getByText('Clinician reviewed your study.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Download PDF/i })).toBeInTheDocument();
  });

  it('ClinicalStudyReviewPage hydrates existing draft without wiping unmodified fields on save and displays MODEL_RUNTIME_NOT_PROVISIONED notice', async () => {
    const user = userEvent.setup();
    const sessionId = '22222222-2222-4222-8222-222222222222';
    const reportId = '44444444-4444-4444-8444-444444444444';
    const put = vi.fn().mockResolvedValue({});
    const get = vi.fn().mockResolvedValue({
      sessionId,
      patientId: '55555555-5555-4555-8555-555555555555',
      patientPseudonym: 'ADV_APSAA_1002',
      cohortOrigin: 'APSAA_V2',
      studyTitle: 'Study Beta',
      studyType: 'OVERNIGHT_PSG',
      recordingStartedAt: null,
      recordingEndedAt: null,
      recordingTimezone: 'UTC',
      studyNotes: null,
      lifecycleStatus: 'READY',
      clinicalWorkflowStatus: 'UNDER_REVIEW',
      workflowVersion: 2,
      ownerSubject: 'staff-1',
      assignedDoctorSubject: 'actor-1',
      clinicalReviewSubmittedAt: '2026-12-25T00:00:00Z',
      clinicalReviewSubmittedBy: 'staff-1',
      clinicalStatusUpdatedAt: '2026-12-25T00:01:00Z',
      clinicalStatusUpdatedBy: 'actor-1',
      allowedNextActions: ['RETURN_FOR_CORRECTION', 'APPROVE', 'REJECT', 'ADD_NOTE'],
      reports: [
        {
          reportId,
          tenantId: '11111111-1111-1111-1111-111111111111',
          sessionId,
          patientId: '55555555-5555-4555-8555-555555555555',
          patientPseudonym: 'ADV_APSAA_1002',
          predictionRunId: null,
          versionNumber: 1,
          supersedesReportId: null,
          reportStatus: 'UNDER_REVIEW',
          currentVersion: true,
          versionLock: 0,
          modelTag: null,
          modelBundleSha256: null,
          inputSnapshotSha256: null,
          assetSnapshot: [],
          aiOutputSnapshot: null,
          reportTitle: 'Initial Draft Title',
          clinicalIndication: 'Preserved Indication',
          studyFindingsNotes: 'Preserved Internal Note',
          clinicianConclusion: 'Preserved Conclusion',
          recommendations: 'Preserved Recs',
          patientFacingSummary: 'Preserved Summary',
          aiReviewDisposition: 'NO_AI_RUN_AVAILABLE',
          createdBySubject: 'actor-1',
          createdAt: '2026-12-25T00:01:00Z',
          updatedAt: '2026-12-25T00:01:00Z',
          updatedBySubject: 'actor-1',
          approvedBySubject: null,
          approvedAt: null,
          approvalAttestation: null,
          rejectedBySubject: null,
          rejectedAt: null,
          rejectionReason: null,
          releasedBySubject: null,
          releasedAt: null,
          reportSha256: null,
          pdfSha256: null,
          pdfByteSize: null,
          pdfAvailable: false,
          disclaimer: 'Clinician report.',
        },
      ],
      events: [],
      predictionRunCount: 0,
      aiInferenceAvailable: false,
      aiAvailabilityNotice: 'AI runtime unavailable (MODEL_RUNTIME_NOT_PROVISIONED).',
    });

    const doctorAuth = makeAuth('authenticated', ['clinician_reviewer'], { get, put });
    render(
      withProviders(
        <MemoryRouter initialEntries={[`/clinical-review/${sessionId}`]}>
          <Routes>
            <Route path="/clinical-review/:sessionId" element={<ClinicalStudyReviewPage />} />
          </Routes>
        </MemoryRouter>,
        doctorAuth,
      ),
    );

    expect(await screen.findByText(/MODEL_RUNTIME_NOT_PROVISIONED/)).toBeInTheDocument();
    const titleInput = screen.getByLabelText('Report Title');
    expect(titleInput).toHaveValue('Initial Draft Title');

    await user.clear(titleInput);
    await user.type(titleInput, 'Updated Title');
    await user.click(screen.getByRole('button', { name: 'Save Draft v1' }));

    await waitFor(() => expect(put).toHaveBeenCalledTimes(1));
    expect(put).toHaveBeenCalledWith(
      `/clinical/sessions/${sessionId}/reports/${reportId}`,
      expect.objectContaining({
        reportTitle: 'Updated Title',
        clinicalIndication: 'Preserved Indication',
        studyFindingsNotes: 'Preserved Internal Note',
        clinicianConclusion: 'Preserved Conclusion',
        recommendations: 'Preserved Recs',
        patientFacingSummary: 'Preserved Summary',
        expectedVersionLock: 0,
      }),
    );
  });
});
