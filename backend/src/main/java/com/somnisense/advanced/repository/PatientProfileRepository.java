package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.PatientProfileEntity;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PatientProfileRepository extends JpaRepository<PatientProfileEntity, UUID> {

    Optional<PatientProfileEntity> findByPatientIdAndTenantId(UUID patientId, UUID tenantId);

    @Query("""
            SELECT p FROM PatientProfileEntity p
            WHERE p.tenantId = :tenantId
              AND p.hospitalMrn IS NOT NULL
              AND LOWER(TRIM(p.hospitalMrn)) = LOWER(TRIM(:mrn))
            """)
    Optional<PatientProfileEntity> findByTenantIdAndMrnIgnoreCase(
            @Param("tenantId") UUID tenantId,
            @Param("mrn") String mrn
    );

    @Query("""
            SELECT p FROM PatientProfileEntity p
            WHERE p.tenantId = :tenantId
              AND LOWER(p.firstName) = LOWER(:firstName)
              AND LOWER(p.lastName) = LOWER(:lastName)
              AND (:dob IS NULL OR p.dateOfBirth = :dob)
            ORDER BY p.createdAt DESC
            """)
    List<PatientProfileEntity> findPotentialDuplicates(
            @Param("tenantId") UUID tenantId,
            @Param("firstName") String firstName,
            @Param("lastName") String lastName,
            @Param("dob") LocalDate dob
    );
}
