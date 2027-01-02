package com.somnisense.advanced.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Component;

/** Fixed-name, fixed-label process metrics. Never attach domain or request identifiers. */
@Component
public final class OperationalMetrics {
    private static final Set<String> STORAGE_OPERATIONS = Set.of("stage", "commit", "promote", "verify", "read", "delete", "exists", "inspect");
    private static final Set<String> REPORT_ACTIONS = Set.of("submitted", "started", "returned", "resubmitted", "cancelled", "created", "approved", "rejected", "released", "other");
    private static final Set<String> OUTBOX_OUTCOMES = Set.of("enqueued", "sent", "skipped_unconfigured", "retry_scheduled", "dead_letter", "lease_recovered", "failed");
    private static final Set<String> AUTH_OPERATIONS = Set.of("invite", "password_reset", "email_verification", "oidc_login", "backchannel_logout", "token_refresh", "other");

    private final MeterRegistry registry;
    private final AtomicReference<QueueSnapshot> queueSnapshot =
            new AtomicReference<>(new QueueSnapshot(0L, 0L));
    private final AtomicReference<OutboxSnapshot> outboxSnapshot =
            new AtomicReference<>(new OutboxSnapshot(0L, 0L, 0L, 0L));
    private final AtomicLong gpuActive = new AtomicLong();

    public OperationalMetrics(MeterRegistry registry) {
        this.registry = registry;
        registry.gauge("somnisense.queue.depth", queueSnapshot, value -> value.get().depth());
        registry.gauge("somnisense.queue.oldest.age", queueSnapshot, value -> value.get().oldestAgeMillis() / 1000.0);
        registry.gauge("somnisense.gpu.execution.active", gpuActive);
        registry.gauge("somnisense.gpu.execution.max", this, ignored -> 1.0);
        registry.gauge("somnisense.outbox.pending.depth", outboxSnapshot, value -> value.get().pendingDepth());
        registry.gauge("somnisense.outbox.retry.depth", outboxSnapshot, value -> value.get().retryDepth());
        registry.gauge("somnisense.outbox.dead_letter.depth", outboxSnapshot, value -> value.get().deadLetterDepth());
        registry.gauge("somnisense.outbox.oldest.age", outboxSnapshot, value -> value.get().oldestAgeMillis() / 1000.0);
    }

    public void queueSnapshot(long depth, long oldestAgeMillis) {
        queueSnapshot.set(new QueueSnapshot(Math.max(0L, depth), Math.max(0L, oldestAgeMillis)));
    }

    public void outboxSnapshot(long pendingDepth, long retryDepth, long deadLetterDepth, long oldestAgeMillis) {
        outboxSnapshot.set(new OutboxSnapshot(
                Math.max(0L, pendingDepth),
                Math.max(0L, retryDepth),
                Math.max(0L, deadLetterDepth),
                Math.max(0L, oldestAgeMillis)
        ));
    }

    private record QueueSnapshot(long depth, long oldestAgeMillis) { }
    private record OutboxSnapshot(long pendingDepth, long retryDepth, long deadLetterDepth, long oldestAgeMillis) { }

    public void gpuLeaseOutcome(String outcome) {
        boundedCounter("somnisense.gpu.lease.outcomes", "outcome", outcome, Set.of("acquired", "busy", "expired", "recovered", "recovery_empty", "failed"));
    }

    public void gpuActive(boolean active) { gpuActive.set(active ? 1L : 0L); }

    public void inference(Duration duration, boolean success) {
        Timer.builder("somnisense.inference.duration").tag("outcome", success ? "success" : "error").register(registry)
                .record(duration == null ? Duration.ZERO : duration);
    }

    public void inferenceOutcome(Duration duration, boolean success, boolean abstained) {
        inference(duration, success);
        if (abstained) {
            Counter.builder("somnisense.inference.abstentions").register(registry).increment();
        }
        if (!success) {
            Counter.builder("somnisense.inference.failures").register(registry).increment();
        }
    }

    public void qc(Duration duration, boolean success, boolean abstained) {
        Timer.builder("somnisense.qc.duration").tag("outcome", success ? "success" : "error").register(registry)
                .record(duration == null ? Duration.ZERO : duration);
        if (abstained) {
            Counter.builder("somnisense.qc.abstentions").register(registry).increment();
        }
        if (!success) {
            Counter.builder("somnisense.qc.failures").register(registry).increment();
        }
    }

    public void reportWorkflow(String action, Duration duration) {
        String safe = REPORT_ACTIONS.contains(action) ? action : "other";
        Timer.builder("somnisense.report.workflow.duration").tag("action", safe).register(registry)
                .record(duration == null ? Duration.ZERO : duration);
    }

    public void outboxOutcome(String outcome) {
        boundedCounter("somnisense.outbox.outcomes", "outcome", outcome, OUTBOX_OUTCOMES);
    }

    public void authIdpFailure(String operation) {
        String safe = AUTH_OPERATIONS.contains(operation) ? operation : "other";
        Counter.builder("somnisense.auth.idp.failures").tag("operation", safe).register(registry).increment();
    }

    public void storage(String operation, Duration duration, long bytes, boolean success) {
        if (!STORAGE_OPERATIONS.contains(operation)) return;
        Timer.builder("somnisense.storage.operation.duration").tag("operation", operation)
                .tag("outcome", success ? "success" : "error").register(registry)
                .record(duration == null ? Duration.ZERO : duration);
        if (bytes > 0) Counter.builder("somnisense.storage.bytes").tag("operation", operation).register(registry).increment(bytes);
        if (!success) Counter.builder("somnisense.storage.failures").tag("operation", operation).register(registry).increment();
    }

    private void boundedCounter(String name, String key, String value, Set<String> allowed) {
        String safe = allowed.contains(value) ? value : "failed";
        Counter.builder(name).tag(key, safe).register(registry).increment();
    }
}
