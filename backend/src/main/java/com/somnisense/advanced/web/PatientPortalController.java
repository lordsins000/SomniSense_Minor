package com.somnisense.advanced.web;

import com.somnisense.advanced.service.ClinicalReportService;
import com.somnisense.advanced.service.PatientConsentService;
import com.somnisense.advanced.service.PatientPortalSummaryService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/patient")
public class PatientPortalController {

    private final PatientConsentService patientConsentService;
    private final PatientPortalSummaryService patientPortalSummaryService;
    private final ClinicalReportService clinicalReportService;

    public PatientPortalController(
            PatientConsentService patientConsentService,
            PatientPortalSummaryService patientPortalSummaryService,
            ClinicalReportService clinicalReportService
    ) {
        this.patientConsentService = patientConsentService;
        this.patientPortalSummaryService = patientPortalSummaryService;
        this.clinicalReportService = clinicalReportService;
    }

    @GetMapping("/consent")
    @PreAuthorize("hasRole('patient')")
    public ApiDtos.PatientConsentStatusResponse getOwnConsent(
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientConsentService.getOwnConsentStatus(authentication);
    }

    @PostMapping("/consent/withdraw")
    @PreAuthorize("hasRole('patient')")
    public ApiDtos.PatientConsentStatusResponse withdrawOwnConsent(
            @Valid @RequestBody(required = false) ApiDtos.WithdrawPatientConsentRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientConsentService.withdrawOwnConsent(request, authentication);
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('patient')")
    public ApiDtos.PatientPortalSummaryResponse getOwnSummary(
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientPortalSummaryService.getOwnPortalSummary(authentication);
    }

    @GetMapping("/summary/sessions/{sessionId}")
    @PreAuthorize("hasRole('patient')")
    public ApiDtos.PatientSessionSummaryResponse getOwnSessionSummary(
            @PathVariable UUID sessionId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientPortalSummaryService.getOwnSessionSummary(sessionId, authentication);
    }

    @GetMapping("/reports")
    @PreAuthorize("hasRole('patient')")
    public List<P4Dtos.PatientReleasedReportResponse> listOwnReleasedReports(
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return clinicalReportService.listOwnReleasedReports(authentication);
    }

    @GetMapping("/reports/{reportId}")
    @PreAuthorize("hasRole('patient')")
    public P4Dtos.PatientReleasedReportResponse getOwnReleasedReport(
            @PathVariable UUID reportId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return clinicalReportService.getOwnReleasedReport(reportId, authentication);
    }

    @GetMapping("/reports/{reportId}/pdf")
    @PreAuthorize("hasRole('patient')")
    public ResponseEntity<InputStreamResource> downloadOwnReleasedReportPdf(
            @PathVariable UUID reportId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        ClinicalReportService.DownloadableReportPdf pdf =
                clinicalReportService.openOwnReleasedReportPdf(reportId, authentication);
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
