import { StrictMode } from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { QueryClientProvider } from '@tanstack/react-query';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createAppQueryClient } from '@/lib/query';
import type { MultiFileUploadResponse, StudyAssetVersionResponse } from '@/types/api/p2';
import { MultiFileUploadPanel } from '@/components/recordings/MultiFileUploadPanel';

const SESSION_ID = '11111111-1111-4111-8111-111111111111';
const ASSET_1_ID = '22222222-2222-4222-8222-222222222222';
const SHA_1 = 'a'.repeat(64);
const SHA_2 = 'b'.repeat(64);

const uploadMock = vi.fn();
const listAssetsMock = vi.fn();
const inspectSpy = vi.fn();

vi.mock('@/lib/auth', () => ({
  useAuth: () => ({
    apiClient: {},
    activeTenantId: 'tenant-1',
    status: 'authenticated',
  }),
}));

vi.mock('@/lib/api/p2Client', () => ({
  uploadMultipleAssets: (...args: unknown[]): unknown => uploadMock(...args),
  listAssetVersions: (...args: unknown[]): unknown => listAssetsMock(...args),
}));

vi.mock('@/lib/recordings/fileInspector', async (orig) => {
  const actual = await orig<typeof import('@/lib/recordings/fileInspector')>();
  return {
    ...actual,
    inspectRecordingFile: (file: File) => {
      inspectSpy(file.name);
      return Promise.resolve({
        fileName: file.name,
        byteSize: file.size,
        mimeType: file.type || 'text/csv',
        detectedFormat: 'CSV' as const,
        detectedStreamKind: 'SPO2_1HZ_CSV' as const,
        modelRole: 'REQUIRED_P6B' as const,
        severity: 'PASS' as const,
        canUpload: true,
        finalizeCompatible: true,
        issues: [],
      });
    },
  };
});

function makeAssetVersion(id: string, name: string, sha: string, versionNumber = 1): StudyAssetVersionResponse {
  return {
    assetVersionId: id,
    sessionId: SESSION_ID,
    streamKind: 'SPO2_1HZ_CSV',
    logicalChannelKey: 'SPO2_1HZ_CSV',
    versionNumber,
    assetRole: 'ORIGINAL',
    sourceAssetVersionId: null,
    supersedesVersionId: null,
    transformationProvenance: {},
    originalFilename: name,
    sha256Hex: sha,
    byteSize: 32,
    detectedFormat: 'CSV',
    detectionConfidence: 'HIGH',
    detectionEvidence: {},
    mappingStatus: 'AUTO_MAPPED',
    sampleRateHz: 1,
    durationSeconds: 10,
    audioChannels: null,
    recordingCoverageStartS: 0,
    recordingCoverageEndS: 10,
    clockTimezone: null,
    clockUncertaintyNote: null,
    validationStatus: 'PASS',
    validationFindings: [],
    uploadedBySubject: 'staff',
    createdAt: '2026-12-26T12:00:00Z',
    isCurrent: true,
  };
}

function renderPanel() {
  const qc = createAppQueryClient();
  return render(
    <StrictMode>
      <QueryClientProvider client={qc}>
        <MultiFileUploadPanel sessionId={SESSION_ID} canModify />
      </QueryClientProvider>
    </StrictMode>,
  );
}

