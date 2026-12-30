import { StatusBadge } from '@/components/ui';
import type { ClinicalWorkflowStatus } from '@/types/api/p2';
import type { ClinicalReportStatus } from '@/types/api/p4';

export function WorkflowStatusBadge({ status }: { status: ClinicalWorkflowStatus }) {
  switch (status) {
    case 'RELEASED':
      return <StatusBadge status="active" label="Released" />;
    case 'APPROVED':
      return <StatusBadge status="active" label="Approved (unreleased)" />;
    case 'UNDER_REVIEW':
    case 'IN_REVIEW':
      return <StatusBadge status="planned" label="Under doctor review" />;
    case 'AWAITING_DOCTOR_REVIEW':
      return <StatusBadge status="warning" label="Awaiting doctor review" />;
    case 'RETURNED_FOR_CORRECTION':
      return <StatusBadge status="warning" label="Returned for correction" />;
    case 'RESUBMITTED':
      return <StatusBadge status="planned" label="Resubmitted" />;
    case 'REJECTED':
      return <StatusBadge status="error" label="Rejected" />;
    case 'CANCELLED':
      return <StatusBadge status="error" label="Cancelled" />;
    case 'SUBMITTED_FOR_PROCESSING':
      return <StatusBadge status="planned" label="Submitted for processing" />;
    case 'UPLOADED':
      return <StatusBadge status="planned" label="Uploaded" />;
    default:
      return <StatusBadge status="planned" label="Draft" />;
  }
}

export function ReportStatusBadge({ status }: { status: ClinicalReportStatus }) {
  switch (status) {
    case 'RELEASED':
      return <StatusBadge status="active" label="Released" />;
    case 'APPROVED':
      return <StatusBadge status="active" label="Approved (locked)" />;
    case 'UNDER_REVIEW':
      return <StatusBadge status="planned" label="Under review" />;
    case 'REJECTED':
      return <StatusBadge status="error" label="Rejected" />;
    default:
      return <StatusBadge status="warning" label="Draft" />;
  }
}
