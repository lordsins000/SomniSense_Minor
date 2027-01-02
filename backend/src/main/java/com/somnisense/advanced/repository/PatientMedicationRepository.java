package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.PatientMedicationEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientMedicationRepository extends JpaRepository<PatientMedicationEntity, UUID> {

    List<PatientMedicationEntity> findAllByTenantIdAndPatientIdOrderByRecordedAtDesc(UUID tenantId, UUID patientId);

    Optional<PatientMedicationEntity> findByMedicationIdAndPatientIdAndTenantId(
            UUID medicationId, UUID patientId, UUID tenantId);
}
