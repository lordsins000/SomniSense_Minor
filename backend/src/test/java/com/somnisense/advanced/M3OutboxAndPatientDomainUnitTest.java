package com.somnisense.advanced;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.NotificationOutboxEntity;
import com.somnisense.advanced.domain.PatientProfileEntity;
import com.somnisense.advanced.repository.NotificationDeliveryAttemptRepository;
import com.somnisense.advanced.repository.NotificationOutboxRepository;
import com.somnisense.advanced.repository.PatientAllergyRepository;
import com.somnisense.advanced.repository.PatientCareAssignmentRepository;
import com.somnisense.advanced.repository.PatientClinicalContextRepository;
import com.somnisense.advanced.repository.PatientContactRepository;
import com.somnisense.advanced.repository.PatientMedicationRepository;
import com.somnisense.advanced.repository.PatientProfileRepository;
import com.somnisense.advanced.repository.PatientRepository;
import com.somnisense.advanced.repository.PatientUserLinkRepository;
import com.somnisense.advanced.repository.ProfessionalProfileRepository;
import com.somnisense.advanced.repository.UserRepository;
import com.somnisense.advanced.repository.WorkflowNotificationRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import com.somnisense.advanced.service.AuditService;
import com.somnisense.advanced.service.EmailDeliveryPort;
import com.somnisense.advanced.service.NotificationOutboxWorker;
import com.somnisense.advanced.service.OperationalMetrics;
import com.somnisense.advanced.service.PatientDomainService;
import com.somnisense.advanced.service.WorkflowNotificationService;
import com.somnisense.advanced.web.M1Dtos;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

/**
 * M3 unit verification for after-commit outbox enqueueing, worker retry/dead-letter/non-PHI
 * dispatch, and PatientDomainService duplicate search (null and populated DOB).
 */
class M3OutboxAndPatientDomainUnitTest {

