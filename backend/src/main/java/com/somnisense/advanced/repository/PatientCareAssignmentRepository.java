package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientCareAssignmentEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientCareAssignmentRepository extends JpaRepository<PatientCareAssignmentEntity, UUID> {

    List<PatientCareAssignmentEntity> findAllByTenantIdAndPatientIdOrderByAssignedAtDesc(UUID tenantId, UUID patientId);

    Optional<PatientCareAssignmentEntity> findByAssignmentIdAndPatientIdAndTenantId(
            UUID assignmentId, UUID patientId, UUID tenantId);

    boolean existsByTenantIdAndPatientIdAndClinicianUserIdAndAssignmentRoleAndAssignmentStatus(
            UUID tenantId,
            UUID patientId,
            UUID clinicianUserId,
            DomainEnums.CareAssignmentRole assignmentRole,
            DomainEnums.CareAssignmentStatus assignmentStatus
    );
}
