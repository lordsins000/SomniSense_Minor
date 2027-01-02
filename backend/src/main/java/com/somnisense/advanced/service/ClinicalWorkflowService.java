package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.ClinicalReportEntity;
import com.somnisense.advanced.domain.ClinicalReviewEventEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PredictionRunEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.SessionReviewerAssignmentEntity;
import com.somnisense.advanced.repository.ClinicalReportRepository;
import com.somnisense.advanced.repository.ClinicalReviewEventRepository;
import com.somnisense.advanced.repository.PredictionRunRepository;
import com.somnisense.advanced.repository.RecordingSessionRepository;
import com.somnisense.advanced.repository.SessionReviewerAssignmentRepository;
import com.somnisense.advanced.security.SessionAccessGuard;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P4Dtos;
import com.somnisense.advanced.web.RequestCorrelation;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestrates the P4 clinical workflow queue, transitions, clinical notes, and audit trail.
 * Keeps technical processing state completely separate from clinical approval and release.
 */
@Service
public class ClinicalWorkflowService {

    private final RecordingSessionRepository sessionRepository;
    private final SessionReviewerAssignmentRepository assignmentRepository;
    private final ClinicalReportRepository reportRepository;
    private final ClinicalReviewEventRepository eventRepository;
    private final PredictionRunRepository runRepository;
    private final ClinicalReportService reportService;
    private final WorkflowNotificationService notificationService;
    private final ModelRuntimeReadinessService runtimeReadinessService;
    private final IdentityLifecycleService identityLifecycleService;
    private final AuditService auditService;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public ClinicalWorkflowService(
            RecordingSessionRepository sessionRepository,
            SessionReviewerAssignmentRepository assignmentRepository,
            ClinicalReportRepository reportRepository,
            ClinicalReviewEventRepository eventRepository,
            PredictionRunRepository runRepository,
            ClinicalReportService reportService,
            WorkflowNotificationService notificationService,
            ModelRuntimeReadinessService runtimeReadinessService,
            IdentityLifecycleService identityLifecycleService,
            AuditService auditService,
            PlatformTransactionManager txManager
    ) {
        this.sessionRepository = sessionRepository;
        this.assignmentRepository = assignmentRepository;
        this.reportRepository = reportRepository;
        this.eventRepository = eventRepository;
        this.runRepository = runRepository;
        this.reportService = reportService;
        this.notificationService = notificationService;
        this.runtimeReadinessService = runtimeReadinessService;
        this.identityLifecycleService = identityLifecycleService;
        this.auditService = auditService;
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(txManager);
    }

