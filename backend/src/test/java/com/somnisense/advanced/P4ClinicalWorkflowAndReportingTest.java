package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.domain.ClinicalReportEntity;
import com.somnisense.advanced.domain.ClinicalReviewEventEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientConsentEventEntity;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.PatientUserLinkEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.SessionReviewerAssignmentEntity;
import com.somnisense.advanced.domain.TenantEntity;
import com.somnisense.advanced.domain.UserEntity;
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
import com.somnisense.advanced.service.ClinicalWorkflowStateMachine;
import com.somnisense.advanced.service.IdentityLifecycleService;
import com.somnisense.advanced.service.ModelRuntimeReadinessService;
import com.somnisense.advanced.service.PatientConsentService;
import com.somnisense.advanced.service.WorkflowNotificationService;
import com.somnisense.advanced.storage.BlobStoragePort;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P4Dtos;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;

class P4ClinicalWorkflowAndReportingTest {

    private static final UUID TENANT_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID USER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @AfterEach
    void clearContext() {
        DbContextHolder.clear();
    }

    private static Authentication auth(String subject, String role) {
        return new UsernamePasswordAuthenticationToken(
                subject, "n/a", List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    private static PlatformTransactionManager noopTx() {
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        return tx;
    }

    private static RecordingSessionEntity sessionFixture(
            UUID sessionId,
            PatientEntity patient,
            String owner,
            DomainEnums.ClinicalWorkflowStatus status
    ) {
        RecordingSessionEntity s = new RecordingSessionEntity(
                patient, owner, DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 3600.0, TENANT_ID);
        ReflectionTestUtils.setField(s, "sessionId", sessionId);
        s.setClinicalWorkflowStatus(status);
        return s;
    }

    private static PatientEntity patientFixture(UUID patientId, String pseudonym, DomainEnums.CohortOrigin cohort) {
        PatientEntity p = new PatientEntity(pseudonym, cohort, TENANT_ID);
        ReflectionTestUtils.setField(p, "patientId", patientId);
        return p;
    }

    @Test
    void stateMachineEnforcesStrictClinicalTransitionsAndSeparatesAiFromApproval() {
        assertThat(ClinicalWorkflowStateMachine.canSubmitForReview(DomainEnums.ClinicalWorkflowStatus.DRAFT)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canSubmitForReview(DomainEnums.ClinicalWorkflowStatus.UPLOADED)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canSubmitForReview(DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canSubmitForReview(DomainEnums.ClinicalWorkflowStatus.RELEASED)).isFalse();

        assertThat(ClinicalWorkflowStateMachine.canStartReview(DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canStartReview(DomainEnums.ClinicalWorkflowStatus.DRAFT)).isFalse();

        assertThat(ClinicalWorkflowStateMachine.canApprove(DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canApprove(DomainEnums.ClinicalWorkflowStatus.IN_REVIEW)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canApprove(DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW)).isFalse();
        assertThat(ClinicalWorkflowStateMachine.canApprove(DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING)).isFalse();

        assertThat(ClinicalWorkflowStateMachine.canRelease(DomainEnums.ClinicalWorkflowStatus.APPROVED)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canRelease(DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW)).isFalse();
        assertThat(ClinicalWorkflowStateMachine.canRelease(DomainEnums.ClinicalWorkflowStatus.DRAFT)).isFalse();

        assertThat(ClinicalWorkflowStateMachine.canResubmit(DomainEnums.ClinicalWorkflowStatus.RETURNED_FOR_CORRECTION)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canResubmit(DomainEnums.ClinicalWorkflowStatus.REJECTED)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canResubmit(DomainEnums.ClinicalWorkflowStatus.CANCELLED)).isFalse();

        assertThat(ClinicalWorkflowStateMachine.canRequestRevision(DomainEnums.ClinicalWorkflowStatus.APPROVED)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canRequestRevision(DomainEnums.ClinicalWorkflowStatus.RELEASED)).isTrue();
        assertThat(ClinicalWorkflowStateMachine.canRequestRevision(DomainEnums.ClinicalWorkflowStatus.DRAFT)).isFalse();

        // Role action matrix: staff cannot approve/reject/release; doctor cannot cancel/submit
        List<String> staffActions = ClinicalWorkflowStateMachine.allowedActions(
                DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW, true, false);
        assertThat(staffActions).doesNotContain("APPROVE", "REJECT", "RELEASE", "RETURN_FOR_CORRECTION");

        List<String> docActions = ClinicalWorkflowStateMachine.allowedActions(
                DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW, false, true);
        assertThat(docActions).contains("APPROVE", "REJECT", "RETURN_FOR_CORRECTION", "ADD_NOTE");
        assertThat(docActions).doesNotContain("SUBMIT_FOR_REVIEW", "CANCEL", "RELEASE");
    }

    @Test
    void pdfGeneratorProducesDeterministicValidPdf14WithStrictAiSeparationAndNoFabrication() {
        PatientEntity patient = patientFixture(UUID.randomUUID(), "ADV_APSAA_9001", DomainEnums.CohortOrigin.APSAA_V2);
        RecordingSessionEntity session = sessionFixture(
                UUID.randomUUID(), patient, "staff-1", DomainEnums.ClinicalWorkflowStatus.APPROVED);
        session.updateStudyMetadata("Overnight Test (Lab A)", DomainEnums.StudyType.OVERNIGHT_PSG,
                Instant.parse("2026-12-20T22:00:00Z"), Instant.parse("2026-12-21T06:00:00Z"),
                "UTC", "{}", "Synthetic fixture", "staff-1");

        ClinicalReportEntity report = new ClinicalReportEntity(
                TENANT_ID, session, patient, null, 1, null,
                null, null, null, "[]", null,
                "Synthetic (P4) Report — Demo",
                "Evaluate fixture workflow.",
                "Clinician notes with parens (ok) and \\ slash.",
                "No AI findings invented; clinician-entered conclusion only.",
                "Follow up with study team.",
                "Your clinician reviewed your study.",
                DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE,
                "dr-1"
        );
        ReflectionTestUtils.setField(report, "reportId", UUID.fromString("33333333-3333-3333-3333-333333333333"));
        ReflectionTestUtils.setField(report, "createdAt", Instant.parse("2026-12-24T10:00:00Z"));

        ClinicalReportPdfGenerator generator = new ClinicalReportPdfGenerator();
        ClinicalReportPdfGenerator.ApprovalContext ctx = new ClinicalReportPdfGenerator.ApprovalContext(
                "APPROVED", "dr-1", Instant.parse("2026-12-24T11:00:00Z"), "Fixture attestation.");
        ClinicalReportPdfGenerator.GeneratedPdf p1 = generator.generate(report, List.of(), null, "a".repeat(64), ctx);
        ClinicalReportPdfGenerator.GeneratedPdf p2 = generator.generate(report, List.of(), null, "a".repeat(64), ctx);

        // Byte-for-byte reproducibility
        assertThat(p1.sha256Hex()).isEqualTo(p2.sha256Hex());
        assertThat(p1.bytes()).isEqualTo(p2.bytes());

        String text = new String(p1.bytes(), StandardCharsets.ISO_8859_1);
        assertThat(text).startsWith("%PDF-1.4\n");
        assertThat(text).contains("xref\n");
        assertThat(text).contains("%%EOF\n");
        assertThat(text).contains("No AI prediction run is attached");
        assertThat(text).contains("CLINICIAN-ENTERED ASSESSMENT & CONCLUSIONS");
        assertThat(text).contains("parens \\(ok\\) and \\\\ slash.");
        assertThat(text).contains("APPROVED");

        // Verify startxref offset points directly to 'xref'
        int startXrefIdx = text.lastIndexOf("startxref\n");
        int eofIdx = text.indexOf("\n%%EOF", startXrefIdx);
        int xrefOffset = Integer.parseInt(text.substring(startXrefIdx + "startxref\n".length(), eofIdx).trim());
        assertThat(text.substring(xrefOffset, xrefOffset + 4)).isEqualTo("xref");

        // Verify patient-safe PDF strictly omits internal clinician notes, indication, AI provenance & asset manifests (H-1)
        P4Dtos.ClinicalReportAssetSnapshotItem assetItem = new P4Dtos.ClinicalReportAssetSnapshotItem(
                UUID.fromString("44444444-4444-4444-4444-444444444444"),
                "SPO2_1HZ_CSV", 1, "SECRET_INTERNAL_FILE.csv", "e".repeat(64), 4096L);
        P4Dtos.ClinicalReportAiSnapshotDto aiSnap = new P4Dtos.ClinicalReportAiSnapshotDto(
                UUID.fromString("55555555-5555-5555-5555-555555555555"),
                DomainEnums.JobStatus.COMPLETED, "P6B_SECRET_MODEL", "f".repeat(64),
                DomainEnums.OperatingRegime.MAXF1, DomainEnums.CalibrationStatus.CALIBRATED_TRAIN_ONLY,
                DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 12.0f, 3.5f, "9".repeat(64),
                Instant.parse("2026-12-24T09:00:00Z"), true, "Research only");
        ClinicalReportPdfGenerator.GeneratedPdf clinicianPdf = generator.generate(
                report, List.of(assetItem), aiSnap, "a".repeat(64), ctx);
        String clinicianText = new String(clinicianPdf.bytes(), StandardCharsets.ISO_8859_1);
        assertThat(clinicianText).contains("P6B_SECRET_MODEL");
        assertThat(clinicianText).contains("SECRET_INTERNAL_FILE.csv");

        ClinicalReportPdfGenerator.GeneratedPdf patientPdf = generator.generatePatientSafePdf(
                report, "a".repeat(64), ctx);
        String patientText = new String(patientPdf.bytes(), StandardCharsets.ISO_8859_1);
        assertThat(patientText).startsWith("%PDF-1.4\n");
        assertThat(patientText).contains("PATIENT CLINICAL REPORT");
        assertThat(patientText).contains("Your clinician reviewed your study.");
        assertThat(patientText).contains("No AI findings invented; clinician-entered conclusion only.");
        assertThat(patientText).doesNotContain("Evaluate fixture workflow.");
        assertThat(patientText).doesNotContain("Clinician notes with parens");
        assertThat(patientText).doesNotContain("P6B_SECRET_MODEL");
        assertThat(patientText).doesNotContain("SECRET_INTERNAL_FILE.csv");
        assertThat(patientText).doesNotContain("55555555-5555-5555-5555-555555555555");
        assertThat(patientText).doesNotContain("44444444-4444-4444-4444-444444444444");
        assertThat(patientText).doesNotContain("Fixture attestation.");
    }

    @Test
    void workflowNotificationsEnforceRoleIsolationAndBlockPatientNonReleaseNotices() {
        assertThatThrownBy(() -> new WorkflowNotificationEntity(
                TENANT_ID, USER_ID, "pat-1",
                DomainEnums.NotificationRecipientRole.patient,
                DomainEnums.WorkflowNotificationType.STUDY_RETURNED_FOR_CORRECTION,
                UUID.randomUUID(), null, "Internal", "Should fail", "dr-1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("REPORT_RELEASED");

        WorkflowNotificationRepository repo = mock(WorkflowNotificationRepository.class);
        AuditService audit = mock(AuditService.class);
        WorkflowNotificationService svc = new WorkflowNotificationService(repo, audit, noopTx());

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "admin-1", List.of("ROLE_system_admin"), null, null));
        assertThatThrownBy(() -> svc.listMyNotifications(auth("admin-1", "system_admin")))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("NOTIFICATIONS_FORBIDDEN");
    }

    @Test
    void reportApprovalEnforcesDoctorAuthConclusionOptimisticLockAndCleansUpPdfOnFailure() {
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        SessionReviewerAssignmentRepository assignRepo = mock(SessionReviewerAssignmentRepository.class);
        ClinicalReportRepository reportRepo = mock(ClinicalReportRepository.class);
        ClinicalReviewEventRepository eventRepo = mock(ClinicalReviewEventRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        PatientUserLinkRepository linkRepo = mock(PatientUserLinkRepository.class);
        PatientConsentService consentSvc = mock(PatientConsentService.class);
        PatientConsentEventRepository consentRepo = mock(PatientConsentEventRepository.class);
        PatientRepository patientRepo = mock(PatientRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        TenantRepository tenantRepo = mock(TenantRepository.class);
        TenantMembershipRepository memRepo = mock(TenantMembershipRepository.class);
        BlobStoragePort blobStorage = mock(BlobStoragePort.class);
        WorkflowNotificationService notifSvc = mock(WorkflowNotificationService.class);
        AuditService audit = mock(AuditService.class);

        ClinicalReportService service = new ClinicalReportService(
                sessionRepo, assignRepo, reportRepo, eventRepo, assetRepo, runRepo,
                linkRepo, consentSvc, consentRepo, patientRepo, userRepo, tenantRepo, memRepo,
                blobStorage, new ClinicalReportPdfGenerator(), notifSvc, audit, new ObjectMapper(), noopTx()
        );

        UUID patientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        PatientEntity patient = patientFixture(patientId, "ADV_APSAA_9002", DomainEnums.CohortOrigin.APSAA_V2);
        RecordingSessionEntity session = sessionFixture(
                sessionId, patient, "staff-1", DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW);

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "staff-1", List.of("ROLE_researcher_analyst"), null, null));

        // Staff and system_admin cannot approve
        assertThatThrownBy(() -> service.approveReport(sessionId, reportId,
                new P4Dtos.ApproveClinicalReportRequest("ok", null, null), auth("staff-1", "researcher_analyst")))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("DOCTOR_ROLE_REQUIRED");
        assertThatThrownBy(() -> service.approveReport(sessionId, reportId,
                new P4Dtos.ApproveClinicalReportRequest("ok", null, null), auth("admin-1", "system_admin")))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("DOCTOR_ROLE_REQUIRED");

        // Unassigned doctor cannot approve
        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dr-unassigned", List.of("ROLE_clinician_reviewer"), null, null));
        when(assignRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "dr-unassigned")).thenReturn(false);
        assertThatThrownBy(() -> service.approveReport(sessionId, reportId,
                new P4Dtos.ApproveClinicalReportRequest("ok", null, null), auth("dr-unassigned", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("REVIEWER_NOT_ASSIGNED");

        // Assigned doctor hits optimistic conflict if workflowVersion mismatches
        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dr-1", List.of("ROLE_clinician_reviewer"), null, null));
        when(assignRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "dr-1")).thenReturn(true);
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));
        assertThatThrownBy(() -> service.approveReport(sessionId, reportId,
                new P4Dtos.ApproveClinicalReportRequest("ok", 0, 99), auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.ConflictException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("CONCURRENT_WORKFLOW_CONFLICT");

        // Missing conclusion rejected
        ClinicalReportEntity blankReport = new ClinicalReportEntity(
                TENANT_ID, session, patient, null, 1, null,
                null, null, null, "[]", null,
                "Draft", null, null, null, null, null,
                DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE, "dr-1");
        ReflectionTestUtils.setField(blankReport, "reportId", reportId);
        when(reportRepo.findLockedByReportIdAndSessionId(reportId, sessionId)).thenReturn(Optional.of(blankReport));
        assertThatThrownBy(() -> service.approveReport(sessionId, reportId,
                new P4Dtos.ApproveClinicalReportRequest("ok", 0, 0), auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("CONCLUSION_REQUIRED");

        // Valid approval commits PDF then cleans it up if DB flush throws
        ClinicalReportEntity validReport = new ClinicalReportEntity(
                TENANT_ID, session, patient, null, 1, null,
                null, null, null, "[]", null,
                "Draft", "Indication", "Notes", "Clinician conclusion (fixture).", "Rec", "Patient summary",
                DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE, "dr-1");
        ReflectionTestUtils.setField(validReport, "reportId", reportId);
        when(reportRepo.findLockedByReportIdAndSessionId(reportId, sessionId)).thenReturn(Optional.of(validReport));
        when(blobStorage.stageValidatedStream(any(), anyLong(), any()))
                .thenReturn(new BlobStoragePort.StagedBlob(Path.of("tmp.pdf"), "b".repeat(64), 1024L, 1));
        when(reportRepo.saveAndFlush(any(ClinicalReportEntity.class))).thenThrow(new IllegalStateException("DB fail"));

        assertThatThrownBy(() -> service.approveReport(sessionId, reportId,
                new P4Dtos.ApproveClinicalReportRequest("Verified", 0, 0), auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(IllegalStateException.class);
        verify(blobStorage, org.mockito.Mockito.times(2)).deleteCommittedBlob(anyString());
    }

    @Test
    void releaseBlocksSyntheticPatientsAndPatientPortalHidesUnreleasedReportsWithUniform404() {
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        SessionReviewerAssignmentRepository assignRepo = mock(SessionReviewerAssignmentRepository.class);
        ClinicalReportRepository reportRepo = mock(ClinicalReportRepository.class);
        ClinicalReviewEventRepository eventRepo = mock(ClinicalReviewEventRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        PatientUserLinkRepository linkRepo = mock(PatientUserLinkRepository.class);
        PatientConsentService consentSvc = mock(PatientConsentService.class);
        PatientConsentEventRepository consentRepo = mock(PatientConsentEventRepository.class);
        PatientRepository patientRepo = mock(PatientRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        TenantRepository tenantRepo = mock(TenantRepository.class);
        TenantMembershipRepository memRepo = mock(TenantMembershipRepository.class);
        BlobStoragePort blobStorage = mock(BlobStoragePort.class);
        WorkflowNotificationService notifSvc = mock(WorkflowNotificationService.class);
        AuditService audit = mock(AuditService.class);

        ClinicalReportService service = new ClinicalReportService(
                sessionRepo, assignRepo, reportRepo, eventRepo, assetRepo, runRepo,
                linkRepo, consentSvc, consentRepo, patientRepo, userRepo, tenantRepo, memRepo,
                blobStorage, new ClinicalReportPdfGenerator(), notifSvc, audit, new ObjectMapper(), noopTx()
        );

        UUID synthPatientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        PatientEntity synth = patientFixture(synthPatientId, "ADV_SIM_9003", DomainEnums.CohortOrigin.SYNTHETIC_SIM);
        RecordingSessionEntity synthSession = sessionFixture(
                sessionId, synth, "staff-1", DomainEnums.ClinicalWorkflowStatus.APPROVED);
        ClinicalReportEntity approvedSynth = new ClinicalReportEntity(
                TENANT_ID, synthSession, synth, null, 1, null,
                null, null, null, "[]", null,
                "Synth Report", null, null, "Conclusion", null, "Summary",
                DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE, "dr-1");
        ReflectionTestUtils.setField(approvedSynth, "reportId", reportId);
        approvedSynth.approve("dr-1", Instant.now(), "ok", "c".repeat(64), "k", "d".repeat(64), 100L, "kp", "e".repeat(64), 80L);

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dr-1", List.of("ROLE_clinician_reviewer"), null, null));
        when(assignRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "dr-1")).thenReturn(true);
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(synthSession));
        when(reportRepo.findLockedByReportIdAndSessionId(reportId, sessionId)).thenReturn(Optional.of(approvedSynth));

        assertThatThrownBy(() -> service.releaseReportToPatient(sessionId, reportId,
                new P4Dtos.ReleaseClinicalReportRequest(0, 0), auth("dr-1", "clinician_reviewer")))
                .isInstanceOf(ApiExceptions.ApiProblemException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("SYNTHETIC_PATIENT_PORTAL_FORBIDDEN");
        verify(notifSvc, never()).emitIdempotent(any(), any(), any(), eq(DomainEnums.NotificationRecipientRole.patient), any(), any(), any(), any(), any(), any(), any(), any());

        // Real patient requesting unreleased/unknown report UUID receives uniform 404
        UUID realPatientId = UUID.randomUUID();
        PatientEntity realPatient = patientFixture(realPatientId, "ADV_APSAA_9004", DomainEnums.CohortOrigin.APSAA_V2);
        UserEntity patUser = new UserEntity("https://issuer.test", "pat-1", "Pat", DomainEnums.AccountStatus.ACTIVE);
        ReflectionTestUtils.setField(patUser, "userId", USER_ID);
        TenantEntity tenant = new TenantEntity("t1", "Tenant 1");
        ReflectionTestUtils.setField(tenant, "tenantId", TENANT_ID);

        PatientUserLinkRepository.ActiveLinkView linkView = mock(PatientUserLinkRepository.ActiveLinkView.class);
        when(linkView.getPatientId()).thenReturn(realPatientId);
        PatientConsentEventEntity granted = new PatientConsentEventEntity(
                TENANT_ID, realPatientId, USER_ID, DomainEnums.ConsentScope.PORTAL_SUMMARY_READ,
                DomainEnums.ConsentEventType.GRANTED, "v1", "staff-1", UUID.randomUUID());

        when(consentSvc.requireActivePortalUser(any())).thenReturn(patUser);
        when(consentSvc.findSingleActiveLinkForPatient(USER_ID)).thenReturn(Optional.of(linkView));
        when(userRepo.findById(USER_ID)).thenReturn(Optional.of(patUser));
        when(tenantRepo.findById(TENANT_ID)).thenReturn(Optional.of(tenant));
        when(memRepo.existsByTenant_TenantIdAndUser_UserIdAndTenantRoleAndMembershipStatus(
                TENANT_ID, USER_ID, DomainEnums.TenantRole.patient, DomainEnums.MembershipStatus.ACTIVE)).thenReturn(true);
        when(patientRepo.findById(realPatientId)).thenReturn(Optional.of(realPatient));
        when(consentRepo.findFirstByTenantIdAndPatientIdAndUserIdAndConsentScopeOrderByOccurredAtDescConsentEventIdDesc(
                TENANT_ID, realPatientId, USER_ID, DomainEnums.ConsentScope.PORTAL_SUMMARY_READ))
                .thenReturn(Optional.of(granted));
        when(reportRepo.findReleasedReportForPatient(TENANT_ID, realPatientId, reportId)).thenReturn(Optional.empty());

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "pat-1", List.of("ROLE_patient"), null, null));
        assertThatThrownBy(() -> service.getOwnReleasedReport(reportId, auth("pat-1", "patient")))
                .isInstanceOf(ApiExceptions.ResourceNotFoundException.class)
                .satisfies(ex -> {
                    ApiExceptions.ApiProblemException ape = (ApiExceptions.ApiProblemException) ex;
                    assertThat(ape.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ape.getErrorCode()).isEqualTo("REPORT_NOT_FOUND");
                });
    }

    @Test
    void workflowServiceSubmitsReturnsResubmitsAndRecordsAuditEvents() {
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        SessionReviewerAssignmentRepository assignRepo = mock(SessionReviewerAssignmentRepository.class);
        ClinicalReportRepository reportRepo = mock(ClinicalReportRepository.class);
        ClinicalReviewEventRepository eventRepo = mock(ClinicalReviewEventRepository.class);
        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        ClinicalReportService reportSvc = mock(ClinicalReportService.class);
        WorkflowNotificationService notifSvc = mock(WorkflowNotificationService.class);
        ModelRuntimeReadinessService readinessSvc = mock(ModelRuntimeReadinessService.class);
        IdentityLifecycleService identityLifecycle = mock(IdentityLifecycleService.class);
        AuditService audit = mock(AuditService.class);

        UserEntity eligibleDoctor = new UserEntity("https://iss.local", "dr-1", "Dr One", DomainEnums.AccountStatus.ACTIVE);
        when(identityLifecycle.requireEligibleReviewerInTenant(any(), eq(TENANT_ID), eq("dr-1"), any()))
                .thenReturn(eligibleDoctor);

        when(readinessSvc.evaluateReadiness()).thenReturn(new ModelRuntimeReadinessService.RuntimeReadinessResponse(
                false,
                DomainEnums.RuntimeReadinessStatus.MODEL_RUNTIME_NOT_PROVISIONED,
                "P6B_Hardened6B_DualPath_PlattCal_v1",
                null,
                "data/runtime_bundles/P6B_Hardened6B_DualPath_PlattCal_v1/manifest.json",
                false,
                false,
                false,
                "Runtime bundle not provisioned."));

        ClinicalWorkflowService service = new ClinicalWorkflowService(
                sessionRepo, assignRepo, reportRepo, eventRepo, runRepo,
                reportSvc, notifSvc, readinessSvc, identityLifecycle, audit, noopTx());

        UUID sessionId = UUID.randomUUID();
        PatientEntity patient = patientFixture(UUID.randomUUID(), "ADV_APSAA_9005", DomainEnums.CohortOrigin.APSAA_V2);
        RecordingSessionEntity session = sessionFixture(
                sessionId, patient, "staff-1", DomainEnums.ClinicalWorkflowStatus.UPLOADED);

        when(sessionRepo.existsBySessionIdAndOwnerSubject(sessionId, "staff-1")).thenReturn(true);
        when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.findWithPatientBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(assignRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "dr-1")).thenReturn(false);
        when(reportRepo.findAllBySession_SessionIdOrderByVersionNumberDesc(sessionId)).thenReturn(List.of());
        when(eventRepo.findAllBySessionIdOrderByCreatedAtDesc(sessionId)).thenReturn(List.of());
        when(runRepo.findAllBySession_SessionIdOrderByCreatedAtDesc(sessionId)).thenReturn(List.of());

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "staff-1", List.of("ROLE_researcher_analyst"), null, null));

        P4Dtos.ClinicalStudyReviewDetailResponse submitted = service.submitForDoctorReview(
                sessionId, new P4Dtos.SubmitForReviewRequest("dr-1", "Ready for manual review", 0),
                auth("staff-1", "researcher_analyst"));
        assertThat(submitted.clinicalWorkflowStatus()).isEqualTo(DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW);
        assertThat(submitted.aiInferenceAvailable()).isFalse();
        verify(assignRepo).save(any(SessionReviewerAssignmentEntity.class));
        verify(notifSvc).emitIdempotent(eq(TENANT_ID), any(), eq("dr-1"),
                eq(DomainEnums.NotificationRecipientRole.clinician_reviewer),
                eq(DomainEnums.WorkflowNotificationType.STUDY_SUBMITTED_FOR_REVIEW),
                eq(sessionId), any(), anyString(), anyString(), eq("staff-1"),
                eq("submit:" + sessionId + ":v1"), any());

        // Doctor starts review -> returns for correction
        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dr-1", List.of("ROLE_clinician_reviewer"), null, null));
        when(assignRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "dr-1")).thenReturn(true);
        when(reportRepo.findFirstBySession_SessionIdAndCurrentVersionTrue(sessionId)).thenReturn(Optional.empty());

        service.startReview(sessionId, new P4Dtos.TransitionWorkflowRequest("Starting", 1),
                auth("dr-1", "clinician_reviewer"));
        assertThat(session.getClinicalWorkflowStatus()).isEqualTo(DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW);

        service.returnForCorrection(sessionId, new P4Dtos.TransitionWorkflowRequest("Missing history", 2),
                auth("dr-1", "clinician_reviewer"));
        assertThat(session.getClinicalWorkflowStatus()).isEqualTo(DomainEnums.ClinicalWorkflowStatus.RETURNED_FOR_CORRECTION);

        // Staff resubmits -> logs RESUBMITTED and returns to AWAITING_DOCTOR_REVIEW
        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "staff-1", List.of("ROLE_researcher_analyst"), null, null));
        service.resubmitAfterCorrection(sessionId, new P4Dtos.TransitionWorkflowRequest("Added history", 3),
                auth("staff-1", "researcher_analyst"));
        assertThat(session.getClinicalWorkflowStatus()).isEqualTo(DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW);

        ArgumentCaptor<ClinicalReviewEventEntity> eventCap = ArgumentCaptor.forClass(ClinicalReviewEventEntity.class);
        verify(eventRepo, atLeastOnce()).save(eventCap.capture());
        assertThat(eventCap.getAllValues()).extracting(ClinicalReviewEventEntity::getEventType)
                .containsExactly(
                        DomainEnums.ClinicalReviewEventType.SUBMITTED_FOR_REVIEW,
                        DomainEnums.ClinicalReviewEventType.REVIEW_STARTED,
                        DomainEnums.ClinicalReviewEventType.RETURNED_FOR_CORRECTION,
                        DomainEnums.ClinicalReviewEventType.RESUBMITTED,
                        DomainEnums.ClinicalReviewEventType.SUBMITTED_FOR_REVIEW
                );
    }

    @Test
    void releaseReportNotifiesPatientOnlyWhenRecipientResolvedAndConsentGranted() {
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        SessionReviewerAssignmentRepository assignRepo = mock(SessionReviewerAssignmentRepository.class);
        ClinicalReportRepository reportRepo = mock(ClinicalReportRepository.class);
        ClinicalReviewEventRepository eventRepo = mock(ClinicalReviewEventRepository.class);
        PatientUserLinkRepository linkRepo = mock(PatientUserLinkRepository.class);
        PatientConsentEventRepository consentRepo = mock(PatientConsentEventRepository.class);
        WorkflowNotificationService notifSvc = mock(WorkflowNotificationService.class);
        AuditService audit = mock(AuditService.class);

        ClinicalReportService service = new ClinicalReportService(
                sessionRepo, assignRepo, reportRepo, eventRepo,
                mock(StudyAssetVersionRepository.class), mock(PredictionRunRepository.class),
                linkRepo, mock(PatientConsentService.class), consentRepo,
                mock(PatientRepository.class), mock(UserRepository.class),
                mock(TenantRepository.class), mock(TenantMembershipRepository.class),
                mock(BlobStoragePort.class), new ClinicalReportPdfGenerator(),
                notifSvc, audit, new ObjectMapper(), noopTx()
        );

        UUID patientId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        UUID linkedUserId = UUID.randomUUID();
        PatientEntity patient = patientFixture(patientId, "ADV_APSAA_9101", DomainEnums.CohortOrigin.APSAA_V2);
        RecordingSessionEntity session = sessionFixture(sessionId, patient, "staff-1", DomainEnums.ClinicalWorkflowStatus.APPROVED);
        ClinicalReportEntity report = new ClinicalReportEntity(
                TENANT_ID, session, patient, null, 1, null, null, null, null, "[]", null,
                "Report v1", null, null, "Conclusion", null, "Summary",
                DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE, "dr-1");
        ReflectionTestUtils.setField(report, "reportId", reportId);
        report.approve("dr-1", Instant.now(), "ok", "c".repeat(64), "k", "d".repeat(64), 100L, "kp", "e".repeat(64), 80L);

        when(assignRepo.existsBySession_SessionIdAndReviewerSubject(sessionId, "dr-1")).thenReturn(true);
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(reportRepo.findLockedByReportIdAndSessionId(reportId, sessionId)).thenReturn(Optional.of(report));
        when(reportRepo.saveAndFlush(any(ClinicalReportEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                TENANT_ID, USER_ID, "dr-1", List.of("ROLE_clinician_reviewer"), null, null));

        // 1. GRANTED consent + resolved recipient -> emits patient REPORT_RELEASED notification
        PatientUserLinkRepository.LinkedPatientRecipientView recipient =
                mock(PatientUserLinkRepository.LinkedPatientRecipientView.class);
        when(recipient.getUserId()).thenReturn(linkedUserId);
        when(recipient.getOidcSubject()).thenReturn("pat-9101");
        when(linkRepo.resolveLinkedPatientRecipient(patientId, sessionId, reportId))
                .thenReturn(Optional.of(recipient));
        when(consentRepo.findFirstByTenantIdAndPatientIdAndUserIdAndConsentScopeOrderByOccurredAtDescConsentEventIdDesc(
                TENANT_ID, patientId, linkedUserId, DomainEnums.ConsentScope.PORTAL_SUMMARY_READ))
                .thenReturn(Optional.of(new PatientConsentEventEntity(
                        TENANT_ID, patientId, linkedUserId, DomainEnums.ConsentScope.PORTAL_SUMMARY_READ,
                        DomainEnums.ConsentEventType.GRANTED, "v1", "staff-1", UUID.randomUUID())));

        var res1 = service.releaseReportToPatient(
                sessionId, reportId, new P4Dtos.ReleaseClinicalReportRequest(0, 0), auth("dr-1", "clinician_reviewer"));
        assertThat(res1.reportStatus()).isEqualTo(DomainEnums.ClinicalReportStatus.RELEASED);
        verify(notifSvc).emitIdempotent(
                eq(TENANT_ID), eq(linkedUserId), eq("pat-9101"),
                eq(DomainEnums.NotificationRecipientRole.patient),
                eq(DomainEnums.WorkflowNotificationType.REPORT_RELEASED),
                eq(sessionId), eq(reportId),
                eq("New clinician-released report available"),
                anyString(), eq("dr-1"),
                eq("report-released:" + reportId + ":patient:" + linkedUserId), any());

        // Reset session & report to APPROVED for next branches
        session.setClinicalWorkflowStatus(DomainEnums.ClinicalWorkflowStatus.APPROVED);
        ReflectionTestUtils.setField(session, "workflowVersion", 0);
        ReflectionTestUtils.setField(report, "reportStatus", DomainEnums.ClinicalReportStatus.APPROVED);
        ReflectionTestUtils.setField(report, "releasedAt", null);
        ReflectionTestUtils.setField(report, "releasedBySubject", null);
        ReflectionTestUtils.setField(report, "versionLock", 0);
        org.mockito.Mockito.clearInvocations(notifSvc);

        // 2. WITHDRAWN consent + resolved recipient -> NO patient notification
        when(consentRepo.findFirstByTenantIdAndPatientIdAndUserIdAndConsentScopeOrderByOccurredAtDescConsentEventIdDesc(
                TENANT_ID, patientId, linkedUserId, DomainEnums.ConsentScope.PORTAL_SUMMARY_READ))
                .thenReturn(Optional.of(new PatientConsentEventEntity(
                        TENANT_ID, patientId, linkedUserId, DomainEnums.ConsentScope.PORTAL_SUMMARY_READ,
                        DomainEnums.ConsentEventType.WITHDRAWN, "v1", "pat-9101", UUID.randomUUID())));
        service.releaseReportToPatient(
                sessionId, reportId, new P4Dtos.ReleaseClinicalReportRequest(0, 0), auth("dr-1", "clinician_reviewer"));
        verify(notifSvc, never()).emitIdempotent(
                any(), any(), any(), eq(DomainEnums.NotificationRecipientRole.patient),
                any(), any(), any(), any(), any(), any(), any(), any());

        // 3. Empty recipient (unlinked / suspended / non-released) -> NO patient notification
        session.setClinicalWorkflowStatus(DomainEnums.ClinicalWorkflowStatus.APPROVED);
        ReflectionTestUtils.setField(session, "workflowVersion", 0);
        ReflectionTestUtils.setField(report, "reportStatus", DomainEnums.ClinicalReportStatus.APPROVED);
        ReflectionTestUtils.setField(report, "releasedAt", null);
        ReflectionTestUtils.setField(report, "releasedBySubject", null);
        ReflectionTestUtils.setField(report, "versionLock", 0);
        when(linkRepo.resolveLinkedPatientRecipient(patientId, sessionId, reportId))
                .thenReturn(Optional.empty());
        org.mockito.Mockito.clearInvocations(notifSvc);

        service.releaseReportToPatient(
                sessionId, reportId, new P4Dtos.ReleaseClinicalReportRequest(0, 0), auth("dr-1", "clinician_reviewer"));
        verify(notifSvc, never()).emitIdempotent(
                any(), any(), any(), eq(DomainEnums.NotificationRecipientRole.patient),
                any(), any(), any(), any(), any(), any(), any(), any());
    }
}
