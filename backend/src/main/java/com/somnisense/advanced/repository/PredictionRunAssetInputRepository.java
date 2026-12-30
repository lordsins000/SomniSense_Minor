package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.PredictionRunAssetInputEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PredictionRunAssetInputRepository extends JpaRepository<PredictionRunAssetInputEntity, UUID> {
    List<PredictionRunAssetInputEntity> findAllByRunIdOrderByStreamKindAsc(UUID runId);
    List<PredictionRunAssetInputEntity> findAllBySessionIdAndRunIdOrderByStreamKindAsc(UUID sessionId, UUID runId);
}
