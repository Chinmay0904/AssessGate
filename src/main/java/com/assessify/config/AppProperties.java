package com.assessify.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * Externalized application settings (no magic numbers inside the business code).
 */
@ConfigurationProperties(prefix = "assessify")
public record AppProperties(Grading grading, Scheduling scheduling) {

    public record Grading(BigDecimal passPercentage) {
        public BigDecimal passPercentage() {
            return passPercentage == null ? BigDecimal.valueOf(40) : passPercentage;
        }
    }

    public record Scheduling(long expiryIntervalMs) {
        public long expiryIntervalMs() {
            return expiryIntervalMs <= 0 ? 30_000L : expiryIntervalMs;
        }
    }
}
