import type { LucideIcon } from 'lucide-react';
import {
  Activity,
  ClipboardCheck,
  Cpu,
  FileAudio,
  FlaskConical,
  HeartHandshake,
  LayoutDashboard,
  PlaySquare,
  Settings,
  ShieldAlert,
  ShieldCheck,
  Users,
} from 'lucide-react';
import { SOMNISENSE_ROLES, type SomnisenseRole } from '@/types/api';

export type NavGroupId = 'workspace' | 'studies' | 'analysis' | 'research' | 'governance';
export type RouteAvailability = 'active' | 'planned';

export interface NavItem {
  id: string;
  path: string;
  label: string;
  group: NavGroupId;
  icon: LucideIcon;
  summary: string;
  availability: RouteAvailability;
  targetMilestone: string;
  plannedApiPrefix: string;
  requiresAuth?: boolean;
  allowedRoles?: readonly SomnisenseRole[];
  /** Hidden from ordinary primary navigation unless user explicitly opens advanced tools. */
  advancedOnly?: boolean;
}

export const NAV_GROUP_LABELS: Record<NavGroupId, string> = {
  workspace: 'Workspace',
  studies: 'Studies & Data',
  analysis: 'Analysis & Review',
  research: 'Research & Models',
  governance: 'Administration',
};

export const NAV_ITEMS: readonly NavItem[] = [
  {
    id: 'overview',
    path: '/workspace',
    label: 'Dashboard',
    group: 'workspace',
    icon: LayoutDashboard,
    summary: 'Your role-specific home workspace.',
    availability: 'active',
    targetMilestone: 'M5',
    plannedApiPrefix: '/api/v1 (Workstation shell)',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer', 'ml_operator', 'system_admin'],
  },
  {
    id: 'patient-portal',
    path: '/patient-portal',
    label: 'My Portal',
    group: 'workspace',
    icon: HeartHandshake,
    summary: 'View your participation status, released reports, and privacy consent.',
    availability: 'active',
    targetMilestone: 'M5',
    plannedApiPrefix: '/api/v1/patient',
    requiresAuth: true,
    allowedRoles: ['patient'],
  },
  {
    id: 'patients',
    path: '/patients',
    label: 'Participants',
    group: 'studies',
    icon: Users,
    summary: 'Manage pseudonymous participant records and sharing consent.',
    availability: 'active',
    targetMilestone: 'M5',
    plannedApiPrefix: '/api/v1/patients',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    id: 'recordings',
    path: '/recordings',
    label: 'Studies & Uploads',
    group: 'studies',
    icon: FileAudio,
    summary: 'Create studies, upload recordings, validate channels, and follow each step.',
    availability: 'active',
    targetMilestone: 'M1-D2',
    plannedApiPrefix: '/api/v1/sessions',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    id: 'signal-quality',
    path: '/signal-quality',
    label: 'Recording Quality',
    group: 'analysis',
    icon: ShieldCheck,
    summary: 'Inspect signal quality checks for finalized studies.',
    availability: 'active',
    targetMilestone: 'M1-D4',
    plannedApiPrefix: '/api/v1/sessions/{sessionId}/quality',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    id: 'inference-runs',
    path: '/inference-runs',
    label: 'Processing Status',
    group: 'analysis',
    icon: Cpu,
    summary: 'Start P6B analysis runs and monitor processing progress.',
    availability: 'active',
    targetMilestone: 'M1-D4',
    plannedApiPrefix: '/api/v1/sessions/{sessionId}/runs',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    id: 'event-analysis',
    path: '/event-analysis',
    label: 'Research Results',
    group: 'analysis',
    icon: Activity,
    summary: 'Explore synchronized analysis outputs and event intervals.',
    availability: 'active',
    targetMilestone: 'M1-D5',
    plannedApiPrefix: '/api/v1/sessions/{sessionId}/runs/{runId}/timeline',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    id: 'clinical-review',
    path: '/clinical-review',
    label: 'Review Queue',
    group: 'analysis',
    icon: ClipboardCheck,
    summary: 'Doctor review queue, notes, approvals, and controlled report release.',
    availability: 'active',
    targetMilestone: 'P4',
    plannedApiPrefix: '/api/v1/clinical',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer'],
  },
  {
    id: 'research',
    path: '/research',
    label: 'Research Models',
    group: 'research',
    icon: FlaskConical,
    summary: 'Verified P6B model bundle, calibration parameters, quality rules, and provenance.',
    availability: 'active',
    targetMilestone: 'M2-D',
    plannedApiPrefix: '/api/v1/models',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst', 'clinician_reviewer', 'ml_operator', 'system_admin'],
  },
  {
    id: 'simulator',
    path: '/simulator',
    label: 'Optional Simulator',
    group: 'research',
    icon: PlaySquare,
    summary: 'Optional retrospective signal playback (disabled by default in Release 1).',
    availability: 'active',
    targetMilestone: 'M1-D3',
    plannedApiPrefix: '/api/v1/sessions/{sessionId}/simulator/playbacks',
    requiresAuth: true,
    allowedRoles: ['researcher_analyst'],
    advancedOnly: true,
  },
  {
    id: 'admin',
    path: '/admin',
    label: 'Administration',
    group: 'governance',
    icon: ShieldAlert,
    summary: 'Manage users, roles, tenants, participant links, and audit logs.',
    availability: 'active',
    targetMilestone: 'M4',
    plannedApiPrefix: '/api/v1/admin',
    requiresAuth: true,
    allowedRoles: ['system_admin'],
  },
  {
    id: 'settings',
    path: '/settings',
    label: 'Account & Settings',
    group: 'governance',
    icon: Settings,
    summary: 'View your account identity, roles, and active workspace settings.',
    availability: 'active',
    targetMilestone: 'M4',
    plannedApiPrefix: '/api/v1/auth/me',
    requiresAuth: true,
    allowedRoles: SOMNISENSE_ROLES,
  },
] as const;

