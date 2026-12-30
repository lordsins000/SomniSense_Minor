package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.ClinicalReportEntity;
import com.somnisense.advanced.domain.DomainEnums;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClinicalReportRepository extends JpaRepository<ClinicalReportEntity, UUID> {

    @EntityGraph(attributePaths = {"session", "patient"})
    List<ClinicalReportEntity> findAllBySession_SessionIdOrderByVersionNumberDesc(UUID sessionId);

    @EntityGraph(attributePaths = {"session", "patient"})
    Optional<ClinicalReportEntity> findByReportIdAndSession_SessionId(UUID reportId, UUID sessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM ClinicalReportEntity r WHERE r.reportId = :reportId AND r.session.sessionId = :sessionId")
    Optional<ClinicalReportEntity> findLockedByReportIdAndSessionId(
            @Param("reportId") UUID reportId,
            @Param("sessionId") UUID sessionId
    );

    Optional<ClinicalReportEntity> findFirstBySession_SessionIdAndCurrentVersionTrue(UUID sessionId);

    @Query("SELECT COALESCE(MAX(r.versionNumber), 0) FROM ClinicalReportEntity r WHERE r.session.sessionId = :sessionId")
    int findMaxVersionNumber(@Param("sessionId") UUID sessionId);

    @EntityGraph(attributePaths = {"session", "patient"})
    @Query("""
        SELECT r FROM ClinicalReportEntity r
        WHERE r.tenantId = :tenantId
          AND r.patient.patientId = :patientId
          AND r.reportStatus = com.somnisense.advanced.domain.DomainEnums$ClinicalReportStatus.RELEASED
          AND r.releasedAt IS NOT NULL
          AND r.patient.cohortOrigin <> com.somnisense.advanced.domain.DomainEnums$CohortOrigin.SYNTHETIC_SIM
          AND SUBSTRING(r.patient.patientPseudonym, 1, 8) <> 'ADV_SIM_'
        ORDER BY r.releasedAt DESC, r.versionNumber DESC
        """)
    List<ClinicalReportEntity> findReleasedReportsForPatient(
            @Param("tenantId") UUID tenantId,
            @Param("patientId") UUID patientId
    );

    @EntityGraph(attributePaths = {"session", "patient"})
    @Query("""
        SELECT r FROM ClinicalReportEntity r
        WHERE r.tenantId = :tenantId
          AND r.patient.patientId = :patientId
          AND r.reportId = :reportId
          AND r.reportStatus = com.somnisense.advanced.domain.DomainEnums$ClinicalReportStatus.RELEASED
          AND r.releasedAt IS NOT NULL
          AND r.patient.cohortOrigin <> com.somnisense.advanced.domain.DomainEnums$CohortOrigin.SYNTHETIC_SIM
          AND SUBSTRING(r.patient.patientPseudonym, 1, 8) <> 'ADV_SIM_'
        """)
    Optional<ClinicalReportEntity> findReleasedReportForPatient(
            @Param("tenantId") UUID tenantId,
            @Param("patientId") UUID patientId,
            @Param("reportId") UUID reportId
    );

    boolean existsBySession_SessionIdAndReportStatusIn(UUID sessionId, List<DomainEnums.ClinicalReportStatus> statuses);
}
