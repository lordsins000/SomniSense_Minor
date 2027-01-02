package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.UserEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
    Optional<UserEntity> findByOidcIssuerAndOidcSubject(String oidcIssuer, String oidcSubject);
    List<UserEntity> findByOidcSubject(String oidcSubject);
    List<UserEntity> findAllByOrderByCreatedAtDesc();

    @Query(value = "SELECT public.internal_sync_oidc_email_verification(:issuer, :subject, :email, :emailVerified)", nativeQuery = true)
    Boolean syncOidcEmailVerification(
            @Param("issuer") String issuer,
            @Param("subject") String subject,
            @Param("email") String email,
            @Param("emailVerified") boolean emailVerified
    );

    @Query(value = "SELECT public.internal_clinician_eligible_in_tenant(:tenantId, :userId)", nativeQuery = true)
    Boolean isClinicianEligibleInTenant(
            @Param("tenantId") UUID tenantId,
            @Param("userId") UUID userId
    );
}
