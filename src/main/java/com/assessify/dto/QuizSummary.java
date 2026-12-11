package com.assessify.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * A quiz row enriched with derived question/total data and the current student's attempt progress.
 */
public record QuizSummary(
        long id,
        String title,
        String description,
        String teacherName,
        int durationMinutes,
        int maxAttempts,
        String status,
        OffsetDateTime publishedAt,
        OffsetDateTime createdAt,
        int questionCount,
        BigDecimal totalMarks,
        int attemptsUsed,
        Long activeAttemptId
) {
    public int attemptsRemaining() {
        return Math.max(maxAttempts - attemptsUsed, 0);
    }

    public boolean attemptable() {
        return "PUBLISHED".equals(status) && questionCount > 0 && attemptsRemaining() > 0;
    }
}
