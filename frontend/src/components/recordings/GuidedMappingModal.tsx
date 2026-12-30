import { useEffect, useMemo, useState } from 'react';
import { AlertTriangle } from 'lucide-react';
import type { StreamKind } from '@/types/api';
import type { ColumnCandidate, StudyAssetVersionResponse } from '@/types/api/p2';
import { useConfirmAssetMappingMutation } from '@/hooks/useStudyAssets';
import { Button, Card, CardContent, CardDescription, CardHeader, CardTitle, Input, Label } from '@/components/ui';

interface GuidedMappingModalProps {
  sessionId: string;
  asset: StudyAssetVersionResponse;
  onClose: () => void;
}

const STREAM_OPTIONS: { value: StreamKind; label: string }[] = [
  { value: 'SPO2_1HZ_CSV', label: 'SpO₂ (1 Hz CSV — Required by P6B)' },
  { value: 'RAW_AUDIO_WAV', label: 'Respiratory Audio (PCM16 WAV — Required by P6B)' },
  { value: 'HR_1HZ_CSV', label: 'Heart Rate (1 Hz CSV — Accepted, not consumed by P6B)' },
  { value: 'ANNOTATIONS_JSON', label: 'Annotations (JSON — Supplementary only)' },
];

function isChannelCompatible(format: StudyAssetVersionResponse['detectedFormat'], kind: StreamKind): boolean {
  switch (format) {
    case 'WAV_PCM16':
      return kind === 'RAW_AUDIO_WAV';
    case 'CSV':
      return kind === 'SPO2_1HZ_CSV' || kind === 'HR_1HZ_CSV';
    case 'JSON':
      return kind === 'ANNOTATIONS_JSON';
    case 'WAV_OTHER':
    case 'UNKNOWN':
    default:
      return false;
  }
}

