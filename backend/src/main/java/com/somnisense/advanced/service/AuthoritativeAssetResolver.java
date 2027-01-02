package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.AssetMappingDecisionEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.StreamAssetEntity;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import com.somnisense.advanced.repository.AssetMappingDecisionRepository;
import com.somnisense.advanced.repository.StreamAssetRepository;
import com.somnisense.advanced.repository.StudyAssetVersionRepository;
import com.somnisense.advanced.web.ApiExceptions;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Single authoritative bridge resolving recording inputs for finalization, quality audit,
 * and durable inference submission.
 *
 * Resolution rule:
 * 1. If ANY row exists in study_asset_versions for the session, study_asset_versions is the
 *    sole authoritative source of truth (never silently falls back to legacy stream_assets).
 * 2. Legacy stream_assets is used strictly as a read-only fallback for pre-P2 historical sessions
 *    with zero study_asset_versions rows.
 */
@Service
public class AuthoritativeAssetResolver {

    public static final String P6B_INPUT_CONTRACT_VERSION = "P6B_INPUT_CONTRACT_v1";

    public record ResolvedAsset(
            DomainEnums.StreamKind streamKind,
            DomainEnums.AssetSource source,
            UUID assetVersionId,
            UUID legacyStreamAssetId,
            Integer versionNumber,
            String storageUri,
            String sha256Hex,
            long byteSize,
            String timestampColumn,
            String measurementColumn,
            String timezoneOverride
    ) {
        public ResolvedAsset(
                DomainEnums.StreamKind streamKind,
                DomainEnums.AssetSource source,
                UUID assetVersionId,
                UUID legacyStreamAssetId,
                Integer versionNumber,
                String storageUri,
                String sha256Hex,
                long byteSize
        ) {
            this(streamKind, source, assetVersionId, legacyStreamAssetId, versionNumber,
                    storageUri, sha256Hex, byteSize, null, null, null);
        }
    }

    public record ResolvedAssetSnapshot(
            DomainEnums.AssetSource source,
            List<ResolvedAsset> assets,
            String inputSnapshotSha256
    ) {
        public ResolvedAsset find(DomainEnums.StreamKind kind) {
            return assets.stream()
                    .filter(a -> a.streamKind() == kind)
                    .findFirst()
                    .orElse(null);
        }
    }

    private final StudyAssetVersionRepository assetVersionRepository;
    private final StreamAssetRepository streamAssetRepository;
    private final AssetMappingDecisionRepository mappingDecisionRepository;

    public AuthoritativeAssetResolver(
            StudyAssetVersionRepository assetVersionRepository,
            StreamAssetRepository streamAssetRepository
    ) {
        this(assetVersionRepository, streamAssetRepository, null);
    }

    @Autowired
    public AuthoritativeAssetResolver(
            StudyAssetVersionRepository assetVersionRepository,
            StreamAssetRepository streamAssetRepository,
            AssetMappingDecisionRepository mappingDecisionRepository
    ) {
        this.assetVersionRepository = assetVersionRepository;
        this.streamAssetRepository = streamAssetRepository;
        this.mappingDecisionRepository = mappingDecisionRepository;
    }

