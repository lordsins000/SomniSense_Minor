import { Info } from 'lucide-react';

export function NonClinicalBanner() {
  return (
    <div
      role="region"
      aria-label="Research prototype disclaimer"
      className="border-b border-status-warning-border/60 bg-status-warning-bg px-4 py-1.5 text-status-warning-fg"
    >
      <div className="mx-auto flex max-w-7xl items-center justify-center gap-2 text-center text-xs font-medium sm:justify-start">
        <Info className="size-3.5 shrink-0" aria-hidden="true" />
        <span>
          <strong>Non-clinical research prototype</strong> — outputs are for research review only, not diagnosis or screening.
        </span>
      </div>
    </div>
  );
}
