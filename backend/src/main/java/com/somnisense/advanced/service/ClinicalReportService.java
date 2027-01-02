package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.ClinicalReportEntity;
import com.somnisense.advanced.domain.ClinicalReviewEventEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientConsentEventEntity;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.PredictionRunEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import com.somnisense.advanced.domain.TenantEntity;
import com.somnisense.advanced.domain.UserEntity;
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
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.security.SessionAccessGuard;
import com.somnisense.advanced.storage.BlobStoragePort;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P4Dtos;
import com.somnisense.advanced.web.RequestCorrelation;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Versioned clinical report lifecycle, immutable approval with deterministic PDF 1.4 generation,
 * explicit doctor-controlled patient release, and strictly gated patient report retrieval.
 */
@Service
public class ClinicalReportService {

    public static final String REPORT_DISCLAIMER =
            "Clinician-authored report. Any attached AI analysis metadata is investigational research support only and never constitutes automatic diagnosis or approval.";
    public static final String PATIENT_REPORT_DISCLAIMER =
            "This report was reviewed and explicitly released by an authorized clinician in SOMNISENSE ADVANCED. Research AI support is never released without clinician review.";
    private static final long MAX_PDF_BYTES = 16L * 1024L * 1024L;
    private static final TypeReference<List<P4Dtos.ClinicalReportAssetSnapshotItem>> ASSET_LIST_TYPE =
            new TypeReference<>() {};

    private final RecordingSessionRepository sessionRepository;
    private final SessionReviewerAssignmentRepository assignmentRepository;
    private final ClinicalReportRepository reportRepository;
    private final ClinicalReviewEventRepository eventRepository;
    private final StudyAssetVersionRepository assetVersionRepository;
    private final PredictionRunRepository runRepository;
    private final PatientUserLinkRepository patientUserLinkRepository;
    private final PatientConsentService patientConsentService;
    private final PatientConsentEventRepository consentEventRepository;
    private final PatientRepository patientRepository;
    private final UserRepository userRepository;
    private final TenantRepository tenantRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final BlobStoragePort blobStorage;
    private final ClinicalReportPdfGenerator pdfGenerator;
    private final WorkflowNotificationService notificationService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;
    private final TransactionTemplate projectionReadTx;

    public record DownloadableReportPdf(
            String sanitizedFilename,
            long byteSize,
            String sha256Hex,
            InputStream stream
    ) {
    }

    public ClinicalReportService(
            RecordingSessionRepository sessionRepository,
            SessionReviewerAssignmentRepository assignmentRepository,
            ClinicalReportRepository reportRepository,
            ClinicalReviewEventRepository eventRepository,
            StudyAssetVersionRepository assetVersionRepository,
            PredictionRunRepository runRepository,
            PatientUserLinkRepository patientUserLinkRepository,
            PatientConsentService patientConsentService,
            PatientConsentEventRepository consentEventRepository,
            PatientRepository patientRepository,
            UserRepository userRepository,
            TenantRepository tenantRepository,
            TenantMembershipRepository tenantMembershipRepository,
            BlobStoragePort blobStorage,
            ClinicalReportPdfGenerator pdfGenerator,
            WorkflowNotificationService notificationService,
            AuditService auditService,
            ObjectMapper objectMapper,
            PlatformTransactionManager txManager
    ) {
        this.sessionRepository = sessionRepository;
        this.assignmentRepository = assignmentRepository;
        this.reportRepository = reportRepository;
        this.eventRepository = eventRepository;
        this.assetVersionRepository = assetVersionRepository;
        this.runRepository = runRepository;
        this.patientUserLinkRepository = patientUserLinkRepository;
        this.patientConsentService = patientConsentService;
        this.consentEventRepository = consentEventRepository;
        this.patientRepository = patientRepository;
        this.userRepository = userRepository;
        this.tenantRepository = tenantRepository;
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.blobStorage = blobStorage;
        this.pdfGenerator = pdfGenerator;
        this.notificationService = notificationService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(txManager);
        this.projectionReadTx = new TransactionTemplate(txManager);
        this.projectionReadTx.setReadOnly(true);
        this.projectionReadTx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
    }

    public P4Dtos.ClinicalReportResponse createReportVersion(
            UUID sessionId,
            P4Dtos.CreateClinicalReportRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireAssignedDoctor(sessionId, auth);

        return writeTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            if (!tenantId.equals(session.getTenantId())) {
                throw new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found.");
            }
            if (!ClinicalWorkflowStateMachine.isInDoctorReview(session.getClinicalWorkflowStatus())
                    && session.getClinicalWorkflowStatus() != DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_STATE",
                        "Reports may only be drafted while the study is awaiting doctor review or under review."
                );
            }

