package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.TenantEntity;
import com.somnisense.advanced.repository.PatientRepository;
import com.somnisense.advanced.repository.TenantPatientLinkRepository;
import com.somnisense.advanced.web.ApiDtos;
import com.somnisense.advanced.web.ApiExceptions;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PatientRegistryService {

    private static final Pattern SIM_PSEUDONYM = Pattern.compile("^ADV_SIM_[0-9]{4,}$");
    private static final int DEFAULT_PAGE_LIMIT = 100;
    private static final int MAX_PAGE_LIMIT = 500;
    private static final int MAX_SEARCH_QUERY_LENGTH = 160;

    private final PatientRepository patientRepository;
    private final TenantPatientLinkRepository tenantPatientLinkRepository;
    private final IdentityLifecycleService identityLifecycleService;
    private final AuditService auditService;
    private final TransactionTemplate writeTx;

    public PatientRegistryService(
            PatientRepository patientRepository,
            TenantPatientLinkRepository tenantPatientLinkRepository,
            IdentityLifecycleService identityLifecycleService,
            AuditService auditService
    ) {
        this(patientRepository, tenantPatientLinkRepository, identityLifecycleService, auditService, null);
    }

    @Autowired
    public PatientRegistryService(
            PatientRepository patientRepository,
            TenantPatientLinkRepository tenantPatientLinkRepository,
            IdentityLifecycleService identityLifecycleService,
            AuditService auditService,
            PlatformTransactionManager txManager
    ) {
        this.patientRepository = patientRepository;
        this.tenantPatientLinkRepository = tenantPatientLinkRepository;
        this.identityLifecycleService = identityLifecycleService;
        this.auditService = auditService;
        this.writeTx = txManager != null ? new TransactionTemplate(txManager) : null;
    }

    private <T> T inWriteTx(Supplier<T> action) {
        return writeTx != null ? writeTx.execute(status -> action.get()) : action.get();
    }

    @Transactional
    public List<ApiDtos.PatientRecordResponse> listPatients(DomainEnums.CohortOrigin cohortOrigin, Authentication auth) {
        return listPatients(cohortOrigin, null, DEFAULT_PAGE_LIMIT, auth);
    }

    @Transactional
    public List<ApiDtos.PatientRecordResponse> listPatients(
            DomainEnums.CohortOrigin cohortOrigin,
            String query,
            int limit,
            Authentication auth
    ) {
        int clampedLimit = Math.max(1, Math.min(limit <= 0 ? DEFAULT_PAGE_LIMIT : limit, MAX_PAGE_LIMIT));
        String cleanQuery = query != null ? query.trim() : null;
        if (cleanQuery != null && cleanQuery.length() > MAX_SEARCH_QUERY_LENGTH) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_SEARCH_QUERY",
                    "Search query exceeds maximum length of " + MAX_SEARCH_QUERY_LENGTH + " characters."
            );
        }
        PageRequest page = PageRequest.of(0, clampedLimit, Sort.by(Sort.Direction.DESC, "createdAt"));
        List<PatientEntity> patients;
        if (cleanQuery == null || cleanQuery.isEmpty()) {
            patients = (cohortOrigin == null)
                    ? patientRepository.findAll(page).getContent()
                    : patientRepository.findAll(
                            (root, q, cb) -> cb.equal(root.get("cohortOrigin"), cohortOrigin),
                            page
                    ).getContent();
        } else {
            String likeTerm = "%" + escapeLikePattern(cleanQuery.toLowerCase(Locale.ROOT)) + "%";
            Specification<PatientEntity> spec = (root, q, cb) -> {
                List<Predicate> predicates = new ArrayList<>();
                if (cohortOrigin != null) {
                    predicates.add(cb.equal(root.get("cohortOrigin"), cohortOrigin));
                }
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("patientPseudonym")), likeTerm, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("displayLabel"), "")), likeTerm, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("externalMrn"), "")), likeTerm, '\\')
                ));
                return cb.and(predicates.toArray(new Predicate[0]));
            };
            patients = patientRepository.findAll(spec, page).getContent();
        }
        auditService.record(auth, "PATIENT_LIST", "system:patients", DomainEnums.AuditOutcome.ALLOW);
        return patients.stream()
                .map(this::toPatientResponse)
                .toList();
    }

    @Transactional
    public ApiDtos.PatientRecordResponse getPatient(UUID patientId, Authentication auth) {
        PatientEntity patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("PATIENT_NOT_FOUND", "Patient record not found."));
        auditService.record(auth, "PATIENT_READ", "patient:" + patientId, DomainEnums.AuditOutcome.ALLOW);
        return toPatientResponse(patient);
    }

    public ApiDtos.PatientRecordResponse createPatient(
            ApiDtos.CreatePatientRequest request,
            UUID requestedTenantId,
            Authentication auth
    ) {
        String pseudonym = request.patientPseudonym().trim();
        if (request.cohortOrigin() == DomainEnums.CohortOrigin.MESA) {
            throw new ApiExceptions.InvalidRequestException(
                    "COHORT_ON_HOLD",
                    "Cohort MESA is currently on hold under the active research dataset policy and cannot register new patients."
            );
        }
        boolean isSynthetic = request.cohortOrigin() == DomainEnums.CohortOrigin.SYNTHETIC_SIM;
        boolean matchesSimPattern = SIM_PSEUDONYM.matcher(pseudonym).matches();
        if (isSynthetic != matchesSimPattern) {
            throw new ApiExceptions.InvalidRequestException(
                    "COHORT_PSEUDONYM_MISMATCH",
                    "SYNTHETIC_SIM cohort strictly requires ADV_SIM_xxxx pseudonym (and real cohorts forbid ADV_SIM_)."
            );
        }

        // Sequential non-overlapping transactions keep DENY audits safe even under HikariCP pool size 1.
        TenantEntity targetTenant = identityLifecycleService.resolveActiveTenantForPatientWrite(auth, requestedTenantId, "PATIENT_CREATE");
        UUID targetTenantId = targetTenant.getTenantId();
        String cleanMrn = normalizeOptional(request.externalMrn());

        return inWriteTx(() -> {
            if (patientRepository.findByTenantIdAndPatientPseudonym(targetTenantId, pseudonym).isPresent()) {
                throw new ApiExceptions.ConflictException(
                        "PATIENT_PSEUDONYM_UNAVAILABLE",
                        "Patient pseudonym is already registered in this tenant."
                );
            }
            if (cleanMrn != null && patientRepository.findByTenantIdAndExternalMrn(targetTenantId, cleanMrn).isPresent()) {
                throw new ApiExceptions.ConflictException(
                        "PATIENT_MRN_UNAVAILABLE",
                        "External MRN is already registered in this tenant."
                );
            }

            PatientEntity entity = new PatientEntity(pseudonym, request.cohortOrigin(), targetTenantId);
            entity.updateAdministrativeDetails(
                    request.displayLabel(),
                    cleanMrn,
                    request.notesSummary(),
                    auth != null ? auth.getName() : null
            );

            PatientEntity saved;
            try {
                saved = patientRepository.saveAndFlush(entity);
            } catch (DataIntegrityViolationException ex) {
                if (IdentityLifecycleService.isUniqueConstraintViolation(ex) || writeTx == null) {
                    throw new ApiExceptions.ConflictException(
                            "PATIENT_IDENTIFIER_CONFLICT",
                            "Patient identifier is already registered in this tenant."
                    );
                }
                throw new ApiExceptions.InvalidRequestException(
                        "INVALID_PATIENT_DATA",
                        "Patient creation rejected by database integrity constraints."
                );
            }

            auditService.record(auth, "PATIENT_CREATE", "patient:" + saved.getPatientId(), DomainEnums.AuditOutcome.ALLOW);
            return toPatientResponse(saved);
        });
    }

    public ApiDtos.PatientRecordResponse updatePatient(
            UUID patientId,
            ApiDtos.UpdatePatientRequest request,
            UUID requestedTenantId,
            Authentication auth
    ) {
        TenantEntity targetTenant = identityLifecycleService.resolveActiveTenantForPatientWrite(auth, requestedTenantId, "PATIENT_UPDATE");
        UUID targetTenantId = targetTenant.getTenantId();
        String cleanMrn = normalizeOptional(request.externalMrn());

        return inWriteTx(() -> {
            PatientEntity patient = patientRepository.findById(patientId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("PATIENT_NOT_FOUND", "Patient record not found."));
            if (patient.getTenantId() != null) {
                if (!patient.getTenantId().equals(targetTenantId)) {
                    throw new ApiExceptions.ResourceNotFoundException("PATIENT_NOT_FOUND", "Patient record not found.");
                }
            } else {
                boolean linkedToTenant = tenantPatientLinkRepository.findByPatient_PatientId(patientId)
                        .map(link -> targetTenantId.equals(link.getTenant().getTenantId()))
                        .orElse(false);
                if (!linkedToTenant) {
                    throw new ApiExceptions.ResourceNotFoundException("PATIENT_NOT_FOUND", "Patient record not found.");
                }
            }
            if (cleanMrn != null) {
                Optional<PatientEntity> mrnOwner = patientRepository.findByTenantIdAndExternalMrn(targetTenantId, cleanMrn);
                if (mrnOwner.isPresent() && !mrnOwner.get().getPatientId().equals(patientId)) {
                    throw new ApiExceptions.ConflictException(
                            "PATIENT_MRN_UNAVAILABLE",
                            "External MRN is already registered in this tenant."
                    );
                }
            }
            patient.updateAdministrativeDetails(
                    request.displayLabel(),
                    cleanMrn,
                    request.notesSummary(),
                    auth != null ? auth.getName() : null
            );
            PatientEntity saved;
            try {
                saved = patientRepository.saveAndFlush(patient);
            } catch (DataIntegrityViolationException ex) {
                if (IdentityLifecycleService.isUniqueConstraintViolation(ex)) {
                    throw new ApiExceptions.ConflictException(
                            "PATIENT_MRN_UNAVAILABLE",
                            "External MRN is already registered in this tenant."
                    );
                }
                throw new ApiExceptions.InvalidRequestException(
                        "INVALID_PATIENT_DATA",
                        "Patient update rejected by database integrity constraints."
                );
            }
            auditService.record(auth, "PATIENT_UPDATE", "patient:" + saved.getPatientId(), DomainEnums.AuditOutcome.ALLOW);
            return toPatientResponse(saved);
        });
    }

    public static boolean isPortalEligible(PatientEntity patient) {
        return patient != null
                && patient.getCohortOrigin() != DomainEnums.CohortOrigin.SYNTHETIC_SIM
                && (patient.getPatientPseudonym() == null || !patient.getPatientPseudonym().startsWith("ADV_SIM_"));
    }

    private static String normalizeOptional(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String escapeLikePattern(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private ApiDtos.PatientRecordResponse toPatientResponse(PatientEntity p) {
        UUID effectiveTenantId = p.getTenantId();
        if (effectiveTenantId == null) {
            effectiveTenantId = tenantPatientLinkRepository.findByPatient_PatientId(p.getPatientId())
                    .map(link -> link.getTenant().getTenantId())
                    .orElse(null);
        }
        return new ApiDtos.PatientRecordResponse(
                p.getPatientId(),
                effectiveTenantId,
                p.getPatientPseudonym(),
                p.getCohortOrigin(),
                SessionService.toProvenance(p.getCohortOrigin()),
                isPortalEligible(p),
                p.getDisplayLabel(),
                p.getExternalMrn(),
                p.getNotesSummary(),
                p.getCreatedAt(),
                p.getUpdatedAt(),
                p.getUpdatedBySubject(),
                SessionService.RESEARCH_DISCLAIMER
        );
    }
}