export function GuidedMappingModal({ sessionId, asset, onClose }: GuidedMappingModalProps) {
  const columns = useMemo<ColumnCandidate[]>(() => {
    const raw = asset.detectionEvidence?.columns;
    return Array.isArray(raw) ? (raw as ColumnCandidate[]) : [];
  }, [asset.detectionEvidence]);

  const compatibleOptions = useMemo(
    () => STREAM_OPTIONS.filter((opt) => isChannelCompatible(asset.detectedFormat, opt.value)),
    [asset.detectedFormat],
  );

  const initialStreamKind: StreamKind | '' =
    asset.streamKind && isChannelCompatible(asset.detectedFormat, asset.streamKind)
      ? asset.streamKind
      : '';
  const [streamKind, setStreamKind] = useState<StreamKind | ''>(initialStreamKind);
  const [timestampColumn, setTimestampColumn] = useState<string>(
    columns.find((c) => c.role === 'TIMESTAMP')?.name ?? '',
  );
  const [measurementColumn, setMeasurementColumn] = useState<string>(
    columns.find((c) => c.role === 'SPO2' || c.role === 'HR' || c.role === 'NUMERIC')?.name ?? '',
  );
  const [timezoneOverride, setTimezoneOverride] = useState<string>(asset.clockTimezone ?? '');
  const [rationale, setRationale] = useState<string>('');
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const confirmMutation = useConfirmAssetMappingMutation(sessionId);
  const isSelectedCompatible = streamKind !== '' && isChannelCompatible(asset.detectedFormat, streamKind);
  const showCsvPickers =
    asset.detectedFormat === 'CSV' &&
    columns.length > 0 &&
    (streamKind === 'SPO2_1HZ_CSV' || streamKind === 'HR_1HZ_CSV');

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !confirmMutation.isPending) {
        onClose();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [confirmMutation.isPending, onClose]);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!isSelectedCompatible) {
      setErrorMsg('Select a supported channel compatible with the detected file format.');
      return;
    }
    setErrorMsg(null);
    try {
      await confirmMutation.mutateAsync({
        assetVersionId: asset.assetVersionId,
        body: {
          streamKind,
          timestampColumn: showCsvPickers ? timestampColumn.trim() || null : null,
          measurementColumn: showCsvPickers ? measurementColumn.trim() || null : null,
          timezoneOverride: timezoneOverride.trim() || null,
          rationale: rationale.trim() || null,
        },
      });
      onClose();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'Unable to save mapping confirmation.');
    }
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="guided-mapping-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
    >
      <Card className="w-full max-w-lg">
        <CardHeader>
          <CardTitle id="guided-mapping-title" className="flex items-center gap-2 text-base">
            <AlertTriangle className="size-4 text-status-warning-fg" aria-hidden="true" />
            <span>Guided Channel &amp; Column Mapping</span>
          </CardTitle>
          <CardDescription>
            Confirm the physiological channel for <strong>{asset.originalFilename}</strong> (v
            {asset.versionNumber}, format <code className="font-mono">{asset.detectedFormat}</code>).
            Confirming creates a new immutable version while retaining prior mapping history.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <form onSubmit={(e) => void handleSubmit(e)} className="space-y-4">
            {compatibleOptions.length === 0 ? (
              <p className="rounded-md border border-status-danger-border bg-status-danger-bg px-3 py-2 text-xs text-status-danger-fg">
                Detected format <code className="font-mono">{asset.detectedFormat}</code> is not compatible
                with any supported physiological channel and cannot be mapped.
              </p>
            ) : (
              <div className="space-y-1">
                <Label htmlFor="mapping-channel">Assigned channel</Label>
                <select
                  id="mapping-channel"
                  value={streamKind}
                  disabled={confirmMutation.isPending}
                  onChange={(e) => setStreamKind(e.target.value as StreamKind | '')}
                  className="h-9 w-full rounded-md border border-border-control bg-panel px-2.5 text-sm text-ink"
                >
                  <option value="">Select a compatible channel…</option>
                  {STREAM_OPTIONS.map((opt) => {
                    const compatible = isChannelCompatible(asset.detectedFormat, opt.value);
                    return (
                      <option key={opt.value} value={opt.value} disabled={!compatible}>
                        {opt.label}{compatible ? '' : ' (incompatible format)'}
                      </option>
                    );
                  })}
                </select>
              </div>
            )}

            {showCsvPickers && (
              <>
                <div className="space-y-1">
                  <Label htmlFor="mapping-ts-col">Timestamp column</Label>
                  <select
                    id="mapping-ts-col"
                    value={timestampColumn}
                    disabled={confirmMutation.isPending}
                    onChange={(e) => setTimestampColumn(e.target.value)}
                    className="h-9 w-full rounded-md border border-border-control bg-panel px-2.5 text-sm text-ink"
                  >
                    <option value="">Auto / none</option>
                    {columns.map((c) => (
                      <option key={c.name} value={c.name}>
                        {c.name} (role: {c.role}
                        {c.detectedUnit ? `, unit: ${c.detectedUnit}` : ''})
                      </option>
                    ))}
                  </select>
                </div>

                <div className="space-y-1">
                  <Label htmlFor="mapping-meas-col">Measurement column</Label>
                  <select
                    id="mapping-meas-col"
                    value={measurementColumn}
                    disabled={confirmMutation.isPending}
                    onChange={(e) => setMeasurementColumn(e.target.value)}
                    className="h-9 w-full rounded-md border border-border-control bg-panel px-2.5 text-sm text-ink"
                  >
                    <option value="">Auto / none</option>
                    {columns.map((c) => (
                      <option key={c.name} value={c.name}>
                        {c.name}
                        {c.minValue !== null && c.maxValue !== null
                          ? ` [${c.minValue}..${c.maxValue}]`
                          : ''}
                      </option>
                    ))}
                  </select>
                </div>
              </>
            )}

            <div className="space-y-1">
              <Label htmlFor="mapping-tz">Timezone (optional, e.g. UTC or Asia/Kolkata)</Label>
              <Input
                id="mapping-tz"
                value={timezoneOverride}
                disabled={confirmMutation.isPending}
                onChange={(e) => setTimezoneOverride(e.target.value)}
                placeholder="Only enter if absent from source file"
              />
            </div>

            <div className="space-y-1">
              <Label htmlFor="mapping-rationale">Rationale (optional)</Label>
              <Input
                id="mapping-rationale"
                value={rationale}
                disabled={confirmMutation.isPending}
                onChange={(e) => setRationale(e.target.value)}
                placeholder="e.g. Confirmed column matches oximeter export"
              />
            </div>

            {errorMsg && <p className="text-xs text-status-danger-fg">{errorMsg}</p>}

            <div className="flex justify-end gap-2 pt-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={confirmMutation.isPending}
                onClick={onClose}
              >
                Cancel
              </Button>
              <Button
                type="submit"
                variant="primary"
                size="sm"
                disabled={!isSelectedCompatible || confirmMutation.isPending}
                loading={confirmMutation.isPending}
              >
                Confirm Mapping
              </Button>
            </div>
          </form>
        </CardContent>
      </Card>
    </div>
  );
}
