package com.somnisense.advanced.service;

/**
 * Configurable email delivery port for generic, non-PHI notifications.
 * Never place clinical data, report contents, passwords, or direct identifiers in email bodies.
 */
public interface EmailDeliveryPort {

    record EmailMessage(
            String toAddress,
            String subject,
            String bodyText,
            String idempotencyKey
    ) {
    }

    record DeliveryResult(
            boolean delivered,
            String provider,
            String messageReference
    ) {
    }

    boolean isConfigured();

    DeliveryResult send(EmailMessage message);
}
