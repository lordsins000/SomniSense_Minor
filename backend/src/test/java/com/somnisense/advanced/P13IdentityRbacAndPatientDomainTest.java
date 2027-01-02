package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.config.AppProperties;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.PatientUserLinkEntity;
import com.somnisense.advanced.domain.PlatformRoleEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.TenantEntity;
import com.somnisense.advanced.domain.TenantMembershipEntity;
import com.somnisense.advanced.domain.UserEntity;
import com.somnisense.advanced.repository.PatientRepository;
import com.somnisense.advanced.repository.PatientUserLinkRepository;
import com.somnisense.advanced.repository.PlatformRoleRepository;
import com.somnisense.advanced.repository.PredictionRunRepository;
import com.somnisense.advanced.repository.RecordingSessionRepository;
import com.somnisense.advanced.repository.SessionOwnerUserMapRepository;
import com.somnisense.advanced.repository.SessionReviewerAssignmentRepository;
import com.somnisense.advanced.repository.SessionTenantMapRepository;
import com.somnisense.advanced.repository.StreamAssetRepository;
import com.somnisense.advanced.repository.TenantMembershipRepository;
import com.somnisense.advanced.repository.TenantPatientLinkRepository;
import com.somnisense.advanced.repository.TenantRepository;
import com.somnisense.advanced.repository.UserRepository;
import com.somnisense.advanced.config.OidcProperties;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.security.JdbcOidcSessionRegistry;
import com.somnisense.advanced.security.SessionAccessGuard;
import com.somnisense.advanced.security.SessionRevocationService;
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.IdentityLifecycleService;
import com.somnisense.advanced.service.PatientConsentService;
import com.somnisense.advanced.service.PatientRegistryService;
import com.somnisense.advanced.service.SessionService;
import com.somnisense.advanced.storage.BlobStoragePort;
import com.somnisense.advanced.web.ApiDtos;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.PatientController;
import com.somnisense.advanced.web.RegistryAndAuditController;
import com.somnisense.advanced.web.SessionController;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Comprehensive unit/authorization matrix for P1.3:
 * F-004 (account lifecycle), F-005 (role/permission enforcement), F-006 (patient domain),
 * F-013 (active-tenant role scoping), F-015a (no implicit admin clinical access),
 * F-015b (patient blocked from /api/v1/models), and F-016 (session revocation hygiene).
 */
class P13IdentityRbacAndPatientDomainTest {

    private static final String ISSUER = "https://idp.example.org/realms/somnisense";

    private static TenantEntity tenant(UUID id, String slug, DomainEnums.TenantStatus status) {
        TenantEntity t = new TenantEntity(slug, slug);
        ReflectionTestUtils.setField(t, "tenantId", id);
        t.setTenantStatus(status);
        return t;
    }

    private static UserEntity user(UUID id, String subject, DomainEnums.AccountStatus status) {
        UserEntity u = new UserEntity(ISSUER, subject, subject, status);
        ReflectionTestUtils.setField(u, "userId", id);
        return u;
    }

    private static Authentication jwtAuth(String subject, String... roles) {
        Jwt jwt = Jwt.withTokenValue("tok-" + subject)
                .header("alg", "RS256")
                .claim("iss", ISSUER)
                .subject(subject)
                .build();
        var authorities = java.util.Arrays.stream(roles)
                .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                .toList();
        return new JwtAuthenticationToken(jwt, authorities, subject);
    }

    private record LifecycleHarness(
            IdentityLifecycleService service,
            TenantRepository tenantRepo,
            UserRepository userRepo,
            PlatformRoleRepository platformRoleRepo,
            TenantMembershipRepository membershipRepo,
            PatientUserLinkRepository linkRepo,
            PatientRepository patientRepo,
            AuditService audit,
            SessionRevocationService revocation
    ) {}

