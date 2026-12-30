package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudyAssetVersionRepository extends JpaRepository<StudyAssetVersionEntity, UUID> {
    boolean existsBySession_SessionId(UUID sessionId);
    List<StudyAssetVersionEntity> findAllBySession_SessionIdOrderByCreatedAtDescVersionNumberDesc(UUID sessionId);
    List<StudyAssetVersionEntity> findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(UUID sessionId);
    Optional<StudyAssetVersionEntity> findByAssetVersionIdAndSession_SessionId(UUID assetVersionId, UUID sessionId);
    Optional<StudyAssetVersionEntity> findBySession_SessionIdAndUploadIdempotencyKey(UUID sessionId, String uploadIdempotencyKey);
    Optional<StudyAssetVersionEntity> findFirstBySession_SessionIdAndLogicalChannelKeyAndCurrentTrue(
            UUID sessionId, String logicalChannelKey);
    Optional<StudyAssetVersionEntity> findFirstBySession_SessionIdAndStreamKindAndCurrentTrue(
            UUID sessionId, DomainEnums.StreamKind streamKind);
    Optional<StudyAssetVersionEntity> findFirstBySession_SessionIdAndSha256HexAndLogicalChannelKeyOrderByCreatedAtDesc(
            UUID sessionId, String sha256Hex, String logicalChannelKey);

    @Query("SELECT COALESCE(MAX(a.versionNumber), 0) FROM StudyAssetVersionEntity a "
            + "WHERE a.session.sessionId = :sessionId AND a.logicalChannelKey = :channelKey")
    int findMaxVersionNumber(@Param("sessionId") UUID sessionId, @Param("channelKey") String channelKey);
}
