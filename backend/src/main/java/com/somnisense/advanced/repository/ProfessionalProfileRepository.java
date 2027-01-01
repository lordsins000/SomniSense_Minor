package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.ProfessionalProfileEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProfessionalProfileRepository extends JpaRepository<ProfessionalProfileEntity, UUID> {

    List<ProfessionalProfileEntity> findAllByPrimaryTenantIdOrderByDisplayNameAsc(UUID primaryTenantId);
}
