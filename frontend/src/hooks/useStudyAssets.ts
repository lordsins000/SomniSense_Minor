import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/lib/auth';
import { queryKeys } from '@/lib/query';
import {
  confirmAssetMapping,
  getActiveModelInputContract,
  getActiveModelRuntimeReadiness,
  getRunProvenance,
  getStudyMetadata,
  getStudyReadiness,
  listAssetVersions,
  listMappingDecisions,
  submitStudyForProcessing,
  updateStudyMetadata,
  uploadMultipleAssets,
} from '@/lib/api/p2Client';
import type { UploadProgressEvent } from '@/lib/api';
import type {
  ConfirmAssetMappingRequest,
  UpdateStudyMetadataRequest,
} from '@/types/api/p2';

export function useActiveModelInputContractQuery(enabled = true) {
  const { apiClient, activeTenantId } = useAuth();
  return useQuery({
    queryKey: queryKeys.models.inputContract(activeTenantId),
    queryFn: ({ signal }) => getActiveModelInputContract(apiClient, signal),
    enabled,
  });
}

export function useActiveModelRuntimeReadinessQuery(enabled = true) {
  const { apiClient, activeTenantId } = useAuth();
  return useQuery({
    queryKey: queryKeys.models.runtimeReadiness(activeTenantId),
    queryFn: ({ signal }) => getActiveModelRuntimeReadiness(apiClient, signal),
    enabled,
  });
}

export function useRunProvenanceQuery(
  sessionId: string | undefined,
  runId: string | undefined,
  enabled = true,
) {
  const { apiClient, activeTenantId } = useAuth();
  return useQuery({
    queryKey: queryKeys.sessions.provenance(sessionId ?? '', runId ?? '', activeTenantId),
    queryFn: ({ signal }) => getRunProvenance(apiClient, sessionId!, runId!, signal),
    enabled: enabled && Boolean(sessionId) && Boolean(runId),
  });
}

export function useStudyMetadataQuery(sessionId: string | undefined, enabled = true) {
  const { apiClient, activeTenantId } = useAuth();
  return useQuery({
    queryKey: queryKeys.sessions.metadata(sessionId ?? '', activeTenantId),
    queryFn: ({ signal }) => getStudyMetadata(apiClient, sessionId!, signal),
    enabled: enabled && Boolean(sessionId),
  });
}

export function useStudyAssetVersionsQuery(sessionId: string | undefined, enabled = true) {
  const { apiClient, activeTenantId } = useAuth();
  return useQuery({
    queryKey: queryKeys.sessions.assets(sessionId ?? '', activeTenantId),
    queryFn: ({ signal }) => listAssetVersions(apiClient, sessionId!, signal),
    enabled: enabled && Boolean(sessionId),
  });
}

export function useAssetMappingHistoryQuery(
  sessionId: string | undefined,
  assetVersionId: string | undefined,
  enabled = true,
) {
  const { apiClient, activeTenantId } = useAuth();
  return useQuery({
    queryKey: queryKeys.sessions.assetMappings(sessionId ?? '', assetVersionId ?? '', activeTenantId),
    queryFn: ({ signal }) => listMappingDecisions(apiClient, sessionId!, assetVersionId!, signal),
    enabled: enabled && Boolean(sessionId) && Boolean(assetVersionId),
  });
}

export function useStudyReadinessQuery(sessionId: string | undefined, enabled = true) {
  const { apiClient, activeTenantId } = useAuth();
  return useQuery({
    queryKey: queryKeys.sessions.readiness(sessionId ?? '', activeTenantId),
    queryFn: ({ signal }) => getStudyReadiness(apiClient, sessionId!, signal),
    enabled: enabled && Boolean(sessionId),
  });
}

function invalidateStudy(qc: ReturnType<typeof useQueryClient>, sessionId: string) {
  void qc.invalidateQueries({ queryKey: queryKeys.sessions.all });
  void qc.invalidateQueries({ queryKey: queryKeys.sessions.detail(sessionId) });
}

export function useUpdateStudyMetadataMutation(sessionId: string) {
  const { apiClient } = useAuth();
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (body: UpdateStudyMetadataRequest) => updateStudyMetadata(apiClient, sessionId, body),
    onSuccess: () => invalidateStudy(qc, sessionId),
  });
}

export function useMultiFileUploadMutation(sessionId: string) {
  const { apiClient } = useAuth();
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (params: {
      files: readonly File[];
      idempotencyKey?: string;
      onProgress?: (event: UploadProgressEvent) => void;
    }) => uploadMultipleAssets(apiClient, sessionId, params.files, params),
    onSuccess: () => invalidateStudy(qc, sessionId),
  });
}

export function useConfirmAssetMappingMutation(sessionId: string) {
  const { apiClient } = useAuth();
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (params: { assetVersionId: string; body: ConfirmAssetMappingRequest }) =>
      confirmAssetMapping(apiClient, sessionId, params.assetVersionId, params.body),
    onSuccess: () => invalidateStudy(qc, sessionId),
  });
}

export function useSubmitStudyMutation(sessionId: string) {
  const { apiClient } = useAuth();
  const qc = useQueryClient();
  return useMutation({
    mutationFn: () => submitStudyForProcessing(apiClient, sessionId),
    onSuccess: () => invalidateStudy(qc, sessionId),
  });
}
