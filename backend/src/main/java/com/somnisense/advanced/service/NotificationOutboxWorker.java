package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.NotificationOutboxEntity;
import com.somnisense.advanced.repository.NotificationOutboxRepository;
import com.somnisense.advanced.security.DbContextHolder;
import com.somnisense.advanced.security.DbExecutionContext;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * After-commit transactional notification outbox worker (V31).
 *
 * Claims PENDING / RETRY_WAIT / expired-lease CLAIMED items in a short transaction,
 * releases the database connection BEFORE invoking {@link EmailDeliveryPort#send},
 * then records delivery attempt + final status in a separate short transaction.
 * Never logs email addresses, message bodies, or PHI.
 */
@Service
public class NotificationOutboxWorker {

    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxWorker.class);
    private static final String WORKER_ROLE = "ROLE_notification_worker";
    private static final Duration LEASE_DURATION = Duration.ofSeconds(60);
    private static final int BATCH_SIZE = 10;

    public record ClaimedItem(
            UUID outboxId,
            UUID tenantId,
            UUID notificationId,
            UUID leaseToken,
            String recipientAddress,
            String idempotencyKey,
            int attemptCount,
            int maxAttempts,
            boolean recoveredExpiredLease
    ) {
    }

    private final NotificationOutboxRepository outboxRepository;
    private final EmailDeliveryPort emailDeliveryPort;
    private final TransactionTemplate txTemplate;
    private final OperationalMetrics metrics;
    private final boolean schedulerEnabled;

    @Autowired
    public NotificationOutboxWorker(
            NotificationOutboxRepository outboxRepository,
            EmailDeliveryPort emailDeliveryPort,
            PlatformTransactionManager txManager,
            OperationalMetrics metrics,
            @Value("${somnisense.notifications.outbox.scheduler-enabled:false}") boolean schedulerEnabled
    ) {
        this.outboxRepository = outboxRepository;
        this.emailDeliveryPort = emailDeliveryPort;
        this.txTemplate = new TransactionTemplate(txManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.metrics = metrics;
        this.schedulerEnabled = schedulerEnabled;
    }

    @Scheduled(fixedDelayString = "${somnisense.notifications.outbox.poll-delay-ms:10000}")
    public void scheduledPoll() {
        if (!schedulerEnabled) {
            return;
        }
        try {
            drainOnce(BATCH_SIZE);
        } catch (RuntimeException ex) {
            log.atWarn()
                    .addKeyValue("service", "backend")
                    .addKeyValue("event", "OUTBOX_POLL_ERROR")
                    .addKeyValue("error_class", ex.getClass().getSimpleName())
                    .log("notification_outbox_poll_failed");
        }
    }

    /**
     * Drains up to {@code maxItems} ready outbox rows outside any caller DB transaction.
     * Returns the number of items processed in this sweep.
     */
    public int drainOnce(int maxItems) {
        int limit = Math.max(1, Math.min(maxItems, 100));
        List<ClaimedItem> claimed = claimBatch(limit);
        for (ClaimedItem item : claimed) {
            processClaimedOutsideTx(item);
        }
        refreshMetrics();
        return claimed.size();
    }

    List<ClaimedItem> claimBatch(int batchSize) {
        DbExecutionContext workerCtx = workerContext();
        return DbContextHolder.runWithContext(workerCtx, () ->
                txTemplate.execute(status -> {
                    Instant now = Instant.now();
                    Instant leaseExpiresAt = now.plus(LEASE_DURATION);
                    int deadLettered = outboxRepository.deadLetterExhaustedClaims(now);
                    if (deadLettered > 0 && metrics != null) {
                        for (int i = 0; i < deadLettered; i++) {
                            metrics.outboxOutcome("dead_letter");
                        }
                    }
                    List<NotificationOutboxEntity> rows = outboxRepository.lockNextClaimableBatch(now, batchSize);
                    List<ClaimedItem> result = new ArrayList<>(rows.size());
                    for (NotificationOutboxEntity row : rows) {
                        boolean recovered = "CLAIMED".equals(row.getStatus());
                        UUID token = UUID.randomUUID();
                        int updated = outboxRepository.markClaimed(row.getOutboxId(), token, leaseExpiresAt, now);
                        if (updated != 1) {
                            continue;
                        }
                        if (recovered && metrics != null) {
                            metrics.outboxOutcome("lease_recovered");
                        }
                        result.add(new ClaimedItem(
                                row.getOutboxId(),
                                row.getTenantId(),
                                row.getNotificationId(),
                                token,
                                row.getRecipientAddress(),
                                row.getIdempotencyKey(),
                                row.getAttemptCount() + 1,
                                row.getMaxAttempts(),
                                recovered
                        ));
                    }
                    return result;
                })
        );
    }

    private void processClaimedOutsideTx(ClaimedItem item) {
        // Strictly NO DB transaction or connection held during external email I/O!
        String attemptIdemKey = item.idempotencyKey() != null
                ? truncate(item.idempotencyKey() + ":a" + item.attemptCount(), 160)
                : null;
        if (emailDeliveryPort == null || !emailDeliveryPort.isConfigured()) {
            boolean applied = finalizeClaim(item, "SKIPPED_UNCONFIGURED", "disabled", null,
                    "EMAIL_PROVIDER_NOT_CONFIGURED", null, attemptIdemKey);
            if (applied && metrics != null) {
                metrics.outboxOutcome("skipped_unconfigured");
            }
            return;
        }
        try {
            // Strictly generic, non-PHI notification body.
            EmailDeliveryPort.DeliveryResult res = emailDeliveryPort.send(new EmailDeliveryPort.EmailMessage(
                    item.recipientAddress(),
                    "SomniSense workflow notification",
                    "You have a new update in your SomniSense workspace. Sign in to view details.",
                    attemptIdemKey
            ));
            if (res.delivered()) {
                boolean applied = finalizeClaim(item, "SENT", res.provider(), res.messageReference(), null, null, attemptIdemKey);
                if (applied && metrics != null) {
                    metrics.outboxOutcome("sent");
                }
            } else {
                scheduleRetryOrDeadLetter(item, res.provider(), res.messageReference(),
                        "EMAIL_DELIVERY_REJECTED", attemptIdemKey);
            }
        } catch (RuntimeException ex) {
            scheduleRetryOrDeadLetter(item, "configured", null, "EMAIL_DELIVERY_EXCEPTION", attemptIdemKey);
        }
    }

    private void scheduleRetryOrDeadLetter(
            ClaimedItem item,
            String provider,
            String ref,
            String errorCode,
            String attemptIdemKey
    ) {
        boolean exhausted = item.attemptCount() >= item.maxAttempts();
        String nextStatus = exhausted ? "DEAD_LETTER" : "RETRY_WAIT";
        long backoffSeconds = Math.min(3600L, 10L * (1L << Math.min(item.attemptCount() - 1, 8)));
        Instant nextAttempt = exhausted ? null : Instant.now().plusSeconds(backoffSeconds);
        boolean applied = finalizeClaim(item, nextStatus, provider, ref, errorCode, nextAttempt, attemptIdemKey);
        if (!applied) {
            return;
        }
        if (metrics != null) {
            metrics.outboxOutcome(exhausted ? "dead_letter" : "retry_scheduled");
        }
        log.atWarn()
                .addKeyValue("service", "backend")
                .addKeyValue("event", exhausted ? "OUTBOX_DEAD_LETTER" : "OUTBOX_RETRY_SCHEDULED")
                .addKeyValue("attempt", item.attemptCount())
                .addKeyValue("error_code", errorCode)
                .log("notification_outbox_delivery_failed");
    }

    private boolean finalizeClaim(
            ClaimedItem item,
            String finalStatus,
            String provider,
            String providerRef,
            String errorCode,
            Instant nextAttemptAt,
            String attemptIdemKey
    ) {
        String attemptStatus = switch (finalStatus) {
            case "SENT" -> "SENT";
            case "SKIPPED_UNCONFIGURED" -> "SKIPPED_UNCONFIGURED";
            default -> "FAILED";
        };
        Instant now = Instant.now();
        Instant completedAt = ("SENT".equals(finalStatus) || "SKIPPED_UNCONFIGURED".equals(finalStatus) || "DEAD_LETTER".equals(finalStatus))
                ? now
                : null;
        Instant effectiveNext = nextAttemptAt != null ? nextAttemptAt : now;
        DbExecutionContext workerCtx = workerContext();
        return Boolean.TRUE.equals(DbContextHolder.runWithContext(workerCtx, () ->
                txTemplate.execute(status -> {
                    boolean recorded = outboxRepository.recordWorkerDeliveryAttempt(
                            UUID.randomUUID(),
                            item.outboxId(),
                            item.leaseToken(),
                            attemptStatus,
                            truncate(provider != null ? provider : "disabled", 64),
                            providerRef != null ? truncate(providerRef, 255) : null,
                            errorCode != null ? truncate(errorCode, 80) : null,
                            attemptIdemKey
                    );
                    if (recorded) {
                        outboxRepository.completeClaim(
                                item.outboxId(),
                                item.leaseToken(),
                                finalStatus,
                                errorCode != null ? truncate(errorCode, 80) : null,
                                effectiveNext,
                                completedAt,
                                now
                        );
                    }
                    return recorded;
                })
        ));
    }

    public void refreshMetrics() {
        if (metrics == null) {
            return;
        }
        try {
            DbContextHolder.runWithContext(workerContext(), () -> {
                txTemplate.executeWithoutResult(status -> {
                    long pending = outboxRepository.countByStatus("PENDING");
                    long retry = outboxRepository.countByStatus("RETRY_WAIT");
                    long dead = outboxRepository.countByStatus("DEAD_LETTER");
                    Instant oldest = outboxRepository.findOldestPendingCreatedAt();
                    long ageMs = oldest != null ? Math.max(0L, Duration.between(oldest, Instant.now()).toMillis()) : 0L;
                    metrics.outboxSnapshot(pending, retry, dead, ageMs);
                });
                return null;
            });
        } catch (RuntimeException ignored) {
            // Non-blocking telemetry refresh
        }
    }

    private static DbExecutionContext workerContext() {
        return DbExecutionContext.authenticatedUser(
                null, null, "notification-outbox-worker", List.of(WORKER_ROLE), null, null
        );
    }

    private static String truncate(String s, int maxLen) {
        if (s == null) return null;
        return s.length() <= maxLen ? s : s.substring(0, maxLen);
    }
}
