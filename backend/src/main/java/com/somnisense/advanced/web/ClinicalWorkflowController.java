package com.somnisense.advanced.web;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.service.ClinicalReportService;
import com.somnisense.advanced.service.ClinicalWorkflowService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * P4 Clinical Workflow, Doctor Review, and Versioned Clinical Reporting endpoints.
 * System administrators and patients are explicitly denied access.
 */
@RestController
@RequestMapping("/api/v1/clinical")
public class ClinicalWorkflowController {

    private final ClinicalWorkflowService workflowService;
    private final ClinicalReportService reportService;

    public ClinicalWorkflowController(
            ClinicalWorkflowService workflowService,
            ClinicalReportService reportService
    ) {
        this.workflowService = workflowService;
        this.reportService = reportService;
    }

    @GetMapping("/queue")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public List<P4Dtos.ClinicalReviewQueueItemResponse> listQueue(
            @RequestParam(required = false) DomainEnums.ClinicalWorkflowStatus status,
            Authentication authentication
    ) {
        return workflowService.listReviewQueue(status, authentication);
    }

    @GetMapping("/sessions/{sessionId}/review")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalStudyReviewDetailResponse getStudyReview(
            @PathVariable UUID sessionId,
            Authentication authentication
    ) {
        return workflowService.getStudyReviewDetail(sessionId, authentication);
    }

    @PostMapping("/sessions/{sessionId}/submit-for-review")
    @PreAuthorize("@sessionAccessGuard.canModifySession(#sessionId, authentication)")
    public P4Dtos.ClinicalStudyReviewDetailResponse submitForReview(
            @PathVariable UUID sessionId,
            @Valid @RequestBody P4Dtos.SubmitForReviewRequest request,
            Authentication authentication
    ) {
        return workflowService.submitForDoctorReview(sessionId, request, authentication);
    }

    @PostMapping("/sessions/{sessionId}/start-review")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalStudyReviewDetailResponse startReview(
            @PathVariable UUID sessionId,
            @Valid @RequestBody(required = false) P4Dtos.TransitionWorkflowRequest request,
            Authentication authentication
    ) {
        return workflowService.startReview(
                sessionId,
                request != null ? request : new P4Dtos.TransitionWorkflowRequest(null, null),
                authentication
        );
    }

    @PostMapping("/sessions/{sessionId}/return-for-correction")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalStudyReviewDetailResponse returnForCorrection(
            @PathVariable UUID sessionId,
            @Valid @RequestBody P4Dtos.TransitionWorkflowRequest request,
            Authentication authentication
    ) {
        return workflowService.returnForCorrection(sessionId, request, authentication);
    }

    @PostMapping("/sessions/{sessionId}/resubmit")
    @PreAuthorize("@sessionAccessGuard.canModifySession(#sessionId, authentication)")
    public P4Dtos.ClinicalStudyReviewDetailResponse resubmit(
            @PathVariable UUID sessionId,
            @Valid @RequestBody(required = false) P4Dtos.TransitionWorkflowRequest request,
            Authentication authentication
    ) {
        return workflowService.resubmitAfterCorrection(
                sessionId,
                request != null ? request : new P4Dtos.TransitionWorkflowRequest(null, null),
                authentication
        );
    }

    @PostMapping("/sessions/{sessionId}/cancel-review")
    @PreAuthorize("@sessionAccessGuard.canModifySession(#sessionId, authentication)")
    public P4Dtos.ClinicalStudyReviewDetailResponse cancelReview(
            @PathVariable UUID sessionId,
            @Valid @RequestBody P4Dtos.TransitionWorkflowRequest request,
            Authentication authentication
    ) {
        return workflowService.cancelReviewSubmission(sessionId, request, authentication);
    }

    @PostMapping("/sessions/{sessionId}/request-revision")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalStudyReviewDetailResponse requestRevision(
            @PathVariable UUID sessionId,
            @Valid @RequestBody P4Dtos.RequestRevisionRequest request,
            Authentication authentication
    ) {
        return workflowService.requestRevision(sessionId, request, authentication);
    }

    @PostMapping("/sessions/{sessionId}/notes")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalReviewEventResponse addNote(
            @PathVariable UUID sessionId,
            @Valid @RequestBody P4Dtos.AddClinicalNoteRequest request,
            Authentication authentication
    ) {
        return workflowService.addClinicalNote(sessionId, request, authentication);
    }

    @GetMapping("/sessions/{sessionId}/reports")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public List<P4Dtos.ClinicalReportResponse> listReports(
            @PathVariable UUID sessionId,
            Authentication authentication
    ) {
        return reportService.listReportsForSession(sessionId, authentication);
    }

    @PostMapping("/sessions/{sessionId}/reports")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalReportResponse createReport(
            @PathVariable UUID sessionId,
            @Valid @RequestBody P4Dtos.CreateClinicalReportRequest request,
            Authentication authentication
    ) {
        return reportService.createReportVersion(sessionId, request, authentication);
    }

    @PutMapping("/sessions/{sessionId}/reports/{reportId}")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalReportResponse updateReport(
            @PathVariable UUID sessionId,
            @PathVariable UUID reportId,
            @Valid @RequestBody P4Dtos.UpdateClinicalReportRequest request,
            Authentication authentication
    ) {
        return reportService.updateDraftReport(sessionId, reportId, request, authentication);
    }

    @PostMapping("/sessions/{sessionId}/reports/{reportId}/approve")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalReportResponse approveReport(
            @PathVariable UUID sessionId,
            @PathVariable UUID reportId,
            @Valid @RequestBody(required = false) P4Dtos.ApproveClinicalReportRequest request,
            Authentication authentication
    ) {
        return reportService.approveReport(
                sessionId,
                reportId,
                request != null ? request : new P4Dtos.ApproveClinicalReportRequest(null, null, null),
                authentication
        );
    }

    @PostMapping("/sessions/{sessionId}/reports/{reportId}/reject")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalReportResponse rejectReport(
            @PathVariable UUID sessionId,
            @PathVariable UUID reportId,
            @Valid @RequestBody P4Dtos.RejectClinicalReportRequest request,
            Authentication authentication
    ) {
        return reportService.rejectReport(sessionId, reportId, request, authentication);
    }

    @PostMapping("/sessions/{sessionId}/reports/{reportId}/release")
    @PreAuthorize("hasRole('clinician_reviewer') and @sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P4Dtos.ClinicalReportResponse releaseReport(
            @PathVariable UUID sessionId,
            @PathVariable UUID reportId,
            @Valid @RequestBody(required = false) P4Dtos.ReleaseClinicalReportRequest request,
            Authentication authentication
    ) {
        return reportService.releaseReportToPatient(
                sessionId,
                reportId,
                request != null ? request : new P4Dtos.ReleaseClinicalReportRequest(null, null),
                authentication
        );
    }

    @GetMapping("/sessions/{sessionId}/reports/{reportId}/pdf")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public ResponseEntity<InputStreamResource> downloadReportPdf(
            @PathVariable UUID sessionId,
            @PathVariable UUID reportId,
            Authentication authentication
    ) {
        ClinicalReportService.DownloadableReportPdf pdf =
                reportService.openAuthorizedPdfDownload(sessionId, reportId, authentication);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + pdf.sanitizedFilename() + "\"")
                .header("X-Content-SHA256", pdf.sha256Hex())
                .contentLength(pdf.byteSize())
                .contentType(MediaType.APPLICATION_PDF)
                .body(new InputStreamResource(pdf.stream()));
    }
}