    public ResolvedAssetSnapshot resolveForSession(RecordingSessionEntity session, boolean requireValidForInference) {
        UUID sessionId = session.getSessionId();
        UUID sessionTenantId = session.getTenantId();

        if (assetVersionRepository.existsBySession_SessionId(sessionId)) {
            List<StudyAssetVersionEntity> current = assetVersionRepository
                    .findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId);
            Map<DomainEnums.StreamKind, ResolvedAsset> byKind = new LinkedHashMap<>();

            for (StudyAssetVersionEntity v : current) {
                if (sessionTenantId != null && !sessionTenantId.equals(v.getTenantId())) {
                    throw new ApiExceptions.ConflictException(
                            "CROSS_TENANT_ASSET_REFERENCE",
                            "Recording asset version does not belong to the study's tenant."
                    );
                }
                if (v.getStreamKind() == null) {
                    continue;
                }
                if (v.getMappingStatus() != DomainEnums.MappingStatus.AUTO_MAPPED
                        && v.getMappingStatus() != DomainEnums.MappingStatus.USER_CONFIRMED) {
                    continue;
                }
                if (requireValidForInference && v.getValidationStatus() == DomainEnums.ValidationStatus.ERROR) {
                    if (v.getStreamKind() == DomainEnums.StreamKind.RAW_AUDIO_WAV
                            || v.getStreamKind() == DomainEnums.StreamKind.SPO2_1HZ_CSV) {
                        throw new ApiExceptions.ConflictException(
                                "ASSET_VALIDATION_FAILED",
                                "Required input " + v.getStreamKind() + " failed validation and cannot be dispatched for inference."
                        );
                    }
                    continue;
                }
                String tsCol = null;
                String measCol = null;
                String tzOverride = null;
                boolean isCsvStream = v.getStreamKind() != null && v.getStreamKind().name().endsWith("_CSV");
                if (isCsvStream && mappingDecisionRepository != null && v.getAssetVersionId() != null) {
                    List<AssetMappingDecisionEntity> decisions = mappingDecisionRepository
                            .findAllByAssetVersionIdOrderByDecidedAtDescDecisionIdDesc(v.getAssetVersionId());
                    if (decisions != null && !decisions.isEmpty()) {
                        AssetMappingDecisionEntity latest = decisions.get(0);
                        tsCol = blankToNull(latest.getTimestampColumn());
                        measCol = blankToNull(latest.getMeasurementColumn());
                        tzOverride = blankToNull(latest.getTimezoneOverride());
                    }
                }
                byKind.putIfAbsent(v.getStreamKind(), new ResolvedAsset(
                        v.getStreamKind(),
                        DomainEnums.AssetSource.STUDY_ASSET_VERSIONS,
                        v.getAssetVersionId(),
                        null,
                        v.getVersionNumber(),
                        v.getStorageUri(),
                        v.getSha256Hex(),
                        v.getByteSize(),
                        tsCol,
                        measCol,
                        tzOverride
                ));
            }

            List<ResolvedAsset> ordered = new ArrayList<>(byKind.values());
            ordered.sort(Comparator.comparing(a -> a.streamKind().name()));
            if (requireValidForInference && (byKind.get(DomainEnums.StreamKind.RAW_AUDIO_WAV) == null
                    || byKind.get(DomainEnums.StreamKind.SPO2_1HZ_CSV) == null)) {
                throw new ApiExceptions.ConflictException(
                        "STUDY_NOT_READY",
                        "Both mapped RAW_AUDIO_WAV and SPO2_1HZ_CSV versions are required in study_asset_versions for P6B inference."
                );
            }
            return new ResolvedAssetSnapshot(
                    DomainEnums.AssetSource.STUDY_ASSET_VERSIONS,
                    List.copyOf(ordered),
                    computeSnapshotSha256(ordered)
            );
        }

        // Strict read-only fallback for pre-P2 historical sessions without study_asset_versions rows
        List<StreamAssetEntity> legacy = streamAssetRepository.findAllBySession_SessionIdOrderByCreatedAtAsc(sessionId);
        Map<DomainEnums.StreamKind, ResolvedAsset> byKind = new LinkedHashMap<>();
        for (StreamAssetEntity a : legacy) {
            byKind.put(a.getStreamKind(), new ResolvedAsset(
                    a.getStreamKind(),
                    DomainEnums.AssetSource.LEGACY_STREAM_ASSETS,
                    null,
                    a.getAssetId(),
                    null,
                    a.getStorageKey(),
                    a.getSha256Hex(),
                    a.getByteSize() != null ? a.getByteSize() : 0L
            ));
        }
        List<ResolvedAsset> ordered = new ArrayList<>(byKind.values());
        ordered.sort(Comparator.comparing(a -> a.streamKind().name()));
        return new ResolvedAssetSnapshot(
                DomainEnums.AssetSource.LEGACY_STREAM_ASSETS,
                List.copyOf(ordered),
                computeSnapshotSha256(ordered)
        );
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    public static String computeSnapshotSha256(List<ResolvedAsset> assets) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            List<ResolvedAsset> sorted = new ArrayList<>(assets);
            sorted.sort(Comparator.comparing(a -> a.streamKind().name()));
            StringBuilder canon = new StringBuilder();
            for (ResolvedAsset a : sorted) {
                String id = a.assetVersionId() != null ? a.assetVersionId().toString()
                        : (a.legacyStreamAssetId() != null ? a.legacyStreamAssetId().toString() : "none");
                canon.append(a.streamKind().name())
                        .append('|').append(a.source().name())
                        .append('|').append(id)
                        .append('|').append(a.sha256Hex() != null ? a.sha256Hex().toLowerCase() : "")
                        .append('|').append(a.timestampColumn() != null ? a.timestampColumn() : "")
                        .append('|').append(a.measurementColumn() != null ? a.measurementColumn() : "")
                        .append('|').append(a.timezoneOverride() != null ? a.timezoneOverride() : "")
                        .append('\n');
            }
            byte[] digest = md.digest(canon.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 MessageDigest unavailable", ex);
        }
    }
}
