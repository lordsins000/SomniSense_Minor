package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.config.AppProperties;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.ModelVersionEntity;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.PredictionRunAssetInputEntity;
import com.somnisense.advanced.domain.PredictionRunEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.domain.StreamAssetEntity;
import com.somnisense.advanced.domain.StudyAssetVersionEntity;
import com.somnisense.advanced.repository.ModelVersionRepository;
import com.somnisense.advanced.repository.PredictedEventIntervalRepository;
import com.somnisense.advanced.repository.PredictionRunAssetInputRepository;
import com.somnisense.advanced.repository.PredictionRunRepository;
import com.somnisense.advanced.repository.RecordingSessionRepository;
import com.somnisense.advanced.repository.SignalQualityAssessmentRepository;
import com.somnisense.advanced.repository.StreamAssetRepository;
import com.somnisense.advanced.repository.StudyAssetVersionRepository;
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.AuthoritativeAssetResolver;
import com.somnisense.advanced.service.FastApiInferenceClient;
import com.somnisense.advanced.service.InferenceOrchestrationService;
import com.somnisense.advanced.service.ModelRuntimeReadinessService;
import com.somnisense.advanced.service.RunProvenanceService;
import com.somnisense.advanced.service.StreamValidator;
import com.somnisense.advanced.service.StudyReadinessService;
import com.somnisense.advanced.storage.BlobStoragePort;
import com.somnisense.advanced.web.ApiDtos;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.StudyAssetController;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.task.TaskExecutor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import tools.jackson.databind.ObjectMapper;

class P3AssetToInferenceBridgeTest {

    @TempDir
    Path tempDir;

    private static Authentication staffAuth(String subject) {
        return new UsernamePasswordAuthenticationToken(subject, "n/a",
                List.of(new SimpleGrantedAuthority("ROLE_researcher_analyst")));
    }

    @Test
    void authoritativeResolverPrefersStudyAssetVersionsBlocksCrossTenantAndNeverFallsBackSilently() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_7001", DomainEnums.CohortOrigin.APSAA_V2, tenantA);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantA);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);

        StudyAssetVersionRepository savRepo = mock(StudyAssetVersionRepository.class);
        StreamAssetRepository legacyRepo = mock(StreamAssetRepository.class);
        AuthoritativeAssetResolver resolver = new AuthoritativeAssetResolver(savRepo, legacyRepo);

