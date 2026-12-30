package com.somnisense.advanced.service;

import com.somnisense.advanced.config.AppProperties;
import com.somnisense.advanced.domain.AssetMappingDecisionEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import com.somnisense.advanced.repository.AssetMappingDecisionRepository;
import com.somnisense.advanced.repository.RecordingSessionRepository;
import com.somnisense.advanced.repository.StudyAssetVersionRepository;
import com.somnisense.advanced.storage.BlobStoragePort;
import com.somnisense.advanced.storage.LocalFilesystemBlobStorageAdapter;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P2Dtos;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Manages P2 study metadata lifecycle, clinician-friendly multi-file upload,
 * immutable asset versioning, append-only mapping decision history, study readiness,
 * submission for processing, and authorized original-file binary downloads (F-017a).
 */
@Service
public class StudyAssetService {

    private static final int MAX_FILES_PER_BATCH = 16;
    private static final Pattern SAFE_FILENAME_CHARS = Pattern.compile("[^a-zA-Z0-9._\\- ]");
    private static final Pattern SAFE_IDEMPOTENCY_KEY = Pattern.compile("^[A-Za-z0-9._:\\-]{1,120}$");
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<P2Dtos.ValidationFinding>> FINDINGS_TYPE = new TypeReference<>() {};

    private final RecordingSessionRepository sessionRepository;
    private final StudyAssetVersionRepository assetVersionRepository;
    private final AssetMappingDecisionRepository mappingDecisionRepository;
    private final BlobStoragePort blobStorage;
    private final RecordingInspectorService inspectorService;
    private final StudyReadinessService readinessService;
    private final AuditService auditService;
    private final AppProperties appProperties;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public StudyAssetService(
            RecordingSessionRepository sessionRepository,
            StudyAssetVersionRepository assetVersionRepository,
            AssetMappingDecisionRepository mappingDecisionRepository,
            BlobStoragePort blobStorage,
            RecordingInspectorService inspectorService,
            StudyReadinessService readinessService,
            AuditService auditService,
            AppProperties appProperties,
            ObjectMapper objectMapper,
            PlatformTransactionManager txManager
    ) {
        this.sessionRepository = sessionRepository;
        this.assetVersionRepository = assetVersionRepository;
        this.mappingDecisionRepository = mappingDecisionRepository;
        this.blobStorage = blobStorage;
        this.inspectorService = inspectorService;
        this.readinessService = readinessService;
        this.auditService = auditService;
        this.appProperties = appProperties;
        this.objectMapper = objectMapper;
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(txManager);
    }

    public record DownloadableAsset(
            String sanitizedFilename,
            String contentType,
            long byteSize,
            String sha256Hex,
            InputStream stream
    ) {
    }

