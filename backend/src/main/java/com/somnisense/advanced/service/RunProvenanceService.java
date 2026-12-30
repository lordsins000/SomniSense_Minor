package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.PredictionRunAssetInputEntity;
import com.somnisense.advanced.domain.PredictionRunEntity;
import com.somnisense.advanced.repository.PredictionRunAssetInputRepository;
import com.somnisense.advanced.repository.PredictionRunRepository;
import com.somnisense.advanced.web.ApiExceptions;
import com.somnisense.advanced.web.P3Dtos;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Read-only provenance view binding a prediction_run to its immutable model metadata
 * and pinned recording asset versions (never exposes host filesystem paths).
 */
@Service
public class RunProvenanceService {

    private static final String DISCLAIMER =
            "AI research output is decision-support data only and requires clinical review before patient release.";

    private final PredictionRunRepository runRepository;
    private final PredictionRunAssetInputRepository inputRepository;
    private final AuditService auditService;
    private final TransactionTemplate readTx;

    public RunProvenanceService(
            PredictionRunRepository runRepository,
            PredictionRunAssetInputRepository inputRepository,
            AuditService auditService,
            PlatformTransactionManager txManager
    ) {
        this.runRepository = runRepository;
        this.inputRepository = inputRepository;
        this.auditService = auditService;
        this.readTx = new TransactionTemplate(txManager);
        this.readTx.setReadOnly(true);
    }

    public P3Dtos.RunProvenanceResponse getRunProvenance(UUID sessionId, UUID runId, Authentication auth) {
        return readTx.execute(status -> {
            PredictionRunEntity run = runRepository.findByRunIdAndSession_SessionId(runId, sessionId)
                    .orElseThrow(() -> new ApiExceptions.ResourceNotFoundException("RUN_NOT_FOUND", "Prediction run not found."));
            List<PredictionRunAssetInputEntity> pinned = inputRepository
                    .findAllBySessionIdAndRunIdOrderByStreamKindAsc(sessionId, runId);
            List<P3Dtos.RunInputAssetProvenanceDto> inputDtos = pinned.stream()
                    .map(p -> new P3Dtos.RunInputAssetProvenanceDto(
                            p.getInputId(),
                            p.getStreamKind(),
                            p.getAssetSource(),
                            p.getAssetVersionId(),
                            p.getLegacyStreamAssetId(),
                            p.getVersionNumber(),
                            p.getSha256Hex(),
                            p.getByteSize(),
                            p.getCreatedAt()
                    ))
                    .toList();
            auditService.recordIndependent(auth, "RUN_PROVENANCE_READ", "run:" + runId, DomainEnums.AuditOutcome.ALLOW);
            return new P3Dtos.RunProvenanceResponse(
                    run.getRunId(),
                    sessionId,
                    run.getSession().getTenantId(),
                    run.getSession().getPatient().getPatientPseudonym(),
                    run.getJobStatus(),
                    run.getAssetSource(),
                    run.getInputContractVersion(),
                    run.getInputSnapshotSha256(),
                    run.getModelVersion().getModelTag(),
                    run.getModelBundleSha256() != null ? run.getModelBundleSha256() : run.getModelVersion().getBundleSha256(),
                    run.getModelManifestUri() != null ? run.getModelManifestUri() : run.getModelVersion().getManifestKey(),
                    run.getCalibratorSha256(),
                    run.getPreprocessingDigest(),
                    run.getRuntimeVersion(),
                    run.getOutputNpzSha256(),
                    run.getIdempotencyKey(),
                    run.getCreatedAt(),
                    run.getStartedAt(),
                    run.getCompletedAt(),
                    inputDtos,
                    DISCLAIMER
            );
        });
    }
}
