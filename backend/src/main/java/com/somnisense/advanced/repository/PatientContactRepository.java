package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.PatientContactEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatientContactRepository extends JpaRepository<PatientContactEntity, UUID> {

    Optional<PatientContactEntity> findByPatientIdAndTenantId(UUID patientId, UUID tenantId);

    @Query("""
            SELECT c FROM PatientContactEntity c
            WHERE c.tenantId = :tenantId
              AND c.email IS NOT NULL
              AND LOWER(TRIM(c.email)) = LOWER(TRIM(:email))
            """)
    List<PatientContactEntity> findAllByTenantIdAndEmailIgnoreCase(
            @Param("tenantId") UUID tenantId,
            @Param("email") String email
    );
}
