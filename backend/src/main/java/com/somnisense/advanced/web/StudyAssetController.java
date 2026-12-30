package com.somnisense.advanced.web;

import com.somnisense.advanced.service.ModelRuntimeReadinessService;
import com.somnisense.advanced.service.RunProvenanceService;
import com.somnisense.advanced.service.StudyAssetService;
import com.somnisense.advanced.service.StudyReadinessService;
import jakarta.validation.Valid;
import java.io.InputStream;
import java.util.List;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class StudyAssetController {

    private final StudyAssetService studyAssetService;
    private final StudyReadinessService readinessService;
    private final ModelRuntimeReadinessService runtimeReadinessService;
    private final RunProvenanceService runProvenanceService;

    public StudyAssetController(
            StudyAssetService studyAssetService,
            StudyReadinessService readinessService,
            ModelRuntimeReadinessService runtimeReadinessService,
            RunProvenanceService runProvenanceService
    ) {
        this.studyAssetService = studyAssetService;
        this.readinessService = readinessService;
        this.runtimeReadinessService = runtimeReadinessService;
        this.runProvenanceService = runProvenanceService;
    }

    @GetMapping("/models/active/runtime-readiness")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','ml_operator','system_admin')")
    public ModelRuntimeReadinessService.RuntimeReadinessResponse getActiveModelRuntimeReadiness() {
        return runtimeReadinessService.evaluateReadiness();
    }

    @GetMapping("/sessions/{sessionId}/runs/{runId}/provenance")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P3Dtos.RunProvenanceResponse getRunProvenance(
            @PathVariable UUID sessionId,
            @PathVariable UUID runId,
            Authentication authentication
    ) {
        return runProvenanceService.getRunProvenance(sessionId, runId, authentication);
    }

    @GetMapping("/models/active/input-contract")
    @PreAuthorize("hasAnyRole('researcher_analyst','clinician_reviewer','ml_operator','system_admin')")
    public P2Dtos.ActiveModelInputContractResponse getActiveModelInputContract() {
        return readinessService.getActiveInputContractWithLiveRuntime();
    }

    @GetMapping("/sessions/{sessionId}/metadata")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P2Dtos.StudyMetadataResponse getStudyMetadata(
            @PathVariable UUID sessionId,
            Authentication authentication
    ) {
        return studyAssetService.getStudyMetadata(sessionId, authentication);
    }

    @PutMapping("/sessions/{sessionId}/metadata")
    @PreAuthorize("@sessionAccessGuard.canModifySession(#sessionId, authentication)")
    public P2Dtos.StudyMetadataResponse updateStudyMetadata(
            @PathVariable UUID sessionId,
            @Valid @RequestBody P2Dtos.UpdateStudyMetadataRequest request,
            Authentication authentication
    ) {
        return studyAssetService.updateStudyMetadata(sessionId, request, authentication);
    }

    @PostMapping(value = "/sessions/{sessionId}/assets/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@sessionAccessGuard.canModifySession(#sessionId, authentication)")
    public ResponseEntity<P2Dtos.MultiFileUploadResponse> uploadAssets(
            @PathVariable UUID sessionId,
            @RequestPart("files") List<MultipartFile> files,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            Authentication authentication
    ) {
        P2Dtos.MultiFileUploadResponse resp = studyAssetService.uploadMultipleAssets(sessionId, files, idempotencyKey, authentication);
        return ResponseEntity.ok(resp);
    }

    @GetMapping("/sessions/{sessionId}/assets")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public List<P2Dtos.StudyAssetVersionResponse> listAssetVersions(
            @PathVariable UUID sessionId,
            Authentication authentication
    ) {
        return studyAssetService.listAssetVersions(sessionId, authentication);
    }

    @GetMapping("/sessions/{sessionId}/assets/{assetVersionId}/mappings")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public List<P2Dtos.AssetMappingDecisionResponse> listMappingDecisions(
            @PathVariable UUID sessionId,
            @PathVariable UUID assetVersionId,
            Authentication authentication
    ) {
        return studyAssetService.listMappingDecisions(sessionId, assetVersionId, authentication);
    }

    @PostMapping("/sessions/{sessionId}/assets/{assetVersionId}/mapping")
    @PreAuthorize("@sessionAccessGuard.canModifySession(#sessionId, authentication)")
    public P2Dtos.StudyAssetVersionResponse confirmAssetMapping(
            @PathVariable UUID sessionId,
            @PathVariable UUID assetVersionId,
            @Valid @RequestBody P2Dtos.ConfirmAssetMappingRequest request,
            Authentication authentication
    ) {
        return studyAssetService.confirmMapping(sessionId, assetVersionId, request, authentication);
    }

    @GetMapping("/sessions/{sessionId}/readiness")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public P2Dtos.StudyReadinessResponse getStudyReadiness(
            @PathVariable UUID sessionId,
            Authentication authentication
    ) {
        return readinessService.withLiveRuntime(studyAssetService.getStudyReadiness(sessionId, authentication));
    }

    @PostMapping("/sessions/{sessionId}/submit")
    @PreAuthorize("@sessionAccessGuard.canModifySession(#sessionId, authentication)")
    public P2Dtos.SubmitStudyResponse submitStudyForProcessing(
            @PathVariable UUID sessionId,
            Authentication authentication
    ) {
        return studyAssetService.submitStudyForProcessing(sessionId, authentication);
    }

    @GetMapping("/sessions/{sessionId}/assets/{assetVersionId}/download")
    @PreAuthorize("@sessionAccessGuard.canReadSession(#sessionId, authentication)")
    public ResponseEntity<InputStreamResource> downloadOriginalAsset(
            @PathVariable UUID sessionId,
            @PathVariable UUID assetVersionId,
            Authentication authentication
    ) {
        StudyAssetService.DownloadableAsset asset = studyAssetService.openAuthorizedDownload(sessionId, assetVersionId, authentication);
        InputStream stream = asset.stream();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + asset.sanitizedFilename() + "\"")
                .header("X-Content-SHA256", asset.sha256Hex())
                .contentLength(asset.byteSize())
                .contentType(MediaType.parseMediaType(asset.contentType()))
                .body(new InputStreamResource(stream));
    }
}
