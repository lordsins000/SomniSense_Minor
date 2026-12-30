package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface PatientRepository extends JpaRepository<PatientEntity, UUID>, JpaSpecificationExecutor<PatientEntity> {
    Optional<PatientEntity> findByPatientPseudonym(String patientPseudonym);
    Optional<PatientEntity> findByTenantIdAndPatientPseudonym(UUID tenantId, String patientPseudonym);
    Optional<PatientEntity> findByTenantIdIsNullAndPatientPseudonym(String patientPseudonym);
    Optional<PatientEntity> findByTenantIdAndExternalMrn(UUID tenantId, String externalMrn);
    List<PatientEntity> findAllByOrderByCreatedAtDesc();
    List<PatientEntity> findAllByCohortOriginOrderByCreatedAtDesc(DomainEnums.CohortOrigin cohortOrigin);
}
