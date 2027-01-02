package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.AssetMappingDecisionEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetMappingDecisionRepository extends JpaRepository<AssetMappingDecisionEntity, UUID> {
    List<AssetMappingDecisionEntity> findAllByAssetVersionIdOrderByDecidedAtDesc(UUID assetVersionId);
    List<AssetMappingDecisionEntity> findAllByAssetVersionIdOrderByDecidedAtDescDecisionIdDesc(UUID assetVersionId);
    List<AssetMappingDecisionEntity> findAllBySessionIdOrderByDecidedAtDesc(UUID sessionId);
}
