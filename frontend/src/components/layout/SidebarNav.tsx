import { useState } from 'react';
import { NavLink, useLocation } from 'react-router';
import { ChevronDown, ChevronRight, Microscope, ShieldCheck } from 'lucide-react';
import { cn } from '@/lib/cn';
import { useOptionalAuth } from '@/lib/auth';
import { NAV_GROUP_LABELS, NAV_GROUP_ORDER, NAV_ITEMS } from '@/config/navigation';
import { Separator } from '@/components/ui';

export interface SidebarNavProps {
  onNavigate?: () => void;
  showBrandHeader?: boolean;
}

const STAFF_ROLES = ['researcher_analyst', 'clinician_reviewer', 'ml_operator', 'system_admin'] as const;

function roleWorkspaceLabel(auth: ReturnType<typeof useOptionalAuth>): string {
  if (!auth || auth.status !== 'authenticated') return 'Research workspace';
  if (auth.hasRole('patient') && !auth.hasAnyRole(STAFF_ROLES)) return 'Participant portal';
  if (auth.hasRole('system_admin') && !auth.hasAnyRole(['researcher_analyst', 'clinician_reviewer'])) return 'Administration';
  if (auth.hasRole('clinician_reviewer') && !auth.hasRole('researcher_analyst')) return 'Doctor workspace';
  if (auth.hasRole('ml_operator') && !auth.hasAnyRole(['researcher_analyst', 'clinician_reviewer'])) return 'Research & ML';
  return 'Research workspace';
}

export function SidebarNav({ onNavigate, showBrandHeader = true }: SidebarNavProps) {
  const auth = useOptionalAuth();
  const location = useLocation();
  const [showAdvanced, setShowAdvanced] = useState(() => location.pathname.startsWith('/simulator'));

  const isPatientOnly =
    auth?.status === 'authenticated' &&
    auth.hasRole('patient') &&
    !auth.hasAnyRole(STAFF_ROLES);

  const workspaceSubtitle = roleWorkspaceLabel(auth);

  const isItemVisible = (item: (typeof NAV_ITEMS)[number], includeAdvanced: boolean) => {
    if (Boolean(item.advancedOnly) && !includeAdvanced) return false;
    if (auth === null || auth.status !== 'authenticated') return item.id !== 'patient-portal';
    if (isPatientOnly) return item.id === 'patient-portal' || item.id === 'settings';
    if (item.id === 'patient-portal') return false;
    return item.allowedRoles === undefined || auth.hasAnyRole(item.allowedRoles);
  };

  const advancedItems = NAV_ITEMS.filter((item) => item.advancedOnly && isItemVisible(item, true));

  return (
    <div className="flex h-full flex-col bg-panel text-ink">
      {showBrandHeader && (
        <>
          <div className="flex items-center gap-3 px-4 py-4">
            <div
              className="flex size-9 shrink-0 items-center justify-center rounded-lg border border-accent-border bg-accent-soft text-accent shadow-xs"
              aria-hidden="true"
            >
              <Microscope className="size-5" />
            </div>
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold tracking-tight text-ink">
                SOMNISENSE
              </p>
              <p className="truncate text-xs text-ink-muted">{workspaceSubtitle}</p>
            </div>
          </div>
          <Separator />
        </>
      )}

      <nav aria-label="Primary workspace navigation" className="flex-1 overflow-y-auto px-3 py-4">
        <div className="space-y-5">
          {NAV_GROUP_ORDER.map((groupId) => {
            const visibleItems = NAV_ITEMS.filter(
              (item) => item.group === groupId && isItemVisible(item, false),
            );
            if (visibleItems.length === 0) return null;
            return (
              <div key={groupId}>
                <p className="mb-1.5 px-2.5 text-[11px] font-semibold tracking-wider text-ink-muted uppercase">
                  {isPatientOnly && groupId === 'governance' ? 'Account' : NAV_GROUP_LABELS[groupId]}
                </p>
                <ul role="list" className="space-y-0.5">
                  {visibleItems.map((item) => {
                    const Icon = item.icon;
                    return (
                      <li key={item.id}>
                        <NavLink
                          to={item.path}
                          end={item.path === '/'}
                          onClick={onNavigate}
                          className={({ isActive }) =>
                            cn(
                              'group flex min-h-9 items-center gap-2.5 rounded-md px-2.5 py-2 text-sm font-medium transition-colors',
                              'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus',
                              isActive
                                ? 'border border-accent-border bg-accent-soft text-accent shadow-xs'
                                : 'border border-transparent text-ink-secondary hover:bg-subtle hover:text-ink',
                            )
                          }
                        >
                          {({ isActive }) => (
                            <>
                              <Icon
                                className={cn(
                                  'size-4 shrink-0',
                                  isActive ? 'text-accent' : 'text-ink-muted group-hover:text-ink',
                                )}
                                aria-hidden="true"
                              />
                              <span className="truncate">{item.label}</span>
                            </>
                          )}
                        </NavLink>
                      </li>
                    );
                  })}
                </ul>
              </div>
            );
          })}

          {!isPatientOnly && advancedItems.length > 0 && (
            <div className="pt-1">
              <button
                type="button"
                aria-expanded={showAdvanced}
                aria-controls="sidebar-advanced-tools"
                onClick={() => setShowAdvanced((v) => !v)}
                className="flex w-full items-center justify-between rounded-md px-2.5 py-1.5 text-[11px] font-semibold tracking-wider text-ink-muted uppercase hover:bg-subtle hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
              >
                <span>Advanced Tools</span>
                {showAdvanced ? (
                  <ChevronDown className="size-3.5" aria-hidden="true" />
                ) : (
                  <ChevronRight className="size-3.5" aria-hidden="true" />
                )}
              </button>
              {showAdvanced && (
                <ul id="sidebar-advanced-tools" role="list" className="mt-1 space-y-0.5">
                  {advancedItems.map((item) => {
                    const Icon = item.icon;
                    return (
                      <li key={item.id}>
                        <NavLink
                          to={item.path}
                          onClick={onNavigate}
                          className={({ isActive }) =>
                            cn(
                              'group flex min-h-9 items-center gap-2.5 rounded-md px-2.5 py-2 text-sm font-medium transition-colors',
                              'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus',
                              isActive
                                ? 'border border-accent-border bg-accent-soft text-accent'
                                : 'border border-transparent text-ink-secondary hover:bg-subtle hover:text-ink',
                            )
                          }
                        >
                          {({ isActive }) => (
                            <>
                              <Icon
                                className={cn(
                                  'size-4 shrink-0',
                                  isActive ? 'text-accent' : 'text-ink-muted group-hover:text-ink',
                                )}
                                aria-hidden="true"
                              />
                              <span className="truncate">{item.label}</span>
                            </>
                          )}
                        </NavLink>
                      </li>
                    );
                  })}
                </ul>
              )}
            </div>
          )}
        </div>
      </nav>

      <Separator />
      <div className="flex items-start gap-2.5 bg-subtle px-4 py-3 text-xs text-ink-muted">
        <ShieldCheck className="mt-0.5 size-4 shrink-0 text-success" aria-hidden="true" />
        <div className="min-w-0">
          <p className="font-medium text-ink-secondary">{isPatientOnly ? 'Private portal' : workspaceSubtitle}</p>
          <p className="mt-0.5 text-[11px] leading-snug">
            {isPatientOnly
              ? 'Only clinician-released reports appear here.'
              : 'Navigation reflects your assigned role permissions.'}
          </p>
        </div>
      </div>
    </div>
  );
}
