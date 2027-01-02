package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientAllergyEntity;
import com.somnisense.advanced.domain.PatientCareAssignmentEntity;
import com.somnisense.advanced.domain.PatientClinicalContextEntity;
import com.somnisense.advanced.domain.PatientContactEntity;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.PatientMedicationEntity;
import com.somnisense.advanced.domain.PatientProfileEntity;
import com.somnisense.advanced.domain.PatientUserLinkEntity;
import com.somnisense.advanced.domain.ProfessionalProfileEntity;
import com.somnisense.advanced.repository.PatientAllergyRepository;
import com.somnisense.advanced.repository.PatientCareAssignmentRepository;
import com.somnisense.advanced.repository.PatientClinicalContextRepository;
import com.somnisense.advanced.repository.PatientContactRepository;
import com.somnisense.advanced.repository.PatientMedicationRepository;
import com.somnisense.advanced.repository.PatientProfileRepository;
import com.somnisense.advanced.repository.PatientRepository;
import com.somnisense.advanced.repository.PatientUserLinkRepository;
import com.somnisense.advanced.repository.ProfessionalProfileRepository;
import com.somnisense.advanced.repository.TenantMembershipRepository;
import com.somnisense.advanced.repository.TenantPatientLinkRepository;
import com.somnisense.advanced.repository.TenantRepository;
import com.somnisense.advanced.repository.UserRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.M1Dtos;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * M1 domain service for real-world patient identity, contact, structured medications/allergies,
 * clinical/sleep context, professional profiles, care-team assignments, duplicate detection,
 * and controlled manual record merge.
 *
 * Preserves the pseudonymous {@code patients} registry separately. Never logs raw PHI values.
 */
@Service
public class PatientDomainService {

    private final PatientRepository patientRepository;
    private final PatientProfileRepository profileRepository;
    private final PatientContactRepository contactRepository;
    private final PatientMedicationRepository medicationRepository;
    private final PatientAllergyRepository allergyRepository;
    private final PatientClinicalContextRepository clinicalContextRepository;
    private final ProfessionalProfileRepository professionalProfileRepository;
    private final PatientCareAssignmentRepository careAssignmentRepository;
    private final PatientUserLinkRepository patientUserLinkRepository;
    private final UserRepository userRepository;
    private final TenantMembershipRepository membershipRepository;
    private final TenantPatientLinkRepository tenantPatientLinkRepository;
    private final AuditService auditService;
    private volatile TenantRepository tenantRepository;

    @Autowired(required = false)
    public void setTenantRepository(TenantRepository tenantRepository) {
        this.tenantRepository = tenantRepository;
    }

    public PatientDomainService(
            PatientRepository patientRepository,
            PatientProfileRepository profileRepository,
            PatientContactRepository contactRepository,
            PatientMedicationRepository medicationRepository,
            PatientAllergyRepository allergyRepository,
            PatientClinicalContextRepository clinicalContextRepository,
            ProfessionalProfileRepository professionalProfileRepository,
            PatientCareAssignmentRepository careAssignmentRepository,
            PatientUserLinkRepository patientUserLinkRepository,
            UserRepository userRepository,
            AuditService auditService
    ) {
        this(patientRepository, profileRepository, contactRepository, medicationRepository,
                allergyRepository, clinicalContextRepository, professionalProfileRepository,
                careAssignmentRepository, patientUserLinkRepository, userRepository,
                null, null, auditService);
    }

    @Autowired
    public PatientDomainService(
            PatientRepository patientRepository,
            PatientProfileRepository profileRepository,
            PatientContactRepository contactRepository,
            PatientMedicationRepository medicationRepository,
            PatientAllergyRepository allergyRepository,
            PatientClinicalContextRepository clinicalContextRepository,
            ProfessionalProfileRepository professionalProfileRepository,
            PatientCareAssignmentRepository careAssignmentRepository,
            PatientUserLinkRepository patientUserLinkRepository,
            UserRepository userRepository,
            TenantMembershipRepository membershipRepository,
            TenantPatientLinkRepository tenantPatientLinkRepository,
            AuditService auditService
    ) {
        this.patientRepository = patientRepository;
        this.profileRepository = profileRepository;
        this.contactRepository = contactRepository;
        this.medicationRepository = medicationRepository;
        this.allergyRepository = allergyRepository;
        this.clinicalContextRepository = clinicalContextRepository;
        this.professionalProfileRepository = professionalProfileRepository;
        this.careAssignmentRepository = careAssignmentRepository;
        this.patientUserLinkRepository = patientUserLinkRepository;
        this.userRepository = userRepository;
        this.membershipRepository = membershipRepository;
        this.tenantPatientLinkRepository = tenantPatientLinkRepository;
        this.auditService = auditService;
    }

