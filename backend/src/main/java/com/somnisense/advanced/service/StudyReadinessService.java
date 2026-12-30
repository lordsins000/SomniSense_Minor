package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.ModelVersionEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import com.somnisense.advanced.repository.ModelVersionRepository;
import com.somnisense.advanced.web.P2Dtos;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Computes truthful, model-aware study readiness using the active model_versions row.
 * Does NOT assume P6B runtime weight/calibration bundles are provisioned and does NOT execute inference.
 */
@Service
public class StudyReadinessService {

    public static final String P6B_MODEL_TAG = "P6B_Hardened6B_DualPath_PlattCal_v1";
    public static final String RUNTIME_BUNDLE_UNPROVISIONED_NOTE =
            "P6B runtime bundle artifacts (weights/calibrator) are NOT provisioned in this environment; "
                    + "readiness checks validate input file contracts and metadata only (no AI inference executed).";
    public static final String DISCLAIMER =
            "Technical readiness only — separate from doctor approval, clinical review, and patient report release.";

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ModelVersionRepository modelVersionRepository;
    private final ObjectMapper objectMapper;
    private volatile ModelRuntimeReadinessService runtimeReadinessService;

    public StudyReadinessService(ModelVersionRepository modelVersionRepository) {
        this(modelVersionRepository, new ObjectMapper());
    }

    @Autowired
    public StudyReadinessService(ModelVersionRepository modelVersionRepository, ObjectMapper objectMapper) {
        this.modelVersionRepository = modelVersionRepository;
        this.objectMapper = objectMapper;
    }

    @Autowired(required = false)
    public void setRuntimeReadinessService(ModelRuntimeReadinessService runtimeReadinessService) {
        this.runtimeReadinessService = runtimeReadinessService;
    }

    private String extractTimeBase(String evidenceJson) {
        if (evidenceJson == null || evidenceJson.isBlank()) {
            return "UNKNOWN";
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(evidenceJson, MAP_TYPE);
            Object kind = parsed != null ? parsed.get("timeBaseKind") : null;
            return kind instanceof String s && !s.isBlank() ? s : "UNKNOWN";
        } catch (Exception ex) {
            return "UNKNOWN";
        }
    }

    public P2Dtos.ActiveModelInputContractResponse getActiveInputContract() {
        ModelVersionEntity active = modelVersionRepository
                .findFirstByActiveForResearchTrueOrderByCreatedAtDesc()
                .orElse(null);
        String tag = active != null ? active.getModelTag() : P6B_MODEL_TAG;
        String arch = active != null ? active.getArchitecture() : "UNKNOWN";
        String cal = active != null ? active.getCalibrationKind().name() : "UNKNOWN";
        boolean isP6b = P6B_MODEL_TAG.equals(tag);

        List<P2Dtos.ModalityContractEntry> modalities = isP6b
                ? List.of(
                        new P2Dtos.ModalityContractEntry(
                                DomainEnums.StreamKind.SPO2_1HZ_CSV,
                                DomainEnums.ModelInputRequirement.REQUIRED,
                                true,
                                "UTF-8 CSV (timestamp + SpO2 %, ~1 Hz)",
                                "Consumed directly by the configured P6B DualPath model contract."
                        ),
                        new P2Dtos.ModalityContractEntry(
                                DomainEnums.StreamKind.RAW_AUDIO_WAV,
                                DomainEnums.ModelInputRequirement.REQUIRED,
                                true,
                                "RIFF/WAVE PCM16 (1-2 ch, 4-48 kHz)",
                                "Consumed directly by the configured P6B DualPath audio path."
                        ),
                        new P2Dtos.ModalityContractEntry(
                                DomainEnums.StreamKind.HR_1HZ_CSV,
                                DomainEnums.ModelInputRequirement.ACCEPTED_UNUSED,
                                false,
                                "UTF-8 CSV (timestamp + HR bpm, ~1 Hz)",
                                "Accepted and stored with provenance, but NOT consumed by the current P6B inference contract."
                        ),
                        new P2Dtos.ModalityContractEntry(
                                DomainEnums.StreamKind.ANNOTATIONS_JSON,
                                DomainEnums.ModelInputRequirement.OPTIONAL_UNUSED,
                                false,
                                "UTF-8 JSON (object/array with relative timestamps)",
                                "Accepted as supplementary context; NOT part of the current P6B inference contract."
                        )
                )
                : List.of(
                        new P2Dtos.ModalityContractEntry(
                                DomainEnums.StreamKind.SPO2_1HZ_CSV,
                                DomainEnums.ModelInputRequirement.UNVERIFIED,
                                false,
                                "UTF-8 CSV",
                                "Active model contract differs from verified P6B baseline; input requirements must be verified."
                        ),
                        new P2Dtos.ModalityContractEntry(
                                DomainEnums.StreamKind.RAW_AUDIO_WAV,
                                DomainEnums.ModelInputRequirement.UNVERIFIED,
                                false,
                                "RIFF/WAVE PCM16",
                                "Active model contract differs from verified P6B baseline; input requirements must be verified."
                        )
                );

        return new P2Dtos.ActiveModelInputContractResponse(
                tag, arch, cal, active != null, false,
                isP6b ? RUNTIME_BUNDLE_UNPROVISIONED_NOTE : "Active model bundle contract has not been verified in this environment.",
                modalities
        );
    }

