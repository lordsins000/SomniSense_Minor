package com.somnisense.advanced.web;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.service.PatientConsentService;
import com.somnisense.advanced.service.PatientRegistryService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/patients")
public class PatientController {

    private final PatientRegistryService patientRegistryService;
    private final PatientConsentService patientConsentService;

    public PatientController(
            PatientRegistryService patientRegistryService,
            PatientConsentService patientConsentService
    ) {
        this.patientRegistryService = patientRegistryService;
        this.patientConsentService = patientConsentService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public List<ApiDtos.PatientRecordResponse> listPatients(
            @RequestParam(required = false) DomainEnums.CohortOrigin cohortOrigin,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "100") int limit,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientRegistryService.listPatients(cohortOrigin, q, limit, authentication);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public ResponseEntity<ApiDtos.PatientRecordResponse> createPatient(
            @Valid @RequestBody ApiDtos.CreatePatientRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        ApiDtos.PatientRecordResponse created = patientRegistryService.createPatient(request, tenantId, authentication);
        return ResponseEntity
                .created(URI.create("/api/v1/patients/" + created.patientId()))
                .body(created);
    }

    @GetMapping("/{patientId}")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public ApiDtos.PatientRecordResponse getPatient(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientRegistryService.getPatient(patientId, authentication);
    }

    @PutMapping("/{patientId}")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public ApiDtos.PatientRecordResponse updatePatient(
            @PathVariable UUID patientId,
            @Valid @RequestBody ApiDtos.UpdatePatientRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientRegistryService.updatePatient(patientId, request, tenantId, authentication);
    }

    @GetMapping("/{patientId}/consent")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public ApiDtos.PatientConsentStatusResponse getPatientConsent(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        return patientConsentService.getConsentStatusForGovernance(patientId, authentication);
    }

    @PostMapping("/{patientId}/consent")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public ResponseEntity<ApiDtos.PatientConsentStatusResponse> recordPatientConsent(
            @PathVariable UUID patientId,
            @Valid @RequestBody ApiDtos.RecordPatientConsentRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication authentication
    ) {
        ApiDtos.PatientConsentStatusResponse updated =
                patientConsentService.recordConsentForGovernance(patientId, request, authentication);
        return ResponseEntity
                .created(URI.create("/api/v1/patients/" + patientId + "/consent"))
                .body(updated);
    }
}