    // ---- Patient Profile ----

    @Transactional
    public M1Dtos.PatientProfileResponse getProfile(UUID patientId, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        requirePatientInTenant(patientId, tenantId);
        PatientProfileEntity profile = profileRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PATIENT_PROFILE_NOT_FOUND", "Patient profile has not been recorded yet."));
        auditService.record(auth, "PATIENT_PROFILE_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toProfileDto(profile);
    }

    @Transactional
    public M1Dtos.PatientProfileResponse upsertProfile(
            UUID patientId,
            M1Dtos.UpsertPatientProfileRequest request,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);

        if (request.dateOfBirth() != null && request.dateOfBirth().isAfter(LocalDate.now())) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_DATE_OF_BIRTH", "Date of birth cannot be in the future.");
        }

        if (request.hospitalMrn() != null && !request.hospitalMrn().isBlank()) {
            profileRepository.findByTenantIdAndMrnIgnoreCase(tenantId, request.hospitalMrn())
                    .filter(existing -> !existing.getPatientId().equals(patientId))
                    .ifPresent(conflict -> {
                        throw new ApiExceptions.ConflictException(
                                "DUPLICATE_HOSPITAL_MRN",
                                "Another patient in this tenant already uses the supplied hospital MRN."
                        );
                    });
        }

        PatientProfileEntity entity = profileRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseGet(() -> new PatientProfileEntity(patientId, tenantId, request.firstName(), request.lastName(), actor));
        entity.updateProfile(
                request.hospitalMrn(),
                request.firstName(),
                request.middleName(),
                request.lastName(),
                request.dateOfBirth(),
                request.sex(),
                request.gender(),
                request.bloodGroup(),
                request.preferredLanguage(),
                request.recordStatus(),
                actor
        );
        try {
            PatientProfileEntity saved = profileRepository.saveAndFlush(entity);
            auditService.record(auth, "PATIENT_PROFILE_UPDATE", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
            return toProfileDto(saved);
        } catch (DataIntegrityViolationException ex) {
            if (isConstraintViolation(ex, "23505", "uq_patient_profiles_tenant_mrn")) {
                throw new ApiExceptions.ConflictException(
                        "DUPLICATE_HOSPITAL_MRN",
                        "Another patient in this tenant already uses the supplied hospital MRN."
                );
            }
            throw ex;
        }
    }

    // ---- Patient Contact ----

