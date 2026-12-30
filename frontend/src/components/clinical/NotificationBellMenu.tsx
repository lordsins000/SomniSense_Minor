import { useEffect, useState } from 'react';
import { Bell, Check } from 'lucide-react';
import { useAuth } from '@/lib/auth';
import {
  useMarkNotificationReadMutation,
  useNotificationUnreadCountQuery,
  useWorkflowNotificationsQuery,
} from '@/hooks/useClinicalWorkflow';
import { Button, IconButton } from '@/components/ui';

/**
 * Outer guard component: mounts zero React Query observers when unauthenticated
 * or when the active role (e.g. system_admin) has zero clinical notification access.
 * Ensures sign-out and HTTP 401 teardown leave QueryCache completely empty.
 */
export function NotificationBellMenu() {
  const { status, hasRole } = useAuth();
  const eligible =
    status === 'authenticated' &&
    (hasRole('clinician_reviewer') || hasRole('researcher_analyst') || hasRole('patient'));

  if (!eligible) {
    return null;
  }

  return <NotificationBellContent />;
}

function NotificationBellContent() {
  const [open, setOpen] = useState(false);

  const unreadQuery = useNotificationUnreadCountQuery(true);
  const listQuery = useWorkflowNotificationsQuery(open);
  const markRead = useMarkNotificationReadMutation();

  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') setOpen(false);
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open]);

  const unreadCount = unreadQuery.data?.unreadCount ?? 0;

  return (
    <div className="relative">
      <div className="relative inline-flex">
        <IconButton
          aria-label={`Notifications${unreadCount > 0 ? ` (${unreadCount} unread)` : ''}`}
          aria-expanded={open}
          icon={<Bell className="size-4" />}
          variant="ghost"
          onClick={() => setOpen((prev) => !prev)}
        />
        {unreadCount > 0 && (
          <span
            aria-hidden="true"
            className="pointer-events-none absolute -right-0.5 -top-0.5 inline-flex min-w-4 items-center justify-center rounded-full bg-accent px-1 text-[10px] font-semibold text-white"
          >
            {unreadCount > 9 ? '9+' : unreadCount}
          </span>
        )}
      </div>

      {open && (
        <div
          role="region"
          aria-label="Workflow notifications"
          className="absolute right-0 z-50 mt-2 w-80 max-w-[calc(100vw-2rem)] rounded-lg border border-border bg-panel p-3 shadow-lg"
        >
          <div className="mb-2 flex items-center justify-between">
            <span className="text-xs font-semibold text-ink">Notifications</span>
            <Button variant="ghost" size="sm" onClick={() => setOpen(false)}>
              Close
            </Button>
          </div>

          {listQuery.isLoading && (
            <p className="py-4 text-center text-xs text-ink-muted">Loading notifications...</p>
          )}
          {listQuery.isError && (
            <p role="alert" className="py-4 text-center text-xs text-status-danger-fg">
              Unable to load notifications.
            </p>
          )}
          {markRead.isError && (
            <p role="alert" className="mb-2 rounded-md border border-status-danger-border bg-status-danger-bg px-2.5 py-1.5 text-xs text-status-danger-fg">
              Unable to mark notification as read.
            </p>
          )}
          {listQuery.data && listQuery.data.length === 0 && (
            <p className="py-4 text-center text-xs text-ink-muted">No notifications yet.</p>
          )}
          {listQuery.data && listQuery.data.length > 0 && (
            <ul className="max-h-72 space-y-2 overflow-y-auto">
              {listQuery.data.map((n) => (
                <li
                  key={n.notificationId}
                  className={`rounded-md border p-2.5 text-xs ${
                    n.readAt ? 'border-border bg-subtle/50' : 'border-accent-border bg-accent-soft/20'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <span className="font-semibold text-ink">{n.title}</span>
                    {!n.readAt && (
                      <Button
                        variant="ghost"
                        size="sm"
                        disabled={markRead.isPending}
                        onClick={() => markRead.mutate(n.notificationId)}
                        aria-label="Mark notification read"
                      >
                        <Check className="size-3.5" />
                      </Button>
                    )}
                  </div>
                  <p className="mt-1 text-ink-secondary">{n.message}</p>
                  <p className="mt-1 text-[10px] text-ink-muted">
                    {new Date(n.createdAt).toLocaleString()}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </div>
      )}
    </div>
  );
}
