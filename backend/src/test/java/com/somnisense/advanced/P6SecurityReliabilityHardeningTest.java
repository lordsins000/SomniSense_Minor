package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.domain.ClinicalReportEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.WorkflowNotificationEntity;
import com.somnisense.advanced.repository.ClinicalReportRepository;
import com.somnisense.advanced.repository.ClinicalReviewEventRepository;
import com.somnisense.advanced.repository.PatientConsentEventRepository;
import com.somnisense.advanced.repository.PatientRepository;
import com.somnisense.advanced.repository.PatientUserLinkRepository;
import com.somnisense.advanced.repository.PredictionRunRepository;
import com.somnisense.advanced.repository.RecordingSessionRepository;
import com.somnisense.advanced.repository.SessionReviewerAssignmentRepository;
import com.somnisense.advanced.repository.StudyAssetVersionRepository;
import com.somnisense.advanced.repository.TenantMembershipRepository;
import com.somnisense.advanced.repository.TenantRepository;
import com.somnisense.advanced.repository.UserRepository;
import com.somnisense.advanced.repository.WorkflowNotificationRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.ClinicalReportPdfGenerator;
import com.somnisense.advanced.service.ClinicalReportService;
import com.somnisense.advanced.service.ClinicalWorkflowService;
import com.somnisense.advanced.service.IdentityLifecycleService;
import com.somnisense.advanced.service.ModelRuntimeReadinessService;
import com.somnisense.advanced.service.WorkflowNotificationService;
import com.somnisense.advanced.storage.BlobStoragePort;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P4Dtos;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;

class P6SecurityReliabilityHardeningTest {

    private static final UUID TENANT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @AfterEach
    void clear() {
        DbContextHolder.clear();
    }

    private static PlatformTransactionManager noopTx() {
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        return tx;
    }

    private static Authentication auth(String subject, String... roles) {
        return new UsernamePasswordAuthenticationToken(
                subject, "n/a",
                java.util.Arrays.stream(roles).map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList()
        );
    }

    private static PatientEntity patient(UUID id, String pseudonym) {
        PatientEntity p = new PatientEntity(pseudonym, DomainEnums.CohortOrigin.APSAA_V2, TENANT_ID);
        ReflectionTestUtils.setField(p, "patientId", id);
        return p;
    }

    private static RecordingSessionEntity session(UUID id, PatientEntity p, String owner, DomainEnums.ClinicalWorkflowStatus status) {
        RecordingSessionEntity s = new RecordingSessionEntity(
                p, owner, DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 3600.0, TENANT_ID);
        ReflectionTestUtils.setField(s, "sessionId", id);
        s.setClinicalWorkflowStatus(status);
        return s;
    }

    @Test
    void workflowAndReportMutationsRequireNonNullOptimisticLocks() {
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        SessionReviewerAssignmentRepository assignRepo = mock(SessionReviewerAssignmentRepository.class);
        ClinicalReportRepository reportRepo = mock(ClinicalReportRepository.class);
        ClinicalReviewEventRepository eventRepo = mock(ClinicalReviewEventRepository.class);
        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        PatientUserLinkRepository linkRepo = mock(PatientUserLinkRepository.class);
        com.somnisense.advanced.service.PatientConsentService consentSvc = mock(com.somnisense.advanced.service.PatientConsentService.class);
        PatientConsentEventRepository consentRepo = mock(PatientConsentEventRepository.class);
        PatientRepository patientRepo = mock(PatientRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        TenantRepository tenantRepo = mock(TenantRepository.class);
        TenantMembershipRepository memRepo = mock(TenantMembershipRepository.class);
        BlobStoragePort blobStorage = mock(BlobStoragePort.class);
        WorkflowNotificationService notifSvc = mock(WorkflowNotificationService.class);
        ModelRuntimeReadinessService readinessSvc = mock(ModelRuntimeReadinessService.class);
        IdentityLifecycleService identityLifecycle = mock(IdentityLifecycleService.class);
        AuditService audit = mock(AuditService.class);

        ClinicalReportService reportSvc = new ClinicalReportService(
                sessionRepo, assignRepo, reportRepo, eventRepo, assetRepo, runRepo,
                linkRepo, consentSvc, consentRepo, patientRepo, userRepo, tenantRepo, memRepo,
                blobStorage, new ClinicalReportPdfGenerator(), notifSvc, audit, new ObjectMapper(), noopTx()
        );
        ClinicalWorkflowService workflowSvc = new ClinicalWorkflowService(
                sessionRepo, assignRepo, reportRepo, eventRepo, runRepo,
                reportSvc, notifSvc, readinessSvc, identityLifecycle, audit, noopTx()
        );

        UUID sessionId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        PatientEntity pat = patient(UUID.randomUUID(), "ADV_APSAA_7001");
        RecordingSessionEntity sess = session(sessionId, pat, "staff-1", DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW);
        ClinicalReportEntity rep = new ClinicalReportEntity(
                TENANT_ID, sess, pat, null, 1, null, null, null, null, "[]", null,
                "Title", "Ind", "Notes", "Conc", "Rec", "Sum",
                DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE, "dr-1");
        ReflectionTestUtils.setField(rep, "reportId", reportId);

        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(sess));
        when(reportRepo.findLockedByReportIdAndSessionId(reportId, sessionId)).thenReturn(Optional.of(rep));
        when(assignRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "dr-1")).thenReturn(true);

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dr-1", List.of("ROLE_clinician_reviewer"), null, null));

