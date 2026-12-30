package com.somnisense.advanced.web;

import com.somnisense.advanced.domain.DomainEnums;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class P3Dtos {

    private P3Dtos() {
    }

    public record RunInputAssetProvenanceDto(
            UUID inputId,
            DomainEnums.StreamKind streamKind,
            DomainEnums.AssetSource assetSource,
            UUID assetVersionId,
            UUID legacyStreamAssetId,
            Integer versionNumber,
            String sha256Hex,
            long byteSize,
            Instant pinnedAt
    ) {
    }

    public record RunProvenanceResponse(
            UUID runId,
            UUID sessionId,
            UUID tenantId,
            String patientPseudonym,
            DomainEnums.JobStatus jobStatus,
            DomainEnums.AssetSource assetSource,
            String inputContractVersion,
            String inputSnapshotSha256,
            String modelTag,
            String modelBundleSha256,
            String modelManifestUri,
            String calibratorSha256,
            String preprocessingDigest,
            String runtimeVersion,
            String outputNpzSha256,
            String idempotencyKey,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt,
            List<RunInputAssetProvenanceDto> pinnedInputs,
            String researchDisclaimer
    ) {
    }
}