        // Case 1: Session has versioned assets -> uses STUDY_ASSET_VERSIONS, ignores legacy stream_assets
        StudyAssetVersionEntity wav = new StudyAssetVersionEntity(
                tenantA, session, DomainEnums.StreamKind.RAW_AUDIO_WAV, "RAW_AUDIO_WAV", 1,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "a.wav", "sav/wav", "1".repeat(64), 200L,
                DomainEnums.DetectedFileFormat.WAV_PCM16, DomainEnums.DetectionConfidence.HIGH, "{}",
                DomainEnums.MappingStatus.AUTO_MAPPED, 16000, 10.0, 1, 0.0, 10.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        ReflectionTestUtils.setField(wav, "assetVersionId", UUID.randomUUID());
        StudyAssetVersionEntity spo2 = new StudyAssetVersionEntity(
                tenantA, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV", 2,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "s.csv", "sav/spo2", "2".repeat(64), 100L,
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.HIGH, "{}",
                DomainEnums.MappingStatus.USER_CONFIRMED, 1, 10.0, null, 0.0, 10.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-1");
        ReflectionTestUtils.setField(spo2, "assetVersionId", UUID.randomUUID());

        when(savRepo.existsBySession_SessionId(sessionId)).thenReturn(true);
        when(savRepo.findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId))
                .thenReturn(List.of(wav, spo2));

        var resolved = resolver.resolveForSession(session, true);
        assertThat(resolved.source()).isEqualTo(DomainEnums.AssetSource.STUDY_ASSET_VERSIONS);
        assertThat(resolved.assets()).hasSize(2);
        assertThat(resolved.find(DomainEnums.StreamKind.SPO2_1HZ_CSV).assetVersionId())
                .isEqualTo(spo2.getAssetVersionId());
        assertThat(resolved.inputSnapshotSha256()).hasSize(64);
        verify(legacyRepo, never()).findAllBySession_SessionIdOrderByCreatedAtAsc(any());

        // Case 2: Incomplete study_asset_versions must NOT silently fall back to legacy stream_assets
        when(savRepo.findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId))
                .thenReturn(List.of(wav));
        assertThatThrownBy(() -> resolver.resolveForSession(session, true))
                .isInstanceOf(ApiExceptions.ConflictException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("STUDY_NOT_READY");

        // Case 3: Cross-tenant asset version rejected
        StudyAssetVersionEntity evil = new StudyAssetVersionEntity(
                tenantB, session, DomainEnums.StreamKind.SPO2_1HZ_CSV, "SPO2_1HZ_CSV", 1,
                DomainEnums.AssetRole.ORIGINAL, null, null, "{}", "e.csv", "sav/evil", "3".repeat(64), 100L,
                DomainEnums.DetectedFileFormat.CSV, DomainEnums.DetectionConfidence.HIGH, "{}",
                DomainEnums.MappingStatus.AUTO_MAPPED, 1, 10.0, null, 0.0, 10.0, "UTC", null,
                DomainEnums.ValidationStatus.PASS, "[]", null, "staff-b");
        when(savRepo.findAllBySession_SessionIdAndCurrentTrueOrderByCreatedAtDesc(sessionId))
                .thenReturn(List.of(wav, evil));
        assertThatThrownBy(() -> resolver.resolveForSession(session, true))
                .isInstanceOf(ApiExceptions.ConflictException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("CROSS_TENANT_ASSET_REFERENCE");

        // Case 4: Pre-P2 session with zero study_asset_versions falls back read-only to legacy stream_assets
        when(savRepo.existsBySession_SessionId(sessionId)).thenReturn(false);
        StreamAssetEntity legacyWav = new StreamAssetEntity(
                session, DomainEnums.StreamKind.RAW_AUDIO_WAV, "legacy/wav", "4".repeat(64), 300L, 16000);
        ReflectionTestUtils.setField(legacyWav, "assetId", UUID.randomUUID());
        when(legacyRepo.findAllBySession_SessionIdOrderByCreatedAtAsc(sessionId))
                .thenReturn(List.of(legacyWav));
        var legacyResolved = resolver.resolveForSession(session, false);
        assertThat(legacyResolved.source()).isEqualTo(DomainEnums.AssetSource.LEGACY_STREAM_ASSETS);
        assertThat(legacyResolved.find(DomainEnums.StreamKind.RAW_AUDIO_WAV).legacyStreamAssetId())
                .isEqualTo(legacyWav.getAssetId());
    }

    @Test
    void runtimeReadinessFailsClosedWhenBundleMissingOrUnverifiedOrPathUnsafe() throws Exception {
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        ModelVersionEntity p6b = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG, "CausalCNN1D+DualPath", DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), StudyReadinessService.P6B_MODEL_TAG + "/bundle_manifest.json", true);
        when(modelRepo.findFirstByActiveForResearchTrueOrderByCreatedAtDesc()).thenReturn(Optional.of(p6b));

        Path bundlesRoot = tempDir.resolve("empty_bundles");
        Files.createDirectories(bundlesRoot);
        AppProperties props = new AppProperties(
                new AppProperties.StorageProperties(tempDir.resolve("store").toString(), 10_000_000L, 1_000_000L),
                new AppProperties.SecurityProperties(false, null),
                new AppProperties.AsyncProperties(1, 1, 10, 60),
                new AppProperties.InferenceProperties(true, "http://127.0.0.1:8090", "0123456789abcdef", 5, 30,
                        144_000_000L, 6144, 0.05, 0.01, bundlesRoot.toString())
        );

