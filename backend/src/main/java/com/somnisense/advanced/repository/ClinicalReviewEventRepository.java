package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.ClinicalReviewEventEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicalReviewEventRepository extends JpaRepository<ClinicalReviewEventEntity, UUID> {
    List<ClinicalReviewEventEntity> findAllBySessionIdOrderByCreatedAtDesc(UUID sessionId);
}
