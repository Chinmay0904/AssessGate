package com.assessify.dto;

import com.assessify.enums.AttemptStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Compact attempt row used by dashboards and teacher attempt lists.
 */
public record AttemptSummary(
        long attemptId,
        long quizId,
        String quizTitle,
        String studentName,
        String studentEmail,
        int attemptNumber,
        AttemptStatus status,
        OffsetDateTime startedAt,
        OffsetDateTime submittedAt,
        BigDecimal score,
        BigDecimal maxScore
) {
    public BigDecimal percentage() {
        if (score == null || maxScore == null || maxScore.signum() == 0) {
            return null;
        }
        return score.multiply(BigDecimal.valueOf(100)).divide(maxScore, 1, java.math.RoundingMode.HALF_UP);
    }
}
