package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.PatientAllergyEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientAllergyRepository extends JpaRepository<PatientAllergyEntity, UUID> {

    List<PatientAllergyEntity> findAllByTenantIdAndPatientIdOrderByRecordedAtDesc(UUID tenantId, UUID patientId);

    Optional<PatientAllergyEntity> findByAllergyIdAndPatientIdAndTenantId(
            UUID allergyId, UUID patientId, UUID tenantId);
}
