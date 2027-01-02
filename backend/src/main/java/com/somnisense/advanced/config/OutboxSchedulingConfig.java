package com.somnisense.advanced.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables background scheduling strictly when opted in by deployment config
 * (e.g., {@code somnisense.notifications.outbox.scheduler-enabled=true}).
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "somnisense.notifications.outbox.scheduler-enabled", havingValue = "true")
public class OutboxSchedulingConfig {
}