    private static PlatformTransactionManager noopTx() {
        PlatformTransactionManager tx = mock(PlatformTransactionManager.class);
        when(tx.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        return tx;
    }

    @Test
    void emitIdempotentEnqueuesToOutboxWithoutCallingEmailPortInWriteTx() {
        UUID tenantId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID reportId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        WorkflowNotificationRepository notifRepo = mock(WorkflowNotificationRepository.class);
        when(notifRepo.findNotificationIdByActorAndIdempotencyKey("rel-outbox-1")).thenReturn(Optional.empty());
        when(notifRepo.insertIfAbsent(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(1);
        NotificationDeliveryAttemptRepository attemptRepo = mock(NotificationDeliveryAttemptRepository.class);
        NotificationOutboxRepository outboxRepo = mock(NotificationOutboxRepository.class);
        when(outboxRepo.enqueueIfAbsent(any(), any(), any(), eq("EMAIL"), eq("GENERIC_WORKFLOW_UPDATE"),
                eq(userId), eq("pat@test.invalid"), eq("rel-outbox-1:email"), eq(5), any()))
                .thenReturn(1);
        EmailDeliveryPort mailPort = mock(EmailDeliveryPort.class);
        SimpleMeterRegistry reg = new SimpleMeterRegistry();

        WorkflowNotificationService svc = new WorkflowNotificationService(notifRepo, mock(AuditService.class), noopTx());
        svc.setDeliveryAttemptRepository(attemptRepo);
        svc.setOutboxRepository(outboxRepo);
        svc.setEmailDeliveryPort(mailPort);
        svc.setOperationalMetrics(new OperationalMetrics(reg));

        var saved = svc.emitIdempotent(
                tenantId, userId, "pat-sub", DomainEnums.NotificationRecipientRole.patient,
                DomainEnums.WorkflowNotificationType.REPORT_RELEASED, sessionId, reportId,
                "Report released", "SENSITIVE_AHI_99", "doc-sub", "rel-outbox-1", "pat@test.invalid"
        );
        assertNotNull(saved);
        assertNotNull(saved.getNotificationId());
        verify(outboxRepo).enqueueIfAbsent(any(), eq(tenantId), eq(saved.getNotificationId()), eq("EMAIL"),
                eq("GENERIC_WORKFLOW_UPDATE"), eq(userId), eq("pat@test.invalid"), eq("rel-outbox-1:email"), eq(5), any());
        verify(mailPort, never()).send(any());
        assertEquals(1.0, reg.counter("somnisense.outbox.outcomes", "outcome", "enqueued").count());
    }

    @Test
    void outboxWorkerRecoversExpiredLeaseRetriesAndDeadLettersWithoutPhi() {
        NotificationOutboxRepository outboxRepo = mock(NotificationOutboxRepository.class);
        NotificationOutboxEntity retryRow = new NotificationOutboxEntity(
                UUID.randomUUID(), UUID.randomUUID(), "EMAIL", "GENERIC_WORKFLOW_UPDATE",
                UUID.randomUUID(), "user@test.invalid", "k-retry", 3);
        ReflectionTestUtils.setField(retryRow, "status", "CLAIMED");
        ReflectionTestUtils.setField(retryRow, "attemptCount", 0);

        NotificationOutboxEntity dlqRow = new NotificationOutboxEntity(
                UUID.randomUUID(), UUID.randomUUID(), "EMAIL", "GENERIC_WORKFLOW_UPDATE",
                UUID.randomUUID(), "user@test.invalid", "k-dlq", 2);
        ReflectionTestUtils.setField(dlqRow, "attemptCount", 1);

        when(outboxRepo.lockNextClaimableBatch(any(), anyInt())).thenReturn(List.of(retryRow, dlqRow));
        when(outboxRepo.markClaimed(any(), any(), any(), any())).thenReturn(1);
        when(outboxRepo.recordWorkerDeliveryAttempt(any(), any(), any(), any(), any(), any(), any(), any())).thenReturn(true);
        when(outboxRepo.findOldestPendingCreatedAt()).thenReturn(null);

        EmailDeliveryPort failingPort = mock(EmailDeliveryPort.class);
        when(failingPort.isConfigured()).thenReturn(true);
        when(failingPort.send(any())).thenThrow(new RuntimeException("smtp_timeout"));

        SimpleMeterRegistry reg = new SimpleMeterRegistry();
        NotificationOutboxWorker worker = new NotificationOutboxWorker(
                outboxRepo, failingPort, noopTx(), new OperationalMetrics(reg), false);

        int count = worker.drainOnce(10);
        assertEquals(2, count);
        verify(outboxRepo).completeClaim(eq(retryRow.getOutboxId()), any(), eq("RETRY_WAIT"), eq("EMAIL_DELIVERY_EXCEPTION"), any(), eq(null), any());
        verify(outboxRepo).completeClaim(eq(dlqRow.getOutboxId()), any(), eq("DEAD_LETTER"), eq("EMAIL_DELIVERY_EXCEPTION"), any(), any(), any());
        assertEquals(1.0, reg.counter("somnisense.outbox.outcomes", "outcome", "lease_recovered").count());
        assertEquals(1.0, reg.counter("somnisense.outbox.outcomes", "outcome", "retry_scheduled").count());
        assertEquals(1.0, reg.counter("somnisense.outbox.outcomes", "outcome", "dead_letter").count());
    }

    @Test
    void patientDuplicateSearchHandlesNullAndPopulatedDobSafely() {
        UUID tenantId = UUID.randomUUID();
        PatientProfileRepository profRepo = mock(PatientProfileRepository.class);
        PatientProfileEntity p = new PatientProfileEntity(UUID.randomUUID(), tenantId, "Alice", "Synth", "staff-1");
        p.updateProfile("MRN-1", "Alice", null, "Synth", LocalDate.of(1990, 5, 1), null, null, null, null,
                DomainEnums.PatientRecordStatus.ACTIVE, "staff-1");
        when(profRepo.findByTenantIdAndMrnIgnoreCase(tenantId, "MRN-1")).thenReturn(Optional.of(p));
        when(profRepo.findPotentialDuplicates(tenantId, "Alice", "Synth", null)).thenReturn(List.of(p));
        when(profRepo.findPotentialDuplicates(tenantId, "Alice", "Synth", LocalDate.of(1990, 5, 1))).thenReturn(List.of(p));

        PatientDomainService svc = new PatientDomainService(
                mock(PatientRepository.class), profRepo, mock(PatientContactRepository.class),
                mock(PatientMedicationRepository.class), mock(PatientAllergyRepository.class),
                mock(PatientClinicalContextRepository.class), mock(ProfessionalProfileRepository.class),
                mock(PatientCareAssignmentRepository.class), mock(PatientUserLinkRepository.class),
                mock(UserRepository.class), mock(AuditService.class));

        DbContextHolder.set(DbExecutionContext.authenticatedUser(
                tenantId, UUID.randomUUID(), "staff-1", List.of("ROLE_researcher_analyst"), null, null));
        try {
            var auth = new UsernamePasswordAuthenticationToken(
                    "staff-1", "n/a", List.of(new SimpleGrantedAuthority("ROLE_researcher_analyst")));
            var resNullDob = svc.findPotentialDuplicates("Alice", "Synth", null, "MRN-1", null, auth);
            assertFalse(resNullDob.isEmpty());
            var resWithDob = svc.findPotentialDuplicates("Alice", "Synth", LocalDate.of(1990, 5, 1), null, null, auth);
            assertEquals(1, resWithDob.size());
            assertFalse(resWithDob.get(0).matchedSignals().isEmpty());
        } finally {
            DbContextHolder.clear();
        }
    }
}
