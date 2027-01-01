package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.PatientClinicalContextEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientClinicalContextRepository extends JpaRepository<PatientClinicalContextEntity, UUID> {

    Optional<PatientClinicalContextEntity> findByPatientIdAndTenantId(UUID patientId, UUID tenantId);
}
