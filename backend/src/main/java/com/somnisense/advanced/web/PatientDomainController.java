package com.somnisense.advanced.web;

import com.somnisense.advanced.service.PatientDomainService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.RestController;

/**
 * M1 endpoints extending the patient & professional domains without duplicating existing
 * {@code PatientController} or {@code PatientPortalController} routes.
 */
@RestController
@RequestMapping("/api/v1")
public class PatientDomainController {

    private final PatientDomainService patientDomainService;

    public PatientDomainController(PatientDomainService patientDomainService) {
        this.patientDomainService = patientDomainService;
    }

    // ---- Duplicate detection & controlled manual merge (staff only; no system_admin) ----

    @PostMapping("/patients/duplicates/search")
    @PreAuthorize("hasRole('researcher_analyst')")
    public List<M1Dtos.DuplicateCandidateResponse> findDuplicates(
            @Valid @RequestBody M1Dtos.DuplicateSearchRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.findPotentialDuplicates(
                request.firstName(), request.lastName(), request.dateOfBirth(),
                request.hospitalMrn(), request.email(), auth
        );
    }

    @PostMapping("/patients/{patientId}/merge")
    @PreAuthorize("hasRole('researcher_analyst')")
    public M1Dtos.PatientProfileResponse markControlledMerge(
            @PathVariable UUID patientId,
            @Valid @RequestBody M1Dtos.ControlledMergeRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.markControlledMerge(patientId, request, auth);
    }

    // ---- Real-world patient profile ----

    @GetMapping("/patients/{patientId}/profile")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.PatientProfileResponse getProfile(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.getProfile(patientId, auth);
    }

    @PutMapping("/patients/{patientId}/profile")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.PatientProfileResponse upsertProfile(
            @PathVariable UUID patientId,
            @Valid @RequestBody M1Dtos.UpsertPatientProfileRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.upsertProfile(patientId, request, auth);
    }

    // ---- Contact details ----

    @GetMapping("/patients/{patientId}/contacts")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.PatientContactResponse getContact(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.getContact(patientId, auth);
    }

    @PutMapping("/patients/{patientId}/contacts")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.PatientContactResponse upsertContact(
            @PathVariable UUID patientId,
            @Valid @RequestBody M1Dtos.UpsertPatientContactRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.upsertContact(patientId, request, auth);
    }

    // ---- Structured medications ----

    @GetMapping("/patients/{patientId}/medications")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public List<M1Dtos.MedicationResponse> listMedications(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.listMedications(patientId, auth);
    }

    @PostMapping("/patients/{patientId}/medications")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public ResponseEntity<M1Dtos.MedicationResponse> addMedication(
            @PathVariable UUID patientId,
            @Valid @RequestBody M1Dtos.MedicationRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(patientDomainService.addMedication(patientId, request, auth));
    }

    @PutMapping("/patients/{patientId}/medications/{medicationId}")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.MedicationResponse updateMedication(
            @PathVariable UUID patientId,
            @PathVariable UUID medicationId,
            @Valid @RequestBody M1Dtos.MedicationRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.updateMedication(patientId, medicationId, request, auth);
    }

    // ---- Structured allergies ----

    @GetMapping("/patients/{patientId}/allergies")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public List<M1Dtos.AllergyResponse> listAllergies(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.listAllergies(patientId, auth);
    }

    @PostMapping("/patients/{patientId}/allergies")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public ResponseEntity<M1Dtos.AllergyResponse> addAllergy(
            @PathVariable UUID patientId,
            @Valid @RequestBody M1Dtos.AllergyRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(patientDomainService.addAllergy(patientId, request, auth));
    }

    @PutMapping("/patients/{patientId}/allergies/{allergyId}")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.AllergyResponse updateAllergy(
            @PathVariable UUID patientId,
            @PathVariable UUID allergyId,
            @Valid @RequestBody M1Dtos.AllergyRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.updateAllergy(patientId, allergyId, request, auth);
    }

    // ---- Medical & sleep clinical context ----

    @GetMapping("/patients/{patientId}/clinical-context")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.PatientClinicalContextResponse getClinicalContext(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.getClinicalContext(patientId, auth);
    }

    @PutMapping("/patients/{patientId}/clinical-context")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public M1Dtos.PatientClinicalContextResponse upsertClinicalContext(
            @PathVariable UUID patientId,
            @Valid @RequestBody M1Dtos.UpsertPatientClinicalContextRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.upsertClinicalContext(patientId, request, auth);
    }

    // ---- Patient self-service permitted profile & contact (derived from authenticated link) ----

    @GetMapping("/patient/profile")
    @PreAuthorize("hasRole('patient')")
    public M1Dtos.PatientProfileResponse getOwnProfile(Authentication auth) {
        return patientDomainService.getOwnPortalProfile(auth);
    }

    @GetMapping("/patient/contacts")
    @PreAuthorize("hasRole('patient')")
    public M1Dtos.PatientContactResponse getOwnContact(Authentication auth) {
        return patientDomainService.getOwnPortalContact(auth);
    }

    // ---- Professional profiles (self metadata; verification strictly system_admin) ----

    @GetMapping("/professionals/me")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','ml_operator','system_admin')")
    public M1Dtos.ProfessionalProfileResponse getOwnProfessionalProfile(Authentication auth) {
        return patientDomainService.getOwnProfessionalProfile(auth);
    }

    @PutMapping("/professionals/me")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','ml_operator','system_admin')")
    public M1Dtos.ProfessionalProfileResponse upsertOwnProfessionalProfile(
            @Valid @RequestBody M1Dtos.UpsertProfessionalProfileRequest request,
            Authentication auth
    ) {
        return patientDomainService.upsertOwnProfessionalProfile(request, auth);
    }

    @PutMapping("/admin/professionals/{userId}/verify")
    @PreAuthorize("hasRole('system_admin')")
    public M1Dtos.ProfessionalProfileResponse verifyProfessionalCredential(
            @PathVariable UUID userId,
            @Valid @RequestBody M1Dtos.VerifyProfessionalCredentialRequest request,
            Authentication auth
    ) {
        return patientDomainService.verifyProfessionalCredential(userId, request, auth);
    }

    // ---- Care-team assignments ----

    @GetMapping("/patients/{patientId}/care-assignments")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer')")
    public List<M1Dtos.CareAssignmentResponse> listCareAssignments(
            @PathVariable UUID patientId,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.listCareAssignments(patientId, auth);
    }

    @PostMapping("/patients/{patientId}/care-assignments")
    @PreAuthorize("hasRole('researcher_analyst')")
    public ResponseEntity<M1Dtos.CareAssignmentResponse> createCareAssignment(
            @PathVariable UUID patientId,
            @Valid @RequestBody M1Dtos.CreateCareAssignmentRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(patientDomainService.createCareAssignment(patientId, request, auth));
    }

    @PostMapping("/patients/{patientId}/care-assignments/{assignmentId}/end")
    @PreAuthorize("hasRole('researcher_analyst')")
    public M1Dtos.CareAssignmentResponse endCareAssignment(
            @PathVariable UUID patientId,
            @PathVariable UUID assignmentId,
            @Valid @RequestBody(required = false) M1Dtos.EndCareAssignmentRequest request,
            @RequestHeader(value = "X-Tenant-ID", required = false) UUID tenantId,
            Authentication auth
    ) {
        return patientDomainService.endCareAssignment(patientId, assignmentId, request, auth);
    }
}
