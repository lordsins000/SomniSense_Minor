package com.somnisense.advanced.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Safe development/test email adapter. Disabled unless {@code somnisense.email.provider=test}.
 * Never claims production SMTP delivery and never logs message bodies or recipient addresses.
 */
@Component
public class TestEmailDeliveryAdapter implements EmailDeliveryPort {

    private static final Logger log = LoggerFactory.getLogger(TestEmailDeliveryAdapter.class);

    private final String provider;
    private final List<EmailMessage> sentMessages = new CopyOnWriteArrayList<>();
    private final Map<String, DeliveryResult> idempotentResults = new ConcurrentHashMap<>();

    public TestEmailDeliveryAdapter(@Value("${somnisense.email.provider:disabled}") String provider) {
        this.provider = provider == null ? "disabled" : provider.trim().toLowerCase();
    }

    @Override
    public boolean isConfigured() {
        return "test".equals(provider);
    }

    @Override
    public DeliveryResult send(EmailMessage message) {
        if (!isConfigured()) {
            throw new IllegalStateException("EMAIL_PROVIDER_NOT_CONFIGURED: External email delivery is not configured.");
        }
        if (message.idempotencyKey() != null && !message.idempotencyKey().isBlank()) {
            return idempotentResults.computeIfAbsent(message.idempotencyKey().trim(), key -> dispatch(message));
        }
        return dispatch(message);
    }

    private DeliveryResult dispatch(EmailMessage message) {
        String ref = "test-mail-" + UUID.randomUUID();
        sentMessages.add(message);
        log.info("Test email adapter captured generic notification reference={} (no PHI logged)", ref);
        return new DeliveryResult(true, "test", ref);
    }

    public List<EmailMessage> getCapturedForTest() {
        return List.copyOf(sentMessages);
    }

    public void clearCapturedForTest() {
        sentMessages.clear();
        idempotentResults.clear();
    }
}
