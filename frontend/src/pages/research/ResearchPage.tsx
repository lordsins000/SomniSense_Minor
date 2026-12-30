import { CheckCircle2, Cpu, FlaskConical, RefreshCw, ShieldAlert, ShieldCheck } from 'lucide-react';
import { useModelsQuery } from '@/hooks';
import { useActiveModelInputContractQuery, useActiveModelRuntimeReadinessQuery } from '@/hooks/useStudyAssets';
import { STREAM_KIND_PLAIN_LABEL } from '@/lib/recordings/fileInspector';
import {
  Badge,
  Button,
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
  EmptyState,
  ErrorState,
  LoadingState,
  StatusBadge,
} from '@/components/ui';

export function ResearchPage() {
  const modelsQuery = useModelsQuery(true);
  const runtimeQuery = useActiveModelRuntimeReadinessQuery(true);
  const contractQuery = useActiveModelInputContractQuery(true);
  const models = modelsQuery.data ?? [];
  const activeCount = models.filter((m) => m.activeForResearch).length;
  const runtimeReady = runtimeQuery.data?.ready === true;

  return (
    <div className="ss-fade-in space-y-6">
      <section aria-labelledby="research-heading" className="space-y-2">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div className="space-y-1">
            <h1 id="research-heading" className="text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
              Research Models &amp; Provenance
            </h1>
            <p className="max-w-3xl text-sm text-ink-secondary">
              Technical workspace for registered P6B model bundles, live runtime readiness, calibration commitments, input contracts, and SHA-256 provenance. Read-only by design.
            </p>
          </div>
          <Button
            type="button"
            variant="outline"
            size="sm"
            loading={modelsQuery.isFetching || runtimeQuery.isFetching}
            onClick={() => {
              void modelsQuery.refetch();
              void runtimeQuery.refetch();
              void contractQuery.refetch();
            }}
            leftIcon={<RefreshCw className="size-3.5" />}
          >
            Refresh
          </Button>
        </div>
      </section>

      <div className="grid gap-4 sm:grid-cols-3">
        <Card>
          <CardHeader className="border-b-0 pb-1">
            <CardDescription>Live runtime status</CardDescription>
            <CardTitle className="flex items-center gap-2 text-lg">
              {runtimeReady ? (
                <>
                  <CheckCircle2 className="size-5 text-status-success-fg" aria-hidden="true" />
                  <span>READY</span>
                </>
              ) : runtimeQuery.isError ? (
                <>
                  <ShieldAlert className="size-5 text-status-danger-fg" aria-hidden="true" />
                  <span>Unavailable</span>
                </>
              ) : (
                <>
                  <ShieldAlert className="size-5 text-status-warning-fg" aria-hidden="true" />
                  <span>{runtimeQuery.data?.status ?? 'Checking…'}</span>
                </>
              )}
            </CardTitle>
          </CardHeader>
          <CardContent className="pt-0 text-xs text-ink-muted">
            {runtimeReady ? 'Verified bundle loaded for inference' : 'Live inference probe'}
          </CardContent>
        </Card>

        <Card>
          <CardHeader className="border-b-0 pb-1">
            <CardDescription>Registered model versions</CardDescription>
            <CardTitle className="text-2xl font-mono tabular-nums">{models.length}</CardTitle>
          </CardHeader>
          <CardContent className="pt-0 text-xs text-ink-muted">From model registry</CardContent>
        </Card>

        <Card>
          <CardHeader className="border-b-0 pb-1">
            <CardDescription>Active for research</CardDescription>
            <CardTitle className="text-2xl font-mono tabular-nums">{activeCount}</CardTitle>
          </CardHeader>
          <CardContent className="pt-0 text-xs text-ink-muted">Immutable verified bundle</CardContent>
        </Card>
      </div>

      {/* Authoritative Active Model Input Contract */}
      {contractQuery.data && (
        <Card>
          <CardHeader>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div>
                <CardTitle className="flex items-center gap-2 text-base">
                  <Cpu className="size-4 text-accent" aria-hidden="true" />
                  <span>Active Model Input Contract</span>
                </CardTitle>
                <CardDescription>
                  Exact modalities consumed vs. accepted-unused by <code className="font-mono text-xs">{contractQuery.data.modelTag}</code>
                </CardDescription>
              </div>
              <Badge variant="neutral" mono>{contractQuery.data.calibrationKind}</Badge>
            </div>
          </CardHeader>
          <CardContent>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[540px] text-left text-xs">
                <thead>
                  <tr className="border-b border-border text-ink-muted">
                    <th className="py-2 pr-4 font-medium">Modality</th>
                    <th className="py-2 pr-4 font-medium">Contract Role</th>
                    <th className="py-2 pr-4 font-medium">Consumed by P6B</th>
                    <th className="py-2 pr-4 font-medium">Expected Format</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {contractQuery.data.modalities.map((m) => (
                    <tr key={m.streamKind}>
                      <td className="py-2.5 pr-4 font-medium text-ink">
                        {STREAM_KIND_PLAIN_LABEL[m.streamKind] ?? m.streamKind}
                        <span className="block font-mono text-[10px] text-ink-muted">{m.streamKind}</span>
                      </td>
                      <td className="py-2.5 pr-4">
                        <Badge variant={m.requirement === 'REQUIRED' ? 'success' : 'neutral'}>
                          {m.requirement.replace(/_/g, ' ')}
                        </Badge>
                      </td>
                      <td className="py-2.5 pr-4 font-medium">
                        {m.consumedByActiveModel ? (
                          <span className="text-status-success-fg">Yes — model input</span>
                        ) : (
                          <span className="text-ink-muted">No — stored only</span>
                        )}
                      </td>
                      <td className="py-2.5 pr-4 text-ink-secondary">{m.expectedFormat}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </CardContent>
        </Card>
      )}

      {modelsQuery.isLoading && <LoadingState label="Loading registered model versions" />}
      {modelsQuery.isError && (
        <ErrorState
          title={modelsQuery.error.title}
          description={modelsQuery.error.message}
          code={modelsQuery.error.code}
          onRetry={() => void modelsQuery.refetch()}
        />
      )}
      {modelsQuery.isSuccess && models.length === 0 && (
        <EmptyState
          icon={<FlaskConical className="size-8" aria-hidden="true" />}
          title="No model versions registered"
          description="Spring Boot returned zero registered model entries from /api/v1/models."
        />
      )}

      {modelsQuery.isSuccess && models.length > 0 && (
        <section aria-labelledby="models-list-heading" className="space-y-4">
          <h2 id="models-list-heading" className="text-base font-semibold text-ink">
            Registered Bundles &amp; Calibration Lineage
          </h2>
          <div className="grid gap-4">
            {models.map((model) => (
              <Card key={model.modelVersionId}>
                <CardHeader>
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <CardTitle className="font-mono text-base">{model.modelTag}</CardTitle>
                      <StatusBadge
                        status={model.activeForResearch ? 'active' : 'planned'}
                        label={model.activeForResearch ? 'Active for Research' : 'Inactive'}
                      />
                    </div>
                    <Badge variant="neutral" mono>{model.calibrationKind}</Badge>
                  </div>
                  <CardDescription>{model.architecture}</CardDescription>
                </CardHeader>
                <CardContent>
                  <dl className="grid gap-3 text-xs sm:grid-cols-2">
                    <div>
                      <dt className="font-medium text-ink-muted">Model Version ID</dt>
                      <dd className="mt-0.5 break-all font-mono text-ink">{model.modelVersionId}</dd>
                    </div>
                    <div>
                      <dt className="font-medium text-ink-muted">Registered At (UTC)</dt>
                      <dd className="mt-0.5 font-mono text-ink">{new Date(model.createdAt).toISOString()}</dd>
                    </div>
                    <div className="sm:col-span-2">
                      <dt className="font-medium text-ink-muted">Bundle SHA-256 Commitment</dt>
                      <dd className="mt-0.5 break-all font-mono text-ink">{model.bundleSha256}</dd>
                    </div>
                    <div className="sm:col-span-2">
                      <dt className="font-medium text-ink-muted">Calibrator SHA-256</dt>
                      <dd className="mt-0.5 break-all font-mono text-ink">{model.calibratorSha256 ?? 'N/A'}</dd>
                    </div>
                  </dl>
                </CardContent>
              </Card>
            ))}
          </div>
        </section>
      )}

      <div role="note" className="flex items-start gap-2 rounded-lg border border-status-warning-border bg-status-warning-bg px-4 py-3 text-xs text-status-warning-fg">
        <ShieldCheck className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
        <p>
          <strong>Non-clinical research prototype:</strong> Model retraining, replacement, and artifact manipulation are disabled. Registered models are strictly for retrospective research evaluation.
        </p>
      </div>
    </div>
  );
}

export default ResearchPage;