    @Transactional
    public M1Dtos.PatientContactResponse getContact(UUID patientId, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        requirePatientInTenant(patientId, tenantId);
        PatientContactEntity contact = contactRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PATIENT_CONTACT_NOT_FOUND", "Patient contact details have not been recorded yet."));
        auditService.record(auth, "PATIENT_CONTACT_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toContactDto(contact);
    }

    @Transactional
    public M1Dtos.PatientContactResponse upsertContact(
            UUID patientId,
            M1Dtos.UpsertPatientContactRequest request,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        PatientContactEntity entity = contactRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseGet(() -> new PatientContactEntity(patientId, tenantId, actor));
        entity.updateContact(
                request.primaryPhone(),
                request.secondaryPhone(),
                request.email(),
                request.addressLine(),
                request.city(),
                request.stateRegion(),
                request.postalCode(),
                request.country(),
                request.emergencyContactName(),
                request.emergencyContactRelationship(),
                request.emergencyContactPhone(),
                actor
        );
        PatientContactEntity saved = contactRepository.saveAndFlush(entity);
        auditService.record(auth, "PATIENT_CONTACT_UPDATE", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toContactDto(saved);
    }

    // ---- Structured Medications ----

    @Transactional
    public List<M1Dtos.MedicationResponse> listMedications(UUID patientId, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        requirePatientInTenant(patientId, tenantId);
        auditService.record(auth, "PATIENT_MEDICATIONS_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return medicationRepository.findAllByTenantIdAndPatientIdOrderByRecordedAtDesc(tenantId, patientId)
                .stream().map(PatientDomainService::toMedicationDto).toList();
    }

    @Transactional
    public M1Dtos.MedicationResponse addMedication(UUID patientId, M1Dtos.MedicationRequest req, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        PatientMedicationEntity saved = medicationRepository.saveAndFlush(new PatientMedicationEntity(
                patientId, tenantId, req.medicationName(), req.dosage(), req.frequency(),
                req.status(), req.source(), req.notes(), actor
        ));
        auditService.record(auth, "PATIENT_MEDICATION_ADD", "patient:" + patientId + ":med:" + saved.getMedicationId(), DomainEnums.AuditOutcome.ALLOW);
        return toMedicationDto(saved);
    }

    @Transactional
    public M1Dtos.MedicationResponse updateMedication(
            UUID patientId,
            UUID medicationId,
            M1Dtos.MedicationRequest req,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        PatientMedicationEntity entity = medicationRepository
                .findByMedicationIdAndPatientIdAndTenantId(medicationId, patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("MEDICATION_NOT_FOUND", "Medication record not found."));
        entity.update(req.medicationName(), req.dosage(), req.frequency(), req.status(), req.source(), req.notes(), actor);
        PatientMedicationEntity saved = medicationRepository.saveAndFlush(entity);
        auditService.record(auth, "PATIENT_MEDICATION_UPDATE", "patient:" + patientId + ":med:" + medicationId, DomainEnums.AuditOutcome.ALLOW);
        return toMedicationDto(saved);
    }

    // ---- Structured Allergies ----

    @Transactional
    public List<M1Dtos.AllergyResponse> listAllergies(UUID patientId, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        requirePatientInTenant(patientId, tenantId);
        auditService.record(auth, "PATIENT_ALLERGIES_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return allergyRepository.findAllByTenantIdAndPatientIdOrderByRecordedAtDesc(tenantId, patientId)
                .stream().map(PatientDomainService::toAllergyDto).toList();
    }

    @Transactional
    public M1Dtos.AllergyResponse addAllergy(UUID patientId, M1Dtos.AllergyRequest req, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        PatientAllergyEntity saved = allergyRepository.saveAndFlush(new PatientAllergyEntity(
                patientId, tenantId, req.substance(), req.reaction(), req.severity(),
                req.verificationStatus(), req.source(), req.notes(), actor
        ));
        auditService.record(auth, "PATIENT_ALLERGY_ADD", "patient:" + patientId + ":allergy:" + saved.getAllergyId(), DomainEnums.AuditOutcome.ALLOW);
        return toAllergyDto(saved);
    }

    @Transactional
    public M1Dtos.AllergyResponse updateAllergy(
            UUID patientId,
            UUID allergyId,
            M1Dtos.AllergyRequest req,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        PatientAllergyEntity entity = allergyRepository
                .findByAllergyIdAndPatientIdAndTenantId(allergyId, patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("ALLERGY_NOT_FOUND", "Allergy record not found."));
        entity.update(req.substance(), req.reaction(), req.severity(), req.verificationStatus(), req.source(), req.notes(), actor);
        PatientAllergyEntity saved = allergyRepository.saveAndFlush(entity);
        auditService.record(auth, "PATIENT_ALLERGY_UPDATE", "patient:" + patientId + ":allergy:" + allergyId, DomainEnums.AuditOutcome.ALLOW);
        return toAllergyDto(saved);
    }

    // ---- Clinical & Sleep Context ----

    @Transactional
    public M1Dtos.PatientClinicalContextResponse getClinicalContext(UUID patientId, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        requirePatientInTenant(patientId, tenantId);
        PatientClinicalContextEntity entity = clinicalContextRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "CLINICAL_CONTEXT_NOT_FOUND", "Patient clinical and sleep context has not been recorded yet."));
        auditService.record(auth, "PATIENT_CLINICAL_CONTEXT_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toClinicalContextDto(entity);
    }

    @Transactional
    public M1Dtos.PatientClinicalContextResponse upsertClinicalContext(
            UUID patientId,
            M1Dtos.UpsertPatientClinicalContextRequest req,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        PatientClinicalContextEntity entity = clinicalContextRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseGet(() -> new PatientClinicalContextEntity(patientId, tenantId, actor));
        entity.update(
                req.existingConditions(),
                req.previousDiagnoses(),
                req.previousSurgeries(),
                req.cardiovascularHistory(),
                req.respiratoryHistory(),
                req.diabetesHistory(),
                req.familyHistory(),
                req.smokingHistory(),
                req.alcoholUseHistory(),
                req.reasonForStudy(),
                req.mainSleepComplaints(),
                req.snoringHistory(),
                req.breathingInterruptions(),
                req.daytimeSleepiness(),
                req.previousOsaDiagnosis(),
                req.previousSleepStudies(),
                req.typicalSleepDurationMinutes(),
                req.usualSleepSchedule(),
                req.cpapBipapUse(),
                req.sleepMedicationNotes(),
                req.referringClinicianNotes(),
                req.clinicianNotes(),
                actor
        );
        PatientClinicalContextEntity saved = clinicalContextRepository.saveAndFlush(entity);
        auditService.record(auth, "PATIENT_CLINICAL_CONTEXT_UPDATE", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toClinicalContextDto(saved);
    }

    // ---- Duplicate Detection & Controlled Manual Merge (NEVER auto-merges) ----

    @Transactional
    public List<M1Dtos.DuplicateCandidateResponse> findPotentialDuplicates(
            String firstName,
            String lastName,
            LocalDate dateOfBirth,
            String hospitalMrn,
            String email,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        Map<UUID, List<String>> signals = new LinkedHashMap<>();
        Map<UUID, PatientProfileEntity> profiles = new LinkedHashMap<>();

        if (hospitalMrn != null && !hospitalMrn.isBlank()) {
            profileRepository.findByTenantIdAndMrnIgnoreCase(tenantId, hospitalMrn).ifPresent(p -> {
                profiles.put(p.getPatientId(), p);
                signals.computeIfAbsent(p.getPatientId(), k -> new ArrayList<>()).add("EXACT_MRN");
            });
        }
        if (firstName != null && !firstName.isBlank() && lastName != null && !lastName.isBlank()) {
            for (PatientProfileEntity p : profileRepository.findPotentialDuplicates(
                    tenantId, firstName.trim(), lastName.trim(), dateOfBirth)) {
                profiles.put(p.getPatientId(), p);
                List<String> s = signals.computeIfAbsent(p.getPatientId(), k -> new ArrayList<>());
                s.add(dateOfBirth != null ? "NAME_AND_DOB" : "NAME");
            }
        }
        if (email != null && !email.isBlank()) {
            for (PatientContactEntity c : contactRepository.findAllByTenantIdAndEmailIgnoreCase(tenantId, email)) {
                profileRepository.findByPatientIdAndTenantId(c.getPatientId(), tenantId).ifPresent(p -> {
                    profiles.put(p.getPatientId(), p);
                    signals.computeIfAbsent(p.getPatientId(), k -> new ArrayList<>()).add("MATCHING_EMAIL");
                });
            }
        }

        auditService.record(auth, "PATIENT_DUPLICATE_CHECK", "tenant:" + tenantId, DomainEnums.AuditOutcome.ALLOW);
        return profiles.values().stream()
                .map(p -> new M1Dtos.DuplicateCandidateResponse(
                        p.getPatientId(),
                        p.getHospitalMrn(),
                        p.getFirstName(),
                        p.getLastName(),
                        p.getDateOfBirth(),
                        p.getRecordStatus(),
                        signals.getOrDefault(p.getPatientId(), List.of())
                ))
                .toList();
    }

    @Transactional
    public M1Dtos.PatientProfileResponse markControlledMerge(
            UUID sourcePatientId,
            M1Dtos.ControlledMergeRequest req,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        if (sourcePatientId.equals(req.targetPatientId())) {
            throw new ApiExceptions.InvalidRequestException("SELF_MERGE_FORBIDDEN", "A patient record cannot be merged into itself.");
        }
        requirePatientInTenant(sourcePatientId, tenantId);
        requirePatientInTenant(req.targetPatientId(), tenantId);
        PatientProfileEntity source = profileRepository.findByPatientIdAndTenantId(sourcePatientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("PATIENT_PROFILE_NOT_FOUND", "Source patient profile not found."));
        if (source.getMergedIntoPatientId() != null) {
            throw new ApiExceptions.ConflictException("SOURCE_ALREADY_MERGED", "Source patient profile has already been merged.");
        }
        PatientProfileEntity target = profileRepository.findByPatientIdAndTenantId(req.targetPatientId(), tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("TARGET_PATIENT_PROFILE_NOT_FOUND", "Target patient profile not found."));
        if (target.getRecordStatus() == DomainEnums.PatientRecordStatus.ARCHIVED
                || sourcePatientId.equals(target.getMergedIntoPatientId())) {
            throw new ApiExceptions.ConflictException("INVALID_MERGE_TARGET", "Target patient profile cannot be archived or part of a merge cycle.");
        }
        source.markMergedInto(req.targetPatientId(), req.reason(), actor);
        PatientProfileEntity saved = profileRepository.saveAndFlush(source);
        auditService.record(
                auth,
                "PATIENT_RECORD_CONTROLLED_MERGE",
                "patient:" + sourcePatientId + "->patient:" + req.targetPatientId(),
                DomainEnums.AuditOutcome.ALLOW
        );
        return toProfileDto(saved);
    }

    // ---- Patient Self-Service Read (derived strictly from active patient_user_links) ----

    @Transactional
    public M1Dtos.PatientProfileResponse getOwnPortalProfile(Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        UUID userId = requireCurrentUserId();
        PatientUserLinkEntity link = patientUserLinkRepository
                .findByUser_UserIdAndLinkStatus(userId, DomainEnums.LinkStatus.ACTIVE)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PATIENT_PORTAL_LINK_NOT_FOUND", "No active patient portal link exists for this account."));
        UUID patientId = link.getPatient().getPatientId();
        PatientProfileEntity profile = profileRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PATIENT_PROFILE_NOT_FOUND", "Patient profile has not been recorded yet."));
        auditService.record(auth, "PATIENT_PORTAL_PROFILE_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toProfileDto(profile);
    }

    @Transactional
    public M1Dtos.PatientContactResponse getOwnPortalContact(Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        UUID userId = requireCurrentUserId();
        PatientUserLinkEntity link = patientUserLinkRepository
                .findByUser_UserIdAndLinkStatus(userId, DomainEnums.LinkStatus.ACTIVE)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PATIENT_PORTAL_LINK_NOT_FOUND", "No active patient portal link exists for this account."));
        UUID patientId = link.getPatient().getPatientId();
        PatientContactEntity contact = contactRepository.findByPatientIdAndTenantId(patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PATIENT_CONTACT_NOT_FOUND", "Patient contact details have not been recorded yet."));
        auditService.record(auth, "PATIENT_PORTAL_CONTACT_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toContactDto(contact);
    }

    // ---- Professional Profiles (NEVER auto-verified) ----

    @Transactional
    public M1Dtos.ProfessionalProfileResponse getOwnProfessionalProfile(Authentication auth) {
        UUID userId = requireCurrentUserId();
        ProfessionalProfileEntity entity = professionalProfileRepository.findById(userId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PROFESSIONAL_PROFILE_NOT_FOUND", "Professional profile has not been created yet."));
        return toProfessionalDto(entity);
    }

    @Transactional
    public M1Dtos.ProfessionalProfileResponse upsertOwnProfessionalProfile(
            M1Dtos.UpsertProfessionalProfileRequest req,
            Authentication auth
    ) {
        UUID userId = requireCurrentUserId();
        String actor = requireActorSubject();
        String rawCtxTenant = DbContextHolder.getOrEmpty().tenantId();
        UUID primaryTenant = req.primaryTenantId() != null
                ? req.primaryTenantId()
                : ((rawCtxTenant == null || rawCtxTenant.isBlank()) ? null : UUID.fromString(rawCtxTenant.trim()));
        boolean isSystemAdmin = DbContextHolder.getOrEmpty().hasRole("ROLE_system_admin");
        if (primaryTenant != null && tenantRepository != null && isSystemAdmin && !tenantRepository.existsById(primaryTenant)) {
            throw new ApiExceptions.ResourceNotFoundException(
                    "TENANT_NOT_FOUND",
                    "Supplied primary tenant does not exist."
            );
        }
        if (primaryTenant != null && membershipRepository != null && !isSystemAdmin) {
            boolean hasActiveMembership = membershipRepository.findAllByUser_UserIdOrderByCreatedAtAsc(userId).stream()
                    .anyMatch(m -> primaryTenant.equals(m.getTenant().getTenantId())
                            && m.getMembershipStatus() == DomainEnums.MembershipStatus.ACTIVE
                            && m.getTenant().getTenantStatus() == DomainEnums.TenantStatus.ACTIVE);
            if (!hasActiveMembership) {
                throw new ApiExceptions.ConflictException(
                        "TENANT_MEMBERSHIP_REQUIRED",
                        "Primary tenant must correspond to an ACTIVE tenant membership."
                );
            }
        }
        ProfessionalProfileEntity entity = professionalProfileRepository.findById(userId)
                .orElseGet(() -> new ProfessionalProfileEntity(userId, primaryTenant, req.displayName(), actor));
        entity.updateMetadata(
                primaryTenant,
                req.displayName(),
                req.designation(),
                req.department(),
                req.specialty(),
                req.registrationIdentifier(),
                actor
        );
        ProfessionalProfileEntity saved;
        try {
            saved = professionalProfileRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException ex) {
            if (isConstraintViolation(ex, "23503", "primary_tenant")) {
                throw new ApiExceptions.ResourceNotFoundException(
                        "TENANT_NOT_FOUND",
                        "Supplied primary tenant does not exist."
                );
            }
            throw ex;
        }
        auditService.record(auth, "PROFESSIONAL_PROFILE_UPDATE", "user:" + userId, DomainEnums.AuditOutcome.ALLOW);
        return toProfessionalDto(saved);
    }

    @Transactional
    public M1Dtos.ProfessionalProfileResponse verifyProfessionalCredential(
            UUID targetUserId,
            M1Dtos.VerifyProfessionalCredentialRequest req,
            Authentication auth
    ) {
        String actor = requireActorSubject();
        if (targetUserId.equals(requireCurrentUserId())) {
            throw new ApiExceptions.ConflictException(
                    "SELF_CREDENTIAL_VERIFICATION_FORBIDDEN",
                    "Users cannot verify their own professional credentials.");
        }
        ProfessionalProfileEntity entity = professionalProfileRepository.findById(targetUserId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException(
                        "PROFESSIONAL_PROFILE_NOT_FOUND", "Professional profile not found."));
        entity.updateCredentialVerification(req.status(), actor, req.notes());
        ProfessionalProfileEntity saved = professionalProfileRepository.saveAndFlush(entity);
        auditService.record(auth, "PROFESSIONAL_CREDENTIAL_VERIFICATION", "user:" + targetUserId, DomainEnums.AuditOutcome.ALLOW);
        return toProfessionalDto(saved);
    }

    // ---- Care-Team Assignments ----

    @Transactional
    public List<M1Dtos.CareAssignmentResponse> listCareAssignments(UUID patientId, Authentication auth) {
        UUID tenantId = requireActiveTenantId();
        requirePatientInTenant(patientId, tenantId);
        return careAssignmentRepository.findAllByTenantIdAndPatientIdOrderByAssignedAtDesc(tenantId, patientId)
                .stream().map(PatientDomainService::toCareAssignmentDto).toList();
    }

    @Transactional
    public M1Dtos.CareAssignmentResponse createCareAssignment(
            UUID patientId,
            M1Dtos.CreateCareAssignmentRequest req,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        Boolean eligible = userRepository.isClinicianEligibleInTenant(tenantId, req.clinicianUserId());
        if (!Boolean.TRUE.equals(eligible)) {
            throw new ApiExceptions.ConflictException(
                    "CLINICIAN_NOT_ELIGIBLE",
                    "Assigned user must be ACTIVE with an ACTIVE clinician_reviewer membership in this tenant."
            );
        }
        if (careAssignmentRepository.existsByTenantIdAndPatientIdAndClinicianUserIdAndAssignmentRoleAndAssignmentStatus(
                tenantId, patientId, req.clinicianUserId(), req.assignmentRole(), DomainEnums.CareAssignmentStatus.ACTIVE)) {
            throw new ApiExceptions.ConflictException("CARE_ASSIGNMENT_EXISTS", "Active care assignment already exists for this clinician and role.");
        }
        PatientCareAssignmentEntity saved;
        try {
            saved = careAssignmentRepository.saveAndFlush(new PatientCareAssignmentEntity(
                    tenantId, patientId, req.clinicianUserId(), req.assignmentRole(), req.reason(), actor
            ));
        } catch (DataIntegrityViolationException ex) {
            if (isConstraintViolation(ex, "23505", "uq_patient_care_active_assignment")) {
                throw new ApiExceptions.ConflictException(
                        "CARE_ASSIGNMENT_EXISTS",
                        "Active care assignment already exists for this clinician and role."
                );
            }
            throw ex;
        }
        auditService.record(auth, "PATIENT_CARE_ASSIGNMENT_CREATE",
                "patient:" + patientId + ":clinician:" + req.clinicianUserId(), DomainEnums.AuditOutcome.ALLOW);
        return toCareAssignmentDto(saved);
    }

    @Transactional
    public M1Dtos.CareAssignmentResponse endCareAssignment(
            UUID patientId,
            UUID assignmentId,
            M1Dtos.EndCareAssignmentRequest req,
            Authentication auth
    ) {
        UUID tenantId = requireActiveTenantId();
        String actor = requireActorSubject();
        requirePatientInTenant(patientId, tenantId);
        PatientCareAssignmentEntity entity = careAssignmentRepository
                .findByAssignmentIdAndPatientIdAndTenantId(assignmentId, patientId, tenantId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("CARE_ASSIGNMENT_NOT_FOUND", "Care assignment not found."));
        if (entity.getAssignmentStatus() != DomainEnums.CareAssignmentStatus.ENDED) {
            entity.end(actor, req != null ? req.reason() : null);
            careAssignmentRepository.saveAndFlush(entity);
            auditService.record(auth, "PATIENT_CARE_ASSIGNMENT_END",
                    "patient:" + patientId + ":assignment:" + assignmentId, DomainEnums.AuditOutcome.ALLOW);
        }
        return toCareAssignmentDto(entity);
    }

    // ---- Helpers & DTO mappers ----

    private UUID requireActiveTenantId() {
        String rawTenantId = DbContextHolder.getOrEmpty().tenantId();
        if (rawTenantId == null || rawTenantId.isBlank()) {
            throw new ApiExceptions.InvalidRequestException("ACTIVE_TENANT_REQUIRED", "An active tenant context (X-Tenant-ID) is required.");
        }
        return UUID.fromString(rawTenantId.trim());
    }

    private UUID requireCurrentUserId() {
        String rawUserId = DbContextHolder.getOrEmpty().userId();
        if (rawUserId == null || rawUserId.isBlank()) {
            throw new ApiExceptions.InvalidRequestException("USER_CONTEXT_REQUIRED", "Authenticated user context is required.");
        }
        return UUID.fromString(rawUserId.trim());
    }

    private String requireActorSubject() {
        String sub = DbContextHolder.getOrEmpty().actorSubject();
        if (sub == null || sub.isBlank()) {
            throw new ApiExceptions.InvalidRequestException("ACTOR_CONTEXT_REQUIRED", "Authenticated actor subject is required.");
        }
        return sub.trim();
    }

    private PatientEntity requirePatientInTenant(UUID patientId, UUID tenantId) {
        PatientEntity patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("PATIENT_NOT_FOUND", "Patient record not found."));
        if (patient.getTenantId() != null) {
            if (!patient.getTenantId().equals(tenantId)) {
                throw new ApiExceptions.ConflictException("CROSS_TENANT_PATIENT_FORBIDDEN", "Patient does not belong to the active tenant.");
            }
        } else if (tenantPatientLinkRepository != null
                && !tenantPatientLinkRepository.existsByPatient_PatientIdAndTenant_TenantId(patientId, tenantId)) {
            throw new ApiExceptions.ConflictException("CROSS_TENANT_PATIENT_FORBIDDEN", "Patient does not belong to the active tenant.");
        }
        return patient;
    }

    private static boolean isConstraintViolation(Throwable throwable, String sqlState, String constraintNameHint) {
        Throwable cursor = throwable;
        while (cursor != null) {
            if (cursor instanceof SQLException sqlEx && sqlState.equals(sqlEx.getSQLState())) {
                String msg = sqlEx.getMessage();
                return constraintNameHint == null || (msg != null && msg.toLowerCase().contains(constraintNameHint.toLowerCase()));
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private static Integer computeAgeYears(LocalDate dob) {
        if (dob == null) {
            return null;
        }
        return Math.max(0, Period.between(dob, LocalDate.now()).getYears());
    }

    private static M1Dtos.PatientProfileResponse toProfileDto(PatientProfileEntity p) {
        return new M1Dtos.PatientProfileResponse(
                p.getPatientId(), p.getTenantId(), p.getHospitalMrn(),
                p.getFirstName(), p.getMiddleName(), p.getLastName(),
                p.getDateOfBirth(), computeAgeYears(p.getDateOfBirth()),
                p.getSex(), p.getGender(), p.getBloodGroup(), p.getPreferredLanguage(),
                p.getRecordStatus(), p.getMergedIntoPatientId(), p.getMergeReason(),
                p.getCreatedAt(), p.getCreatedBySubject(), p.getUpdatedAt(), p.getUpdatedBySubject()
        );
    }

    private static M1Dtos.PatientContactResponse toContactDto(PatientContactEntity c) {
        return new M1Dtos.PatientContactResponse(
                c.getPatientId(), c.getTenantId(),
                c.getPrimaryPhone(), c.getSecondaryPhone(), c.getEmail(),
                c.getAddressLine(), c.getCity(), c.getStateRegion(), c.getPostalCode(), c.getCountry(),
                c.getEmergencyContactName(), c.getEmergencyContactRelationship(), c.getEmergencyContactPhone(),
                c.getCreatedAt(), c.getCreatedBySubject(), c.getUpdatedAt(), c.getUpdatedBySubject()
        );
    }

    private static M1Dtos.MedicationResponse toMedicationDto(PatientMedicationEntity m) {
        return new M1Dtos.MedicationResponse(
                m.getMedicationId(), m.getPatientId(), m.getMedicationName(),
                m.getDosage(), m.getFrequency(), m.getStatus(), m.getSource(), m.getNotes(),
                m.getRecordedAt(), m.getRecordedBySubject(), m.getUpdatedAt(), m.getUpdatedBySubject()
        );
    }

    private static M1Dtos.AllergyResponse toAllergyDto(PatientAllergyEntity a) {
        return new M1Dtos.AllergyResponse(
                a.getAllergyId(), a.getPatientId(), a.getSubstance(), a.getReaction(),
                a.getSeverity(), a.getVerificationStatus(), a.getSource(), a.getNotes(),
                a.getRecordedAt(), a.getRecordedBySubject(), a.getUpdatedAt(), a.getUpdatedBySubject()
        );
    }

    private static M1Dtos.PatientClinicalContextResponse toClinicalContextDto(PatientClinicalContextEntity c) {
        return new M1Dtos.PatientClinicalContextResponse(
                c.getPatientId(), c.getTenantId(),
                c.getExistingConditions(), c.getPreviousDiagnoses(), c.getPreviousSurgeries(),
                c.getCardiovascularHistory(), c.getRespiratoryHistory(), c.getDiabetesHistory(),
                c.getFamilyHistory(), c.getSmokingHistory(), c.getAlcoholUseHistory(),
                c.getReasonForStudy(), c.getMainSleepComplaints(),
                c.getSnoringHistory(), c.getBreathingInterruptions(), c.getDaytimeSleepiness(),
                c.getPreviousOsaDiagnosis(), c.getPreviousSleepStudies(),
                c.getTypicalSleepDurationMinutes(), c.getUsualSleepSchedule(), c.getCpapBipapUse(),
                c.getSleepMedicationNotes(), c.getReferringClinicianNotes(), c.getClinicianNotes(),
                c.getCreatedAt(), c.getCreatedBySubject(), c.getUpdatedAt(), c.getUpdatedBySubject()
        );
    }

    private static M1Dtos.ProfessionalProfileResponse toProfessionalDto(ProfessionalProfileEntity p) {
        return new M1Dtos.ProfessionalProfileResponse(
                p.getUserId(), p.getPrimaryTenantId(), p.getDisplayName(),
                p.getDesignation(), p.getDepartment(), p.getSpecialty(),
                p.getRegistrationIdentifier(), p.getCredentialVerificationStatus(),
                p.getCredentialVerifiedBySubject(), p.getCredentialVerifiedAt(),
                p.getCredentialVerificationNotes(), p.getCreatedAt(), p.getUpdatedAt()
        );
    }

    private static M1Dtos.CareAssignmentResponse toCareAssignmentDto(PatientCareAssignmentEntity a) {
        return new M1Dtos.CareAssignmentResponse(
                a.getAssignmentId(), a.getTenantId(), a.getPatientId(), a.getClinicianUserId(),
                a.getAssignmentRole(), a.getAssignmentStatus(), a.getAssignedAt(), a.getAssignedBySubject(),
                a.getEndedAt(), a.getEndedBySubject(), a.getReason(), a.getEndReason()
        );
    }
}
