package com.somnisense.advanced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.domain.AssetMappingDecisionEntity;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.NotificationDeliveryAttemptEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import com.somnisense.advanced.domain.WorkflowNotificationEntity;
import com.somnisense.advanced.repository.AssetMappingDecisionRepository;
import com.somnisense.advanced.repository.NotificationDeliveryAttemptRepository;
import com.somnisense.advanced.repository.StreamAssetRepository;
import com.somnisense.advanced.repository.StudyAssetVersionRepository;
import com.somnisense.advanced.repository.WorkflowNotificationRepository;
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.AuthoritativeAssetResolver;
import com.somnisense.advanced.service.RecordingInspectorService;
import com.somnisense.advanced.service.StreamValidator;
import com.somnisense.advanced.service.TestEmailDeliveryAdapter;
import com.somnisense.advanced.service.WorkflowNotificationService;
import com.somnisense.advanced.web.ApiExceptions;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.ObjectMapper;

/**
 * Fast non-Docker unit tests for M2 BLK-01 mapping propagation, BLK-02 Java validation parity,
 * and idempotent notification delivery tracking.
 */
class M2ApplicationAndAiWorkflowUnitTest {

    @TempDir
    Path tempDir;

    @Test
    void blk01AuthoritativeResolverPropagatesLatestMappingDecision() {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();

        RecordingSessionEntity session = mock(RecordingSessionEntity.class);
        when(session.getSessionId()).thenReturn(sessionId);
        when(session.getTenantId()).thenReturn(tenantId);

        StudyAssetVersionEntity ver = mock(StudyAssetVersionEntity.class);
        when(ver.getAssetVersionId()).thenReturn(versionId);
        when(ver.getTenantId()).thenReturn(tenantId);
        when(ver.getStreamKind()).thenReturn(DomainEnums.StreamKind.SPO2_1HZ_CSV);
        when(ver.getMappingStatus()).thenReturn(DomainEnums.MappingStatus.USER_CONFIRMED);
        when(ver.getValidationStatus()).thenReturn(DomainEnums.ValidationStatus.PASS);
        when(ver.getVersionNumber()).thenReturn(2);
        when(ver.getStorageUri()).thenReturn("sessions/" + sessionId + "/spo2_v2.csv");
        when(ver.getSha256Hex()).thenReturn("a".repeat(64));
        when(ver.getByteSize()).thenReturn(128L);

        AssetMappingDecisionEntity decision = new AssetMappingDecisionEntity(
                tenantId, sessionId, versionId, null, DomainEnums.StreamKind.SPO2_1HZ_CSV,
                "elapsed_s", "sat_pct", "UTC", DomainEnums.MappingDecisionSource.USER_CORRECTED,
                "Mapped non-positional columns", "sub-res-1"
        );

        StudyAssetVersionRepository verRepo = mock(StudyAssetVersionRepository.class);
        when(verRepo.existsBySession_SessionId(sessionId)).thenReturn(true);
        when(verRepo.findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId)).thenReturn(List.of(ver));
        AssetMappingDecisionRepository decRepo = mock(AssetMappingDecisionRepository.class);
        when(decRepo.findAllByAssetVersionIdOrderByDecidedAtDescDecisionIdDesc(versionId)).thenReturn(List.of(decision));