        ModelRuntimeReadinessService readiness = new ModelRuntimeReadinessService(props, modelRepo);
        var missing = readiness.evaluateReadiness();
        assertThat(missing.ready()).isFalse();
        assertThat(missing.executionAllowed()).isFalse();
        assertThat(missing.runtimeBundlePresent()).isFalse();
        assertThat(missing.status()).isEqualTo(DomainEnums.RuntimeReadinessStatus.MODEL_RUNTIME_NOT_PROVISIONED);

        // Even if a manifest file appears on disk, Java NEVER fakes verified readiness
        Path manifestFile = bundlesRoot.resolve(StudyReadinessService.P6B_MODEL_TAG).resolve("bundle_manifest.json");
        Files.createDirectories(manifestFile.getParent());
        Files.writeString(manifestFile, "{}");
        var unverified = readiness.evaluateReadiness();
        assertThat(unverified.ready()).isFalse();
        assertThat(unverified.executionAllowed()).isFalse();
        assertThat(unverified.manifestVerified()).isFalse();
        assertThat(unverified.runtimeBundlePresent()).isTrue();
        assertThat(unverified.status()).isEqualTo(DomainEnums.RuntimeReadinessStatus.RUNTIME_BUNDLE_UNVERIFIED);

        // Path traversal manifest URI is rejected cleanly
        ModelVersionEntity traversal = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG, "x", DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), "../../etc/passwd", true);
        when(modelRepo.findFirstByActiveForResearchTrueOrderByCreatedAtDesc()).thenReturn(Optional.of(traversal));
        var badPath = readiness.evaluateReadiness();
        assertThat(badPath.ready()).isFalse();
        assertThat(badPath.status()).isEqualTo(DomainEnums.RuntimeReadinessStatus.RUNTIME_BUNDLE_UNVERIFIED);
        assertThat(badPath.expectedManifestRelativePath()).isEqualTo("invalid");
    }

    @Test
    void enqueueRunBlocksUnprovisionedRuntimeAndChecksIdempotencyMismatch() {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_7002", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);

        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        ModelVersionEntity p6b = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG, "CausalCNN1D+DualPath", DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), StudyReadinessService.P6B_MODEL_TAG + "/bundle_manifest.json", true);
        when(modelRepo.findFirstByActiveForResearchTrueOrderByCreatedAtDesc()).thenReturn(Optional.of(p6b));

        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        AppProperties enabledProps = new AppProperties(
                new AppProperties.StorageProperties(tempDir.resolve("s").toString(), 10_000_000L, 1_000_000L),
                new AppProperties.SecurityProperties(false, null),
                new AppProperties.AsyncProperties(1, 1, 10, 60),
                new AppProperties.InferenceProperties(true, "http://127.0.0.1:8090", "0123456789abcdef", 5, 30,
                        144_000_000L, 6144, 0.05, 0.01, tempDir.resolve("absent").toString())
        );

        InferenceOrchestrationService svc = new InferenceOrchestrationService(
                mock(RecordingSessionRepository.class), mock(StreamAssetRepository.class),
                mock(SignalQualityAssessmentRepository.class), modelRepo, runRepo,
                mock(PredictedEventIntervalRepository.class), mock(BlobStoragePort.class),
                mock(StreamValidator.class), mock(FastApiInferenceClient.class),
                mock(AuditService.class), enabledProps, new ObjectMapper(),
                mock(TaskExecutor.class), tx, null, null
        );
        svc.setModelRuntimeReadinessService(new ModelRuntimeReadinessService(enabledProps, modelRepo));
        Authentication auth = staffAuth("staff-1");

        // Unprovisioned runtime fails closed with MODEL_RUNTIME_NOT_PROVISIONED
        assertThatThrownBy(() -> svc.enqueueRun(sessionId, new ApiDtos.CreateRunRequest(null, null, null, null, null), "idem-1", auth))
                .isInstanceOf(ApiExceptions.UpstreamInferenceException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("MODEL_RUNTIME_NOT_PROVISIONED");

        // Invalid Idempotency-Key rejected
        assertThatThrownBy(() -> svc.enqueueRun(sessionId, new ApiDtos.CreateRunRequest(null, null, null, null, null), "bad key!", auth))
                .isInstanceOf(ApiExceptions.InvalidRequestException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("INVALID_IDEMPOTENCY_KEY");

        // Manifest file on disk without FastAPI verification MUST still fail closed (RUNTIME_BUNDLE_UNVERIFIED)
        Path fakeManifest = tempDir.resolve("present").resolve(StudyReadinessService.P6B_MODEL_TAG).resolve("bundle_manifest.json");
        try {
            Files.createDirectories(fakeManifest.getParent());
            Files.writeString(fakeManifest, "{}");
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
        AppProperties presentProps = new AppProperties(
                enabledProps.storage(), enabledProps.security(), enabledProps.async(),
                new AppProperties.InferenceProperties(true, "http://127.0.0.1:8090", "0123456789abcdef", 5, 30,
                        144_000_000L, 6144, 0.05, 0.01, tempDir.resolve("present").toString())
        );
        InferenceOrchestrationService unverifiedSvc = new InferenceOrchestrationService(
                mock(RecordingSessionRepository.class), mock(StreamAssetRepository.class),
                mock(SignalQualityAssessmentRepository.class), modelRepo, runRepo,
                mock(PredictedEventIntervalRepository.class), mock(BlobStoragePort.class),
                mock(StreamValidator.class), mock(FastApiInferenceClient.class),
                mock(AuditService.class), presentProps, new ObjectMapper(),
                mock(TaskExecutor.class), tx, null, null
        );
        unverifiedSvc.setModelRuntimeReadinessService(new ModelRuntimeReadinessService(presentProps, modelRepo));
        assertThatThrownBy(() -> unverifiedSvc.enqueueRun(sessionId,
                new ApiDtos.CreateRunRequest(null, DomainEnums.OperatingRegime.MAXF1, null, null, null),
                "idem-new-unverified", auth))
                .isInstanceOf(ApiExceptions.UpstreamInferenceException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("RUNTIME_BUNDLE_UNVERIFIED");

        // Existing run idempotency replay succeeds BEFORE runtime readiness gate even if runtime is unprovisioned
        PredictionRunEntity existingRun = new PredictionRunEntity(
                session, p6b, DomainEnums.JobStatus.COMPLETED, DomainEnums.CalibrationStatus.CALIBRATED_TRAIN_ONLY,
                DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, DomainEnums.OperatingRegime.MAXF1,
                "R6_Composite_Hardened6B", true, "b".repeat(64), "{}");
        ReflectionTestUtils.setField(existingRun, "runId", runId);
        when(runRepo.findBySession_SessionIdAndIdempotencyKey(sessionId, "idem-run-1"))
                .thenReturn(Optional.of(existingRun));

        var replayed = svc.enqueueRun(sessionId,
                new ApiDtos.CreateRunRequest(null, DomainEnums.OperatingRegime.MAXF1, null, null, null),
                "idem-run-1", auth);
        assertThat(replayed.runId()).isEqualTo(runId);

        assertThatThrownBy(() -> svc.enqueueRun(sessionId,
                new ApiDtos.CreateRunRequest(null, DomainEnums.OperatingRegime.FA_LE_5, null, null, null),
                "idem-run-1", auth))
                .isInstanceOf(ApiExceptions.ConflictException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("IDEMPOTENCY_KEY_PAYLOAD_MISMATCH");
    }

    @Test
    void healthProbeUsesBoundedTimeoutAndFailsClosedOnSlowAuthMalformedAndRedirect() throws Exception {
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(
                new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        int port = server.getAddress().getPort();
        java.util.concurrent.atomic.AtomicReference<String> seenToken = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicInteger status = new java.util.concurrent.atomic.AtomicInteger(200);
        java.util.concurrent.atomic.AtomicReference<String> contentType = new java.util.concurrent.atomic.AtomicReference<>("application/json");
        java.util.concurrent.atomic.AtomicReference<String> body = new java.util.concurrent.atomic.AtomicReference<>("{}");
        java.util.concurrent.atomic.AtomicReference<java.util.concurrent.CountDownLatch> blockLatch =
                new java.util.concurrent.atomic.AtomicReference<>();
        java.util.concurrent.atomic.AtomicBoolean redirectHit = new java.util.concurrent.atomic.AtomicBoolean(false);
        server.createContext("/redirected", exchange -> {
            redirectHit.set(true);
            byte[] bytes = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (var os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/internal/v1/health", exchange -> {
            seenToken.set(exchange.getRequestHeaders().getFirst("X-Internal-Service-Token"));
            var latch = blockLatch.get();
            if (latch != null) {
                try {
                    latch.await(15, java.util.concurrent.TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] bytes = body.get().getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (status.get() == 302) {
                exchange.getResponseHeaders().set("Location", "http://127.0.0.1:" + port + "/redirected");
                exchange.getResponseHeaders().set("Content-Type", contentType.get());
                exchange.sendResponseHeaders(302, bytes.length);
                try (var os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", contentType.get());
            exchange.sendResponseHeaders(status.get(), bytes.length);
            try (var os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            String baseUrl = "http://127.0.0.1:" + port;
            String validToken = "p6b-health-probe-token-32chars!!";
            AppProperties props = new AppProperties(
                    new AppProperties.StorageProperties(tempDir.resolve("s").toString(), 10_000_000L, 1_000_000L),
                    new AppProperties.SecurityProperties(false, null),
                    new AppProperties.AsyncProperties(1, 1, 10, 300),
                    new AppProperties.InferenceProperties(true, baseUrl, validToken, 10, 240,
                            144_000_000L, 6144, 0.05, 0.01, tempDir.resolve("bundles").toString())
            );
            var env = new org.springframework.mock.env.MockEnvironment().withProperty("spring.profiles.active", "local");
            var cfg = new com.somnisense.advanced.config.InferenceClientConfig();
            var inferClient = cfg.fastApiRestClient(props, env);
            var healthClient = cfg.fastApiHealthRestClient(props, env);
            FastApiInferenceClient client = new FastApiInferenceClient(inferClient, healthClient, props, new ObjectMapper());

            // 1. Valid UP response forwards exact X-Internal-Service-Token
            String validSha = "a".repeat(64);
            body.set("{\"status\":\"UP\",\"inference_enabled\":true,\"runtime_bundle\":{\"bundle_id\":\"P6B_Hardened6B_DualPath_PlattCal_v1\",\"bundle_version\":\"1.0.0\",\"bundle_sha256\":\"" + validSha + "\",\"qualification_status\":\"QUALIFIED\",\"active_for_research\":true,\"runtime_inference_enabled\":true,\"artifact_count\":27,\"manifest_verified\":true,\"verification_error\":null}}");
            var ok = client.fetchRuntimeHealth();
            assertThat(ok).isNotNull();
            assertThat(ok.status()).isEqualTo("UP");
            assertThat(seenToken.get()).isEqualTo(validToken);

            // 2. 401 and 403 fail closed (return null)
            status.set(401);
            assertThat(client.fetchRuntimeHealth()).isNull();
            status.set(403);
            assertThat(client.fetchRuntimeHealth()).isNull();

            // 3. Redirects (even with a valid JSON UP body) are NOT followed and fail closed
            status.set(302);
            assertThat(client.fetchRuntimeHealth()).isNull();
            assertThat(redirectHit.get()).isFalse();

            // 4. Malformed JSON and unexpected Content-Type fail closed (return null, never throw)
            status.set(200);
            body.set("{not-valid-json");
            assertThat(client.fetchRuntimeHealth()).isNull();
            contentType.set("text/plain");
            body.set("plain text");
            assertThat(client.fetchRuntimeHealth()).isNull();

            // 5. Slow response times out strictly inside bounded probe timeout (<< 240s shared timeout)
            contentType.set("application/json");
            body.set("{\"status\":\"UP\",\"inference_enabled\":true}");
            var slowLatch = new java.util.concurrent.CountDownLatch(1);
            blockLatch.set(slowLatch);
            long t0 = System.nanoTime();
            try {
                assertThat(client.fetchRuntimeHealth()).isNull();
            } finally {
                slowLatch.countDown();
                blockLatch.set(null);
            }
            long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
            assertThat(elapsedMs).isGreaterThanOrEqualTo(4500L).isLessThan(8000L);

            // 6. Missing/short token or disabled inference returns null without calling upstream
            seenToken.set(null);
            AppProperties shortTok = new AppProperties(props.storage(), props.security(), props.async(),
                    new AppProperties.InferenceProperties(true, baseUrl, "too-short", 5, 240,
                            144_000_000L, 6144, 0.05, 0.01, tempDir.resolve("bundles").toString()));
            assertThat(new FastApiInferenceClient(inferClient, healthClient, shortTok, new ObjectMapper()).fetchRuntimeHealth()).isNull();
            assertThat(seenToken.get()).isNull();
            AppProperties disabled = new AppProperties(props.storage(), props.security(), props.async(),
                    new AppProperties.InferenceProperties(false, baseUrl, validToken, 5, 240,
                            144_000_000L, 6144, 0.05, 0.01, tempDir.resolve("bundles").toString()));
            assertThat(new FastApiInferenceClient(inferClient, healthClient, disabled, new ObjectMapper()).fetchRuntimeHealth()).isNull();
            assertThat(seenToken.get()).isNull();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void provenanceServiceAndControllerProtectPathsAndPatientExclusion() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        UUID avId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_7003", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);
        ModelVersionEntity p6b = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG, "CausalCNN1D+DualPath", DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), StudyReadinessService.P6B_MODEL_TAG + "/bundle_manifest.json", true);
        PredictionRunEntity run = new PredictionRunEntity(
                session, p6b, DomainEnums.JobStatus.QUEUED, DomainEnums.CalibrationStatus.CALIBRATED_TRAIN_ONLY,
                DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, DomainEnums.OperatingRegime.MAXF1,
                "R6_Composite_Hardened6B", true, "b".repeat(64), "{}");
        ReflectionTestUtils.setField(run, "runId", runId);
        run.bindProvenance(DomainEnums.AssetSource.STUDY_ASSET_VERSIONS,
                AuthoritativeAssetResolver.P6B_INPUT_CONTRACT_VERSION,
                "c".repeat(64), p6b.getBundleSha256(), p6b.getManifestKey(), "idem-p3");

        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        PredictionRunAssetInputRepository inRepo = mock(PredictionRunAssetInputRepository.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(runRepo.findByRunIdAndSession_SessionId(runId, sessionId)).thenReturn(Optional.of(run));
        PredictionRunAssetInputEntity inputRow = new PredictionRunAssetInputEntity(
                tenantId, sessionId, runId, DomainEnums.StreamKind.SPO2_1HZ_CSV,
                DomainEnums.AssetSource.STUDY_ASSET_VERSIONS, avId, null, 2,
                "/secret/host/path/spo2.csv", "d".repeat(64), 120L);
        when(inRepo.findAllBySessionIdAndRunIdOrderByStreamKindAsc(sessionId, runId))
                .thenReturn(List.of(inputRow));

        RunProvenanceService provSvc = new RunProvenanceService(runRepo, inRepo, mock(AuditService.class), tx);
        var dto = provSvc.getRunProvenance(sessionId, runId, staffAuth("staff-1"));
        assertThat(dto.assetSource()).isEqualTo(DomainEnums.AssetSource.STUDY_ASSET_VERSIONS);
        assertThat(dto.inputSnapshotSha256()).isEqualTo("c".repeat(64));
        assertThat(dto.pinnedInputs()).hasSize(1);
        assertThat(dto.pinnedInputs().get(0).assetVersionId()).isEqualTo(avId);
        assertThat(dto.toString()).doesNotContain("/secret/host/path");

        // Endpoint @PreAuthorize checks
        PreAuthorize readinessPa = StudyAssetController.class
                .getMethod("getActiveModelRuntimeReadiness")
                .getAnnotation(PreAuthorize.class);
        assertThat(readinessPa).isNotNull();
        assertThat(readinessPa.value()).doesNotContain("patient");

        PreAuthorize provPa = StudyAssetController.class
                .getMethod("getRunProvenance", UUID.class, UUID.class, Authentication.class)
                .getAnnotation(PreAuthorize.class);
        assertThat(provPa).isNotNull();
        assertThat(provPa.value()).contains("canReadSession");
    }

    @Test
    void durableQueueFailsClosedWhenPinnedSnapshotMissingForVersionedRun() {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID runId = UUID.randomUUID();
        UUID modelId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_7004", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", sessionId);
        ModelVersionEntity p6b = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG, "CausalCNN1D+DualPath", DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), StudyReadinessService.P6B_MODEL_TAG + "/bundle_manifest.json", true);
        ReflectionTestUtils.setField(p6b, "modelVersionId", modelId);
        PredictionRunEntity run = new PredictionRunEntity(
                session, p6b, DomainEnums.JobStatus.LOADING_CHECKPOINTS, DomainEnums.CalibrationStatus.CALIBRATED_TRAIN_ONLY,
                DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, DomainEnums.OperatingRegime.MAXF1,
                "R6_Composite_Hardened6B", true, "b".repeat(64), "{}");
        ReflectionTestUtils.setField(run, "runId", runId);
        run.bindProvenance(DomainEnums.AssetSource.STUDY_ASSET_VERSIONS,
                AuthoritativeAssetResolver.P6B_INPUT_CONTRACT_VERSION,
                "c".repeat(64), p6b.getBundleSha256(), p6b.getManifestKey(), "idem-miss");

        PredictionRunRepository runRepo = mock(PredictionRunRepository.class);
        RecordingSessionRepository sessionRepo = mock(RecordingSessionRepository.class);
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        StreamAssetRepository legacyRepo = mock(StreamAssetRepository.class);
        PredictionRunAssetInputRepository inRepo = mock(PredictionRunAssetInputRepository.class);
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(runRepo.findById(runId)).thenReturn(Optional.of(run));
        when(sessionRepo.findById(sessionId)).thenReturn(Optional.of(session));
        when(modelRepo.findById(modelId)).thenReturn(Optional.of(p6b));
        when(inRepo.findAllByRunIdOrderByStreamKindAsc(runId)).thenReturn(List.of());

        var queueSvc = new com.somnisense.advanced.service.DurableInferenceQueueService(
                mock(jakarta.persistence.EntityManager.class), runRepo, sessionRepo, legacyRepo,
                modelRepo, mock(PredictedEventIntervalRepository.class),
                mock(BlobStoragePort.class), mock(AuditService.class), tx
        );
        queueSvc.setRunAssetInputRepository(inRepo);

        var lease = new com.somnisense.advanced.service.DurableInferenceQueueService.ClaimedRunLease(
                tenantId, runId, sessionId, modelId, "worker-1", UUID.randomUUID(), 1L, 1, 1,
                java.time.Instant.now().plusSeconds(60));
        assertThatThrownBy(() -> queueSvc.loadClaimedRunInputs(lease))
                .isInstanceOf(ApiExceptions.ConflictException.class)
                .extracting(e -> ((ApiExceptions.ApiProblemException) e).getErrorCode())
                .isEqualTo("PINNED_ASSET_SNAPSHOT_MISSING");
        verify(legacyRepo, never()).findAllBySession_SessionIdOrderByCreatedAtAsc(any());
    }
}