    public List<P4Dtos.ClinicalReviewQueueItemResponse> listReviewQueue(
            DomainEnums.ClinicalWorkflowStatus statusFilter,
            Authentication auth
    ) {
        boolean isDoctor = SessionAccessGuard.hasRole(auth, "clinician_reviewer");
        boolean isStaff = SessionAccessGuard.hasRole(auth, "researcher_analyst");
        if (!isDoctor && !isStaff) {
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "CLINICAL_QUEUE_FORBIDDEN",
                    "Only authorized clinical staff or doctors may access the review queue."
            );
        }
        String subject = auth.getName();
        DomainEnums.ClinicalWorkflowStatus normalizedFilter = ClinicalWorkflowStateMachine.normalizeLegacy(statusFilter);
        List<P4Dtos.ClinicalReviewQueueItemResponse> items = readTx.execute(status -> {
            // Deterministic dual-role union: users holding both roles in the active tenant
            // see both their assigned clinician reviews and their own staff studies (deduplicated).
            Map<UUID, RecordingSessionEntity> combined = new LinkedHashMap<>();
            if (isDoctor) {
                for (RecordingSessionEntity s : sessionRepository.findAssignedSessions(subject)) {
                    combined.put(s.getSessionId(), s);
                }
            }
            if (isStaff) {
                for (RecordingSessionEntity s : sessionRepository.findAllByOwnerSubjectOrderByIngestedAtDesc(subject)) {
                    combined.put(s.getSessionId(), s);
                }
            }
            return combined.values().stream()
                    .sorted(Comparator.comparing(
                            RecordingSessionEntity::getIngestedAt,
                            Comparator.nullsLast(Comparator.reverseOrder())))
                    .filter(s -> normalizedFilter == null
                            || ClinicalWorkflowStateMachine.normalizeLegacy(s.getClinicalWorkflowStatus()) == normalizedFilter)
                    .map(this::toQueueItem)
                    .toList();
        });
        auditService.recordIndependent(auth, "CLINICAL_REVIEW_QUEUE_READ", "clinical:queue", DomainEnums.AuditOutcome.ALLOW);
        return items;
    }

    public P4Dtos.ClinicalStudyReviewDetailResponse getStudyReviewDetail(UUID sessionId, Authentication auth) {
        P4Dtos.ClinicalStudyReviewDetailResponse baseDetail = readTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findWithPatientBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            boolean isOwner = SessionAccessGuard.hasRole(auth, "researcher_analyst")
                    && session.getOwnerSubject().equals(auth.getName());
            boolean isAssignedDoctor = SessionAccessGuard.hasRole(auth, "clinician_reviewer")
                    && assignmentRepository.existsBySession_SessionIdAndReviewerSubject(sessionId, auth.getName());
            if (!isOwner && !isAssignedDoctor) {
                throw new ApiExceptions.ApiProblemException(HttpStatus.FORBIDDEN, "STUDY_ACCESS_DENIED", "Not authorized to review this study.");
            }
            List<P4Dtos.ClinicalReportResponse> reports = reportRepository
                    .findAllBySession_SessionIdOrderByVersionNumberDesc(sessionId)
                    .stream().map(reportService::toResponse).toList();
            List<P4Dtos.ClinicalReviewEventResponse> events = eventRepository
                    .findAllBySessionIdOrderByCreatedAtDesc(sessionId)
                    .stream().map(ClinicalWorkflowService::toEventResponse).toList();
            int runCount = runRepository.findAllBySession_SessionIdOrderByCreatedAtDesc(sessionId).size();

            return new P4Dtos.ClinicalStudyReviewDetailResponse(
                    session.getSessionId(),
                    session.getPatient().getPatientId(),
                    session.getPatient().getPatientPseudonym(),
                    session.getPatient().getCohortOrigin(),
                    session.getStudyTitle(),
                    session.getStudyType(),
                    session.getRecordingStartedAt(),
                    session.getRecordingEndedAt(),
                    session.getRecordingTimezone(),
                    session.getStudyNotes(),
                    session.getLifecycleStatus(),
                    session.getClinicalWorkflowStatus(),
                    session.getWorkflowVersion(),
                    session.getOwnerSubject(),
                    session.getClinicalAssignedDoctorSubject(),
                    session.getClinicalReviewSubmittedAt(),
                    session.getClinicalReviewSubmittedBy(),
                    session.getClinicalStatusUpdatedAt(),
                    session.getClinicalStatusUpdatedBy(),
                    ClinicalWorkflowStateMachine.allowedActions(session.getClinicalWorkflowStatus(), isOwner, isAssignedDoctor),
                    reports,
                    events,
                    runCount,
                    false,
                    ""
            );
        });
        // Probe FastAPI outside readTx so no JDBC connection is held during HTTP I/O.
        ModelRuntimeReadinessService.RuntimeReadinessResponse readiness = runtimeReadinessService.evaluateReadiness();
        boolean aiAvailable = readiness.executionAllowed();
        String aiNotice = aiAvailable
                ? "Active model runtime verified and available."
                : "AI runtime unavailable (" + readiness.status() + "). Clinical review may proceed manually without AI findings.";
        P4Dtos.ClinicalStudyReviewDetailResponse detail = new P4Dtos.ClinicalStudyReviewDetailResponse(
                baseDetail.sessionId(),
                baseDetail.patientId(),
                baseDetail.patientPseudonym(),
                baseDetail.cohortOrigin(),
                baseDetail.studyTitle(),
                baseDetail.studyType(),
                baseDetail.recordingStartedAt(),
                baseDetail.recordingEndedAt(),
                baseDetail.recordingTimezone(),
                baseDetail.studyNotes(),
                baseDetail.lifecycleStatus(),
                baseDetail.clinicalWorkflowStatus(),
                baseDetail.workflowVersion(),
                baseDetail.ownerSubject(),
                baseDetail.assignedDoctorSubject(),
                baseDetail.clinicalReviewSubmittedAt(),
                baseDetail.clinicalReviewSubmittedBy(),
                baseDetail.clinicalStatusUpdatedAt(),
                baseDetail.clinicalStatusUpdatedBy(),
                baseDetail.allowedNextActions(),
                baseDetail.reports(),
                baseDetail.events(),
                baseDetail.predictionRunCount(),
                aiAvailable,
                aiNotice
        );
        auditService.recordIndependent(auth, "CLINICAL_STUDY_REVIEW_READ", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        return detail;
    }

    public P4Dtos.ClinicalStudyReviewDetailResponse submitForDoctorReview(
            UUID sessionId,
            P4Dtos.SubmitForReviewRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireStaffOwner(sessionId, auth);

        // Resolve requested doctor before entering writeTx so deny-path REQUIRES_NEW auditing never deadlocks pool-size=1
        String requestedDoctor = readTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            return req.assignedDoctorSubject() != null && !req.assignedDoctorSubject().isBlank()
                    ? req.assignedDoctorSubject().trim()
                    : session.getClinicalAssignedDoctorSubject();
        });
        if (requestedDoctor == null || requestedDoctor.isBlank()) {
            throw new ApiExceptions.InvalidRequestException(
                    "ASSIGNED_DOCTOR_REQUIRED",
                    "An assigned doctor subject must be specified when submitting a study for review."
            );
        }
        String assignedDoctor = identityLifecycleService
                .requireEligibleReviewerInTenant(sessionId, tenantId, requestedDoctor, auth)
                .getOidcSubject();

        writeTx.executeWithoutResult(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canSubmitForReview(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Study cannot be submitted for doctor review from status " + session.getClinicalWorkflowStatus() + "."
                );
            }
            if (!assignmentRepository.existsBySession_SessionIdAndReviewerSubject(sessionId, assignedDoctor)) {
                assignmentRepository.save(new SessionReviewerAssignmentEntity(session, assignedDoctor));
            }
            DomainEnums.ClinicalWorkflowStatus prev = session.getClinicalWorkflowStatus();
            session.transitionClinicalWorkflow(
                    DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW, actor, assignedDoctor, true);
            sessionRepository.saveAndFlush(session);

            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, null,
                    DomainEnums.ClinicalReviewEventType.SUBMITTED_FOR_REVIEW,
                    prev.name(), DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW.name(),
                    req.note(), actor, "researcher_analyst", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            notificationService.emitIdempotent(
                    tenantId, null, assignedDoctor,
                    DomainEnums.NotificationRecipientRole.clinician_reviewer,
                    DomainEnums.WorkflowNotificationType.STUDY_SUBMITTED_FOR_REVIEW,
                    sessionId, null,
                    "Study submitted for doctor review",
                    "A sleep study is awaiting your clinical review.",
                    actor,
                    "submit:" + sessionId + ":v" + session.getWorkflowVersion(),
                    null
            );
            auditService.record(auth, "CLINICAL_SUBMIT_FOR_REVIEW", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        });
        return getStudyReviewDetail(sessionId, auth);
    }

    public P4Dtos.ClinicalStudyReviewDetailResponse startReview(
            UUID sessionId,
            P4Dtos.TransitionWorkflowRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireAssignedDoctor(sessionId, auth);

        writeTx.executeWithoutResult(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canStartReview(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Study must be AWAITING_DOCTOR_REVIEW to start review."
                );
            }
            DomainEnums.ClinicalWorkflowStatus prev = session.getClinicalWorkflowStatus();
            session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW, actor, actor, false);
            sessionRepository.saveAndFlush(session);

            // Advance active draft report (if any) to UNDER_REVIEW
            reportRepository.findFirstBySession_SessionIdAndCurrentVersionTrue(sessionId)
                    .filter(r -> r.getReportStatus() == DomainEnums.ClinicalReportStatus.DRAFT)
                    .ifPresent(r -> {
                        r.markUnderReview(actor);
                        reportRepository.save(r);
                    });

            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, null,
                    DomainEnums.ClinicalReviewEventType.REVIEW_STARTED,
                    prev.name(), DomainEnums.ClinicalWorkflowStatus.UNDER_REVIEW.name(),
                    req.note(), actor, "clinician_reviewer", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            auditService.record(auth, "CLINICAL_REVIEW_STARTED", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        });
        return getStudyReviewDetail(sessionId, auth);
    }

    public P4Dtos.ClinicalStudyReviewDetailResponse returnForCorrection(
            UUID sessionId,
            P4Dtos.TransitionWorkflowRequest req,
            Authentication auth
    ) {
        if (req.note() == null || req.note().isBlank()) {
            throw new ApiExceptions.InvalidRequestException(
                    "CORRECTION_NOTE_REQUIRED",
                    "A clinical note explaining the required correction is mandatory."
            );
        }
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireAssignedDoctor(sessionId, auth);

        writeTx.executeWithoutResult(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canReturnForCorrection(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Study must be UNDER_REVIEW to be returned for correction."
                );
            }
            DomainEnums.ClinicalWorkflowStatus prev = session.getClinicalWorkflowStatus();
            session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.RETURNED_FOR_CORRECTION, actor, actor, false);
            sessionRepository.saveAndFlush(session);

            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, null,
                    DomainEnums.ClinicalReviewEventType.RETURNED_FOR_CORRECTION,
                    prev.name(), DomainEnums.ClinicalWorkflowStatus.RETURNED_FOR_CORRECTION.name(),
                    req.note(), actor, "clinician_reviewer", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            notificationService.emitIdempotent(
                    tenantId, null, session.getOwnerSubject(),
                    DomainEnums.NotificationRecipientRole.researcher_analyst,
                    DomainEnums.WorkflowNotificationType.STUDY_RETURNED_FOR_CORRECTION,
                    sessionId, null,
                    "Study returned for correction",
                    "An assigned clinician returned this study for correction. Open the review log for details.",
                    actor,
                    "return-correction:" + sessionId + ":v" + session.getWorkflowVersion(),
                    null
            );
            auditService.record(auth, "CLINICAL_RETURNED_FOR_CORRECTION", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        });
        return getStudyReviewDetail(sessionId, auth);
    }

    public P4Dtos.ClinicalStudyReviewDetailResponse resubmitAfterCorrection(
            UUID sessionId,
            P4Dtos.TransitionWorkflowRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireStaffOwner(sessionId, auth);

        writeTx.executeWithoutResult(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canResubmit(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Only RETURNED_FOR_CORRECTION or REJECTED studies may be resubmitted."
                );
            }
            String assignedDoctor = session.getClinicalAssignedDoctorSubject();
            DomainEnums.ClinicalWorkflowStatus prev = session.getClinicalWorkflowStatus();

            // Explicitly record RESUBMITTED step, then transition back into AWAITING_DOCTOR_REVIEW queue
            session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.RESUBMITTED, actor, assignedDoctor, false);
            sessionRepository.saveAndFlush(session);
            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, null,
                    DomainEnums.ClinicalReviewEventType.RESUBMITTED,
                    prev.name(), DomainEnums.ClinicalWorkflowStatus.RESUBMITTED.name(),
                    req.note(), actor, "researcher_analyst", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));

            session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW, actor, assignedDoctor, true);
            sessionRepository.saveAndFlush(session);
            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, null,
                    DomainEnums.ClinicalReviewEventType.SUBMITTED_FOR_REVIEW,
                    DomainEnums.ClinicalWorkflowStatus.RESUBMITTED.name(),
                    DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW.name(),
                    "Re-entered doctor review queue after correction resubmission.",
                    actor, "researcher_analyst", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));

            if (assignedDoctor != null && !assignedDoctor.isBlank()) {
                notificationService.emitIdempotent(
                        tenantId, null, assignedDoctor,
                        DomainEnums.NotificationRecipientRole.clinician_reviewer,
                        DomainEnums.WorkflowNotificationType.STUDY_RESUBMITTED,
                        sessionId, null,
                        "Study resubmitted for review",
                        "A previously returned study has been corrected and resubmitted for your review.",
                        actor,
                        "resubmit:" + sessionId + ":v" + session.getWorkflowVersion(),
                        null
                );
            }
            auditService.record(auth, "CLINICAL_RESUBMITTED", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        });
        return getStudyReviewDetail(sessionId, auth);
    }

    public P4Dtos.ClinicalStudyReviewDetailResponse cancelReviewSubmission(
            UUID sessionId,
            P4Dtos.TransitionWorkflowRequest req,
            Authentication auth
    ) {
        if (req.note() == null || req.note().isBlank()) {
            throw new ApiExceptions.InvalidRequestException("CANCEL_REASON_REQUIRED", "A cancellation reason is required.");
        }
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireStaffOwner(sessionId, auth);

        writeTx.executeWithoutResult(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canCancel(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Only pending submissions awaiting doctor review may be cancelled."
                );
            }
            DomainEnums.ClinicalWorkflowStatus prev = session.getClinicalWorkflowStatus();
            String assignedDoctor = session.getClinicalAssignedDoctorSubject();
            session.transitionClinicalWorkflow(DomainEnums.ClinicalWorkflowStatus.CANCELLED, actor, assignedDoctor, false);
            sessionRepository.saveAndFlush(session);

            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, null,
                    DomainEnums.ClinicalReviewEventType.CANCELLED,
                    prev.name(), DomainEnums.ClinicalWorkflowStatus.CANCELLED.name(),
                    req.note(), actor, "researcher_analyst", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            if (assignedDoctor != null && !assignedDoctor.isBlank()) {
                notificationService.emitIdempotent(
                        tenantId, null, assignedDoctor,
                        DomainEnums.NotificationRecipientRole.clinician_reviewer,
                        DomainEnums.WorkflowNotificationType.STUDY_CANCELLED,
                        sessionId, null,
                        "Review submission cancelled",
                        "A pending study review submission was cancelled by study staff.",
                        actor,
                        "cancel-review:" + sessionId + ":v" + session.getWorkflowVersion(),
                        null
                );
            }
            auditService.record(auth, "CLINICAL_REVIEW_CANCELLED", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        });
        return getStudyReviewDetail(sessionId, auth);
    }

    public P4Dtos.ClinicalStudyReviewDetailResponse requestRevision(
            UUID sessionId,
            P4Dtos.RequestRevisionRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        boolean isDoctor = SessionAccessGuard.hasRole(auth, "clinician_reviewer");
        boolean isStaff = SessionAccessGuard.hasRole(auth, "researcher_analyst");
        String actor = auth.getName();

        writeTx.executeWithoutResult(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            boolean authorized = (isStaff && session.getOwnerSubject().equals(actor))
                    || (isDoctor && assignmentRepository.existsBySession_SessionIdAndReviewerSubject(sessionId, actor));
            if (!authorized) {
                throw new ApiExceptions.ApiProblemException(HttpStatus.FORBIDDEN, "STUDY_ACCESS_DENIED", "Not authorized to request revision.");
            }
            assertWorkflowVersion(session, req.expectedWorkflowVersion());
            if (!ClinicalWorkflowStateMachine.canRequestRevision(session.getClinicalWorkflowStatus())) {
                throw new ApiExceptions.ConflictException(
                        "INVALID_WORKFLOW_TRANSITION",
                        "Revisions can only be requested for APPROVED or RELEASED studies."
                );
            }
            DomainEnums.ClinicalWorkflowStatus prev = session.getClinicalWorkflowStatus();
            String assignedDoctor = session.getClinicalAssignedDoctorSubject();
            session.transitionClinicalWorkflow(
                    DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW, actor, assignedDoctor, true);
            sessionRepository.saveAndFlush(session);

            // Prior APPROVED/RELEASED report rows remain strictly immutable — a new version will be created during review.
            eventRepository.save(new ClinicalReviewEventEntity(
                    tenantId, sessionId, null,
                    DomainEnums.ClinicalReviewEventType.REVISION_REQUESTED,
                    prev.name(), DomainEnums.ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW.name(),
                    req.note(), actor, isDoctor ? "clinician_reviewer" : "researcher_analyst",
                    UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            if (isStaff && assignedDoctor != null && !assignedDoctor.isBlank()) {
                notificationService.emitIdempotent(
                        tenantId, null, assignedDoctor,
                        DomainEnums.NotificationRecipientRole.clinician_reviewer,
                        DomainEnums.WorkflowNotificationType.REVISION_REQUESTED,
                        sessionId, null,
                        "Clinical report revision requested",
                        "A new revision cycle was requested; prior approved/released report versions remain immutable.",
                        actor,
                        "revision-requested:" + sessionId + ":v" + session.getWorkflowVersion(),
                        null
                );
            } else if (isDoctor) {
                notificationService.emitIdempotent(
                        tenantId, null, session.getOwnerSubject(),
                        DomainEnums.NotificationRecipientRole.researcher_analyst,
                        DomainEnums.WorkflowNotificationType.REVISION_REQUESTED,
                        sessionId, null,
                        "Clinical report revision started",
                        "An assigned clinician started a revision cycle; prior report versions remain immutable.",
                        actor,
                        "revision-started:" + sessionId + ":v" + session.getWorkflowVersion(),
                        null
                );
            }
            auditService.record(auth, "CLINICAL_REVISION_REQUESTED", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
        });
        return getStudyReviewDetail(sessionId, auth);
    }

    public P4Dtos.ClinicalReviewEventResponse addClinicalNote(
            UUID sessionId,
            P4Dtos.AddClinicalNoteRequest req,
            Authentication auth
    ) {
        UUID tenantId = PatientConsentService.requireActiveTenantId();
        String actor = requireAssignedDoctor(sessionId, auth);

        return writeTx.execute(status -> {
            if (!sessionRepository.existsById(sessionId)) {
                throw new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found.");
            }
            if (req.reportId() != null && reportRepository.findByReportIdAndSession_SessionId(req.reportId(), sessionId).isEmpty()) {
                throw new ApiExceptions.ResourceNotFoundException("REPORT_NOT_FOUND", "Referenced report does not belong to this study.");
            }
            ClinicalReviewEventEntity saved = eventRepository.saveAndFlush(new ClinicalReviewEventEntity(
                    tenantId, sessionId, req.reportId(),
                    DomainEnums.ClinicalReviewEventType.CLINICAL_NOTE,
                    null, null, req.note(),
                    actor, "clinician_reviewer", UUID.fromString(RequestCorrelation.currentOrCreate())
            ));
            auditService.record(auth, "CLINICAL_NOTE_ADDED", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
            return toEventResponse(saved);
        });
    }

    private P4Dtos.ClinicalReviewQueueItemResponse toQueueItem(RecordingSessionEntity s) {
        List<ClinicalReportEntity> reports = reportRepository
                .findAllBySession_SessionIdOrderByVersionNumberDesc(s.getSessionId());
        Optional<ClinicalReportEntity> current = reports.stream().filter(ClinicalReportEntity::isCurrentVersion).findFirst();
        List<PredictionRunEntity> runs = runRepository.findAllBySession_SessionIdOrderByCreatedAtDesc(s.getSessionId());
        return new P4Dtos.ClinicalReviewQueueItemResponse(
                s.getSessionId(),
                s.getPatient().getPatientId(),
                s.getPatient().getPatientPseudonym(),
                s.getPatient().getCohortOrigin(),
                s.getStudyTitle(),
                s.getStudyType(),
                s.getLifecycleStatus(),
                s.getClinicalWorkflowStatus(),
                s.getWorkflowVersion(),
                s.getOwnerSubject(),
                s.getClinicalAssignedDoctorSubject(),
                s.getClinicalReviewSubmittedAt(),
                s.getClinicalStatusUpdatedAt(),
                reports.size(),
                current.map(ClinicalReportEntity::getReportStatus).orElse(null),
                current.map(ClinicalReportEntity::getVersionNumber).orElse(null),
                runs.size(),
                runs.isEmpty() ? null : runs.get(0).getJobStatus()
        );
    }

    private String requireStaffOwner(UUID sessionId, Authentication auth) {
        if (auth == null || !auth.isAuthenticated() || !SessionAccessGuard.hasRole(auth, "researcher_analyst")) {
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "STAFF_ROLE_REQUIRED",
                    "Only study staff owning this study may perform this workflow action."
            );
        }
        String subject = auth.getName();
        boolean owns = Boolean.TRUE.equals(readTx.execute(status ->
                sessionRepository.existsBySessionIdAndOwnerSubject(sessionId, subject)));
        if (!owns) {
            throw new ApiExceptions.ApiProblemException(
                    HttpStatus.FORBIDDEN,
                    "SESSION_OWNER_REQUIRED",
                    "Only the owning researcher/staff user may perform this action."
            );
        }
        return subject;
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

    private static void assertWorkflowVersion(RecordingSessionEntity session, Integer expected) {
        if (expected == null) {
            throw new ApiExceptions.InvalidRequestException(
                    "OPTIMISTIC_LOCK_REQUIRED",
                    "expectedWorkflowVersion is required for clinical workflow state transitions."
            );
        }
        if (session.getWorkflowVersion() != expected) {
            throw new ApiExceptions.ConflictException(
                    "CONCURRENT_WORKFLOW_CONFLICT",
                    "Study clinical workflow state changed concurrently. Refresh and retry."
            );
        }
    }

    private static P4Dtos.ClinicalReviewEventResponse toEventResponse(ClinicalReviewEventEntity e) {
        return new P4Dtos.ClinicalReviewEventResponse(
                e.getEventId(),
                e.getSessionId(),
                e.getReportId(),
                e.getEventType(),
                e.getFromStatus(),
                e.getToStatus(),
                e.getClinicalNote(),
                e.getActorSubject(),
                e.getActorRole(),
                e.getRequestId(),
                e.getCreatedAt()
        );
    }
}
