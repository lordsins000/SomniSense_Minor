package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.config.AppProperties;
import com.somnisense.advanced.domain.AssetMappingDecisionEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.ModelVersionEntity;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import com.somnisense.advanced.repository.AssetMappingDecisionRepository;
import com.somnisense.advanced.repository.ModelVersionRepository;
import com.somnisense.advanced.repository.RecordingSessionRepository;
import com.somnisense.advanced.repository.StudyAssetVersionRepository;
import com.somnisense.advanced.security.SessionAccessGuard;
import com.somnisense.advanced.security.StreamUploadAuthorizationFilter;
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.RecordingInspectorService;
import com.somnisense.advanced.service.StudyAssetService;
import com.somnisense.advanced.service.StudyReadinessService;
import com.somnisense.advanced.storage.BlobStoragePort;
import com.somnisense.advanced.storage.LocalFilesystemBlobStorageAdapter;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P2Dtos;
import com.somnisense.advanced.web.StudyAssetController;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;
import org.mockito.ArgumentCaptor;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;

class P2StudyUploadAndVersioningTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RecordingInspectorService inspector = new RecordingInspectorService(objectMapper);

    private static byte[] buildWavBytes(int audioFormat, int channels, int sampleRate, int bitsPerSample, int frames) {
        int blockAlign = channels * (bitsPerSample / 8);
        int byteRate = sampleRate * blockAlign;
        int dataSize = frames * blockAlign;
        ByteBuffer bb = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        bb.putInt(36 + dataSize);
        bb.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        bb.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        bb.putInt(16);
        bb.putShort((short) audioFormat);
        bb.putShort((short) channels);
        bb.putInt(sampleRate);
        bb.putInt(byteRate);
        bb.putShort((short) blockAlign);
        bb.putShort((short) bitsPerSample);
        bb.put("data".getBytes(StandardCharsets.US_ASCII));
        bb.putInt(dataSize);
        return bb.array();
    }

    private static Authentication staffAuth(String subject) {
        return new UsernamePasswordAuthenticationToken(subject, "n/a",
                List.of(new SimpleGrantedAuthority("ROLE_researcher_analyst")));
    }

    @Test
    void inspectorDetectsPcm16WavAndRejectsNonPcm16AndTruncatedAndBinaryMagic() throws Exception {
        // Valid mono PCM16 WAV (16 kHz, 2 seconds)
        Path validWav = tempDir.resolve("arbitrary_file_name.bin");
        Files.write(validWav, buildWavBytes(1, 1, 16000, 16, 32000));
        var ok = inspector.inspectFile(validWav);
        assertThat(ok.detectedFormat()).isEqualTo(DomainEnums.DetectedFileFormat.WAV_PCM16);
        assertThat(ok.suggestedStreamKind()).isEqualTo(DomainEnums.StreamKind.RAW_AUDIO_WAV);
        assertThat(ok.detectionConfidence()).isEqualTo(DomainEnums.DetectionConfidence.HIGH);
        assertThat(ok.mappingStatus()).isEqualTo(DomainEnums.MappingStatus.AUTO_MAPPED);
        assertThat(ok.sampleRateHz()).isEqualTo(16000);
        assertThat(ok.audioChannels()).isEqualTo(1);
        assertThat(ok.durationSeconds()).isEqualTo(2.0);
        assertThat(ok.findings()).anyMatch(f -> "AUDIO_CLOCK_OFFSET_UNKNOWN".equals(f.code()));

        // Non-PCM16 WAV (IEEE float format = 3)
        Path floatWav = tempDir.resolve("float.wav");
        Files.write(floatWav, buildWavBytes(3, 1, 16000, 32, 16000));
        var badFmt = inspector.inspectFile(floatWav);
        assertThat(badFmt.detectedFormat()).isEqualTo(DomainEnums.DetectedFileFormat.WAV_OTHER);
        assertThat(badFmt.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(badFmt.mappingStatus()).isEqualTo(DomainEnums.MappingStatus.REJECTED);

        // Truncated WAV
        Path truncWav = tempDir.resolve("trunc.wav");
        byte[] full = buildWavBytes(1, 1, 16000, 16, 16000);
        byte[] half = new byte[100];
        System.arraycopy(full, 0, half, 0, 100);
        Files.write(truncWav, half);
        assertThat(inspector.inspectFile(truncWav).validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);

        // Fake PDF renamed .csv -> rejected by magic bytes
        Path fakePdf = tempDir.resolve("spo2_2026-12-24.csv");
        Files.write(fakePdf, "%PDF-1.7\nfake".getBytes(StandardCharsets.US_ASCII));
        var rejected = inspector.inspectFile(fakePdf);
        assertThat(rejected.detectedFormat()).isEqualTo(DomainEnums.DetectedFileFormat.UNKNOWN);
        assertThat(rejected.mappingStatus()).isEqualTo(DomainEnums.MappingStatus.UNSUPPORTED);
    }

    @Test
    void inspectorDetectsCsvChannelsMidnightRolloverIsoOffsetGapsAndAmbiguityWithoutFilenameHints() throws Exception {
        // Unambiguous SpO2 CSV with random filename
        Path spo2 = tempDir.resolve("device_export_xyz.txt");
        Files.writeString(spo2, "t_rel_s,spo2_pct\n0,97\n1,96\n2,95\n3,94\n");
        var rSpo2 = inspector.inspectFile(spo2);
        assertThat(rSpo2.suggestedStreamKind()).isEqualTo(DomainEnums.StreamKind.SPO2_1HZ_CSV);
        assertThat(rSpo2.detectionConfidence()).isEqualTo(DomainEnums.DetectionConfidence.HIGH);
        assertThat(rSpo2.mappingStatus()).isEqualTo(DomainEnums.MappingStatus.AUTO_MAPPED);
        assertThat(rSpo2.coverageStartSeconds()).isEqualTo(0.0);
        assertThat(rSpo2.coverageEndSeconds()).isEqualTo(3.0);

        // Unambiguous HR CSV
        Path hr = tempDir.resolve("export_002.csv");
        Files.writeString(hr, "elapsed_s,heart_rate_bpm\n0,62\n1,64\n2,63\n");
        var rHr = inspector.inspectFile(hr);
        assertThat(rHr.suggestedStreamKind()).isEqualTo(DomainEnums.StreamKind.HR_1HZ_CSV);
        assertThat(rHr.mappingStatus()).isEqualTo(DomainEnums.MappingStatus.AUTO_MAPPED);

        // Ambiguous CSV with generic columns -> NEEDS_MAPPING
        Path ambig = tempDir.resolve("spo2_definitely.csv");
        Files.writeString(ambig, "col_a,col_b,col_c\n0,95,62\n1,96,63\n");
        var rAmbig = inspector.inspectFile(ambig);
        assertThat(rAmbig.suggestedStreamKind()).isNull();
        assertThat(rAmbig.detectionConfidence()).isEqualTo(DomainEnums.DetectionConfidence.AMBIGUOUS);
        assertThat(rAmbig.mappingStatus()).isEqualTo(DomainEnums.MappingStatus.NEEDS_MAPPING);

        // Midnight rollover + duplicate + gap + missing value
        Path rollover = tempDir.resolve("overnight.csv");
        Files.writeString(rollover, "time,spo2\n23:59:58,97\n23:59:59,96\n23:59:59,NaN\n00:00:05,95\n");
        var rRoll = inspector.inspectFile(rollover);
        assertThat(rRoll.csvTimingSummary().midnightRolloverDetected()).isTrue();
        assertThat(rRoll.csvTimingSummary().duplicateTimestampCount()).isEqualTo(1);
        assertThat(rRoll.csvTimingSummary().missingValueCount()).isEqualTo(1);
        assertThat(rRoll.csvTimingSummary().gapCount()).isGreaterThanOrEqualTo(1);
        assertThat(rRoll.durationSeconds()).isEqualTo(7.0);

        // ISO-8601 offset preserved & out-of-order detected (not masked to duplicate!)
        Path iso = tempDir.resolve("iso.csv");
        Files.writeString(iso, "timestamp,spo2\n2026-12-24T22:00:00+05:30,97\n2026-12-24T21:59:59+05:30,96\n2026-12-24T22:00:02+05:30,95\n");
        var rIso = inspector.inspectFile(iso);
        assertThat(rIso.clockTimezone()).isEqualTo("+05:30");
        assertThat(rIso.csvTimingSummary().outOfOrderTimestampCount()).isEqualTo(1);
        assertThat(rIso.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
    }

    @Test
    void inspectorValidatesJsonAnnotationsAndFlagsNegativeTimestamps() throws Exception {
        Path good = tempDir.resolve("notes.json");
        Files.writeString(good, "[{\"onset_rel_s\":10.0,\"offset_rel_s\":25.0,\"label\":\"event\"}]");
        var rGood = inspector.inspectFile(good);
        assertThat(rGood.detectedFormat()).isEqualTo(DomainEnums.DetectedFileFormat.JSON);
        assertThat(rGood.suggestedStreamKind()).isEqualTo(DomainEnums.StreamKind.ANNOTATIONS_JSON);
        assertThat(rGood.mappingStatus()).isEqualTo(DomainEnums.MappingStatus.AUTO_MAPPED);

        Path bad = tempDir.resolve("bad_notes.json");
        Files.writeString(bad, "[{\"onset_rel_s\":-5.0}]");
        assertThat(inspector.inspectFile(bad).validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
    }

    @Test
    void modelAwareInputContractAndReadinessReflectP6bAndSeparateClinicalStatus() {
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        ModelVersionEntity p6b = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG,
                "CausalCNN1D+DualPath",
                DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), "manifest.json", true
        );
        when(modelRepo.findFirstByActiveForResearchTrueOrderByCreatedAtDesc()).thenReturn(Optional.of(p6b));
        StudyReadinessService readiness = new StudyReadinessService(modelRepo);

        var contract = readiness.getActiveInputContract();
        assertThat(contract.modelTag()).isEqualTo(StudyReadinessService.P6B_MODEL_TAG);
        assertThat(contract.runtimeBundleVerified()).isFalse();
        assertThat(contract.modalities()).anySatisfy(m -> {
            assertThat(m.streamKind()).isEqualTo(DomainEnums.StreamKind.SPO2_1HZ_CSV);
            assertThat(m.requirement()).isEqualTo(DomainEnums.ModelInputRequirement.REQUIRED);
            assertThat(m.consumedByActiveModel()).isTrue();
        });
        assertThat(contract.modalities()).anySatisfy(m -> {
            assertThat(m.streamKind()).isEqualTo(DomainEnums.StreamKind.HR_1HZ_CSV);
            assertThat(m.requirement()).isEqualTo(DomainEnums.ModelInputRequirement.ACCEPTED_UNUSED);
            assertThat(m.consumedByActiveModel()).isFalse();
        });

        UUID tenantId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_1234", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", UUID.randomUUID());

        // Missing required inputs -> INCOMPLETE
        var inc = readiness.evaluateReadiness(session, List.of(), List.of());
        assertThat(inc.technicalReadinessStatus()).isEqualTo(DomainEnums.TechnicalReadinessStatus.INCOMPLETE);
        assertThat(inc.canSubmitForProcessing()).isFalse();

        // Non-overlapping audio & SpO2 (both RELATIVE_FROM_START) -> BLOCKED
        String relEvidence = "{\"timeBaseKind\":\"RELATIVE_FROM_START\"}";
        var audio = new StudyAssetVersionEntity(tenantId, session, DomainEnums.StreamKind.RAW_AUDIO_WAV, "RAW_AUDIO_WAV",
                1, DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "a.wav", "k1", "a".repeat(64), 100L,
                DomainEnums.DetectedFileFormat.WAV_PCM16, DomainEnums.DetectionConfidence.HIGH, relEvidence,
                DomainEnums.MappingStatus.AUTO_MAPPED, 16000, 10.0, 1, 0.0, 10.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        var spo2 = new StudyAssetVersionEntity(tenantId, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV",
                1, DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "s.csv", "k2", "b".repeat(64), 100L,
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.HIGH, relEvidence,
                DomainEnums.MappingStatus.AUTO_MAPPED, 1, 10.0, null, 50.0, 60.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        var dtoA = mock(P2Dtos.StudyAssetVersionResponse.class);
        var dtoS = mock(P2Dtos.StudyAssetVersionResponse.class);
        var blocked = readiness.evaluateReadiness(session, List.of(audio, spo2), List.of(dtoA, dtoS));
        assertThat(blocked.technicalReadinessStatus()).isEqualTo(DomainEnums.TechnicalReadinessStatus.BLOCKED);
        assertThat(blocked.crossFileAlignmentStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(blocked.canSubmitForProcessing()).isFalse();

        // Overlapping with UTC timezone -> READY_FOR_PROCESSING (clinicalWorkflowStatus remains DRAFT)
        var spo2Aligned = new StudyAssetVersionEntity(tenantId, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV",
                1, DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "s2.csv", "k3", "c".repeat(64), 100L,
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.HIGH, relEvidence,
                DomainEnums.MappingStatus.AUTO_MAPPED, 1, 10.0, null, 0.0, 10.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        var ready = readiness.evaluateReadiness(session, List.of(audio, spo2Aligned), List.of(dtoA, dtoS));
        assertThat(ready.technicalReadinessStatus()).isEqualTo(DomainEnums.TechnicalReadinessStatus.READY_FOR_PROCESSING);
        assertThat(ready.clinicalWorkflowStatus()).isEqualTo(DomainEnums.ClinicalWorkflowStatus.DRAFT);
        assertThat(ready.canSubmitForProcessing()).isTrue();

        // Mismatched time bases (RELATIVE_FROM_START WAV vs TIME_OF_DAY SpO2) -> UNKNOWN (not BLOCKED, not silently shifted)
        var spo2Tod = new StudyAssetVersionEntity(tenantId, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV",
                1, DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "s3.csv", "k4", "d".repeat(64), 100L,
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.HIGH, "{\"timeBaseKind\":\"TIME_OF_DAY\"}",
                DomainEnums.MappingStatus.AUTO_MAPPED, 1, 10.0, null, 82800.0, 82810.0, null, null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        var mismatch = readiness.evaluateReadiness(session, List.of(audio, spo2Tod), List.of(dtoA, dtoS));
        assertThat(mismatch.crossFileAlignmentStatus()).isEqualTo(DomainEnums.ValidationStatus.UNKNOWN);
        assertThat(mismatch.technicalReadinessStatus()).isNotEqualTo(DomainEnums.TechnicalReadinessStatus.BLOCKED);
        assertThat(mismatch.findings()).anyMatch(f -> "CROSS_FILE_TIMEBASE_UNVERIFIED".equals(f.code()));
    }

    @Test
    void multiFileUploadCreatesImmutableVersionsSupersedesSafelyAndSanitizesFilenames() throws Exception {
        assertThat(StudyAssetService.sanitizeFilename("../../etc/passwd")).isEqualTo("passwd");
        assertThat(StudyAssetService.sanitizeFilename("C:\\secret\\evil..name?.csv")).isEqualTo("evil.name_.csv");

        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_2222", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);

        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        AssetMappingDecisionRepository decisionRepo = mock(AssetMappingDecisionRepository.class);
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        AuditService audit = mock(AuditService.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(assetRepo.saveAndFlush(any(StudyAssetVersionEntity.class))).thenAnswer(inv -> {
            StudyAssetVersionEntity e = inv.getArgument(0);
            if (e.getAssetVersionId() == null) ReflectionTestUtils.setField(e, "assetVersionId", UUID.randomUUID());
            return e;
        });

        AppProperties props = new AppProperties(
                new AppProperties.StorageProperties(tempDir.resolve("blob_store").toString(), 10_000_000L, 1_000_000L),
                new AppProperties.SecurityProperties(false, null), null, null
        );
        LocalFilesystemBlobStorageAdapter storage = new LocalFilesystemBlobStorageAdapter(props);
        StudyAssetService service = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, storage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );

        Authentication auth = staffAuth("staff-1");
        MockMultipartFile spo2V1 = new MockMultipartFile("files", "../../spo2_v1.csv", "text/csv",
                "t_rel_s,spo2\n0,97\n1,96\n".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile wavFile = new MockMultipartFile("files", "audio.wav", "audio/wav",
                buildWavBytes(1, 1, 16000, 16, 16000));
        MockMultipartFile badPdf = new MockMultipartFile("files", "doc.pdf", "application/pdf",
                "%PDF-1.7\nnope".getBytes(StandardCharsets.US_ASCII));

        var batch1 = service.uploadMultipleAssets(sessionId, List.of(spo2V1, wavFile, badPdf), "idem-1", auth);
        assertThat(batch1.totalFiles()).isEqualTo(3);
        assertThat(batch1.acceptedCount()).isEqualTo(2);
        assertThat(batch1.rejectedCount()).isEqualTo(1);
        assertThat(batch1.results().get(0).assetVersion().originalFilename()).isEqualTo("spo2_v1.csv");
        assertThat(batch1.results().get(0).assetVersion().versionNumber()).isEqualTo(1);

        // Replacing SpO2 with new bytes creates v2 superseding v1 without overwriting v1
        StudyAssetVersionEntity v1Entity = new StudyAssetVersionEntity(
                tenantId, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV", 1,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "spo2_v1.csv", "k1",
                batch1.results().get(0).assetVersion().sha256Hex(), 20L,
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.HIGH, "{}",
                DomainEnums.MappingStatus.AUTO_MAPPED, 1, 1.0, null, 0.0, 1.0, null, null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        UUID v1Id = UUID.randomUUID();
        ReflectionTestUtils.setField(v1Entity, "assetVersionId", v1Id);
        when(assetRepo.findFirstBySession_SessionIdAndLogicalChannelKeyAndCurrentTrue(sessionId, "SPO2_1HZ_CSV"))
                .thenReturn(Optional.of(v1Entity));
        when(assetRepo.findMaxVersionNumber(sessionId, "SPO2_1HZ_CSV")).thenReturn(1);

        MockMultipartFile spo2V2 = new MockMultipartFile("files", "spo2_v2.csv", "text/csv",
                "t_rel_s,spo2\n0,98\n1,97\n2,96\n".getBytes(StandardCharsets.UTF_8));
        var batch2 = service.uploadMultipleAssets(sessionId, List.of(spo2V2), null, auth);
        assertThat(batch2.acceptedCount()).isEqualTo(1);
        var v2 = batch2.results().get(0).assetVersion();
        assertThat(v2.versionNumber()).isEqualTo(2);
        assertThat(v2.supersedesVersionId()).isEqualTo(v1Id);
        assertThat(v1Entity.isCurrent()).isFalse();

        // Metadata validation rejects invalid timezone and inverted time range
        assertThatThrownBy(() -> service.updateStudyMetadata(
                sessionId,
                new P2Dtos.UpdateStudyMetadataRequest("Title", DomainEnums.StudyType.HOME_SLEEP_TEST,
                        Instant.parse("2026-12-24T23:00:00Z"), Instant.parse("2026-12-24T22:00:00Z"), "UTC", null, null),
                auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("INVALID_RECORDING_TIME_RANGE");

        assertThatThrownBy(() -> service.updateStudyMetadata(
                sessionId,
                new P2Dtos.UpdateStudyMetadataRequest("Title", DomainEnums.StudyType.HOME_SLEEP_TEST,
                        null, null, "Not/A_Zone", null, null),
                auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .satisfies(e -> {
                    assertThat(((ApiExceptions.ApiProblemException) e).getErrorCode()).isEqualTo("INVALID_TIMEZONE");
                    assertThat(e.getMessage()).doesNotContain("Not/A_Zone");
                });
    }

    @Test
    void confirmMappingCreatesNewImmutableVersionRejectsCrossFormatAndInvalidColumns() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID sourceId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_3333", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);

        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        AssetMappingDecisionRepository decisionRepo = mock(AssetMappingDecisionRepository.class);
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        AuditService audit = mock(AuditService.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(assetRepo.saveAndFlush(any(StudyAssetVersionEntity.class))).thenAnswer(inv -> {
            StudyAssetVersionEntity e = inv.getArgument(0);
            if (e.getAssetVersionId() == null) ReflectionTestUtils.setField(e, "assetVersionId", UUID.randomUUID());
            return e;
        });

        AppProperties props = new AppProperties(
                new AppProperties.StorageProperties(tempDir.resolve("blob_map").toString(), 10_000_000L, 1_000_000L),
                new AppProperties.SecurityProperties(false, null), null, null
        );
        LocalFilesystemBlobStorageAdapter storage = new LocalFilesystemBlobStorageAdapter(props);
        byte[] csvBytes = "col_a,col_b\n0,97\n1,96\n2,95\n".getBytes(StandardCharsets.UTF_8);
        var staged = storage.stageValidatedStream(new ByteArrayInputStream(csvBytes), 1_000_000L, p -> 1);
        String key = LocalFilesystemBlobStorageAdapter.buildLogicalKey(sessionId, sourceId, "UNMAPPED_abc");
        storage.commitStagedBlob(staged, key);

        StudyAssetVersionEntity unmapped = new StudyAssetVersionEntity(
                tenantId, session, null, "UNMAPPED_abc", 1,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "ambig.csv", key,
                staged.sha256Hex(), staged.byteSize(),
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.AMBIGUOUS, "{}",
                DomainEnums.MappingStatus.NEEDS_MAPPING, null, null, null, null, null, null, null,
                DomainEnums.ValidationStatus.WARNING, "[]", null, "staff-1");
        ReflectionTestUtils.setField(unmapped, "assetVersionId", sourceId);
        when(assetRepo.findByAssetVersionIdAndSession_SessionId(sourceId, sessionId)).thenReturn(Optional.of(unmapped));

        StudyAssetService service = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, storage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );
        Authentication auth = staffAuth("staff-1");

        // Cross-format override rejected (CSV -> RAW_AUDIO_WAV)
        assertThatThrownBy(() -> service.confirmMapping(
                sessionId, sourceId,
                new P2Dtos.ConfirmAssetMappingRequest(DomainEnums.StreamKind.RAW_AUDIO_WAV, null, null, null, null),
                auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("INCOMPATIBLE_FORMAT_FOR_CHANNEL");

        // Non-existent override column rejected
        assertThatThrownBy(() -> service.confirmMapping(
                sessionId, sourceId,
                new P2Dtos.ConfirmAssetMappingRequest(DomainEnums.StreamKind.SPO2_1HZ_CSV, "missing_ts", "col_b", null, null),
                auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("INVALID_COLUMN_MAPPING");

        // Valid mapping creates a NEW immutable row on SPO2_1HZ_CSV, leaves original logicalChannelKey untouched
        var confirmed = service.confirmMapping(
                sessionId, sourceId,
                new P2Dtos.ConfirmAssetMappingRequest(DomainEnums.StreamKind.SPO2_1HZ_CSV, "col_a", "col_b", "UTC", "Verified"),
                auth);
        assertThat(confirmed.assetVersionId()).isNotEqualTo(sourceId);
        assertThat(confirmed.logicalChannelKey()).isEqualTo("SPO2_1HZ_CSV");
        assertThat(confirmed.versionNumber()).isEqualTo(1);
        assertThat(confirmed.sourceAssetVersionId()).isEqualTo(sourceId);
        assertThat(confirmed.durationSeconds()).isEqualTo(2.0);
        assertThat(confirmed.clockTimezone()).isEqualTo("UTC");
        assertThat(confirmed.detectionEvidence()).containsEntry("timeBaseKind", "RELATIVE_FROM_START");
        assertThat(unmapped.getLogicalChannelKey()).isEqualTo("UNMAPPED_abc");
        assertThat(unmapped.isCurrent()).isFalse();
        verify(decisionRepo).save(any(AssetMappingDecisionEntity.class));
    }

    @Test
    void uploadCleansCommittedBlobOnSaveFailureAndRejectsOversizedIdempotencyKey() {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_4444", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);

        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        AssetMappingDecisionRepository decisionRepo = mock(AssetMappingDecisionRepository.class);
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        BlobStoragePort blobStorage = mock(BlobStoragePort.class);
        AuditService audit = mock(AuditService.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(blobStorage.stageValidatedStream(any(), any(Long.class), any())).thenAnswer(inv -> {
            Path p = tempDir.resolve("fake_stage.csv");
            Files.writeString(p, "t_rel_s,spo2\n0,97\n1,96\n");
            BlobStoragePort.ValidatedMetaExtractor ext = inv.getArgument(2);
            ext.validateAndExtractSampleRateHz(p);
            return new BlobStoragePort.StagedBlob(p, "e".repeat(64), 20L, 1);
        });
        when(assetRepo.saveAndFlush(any())).thenThrow(new IllegalStateException("Simulated DB failure"));

        AppProperties props = new AppProperties(
                new AppProperties.StorageProperties(tempDir.resolve("blob_fail").toString(), 10_000_000L, 1_000_000L),
                new AppProperties.SecurityProperties(false, null), null, null
        );
        StudyAssetService service = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, blobStorage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );
        Authentication auth = staffAuth("staff-1");
        MockMultipartFile file = new MockMultipartFile("files", "spo2.csv", "text/csv",
                "t_rel_s,spo2\n0,97\n1,96\n".getBytes(StandardCharsets.UTF_8));

        // Oversized idempotency key rejected without silent truncation
        assertThatThrownBy(() -> service.uploadMultipleAssets(sessionId, List.of(file), "k".repeat(121), auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("INVALID_IDEMPOTENCY_KEY");

        // Orphan committed blob deleted when saveAndFlush throws after commitStagedBlob
        assertThatThrownBy(() -> service.uploadMultipleAssets(sessionId, List.of(file), "ok-key", auth))
                .isInstanceOf(IllegalStateException.class);
        verify(blobStorage).commitStagedBlob(any(), any());
        verify(blobStorage).deleteCommittedBlob(any());
        verify(blobStorage).discardStagedBlob(any());
    }

    @Test
    void inspectorEnforcesCsvColumnCapAndLineLengthBound() throws Exception {
        StringBuilder wideHeader = new StringBuilder("t_rel_s");
        for (int i = 0; i < 130; i++) wideHeader.append(",c").append(i);
        Path wideCsv = tempDir.resolve("wide.csv");
        Files.writeString(wideCsv, wideHeader + "\n" + "0" + ",1".repeat(130) + "\n");
        var rWide = inspector.inspectFile(wideCsv);
        assertThat(rWide.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rWide.findings()).anyMatch(f -> "CSV_TOO_MANY_COLUMNS".equals(f.code()));

        Path longLineCsv = tempDir.resolve("longline.csv");
        Files.writeString(longLineCsv, "t_rel_s,spo2\n0," + "9".repeat(70_000) + "\n");
        var rLong = inspector.inspectFile(longLineCsv);
        assertThat(rLong.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rLong.findings()).anyMatch(f -> "CSV_LINE_TOO_LONG".equals(f.code()));
        assertThat(rLong.findings()).noneMatch(f -> "CSV_ENCODING_ERROR".equals(f.code()));
    }

    @Test
    void inspectorHandlesNestedJsonEventsAndDoesNotLeakFieldNameAcrossContainers() throws Exception {
        // Trailing negative number inside root array must NOT inherit currentField='t_rel_s'
        Path mixedArr = tempDir.resolve("mixed_arr.json");
        Files.writeString(mixedArr, "[{\"t_rel_s\": 10.0, \"meta\": {\"id\": 2}}, -5]");
        var rMixed = inspector.inspectFile(mixedArr);
        assertThat(rMixed.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.PASS);
        assertThat(rMixed.findings()).noneMatch(f -> "JSON_INVALID_TIMESTAMP".equals(f.code()));
        assertThat(rMixed.evidence()).containsEntry("eventCount", 1L);

        // Object root with nested events array & metadata sub-objects counts only actual event objects
        Path nestedObj = tempDir.resolve("nested_obj.json");
        Files.writeString(nestedObj,
                "{\"study_meta\":{\"id\":1,\"nested\":{\"x\":2}},\"events\":["
                        + "{\"onset_rel_s\":12.0,\"offset_rel_s\":20.0,\"meta\":{\"scorer\":\"a\"}},"
                        + "{\"onset_rel_s\":35.0,\"offset_rel_s\":42.0,\"label\":\"apnea\"}"
                        + "]}");
        var rNested = inspector.inspectFile(nestedObj);
        assertThat(rNested.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.PASS);
        assertThat(rNested.coverageStartSeconds()).isEqualTo(12.0);
        assertThat(rNested.coverageEndSeconds()).isEqualTo(42.0);
        assertThat(rNested.evidence()).containsEntry("eventCount", 2L);

        // Root object directly containing a relative timestamp counts as 1 event
        Path rootEvent = tempDir.resolve("root_event.json");
        Files.writeString(rootEvent, "{\"onset_rel_s\": 5.0, \"label\": \"single\"}");
        var rRoot = inspector.inspectFile(rootEvent);
        assertThat(rRoot.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.PASS);
        assertThat(rRoot.evidence()).containsEntry("eventCount", 1L);
    }

    @Test
    void inspectorPreservesTrailingTabsHandlesBareCrAndFlagsInvalidTimestamps() throws Exception {
        // Trailing tab yields an empty 3rd column rather than being stripped as line ending
        Path trailingTab = tempDir.resolve("trailing_tab.tsv");
        Files.writeString(trailingTab, "t_rel_s\tspo2\tnote\n0\t97\t\n1\t96\t\n2\t95\t\n");
        var rTab = inspector.inspectFile(trailingTab);
        assertThat(rTab.csvTimingSummary().delimiter()).isEqualTo("TAB");
        assertThat(rTab.csvTimingSummary().malformedRowCount()).isZero();
        assertThat(rTab.csvTimingSummary().rowCount()).isEqualTo(3);

        // Bare carriage return (\r) separates rows cleanly without concatenation
        Path bareCr = tempDir.resolve("bare_cr.csv");
        Files.writeString(bareCr, "t_rel_s,spo2\r0,97\r1,96\r2,95\r");
        var rCr = inspector.inspectFile(bareCr);
        assertThat(rCr.validationStatus()).isNotEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rCr.csvTimingSummary().rowCount()).isEqualTo(3);
        assertThat(rCr.durationSeconds()).isEqualTo(2.0);

        // Malformed timestamp in Pass 2 emits CSV_INVALID_TIMESTAMPS ERROR
        Path badTs = tempDir.resolve("bad_ts.csv");
        Files.writeString(badTs, "t_rel_s,spo2\n0,97\nnot_a_time,96\n2,95\n");
        var rBadTs = inspector.inspectFile(badTs);
        assertThat(rBadTs.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rBadTs.findings()).anyMatch(f -> "CSV_INVALID_TIMESTAMPS".equals(f.code()));
    }

    @Test
    void uploadEnforcesEarlyNonWavSizeCapIdempotencyReplayAndRejectsBadKeyChars() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_5555", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);

        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        AssetMappingDecisionRepository decisionRepo = mock(AssetMappingDecisionRepository.class);
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        BlobStoragePort blobStorage = mock(BlobStoragePort.class);
        AuditService audit = mock(AuditService.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));

        AppProperties props = new AppProperties(
                new AppProperties.StorageProperties(tempDir.resolve("blob_cap").toString(), 50_000_000L, 1_024L),
                new AppProperties.SecurityProperties(false, null), null, null
        );
        StudyAssetService service = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, blobStorage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );
        Authentication auth = staffAuth("staff-1");

        // Invalid characters in Idempotency-Key rejected
        MockMultipartFile smallCsv = new MockMultipartFile("files", "spo2.csv", "text/csv",
                "t_rel_s,spo2\n0,97\n1,96\n".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> service.uploadMultipleAssets(sessionId, List.of(smallCsv), "bad key;drop", auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("INVALID_IDEMPOTENCY_KEY");

        // Early non-WAV size cap passes maxTextAssetBytes (1024), NOT maxAudioBytes (50_000_000)
        when(blobStorage.stageValidatedStream(any(), any(Long.class), any()))
                .thenThrow(new ApiExceptions.PayloadTooLargeException("Stream exceeds maximum allowed byte limit."));
        var respCap = service.uploadMultipleAssets(sessionId, List.of(smallCsv), "valid-key-1", auth);
        ArgumentCaptor<Long> maxCap = ArgumentCaptor.forClass(Long.class);
        verify(blobStorage).stageValidatedStream(any(), maxCap.capture(), any());
        assertThat(maxCap.getValue()).isEqualTo(1_024L);
        assertThat(respCap.rejectedCount()).isEqualTo(1);

        // Idempotency replay returns DUPLICATE_REPLAY when SHA-256 matches, and 409 conflict when payload differs
        byte[] matchingCsv = "t_rel_s,spo2\n0,97\n1,96\n".getBytes(StandardCharsets.UTF_8);
        String matchingSha = "a".repeat(64);
        StudyAssetVersionEntity existing = new StudyAssetVersionEntity(
                tenantId, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV", 1,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "spo2.csv", "k1",
                matchingSha, matchingCsv.length, DomainEnums.DetectedFileFormat.CSV,
                DomainEnums.DetectionConfidence.HIGH, "{}", DomainEnums.MappingStatus.AUTO_MAPPED,
                1, 1.0, null, 0.0, 1.0, null, null, DomainEnums.ValidationStatus.PASS, "[]",
                "idem-replay:0", "staff-1");
        ReflectionTestUtils.setField(existing, "assetVersionId", UUID.randomUUID());
        when(assetRepo.findBySession_SessionIdAndUploadIdempotencyKey(sessionId, "idem-replay:0"))
                .thenReturn(Optional.of(existing));

        Path stagedFile = tempDir.resolve("idem_stage.csv");
        Files.write(stagedFile, matchingCsv);
        BlobStoragePort replayStorage = mock(BlobStoragePort.class);
        when(replayStorage.stageValidatedStream(any(), any(Long.class), any()))
                .thenReturn(new BlobStoragePort.StagedBlob(stagedFile, matchingSha, matchingCsv.length, 1));
        StudyAssetService replayService = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, replayStorage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );
        var replay = replayService.uploadMultipleAssets(sessionId, List.of(smallCsv), "idem-replay", auth);
        assertThat(replay.duplicateReplayCount()).isEqualTo(1);
        assertThat(replay.acceptedCount()).isZero();
        verify(replayStorage, never()).commitStagedBlob(any(), any());
        verify(replayStorage).discardStagedBlob(any());

        // Different payload under the same Idempotency-Key must propagate ConflictException (HTTP 409)
        BlobStoragePort mismatchStorage = mock(BlobStoragePort.class);
        when(mismatchStorage.stageValidatedStream(any(), any(Long.class), any()))
                .thenReturn(new BlobStoragePort.StagedBlob(stagedFile, "b".repeat(64), matchingCsv.length, 1));
        StudyAssetService mismatchService = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, mismatchStorage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );
        assertThatThrownBy(() -> mismatchService.uploadMultipleAssets(sessionId, List.of(smallCsv), "idem-replay", auth))
                .isInstanceOf(ApiExceptions.ConflictException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("IDEMPOTENCY_KEY_PAYLOAD_MISMATCH");
        verify(mismatchStorage, never()).commitStagedBlob(any(), any());
        verify(mismatchStorage).discardStagedBlob(any());
    }

    @Test
    void confirmMappingSupersedesExistingChannelSubmitTransitionsAndAuditFailureClosesDownloadStream() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID unmappedId = UUID.randomUUID();
        UUID priorSpo2Id = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_6666", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);
        session.setClinicalWorkflowStatus(DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING);

        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        StudyAssetVersionRepository assetRepo = mock(StudyAssetVersionRepository.class);
        AssetMappingDecisionRepository decisionRepo = mock(AssetMappingDecisionRepository.class);
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        AuditService audit = mock(AuditService.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.findLockedBySessionId(sessionId)).thenReturn(Optional.of(session));
        when(sessionRepo.saveAndFlush(any())).thenAnswer(inv -> inv.getArgument(0));
        when(assetRepo.saveAndFlush(any(StudyAssetVersionEntity.class))).thenAnswer(inv -> {
            StudyAssetVersionEntity e = inv.getArgument(0);
            if (e.getAssetVersionId() == null) ReflectionTestUtils.setField(e, "assetVersionId", UUID.randomUUID());
            return e;
        });

        AppProperties props = new AppProperties(
                new AppProperties.StorageProperties(tempDir.resolve("blob_sup").toString(), 10_000_000L, 1_000_000L),
                new AppProperties.SecurityProperties(false, null), null, null
        );
        LocalFilesystemBlobStorageAdapter storage = new LocalFilesystemBlobStorageAdapter(props);
        byte[] csvBytes = "col_a,col_b\n0,97\n1,96\n".getBytes(StandardCharsets.UTF_8);
        var staged = storage.stageValidatedStream(new ByteArrayInputStream(csvBytes), 1_000_000L, p -> 1);
        String key = LocalFilesystemBlobStorageAdapter.buildLogicalKey(sessionId, unmappedId, "UNMAPPED_sup");
        storage.commitStagedBlob(staged, key);

        StudyAssetVersionEntity unmapped = new StudyAssetVersionEntity(
                tenantId, session, null, "UNMAPPED_sup", 1, DomainEnums.AssetRole.ORIGINAL,
                null, null, "{}", "new_spo2.csv", key, staged.sha256Hex(), staged.byteSize(),
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.AMBIGUOUS, "{}",
                DomainEnums.MappingStatus.NEEDS_MAPPING, null, null, null, null, null, null, null,
                DomainEnums.ValidationStatus.WARNING, "[]", null, "staff-1");
        ReflectionTestUtils.setField(unmapped, "assetVersionId", unmappedId);

        StudyAssetVersionEntity priorSpo2 = new StudyAssetVersionEntity(
                tenantId, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV", 1,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "old_spo2.csv", "old_k",
                "f".repeat(64), 20L, DomainEnums.DetectedFileFormat.CSV,
                DomainEnums.DetectionConfidence.HIGH, "{\"timeBaseKind\":\"RELATIVE_FROM_START\"}",
                DomainEnums.MappingStatus.AUTO_MAPPED, 1, 1.0, null, 0.0, 1.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        ReflectionTestUtils.setField(priorSpo2, "assetVersionId", priorSpo2Id);

        when(assetRepo.findByAssetVersionIdAndSession_SessionId(unmappedId, sessionId)).thenReturn(Optional.of(unmapped));
        when(assetRepo.findFirstBySession_SessionIdAndLogicalChannelKeyAndCurrentTrue(sessionId, "SPO2_1HZ_CSV"))
                .thenReturn(Optional.of(priorSpo2));
        when(assetRepo.findMaxVersionNumber(sessionId, "SPO2_1HZ_CSV")).thenReturn(1);

        StudyAssetService service = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, storage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );
        Authentication auth = staffAuth("staff-1");

        // Confirming mapping supersedes existing SPO2_1HZ_CSV v1 with v2 and resets SUBMITTED_FOR_PROCESSING -> UPLOADED
        var remapped = service.confirmMapping(
                sessionId, unmappedId,
                new P2Dtos.ConfirmAssetMappingRequest(DomainEnums.StreamKind.SPO2_1HZ_CSV, "col_a", "col_b", "UTC", "Supersede"),
                auth);
        assertThat(remapped.versionNumber()).isEqualTo(2);
        assertThat(remapped.sourceAssetVersionId()).isEqualTo(unmappedId);
        assertThat(remapped.supersedesVersionId()).isEqualTo(priorSpo2Id);
        assertThat(priorSpo2.isCurrent()).isFalse();
        assertThat(unmapped.isCurrent()).isFalse();
        assertThat(session.getClinicalWorkflowStatus()).isEqualTo(DomainEnums.ClinicalWorkflowStatus.UPLOADED);

        // Submit transitions UPLOADED -> SUBMITTED_FOR_PROCESSING when both required modalities are aligned & valid
        ModelVersionEntity p6b = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG, "CausalCNN1D+DualPath", DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), "manifest.json", true);
        when(modelRepo.findFirstByActiveForResearchTrueOrderByCreatedAtDesc()).thenReturn(Optional.of(p6b));
        StudyAssetVersionEntity audio = new StudyAssetVersionEntity(
                tenantId, session, DomainEnums.StreamKind.RAW_AUDIO_WAV, "RAW_AUDIO_WAV", 1,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "a.wav", "ak",
                "d".repeat(64), 100L, DomainEnums.DetectedFileFormat.WAV_PCM16,
                DomainEnums.DetectionConfidence.HIGH, "{\"timeBaseKind\":\"RELATIVE_FROM_START\"}",
                DomainEnums.MappingStatus.AUTO_MAPPED, 16000, 1.0, 1, 0.0, 1.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        StudyAssetVersionEntity spo2Ready = new StudyAssetVersionEntity(
                tenantId, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV", 2,
                DomainEnums.AssetRole.ORIGINAL, unmappedId, priorSpo2Id, "{}", "new_spo2.csv", key,
                staged.sha256Hex(), staged.byteSize(), DomainEnums.DetectedFileFormat.CSV,
                DomainEnums.DetectionConfidence.MANUAL, "{\"timeBaseKind\":\"RELATIVE_FROM_START\"}",
                DomainEnums.MappingStatus.USER_CONFIRMED, 1, 1.0, null, 0.0, 1.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        when(assetRepo.findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId))
                .thenReturn(List.of(audio, spo2Ready));
        var submitted = service.submitStudyForProcessing(sessionId, auth);
        assertThat(submitted.clinicalWorkflowStatus()).isEqualTo(DomainEnums.ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING);

        // Download closes InputStream if auditService.recordIndependent throws
        BlobStoragePort spyStorage = mock(BlobStoragePort.class);
        AtomicBoolean closed = new AtomicBoolean(false);
        InputStream trackedStream = new ByteArrayInputStream(csvBytes) {
            @Override
            public void close() throws IOException {
                closed.set(true);
                super.close();
            }
        };
        when(spyStorage.openReadStream(any(), any())).thenReturn(trackedStream);
        doThrow(new IllegalStateException("audit failure"))
                .when(audit).recordIndependent(any(), eq("ASSET_VERSION_DOWNLOAD"), any(), any());
        StudyAssetService dlService = new StudyAssetService(
                sessionRepo, assetRepo, decisionRepo, spyStorage, inspector,
                new StudyReadinessService(modelRepo), audit, props, objectMapper, tx
        );
        assertThatThrownBy(() -> dlService.openAuthorizedDownload(sessionId, unmappedId, auth))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("audit failure");
        assertThat(closed.get()).isTrue();

        // REJECTED asset cannot be remapped over an existing valid current channel version
        UUID rejectedId = UUID.randomUUID();
        StudyAssetVersionEntity rejectedAsset = new StudyAssetVersionEntity(
                tenantId, session, null, "UNMAPPED_rej", 1, DomainEnums.AssetRole.ORIGINAL,
                null, null, "{}", "bad.csv", key, staged.sha256Hex(), staged.byteSize(),
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.AMBIGUOUS, "{}",
                DomainEnums.MappingStatus.REJECTED, null, null, null, null, null, null, null,
                DomainEnums.ValidationStatus.ERROR, "[]", null, "staff-1");
        ReflectionTestUtils.setField(rejectedAsset, "assetVersionId", rejectedId);
        when(assetRepo.findByAssetVersionIdAndSession_SessionId(rejectedId, sessionId))
                .thenReturn(Optional.of(rejectedAsset));
        assertThatThrownBy(() -> service.confirmMapping(
                sessionId, rejectedId,
                new P2Dtos.ConfirmAssetMappingRequest(DomainEnums.StreamKind.SPO2_1HZ_CSV, "col_a", "col_b", "UTC", "Attempt"),
                auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("ASSET_NOT_MAPPABLE");
    }

    @Test
    void streamUploadFilterBlocksUnauthorizedMultiFilePostBeforeBuffering() throws Exception {
        SessionAccessGuard guard = mock(SessionAccessGuard.class);
        UUID sessionId = UUID.randomUUID();
        Authentication admin = new UsernamePasswordAuthenticationToken("admin-1", "n/a",
                List.of(new SimpleGrantedAuthority("ROLE_system_admin")));
        when(guard.canModifySession(sessionId, admin)).thenReturn(false);

        StreamUploadAuthorizationFilter filter = new StreamUploadAuthorizationFilter(guard);
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/sessions/" + sessionId + "/assets/upload");
        MockHttpServletResponse res = new MockHttpServletResponse();
        SecurityContextHolder.getContext().setAuthentication(admin);
        try {
            assertThatThrownBy(() -> filter.doFilter(req, res, new MockFilterChain()))
                    .isInstanceOf(AccessDeniedException.class);
        } finally {
            SecurityContextHolder.clearContext();
        }

        // Verify StudyAssetController input-contract endpoint excludes patient
        PreAuthorize pa = StudyAssetController.class
                .getMethod("getActiveModelInputContract")
                .getAnnotation(PreAuthorize.class);
        assertThat(pa).isNotNull();
        assertThat(pa.value()).doesNotContain("patient");
    }
}