export const NAV_GROUP_ORDER: readonly NavGroupId[] = [
  'workspace',
  'studies',
  'analysis',
  'research',
  'governance',
];

export function findNavItemByPath(pathname: string): NavItem | undefined {
  if (pathname === '/') {
    return NAV_ITEMS[0];
  }
  const normalized = pathname.endsWith('/') && pathname.length > 1 ? pathname.slice(0, -1) : pathname;
  return NAV_ITEMS.find((item) => item.path === normalized);
}

export function getRouteBreadcrumbMeta(pathname: string): {
  pageTitle: string;
  sectionLabel: string;
} {
  if (pathname === '/') return { pageTitle: 'Choose a portal', sectionLabel: 'Welcome' };
  if (pathname === '/admin/login' || pathname === '/user/login') return { pageTitle: 'Sign in', sectionLabel: 'Portal access' };
  const navItem = findNavItemByPath(pathname);
  if (navItem) {
    return {
      pageTitle: navItem.label,
      sectionLabel: NAV_GROUP_LABELS[navItem.group],
    };
  }
  const normalized = pathname.endsWith('/') && pathname.length > 1 ? pathname.slice(0, -1) : pathname;
  if (normalized.startsWith('/recordings/')) {
    return {
      pageTitle: 'Study Workspace',
      sectionLabel: NAV_GROUP_LABELS.studies,
    };
  }
  if (normalized.startsWith('/clinical-review/')) {
    return {
      pageTitle: 'Study Review & Report',
      sectionLabel: NAV_GROUP_LABELS.analysis,
    };
  }
  if (normalized === '/gateway-access') {
    return {
      pageTitle: 'Gateway Session',
      sectionLabel: 'Account & Settings',
    };
  }
  return {
    pageTitle: 'Page Not Found',
    sectionLabel: 'Navigation',
  };
}