describe('MultiFileUploadPanel retry, partial batch, refresh & StrictMode behavior', () => {
  beforeEach(() => {
    uploadMock.mockReset();
    listAssetsMock.mockReset();
    inspectSpy.mockReset();
  });

  it('keeps accepted item confirmed, retains rejected item, and rotates Idempotency-Key on partial-batch retry', async () => {
    const user = userEvent.setup();
    const av1 = makeAssetVersion(ASSET_1_ID, 'good _1_.csv', SHA_1, 1);
    const av2 = makeAssetVersion('33333333-3333-4333-8333-333333333333', 'flaky.csv', SHA_2, 2);

    let serverAssets: StudyAssetVersionResponse[] = [];
    listAssetsMock.mockImplementation(() => Promise.resolve(serverAssets));

    uploadMock
      .mockImplementationOnce(() => {
        serverAssets = [av1];
        return Promise.resolve({
          sessionId: SESSION_ID,
          totalFiles: 2,
          acceptedCount: 1,
          needsMappingCount: 0,
          duplicateReplayCount: 0,
          rejectedCount: 1,
          results: [
            { originalFilename: 'good _1_.csv', status: 'ACCEPTED', message: 'Stored v1', assetVersion: av1 },
            { originalFilename: 'flaky.csv', status: 'REJECTED', message: 'Temporary failure', assetVersion: null },
          ],
        } satisfies MultiFileUploadResponse);
      })
      .mockImplementationOnce(() => {
        serverAssets = [av1, av2];
        return Promise.resolve({
          sessionId: SESSION_ID,
          totalFiles: 1,
          acceptedCount: 1,
          needsMappingCount: 0,
          duplicateReplayCount: 0,
          rejectedCount: 0,
          results: [
            { originalFilename: 'flaky.csv', status: 'ACCEPTED', message: 'Stored v2', assetVersion: av2 },
          ],
        } satisfies MultiFileUploadResponse);
      });

    renderPanel();
    const input = screen.getByLabelText('Choose recording files');
    const f1 = new File(['t_rel_s,spo2_pct\n0,97\n'], 'good (1).csv', { type: 'text/csv' });
    const f2 = new File(['t_rel_s,spo2_pct\n0,96\n'], 'flaky.csv', { type: 'text/csv' });
    await user.upload(input, [f1, f2]);

    await waitFor(() => expect(screen.getByRole('button', { name: 'Upload 2 Ready File(s)' })).toBeEnabled());
    // StrictMode purity: each file inspected exactly once.
    expect(inspectSpy).toHaveBeenCalledTimes(2);

    await user.click(screen.getByRole('button', { name: 'Upload 2 Ready File(s)' }));

    expect(await screen.findByText('Persisted · v1')).toBeInTheDocument();
    expect(screen.getByText('Temporary failure')).toBeInTheDocument();

    // Backend-sanitized 'good (1).csv' -> 'good _1_.csv' was removed by index, only flaky.csv remains!
    await waitFor(() => expect(screen.getByRole('button', { name: 'Upload 1 Ready File(s)' })).toBeEnabled());
    const firstKey = (uploadMock.mock.calls[0][3] as { idempotencyKey: string }).idempotencyKey;

    await user.click(screen.getByRole('button', { name: 'Upload 1 Ready File(s)' }));
    await waitFor(() => expect(uploadMock).toHaveBeenCalledTimes(2));
    const secondKey = (uploadMock.mock.calls[1][3] as { idempotencyKey: string }).idempotencyKey;

    expect(secondKey).not.toBe(firstKey);
    expect(await screen.findByText('Persisted · v2')).toBeInTheDocument();
  });

  it('reuses the exact same Idempotency-Key after a full failed upload and handles DUPLICATE_REPLAY cleanly', async () => {
    const user = userEvent.setup();
    const av1 = makeAssetVersion(ASSET_1_ID, 'spo2.csv', SHA_1, 1);

    let serverAssets: StudyAssetVersionResponse[] = [];
    listAssetsMock.mockImplementation(() => Promise.resolve(serverAssets));
    uploadMock
      .mockRejectedValueOnce(new Error('Network dropped'))
      .mockImplementationOnce(() => {
        serverAssets = [av1];
        return Promise.resolve({
          sessionId: SESSION_ID,
          totalFiles: 1,
          acceptedCount: 0,
          needsMappingCount: 0,
          duplicateReplayCount: 1,
          rejectedCount: 0,
          results: [
            { originalFilename: 'spo2.csv', status: 'DUPLICATE_REPLAY', message: 'Replayed', assetVersion: av1 },
          ],
        } satisfies MultiFileUploadResponse);
      });

    renderPanel();
    const input = screen.getByLabelText('Choose recording files');
    await user.upload(input, [new File(['t_rel_s,spo2_pct\n0,97\n'], 'spo2.csv', { type: 'text/csv' })]);

    await waitFor(() => expect(screen.getByRole('button', { name: 'Upload 1 Ready File(s)' })).toBeEnabled());
    await user.click(screen.getByRole('button', { name: 'Upload 1 Ready File(s)' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Network dropped');
    const retryBtn = screen.getByRole('button', { name: 'Retry with Same Key' });
    await user.click(retryBtn);

    await waitFor(() => expect(uploadMock).toHaveBeenCalledTimes(2));
    const key1 = (uploadMock.mock.calls[0][3] as { idempotencyKey: string }).idempotencyKey;
    const key2 = (uploadMock.mock.calls[1][3] as { idempotencyKey: string }).idempotencyKey;
    expect(key2).toBe(key1);
    expect(await screen.findByText('DUPLICATE REPLAY')).toBeInTheDocument();
    expect(screen.getByText('Server record verified')).toBeInTheDocument();
  });

  it('surfaces verifyWarning on refetch error and Retry Refresh updates persistedConfirmed and clears queue', async () => {
    const user = userEvent.setup();
    const av1 = makeAssetVersion(ASSET_1_ID, 'spo2.csv', SHA_1, 1);

    let failRefresh = false;
    let serverAssets: StudyAssetVersionResponse[] = [];
    listAssetsMock.mockImplementation(() =>
      failRefresh ? Promise.reject(new Error('Refresh timeout')) : Promise.resolve(serverAssets),
    );

    uploadMock.mockImplementationOnce(() => {
      serverAssets = [av1];
      failRefresh = true;
      return Promise.resolve({
        sessionId: SESSION_ID,
        totalFiles: 1,
        acceptedCount: 1,
        needsMappingCount: 0,
        duplicateReplayCount: 0,
        rejectedCount: 0,
        results: [
          { originalFilename: 'spo2.csv', status: 'ACCEPTED', message: 'Stored v1', assetVersion: av1 },
        ],
      } satisfies MultiFileUploadResponse);
    });

    renderPanel();
    const input = screen.getByLabelText('Choose recording files');
    await user.upload(input, [new File(['t_rel_s,spo2_pct\n0,97\n'], 'spo2.csv', { type: 'text/csv' })]);
    await waitFor(() => expect(screen.getByRole('button', { name: 'Upload 1 Ready File(s)' })).toBeEnabled());
    await user.click(screen.getByRole('button', { name: 'Upload 1 Ready File(s)' }));

    expect(await screen.findByText(/Click Retry Refresh to confirm persistence/i)).toBeInTheDocument();
    expect(screen.getByText('Awaiting list refresh')).toBeInTheDocument();

    failRefresh = false;
    await user.click(screen.getByRole('button', { name: 'Retry Refresh' }));
    expect(await screen.findByText('Persisted · v1')).toBeInTheDocument();
    expect(screen.getByText('Server record verified')).toBeInTheDocument();
    expect(screen.queryByText(/Click Retry Refresh to confirm persistence/i)).not.toBeInTheDocument();
  });
});
