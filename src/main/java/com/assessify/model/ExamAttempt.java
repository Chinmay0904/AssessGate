package com.assessify.model;

import com.assessify.enums.AttemptStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * One student attempt of one quiz. Times and scores are always server generated.
 */
public record ExamAttempt(
        long id,
        long quizId,
        long studentId,
        int attemptNumber,
        AttemptStatus status,
        OffsetDateTime startedAt,
        OffsetDateTime expiresAt,
        OffsetDateTime submittedAt,
        BigDecimal score,
        BigDecimal maxScore
) {
    public boolean isExpired(OffsetDateTime now) {
        return !now.isBefore(expiresAt);
    }

    public long remainingSeconds(OffsetDateTime now) {
        long seconds = java.time.Duration.between(now, expiresAt).getSeconds();
        return Math.max(seconds, 0);
    }
}
