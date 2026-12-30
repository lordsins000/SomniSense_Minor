package com.somnisense.advanced.service;

import com.somnisense.advanced.config.AppProperties;
import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.ModelVersionEntity;
import com.somnisense.advanced.repository.ModelVersionRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fail-closed runtime readiness inspector.
 * Never transfers weights, never executes pickle/torch, and never exposes host filesystem paths.
 * Real P6B inference remains blocked (MODEL_RUNTIME_NOT_PROVISIONED) until artifacts are separately
 * provisioned and verified by the internal FastAPI service.
 */
@Service
public class ModelRuntimeReadinessService {

    public record RuntimeReadinessResponse(
            boolean ready,
            DomainEnums.RuntimeReadinessStatus status,
            String modelTag,
            String bundleSha256,
            String expectedManifestRelativePath,
            boolean runtimeBundlePresent,
            boolean manifestVerified,
            boolean executionAllowed,
            String message
    ) {
    }

    private final AppProperties appProperties;
    private final ModelVersionRepository modelVersionRepository;
    private final @Nullable FastApiInferenceClient fastApiInferenceClient;
    private final @Nullable TransactionTemplate readTx;

    public ModelRuntimeReadinessService(
            AppProperties appProperties,
            ModelVersionRepository modelVersionRepository
    ) {
        this(appProperties, modelVersionRepository, null, null);
    }

    public ModelRuntimeReadinessService(
            AppProperties appProperties,
            ModelVersionRepository modelVersionRepository,
            @Nullable FastApiInferenceClient fastApiInferenceClient
    ) {
        this(appProperties, modelVersionRepository, fastApiInferenceClient, null);
    }

    @Autowired
    public ModelRuntimeReadinessService(
            AppProperties appProperties,
            ModelVersionRepository modelVersionRepository,
            @Nullable FastApiInferenceClient fastApiInferenceClient,
            @Nullable PlatformTransactionManager txManager
    ) {
        this.appProperties = appProperties;
        this.modelVersionRepository = modelVersionRepository;
        this.fastApiInferenceClient = fastApiInferenceClient;
        if (txManager != null) {
            TransactionTemplate tpl = new TransactionTemplate(txManager);
            tpl.setReadOnly(true);
            this.readTx = tpl;
        } else {
            this.readTx = null;
        }
    }

    public RuntimeReadinessResponse evaluateReadiness() {
        ModelVersionEntity active = readTx != null
                ? readTx.execute(status -> modelVersionRepository
                        .findFirstByActiveForResearchTrueOrderByCreatedAtDesc()
                        .orElse(null))
                : modelVersionRepository
                        .findFirstByActiveForResearchTrueOrderByCreatedAtDesc()
                        .orElse(null);
        String modelTag = active != null ? active.getModelTag() : StudyReadinessService.P6B_MODEL_TAG;
        String bundleSha = active != null ? active.getBundleSha256() : null;
        String expectedManifest = (active != null && active.getManifestKey() != null && !active.getManifestKey().isBlank())
                ? active.getManifestKey()
                : modelTag + "/bundle_manifest.json";

        if (!isSafeRelativePath(modelTag) || !isSafeRelativePath(expectedManifest)) {
            return new RuntimeReadinessResponse(
                    false,
                    DomainEnums.RuntimeReadinessStatus.RUNTIME_BUNDLE_UNVERIFIED,
                    "invalid",
                    bundleSha,
                    "invalid",
                    false,
                    false,
                    false,
                    "Configured model tag or manifest URI failed path safety validation."
            );
        }

        boolean inferenceEnabled = appProperties.inference() != null && appProperties.inference().enabled();
        boolean bundlePresent = false;
        try {
            Path root = appProperties.inference().resolvedRuntimeBundlesRoot().toAbsolutePath().normalize();
            Path manifestPath = root.resolve(expectedManifest).normalize();
            if (manifestPath.startsWith(root) && Files.isRegularFile(manifestPath)) {
                Path realRoot = root.toRealPath();
                Path realManifest = manifestPath.toRealPath();
                bundlePresent = realManifest.startsWith(realRoot);
            }
        } catch (Exception ignored) {
            bundlePresent = false;
        }

        if (!bundlePresent) {
            return new RuntimeReadinessResponse(
                    false,
                    DomainEnums.RuntimeReadinessStatus.MODEL_RUNTIME_NOT_PROVISIONED,
                    modelTag,
                    bundleSha,
                    expectedManifest,
                    false,
                    false,
                    false,
                    "Model runtime artifacts are not provisioned locally. Transfer requires separate authorization; real inference is blocked."
            );
        }

        if (!inferenceEnabled) {
            return new RuntimeReadinessResponse(
                    false,
                    DomainEnums.RuntimeReadinessStatus.INFERENCE_SERVICE_DISABLED,
                    modelTag,
                    bundleSha,
                    expectedManifest,
                    true,
                    false,
                    false,
                    "Inference service integration is disabled in configuration; runtime manifest has not been verified by FastAPI."
            );
        }

        // Presence on disk does NOT equal verified readiness; FastAPI /internal/v1/health must verify all digests.
        if (fastApiInferenceClient != null && isVerifiedByInferenceService(modelTag, bundleSha)) {
            return new RuntimeReadinessResponse(
                    true,
                    DomainEnums.RuntimeReadinessStatus.READY,
                    modelTag,
                    bundleSha,
                    expectedManifest,
                    true,
                    true,
                    true,
                    "Runtime bundle manifest and artifact SHA-256 digests verified by internal FastAPI service."
            );
        }

        return new RuntimeReadinessResponse(
                false,
                DomainEnums.RuntimeReadinessStatus.RUNTIME_BUNDLE_UNVERIFIED,
                modelTag,
                bundleSha,
                expectedManifest,
                true,
                false,
                false,
                "Manifest file detected locally, pending full SHA-256 and cross-digest verification by FastAPI /internal/v1/health."
        );
    }

    private boolean isVerifiedByInferenceService(String expectedModelTag, String expectedBundleSha) {
        if (expectedBundleSha == null || !expectedBundleSha.trim().matches("^[0-9a-fA-F]{64}$")) {
            return false;
        }
        FastApiInferenceClient.RuntimeHealthResponse health = fastApiInferenceClient.fetchRuntimeHealth();
        if (health == null || !"UP".equalsIgnoreCase(health.status()) || !health.inference_enabled()) {
            return false;
        }
        FastApiInferenceClient.BundleStatusResponse bundle = health.runtime_bundle();
        if (bundle == null
                || !bundle.manifest_verified()
                || !bundle.active_for_research()
                || !bundle.runtime_inference_enabled()
                || bundle.verification_error() != null
                || bundle.artifact_count() <= 0
                || !expectedModelTag.equals(bundle.bundle_id())
                || bundle.bundle_sha256() == null
                || !bundle.bundle_sha256().trim().matches("^[0-9a-fA-F]{64}$")) {
            return false;
        }
        byte[] expectedBytes = expectedBundleSha.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = bundle.bundle_sha256().trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expectedBytes, actualBytes);
    }

    private static boolean isSafeRelativePath(String rel) {
        if (rel == null || rel.isBlank()) {
            return false;
        }
        for (int i = 0; i < rel.length(); i++) {
            char c = rel.charAt(i);
            if (c < 0x20 || c == 0x7f || c == ':' || c == '\\') {
                return false;
            }
        }
        return !rel.startsWith("/") && !rel.contains("..");
    }
}
