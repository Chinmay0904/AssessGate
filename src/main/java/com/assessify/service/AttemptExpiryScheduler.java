package com.assessify.service;

import com.assessify.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Server side expiry enforcement. Even if a browser closes mid-exam, the attempt is graded once its
 * stored expiry passes. Requests also check expiry lazily, so this is a safety net rather than the only path.
 */
@Component
public class AttemptExpiryScheduler {

    private static final Logger log = LoggerFactory.getLogger(AttemptExpiryScheduler.class);

    private final AttemptService attemptService;

    public AttemptExpiryScheduler(AttemptService attemptService, AppProperties appProperties) {
        this.attemptService = attemptService;
        log.info("Attempt expiry sweep runs every {} ms", appProperties.scheduling().expiryIntervalMs());
    }

    @Scheduled(fixedDelayString = "${assessify.scheduling.expiry-interval-ms:30000}",
            initialDelayString = "${assessify.scheduling.initial-delay-ms:15000}")
    public void sweepExpiredAttempts() {
        try {
            int graded = attemptService.expireDueAttempts(25);
            if (graded > 0) {
                log.info("Auto-submitted and graded {} expired attempt(s)", graded);
            }
        } catch (RuntimeException ex) {
            log.warn("Expiry sweep failed: {}", ex.getClass().getSimpleName());
        }
    }
}
