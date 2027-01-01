package com.somnisense.advanced.repository;

import com.somnisense.advanced.domain.SessionReviewerAssignmentEntity;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SessionReviewerAssignmentRepository extends JpaRepository<SessionReviewerAssignmentEntity, UUID> {
    interface AdminAssignmentProjection {
        UUID getAssignmentId();
        UUID getSessionId();
        String getOwnerSubject();
        String getReviewerSubject();
        Instant getAssignedAt();
    }

    boolean existsBySession_SessionIdAndReviewerSubject(UUID sessionId, String reviewerSubject);
    Optional<SessionReviewerAssignmentEntity> findBySession_SessionIdAndReviewerSubject(UUID sessionId, String reviewerSubject);

    @Query(value = """
            SELECT a.assignment_id AS assignmentId,
                   a.session_id AS sessionId,
                   u.oidc_subject AS ownerSubject,
                   a.reviewer_subject AS reviewerSubject,
                   a.assigned_at AS assignedAt
            FROM public.session_reviewer_assignments a
            LEFT JOIN public.session_owner_user_map m ON m.session_id = a.session_id
            LEFT JOIN public.users u ON u.user_id = m.owner_user_id
            ORDER BY a.assigned_at DESC
            """, nativeQuery = true)
    List<AdminAssignmentProjection> findAllForAdminOrderByAssignedAtDesc();
}
