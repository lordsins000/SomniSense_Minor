package com.somnisense.advanced.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "asset_mapping_decisions")
public class AssetMappingDecisionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "decision_id", nullable = false, updatable = false)
    private UUID decisionId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "asset_version_id", nullable = false, updatable = false)
    private UUID assetVersionId;

    @Column(name = "prior_stream_kind", updatable = false)
    private String priorStreamKind;

    @Enumerated(EnumType.STRING)
    @Column(name = "assigned_stream_kind", nullable = false, updatable = false)
    private DomainEnums.StreamKind assignedStreamKind;

    @Column(name = "timestamp_column", updatable = false)
    private String timestampColumn;

    @Column(name = "measurement_column", updatable = false)
    private String measurementColumn;

    @Column(name = "timezone_override", updatable = false)
    private String timezoneOverride;

    @Enumerated(EnumType.STRING)
    @Column(name = "decision_source", nullable = false, updatable = false)
    private DomainEnums.MappingDecisionSource decisionSource;

    @Column(name = "rationale", updatable = false)
    private String rationale;

    @Column(name = "decided_by_subject", nullable = false, updatable = false)
    private String decidedBySubject;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt = Instant.now();

    protected AssetMappingDecisionEntity() {
    }

    public AssetMappingDecisionEntity(
            UUID tenantId,
            UUID sessionId,
            UUID assetVersionId,
            String priorStreamKind,
            DomainEnums.StreamKind assignedStreamKind,
            String timestampColumn,
            String measurementColumn,
            String timezoneOverride,
            DomainEnums.MappingDecisionSource decisionSource,
            String rationale,
            String decidedBySubject
    ) {
        this.tenantId = tenantId;
        this.sessionId = sessionId;
        this.assetVersionId = assetVersionId;
        this.priorStreamKind = priorStreamKind;
        this.assignedStreamKind = assignedStreamKind;
        this.timestampColumn = timestampColumn;
        this.measurementColumn = measurementColumn;
        this.timezoneOverride = timezoneOverride;
        this.decisionSource = decisionSource;
        this.rationale = rationale;
        this.decidedBySubject = decidedBySubject;
        this.decidedAt = Instant.now();
    }

    public UUID getDecisionId() { return decisionId; }
    public UUID getTenantId() { return tenantId; }
    public UUID getSessionId() { return sessionId; }
    public UUID getAssetVersionId() { return assetVersionId; }
    public String getPriorStreamKind() { return priorStreamKind; }
    public DomainEnums.StreamKind getAssignedStreamKind() { return assignedStreamKind; }
    public String getTimestampColumn() { return timestampColumn; }
    public String getMeasurementColumn() { return measurementColumn; }
    public String getTimezoneOverride() { return timezoneOverride; }
    public DomainEnums.MappingDecisionSource getDecisionSource() { return decisionSource; }
    public String getRationale() { return rationale; }
    public String getDecidedBySubject() { return decidedBySubject; }
    public Instant getDecidedAt() { return decidedAt; }
}
