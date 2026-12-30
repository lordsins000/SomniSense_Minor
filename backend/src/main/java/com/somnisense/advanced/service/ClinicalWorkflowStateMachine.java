package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums.ClinicalWorkflowStatus;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Pure, authoritative clinical workflow state machine.
 *
 * <p>Clinical workflow state is strictly separate from technical ingestion lifecycle
 * ({@code SessionLifecycleStatus}) and AI execution status ({@code JobStatus}).
 * Completing an AI analysis run NEVER transitions clinical state to APPROVED or RELEASED.
 */
public final class ClinicalWorkflowStateMachine {

    private static final Set<ClinicalWorkflowStatus> SUBMITTABLE_FROM = EnumSet.of(
            ClinicalWorkflowStatus.DRAFT,
            ClinicalWorkflowStatus.UPLOADED,
            ClinicalWorkflowStatus.SUBMITTED_FOR_PROCESSING
    );

    private static final Set<ClinicalWorkflowStatus> REVIEWABLE_ACTIVE = EnumSet.of(
            ClinicalWorkflowStatus.UNDER_REVIEW,
            ClinicalWorkflowStatus.IN_REVIEW
    );

    private static final Set<ClinicalWorkflowStatus> RETURNABLE_FOR_RESUBMIT = EnumSet.of(
            ClinicalWorkflowStatus.RETURNED_FOR_CORRECTION,
            ClinicalWorkflowStatus.REJECTED
    );

    private static final Set<ClinicalWorkflowStatus> REVISIONABLE_FROM = EnumSet.of(
            ClinicalWorkflowStatus.APPROVED,
            ClinicalWorkflowStatus.RELEASED
    );

    private ClinicalWorkflowStateMachine() {
    }

    public static ClinicalWorkflowStatus normalizeLegacy(ClinicalWorkflowStatus status) {
        if (status == ClinicalWorkflowStatus.IN_REVIEW) {
            return ClinicalWorkflowStatus.UNDER_REVIEW;
        }
        return status;
    }

    public static boolean canSubmitForReview(ClinicalWorkflowStatus current) {
        return current != null && SUBMITTABLE_FROM.contains(current);
    }

    public static boolean canStartReview(ClinicalWorkflowStatus current) {
        return current == ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW;
    }

    public static boolean canReturnForCorrection(ClinicalWorkflowStatus current) {
        return current != null && REVIEWABLE_ACTIVE.contains(current);
    }

    public static boolean canApprove(ClinicalWorkflowStatus current) {
        return current != null && REVIEWABLE_ACTIVE.contains(current);
    }

    public static boolean canReject(ClinicalWorkflowStatus current) {
        return current != null && REVIEWABLE_ACTIVE.contains(current);
    }

    public static boolean canCancel(ClinicalWorkflowStatus current) {
        return current == ClinicalWorkflowStatus.AWAITING_DOCTOR_REVIEW
                || current == ClinicalWorkflowStatus.RESUBMITTED;
    }

    public static boolean canResubmit(ClinicalWorkflowStatus current) {
        return current != null && RETURNABLE_FOR_RESUBMIT.contains(current);
    }

    public static boolean canRelease(ClinicalWorkflowStatus current) {
        return current == ClinicalWorkflowStatus.APPROVED;
    }

    public static boolean canRequestRevision(ClinicalWorkflowStatus current) {
        return current != null && REVISIONABLE_FROM.contains(current);
    }

    public static boolean isInDoctorReview(ClinicalWorkflowStatus current) {
        return current != null && REVIEWABLE_ACTIVE.contains(current);
    }

    public static List<String> allowedActions(
            ClinicalWorkflowStatus current,
            boolean isStaffOwner,
            boolean isAssignedDoctor
    ) {
        List<String> actions = new ArrayList<>();
        if (current == null) {
            return actions;
        }
        if (isStaffOwner) {
            if (canSubmitForReview(current)) actions.add("SUBMIT_FOR_REVIEW");
            if (canCancel(current)) actions.add("CANCEL");
            if (canResubmit(current)) actions.add("RESUBMIT");
            if (canRequestRevision(current)) actions.add("REQUEST_REVISION");
        }
        if (isAssignedDoctor) {
            if (canStartReview(current)) actions.add("START_REVIEW");
            if (canReturnForCorrection(current)) actions.add("RETURN_FOR_CORRECTION");
            if (canApprove(current)) actions.add("APPROVE");
            if (canReject(current)) actions.add("REJECT");
            if (canRelease(current)) actions.add("RELEASE");
            if (canRequestRevision(current)) actions.add("REQUEST_REVISION");
            actions.add("ADD_NOTE");
        }
        return actions;
    }
}
