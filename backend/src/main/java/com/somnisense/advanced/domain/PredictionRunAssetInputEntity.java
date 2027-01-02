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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Append-only, immutable snapshot pinning the exact recording asset version (or legacy stream_assets row)
 * consumed by a prediction_run. Guaranteed immutable by DB trigger trg_prediction_run_asset_inputs_immutable (V20).
 */
@Entity
@Table(name = "prediction_run_asset_inputs")
public class PredictionRunAssetInputEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "input_id", nullable = false, updatable = false)
    private UUID inputId;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "run_id", nullable = false, updatable = false)
    private UUID runId;

    @Enumerated(EnumType.STRING)
    @Column(name = "stream_kind", nullable = false, updatable = false)
    private DomainEnums.StreamKind streamKind;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_source", nullable = false, updatable = false)
    private DomainEnums.AssetSource assetSource;

    @Column(name = "asset_version_id", updatable = false)
    private UUID assetVersionId;

    @Column(name = "legacy_stream_asset_id", updatable = false)
    private UUID legacyStreamAssetId;

    @Column(name = "version_number", updatable = false)
    private Integer versionNumber;

    @Column(name = "storage_uri", nullable = false, updatable = false)
    private String storageUri;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "sha256_hex", nullable = false, updatable = false, length = 64, columnDefinition = "char(64)")
    private String sha256Hex;

    @Column(name = "byte_size", nullable = false, updatable = false)
    private long byteSize;

    @Column(name = "timestamp_column", updatable = false)
    private String timestampColumn;

    @Column(name = "measurement_column", updatable = false)
    private String measurementColumn;

    @Column(name = "timezone_override", updatable = false)
    private String timezoneOverride;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected PredictionRunAssetInputEntity() {
    }

    public PredictionRunAssetInputEntity(
            UUID tenantId,
            UUID sessionId,
            UUID runId,
            DomainEnums.StreamKind streamKind,
            DomainEnums.AssetSource assetSource,
            UUID assetVersionId,
            UUID legacyStreamAssetId,
            Integer versionNumber,
            String storageUri,
            String sha256Hex,
            long byteSize
    ) {
        this(tenantId, sessionId, runId, streamKind, assetSource, assetVersionId,
                legacyStreamAssetId, versionNumber, storageUri, sha256Hex, byteSize, null, null, null);
    }

    public PredictionRunAssetInputEntity(
            UUID tenantId,
            UUID sessionId,
            UUID runId,
            DomainEnums.StreamKind streamKind,
            DomainEnums.AssetSource assetSource,
            UUID assetVersionId,
            UUID legacyStreamAssetId,
            Integer versionNumber,
            String storageUri,
            String sha256Hex,
            long byteSize,
            String timestampColumn,
            String measurementColumn,
            String timezoneOverride
    ) {
        this.tenantId = tenantId;
        this.sessionId = sessionId;
        this.runId = runId;
        this.streamKind = streamKind;
        this.assetSource = assetSource;
        this.assetVersionId = assetVersionId;
        this.legacyStreamAssetId = legacyStreamAssetId;
        this.versionNumber = versionNumber;
        this.storageUri = storageUri;
        this.sha256Hex = sha256Hex;
        this.byteSize = byteSize;
        this.timestampColumn = timestampColumn;
        this.measurementColumn = measurementColumn;
        this.timezoneOverride = timezoneOverride;
        this.createdAt = Instant.now();
    }

    public UUID getInputId() { return inputId; }
    public UUID getTenantId() { return tenantId; }
    public UUID getSessionId() { return sessionId; }
    public UUID getRunId() { return runId; }
    public DomainEnums.StreamKind getStreamKind() { return streamKind; }
    public DomainEnums.AssetSource getAssetSource() { return assetSource; }
    public UUID getAssetVersionId() { return assetVersionId; }
    public UUID getLegacyStreamAssetId() { return legacyStreamAssetId; }
    public Integer getVersionNumber() { return versionNumber; }
    public String getStorageUri() { return storageUri; }
    public String getSha256Hex() { return sha256Hex; }
    public long getByteSize() { return byteSize; }
    public String getTimestampColumn() { return timestampColumn; }
    public String getMeasurementColumn() { return measurementColumn; }
    public String getTimezoneOverride() { return timezoneOverride; }
    public Instant getCreatedAt() { return createdAt; }
}
