import { useState } from 'react';
import { Download, History, SlidersHorizontal } from 'lucide-react';
import { useStudyAssetVersionsQuery } from '@/hooks/useStudyAssets';
import { downloadOriginalAsset } from '@/lib/api/p2Client';
import { STREAM_KIND_PLAIN_LABEL } from '@/lib/recordings/fileInspector';
import { useAuth } from '@/lib/auth';
import type { StudyAssetVersionResponse } from '@/types/api/p2';
import { Badge, Button, Card, CardContent, CardDescription, CardHeader, CardTitle, LoadingState } from '@/components/ui';
import { GuidedMappingModal } from './GuidedMappingModal';

interface AssetVersionHistoryCardProps {
  sessionId: string;
  canModify: boolean;
}

export function AssetVersionHistoryCard({ sessionId, canModify }: AssetVersionHistoryCardProps) {
  const { apiClient, hasAnyRole } = useAuth();
  const assetsQuery = useStudyAssetVersionsQuery(sessionId, true);
  const [mappingAsset, setMappingAsset] = useState<StudyAssetVersionResponse | null>(null);
  const [downloadingId, setDownloadingId] = useState<string | null>(null);
  const [downloadErr, setDownloadErr] = useState<string | null>(null);
  const canDownload = hasAnyRole(['researcher_analyst', 'clinician_reviewer']);

  if (assetsQuery.isLoading) {
    return <LoadingState label="Loading uploaded file history…" />;
  }

  const assets = Array.isArray(assetsQuery.data) ? assetsQuery.data : [];

  async function handleDownload(asset: StudyAssetVersionResponse) {
    if (downloadingId !== null) return;
    setDownloadErr(null);
    setDownloadingId(asset.assetVersionId);
    try {
      await downloadOriginalAsset(apiClient, sessionId, asset.assetVersionId, asset.originalFilename);
    } catch (err) {
      setDownloadErr(err instanceof Error ? err.message : 'Download failed.');
    } finally {
      setDownloadingId(null);
    }
  }

  return (
    <Card id="asset-version-history">
      <CardHeader>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <CardTitle className="flex items-center gap-2 text-base">
              <History className="size-4 text-accent" aria-hidden="true" />
              <span>Uploaded Files &amp; Version History</span>
            </CardTitle>
            <CardDescription>
              Every uploaded file is stored immutably with SHA-256 verification. Replacements create a new version without overwriting history.
            </CardDescription>
          </div>
          {!assetsQuery.isError && (
            <Badge variant="neutral" mono>{assets.length} version(s)</Badge>
          )}
        </div>
      </CardHeader>
      <CardContent className="space-y-3">
        {downloadErr && <p className="text-xs text-status-danger-fg">{downloadErr}</p>}

        {assetsQuery.isError ? (
          <div className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-status-danger-border bg-status-danger-bg px-3 py-2 text-xs text-status-danger-fg">
            <span>Unable to load asset version history. Please retry.</span>
            <Button type="button" variant="outline" size="sm" onClick={() => void assetsQuery.refetch()}>
              Retry
            </Button>
          </div>
        ) : assets.length === 0 ? (
          <p className="text-xs text-ink-muted">No versioned recordings uploaded yet.</p>
        ) : (
          <ul className="divide-y divide-border rounded-lg border border-border bg-panel">
            {assets.map((asset) => {
              const channelLabel = asset.streamKind
                ? STREAM_KIND_PLAIN_LABEL[asset.streamKind] ?? asset.streamKind
                : 'Unmapped Channel';
              return (
                <li
                  key={asset.assetVersionId}
                  className="flex flex-wrap items-start justify-between gap-3 px-4 py-3 text-xs"
                >
                  <div className="min-w-0 space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-sm font-semibold text-ink">{asset.originalFilename}</span>
                      <Badge variant={asset.isCurrent ? 'success' : 'neutral'}>
                        v{asset.versionNumber} {asset.isCurrent ? 'Current' : 'Superseded'}
                      </Badge>
                      <Badge
                        variant={
                          asset.validationStatus === 'PASS'
                            ? 'success'
                            : asset.validationStatus === 'ERROR'
                              ? 'danger'
                              : asset.validationStatus === 'WARNING'
                                ? 'warning'
                                : 'neutral'
                        }
                      >
                        {asset.validationStatus}
                      </Badge>
                      {asset.mappingStatus === 'NEEDS_MAPPING' && (
                        <Badge variant="warning">Needs Mapping</Badge>
                      )}
                    </div>
                    <p className="text-ink-secondary tabular-nums">
                      {channelLabel}
                      {asset.durationSeconds !== null ? ` · ${asset.durationSeconds.toFixed(1)} s` : ''}
                      {asset.sampleRateHz !== null ? ` · ${asset.sampleRateHz.toLocaleString()} Hz` : ''}
                      {asset.audioChannels !== null ? ` · ${asset.audioChannels} ch` : ''}
                      {' · '}
                      <span className="font-mono text-[11px] text-ink-muted">
                        SHA-256: {asset.sha256Hex.slice(0, 12)}…
                      </span>
                    </p>
                    {asset.validationFindings.length > 0 && (
                      <ul className="mt-1 space-y-0.5 text-[11px] text-ink-muted">
                        {asset.validationFindings.map((f, idx) => (
                          <li key={`${f.code}:${idx}`}>
                            <span className={f.severity === 'ERROR' ? 'font-medium text-status-danger-fg' : ''}>
                              {f.message}
                            </span>
                          </li>
                        ))}
                      </ul>
                    )}
                    {asset.supersedesVersionId && (
                      <p className="text-[11px] text-ink-muted">
                        Supersedes <code className="font-mono">{asset.supersedesVersionId.slice(0, 8)}…</code>
                      </p>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    {canModify &&
                      asset.mappingStatus !== 'REJECTED' &&
                      asset.mappingStatus !== 'UNSUPPORTED' &&
                      (asset.mappingStatus === 'NEEDS_MAPPING' || asset.streamKind === null) && (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => setMappingAsset(asset)}
                          leftIcon={<SlidersHorizontal className="size-3.5" />}
                        >
                          Map Channel
                        </Button>
                      )}
                    {canDownload && (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={downloadingId !== null}
                        loading={downloadingId === asset.assetVersionId}
                        onClick={() => void handleDownload(asset)}
                        leftIcon={<Download className="size-3.5" />}
                      >
                        Download
                      </Button>
                    )}
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </CardContent>

      {mappingAsset && (
        <GuidedMappingModal
          sessionId={sessionId}
          asset={mappingAsset}
          onClose={() => setMappingAsset(null)}
        />
      )}
    </Card>
  );
}