    public P2Dtos.StudyMetadataResponse getStudyMetadata(UUID sessionId, Authentication auth) {
        return readTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findWithPatientBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            auditService.recordIndependent(auth, "STUDY_METADATA_READ", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
            return toMetadataResponse(session);
        });
    }

    public P2Dtos.StudyMetadataResponse updateStudyMetadata(
            UUID sessionId,
            P2Dtos.UpdateStudyMetadataRequest req,
            Authentication auth
    ) {
        if (req.recordingStartedAt() != null && req.recordingEndedAt() != null
                && req.recordingEndedAt().isBefore(req.recordingStartedAt())) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_RECORDING_TIME_RANGE",
                    "recordingEndedAt must not be earlier than recordingStartedAt."
            );
        }
        String validatedTz = validateOptionalTimezone(req.recordingTimezone());
        String deviceJson = req.deviceMetadata() != null ? writeJson(req.deviceMetadata(), "{}") : null;
        return writeTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            if (session.isFinalized()) {
                throw new ApiExceptions.ConflictException("SESSION_ALREADY_FINALIZED", "Cannot modify metadata of a finalized study.");
            }
            session.updateStudyMetadata(
                    req.studyTitle(),
                    req.studyType(),
                    req.recordingStartedAt(),
                    req.recordingEndedAt(),
                    validatedTz,
                    deviceJson,
                    req.studyNotes(),
                    auth != null ? auth.getName() : null
            );
            RecordingSessionEntity saved = sessionRepository.saveAndFlush(session);
            auditService.record(auth, "STUDY_METADATA_UPDATE", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
            return toMetadataResponse(saved);
        });
    }

    public P2Dtos.MultiFileUploadResponse uploadMultipleAssets(
            UUID sessionId,
            List<MultipartFile> files,
            String batchIdempotencyKey,
            Authentication auth
    ) {
        if (files == null || files.isEmpty()) {
            throw new ApiExceptions.InvalidRequestException("NO_FILES_PROVIDED", "At least one file must be uploaded.");
        }
        if (files.size() > MAX_FILES_PER_BATCH) {
            throw new ApiExceptions.InvalidRequestException("TOO_MANY_FILES", "Maximum " + MAX_FILES_PER_BATCH + " files may be uploaded per batch.");
        }
        String cleanBatchIdemKey = (batchIdempotencyKey != null && !batchIdempotencyKey.isBlank())
                ? batchIdempotencyKey.trim()
                : null;
        if (cleanBatchIdemKey != null && !SAFE_IDEMPOTENCY_KEY.matcher(cleanBatchIdemKey).matches()) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be 1-120 characters using only letters, digits, '.', '_', ':', or '-'."
            );
        }

        // Pre-validate session exists and is ingestible before staging any bytes
        readTx.executeWithoutResult(status -> {
            RecordingSessionEntity session = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            requireWritableStudy(session);
        });

        List<P2Dtos.FileUploadItemResult> results = new ArrayList<>();
        int accepted = 0, needsMapping = 0, duplicates = 0, rejected = 0;

        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            String rawName = file != null ? file.getOriginalFilename() : "upload";
            String safeName = sanitizeFilename(rawName);
            String fileIdemKey = cleanBatchIdemKey != null ? cleanBatchIdemKey + ":" + i : null;

            if (file == null || file.isEmpty()) {
                rejected++;
                results.add(new P2Dtos.FileUploadItemResult(safeName, "REJECTED", "File is empty.", null));
                continue;
            }

            try {
                P2Dtos.FileUploadItemResult item = uploadSingleFile(sessionId, file, safeName, fileIdemKey, auth);
                results.add(item);
                switch (item.status()) {
                    case "ACCEPTED" -> accepted++;
                    case "NEEDS_MAPPING" -> needsMapping++;
                    case "DUPLICATE_REPLAY" -> duplicates++;
                    default -> rejected++;
                }
            } catch (ApiExceptions.ApiProblemException ex) {
                if ("IDEMPOTENCY_KEY_PAYLOAD_MISMATCH".equals(ex.getErrorCode())) {
                    throw ex;
                }
                rejected++;
                results.add(new P2Dtos.FileUploadItemResult(safeName, "REJECTED", ex.getMessage(), null));
            } catch (IOException ex) {
                rejected++;
                results.add(new P2Dtos.FileUploadItemResult(safeName, "REJECTED", "Unable to read uploaded file stream.", null));
            }
        }

        return new P2Dtos.MultiFileUploadResponse(sessionId, files.size(), accepted, needsMapping, duplicates, rejected, results);
    }

    private P2Dtos.FileUploadItemResult uploadSingleFile(
            UUID sessionId,
            MultipartFile file,
            String safeFilename,
            String idempotencyKey,
            Authentication auth
    ) throws IOException {
        long maxAudioBytes = appProperties.storage().maxAudioBytes();
        long maxTextBytes = appProperties.storage().maxTextAssetBytes();
        final RecordingInspectorService.InspectionResult[] inspHolder = new RecordingInspectorService.InspectionResult[1];
        BlobStoragePort.StagedBlob staged;
        try (BufferedInputStream in = new BufferedInputStream(file.getInputStream(), 32)) {
            long effectiveMaxBytes = looksLikeRiffWaveHeader(in) ? maxAudioBytes : Math.min(maxAudioBytes, maxTextBytes);
            staged = blobStorage.stageValidatedStream(in, effectiveMaxBytes, path -> {
                RecordingInspectorService.InspectionResult insp = inspectorService.inspectFile(path);
                inspHolder[0] = insp;
                return insp.sampleRateHz() != null && insp.sampleRateHz() > 0 ? insp.sampleRateHz() : 1;
            });
        }

        // P2 carry-forward fix: verify incoming SHA-256 matches stored version before treating Idempotency-Key as replay!
        if (idempotencyKey != null) {
            record PriorIdem(String sha256Hex, P2Dtos.StudyAssetVersionResponse dto) {}
            Optional<PriorIdem> priorOpt = readTx.execute(status ->
                    assetVersionRepository.findBySession_SessionIdAndUploadIdempotencyKey(sessionId, idempotencyKey)
                            .map(v -> new PriorIdem(v.getSha256Hex(), toAssetVersionResponse(v)))
            );
            if (priorOpt.isPresent()) {
                blobStorage.discardStagedBlob(staged);
                if (!priorOpt.get().sha256Hex().equalsIgnoreCase(staged.sha256Hex())) {
                    throw new ApiExceptions.ConflictException(
                            "IDEMPOTENCY_KEY_PAYLOAD_MISMATCH",
                            "Idempotency-Key was already used with different file contents."
                    );
                }
                return new P2Dtos.FileUploadItemResult(
                        safeFilename, "DUPLICATE_REPLAY",
                        "Upload matched an existing idempotency key and SHA-256; original asset version preserved.",
                        priorOpt.get().dto()
                );
            }
        }
        RecordingInspectorService.InspectionResult insp = inspHolder[0];
        if (insp == null || insp.detectedFormat() == DomainEnums.DetectedFileFormat.UNKNOWN) {
            blobStorage.discardStagedBlob(staged);
            String msg = insp != null && !insp.findings().isEmpty()
                    ? insp.findings().get(0).message()
                    : "Unsupported or unrecognized file format.";
            return new P2Dtos.FileUploadItemResult(safeFilename, "REJECTED", msg, null);
        }

        if (insp.detectedFormat() != DomainEnums.DetectedFileFormat.WAV_PCM16
                && insp.detectedFormat() != DomainEnums.DetectedFileFormat.WAV_OTHER
                && staged.byteSize() > maxTextBytes) {
            blobStorage.discardStagedBlob(staged);
            throw new ApiExceptions.PayloadTooLargeException("Text/JSON recording file exceeds maximum allowed byte limit.");
        }

        String channelKey = insp.suggestedStreamKind() != null && insp.mappingStatus() == DomainEnums.MappingStatus.AUTO_MAPPED
                ? insp.suggestedStreamKind().name()
                : "UNMAPPED_" + staged.sha256Hex().substring(0, 16);
        UUID assetIdHint = UUID.randomUUID();
        String logicalKey = LocalFilesystemBlobStorageAdapter.buildLogicalKey(sessionId, assetIdHint, channelKey);
        String actor = auth != null && auth.getName() != null ? auth.getName() : "unknown";

        final String[] keyOut = new String[1];
        try {
            record SaveOutcome(P2Dtos.StudyAssetVersionResponse dto, boolean replay, String replayMessage) {}
            SaveOutcome outcome = writeTx.execute(status -> {
                RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                        .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
                requireWritableStudy(session);
                UUID tenantId = session.getTenantId();
                if (tenantId == null) {
                    throw new ApiExceptions.ConflictException("TENANT_CONTEXT_REQUIRED", "Study must belong to an active tenant.");
                }

                // Re-check idempotency key inside locked write transaction AND verify SHA-256 matches.
                if (idempotencyKey != null) {
                    Optional<StudyAssetVersionEntity> priorLocked = assetVersionRepository
                            .findBySession_SessionIdAndUploadIdempotencyKey(sessionId, idempotencyKey);
                    if (priorLocked.isPresent()) {
                        if (!priorLocked.get().getSha256Hex().equalsIgnoreCase(staged.sha256Hex())) {
                            throw new ApiExceptions.ConflictException(
                                    "IDEMPOTENCY_KEY_PAYLOAD_MISMATCH",
                                    "Idempotency-Key was already used with different file contents."
                            );
                        }
                        return new SaveOutcome(
                                toAssetVersionResponse(priorLocked.get()),
                                true,
                                "Upload matched an existing idempotency key and SHA-256; original asset version preserved."
                        );
                    }
                }

                // Exact same bytes already stored as current version for this channel -> idempotent replay
                Optional<StudyAssetVersionEntity> dup = assetVersionRepository
                        .findFirstBySession_SessionIdAndSha256HexAndLogicalChannelKeyOrderByCreatedAtDesc(
                                sessionId, staged.sha256Hex(), channelKey);
                if (dup.isPresent() && dup.get().isCurrent()) {
                    return new SaveOutcome(
                            toAssetVersionResponse(dup.get()),
                            true,
                            "Identical file (matching SHA-256) already exists as the current version for this channel."
                    );
                }

                Optional<StudyAssetVersionEntity> currentOpt = assetVersionRepository
                        .findFirstBySession_SessionIdAndLogicalChannelKeyAndCurrentTrue(sessionId, channelKey);
                UUID supersedesId = null;
                if (currentOpt.isPresent()) {
                    StudyAssetVersionEntity prev = currentOpt.get();
                    supersedesId = prev.getAssetVersionId();
                    prev.markSuperseded();
                    // Flush before inserting new is_current=true row to satisfy partial unique index uq_sav_session_channel_current.
                    assetVersionRepository.saveAndFlush(prev);
                }
                int nextVersion = assetVersionRepository.findMaxVersionNumber(sessionId, channelKey) + 1;

                blobStorage.commitStagedBlob(staged, logicalKey);
                keyOut[0] = logicalKey;

                StudyAssetVersionEntity entity = new StudyAssetVersionEntity(
                        tenantId,
                        session,
                        insp.suggestedStreamKind(),
                        channelKey,
                        nextVersion,
                        DomainEnums.AssetRole.ORIGINAL,
                        null,
                        supersedesId,
                        "{}",
                        safeFilename,
                        logicalKey,
                        staged.sha256Hex(),
                        staged.byteSize(),
                        insp.detectedFormat(),
                        insp.detectionConfidence(),
                        writeJson(insp.evidence(), "{}"),
                        insp.mappingStatus(),
                        insp.sampleRateHz(),
                        insp.durationSeconds(),
                        insp.audioChannels(),
                        insp.coverageStartSeconds(),
                        insp.coverageEndSeconds(),
                        insp.clockTimezone(),
                        insp.clockUncertaintyNote(),
                        insp.validationStatus(),
                        writeJson(insp.findings(), "[]"),
                        idempotencyKey,
                        actor
                );
                StudyAssetVersionEntity saved = assetVersionRepository.saveAndFlush(entity);

                if (insp.mappingStatus() == DomainEnums.MappingStatus.AUTO_MAPPED && insp.suggestedStreamKind() != null) {
                    mappingDecisionRepository.save(new AssetMappingDecisionEntity(
                            tenantId, sessionId, saved.getAssetVersionId(),
                            null, insp.suggestedStreamKind(),
                            insp.csvTimingSummary() != null ? insp.csvTimingSummary().detectedTimestampColumn() : null,
                            insp.csvTimingSummary() != null ? insp.csvTimingSummary().detectedMeasurementColumn() : null,
                            insp.clockTimezone(),
                            DomainEnums.MappingDecisionSource.AUTO_DETECTED,
                            "Unambiguous content/signature detection.",
                            actor
                    ));
                }

                if (session.getClinicalWorkflowStatus() == DomainEnums.ClinicalWorkflowStatus.DRAFT
                        || session.getClinicalWorkflowStatus() == DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING) {
                    session.setClinicalWorkflowStatus(DomainEnums.ClinicalWorkflowStatus.UPLOADED);
                    sessionRepository.save(session);
                }
                auditService.record(auth, "ASSET_VERSION_UPLOAD", "session:" + sessionId + ":v" + nextVersion, DomainEnums.AuditOutcome.ALLOW);
                return new SaveOutcome(toAssetVersionResponse(saved), false, null);
            });

            if (outcome.replay()) {
                blobStorage.discardStagedBlob(staged);
                return new P2Dtos.FileUploadItemResult(
                        safeFilename, "DUPLICATE_REPLAY",
                        outcome.replayMessage(),
                        outcome.dto()
                );
            }

            String itemStatus = insp.mappingStatus() == DomainEnums.MappingStatus.NEEDS_MAPPING
                    ? "NEEDS_MAPPING"
                    : (insp.mappingStatus() == DomainEnums.MappingStatus.REJECTED ? "REJECTED" : "ACCEPTED");
            String msg = switch (itemStatus) {
                case "NEEDS_MAPPING" -> "File stored safely, but channel or column mapping is ambiguous and requires confirmation.";
                case "REJECTED" -> "File stored for audit provenance, but validation failed. Review findings and upload a valid file.";
                default -> "File validated and stored as immutable version " + outcome.dto().versionNumber() + ".";
            };
            return new P2Dtos.FileUploadItemResult(safeFilename, itemStatus, msg, outcome.dto());
        } catch (RuntimeException ex) {
            if (keyOut[0] != null) {
                blobStorage.deleteCommittedBlob(keyOut[0]);
            }
            blobStorage.discardStagedBlob(staged);
            throw ex;
        }
    }

    public List<P2Dtos.StudyAssetVersionResponse> listAssetVersions(UUID sessionId, Authentication auth) {
        return readTx.execute(status -> {
            if (!sessionRepository.existsById(sessionId)) {
                throw new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found.");
            }
            List<StudyAssetVersionEntity> list = assetVersionRepository
                    .findAllBySession_SessionIdOrderByCreatedAtDescVersionNumberDesc(sessionId);
            auditService.recordIndependent(auth, "ASSET_VERSIONS_LIST", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
            return list.stream().map(this::toAssetVersionResponse).toList();
        });
    }

    public List<P2Dtos.AssetMappingDecisionResponse> listMappingDecisions(UUID sessionId, UUID assetVersionId, Authentication auth) {
        return readTx.execute(status -> {
            assetVersionRepository.findByAssetVersionIdAndSession_SessionId(assetVersionId, sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("ASSET_VERSION_NOT_FOUND", "Asset version not found."));
            auditService.recordIndependent(auth, "ASSET_MAPPING_HISTORY_READ", "asset:" + assetVersionId, DomainEnums.AuditOutcome.ALLOW);
            return mappingDecisionRepository.findAllByAssetVersionIdOrderByDecidedAtDesc(assetVersionId).stream()
                    .map(d -> new P2Dtos.AssetMappingDecisionResponse(
                            d.getDecisionId(), d.getAssetVersionId(), d.getPriorStreamKind(),
                            d.getAssignedStreamKind(), d.getTimestampColumn(), d.getMeasurementColumn(),
                            d.getTimezoneOverride(), d.getDecisionSource(), d.getRationale(),
                            d.getDecidedBySubject(), d.getDecidedAt()
                    )).toList();
        });
    }

    public P2Dtos.StudyAssetVersionResponse confirmMapping(
            UUID sessionId,
            UUID assetVersionId,
            P2Dtos.ConfirmAssetMappingRequest req,
            Authentication auth
    ) {
        String tz = validateOptionalTimezone(req.timezoneOverride());
        StudyAssetVersionEntity snapshot = readTx.execute(status -> {
            RecordingSessionEntity s = sessionRepository.findById(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            requireWritableStudy(s);
            return assetVersionRepository.findByAssetVersionIdAndSession_SessionId(assetVersionId, sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("ASSET_VERSION_NOT_FOUND", "Asset version not found."));
        });

        if (snapshot.getDetectedFormat() == DomainEnums.DetectedFileFormat.UNKNOWN
                || snapshot.getMappingStatus() == DomainEnums.MappingStatus.UNSUPPORTED
                || snapshot.getMappingStatus() == DomainEnums.MappingStatus.REJECTED) {
            throw new ApiExceptions.InvalidRequestException(
                    "ASSET_NOT_MAPPABLE",
                    "Rejected or unsupported file versions cannot be mapped to a physiological channel."
            );
        }
        if (!isFormatCompatible(snapshot.getDetectedFormat(), req.streamKind())) {
            throw new ApiExceptions.InvalidRequestException(
                    "INCOMPATIBLE_FORMAT_FOR_CHANNEL",
                    "Detected file format is incompatible with the selected channel."
            );
        }

        // Re-inspect stored immutable bytes against the user-selected channel/columns
        RecordingInspectorService.InspectionResult reInsp = blobStorage.inspectVerifiedAsset(
                snapshot.getStorageUri(),
                snapshot.getSha256Hex(),
                path -> inspectorService.inspectFile(path, req.streamKind(), req.timestampColumn(), req.measurementColumn())
        );

        boolean incompatibleFinding = reInsp.findings().stream()
                .anyMatch(f -> "INCOMPATIBLE_FORMAT_FOR_CHANNEL".equals(f.code()));
        if (incompatibleFinding) {
            throw new ApiExceptions.InvalidRequestException(
                    "INCOMPATIBLE_FORMAT_FOR_CHANNEL",
                    "Detected file contents are incompatible with the selected channel."
            );
        }
        boolean missingOverrideCol = reInsp.findings().stream()
                .anyMatch(f -> "OVERRIDE_TIMESTAMP_COLUMN_NOT_FOUND".equals(f.code())
                        || "OVERRIDE_MEASUREMENT_COLUMN_NOT_FOUND".equals(f.code()));
        if (missingOverrideCol) {
            throw new ApiExceptions.InvalidRequestException(
                    "INVALID_COLUMN_MAPPING",
                    "One or more selected column names were not found in the CSV header."
            );
        }
        if (reInsp.mappingStatus() == DomainEnums.MappingStatus.REJECTED
                || reInsp.mappingStatus() == DomainEnums.MappingStatus.UNSUPPORTED) {
            throw new ApiExceptions.InvalidRequestException(
                    "ASSET_NOT_MAPPABLE",
                    "File contents failed validation and cannot be mapped to a physiological channel."
            );
        }

        String targetChannelKey = req.streamKind().name();
        String actor = auth != null && auth.getName() != null ? auth.getName() : "unknown";
        String resolvedTz = tz != null ? tz : reInsp.clockTimezone();
        Map<String, Object> provenance = new LinkedHashMap<>();
        provenance.put("operation", "MAPPING_CONFIRMED");
        provenance.put("sourceAssetVersionId", snapshot.getAssetVersionId().toString());
        if (req.timestampColumn() != null && !req.timestampColumn().isBlank()) {
            provenance.put("timestampColumn", req.timestampColumn().trim());
        }
        if (req.measurementColumn() != null && !req.measurementColumn().isBlank()) {
            provenance.put("measurementColumn", req.measurementColumn().trim());
        }
        if (tz != null) {
            provenance.put("timezoneOverride", tz);
        }

        return writeTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            requireWritableStudy(session);
            StudyAssetVersionEntity sourceEntity = assetVersionRepository.findByAssetVersionIdAndSession_SessionId(assetVersionId, sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("ASSET_VERSION_NOT_FOUND", "Asset version not found."));

            // Never mutate logical_channel_key across channels: mark source & prior target versions superseded,
            // flush before insert to satisfy uq_sav_session_channel_current, and insert a new immutable version.
            UUID supersedesId = null;
            Optional<StudyAssetVersionEntity> priorTargetOpt = assetVersionRepository
                    .findFirstBySession_SessionIdAndLogicalChannelKeyAndCurrentTrue(sessionId, targetChannelKey);
            if (priorTargetOpt.isPresent()) {
                StudyAssetVersionEntity priorTarget = priorTargetOpt.get();
                supersedesId = priorTarget.getAssetVersionId();
                priorTarget.markSuperseded();
                assetVersionRepository.saveAndFlush(priorTarget);
            }
            if (sourceEntity.isCurrent() && !sourceEntity.getAssetVersionId().equals(supersedesId)) {
                if (supersedesId == null && targetChannelKey.equals(sourceEntity.getLogicalChannelKey())) {
                    supersedesId = sourceEntity.getAssetVersionId();
                }
                sourceEntity.markSuperseded();
                assetVersionRepository.saveAndFlush(sourceEntity);
            }

            int nextVersion = assetVersionRepository.findMaxVersionNumber(sessionId, targetChannelKey) + 1;
            DomainEnums.StreamKind priorEnum = sourceEntity.getStreamKind();
            String priorKind = priorEnum != null ? priorEnum.name() : null;
            DomainEnums.MappingDecisionSource source = (priorEnum == null || priorEnum == req.streamKind())
                    ? DomainEnums.MappingDecisionSource.USER_CONFIRMED
                    : DomainEnums.MappingDecisionSource.USER_CORRECTED;

            StudyAssetVersionEntity mapped = new StudyAssetVersionEntity(
                    sourceEntity.getTenantId(),
                    session,
                    req.streamKind(),
                    targetChannelKey,
                    nextVersion,
                    DomainEnums.AssetRole.ORIGINAL,
                    sourceEntity.getAssetVersionId(),
                    supersedesId,
                    writeJson(provenance, "{}"),
                    sourceEntity.getOriginalFilename(),
                    sourceEntity.getStorageUri(),
                    sourceEntity.getSha256Hex(),
                    sourceEntity.getByteSize(),
                    sourceEntity.getDetectedFormat(),
                    DomainEnums.DetectionConfidence.MANUAL,
                    writeJson(reInsp.evidence(), "{}"),
                    DomainEnums.MappingStatus.USER_CONFIRMED,
                    reInsp.sampleRateHz(),
                    reInsp.durationSeconds(),
                    reInsp.audioChannels(),
                    reInsp.coverageStartSeconds(),
                    reInsp.coverageEndSeconds(),
                    resolvedTz,
                    reInsp.clockUncertaintyNote(),
                    reInsp.validationStatus(),
                    writeJson(reInsp.findings(), "[]"),
                    null,
                    actor
            );
            StudyAssetVersionEntity saved = assetVersionRepository.saveAndFlush(mapped);

            mappingDecisionRepository.save(new AssetMappingDecisionEntity(
                    saved.getTenantId(), sessionId, saved.getAssetVersionId(),
                    priorKind, req.streamKind(),
                    req.timestampColumn(), req.measurementColumn(), tz,
                    source, req.rationale(), actor
            ));
            if (session.getClinicalWorkflowStatus() == DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING) {
                session.setClinicalWorkflowStatus(DomainEnums.ClinicalWorkflowStatus.UPLOADED);
                sessionRepository.save(session);
            }
            auditService.record(auth, "ASSET_MAPPING_CONFIRMED", "asset:" + saved.getAssetVersionId() + ":" + req.streamKind(), DomainEnums.AuditOutcome.ALLOW);
            return toAssetVersionResponse(saved);
        });
    }

    public P2Dtos.StudyReadinessResponse getStudyReadiness(UUID sessionId, Authentication auth) {
        return readTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findWithPatientBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            List<StudyAssetVersionEntity> current = assetVersionRepository
                    .findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId);
            List<P2Dtos.StudyAssetVersionResponse> dtos = current.stream().map(this::toAssetVersionResponse).toList();
            auditService.recordIndependent(auth, "STUDY_READINESS_READ", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
            return readinessService.evaluateReadiness(session, current, dtos);
        });
    }

    public P2Dtos.SubmitStudyResponse submitStudyForProcessing(UUID sessionId, Authentication auth) {
        return writeTx.execute(status -> {
            RecordingSessionEntity session = sessionRepository.findLockedBySessionId(sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("SESSION_NOT_FOUND", "Study session not found."));
            requireWritableStudy(session);
            List<StudyAssetVersionEntity> current = assetVersionRepository
                    .findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId);
            List<P2Dtos.StudyAssetVersionResponse> dtos = current.stream().map(this::toAssetVersionResponse).toList();
            P2Dtos.StudyReadinessResponse readiness = readinessService.evaluateReadiness(session, current, dtos);
            if (!readiness.canSubmitForProcessing()) {
                throw new ApiExceptions.ConflictException(
                        "STUDY_NOT_READY",
                        "Study cannot be submitted for processing until all required channels are mapped and validation errors are resolved."
                );
            }
            DomainEnums.ClinicalWorkflowStatus currentWf = session.getClinicalWorkflowStatus();
            if (currentWf != DomainEnums.ClinicalWorkflowStatus.DRAFT
                    && currentWf != DomainEnums.ClinicalWorkflowStatus.UPLOADED
                    && currentWf != DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING) {
                throw new ApiExceptions.ConflictException(
                        "CLINICAL_WORKFLOW_ALREADY_ACTIVE",
                        "Cannot reset clinical workflow state " + currentWf + " back to SUBMITTED_FOR_PROCESSING."
                );
            }
            session.setClinicalWorkflowStatus(DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING);
            RecordingSessionEntity saved = sessionRepository.saveAndFlush(session);
            auditService.record(auth, "STUDY_SUBMITTED_FOR_PROCESSING", "session:" + sessionId, DomainEnums.AuditOutcome.ALLOW);
            return new P2Dtos.SubmitStudyResponse(
                    saved.getSessionId(), saved.getLifecycleStatus(), saved.getClinicalWorkflowStatus(),
                    readiness.technicalReadinessStatus(),
                    "Study submitted for subsequent processing. No AI inference or clinical approval was performed.",
                    Instant.now()
            );
        });
    }

    public DownloadableAsset openAuthorizedDownload(UUID sessionId, UUID assetVersionId, Authentication auth) {
        StudyAssetVersionEntity asset = readTx.execute(status ->
                assetVersionRepository.findByAssetVersionIdAndSession_SessionId(assetVersionId, sessionId)
                        .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("ASSET_VERSION_NOT_FOUND", "Asset version not found."))
        );
        InputStream stream = blobStorage.openReadStream(asset.getStorageUri(), asset.getSha256Hex());
        try {
            String contentType = switch (asset.getDetectedFormat()) {
                case WAV_PCM16, WAV_OTHER -> "audio/wav";
                case CSV -> "text/csv; charset=utf-8";
                case JSON -> "application/json; charset=utf-8";
                default -> "application/octet-stream";
            };
            auditService.recordIndependent(auth, "ASSET_VERSION_DOWNLOAD", "asset:" + assetVersionId, DomainEnums.AuditOutcome.ALLOW);
            return new DownloadableAsset(
                    sanitizeFilename(asset.getOriginalFilename()),
                    contentType,
                    asset.getByteSize(),
                    asset.getSha256Hex(),
                    stream
            );
        } catch (RuntimeException ex) {
            try {
                stream.close();
            } catch (IOException ignored) {
            }
            throw ex;
        }
    }

    private static void requireWritableStudy(RecordingSessionEntity session) {
        if (session.isFinalized()) {
            throw new ApiExceptions.ConflictException("SESSION_ALREADY_FINALIZED", "Cannot modify assets on a finalized study.");
        }
        if (session.getPurgedAt() != null
                || session.getLifecycleStatus() == DomainEnums.SessionLifecycleStatus.FAILED
                || session.getLifecycleStatus() == DomainEnums.SessionLifecycleStatus.ARCHIVED) {
            throw new ApiExceptions.ConflictException("SESSION_NOT_INGESTIBLE", "Cannot modify assets on a purged, failed, or archived study.");
        }
    }

    public static String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) return "recording.bin";
        String base = raw.replace('\\', '/');
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1);
        base = SAFE_FILENAME_CHARS.matcher(base.trim()).replaceAll("_");
        while (base.contains("..")) base = base.replace("..", ".");
        if (base.isBlank() || base.equals(".")) return "recording.bin";
        return truncate(base, 200);
    }

    private static boolean isFormatCompatible(DomainEnums.DetectedFileFormat fmt, DomainEnums.StreamKind kind) {
        if (fmt == null || kind == null) return false;
        return switch (fmt) {
            case WAV_PCM16 -> kind == DomainEnums.StreamKind.RAW_AUDIO_WAV;
            case CSV -> kind == DomainEnums.StreamKind.SPO2_1HZ_CSV || kind == DomainEnums.StreamKind.HR_1HZ_CSV;
            case JSON -> kind == DomainEnums.StreamKind.ANNOTATIONS_JSON;
            case WAV_OTHER, UNKNOWN -> false;
        };
    }

    private static boolean looksLikeRiffWaveHeader(BufferedInputStream in) throws IOException {
        in.mark(16);
        byte[] hdr = new byte[12];
        int total = 0;
        while (total < 12) {
            int r = in.read(hdr, total, 12 - total);
            if (r < 0) break;
            total += r;
        }
        in.reset();
        return total == 12
                && hdr[0] == 'R' && hdr[1] == 'I' && hdr[2] == 'F' && hdr[3] == 'F'
                && hdr[8] == 'W' && hdr[9] == 'A' && hdr[10] == 'V' && hdr[11] == 'E';
    }

    private static String validateOptionalTimezone(String tz) {
        if (tz == null || tz.isBlank()) return null;
        String clean = tz.trim();
        try {
            return ZoneId.of(clean).getId();
        } catch (Exception ex) {
            throw new ApiExceptions.InvalidRequestException("INVALID_TIMEZONE", "Unrecognized IANA timezone identifier.");
        }
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    private P2Dtos.StudyMetadataResponse toMetadataResponse(RecordingSessionEntity s) {
        return new P2Dtos.StudyMetadataResponse(
                s.getSessionId(), s.getPatient().getPatientId(), s.getPatient().getPatientPseudonym(),
                s.getTenantId(), s.getStudyTitle(), s.getStudyType(),
                s.getRecordingStartedAt(), s.getRecordingEndedAt(), s.getRecordingTimezone(),
                readMap(s.getDeviceMetadataJson()), s.getStudyNotes(),
                s.getLifecycleStatus(), s.getClinicalWorkflowStatus(), s.getSyncContract(),
                s.getDurationSeconds(), s.getIngestedAt(), s.getFinalizedAt(),
                s.getUpdatedAt(), s.getUpdatedBySubject()
        );
    }

    private P2Dtos.StudyAssetVersionResponse toAssetVersionResponse(StudyAssetVersionEntity a) {
        return new P2Dtos.StudyAssetVersionResponse(
                a.getAssetVersionId(), a.getSession().getSessionId(), a.getStreamKind(),
                a.getLogicalChannelKey(), a.getVersionNumber(), a.getAssetRole(),
                a.getSourceAssetVersionId(), a.getSupersedesVersionId(),
                readMap(a.getTransformationProvenanceJson()), a.getOriginalFilename(),
                a.getSha256Hex(), a.getByteSize(), a.getDetectedFormat(),
                a.getDetectionConfidence(), readMap(a.getDetectionEvidenceJson()),
                a.getMappingStatus(), a.getSampleRateHz(), a.getDurationSeconds(),
                a.getAudioChannels(), a.getRecordingCoverageStartS(), a.getRecordingCoverageEndS(),
                a.getClockTimezone(), a.getClockUncertaintyNote(), a.getValidationStatus(),
                readFindings(a.getValidationFindingsJson()), a.getUploadedBySubject(),
                a.getCreatedAt(), a.isCurrent()
        );
    }

    private String writeJson(Object obj, String fallback) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception ex) {
            return fallback;
        }
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            Map<String, Object> parsed = objectMapper.readValue(json, MAP_TYPE);
            return parsed != null ? parsed : Map.of();
        } catch (Exception ex) {
            return Map.of();
        }
    }

    private List<P2Dtos.ValidationFinding> readFindings(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<P2Dtos.ValidationFinding> parsed = objectMapper.readValue(json, FINDINGS_TYPE);
            return parsed != null ? parsed : List.of();
        } catch (Exception ex) {
            return List.of();
        }
    }
}