    @SuppressWarnings("unchecked")
    private static LifecycleHarness newHarness() {
        TenantRepository tenantRepo = mock(TenantRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        PlatformRoleRepository platformRoleRepo = mock(PlatformRoleRepository.class);
        TenantMembershipRepository membershipRepo = mock(TenantMembershipRepository.class);
        TenantPatientLinkRepository tplRepo = mock(TenantPatientLinkRepository.class);
        PatientUserLinkRepository linkRepo = mock(PatientUserLinkRepository.class);
        PatientRepository patientRepo = mock(PatientRepository.class);
        AuditService audit = mock(AuditService.class);
        SessionRevocationService revocation = mock(SessionRevocationService.class);
        ObjectProvider<SessionRevocationService> revProvider = mock(ObjectProvider.class);
        when(revProvider.getIfAvailable()).thenReturn(revocation);

        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        AppProperties props = new AppProperties(
                new AppProperties.StorageProperties("./tmp", 1024, 1024),
                new AppProperties.SecurityProperties(false, null),
                null,
                null
        );
        IdentityLifecycleService svc = new IdentityLifecycleService(
                tenantRepo, userRepo, platformRoleRepo, membershipRepo,
                tplRepo, linkRepo, patientRepo, audit, env, props, revProvider
        );
        return new LifecycleHarness(svc, tenantRepo, userRepo, platformRoleRepo, membershipRepo, linkRepo, patientRepo, audit, revocation);
    }

    @Test
    void f015aAndF015b_controllerPreAuthorizeEnforcesStrictRoleBoundaries() throws Exception {
        // PatientController: doctor + staff only; admin and patient excluded
        for (Method m : new Method[]{
                PatientController.class.getMethod("listPatients", DomainEnums.CohortOrigin.class, String.class, int.class, UUID.class, Authentication.class),
                PatientController.class.getMethod("createPatient", ApiDtos.CreatePatientRequest.class, UUID.class, Authentication.class),
                PatientController.class.getMethod("getPatient", UUID.class, UUID.class, Authentication.class),
                PatientController.class.getMethod("updatePatient", UUID.class, ApiDtos.UpdatePatientRequest.class, UUID.class, Authentication.class),
                PatientController.class.getMethod("getPatientConsent", UUID.class, UUID.class, Authentication.class),
                PatientController.class.getMethod("recordPatientConsent", UUID.class, ApiDtos.RecordPatientConsentRequest.class, UUID.class, Authentication.class)
        }) {
            PreAuthorize pa = m.getAnnotation(PreAuthorize.class);
            assertThat(pa).as(m.getName()).isNotNull();
            assertThat(pa.value()).isEqualTo("hasAnyRole('researcher_analyst','clinician_reviewer')");
        }

        // SessionController.listSessions: excludes system_admin and patient
        PreAuthorize listSessionsPa = SessionController.class
                .getMethod("listSessions", Authentication.class)
                .getAnnotation(PreAuthorize.class);
        assertThat(listSessionsPa).isNotNull();
        assertThat(listSessionsPa.value()).isEqualTo("hasAnyRole('researcher_analyst','clinician_reviewer')");

        // RegistryAndAuditController.listModels: excludes patient explicitly
        PreAuthorize modelsPa = RegistryAndAuditController.class
                .getMethod("listModels", Authentication.class)
                .getAnnotation(PreAuthorize.class);
        assertThat(modelsPa).isNotNull();
        assertThat(modelsPa.value()).isEqualTo("hasAnyRole('researcher_analyst','clinician_reviewer','ml_operator','system_admin')");
        assertThat(modelsPa.value()).doesNotContain("patient");
    }

    @Test
    void f015a_sessionAccessGuardAndListVisibleSessionsDenyAdminImplicitClinicalAccess() {
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        SessionReviewerAssignmentRepository assignmentRepo = mock(SessionReviewerAssignmentRepository.class);
        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        SessionAccessGuard guard = new SessionAccessGuard(sessionRepo, assignmentRepo, runRepo);

        UUID sessionId = UUID.randomUUID();
        when(sessionRepo.existsBySessionIdAndOwnerSubject(sessionId, "staff-1")).thenReturn(true);
        when(assignmentRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "doc-1")).thenReturn(true);

        Authentication admin = new UsernamePasswordAuthenticationToken("admin-1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_system_admin")));
        Authentication staff = new UsernamePasswordAuthenticationToken("staff-1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_researcher_analyst")));
        Authentication doctor = new UsernamePasswordAuthenticationToken("doc-1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_clinician_reviewer")));
        Authentication otherDoc = new UsernamePasswordAuthenticationToken("doc-2", "n/a", List.of(new SimpleGrantedAuthority("ROLE_clinician_reviewer")));
        Authentication patient = new UsernamePasswordAuthenticationToken("pat-1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_patient")));

        // canReadSession
        assertThat(guard.canReadSession(sessionId, admin)).isFalse();
        assertThat(guard.canReadSession(sessionId, staff)).isTrue();
        assertThat(guard.canReadSession(sessionId, doctor)).isTrue();
        assertThat(guard.canReadSession(sessionId, otherDoc)).isFalse();
        assertThat(guard.canReadSession(sessionId, patient)).isFalse();

        // canManageAssignments
        assertThat(guard.canManageAssignments(sessionId, admin)).isFalse();
        assertThat(guard.canManageAssignments(sessionId, staff)).isTrue();
        assertThat(guard.canManageAssignments(sessionId, doctor)).isFalse();
        assertThat(guard.canManageAssignments(sessionId, patient)).isFalse();

        // SessionService.listVisibleSessions returns empty for pure system_admin
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        SessionService sessionService = new SessionService(
                mock(PatientRepository.class),
                sessionRepo,
                assignmentRepo,
                mock(StreamAssetRepository.class),
                mock(TenantPatientLinkRepository.class),
                mock(SessionTenantMapRepository.class),
                mock(SessionOwnerUserMapRepository.class),
                mock(IdentityLifecycleService.class),
                mock(BlobStoragePort.class),
                mock(AuditService.class),
                tx
        );
        assertThat(sessionService.listVisibleSessions(admin)).isEmpty();
        verify(sessionRepo, never()).findAllByOrderByIngestedAtDesc();
        verify(sessionRepo, never()).findAll();
    }

    @Test
    void f013_activeTenantRoleResolutionNeverCombinesRolesAndFailsClosedForUnauthorizedTenant() {
        var h = newHarness();
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID tenantC = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        TenantEntity ta = tenant(tenantA, "clinic-a", DomainEnums.TenantStatus.ACTIVE);
        TenantEntity tb = tenant(tenantB, "clinic-b", DomainEnums.TenantStatus.ACTIVE);
        UserEntity multiUser = user(userId, "multi-sub", DomainEnums.AccountStatus.ACTIVE);

        TenantMembershipEntity mA = new TenantMembershipEntity(ta, multiUser, DomainEnums.TenantRole.clinician_reviewer);
        TenantMembershipEntity mB = new TenantMembershipEntity(tb, multiUser, DomainEnums.TenantRole.patient);

        when(h.userRepo().findByOidcIssuerAndOidcSubject(ISSUER, "multi-sub")).thenReturn(Optional.of(multiUser));
        when(h.platformRoleRepo().findAllByUser_UserId(userId)).thenReturn(List.of());
        when(h.membershipRepo().findAllByUser_UserIdOrderByCreatedAtAsc(userId)).thenReturn(List.of(mA, mB));

        Authentication auth = jwtAuth("multi-sub", "clinician_reviewer", "patient");

        // Tenant A -> ONLY clinician_reviewer
        var dA = h.service().evaluateRequestLifecycle(auth, "/api/v1/patients", "GET", tenantA.toString());
        assertThat(dA.allowed()).isTrue();
        assertThat(dA.authoritativeRoles()).extracting(Object::toString).containsExactly("ROLE_clinician_reviewer");
        assertThat(dA.dbContext().tenantId()).isEqualTo(tenantA.toString());

        // Tenant B -> ONLY patient
        var dB = h.service().evaluateRequestLifecycle(auth, "/api/v1/patient/consent", "GET", tenantB.toString());
        assertThat(dB.allowed()).isTrue();
        assertThat(dB.authoritativeRoles()).extracting(Object::toString).containsExactly("ROLE_patient");
        assertThat(dB.dbContext().tenantId()).isEqualTo(tenantB.toString());

        // Tenant C (no membership) -> 403 TENANT_ACCESS_DENIED
        var dC = h.service().evaluateRequestLifecycle(auth, "/api/v1/patients", "GET", tenantC.toString());
        assertThat(dC.allowed()).isFalse();
        assertThat(dC.errorCode()).isEqualTo("TENANT_ACCESS_DENIED");
        assertThat(dC.httpStatus().value()).isEqualTo(403);

        // Suspended membership in Tenant A -> 403 TENANT_ACCESS_DENIED
        mA.setMembershipStatus(DomainEnums.MembershipStatus.SUSPENDED);
        var dASuspended = h.service().evaluateRequestLifecycle(auth, "/api/v1/patients", "GET", tenantA.toString());
        assertThat(dASuspended.allowed()).isFalse();
        assertThat(dASuspended.errorCode()).isEqualTo("TENANT_ACCESS_DENIED");

        // Suspended Tenant A (even with ACTIVE membership) -> 403 TENANT_ACCESS_DENIED
        mA.setMembershipStatus(DomainEnums.MembershipStatus.ACTIVE);
        ta.setTenantStatus(DomainEnums.TenantStatus.SUSPENDED);
        var dATenantSusp = h.service().evaluateRequestLifecycle(auth, "/api/v1/patients", "GET", tenantA.toString());
        assertThat(dATenantSusp.allowed()).isFalse();
        assertThat(dATenantSusp.errorCode()).isEqualTo("TENANT_ACCESS_DENIED");

        // Invalid UUID X-Tenant-ID -> 400 INVALID_TENANT_ID
        var dBad = h.service().evaluateRequestLifecycle(auth, "/api/v1/patients", "GET", "not-a-uuid");
        assertThat(dBad.allowed()).isFalse();
        assertThat(dBad.errorCode()).isEqualTo("INVALID_TENANT_ID");
        assertThat(dBad.httpStatus().value()).isEqualTo(400);

        // /api/v1/auth/me still allows inspecting own memberships even with unauthorized X-Tenant-ID
        var dMe = h.service().evaluateRequestLifecycle(auth, "/api/v1/auth/me", "GET", tenantC.toString());
        assertThat(dMe.allowed()).isTrue();
    }

    @Test
    void f005AndF015a_resolveActiveTenantForPatientWriteAllowsDoctorAndStaffButDeniesPureAdmin() {
        var h = newHarness();
        UUID tenantA = UUID.randomUUID();
        TenantEntity ta = tenant(tenantA, "clinic-a", DomainEnums.TenantStatus.ACTIVE);
        when(h.tenantRepo().findById(tenantA)).thenReturn(Optional.of(ta));

        UUID adminId = UUID.randomUUID();
        UserEntity adminUser = user(adminId, "admin-sub", DomainEnums.AccountStatus.ACTIVE);
        when(h.userRepo().findByOidcIssuerAndOidcSubject(ISSUER, "admin-sub")).thenReturn(Optional.of(adminUser));
        when(h.platformRoleRepo().existsByUser_UserIdAndRoleName(adminId, DomainEnums.PlatformRoleName.system_admin)).thenReturn(true);
        when(h.membershipRepo().existsByTenant_TenantIdAndUser_UserIdAndTenantRoleAndMembershipStatus(
                tenantA, adminId, DomainEnums.TenantRole.researcher_analyst, DomainEnums.MembershipStatus.ACTIVE)).thenReturn(false);
        when(h.membershipRepo().existsByTenant_TenantIdAndUser_UserIdAndTenantRoleAndMembershipStatus(
                tenantA, adminId, DomainEnums.TenantRole.clinician_reviewer, DomainEnums.MembershipStatus.ACTIVE)).thenReturn(false);

        assertThatThrownBy(() -> h.service().resolveActiveTenantForPatientWrite(jwtAuth("admin-sub", "system_admin"), tenantA))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("TENANT_MEMBERSHIP_REQUIRED");

        UUID docId = UUID.randomUUID();
        UserEntity docUser = user(docId, "doc-sub", DomainEnums.AccountStatus.ACTIVE);
        when(h.userRepo().findByOidcIssuerAndOidcSubject(ISSUER, "doc-sub")).thenReturn(Optional.of(docUser));
        when(h.membershipRepo().existsByTenant_TenantIdAndUser_UserIdAndTenantRoleAndMembershipStatus(
                tenantA, docId, DomainEnums.TenantRole.clinician_reviewer, DomainEnums.MembershipStatus.ACTIVE)).thenReturn(true);

        assertThat(h.service().resolveActiveTenantForPatientWrite(jwtAuth("doc-sub", "clinician_reviewer"), tenantA).getTenantId())
                .isEqualTo(tenantA);
    }

    @Test
    void f004AndF016_revocationAndLifecycleChangesInvalidateActiveSessionsWithoutUnnecessaryGlobalLogoutOnTenantSuspend() {
        var h = newHarness();
        UUID adminId = UUID.randomUUID();
        UUID targetId = UUID.randomUUID();
        UUID patientId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();

        UserEntity admin = user(adminId, "admin-1", DomainEnums.AccountStatus.ACTIVE);
        UserEntity target = user(targetId, "target-1", DomainEnums.AccountStatus.ACTIVE);
        TenantEntity t = tenant(tenantId, "clinic-1", DomainEnums.TenantStatus.ACTIVE);
        PatientEntity patient = new PatientEntity("ADV_APSAA_1234", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        ReflectionTestUtils.setField(patient, "patientId", patientId);

        when(h.userRepo().findByOidcIssuerAndOidcSubject(ISSUER, "admin-1")).thenReturn(Optional.of(admin));
        when(h.platformRoleRepo().existsByUser_UserIdAndRoleName(adminId, DomainEnums.PlatformRoleName.system_admin)).thenReturn(true);
        when(h.platformRoleRepo().isUserActiveWithRole(adminId, DomainEnums.PlatformRoleName.system_admin)).thenReturn(true);
        when(h.platformRoleRepo().isUserActiveWithRole(targetId, DomainEnums.PlatformRoleName.system_admin)).thenReturn(false);
        when(h.userRepo().findById(targetId)).thenReturn(Optional.of(target));
        when(h.userRepo().save(any(UserEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(h.tenantRepo().findById(tenantId)).thenReturn(Optional.of(t));
        when(h.tenantRepo().save(any(TenantEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(h.patientRepo().findById(patientId)).thenReturn(Optional.of(patient));

        Authentication adminAuth = jwtAuth("admin-1", "system_admin");

        // 1. Tenant suspension does NOT trigger global session kill for multi-tenant users
        h.service().updateTenantStatus(tenantId, DomainEnums.TenantStatus.SUSPENDED, adminAuth);
        verify(h.revocation(), never()).revokeAllSessionsForUser(any());
        t.setTenantStatus(DomainEnums.TenantStatus.ACTIVE);

        // 2a. Membership reactivation (ACTIVE) does NOT revoke sessions
        TenantMembershipEntity membership = new TenantMembershipEntity(t, target, DomainEnums.TenantRole.clinician_reviewer);
        when(h.membershipRepo().findByTenant_TenantIdAndUser_UserIdAndTenantRole(
                tenantId, targetId, DomainEnums.TenantRole.clinician_reviewer)).thenReturn(Optional.of(membership));
        when(h.membershipRepo().save(any(TenantMembershipEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        h.service().updateTenantMembershipStatus(tenantId, targetId, DomainEnums.TenantRole.clinician_reviewer, DomainEnums.MembershipStatus.ACTIVE, adminAuth);
        verify(h.revocation(), never()).revokeAllSessionsForUser(target);

        // 2b. Membership suspension revokes user sessions
        h.service().updateTenantMembershipStatus(tenantId, targetId, DomainEnums.TenantRole.clinician_reviewer, DomainEnums.MembershipStatus.SUSPENDED, adminAuth);
        verify(h.revocation(), times(1)).revokeAllSessionsForUser(target);

        // 3. Membership removal revokes user sessions
        h.service().revokeTenantMembership(tenantId, targetId, DomainEnums.TenantRole.clinician_reviewer, adminAuth);
        verify(h.revocation(), times(2)).revokeAllSessionsForUser(target);

        // 4. Platform role removal revokes user sessions
        PlatformRoleEntity pr = new PlatformRoleEntity(target, DomainEnums.PlatformRoleName.system_admin);
        when(h.platformRoleRepo().findByUser_UserIdAndRoleName(targetId, DomainEnums.PlatformRoleName.system_admin)).thenReturn(Optional.of(pr));
        h.service().revokePlatformRole(targetId, DomainEnums.PlatformRoleName.system_admin, adminAuth);
        verify(h.revocation(), times(3)).revokeAllSessionsForUser(target);

        // 5. Patient portal link revocation revokes user sessions
        PatientUserLinkEntity link = new PatientUserLinkEntity(patient, target);
        when(h.linkRepo().findByPatient_PatientIdAndUser_UserId(patientId, targetId)).thenReturn(Optional.of(link));
        when(h.linkRepo().saveAndFlush(any(PatientUserLinkEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        h.service().revokePatientPortalUser(patientId, targetId, adminAuth);
        verify(h.revocation(), times(4)).revokeAllSessionsForUser(target);

        // 6. Downgrading account to PENDING_ACTIVATION revokes user sessions
        h.service().updateAccountStatus(targetId, DomainEnums.AccountStatus.PENDING_ACTIVATION, adminAuth);
        verify(h.revocation(), times(5)).revokeAllSessionsForUser(target);

        // 7. Explicit admin session revocation works and audits independently (no nested REQUIRES_NEW deadlock)
        when(h.revocation().revokeAllSessionsForUser(target)).thenReturn(2);
        assertThat(h.service().revokeUserSessionsForAdmin(targetId, adminAuth)).isEqualTo(2);
        verify(h.audit()).recordIndependent(eq(adminAuth), eq("ADMIN_USER_SESSIONS_REVOKE"), eq("user:" + targetId), eq(DomainEnums.AuditOutcome.ALLOW));
    }

    @Test
    @SuppressWarnings("unchecked")
    void f006AndF014_patientDomainEnforcesTenantScopedIdentifiersAuditedUpdatesIdorAndBoundedSearch() {
        PatientRepository patientRepo = mock(PatientRepository.class);
        TenantPatientLinkRepository tplRepo = mock(TenantPatientLinkRepository.class);
        IdentityLifecycleService lifecycle = mock(IdentityLifecycleService.class);
        AuditService audit = mock(AuditService.class);

        PatientRegistryService service = new PatientRegistryService(patientRepo, tplRepo, lifecycle, audit);

        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        TenantEntity ta = tenant(tenantA, "clinic-a", DomainEnums.TenantStatus.ACTIVE);
        TenantEntity tb = tenant(tenantB, "clinic-b", DomainEnums.TenantStatus.ACTIVE);

        Authentication docA = jwtAuth("doc-a", "clinician_reviewer");
        Authentication docB = jwtAuth("doc-b", "clinician_reviewer");
        when(lifecycle.resolveActiveTenantForPatientWrite(docA, tenantA, "PATIENT_CREATE")).thenReturn(ta);
        when(lifecycle.resolveActiveTenantForPatientWrite(docA, tenantA, "PATIENT_UPDATE")).thenReturn(ta);
        when(lifecycle.resolveActiveTenantForPatientWrite(docB, tenantB, "PATIENT_CREATE")).thenReturn(tb);
        when(lifecycle.resolveActiveTenantForPatientWrite(docB, tenantB, "PATIENT_UPDATE")).thenReturn(tb);

        // Same pseudonym allowed in Tenant A and Tenant B (tenant-scoped uniqueness)
        when(patientRepo.findByTenantIdAndPatientPseudonym(tenantA, "ADV_APSAA_5001")).thenReturn(Optional.empty());
        when(patientRepo.findByTenantIdAndPatientPseudonym(tenantB, "ADV_APSAA_5001")).thenReturn(Optional.empty());
        when(patientRepo.findByTenantIdAndExternalMrn(tenantA, "MRN-100")).thenReturn(Optional.empty());
        when(patientRepo.findByTenantIdAndExternalMrn(tenantB, "MRN-100")).thenReturn(Optional.empty());
        when(patientRepo.saveAndFlush(any(PatientEntity.class))).thenAnswer(inv -> {
            PatientEntity e = inv.getArgument(0);
            if (e.getPatientId() == null) {
                ReflectionTestUtils.setField(e, "patientId", UUID.randomUUID());
            }
            return e;
        });

        var createdA = service.createPatient(
                new ApiDtos.CreatePatientRequest("ADV_APSAA_5001", DomainEnums.CohortOrigin.APSAA_V2, "Patient Alpha", "MRN-100", "Intake note"),
                tenantA, docA);
        var createdB = service.createPatient(
                new ApiDtos.CreatePatientRequest("ADV_APSAA_5001", DomainEnums.CohortOrigin.APSAA_V2, "Patient Beta", "MRN-100", null),
                tenantB, docB);

        assertThat(createdA.tenantId()).isEqualTo(tenantA);
        assertThat(createdB.tenantId()).isEqualTo(tenantB);
        assertThat(createdA.externalMrn()).isEqualTo("MRN-100");
        assertThat(createdA.updatedBySubject()).isEqualTo("doc-a");

        // Duplicate MRN in same tenant -> 409 PATIENT_MRN_UNAVAILABLE
        PatientEntity existingA = new PatientEntity("ADV_APSAA_5001", DomainEnums.CohortOrigin.APSAA_V2, tenantA);
        ReflectionTestUtils.setField(existingA, "patientId", createdA.patientId());
        when(patientRepo.findByTenantIdAndExternalMrn(tenantA, "MRN-100")).thenReturn(Optional.of(existingA));
        when(patientRepo.findByTenantIdAndPatientPseudonym(tenantA, "ADV_APSAA_5002")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.createPatient(
                new ApiDtos.CreatePatientRequest("ADV_APSAA_5002", DomainEnums.CohortOrigin.APSAA_V2, "Dup", "MRN-100", null),
                tenantA, docA))
                .isInstanceOf(ApiExceptions.ConflictException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("PATIENT_MRN_UNAVAILABLE");

        // Self-update permitted, immutable fields preserved, updatedBySubject recorded
        when(patientRepo.findById(createdA.patientId())).thenReturn(Optional.of(existingA));
        var updatedA = service.updatePatient(
                createdA.patientId(),
                new ApiDtos.UpdatePatientRequest("Alpha Revised", "MRN-100", "Updated admin note"),
                tenantA, docA);
        assertThat(updatedA.patientPseudonym()).isEqualTo("ADV_APSAA_5001");
        assertThat(updatedA.displayLabel()).isEqualTo("Alpha Revised");
        assertThat(updatedA.updatedBySubject()).isEqualTo("doc-a");
        verify(audit).record(eq(docA), eq("PATIENT_UPDATE"), eq("patient:" + createdA.patientId()), eq(DomainEnums.AuditOutcome.ALLOW));

        // Cross-tenant update IDOR returns 404 PATIENT_NOT_FOUND
        assertThatThrownBy(() -> service.updatePatient(
                createdA.patientId(),
                new ApiDtos.UpdatePatientRequest("Tampered", null, null),
                tenantB, docB))
                .isInstanceOf(ApiExceptions.ResourceNotFoundException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("PATIENT_NOT_FOUND");

        // Legacy null-tenant patient checks tenant_patient_links and rejects cross-tenant update
        PatientEntity legacyNullTenant = new PatientEntity("ADV_APSAA_5099", DomainEnums.CohortOrigin.APSAA_V2, null);
        UUID legacyId = UUID.randomUUID();
        ReflectionTestUtils.setField(legacyNullTenant, "patientId", legacyId);
        when(patientRepo.findById(legacyId)).thenReturn(Optional.of(legacyNullTenant));
        when(tplRepo.findByPatient_PatientId(legacyId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updatePatient(
                legacyId,
                new ApiDtos.UpdatePatientRequest("Tampered Legacy", null, null),
                tenantB, docB))
                .isInstanceOf(ApiExceptions.ResourceNotFoundException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("PATIENT_NOT_FOUND");

        // Oversized search query rejected cleanly
        assertThatThrownBy(() -> service.listPatients(null, "a".repeat(161), 50, docA))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("INVALID_SEARCH_QUERY");

        // Bounded pagination clamps oversized limit to 500 and properly builds escaped LIKE predicate
        ArgumentCaptor<Pageable> pageCaptor = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<Specification<PatientEntity>> specCaptor = ArgumentCaptor.forClass(Specification.class);
        when(patientRepo.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(existingA)));
        var searched = service.listPatients(null, "100%_test\\x", 9999, docA);
        assertThat(searched).hasSize(1);
        verify(patientRepo).findAll(specCaptor.capture(), pageCaptor.capture());
        assertThat(pageCaptor.getValue().getPageSize()).isEqualTo(500);
        var root = mock(jakarta.persistence.criteria.Root.class);
        var cq = mock(jakarta.persistence.criteria.CriteriaQuery.class);
        var cb = mock(jakarta.persistence.criteria.CriteriaBuilder.class);
        var pathPseud = mock(jakarta.persistence.criteria.Path.class);
        var pathLabel = mock(jakarta.persistence.criteria.Path.class);
        var pathMrn = mock(jakarta.persistence.criteria.Path.class);
        var exprStr = mock(jakarta.persistence.criteria.Expression.class);
        var pred = mock(jakarta.persistence.criteria.Predicate.class);
        when(root.get("patientPseudonym")).thenReturn(pathPseud);
        when(root.get("displayLabel")).thenReturn(pathLabel);
        when(root.get("externalMrn")).thenReturn(pathMrn);
        when(cb.coalesce(any(), eq(""))).thenReturn(exprStr);
        when(cb.lower(any())).thenReturn(exprStr);
        when(cb.like(any(), any(String.class), eq('\\'))).thenReturn(pred);
        when(cb.or(any(), any(), any())).thenReturn(pred);
        when(cb.and(any(jakarta.persistence.criteria.Predicate[].class))).thenReturn(pred);
        assertThat(specCaptor.getValue().toPredicate(root, cq, cb)).isSameAs(pred);
        verify(cb, times(3)).like(any(), eq("%100\\%\\_test\\\\x%"), eq('\\'));

        // Always attributes updatedBySubject on creation even when optional metadata fields are null
        assertThat(createdB.updatedBySubject()).isEqualTo("doc-b");
    }

    @Test
    @SuppressWarnings("unchecked")
    void closeout_internalProjectionContextsNeverUseSystemAdminAndRevocationScopesByIssuerAndSubject() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        DbExecutionContext portalCtx = DbExecutionContext.portalSummaryReader(tenantId, userId, "pat-sub");
        assertThat(portalCtx.hasRole("ROLE_portal_summary_reader")).isTrue();
        assertThat(portalCtx.hasRole("ROLE_system_admin")).isFalse();

        DbExecutionContext workerCtx = DbExecutionContext.workerInputReader(tenantId);
        assertThat(workerCtx.hasRole("ROLE_worker_input_reader")).isTrue();
        assertThat(workerCtx.hasRole("ROLE_system_admin")).isFalse();

        // Multi-issuer revocation: same raw sub across two issuers only revokes matching issuer session IDs
        ObjectProvider<org.springframework.session.FindByIndexNameSessionRepository<? extends org.springframework.session.Session>> repoProv = mock(ObjectProvider.class);
        ObjectProvider<JdbcOidcSessionRegistry> oidcProv = mock(ObjectProvider.class);
        ObjectProvider<org.springframework.security.oauth2.client.OAuth2AuthorizedClientService> clientProv = mock(ObjectProvider.class);
        ObjectProvider<JdbcOperations> jdbcProv = mock(ObjectProvider.class);
        JdbcOidcSessionRegistry oidcRegistry = mock(JdbcOidcSessionRegistry.class);
        JdbcOperations jdbc = mock(JdbcOperations.class);
        when(oidcProv.getIfAvailable()).thenReturn(oidcRegistry);
        when(jdbcProv.getIfAvailable()).thenReturn(jdbc);
        when(oidcRegistry.removeAllByIssuerAndSubject("https://idp-a.example", "shared-sub"))
                .thenReturn(List.of("sess-issuer-a-1"));
        when(oidcRegistry.hasSessionsForOtherIssuer("https://idp-a.example", "shared-sub"))
                .thenReturn(true);

        SessionRevocationService revocationService = new SessionRevocationService(
                repoProv, oidcProv, clientProv, jdbcProv,
                mock(OidcProperties.class),
                mock(ObjectProvider.class)
        );
        UserEntity userA = new UserEntity("https://idp-a.example", "shared-sub", "User A", DomainEnums.AccountStatus.ACTIVE);
        assertThat(revocationService.revokeAllSessionsForUser(userA)).isEqualTo(1);
        verify(jdbc).queryForObject("SELECT pg_advisory_xact_lock(hashtext(?))", Object.class, "shared-sub");
        verify(jdbc).update("DELETE FROM spring_session WHERE session_id = ?", "sess-issuer-a-1");
        verify(jdbc, never()).update("DELETE FROM spring_session WHERE principal_name = ?", "shared-sub");
        verify(jdbc, never()).update("DELETE FROM oauth2_authorized_client WHERE principal_name = ?", "shared-sub");
    }

    @Test
    void closeout_adminPatientLinksRequireExplicitTenantAndMinimizePseudonym() {
        var h = newHarness();
        UUID adminId = UUID.randomUUID();
        UserEntity adminUser = user(adminId, "admin-sub", DomainEnums.AccountStatus.ACTIVE);
        when(h.userRepo().findByOidcIssuerAndOidcSubject(ISSUER, "admin-sub")).thenReturn(Optional.of(adminUser));
        when(h.platformRoleRepo().existsByUser_UserIdAndRoleName(adminId, DomainEnums.PlatformRoleName.system_admin)).thenReturn(true);
        when(h.platformRoleRepo().findAllByUser_UserId(adminId))
                .thenReturn(List.of(new PlatformRoleEntity(adminUser, DomainEnums.PlatformRoleName.system_admin)));
        when(h.membershipRepo().findAllByUser_UserIdOrderByCreatedAtAsc(adminId)).thenReturn(List.of());

        Authentication adminAuth = jwtAuth("admin-sub", "system_admin");
        var missingTenant = h.service().evaluateRequestLifecycle(adminAuth, "/api/v1/admin/patient-links", "GET", null);
        assertThat(missingTenant.allowed()).isFalse();
        assertThat(missingTenant.httpStatus().value()).isEqualTo(400);
        assertThat(missingTenant.errorCode()).isEqualTo("TENANT_CONTEXT_REQUIRED");

        // Admin patient-links and assignments return null patientPseudonym (data minimization)
        UUID tenantId = UUID.randomUUID();
        UUID patientId = UUID.randomUUID();
        UUID portalUserId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_8888", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        ReflectionTestUtils.setField(patient, "patientId", patientId);
        UserEntity portalUser = user(portalUserId, "portal-sub", DomainEnums.AccountStatus.ACTIVE);
        PatientUserLinkEntity link = new PatientUserLinkEntity(patient, portalUser);
        when(h.patientRepo().findById(patientId)).thenReturn(Optional.of(patient));
        when(h.linkRepo().findAllByPatient_PatientIdOrderByCreatedAtDesc(patientId)).thenReturn(List.of(link));
        var adminLinks = h.service().listPatientLinksForAdmin(patientId, adminAuth);
        assertThat(adminLinks).hasSize(1);
        assertThat(adminLinks.get(0).patientPseudonym()).isNull();

        com.somnisense.advanced.repository.SessionReviewerAssignmentRepository assignRepo =
                mock(com.somnisense.advanced.repository.SessionReviewerAssignmentRepository.class);
        UUID sessionId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        java.time.Instant assignedAt = java.time.Instant.now();
        com.somnisense.advanced.repository.SessionReviewerAssignmentRepository.AdminAssignmentProjection proj =
                mock(com.somnisense.advanced.repository.SessionReviewerAssignmentRepository.AdminAssignmentProjection.class);
        when(proj.getAssignmentId()).thenReturn(assignmentId);
        when(proj.getSessionId()).thenReturn(sessionId);
        when(proj.getOwnerSubject()).thenReturn("staff-1");
        when(proj.getReviewerSubject()).thenReturn("doc-1");
        when(proj.getAssignedAt()).thenReturn(assignedAt);
        when(assignRepo.findAllForAdminOrderByAssignedAtDesc()).thenReturn(List.of(proj));
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        SessionService sessionService = new SessionService(
                mock(PatientRepository.class), mock(RecordingSessionRepository.class), assignRepo,
                mock(StreamAssetRepository.class), mock(TenantPatientLinkRepository.class),
                mock(SessionTenantMapRepository.class), mock(SessionOwnerUserMapRepository.class),
                h.service(), mock(BlobStoragePort.class), h.audit(), tx
        );
        var adminAssignments = sessionService.listReviewerAssignmentsForAdmin(adminAuth);
        assertThat(adminAssignments).hasSize(1);
        assertThat(adminAssignments.get(0).patientPseudonym()).isNull();
    }

    @Test
    void closeout_createSessionReusesLegacyNullTenantPatientLinkedToActiveTenant() {
        PatientRepository patientRepo = mock(PatientRepository.class);
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        TenantPatientLinkRepository tplRepo = mock(TenantPatientLinkRepository.class);
        IdentityLifecycleService lifecycle = mock(IdentityLifecycleService.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        UUID tenantId = UUID.randomUUID();
        TenantEntity tenant = tenant(tenantId, "clinic-legacy", DomainEnums.TenantStatus.ACTIVE);
        PatientEntity legacy = new PatientEntity("ADV_APSAA_7777", DomainEnums.CohortOrigin.APSAA_V2, null);
        UUID legacyId = UUID.randomUUID();
        ReflectionTestUtils.setField(legacy, "patientId", legacyId);

        Authentication staff = jwtAuth("staff-1", "researcher_analyst");
        when(lifecycle.resolveActiveTenantForSessionWrite(staff, tenantId)).thenReturn(tenant);
        when(patientRepo.findByTenantIdAndPatientPseudonym(tenantId, "ADV_APSAA_7777")).thenReturn(Optional.empty());
        when(patientRepo.findByTenantIdIsNullAndPatientPseudonym("ADV_APSAA_7777")).thenReturn(Optional.of(legacy));
        when(tplRepo.findByPatient_PatientId(legacyId))
                .thenReturn(Optional.of(new com.somnisense.advanced.domain.TenantPatientLinkEntity(tenant, legacy)));
        when(sessionRepo.saveAndFlush(any(RecordingSessionEntity.class))).thenAnswer(inv -> {
            RecordingSessionEntity s = inv.getArgument(0);
            ReflectionTestUtils.setField(s, "sessionId", UUID.randomUUID());
            return s;
        });

        SessionService service = new SessionService(
                patientRepo, sessionRepo, mock(SessionReviewerAssignmentRepository.class),
                mock(StreamAssetRepository.class), tplRepo, mock(SessionTenantMapRepository.class),
                mock(SessionOwnerUserMapRepository.class), lifecycle, mock(BlobStoragePort.class),
                mock(AuditService.class), tx
        );
        var resp = service.createSession(
                new ApiDtos.CreateSessionRequest("ADV_APSAA_7777", DomainEnums.CohortOrigin.APSAA_V2,
                        DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0),
                staff, tenantId);
        assertThat(resp.patientId()).isEqualTo(legacyId);
        verify(patientRepo, never()).saveAndFlush(any(PatientEntity.class));
    }

    @Test
    void closeout_patientControllerMockMvcValidatesCreateAndUpdatePayloads() throws Exception {
        PatientRegistryService registry = mock(PatientRegistryService.class);
        PatientConsentService consent = mock(PatientConsentService.class);
        PatientController controller = new PatientController(registry, consent);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        UUID patientId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        var created = new ApiDtos.PatientRecordResponse(
                patientId, tenantId, "ADV_APSAA_9101", DomainEnums.CohortOrigin.APSAA_V2,
                "REAL_RECORDING", true, "Alpha", "MRN-1", "Note", null, null, "staff-1",
                SessionService.RESEARCH_DISCLAIMER);
        when(registry.createPatient(any(), eq(tenantId), any())).thenReturn(created);
        when(registry.updatePatient(eq(patientId), any(), eq(tenantId), any())).thenReturn(created);

        // Invalid pseudonym pattern -> 400
        mvc.perform(post("/api/v1/patients")
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientPseudonym\":\"INVALID_ID\",\"cohortOrigin\":\"APSAA_V2\"}"))
                .andExpect(status().isBadRequest());

        // Oversized externalMrn (>64) on update -> 400
        mvc.perform(put("/api/v1/patients/" + patientId)
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayLabel\":\"Ok\",\"externalMrn\":\"" + "M".repeat(65) + "\"}"))
                .andExpect(status().isBadRequest());

        // Valid create -> 201
        mvc.perform(post("/api/v1/patients")
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patientPseudonym\":\"ADV_APSAA_9101\",\"cohortOrigin\":\"APSAA_V2\",\"displayLabel\":\"Alpha\",\"externalMrn\":\"MRN-1\",\"notesSummary\":\"Note\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.patientPseudonym").value("ADV_APSAA_9101"));

        // Valid update -> 200
        mvc.perform(put("/api/v1/patients/" + patientId)
                        .header("X-Tenant-ID", tenantId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"displayLabel\":\"Alpha Revised\",\"externalMrn\":\"MRN-1\",\"notesSummary\":\"Updated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.patientId").value(patientId.toString()));
    }
}