            // Snapshot optional PredictionRun (never invent AI findings when absent)
            UUID runId = null;
            String modelTag = null;
            String modelBundleSha = null;
            String inputSnapshotSha = null;
            String aiSnapshotJson = null;
            DomainEnums.AiReviewDisposition disposition = req.aiReviewDisposition();
            if (req.predictionRunId() != null) {
                PredictionRunEntity run = runRepository.findByRunIdAndSession_SessionId(req.predictionRunId(), sessionId)
                        .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                                "RUN_NOT_FOUND", "Referenced prediction run does not belong to this study."));
                runId = run.getRunId();
                modelTag = run.getModelVersion() != null ? run.getModelVersion().getModelTag() : null;
                modelBundleSha = run.getModelBundleSha256() != null
                        ? run.getModelBundleSha256()
                        : (run.getModelVersion() != null ? run.getModelVersion().getBundleSha256() : null);
                inputSnapshotSha = run.getInputSnapshotSha256();
                P4Dtos.ClinicalReportAiSnapshotDto snap = new P4Dtos.ClinicalReportAiSnapshotDto(
                        run.getRunId(),
                        run.getJobStatus(),
                        modelTag,
                        modelBundleSha,
                        run.getOperatingRegime(),
                        run.getCalibrationStatus(),
                        run.getSyncContractUsed(),
                        run.getAbstainPct(),
                        run.getEventRatePerValidHour(),
                        run.getOutputNpzSha256(),
                        run.getCompletedAt(),
                        true,
                        "Investigational model-generated research data only; not a diagnosis or automatic approval."
                );
                aiSnapshotJson = writeJson(snap, null);
            } else if (disposition == null) {
                disposition = DomainEnums.AiReviewDisposition.NO_AI_RUN_AVAILABLE;
            }

            // Snapshot current immutable asset versions
            List<StudyAssetVersionEntity> currentAssets = assetVersionRepository
                    .findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId);
            List<P4Dtos.ClinicalReportAssetSnapshotItem> assetItems = currentAssets.stream()
                    .map(a -> new P4Dtos.ClinicalReportAssetSnapshotItem(
                            a.getAssetVersionId(),
                            a.getStreamKind() != null ? a.getStreamKind().name() : null,
                            a.getVersionNumber(),
                            a.getOriginalFilename(),
                            a.getSha256Hex(),
                            a.getByteSize()
                    ))
                    .toList();

            // Supersede prior current version (preserving prior immutable row)
            UUID supersedesId = null;
            Optional<ClinicalReportEntity> priorOpt = reportRepository
                    .findFirstBySession_SessionIdAndCurrentVersionTrue(sessionId);
            if (priorOpt.isPresent()) {
                ClinicalReportEntity prior = priorOpt.get();
                if (prior.getReportStatus() == DomainEnums.ClinicalReportStatus.DRAFT
                        || prior.getReportStatus() == DomainEnums.ClinicalReportStatus.UNDER_REVIEW) {
                    throw new ApiExceptions.ConflictException(
                            "DRAFT_REPORT_EXISTS",
                            "An editable draft report version already exists for this study. Edit it instead of creating a duplicate draft."
                    );
                }
                supersedesId = prior.getReportId();
                prior.markSuperseded();
                reportRepository.saveAndFlush(prior);
            }

            int nextVersion = reportRepository.findMaxVersionNumber(sessionId) + 1;
            ClinicalReportEntity report = new ClinicalReportEntity(
                    tenantId,
                    session,
                    session.getPatient(),
                    runId,
                    nextVersion,
                    supersedesId,
                    modelTag,
                    modelBundleSha,
                    inputSnapshotSha,
                    writeJson(assetItems, "[]"),
                    aiSnapshotJson,
                    req.reportTitle(),
                    req.clinicalIndication(),
                    req.studyFindingsNotes(),
                    req.clinicianConclusion(),
                    req.recommendations(),
                    req.patientFacingSummary(),
                    disposition,
                    actor
            );
            if (ClinicalWorkflowStateMachine.isInDoctorReview(session.getClinicalWorkflowStatus())) {
                report.markUnderReview(actor);
            }
            ClinicalReportEntity saved = reportRepository.saveAndFlush(report);
            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, saved.getReportId(),
                    DomainEnums.ClinicalReviewEventType.REPORT_VERSION_CREATED,
                    null, saved.getReportStatus().name(),
                    "Created report version v" + nextVersion + (supersedesId != null ? " (superseding prior version)" : ""),
                    actor, "clinician_reviewer", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            auditService.record(auth, "CLINICAL_REPORT_CREATED", "report:" + saved.getReportId(), DomainEnums.AuditOutcome.ALLOW);
            return toResponse(saved);
        });
    }

    public P4Dtos.ClinicalReportResponse updateDraftReport(
            UUID sessionId,
            UUID reportId,
            P4Dtos.UpdateClinicalReportRequest req,
            Authentication auth
    ) {
        String actor = requireAssignedDoctor(sessionId, auth);
        return writeTx.execute(status -> {
            ClinicalReportEntity report = reportRepository.findLockedByReportIdAndSessionId(reportId, sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Clinical report not found."));
            assertVersionLock(report, req.expectedVersionLock());
            if (report.getReportStatus() != DomainEnums.ClinicalReportStatus.DRAFT
                    && report.getReportStatus() != DomainEnums.ClinicalReportStatus.UNDER_REVIEW) {
                throw new ApiExceptions.ConflictException(
                        "REPORT_IMMUTABLE",
                        "Approved, rejected, or released reports are immutable. Create a new version for corrections."
                );
            }
            report.updateDraftContent(
                    req.reportTitle(),
                    req.clinicalIndication(),
                    req.studyFindingsNotes(),
                    req.clinicianConclusion(),
                    req.recommendations(),
                    req.patientFacingSummary(),
                    req.aiReviewDisposition(),
                    actor
            );
            ClinicalReportEntity saved = reportRepository.saveAndFlush(report);
            auditService.record(auth, "CLINICAL_REPORT_UPDATED", "report:" + reportId, DomainEnums.AuditOutcome.ALLOW);
            return toResponse(saved);
        });
    }

    public P4Dtos.ClinicalReportResponse approveReport(
            UUID sessionId,
            UUID reportId,
            P4Dtos.ApproveClinicalReportRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireAssignedDoctor(sessionId, auth);

        final String[] committedKey = new String[2];
        try {
            return writeTx.execute(status -> {
                RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                        .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
                assertWorkflowVersion(session, req.expectedWorkflowVersion());
                if (!ClinicalWorkflowStateMachine.canApprove(session.getClinicalWorkflowStatus())) {
                    throw new ApiExceptions.ConflictException(
                            "INVALID_WORKFLOW_TRANSITION",
                            "Study must be UNDER_REVIEW before a clinical report can be approved."
                    );
                }

                ClinicalReportEntity report = reportRepository.findLockedByReportIdAndSessionId(reportId, sessionId)
                        .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Clinical report not found."));
                assertVersionLock(report, req.expectedVersionLock());
                if (!report.isCurrentVersion()) {
                    throw new ApiExceptions.ConflictException("REPORT_NOT_CURRENT", "Only the current report version may be approved.");
                }
                if (report.getReportStatus() != DomainEnums.ClinicalReportStatus.DRAFT
                        && report.getReportStatus() != DomainEnums.ClinicalReportStatus.UNDER_REVIEW) {
                    throw new ApiExceptions.ConflictException("REPORT_IMMUTABLE", "Report is not in an approvable state.");
                }
                if (report.getClinicianConclusion() == null || report.getClinicianConclusion().isBlank()) {
                    throw new ApiExceptions.InvalidRequestException(
                            "CONCLUSION_REQUIRED",
                            "Clinician conclusion is required before approving a report."
                    );
                }

                Instant approvedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
                String reportSha256 = computeReportContentSha256(report, actor, approvedAt, req.attestation());

                String pdfKey = buildPdfLogicalKey(tenantId, sessionId, reportId, report.getVersionNumber());
                String patientPdfKey = buildPatientPdfLogicalKey(tenantId, sessionId, reportId, report.getVersionNumber());
                ClinicalReportPdfGenerator.ApprovalContext approvalCtx =
                        new ClinicalReportPdfGenerator.ApprovalContext(
                                DomainEnums.ClinicalReportStatus.APPROVED.name(),
                                actor,
                                approvedAt,
                                req.attestation()
                        );
                ClinicalReportPdfGenerator.GeneratedPdf pdf = pdfGenerator.generate(
                        report,
                        readAssetSnapshot(report.getAssetSnapshotJson()),
                        readAiSnapshot(report.getAiOutputSnapshotJson()),
                        reportSha256,
                        approvalCtx
                );
                ClinicalReportPdfGenerator.GeneratedPdf patientPdf = pdfGenerator.generatePatientSafePdf(
                        report,
                        reportSha256,
                        approvalCtx
                );

                // Atomic stage + promote clinician PDF and dedicated patient-safe PDF (H-1)
                BlobStoragePort.StagedBlob staged = blobStorage.stageValidatedStream(
                        new ByteArrayInputStream(pdf.bytes()),
                        MAX_PDF_BYTES,
                        path -> 1
                );
                try {
                    blobStorage.commitStagedBlob(staged, pdfKey);
                    committedKey[0] = pdfKey;
                } catch (RuntimeException ex) {
                    blobStorage.discardStagedBlob(staged);
                    throw ex;
                }
                BlobStoragePort.StagedBlob stagedPatient = blobStorage.stageValidatedStream(
                        new ByteArrayInputStream(patientPdf.bytes()),
                        MAX_PDF_BYTES,
                        path -> 1
                );
                try {
                    blobStorage.commitStagedBlob(stagedPatient, patientPdfKey);
                    committedKey[1] = patientPdfKey;
                } catch (RuntimeException ex) {
                    blobStorage.discardStagedBlob(stagedPatient);
                    throw ex;
                }

                // Transition entity once with final immutable approval, content hash, and verified PDF metadata
                report.approve(
                        actor, approvedAt, req.attestation(), reportSha256,
                        pdfKey, pdf.sha256Hex(), pdf.byteSize(),
                        patientPdfKey, patientPdf.sha256Hex(), patientPdf.byteSize()
                );

                ClinicalReportEntity savedReport = reportRepository.saveAndFlush(report);
                DomainEnums.ClinicalWorkflowStatus prevStatus = session.getClinicalWorkflowStatus();
                session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.APPROVED, actor, actor, false);
                sessionRepository.saveAndFlush(session);

                eventRepository.save(new ClinicalReviewEventEntity(
                        tenantId, sessionId, savedReport.getReportId(),
                        DomainEnums.ClinicalReviewEventType.APPROVED,
                        prevStatus.name(), DomainEnums.ClinicalWorkflowStatus.APPROVED.name(),
                        req.attestation() != null && !req.attestation().isBlank()
                                ? req.attestation()
                                : "Approved clinical report version v" + savedReport.getVersionNumber(),
                        actor, "clinician_reviewer", UUID.fromString(RequestCorrelation.currentOrCreate())
                ));
                notificationService.emitIdempotent(
                        tenantId, null, session.getOwnerSubject(),
                        DomainEnums.NotificationRecipientRole.researcher_analyst,
                        DomainEnums.WorkflowNotificationType.REPORT_APPROVED,
                        sessionId, savedReport.getReportId(),
                        "Clinical report approved",
                        "Report v" + savedReport.getVersionNumber() + " was approved by an assigned clinician (not yet released to patient).",
                        actor,
                        "report-approved:" + savedReport.getReportId(),
                        null
                );
                auditService.record(auth, "CLINICAL_REPORT_APPROVED", "report:" + reportId, DomainEnums.AuditOutcome.ALLOW);
                return toResponse(savedReport);
            });
        } catch (RuntimeException ex) {
            if (committedKey[0] != null) {
                blobStorage.deleteCommittedBlob(committedKey[0]);
            }
            if (committedKey[1] != null) {
                blobStorage.deleteCommittedBlob(committedKey[1]);
            }
            throw ex;
        }
    }

    public P4Dtos.ClinicalReportResponse rejectReport(
            UUID sessionId,
            UUID reportId,
            P4Dtos.RejectClinicalReportRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireAssignedDoctor(sessionId, auth);

        return writeTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canReject(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Study must be UNDER_REVIEW before rejecting a report."
                );
            }
            ClinicalReportEntity report = reportRepository.findLockedByReportIdAndSessionId(reportId, sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Clinical report not found."));
            assertVersionLock(report, req.expectedVersionLock());
            if (report.getReportStatus() != DomainEnums.ClinicalReportStatus.DRAFT
                    && report.getReportStatus() != DomainEnums.ClinicalReportStatus.UNDER_REVIEW) {
                throw new ApiExceptions.ConflictException("REPORT_IMMUTABLE", "Only editable reports may be rejected.");
            }
            Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
            report.reject(actor, now, req.reason());
            ClinicalReportEntity savedReport = reportRepository.saveAndFlush(report);
            DomainEnums.ClinicalWorkflowStatus prev = session.getClinicalWorkflowStatus();
            session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.REJECTED, actor, actor, false);
            sessionRepository.saveAndFlush(session);

            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, savedReport.getReportId(),
                    DomainEnums.ClinicalReviewEventType.REJECTED,
                    prev.name(), DomainEnums.ClinicalWorkflowStatus.REJECTED.name(),
                    req.reason(), actor, "clinician_reviewer", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            notificationService.emitIdempotent(
                    tenantId, null, session.getOwnerSubject(),
                    DomainEnums.NotificationRecipientRole.researcher_analyst,
                    DomainEnums.WorkflowNotificationType.STUDY_REJECTED,
                    sessionId, savedReport.getReportId(),
                    "Clinical review rejected",
                    "Report v" + savedReport.getVersionNumber() + " was rejected. Review the clinician rationale before resubmitting.",
                    actor,
                    "report-rejected:" + savedReport.getReportId(),
                    null
            );
            auditService.record(auth, "CLINICAL_REPORT_REJECTED", "report:" + reportId, DomainEnums.AuditOutcome.ALLOW);
            return toResponse(savedReport);
        });
    }

    public P4Dtos.ClinicalReportResponse releaseReportToPatient(
            UUID sessionId,
            UUID reportId,
            P4Dtos.ReleaseClinicalReportRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireAssignedDoctor(sessionId, auth);

        return writeTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canRelease(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Study must be APPROVED before releasing a report to the patient."
                );
            }
            ClinicalReportEntity report = reportRepository.findLockedByReportIdAndSessionId(reportId, sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Clinical report not found."));
            assertVersionLock(report, req.expectedVersionLock());
            if (!report.isCurrentVersion() || report.getReportStatus() != DomainEnums.ClinicalReportStatus.APPROVED) {
                throw new ApiExceptions.ConflictException(
                        "REPORT_NOT_APPROVED",
                        "Only the current APPROVED report version may be released to the patient."
                );
            }
            if (!PatientRegistryService.isPortalEligible(session.getPatient())) {
                throw new ApiExceptions.ApiProblemException(
                        HttpStatus.FORBIDDEN,
                        "SYNTHETIC_PATIENT_PORTAL_FORBIDDEN",
                        "Synthetic simulator patients cannot receive patient portal report releases."
                );
            }

            Instant releasedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
            report.release(actor, releasedAt);
            ClinicalReportEntity savedReport = reportRepository.saveAndFlush(report);
            session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.RELEASED, actor, actor, false);
            sessionRepository.saveAndFlush(session);

            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, savedReport.getReportId(),
                    DomainEnums.ClinicalReviewEventType.REPORT_RELEASED,
                    DomainEnums.ClinicalWorkflowStatus.APPROVED.name(),
                    DomainEnums.ClinicalWorkflowStatus.RELEASED.name(),
                    "Explicitly released report v" + savedReport.getVersionNumber() + " to patient portal.",
                    actor, "clinician_reviewer", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));

            // Notify staff owner
            notificationService.emitIdempotent(
                    tenantId, null, session.getOwnerSubject(),
                    DomainEnums.NotificationRecipientRole.researcher_analyst,
                    DomainEnums.WorkflowNotificationType.REPORT_RELEASED,
                    sessionId, savedReport.getReportId(),
                    "Clinical report released",
                    "Report v" + savedReport.getVersionNumber() + " has been explicitly released to the patient portal.",
                    actor,
                    "report-released:" + savedReport.getReportId() + ":staff",
                    null
            );

            // Notify actively linked patient ONLY if PORTAL_SUMMARY_READ consent is GRANTED (W6).
            // Uses V25 STABLE SECURITY DEFINER scalar projection bound to (patientId, sessionId, reportId)
            // and RELEASED status so ROLE_clinician_reviewer never needs direct SELECT access on public.users.
            // Strictly non-sensitive text — no diagnosis/findings in notification!
            Optional<PatientUserLinkRepository.LinkedPatientRecipientView> recipientOpt =
                    patientUserLinkRepository.resolveLinkedPatientRecipient(
                            session.getPatient().getPatientId(), sessionId, savedReport.getReportId());
            if (recipientOpt.isPresent()) {
                PatientUserLinkRepository.LinkedPatientRecipientView recipient = recipientOpt.get();
                Optional<PatientConsentEventEntity> latestConsent = consentEventRepository
                        .findFirstByTenantIdAndPatientIdAndUserIdAndConsentScopeOrderByOccurredAtDescConsentEventIdDesc(
                                tenantId, session.getPatient().getPatientId(), recipient.getUserId(),
                                DomainEnums.ConsentScope.PORTAL_SUMMARY_READ);
                if (latestConsent.isPresent() && latestConsent.get().getEventType() == DomainEnums.ConsentEventType.GRANTED) {
                    notificationService.emitIdempotent(
                            tenantId, recipient.getUserId(), recipient.getOidcSubject(),
                            DomainEnums.NotificationRecipientRole.patient,
                            DomainEnums.WorkflowNotificationType.REPORT_RELEASED,
                            sessionId, savedReport.getReportId(),
                            "New clinician-released report available",
                            "A clinician has released a new report for your account. Open My reports to review it.",
                            actor,
                            "report-released:" + savedReport.getReportId() + ":patient:" + recipient.getUserId(),
                            null
                    );
                }
            }

            auditService.record(auth, "CLINICAL_REPORT_RELEASED", "report:" + reportId, DomainEnums.AuditOutcome.ALLOW);
            return toResponse(savedReport);
        });
    }

    public List<P4Dtos.ClinicalReportResponse> listReportsForSession(UUID sessionId, Authentication auth) {
        List<P4Dtos.ClinicalReportResponse> result = readTx.execute(status -> {
            if (!sessionRepository.existsById(sessionId)) {
                throw new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found.");
            }
            return reportRepository
                    .findAllBySession_SessionIdOrderByVersionNumberDesc(sessionId)
                    .stream().map(this::toResponse).toList();
        });
        auditService.recordIndependent(auth, "CLINICAL_REPORT_LIST", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        return result;
    }

    public DownloadableReportPdf openAuthorizedPdfDownload(UUID sessionId, UUID reportId, Authentication auth) {
        ClinicalReportEntity report = readTx.execute(status ->
                reportRepository.findByReportIdAndSession_SessionId(reportId, sessionId)
                        .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Clinical report not found."))
        );
        return openVerifiedPdfStream(report, auth, "CLINICAL_REPORT_PDF_DOWNLOAD");
    }

    // =========================================================================
    // Strictly Gated Patient Released-Report Endpoints (NO raw AI, NO drafts)
    // =========================================================================

    private record VerifiedPatientContext(UUID tenantId, UUID userId, UUID patientId, String actorSubject) {
    }

    public List<P4Dtos.PatientReleasedReportResponse> listOwnReleasedReports(Authentication auth) {
        assertNoOuterTransactionActive();
        VerifiedPatientContext ctx = verifyPatientAccess(auth, "patient_reports");
        DbExecutionContext readerCtx = DbExecutionContext.portalSummaryReader(ctx.tenantId(), ctx.userId(), ctx.actorSubject());

        List<P4Dtos.PatientReleasedReportResponse> result = DbContextHolder.runWithContext(readerCtx, () ->
                projectionReadTx.execute(status -> {
                    if (!verifyPatientInSnapshot(ctx)) {
                        return null;
                    }
                    return reportRepository.findReleasedReportsForPatient(ctx.tenantId(), ctx.patientId()).stream()
                            .filter(r -> r.getReportStatus() == DomainEnums.ClinicalReportStatus.RELEASED && r.getReleasedAt() != null)
                            .map(ClinicalReportService::toPatientResponse)
                            .toList();
                })
        );
        if (result == null) {
            auditService.recordIndependent(auth, "PATIENT_REPORT_LIST", "patient:" + ctx.patientId(), DomainEnums.AuditOutcome.DENY);
            throw new ApiExceptions.ApiProblemException(HttpStatus.FORBIDDEN, "PATIENT_PORTAL_ACCESS_DENIED", "Unable to load released reports.");
        }
        auditService.recordIndependent(auth, "PATIENT_REPORT_LIST", "patient:" + ctx.patientId(), DomainEnums.AuditOutcome.ALLOW);
        return result;
    }

    public P4Dtos.PatientReleasedReportResponse getOwnReleasedReport(UUID reportId, Authentication auth) {
        assertNoOuterTransactionActive();
        VerifiedPatientContext ctx = verifyPatientAccess(auth, "report:" + reportId);
        DbExecutionContext readerCtx = DbExecutionContext.portalSummaryReader(ctx.tenantId(), ctx.userId(), ctx.actorSubject());

        Optional<P4Dtos.PatientReleasedReportResponse> result = DbContextHolder.runWithContext(readerCtx, () ->
                projectionReadTx.execute(status -> {
                    if (!verifyPatientInSnapshot(ctx)) {
                        return null;
                    }
                    return reportRepository.findReleasedReportForPatient(ctx.tenantId(), ctx.patientId(), reportId)
                            .filter(r -> r.getReportStatus() == DomainEnums.ClinicalReportStatus.RELEASED && r.getReleasedAt() != null)
                            .map(ClinicalReportService::toPatientResponse);
                })
        );
        if (result == null) {
            auditService.recordIndependent(auth, "PATIENT_REPORT_READ", "report:" + reportId, DomainEnums.AuditOutcome.DENY);
            throw new ApiExceptions.ApiProblemException(HttpStatus.FORBIDDEN, "PATIENT_PORTAL_ACCESS_DENIED", "Unable to load released report.");
        }
        if (result.isEmpty()) {
            auditService.recordIndependent(auth, "PATIENT_REPORT_READ", "report:" + reportId, DomainEnums.AuditOutcome.DENY);
            // Uniform 404 prevents guessing report UUIDs across patients or unreleased drafts
            throw new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Released report not found.");
        }
        auditService.recordIndependent(auth, "PATIENT_REPORT_READ", "report:" + reportId, DomainEnums.AuditOutcome.ALLOW);
        return result.get();
    }

    public DownloadableReportPdf openOwnReleasedReportPdf(UUID reportId, Authentication auth) {
        assertNoOuterTransactionActive();
        VerifiedPatientContext ctx = verifyPatientAccess(auth, "report_pdf:" + reportId);
        DbExecutionContext readerCtx = DbExecutionContext.portalSummaryReader(ctx.tenantId(), ctx.userId(), ctx.actorSubject());

        Optional<ClinicalReportEntity> found = DbContextHolder.runWithContext(readerCtx, () ->
                projectionReadTx.execute(status -> {
                    if (!verifyPatientInSnapshot(ctx)) {
                        return null;
                    }
                    return reportRepository.findReleasedReportForPatient(ctx.tenantId(), ctx.patientId(), reportId)
                            .filter(r -> r.getReportStatus() == DomainEnums.ClinicalReportStatus.RELEASED && r.getReleasedAt() != null);
                })
        );
        if (found == null) {
            auditService.recordIndependent(auth, "PATIENT_REPORT_PDF_DOWNLOAD", "report:" + reportId, DomainEnums.AuditOutcome.DENY);
            throw new ApiExceptions.ApiProblemException(HttpStatus.FORBIDDEN, "PATIENT_PORTAL_ACCESS_DENIED", "Unable to download report.");
        }
        if (found.isEmpty()) {
            auditService.recordIndependent(auth, "PATIENT_REPORT_PDF_DOWNLOAD", "report:" + reportId, DomainEnums.AuditOutcome.DENY);
            throw new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Released report not found.");
        }
        return openVerifiedPatientPdfStream(found.get(), auth, "PATIENT_REPORT_PDF_DOWNLOAD");
    }

    private DownloadableReportPdf openVerifiedPdfStream(ClinicalReportEntity report, Authentication auth, String auditAction) {
        if (report.getPdfStorageUri() == null || report.getPdfSha256() == null || report.getPdfByteSize() == null) {
            throw new ApiExceptions.ResourceNotFoundException("REPORT_PDF_NOT_AVAILABLE", "No immutable PDF artifact exists for this report version.");
        }
        InputStream stream = blobStorage.openReadStream(report.getPdfStorageUri(), report.getPdfSha256());
        try {
            String safeName = StudyAssetService.sanitizeFilename(
                    "somnisense-report-v" + report.getVersionNumber() + "-" + report.getReportId().toString().substring(0, 8) + ".pdf"
            );
            auditService.recordIndependent(auth, auditAction, "report:" + report.getReportId(), DomainEnums.AuditOutcome.ALLOW);
            return new DownloadableReportPdf(safeName, report.getPdfByteSize(), report.getPdfSha256(), stream);
        } catch (RuntimeException ex) {
            try {
                stream.close();
            } catch (IOException ignored) {
            }
            throw ex;
        }
    }

    /**
     * Streams ONLY the dedicated patient-safe PDF artifact (never the full clinician PDF). (H-1)
     */
    private DownloadableReportPdf openVerifiedPatientPdfStream(ClinicalReportEntity report, Authentication auth, String auditAction) {
        if (report.getPatientPdfStorageUri() == null || report.getPatientPdfSha256() == null || report.getPatientPdfByteSize() == null) {
            throw new ApiExceptions.ResourceNotFoundException("REPORT_PDF_NOT_AVAILABLE", "No patient-safe PDF artifact exists for this report version.");
        }
        InputStream stream = blobStorage.openReadStream(report.getPatientPdfStorageUri(), report.getPatientPdfSha256());
        try {
            String safeName = StudyAssetService.sanitizeFilename(
                    "somnisense-released-report-v" + report.getVersionNumber() + ".pdf"
            );
            auditService.recordIndependent(auth, auditAction, "report:" + report.getReportId(), DomainEnums.AuditOutcome.ALLOW);
            return new DownloadableReportPdf(safeName, report.getPatientPdfByteSize(), report.getPatientPdfSha256(), stream);
        } catch (RuntimeException ex) {
            try {
                stream.close();
            } catch (IOException ignored) {
            }
            throw ex;
        }
    }

    private VerifiedPatientContext verifyPatientAccess(Authentication auth, String target) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actorSubject = PatientConsentService.resolveActorSubject(auth);
        VerifiedPatientContext ctx = readTx.execute(status -> {
            UserEntity user = patientConsentService.requireActivePortalUser(auth);
            Optional<PatientUserLinkRepository.ActiveLinkView> linkOpt =
                    patientConsentService.findSingleActiveLinkForPatient(user.getUserId());
            if (linkOpt.isEmpty()) {
                return new VerifiedPatientContext(tenantId, user.getUserId(), null, actorSubject);
            }
            return new VerifiedPatientContext(tenantId, user.getUserId(), linkOpt.get().getPatientId(), actorSubject);
        });
        if (ctx == null || ctx.patientId() == null) {
            auditService.recordIndependent(auth, "PATIENT_REPORT_READ", target, DomainEnums.AuditOutcome.DENY);
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "PATIENT_PORTAL_LINK_REQUIRED",
                    "An active patient portal link is required to view released reports."
            );
        }
        return ctx;
    }

    private boolean verifyPatientInSnapshot(VerifiedPatientContext ctx) {
        Optional<UserEntity> userOpt = userRepository.findById(ctx.userId());
        if (userOpt.isEmpty() || userOpt.get().getAccountStatus() != DomainEnums.AccountStatus.ACTIVE) {
            return false;
        }
        Optional<TenantEntity> tenantOpt = tenantRepository.findById(ctx.tenantId());
        if (tenantOpt.isEmpty() || tenantOpt.get().getTenantStatus() != DomainEnums.TenantStatus.ACTIVE) {
            return false;
        }
        if (!tenantMembershipRepository.existsByTenant_TenantIdAndUser_UserIdAndTenantRoleAndMembershipStatus(
                ctx.tenantId(), ctx.userId(), DomainEnums.TenantRole.patient, DomainEnums.MembershipStatus.ACTIVE)) {
            return false;
        }
        Optional<PatientUserLinkRepository.ActiveLinkView> linkOpt =
                patientConsentService.findSingleActiveLinkForPatient(ctx.userId());
        if (linkOpt.isEmpty() || !ctx.patientId().equals(linkOpt.get().getPatientId())) {
            return false;
        }
        Optional<PatientEntity> patientOpt = patientRepository.findById(ctx.patientId());
        if (patientOpt.isEmpty() || !PatientRegistryService.isPortalEligible(patientOpt.get())) {
            return false;
        }
        Optional<PatientConsentEventEntity> consentOpt = consentEventRepository
                .findFirstByTenantIdAndPatientIdAndUserIdAndConsentScopeOrderByOccurredAtDescConsentEventIdDesc(
                        ctx.tenantId(), ctx.patientId(), ctx.userId(), DomainEnums.ConsentScope.PORTAL_SUMMARY_READ);
        return consentOpt.isPresent() && consentOpt.get().getEventType() == DomainEnums.ConsentEventType.GRANTED;
    }

    private String requireAssignedDoctor(UUID sessionId, Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || !SessionAccessGuard.hasRole(auth, "clinician_reviewer")) {
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "DOCTOR_ROLE_REQUIRED",
                    "Only an assigned clinician reviewer (doctor) may perform this action."
            );
        }
        String subject = auth.getName();
        boolean assigned = Boolean.TRUE.equals(readTx.execute(status ->
                assignmentRepository.existsBySession_SessionIdAndReviewerSubject(sessionId, subject)));
        if (!assigned) {
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "REVIEWER_NOT_ASSIGNED",
                    "You are not assigned as a clinician reviewer for this study."
            );
        }
        return subject;
    }

    private static void assertVersionLock(ClinicalReportEntity report, Integer expected) {
        if (expected == null) {
            throw new ApiExceptions.InvalidRequestException(
                    "OPTIMISTIC_LOCK_REQUIRED",
                    "expectedVersionLock is required for clinical report modifications."
            );
        }
        if (report.getVersionLock() != expected) {
            throw new ApiExceptions.ConflictException(
                    "CONCURRENT_MODIFICATION",
                    "Clinical report was modified by another operation. Refresh and retry."
            );
        }
    }

    private static void assertWorkflowVersion(RecordingSessionEntity session, Integer expected) {
        if (expected == null) {
            throw new ApiExceptions.InvalidRequestException(
                    "OPTIMISTIC_LOCK_REQUIRED",
                    "expectedWorkflowVersion is required for clinical report workflow transitions."
            );
        }
        if (session.getWorkflowVersion() != expected) {
            throw new ApiExceptions.ConflictException(
                    "CONCURRENT_WORKFLOW_CONFLICT",
                    "Study clinical workflow state changed concurrently. Refresh and retry."
            );
        }
    }

    private static void assertNoOuterTransactionActive() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Patient report projection must not run inside an active outer transaction.");
        }
    }

    static String computeReportContentSha256(ClinicalReportEntity r, String approver, Instant approvedAt, String attestation) {
        // Length-prefixed framing avoids multi-line collision ambiguities (W3).
        StringBuilder sb = new StringBuilder();
        appendField(sb, "v2");
        appendField(sb, r.getReportId());
        appendField(sb, r.getTenantId());
        appendField(sb, r.getSession().getSessionId());
        appendField(sb, r.getPatient().getPatientId());
        appendField(sb, r.getPatient().getPatientPseudonym());
        appendField(sb, r.getSession().getStudyTitle());
        appendField(sb, r.getSession().getRecordingStartedAt());
        appendField(sb, r.getVersionNumber());
        appendField(sb, r.getPredictionRunId());
        appendField(sb, r.getModelTag());
        appendField(sb, r.getModelBundleSha256());
        appendField(sb, r.getInputSnapshotSha256());
        appendField(sb, r.getAssetSnapshotJson());
        appendField(sb, r.getAiOutputSnapshotJson());
        appendField(sb, r.getReportTitle());
        appendField(sb, r.getClinicalIndication());
        appendField(sb, r.getStudyFindingsNotes());
        appendField(sb, r.getClinicianConclusion());
        appendField(sb, r.getRecommendations());
        appendField(sb, r.getPatientFacingSummary());
        appendField(sb, r.getAiReviewDisposition());
        appendField(sb, approver);
        appendField(sb, approvedAt);
        appendField(sb, attestation);
        return ClinicalReportPdfGenerator.sha256Hex(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void appendField(StringBuilder sb, Object value) {
        String s = value != null ? value.toString() : "";
        sb.append(s.length()).append(':').append(s).append('|');
    }

    public static String buildPdfLogicalKey(UUID tenantId, UUID sessionId, UUID reportId, int versionNumber) {
        return "tenants/" + tenantId + "/sessions/" + sessionId + "/reports/" + reportId + "_v" + versionNumber + ".pdf";
    }

    public static String buildPatientPdfLogicalKey(UUID tenantId, UUID sessionId, UUID reportId, int versionNumber) {
        return "tenants/" + tenantId + "/sessions/" + sessionId + "/reports/" + reportId + "_v" + versionNumber + "_patient.pdf";
    }

    public P4Dtos.ClinicalReportResponse toResponse(ClinicalReportEntity r) {
        return new P4Dtos.ClinicalReportResponse(
                r.getReportId(),
                r.getTenantId(),
                r.getSession().getSessionId(),
                r.getPatient().getPatientId(),
                r.getPatient().getPatientPseudonym(),
                r.getPredictionRunId(),
                r.getVersionNumber(),
                r.getSupersedesReportId(),
                r.getReportStatus(),
                r.isCurrentVersion(),
                r.getVersionLock(),
                r.getModelTag(),
                r.getModelBundleSha256(),
                r.getInputSnapshotSha256(),
                readAssetSnapshot(r.getAssetSnapshotJson()),
                readAiSnapshot(r.getAiOutputSnapshotJson()),
                r.getReportTitle(),
                r.getClinicalIndication(),
                r.getStudyFindingsNotes(),
                r.getClinicianConclusion(),
                r.getRecommendations(),
                r.getPatientFacingSummary(),
                r.getAiReviewDisposition(),
                r.getCreatedBySubject(),
                r.getCreatedAt(),
                r.getUpdatedAt(),
                r.getUpdatedBySubject(),
                r.getApprovedBySubject(),
                r.getApprovedAt(),
                r.getApprovalAttestation(),
                r.getRejectedBySubject(),
                r.getRejectedAt(),
                r.getRejectionReason(),
                r.getReleasedBySubject(),
                r.getReleasedAt(),
                r.getReportSha256(),
                r.getPdfSha256(),
                r.getPdfByteSize(),
                r.getPdfStorageUri() != null && r.getPdfSha256() != null,
                REPORT_DISCLAIMER
        );
    }

    private static P4Dtos.PatientReleasedReportResponse toPatientResponse(ClinicalReportEntity r) {
        return new P4Dtos.PatientReleasedReportResponse(
                r.getReportId(),
                r.getSession().getSessionId(),
                r.getPatient().getPatientPseudonym(),
                r.getSession().getStudyTitle(),
                r.getSession().getStudyType(),
                r.getSession().getRecordingStartedAt(),
                r.getSession().getRecordingTimezone(),
                r.getVersionNumber(),
                r.isCurrentVersion(),
                r.getReportTitle(),
                r.getPatientFacingSummary(),
                r.getClinicianConclusion(),
                r.getRecommendations(),
                r.getApprovedBySubject(),
                r.getApprovedAt(),
                r.getReleasedBySubject(),
                r.getReleasedAt(),
                r.getReportSha256(),
                r.getPatientPdfSha256(),
                r.getPatientPdfByteSize(),
                r.getPatientPdfStorageUri() != null && r.getPatientPdfSha256() != null,
                PATIENT_REPORT_DISCLAIMER
        );
    }

    private String writeJson(Object obj, String fallback) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private List<P4Dtos.ClinicalReportAssetSnapshotItem> readAssetSnapshot(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<P4Dtos.ClinicalReportAssetSnapshotItem> parsed = objectMapper.readValue(json, ASSET_LIST_TYPE);
            return parsed != null ? parsed : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }

    private P4Dtos.ClinicalReportAiSnapshotDto readAiSnapshot(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, P4Dtos.ClinicalReportAiSnapshotDto.class);
        } catch (Exception ex) {
            return null;
        }
    }
}
