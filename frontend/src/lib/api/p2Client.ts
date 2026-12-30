import type {
  ActiveModelInputContractResponse,
  AssetMappingDecisionResponse,
  ConfirmAssetMappingRequest,
  ModelRuntimeReadinessResponse,
  MultiFileUploadResponse,
  RunProvenanceResponse,
  StudyAssetVersionResponse,
  StudyMetadataResponse,
  StudyReadinessResponse,
  SubmitStudyResponse,
  UpdateStudyMetadataRequest,
} from '@/types/api/p2';
import type { ApiClient, UploadProgressEvent } from './client';
import { ApiClientError } from './errors';

const SAFE_UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const SAFE_IDEMPOTENCY_KEY_PATTERN = /^[A-Za-z0-9._:-]{1,120}$/;

function assertUuid(value: string, label: string): string {
  const trimmed = value.trim();
  if (!SAFE_UUID_PATTERN.test(trimmed)) {
    throw new ApiClientError({
      kind: 'config',
      status: null,
      code: `INVALID_${label.toUpperCase()}_ID`,
      title: `Invalid ${label} Identifier`,
      message: `${label} identifier must be a valid UUID.`,
      retryable: false,
    });
  }
  return trimmed;
}

export function validateIdempotencyKey(value: string): string {
  const trimmed = value.trim();
  if (!SAFE_IDEMPOTENCY_KEY_PATTERN.test(trimmed)) {
    throw new ApiClientError({
      kind: 'config',
      status: null,
      code: 'INVALID_IDEMPOTENCY_KEY',
      title: 'Invalid Idempotency Key',
      message: "Idempotency-Key must be 1-120 characters using only letters, digits, '.', '_', ':', or '-'.",
      retryable: false,
    });
  }
  return trimmed;
}

export function getActiveModelInputContract(apiClient: ApiClient, signal?: AbortSignal) {
  return apiClient.get<ActiveModelInputContractResponse>('/models/active/input-contract', { signal });
}

export function getActiveModelRuntimeReadiness(apiClient: ApiClient, signal?: AbortSignal) {
  return apiClient.get<ModelRuntimeReadinessResponse>('/models/active/runtime-readiness', { signal });
}

export function getRunProvenance(
  apiClient: ApiClient,
  sessionId: string,
  runId: string,
  signal?: AbortSignal,
) {
  const validSessionId = assertUuid(sessionId, 'Session');
  const validRunId = assertUuid(runId, 'Run');
  return apiClient.get<RunProvenanceResponse>(
    `/sessions/${encodeURIComponent(validSessionId)}/runs/${encodeURIComponent(validRunId)}/provenance`,
    { signal },
  );
}

export function getStudyMetadata(apiClient: ApiClient, sessionId: string, signal?: AbortSignal) {
  const validSessionId = assertUuid(sessionId, 'Session');
  return apiClient.get<StudyMetadataResponse>(`/sessions/${encodeURIComponent(validSessionId)}/metadata`, { signal });
}

export function updateStudyMetadata(
  apiClient: ApiClient,
  sessionId: string,
  body: UpdateStudyMetadataRequest,
) {
  const validSessionId = assertUuid(sessionId, 'Session');
  return apiClient.put<StudyMetadataResponse, UpdateStudyMetadataRequest>(
    `/sessions/${encodeURIComponent(validSessionId)}/metadata`,
    body,
  );
}

export function listAssetVersions(apiClient: ApiClient, sessionId: string, signal?: AbortSignal) {
  const validSessionId = assertUuid(sessionId, 'Session');
  return apiClient.get<StudyAssetVersionResponse[]>(
    `/sessions/${encodeURIComponent(validSessionId)}/assets`,
    { signal },
  );
}

export function listMappingDecisions(
  apiClient: ApiClient,
  sessionId: string,
  assetVersionId: string,
  signal?: AbortSignal,
) {
  const validSessionId = assertUuid(sessionId, 'Session');
  const validAssetId = assertUuid(assetVersionId, 'AssetVersion');
  return apiClient.get<AssetMappingDecisionResponse[]>(
    `/sessions/${encodeURIComponent(validSessionId)}/assets/${encodeURIComponent(validAssetId)}/mappings`,
    { signal },
  );
}

export function confirmAssetMapping(
  apiClient: ApiClient,
  sessionId: string,
  assetVersionId: string,
  body: ConfirmAssetMappingRequest,
) {
  const validSessionId = assertUuid(sessionId, 'Session');
  const validAssetId = assertUuid(assetVersionId, 'AssetVersion');
  return apiClient.post<StudyAssetVersionResponse, ConfirmAssetMappingRequest>(
    `/sessions/${encodeURIComponent(validSessionId)}/assets/${encodeURIComponent(validAssetId)}/mapping`,
    body,
  );
}

export function getStudyReadiness(apiClient: ApiClient, sessionId: string, signal?: AbortSignal) {
  const validSessionId = assertUuid(sessionId, 'Session');
  return apiClient.get<StudyReadinessResponse>(
    `/sessions/${encodeURIComponent(validSessionId)}/readiness`,
    { signal },
  );
}

export function submitStudyForProcessing(apiClient: ApiClient, sessionId: string) {
  const validSessionId = assertUuid(sessionId, 'Session');
  return apiClient.post<SubmitStudyResponse>(`/sessions/${encodeURIComponent(validSessionId)}/submit`);
}

export function uploadMultipleAssets(
  apiClient: ApiClient,
  sessionId: string,
  files: readonly File[],
  options: {
    idempotencyKey?: string;
    onProgress?: (event: UploadProgressEvent) => void;
    signal?: AbortSignal;
  } = {},
) {
  const validSessionId = assertUuid(sessionId, 'Session');
  const formData = new FormData();
  for (const file of files) {
    formData.append('files', file, file.name);
  }
  const headers: Record<string, string> = {};
  if (options.idempotencyKey !== undefined && options.idempotencyKey !== '') {
    headers['Idempotency-Key'] = validateIdempotencyKey(options.idempotencyKey);
  }
  return apiClient.uploadFormData<MultiFileUploadResponse>(
    `/sessions/${encodeURIComponent(validSessionId)}/assets/upload`,
    {
      method: 'POST',
      formData,
      headers,
      onProgress: options.onProgress,
      signal: options.signal,
    },
  );
}

export async function downloadOriginalAsset(
  apiClient: ApiClient,
  sessionId: string,
  assetVersionId: string,
  fallbackFilename: string,
  signal?: AbortSignal,
): Promise<void> {
  const validSessionId = assertUuid(sessionId, 'Session');
  const validAssetId = assertUuid(assetVersionId, 'AssetVersion');
  const blob = await apiClient.getBlob(
    `/sessions/${encodeURIComponent(validSessionId)}/assets/${encodeURIComponent(validAssetId)}/download`,
    { signal },
  );
  const objectUrl = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = objectUrl;
  // eslint-disable-next-line no-control-regex
  const safeName = fallbackFilename.replace(/[\x00-\x1f\x7f\\/]+/g, '_').trim() || 'download';
  anchor.download = safeName;
  try {
    document.body.appendChild(anchor);
    anchor.click();
  } finally {
    anchor.remove();
    window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
  }
}