    private record LiveRuntimeOverlay(boolean verified, String note) {}

    private LiveRuntimeOverlay resolveLiveRuntime(String expectedModelTag) {
        ModelRuntimeReadinessService svc = this.runtimeReadinessService;
        if (svc == null) {
            return null;
        }
        try {
            ModelRuntimeReadinessService.RuntimeReadinessResponse live = svc.evaluateReadiness();
            boolean tagMatches = live != null && expectedModelTag.equals(live.modelTag());
            boolean verified = tagMatches && live.ready() && live.manifestVerified() && live.executionAllowed();
            String note = tagMatches
                    ? live.message()
                    : "Active model tag differs from live runtime status; fail-closed.";
            return new LiveRuntimeOverlay(verified, note);
        } catch (Exception ex) {
            return new LiveRuntimeOverlay(false, "Live runtime readiness could not be verified; fail-closed.");
        }
    }

    /**
     * Must be invoked outside any open database transaction so no JDBC connection is held across
     * the bounded FastAPI health probe inside {@link ModelRuntimeReadinessService#evaluateReadiness()}.
     */
    public P2Dtos.ActiveModelInputContractResponse getActiveInputContractWithLiveRuntime() {
        P2Dtos.ActiveModelInputContractResponse base = getActiveInputContract();
        LiveRuntimeOverlay overlay = resolveLiveRuntime(base.modelTag());
        if (overlay == null) {
            return base;
        }
        return new P2Dtos.ActiveModelInputContractResponse(
                base.modelTag(), base.architecture(), base.calibrationKind(),
                base.activeForResearch(), overlay.verified(), overlay.note(), base.modalities()
        );
    }

    /**
     * Overlay live runtime verification onto a DB-computed study readiness snapshot outside any DB transaction.
     */
    public P2Dtos.StudyReadinessResponse withLiveRuntime(P2Dtos.StudyReadinessResponse base) {
        if (base == null) {
            return null;
        }
        LiveRuntimeOverlay overlay = resolveLiveRuntime(base.activeModelTag());
        if (overlay == null) {
            return base;
        }
        return new P2Dtos.StudyReadinessResponse(
                base.sessionId(), base.technicalReadinessStatus(), base.lifecycleStatus(),
                base.clinicalWorkflowStatus(), base.canSubmitForProcessing(),
                base.activeModelTag(), overlay.verified(), overlay.note(),
                base.modalities(), base.currentAssets(), base.pendingMappingAssets(),
                base.crossFileAlignmentStatus(), base.crossFileAlignmentNote(),
                base.missingRequiredChannels(), base.findings(), base.disclaimer()
        );
    }