        AuthoritativeAssetResolver resolver = new AuthoritativeAssetResolver(
                verRepo, mock(StreamAssetRepository.class), decRepo);
        var snap = resolver.resolveForSession(session, false);
        var spo2 = snap.find(DomainEnums.StreamKind.SPO2_1HZ_CSV);
        assertEquals("elapsed_s", spo2.timestampColumn());
        assertEquals("sat_pct", spo2.measurementColumn());
        assertEquals("UTC", spo2.timezoneOverride());
    }

    @Test
    void blk02StreamValidatorSupportsMappedColumnsRfc4180AndRejectsInvalidCsvAndJson() throws Exception {
        StreamValidator validator = new StreamValidator(new ObjectMapper());

        // Non-positional mapped columns with RFC-4180 quoted header
        Path mapped = tempDir.resolve("mapped.csv");
        Files.writeString(mapped,
                "\"aux\",sat_pct,\"note_num\",elapsed_s\n"
                        + "1,96.5,2,0\n"
                        + "2,95.0,3,1\n"
                        + "3,NaN,4,2\n",
                StandardCharsets.UTF_8);
        var m = validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, mapped, "elapsed_s", "sat_pct");
        assertEquals(3L, m.csvRowCount());
        assertEquals(0.0, m.csvFirstTimestampS());
        assertEquals(2.0, m.csvLastTimestampS());

        // Missing mapped column fails closed
        assertThrows(ApiExceptions.InvalidStreamException.class,
                () -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, mapped, "missing", "sat_pct"));

        // Underscore numeric literal rejected (parity with Python quality_audit.py)
        Path underscore = tempDir.resolve("underscore.csv");
        Files.writeString(underscore, "t_rel_s,spo2_pct\n1_0,95\n", StandardCharsets.UTF_8);
        assertThrows(ApiExceptions.InvalidStreamException.class,
                () -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, underscore));

        // Unclosed quote & trailing char after quote rejected
        Path unclosed = tempDir.resolve("unclosed.csv");
        Files.writeString(unclosed, "t_rel_s,spo2_pct\n\"0,95\n", StandardCharsets.UTF_8);
        assertThrows(ApiExceptions.InvalidStreamException.class,
                () -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, unclosed));

        Path trailing = tempDir.resolve("trailing.csv");
        Files.writeString(trailing, "t_rel_s,spo2_pct\n\"0\"x,95\n", StandardCharsets.UTF_8);
        assertThrows(ApiExceptions.InvalidStreamException.class,
                () -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, trailing));

        // Oversized line rejected cleanly
        Path longLine = tempDir.resolve("long.csv");
        Files.writeString(longLine, "t_rel_s,spo2_pct\n0," + "9".repeat(66_000) + "\n", StandardCharsets.UTF_8);
        assertThrows(ApiExceptions.InvalidStreamException.class,
                () -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, longLine));

        // Nested JSON container stack catches negative timestamp inside nested object
        Path badJson = tempDir.resolve("bad_ann.json");
        Files.writeString(badJson, "{\"events\":[{\"meta\":{\"onset_rel_s\":-5.0},\"label\":\"x\"}]}", StandardCharsets.UTF_8);
        assertThrows(ApiExceptions.InvalidStreamException.class,
                () -> validator.inspectForFinalization(DomainEnums.StreamKind.ANNOTATIONS_JSON, badJson));

        Path goodJson = tempDir.resolve("good_ann.json");
        Files.writeString(goodJson, "{\"events\":[{\"onset_rel_s\":10.0,\"offset_rel_s\":22.5,\"score\":-0.5}]}", StandardCharsets.UTF_8);
        assertEquals(1, validator.validateAndExtractSampleRateHz(DomainEnums.StreamKind.ANNOTATIONS_JSON, goodJson));
    }

    @Test
    void recordingInspectorAllowsExplicitNonPositionalSpo2MappingAndChecksColumnZero() throws Exception {
        RecordingInspectorService inspector = new RecordingInspectorService(new ObjectMapper());
        Path mapped = tempDir.resolve("insp_mapped.csv");
        Files.writeString(mapped,
                "extra,sat_pct,elapsed_s\n"
                        + "1,96,0\n"
                        + "2,95,1\n"
                        + "3,97,2\n",
                StandardCharsets.UTF_8);
        var res = inspector.inspectFile(mapped, DomainEnums.StreamKind.SPO2_1HZ_CSV, "elapsed_s", "sat_pct");
        assertTrue(res.findings().stream().noneMatch(f -> "CSV_TIMESTAMP_COLUMN_POSITION".equals(f.code())));
        assertTrue(res.findings().stream().noneMatch(f -> "CSV_MEASUREMENT_COLUMN_POSITION".equals(f.code())));
        assertTrue(res.findings().stream().noneMatch(f -> "CSV_NON_NUMERIC_MEASUREMENT".equals(f.code())));

        // Non-numeric junk in column 0 MUST be caught when mapped tsIdx > 0 (parity with StreamValidator/Python)
        Path badCol0 = tempDir.resolve("insp_bad_col0.csv");
        Files.writeString(badCol0,
                "note,sat_pct,elapsed_s\n"
                        + "ok,96,0\n"
                        + "bad,95,1\n",
                StandardCharsets.UTF_8);
        var badRes = inspector.inspectFile(badCol0, DomainEnums.StreamKind.SPO2_1HZ_CSV, "elapsed_s", "sat_pct");
        assertTrue(badRes.findings().stream().anyMatch(f -> "CSV_NON_NUMERIC_MEASUREMENT".equals(f.code())));
    }

    @Test
    void notificationEmitIdempotentTracksGenericEmailWithoutPhiAndDeduplicates() {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        List<String> storedNotifKeys = new ArrayList<>();
        List<NotificationDeliveryAttemptEntity> storedAttempts = new ArrayList<>();

        WorkflowNotificationRepository notifRepo = mock(WorkflowNotificationRepository.class);
        when(notifRepo.findNotificationIdByActorAndIdempotencyKey(any())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            return storedNotifKeys.contains(key) ? Optional.of(UUID.randomUUID()) : Optional.empty();
        });
        when(notifRepo.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    String key = inv.getArgument(12);
                    if (storedNotifKeys.contains(key)) {
                        return 0;
                    }
                    storedNotifKeys.add(key);
                    return 1;
                });

        NotificationDeliveryAttemptRepository attemptRepo = mock(NotificationDeliveryAttemptRepository.class);
        when(attemptRepo.insertAttemptIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(inv -> {
                    String channel = inv.getArgument(3);
                    String status = inv.getArgument(4);
                    String provider = inv.getArgument(5);
                    String ref = inv.getArgument(6);
                    String err = inv.getArgument(7);
                    String idem = inv.getArgument(8);
                    storedAttempts.add(new NotificationDeliveryAttemptEntity(
                            inv.getArgument(1), inv.getArgument(2), channel, status, provider, ref, err, idem));
                    return 1;
                });

        WorkflowNotificationService svc = new WorkflowNotificationService(
                notifRepo, mock(AuditService.class), mock(PlatformTransactionManager.class));
        svc.setDeliveryAttemptRepository(attemptRepo);

        // Disabled email adapter records SKIPPED_UNCONFIGURED
        TestEmailDeliveryAdapter disabled = new TestEmailDeliveryAdapter("disabled");
        svc.setEmailDeliveryPort(disabled);
        var emitted = svc.emitIdempotent(
                tenantId, userId, "pat-sub", DomainEnums.NotificationRecipientRole.patient,
                DomainEnums.WorkflowNotificationType.REPORT_RELEASED, sessionId, reportId,
                "Report released", "Sensitive clinical text must NOT go in email", "doc-sub",
                "rel-1", "patient@test.invalid"
        );
        assertTrue(emitted != null && emitted.getNotificationId() != null, "emitIdempotent must return persisted notificationId");
        // Duplicate call with same idempotencyKey is a no-op
        svc.emitIdempotent(
                tenantId, userId, "pat-sub", DomainEnums.NotificationRecipientRole.patient,
                DomainEnums.WorkflowNotificationType.REPORT_RELEASED, sessionId, reportId,
                "Report released", "Duplicate", "doc-sub",
                "rel-1", "patient@test.invalid"
        );
        assertEquals(1, storedNotifKeys.size());
        assertEquals(2, storedAttempts.size());
        assertTrue(storedAttempts.stream().anyMatch(a -> "IN_APP".equals(a.getChannel()) && "SENT".equals(a.getDeliveryStatus())));
        assertTrue(storedAttempts.stream().anyMatch(a -> "EMAIL".equals(a.getChannel()) && "SKIPPED_UNCONFIGURED".equals(a.getDeliveryStatus())));

        // Enabled test adapter sends generic non-PHI body only
        TestEmailDeliveryAdapter testMail = new TestEmailDeliveryAdapter("test");
        svc.setEmailDeliveryPort(testMail);
        svc.emitIdempotent(
                tenantId, userId, "pat-sub", DomainEnums.NotificationRecipientRole.patient,
                DomainEnums.WorkflowNotificationType.REPORT_RELEASED, sessionId, reportId,
                "Report released", "SENSITIVE_AHI_42_NEVER_IN_EMAIL", "doc-sub",
                "rel-2", "patient@test.invalid"
        );
        assertEquals(1, testMail.getCapturedForTest().size());
        assertFalse(testMail.getCapturedForTest().get(0).bodyText().contains("SENSITIVE_AHI_42"));

        // Oversized provider/messageRef from failing EmailDeliveryPort is safely truncated and never throws
        svc.setEmailDeliveryPort(new com.somnisense.advanced.service.EmailDeliveryPort() {
            @Override public boolean isConfigured() { return true; }
            @Override public DeliveryResult send(EmailMessage message) {
                return new DeliveryResult(false, "P".repeat(120), "R".repeat(400));
            }
        });
        svc.emitIdempotent(
                tenantId, userId, "pat-sub", DomainEnums.NotificationRecipientRole.patient,
                DomainEnums.WorkflowNotificationType.REPORT_RELEASED, sessionId, reportId,
                "Report released", "Body", "doc-sub",
                "rel-3", "patient@test.invalid"
        );
        var lastAttempt = storedAttempts.get(storedAttempts.size() - 1);
        assertEquals("FAILED", lastAttempt.getDeliveryStatus());
        assertEquals(64, lastAttempt.getProvider().length());
        assertEquals(255, lastAttempt.getProviderMessageRef().length());
    }
}