        // Missing expectedWorkflowVersion -> 400 OPTIMISTIC_LOCK_REQUIRED
        assertThatThrownBy(() -> workflowSvc.startReview(
                sessionId, new P4Dtos.TransitionWorkflowRequest("note", null), auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("OPTIMISTIC_LOCK_REQUIRED");

        assertThatThrownBy(() -> workflowSvc.returnForCorrection(
                sessionId, new P4Dtos.TransitionWorkflowRequest("fix it", null), auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("OPTIMISTIC_LOCK_REQUIRED");

        // Missing expectedVersionLock -> 400 OPTIMISTIC_LOCK_REQUIRED
        assertThatThrownBy(() -> reportSvc.updateDraftReport(
                sessionId, reportId,
                new P4Dtos.UpdateClinicalReportRequest("T", null, null, null, null, null, null, null),
                auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("OPTIMISTIC_LOCK_REQUIRED");

        assertThatThrownBy(() -> reportSvc.approveReport(
                sessionId, reportId,
                new P4Dtos.ApproveClinicalReportRequest("ok", null, 0),
                auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("OPTIMISTIC_LOCK_REQUIRED");

        assertThatThrownBy(() -> reportSvc.releaseReportToPatient(
                sessionId, reportId,
                new P4Dtos.ReleaseClinicalReportRequest(0, null),
                auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("OPTIMISTIC_LOCK_REQUIRED");
    }

    @Test
    void dualRoleQueueUnionsAssignedAndOwnedSessionsWithoutDuplicates() {
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        ClinicalReportRepository reportRepo = mock(ClinicalReportRepository.class);
        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        AuditService audit = mock(AuditService.class);

        ClinicalWorkflowService workflowSvc = new ClinicalWorkflowService(
                sessionRepo,
                mock(SessionReviewerAssignmentRepository.class),
                reportRepo,
                mock(ClinicalReviewEventRepository.class),
                runRepo,
                mock(ClinicalReportService.class),
                mock(WorkflowNotificationService.class),
                mock(ModelRuntimeReadinessService.class),
                mock(IdentityLifecycleService.class),
                audit,
                noopTx()
        );

        PatientEntity pat = patient(UUID.randomUUID(), "ADV_APSAA_7002");
        UUID sharedId = UUID.randomUUID();
        UUID ownedOnlyId = UUID.randomUUID();
        UUID assignedOnlyId = UUID.randomUUID();

        RecordingSessionEntity shared = session(sharedId, pat, "dual-1", DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW);
        RecordingSessionEntity ownedOnly = session(ownedOnlyId, pat, "dual-1", DomainEnums.ClinicalWorkflowStatus.DRAFT);
        RecordingSessionEntity assignedOnly = session(assignedOnlyId, pat, "other-staff", DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW);

        when(sessionRepo.findAssignedSessions("dual-1")).thenReturn(List.of(shared, assignedOnly));
        when(sessionRepo.findAllByOwnerSubjectOrderByIngestedAtDesc("dual-1")).thenReturn(List.of(shared, ownedOnly));
        when(reportRepo.findAllBySession_SessionIdOrderByVersionNumberDesc(any())).thenReturn(List.of());
        when(runRepo.findAllBySession_SessionIdOrderByCreatedAtDesc(any())).thenReturn(List.of());

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dual-1", List.of("ROLE_clinician_reviewer", "ROLE_researcher_analyst"), null, null));

        List<P4Dtos.ClinicalReviewQueueItemResponse> queue =
                workflowSvc.listReviewQueue(null, auth("dual-1", "clinician_reviewer", "researcher_analyst"));
        assertThat(queue).extracting(P4Dtos.ClinicalReviewQueueItemResponse::sessionId)
                .containsExactlyInAnyOrder(sharedId, ownedOnlyId, assignedOnlyId);
    }

    @Test
    void notificationsSupportDualRoleUnionAndFailClosedWhenPatientUserIdMissing() {
        WorkflowNotificationRepository repo = mock(WorkflowNotificationRepository.class);
        AuditService audit = mock(AuditService.class);
        WorkflowNotificationService svc = new WorkflowNotificationService(repo, audit, noopTx());

        UUID sessionId = UUID.randomUUID();
        WorkflowNotificationEntity docNotif = new WorkflowNotificationEntity(
                TENANT_ID, null, "dual-1",
                DomainEnums.NotificationRecipientRole.clinician_reviewer,
                DomainEnums.WorkflowNotificationType.STUDY_SUBMITTED_FOR_REVIEW,
                sessionId, null, "Doc Title", "Review pending", "staff-1");
        ReflectionTestUtils.setField(docNotif, "notificationId", UUID.randomUUID());
        ReflectionTestUtils.setField(docNotif, "createdAt", Instant.parse("2026-12-25T10:00:00Z"));

        WorkflowNotificationEntity staffNotif = new WorkflowNotificationEntity(
                TENANT_ID, null, "dual-1",
                DomainEnums.NotificationRecipientRole.researcher_analyst,
                DomainEnums.WorkflowNotificationType.REPORT_APPROVED,
                sessionId, null, "Staff Title", "Report approved", "dr-2");
        ReflectionTestUtils.setField(staffNotif, "notificationId", UUID.randomUUID());
        ReflectionTestUtils.setField(staffNotif, "createdAt", Instant.parse("2026-12-25T11:00:00Z"));

        when(repo.findTop100ByTenantIdAndRecipientSubjectAndRecipientRoleOrderByCreatedAtDesc(
                TENANT_ID, "dual-1", DomainEnums.NotificationRecipientRole.clinician_reviewer))
                .thenReturn(List.of(docNotif));
        when(repo.findTop100ByTenantIdAndRecipientSubjectAndRecipientRoleOrderByCreatedAtDesc(
                TENANT_ID, "dual-1", DomainEnums.NotificationRecipientRole.researcher_analyst))
                .thenReturn(List.of(staffNotif));
        when(repo.countByTenantIdAndRecipientSubjectAndRecipientRoleAndReadAtIsNull(
                TENANT_ID, "dual-1", DomainEnums.NotificationRecipientRole.clinician_reviewer)).thenReturn(1L);
        when(repo.countByTenantIdAndRecipientSubjectAndRecipientRoleAndReadAtIsNull(
                TENANT_ID, "dual-1", DomainEnums.NotificationRecipientRole.researcher_analyst)).thenReturn(2L);

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dual-1", List.of("ROLE_clinician_reviewer", "ROLE_researcher_analyst"), null, null));

        var list = svc.listMyNotifications(auth("dual-1", "clinician_reviewer", "researcher_analyst"));
        assertThat(list).extracting(P4Dtos.WorkflowNotificationResponse::title)
                .containsExactly("Staff Title", "Doc Title");
        assertThat(svc.getMyUnreadCount(auth("dual-1", "clinician_reviewer", "researcher_analyst")).unreadCount())
                .isEqualTo(3L);

        // Patient with missing userId must fail closed (never fall back to subject-only query)
        DbContextHolder.set(new DbExecutionContext(
                TENANT_ID.toString(), "", "pat-no-uid", "ROLE_patient", "", ""));
        assertThatThrownBy(() -> svc.listMyNotifications(auth("pat-no-uid", "patient")))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("PATIENT_USER_ID_REQUIRED");
    }

    @Test
    void pdfGeneratorTransliteratesClinicalUnicodeAndPreservesMultiPageXrefIntegrity() {
        PatientEntity pat = patient(UUID.randomUUID(), "ADV_APSAA_7003");
        RecordingSessionEntity sess = session(UUID.randomUUID(), pat, "staff-1", DomainEnums.ClinicalWorkflowStatus.APPROVED);
        String longNotes = "Threshold SpO\u2082 \u2264 90% (\u2265 4s, \u00B12%, 37\u00B0C, 10\u00B5V, 2\u00D7 baseline\u2026). "
                .repeat(120);
        ClinicalReportEntity rep = new ClinicalReportEntity(
                TENANT_ID, sess, pat, null, 1, null, null, null, null, "[]", null,
                "Unicode Report", "Indication", longNotes, "Conclusion \u2264 baseline", "Rec", "Summary \u00B11%",
                DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE, "dr-1");
        ReflectionTestUtils.setField(rep, "reportId", UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"));
        ReflectionTestUtils.setField(rep, "createdAt", Instant.parse("2026-12-25T10:00:00Z"));

        ClinicalReportPdfGenerator gen = new ClinicalReportPdfGenerator();
        ClinicalReportPdfGenerator.GeneratedPdf pdf = gen.generate(
                rep, List.of(), null, "f".repeat(64),
                new ClinicalReportPdfGenerator.ApprovalContext("APPROVED", "dr-1", Instant.parse("2026-12-25T11:00:00Z"), "OK"));
        String body = new String(pdf.bytes(), StandardCharsets.ISO_8859_1);
        assertThat(body).contains("SpO2 <= 90%");
        assertThat(body).contains(">= 4s");
        assertThat(body).contains("+/-2%");
        assertThat(body).contains("37 degC");
        assertThat(body).contains("10uV");
        assertThat(body).contains("2x baseline...");
        assertThat(body).contains("Page 2 of ");
        int sx = body.lastIndexOf("startxref\n");
        int eof = body.indexOf("\n%%EOF", sx);
        int xrefOffset = Integer.parseInt(body.substring(sx + "startxref\n".length(), eof).trim());
        assertThat(body.substring(xrefOffset, xrefOffset + 4)).isEqualTo("xref");
    }
}