    public P2Dtos.StudyReadinessResponse evaluateReadiness(
            RecordingSessionEntity session,
            List<StudyAssetVersionEntity> currentAssets,
            List<P2Dtos.StudyAssetVersionResponse> currentAssetDtos
    ) {
        P2Dtos.ActiveModelInputContractResponse contract = getActiveInputContract();
        Map<DomainEnums.StreamKind, StudyAssetVersionEntity> byKind = new LinkedHashMap<>();
        List<P2Dtos.StudyAssetVersionResponse> pendingMapping = new ArrayList<>();

        for (int i = 0; i < currentAssets.size(); i++) {
            StudyAssetVersionEntity a = currentAssets.get(i);
            P2Dtos.StudyAssetVersionResponse dto = currentAssetDtos.get(i);
            if (a.getMappingStatus() == DomainEnums.MappingStatus.NEEDS_MAPPING) {
                pendingMapping.add(dto);
            } else if (a.getStreamKind() != null
                    && a.getMappingStatus() != DomainEnums.MappingStatus.REJECTED
                    && a.getMappingStatus() != DomainEnums.MappingStatus.UNSUPPORTED) {
                byKind.put(a.getStreamKind(), a);
            }
        }

        List<P2Dtos.ValidationFinding> findings = new ArrayList<>();
        List<String> missingRequired = new ArrayList<>();
        List<P2Dtos.StudyModalityReadiness> modalityStatuses = new ArrayList<>();
        boolean hasRequiredError = false;
        boolean hasWarning = false;

        for (var mc : contract.modalities()) {
            StudyAssetVersionEntity asset = byKind.get(mc.streamKind());
            boolean present = asset != null;
            boolean mapped = present && (asset.getMappingStatus() == DomainEnums.MappingStatus.AUTO_MAPPED
                    || asset.getMappingStatus() == DomainEnums.MappingStatus.USER_CONFIRMED);
            modalityStatuses.add(new P2Dtos.StudyModalityReadiness(
                    mc.streamKind(), mc.requirement(), present, mapped,
                    present ? asset.getAssetVersionId() : null,
                    present ? asset.getVersionNumber() : null,
                    present ? asset.getValidationStatus() : DomainEnums.ValidationStatus.UNKNOWN,
                    present ? asset.getDurationSeconds() : null,
                    present ? asset.getRecordingCoverageStartS() : null,
                    present ? asset.getRecordingCoverageEndS() : null
            ));
            if (mc.requirement() == DomainEnums.ModelInputRequirement.REQUIRED) {
                if (!present || !mapped) {
                    missingRequired.add(mc.streamKind().name());
                    findings.add(new P2Dtos.ValidationFinding(
                            "MISSING_REQUIRED_" + mc.streamKind().name(),
                            DomainEnums.ValidationStatus.ERROR,
                            mc.streamKind().name(),
                            "Required input " + mc.streamKind().name() + " is missing or awaiting channel mapping.",
                            "Upload the recording or complete guided mapping before submitting."
                    ));
                } else if (asset.getValidationStatus() == DomainEnums.ValidationStatus.ERROR) {
                    hasRequiredError = true;
                    findings.add(new P2Dtos.ValidationFinding(
                            "INVALID_REQUIRED_" + mc.streamKind().name(),
                            DomainEnums.ValidationStatus.ERROR,
                            mc.streamKind().name(),
                            "Required input " + mc.streamKind().name() + " failed validation.",
                            "Review asset findings and upload a corrected version."
                    ));
                } else if (asset.getValidationStatus() == DomainEnums.ValidationStatus.WARNING) {
                    hasWarning = true;
                }
            } else if (present && asset.getValidationStatus() == DomainEnums.ValidationStatus.WARNING) {
                hasWarning = true;
            }
        }

        if (!pendingMapping.isEmpty()) {
            hasWarning = true;
            findings.add(new P2Dtos.ValidationFinding(
                    "AMBIGUOUS_FILES_PENDING_MAPPING",
                    DomainEnums.ValidationStatus.WARNING,
                    "assets",
                    pendingMapping.size() + " uploaded file(s) require manual channel/column confirmation.",
                    "Confirm or reject each ambiguous file before submitting for processing."
            ));
        }

        // Cross-file temporal overlap check (explicit uncertainty; never shifts clocks silently)
        StudyAssetVersionEntity audio = byKind.get(DomainEnums.StreamKind.RAW_AUDIO_WAV);
        StudyAssetVersionEntity spo2 = byKind.get(DomainEnums.StreamKind.SPO2_1HZ_CSV);
        DomainEnums.ValidationStatus alignStatus = DomainEnums.ValidationStatus.UNKNOWN;
        String alignNote = "Both RAW_AUDIO_WAV and SPO2_1HZ_CSV are required to evaluate cross-file coverage overlap.";

        if (audio != null && spo2 != null
                && audio.getRecordingCoverageStartS() != null && audio.getRecordingCoverageEndS() != null
                && spo2.getRecordingCoverageStartS() != null && spo2.getRecordingCoverageEndS() != null) {
            String audioTimeBase = extractTimeBase(audio.getDetectionEvidenceJson());
            String spo2TimeBase = extractTimeBase(spo2.getDetectionEvidenceJson());
            // Only compute direct numeric overlap when both modalities share a compatible relative origin.
            // Never compare 0-based WAV durations directly against TIME_OF_DAY or unanchored ISO instants.
            if (!"RELATIVE_FROM_START".equals(audioTimeBase) || !"RELATIVE_FROM_START".equals(spo2TimeBase)) {
                alignStatus = DomainEnums.ValidationStatus.UNKNOWN;
                alignNote = String.format(java.util.Locale.ROOT,
                        "Time bases differ (%s vs %s; audio %.1f s, SpO2 %.1f s). Confirm shared recording start time/offset — no silent shifting applied.",
                        audioTimeBase, spo2TimeBase,
                        Math.max(0.0, audio.getRecordingCoverageEndS() - audio.getRecordingCoverageStartS()),
                        Math.max(0.0, spo2.getRecordingCoverageEndS() - spo2.getRecordingCoverageStartS()));
                findings.add(new P2Dtos.ValidationFinding(
                        "CROSS_FILE_TIMEBASE_UNVERIFIED", DomainEnums.ValidationStatus.UNKNOWN, "alignment",
                        alignNote, "Verify study start time and clock offsets across devices."
                ));
            } else {
                double overlapStart = Math.max(audio.getRecordingCoverageStartS(), spo2.getRecordingCoverageStartS());
                double overlapEnd = Math.min(audio.getRecordingCoverageEndS(), spo2.getRecordingCoverageEndS());
                double overlap = Math.max(0.0, overlapEnd - overlapStart);
                double minDur = Math.min(
                        Math.max(0.0, audio.getRecordingCoverageEndS() - audio.getRecordingCoverageStartS()),
                        Math.max(0.0, spo2.getRecordingCoverageEndS() - spo2.getRecordingCoverageStartS())
                );
                if (overlap <= 0.0) {
                    alignStatus = DomainEnums.ValidationStatus.ERROR;
                    alignNote = "Relative recording timelines do not overlap. Confirm clock offsets; no silent shifting was applied.";
                    hasRequiredError = true;
                    findings.add(new P2Dtos.ValidationFinding(
                            "CROSS_FILE_NO_OVERLAP", DomainEnums.ValidationStatus.ERROR, "alignment",
                            alignNote, "Verify study start time/timezone or upload aligned exports."
                    ));
                } else if (minDur > 0.0 && (overlap / minDur) < 0.80) {
                    alignStatus = DomainEnums.ValidationStatus.WARNING;
                    alignNote = String.format(java.util.Locale.ROOT,
                            "Relative overlap is %.1f s (%.0f%% of shorter stream). Confirm clock offset if devices started independently.",
                            overlap, 100.0 * overlap / minDur);
                    hasWarning = true;
                    findings.add(new P2Dtos.ValidationFinding(
                            "CROSS_FILE_PARTIAL_OVERLAP", DomainEnums.ValidationStatus.WARNING, "alignment",
                            alignNote, "Review start timestamps and device metadata."
                    ));
                } else if (audio.getClockTimezone() == null || spo2.getClockTimezone() == null) {
                    alignStatus = DomainEnums.ValidationStatus.UNKNOWN;
                    alignNote = String.format(java.util.Locale.ROOT,
                            "Relative timelines overlap (%.1f s), but wall-clock timezone/offset is absent in at least one file.",
                            overlap);
                    findings.add(new P2Dtos.ValidationFinding(
                            "CROSS_FILE_CLOCK_OFFSET_UNKNOWN", DomainEnums.ValidationStatus.UNKNOWN, "alignment",
                            alignNote, "Record timezone/start metadata if correlating across independent recorders."
                    ));
                } else {
                    alignStatus = DomainEnums.ValidationStatus.PASS;
                    alignNote = String.format(java.util.Locale.ROOT, "Relative timelines overlap by %.1f s.", overlap);
                }
            }
        }

        DomainEnums.TechnicalReadinessStatus readiness;
        boolean canSubmit;
        if (hasRequiredError) {
            readiness = DomainEnums.TechnicalReadinessStatus.BLOCKED;
            canSubmit = false;
        } else if (!missingRequired.isEmpty() || !pendingMapping.isEmpty()) {
            readiness = DomainEnums.TechnicalReadinessStatus.INCOMPLETE;
            canSubmit = false;
        } else if (hasWarning) {
            readiness = DomainEnums.TechnicalReadinessStatus.READY_WITH_WARNINGS;
            canSubmit = true;
        } else {
            readiness = DomainEnums.TechnicalReadinessStatus.READY_FOR_PROCESSING;
            canSubmit = true;
        }

        return new P2Dtos.StudyReadinessResponse(
                session.getSessionId(),
                readiness,
                session.getLifecycleStatus(),
                session.getClinicalWorkflowStatus(),
                canSubmit,
                contract.modelTag(),
                contract.runtimeBundleVerified(),
                contract.runtimeBundleNote(),
                modalityStatuses,
                currentAssetDtos,
                pendingMapping,
                alignStatus,
                alignNote,
                missingRequired,
                findings,
                DISCLAIMER
        );
    }
}
