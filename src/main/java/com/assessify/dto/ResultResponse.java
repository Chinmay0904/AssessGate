package com.assessify.dto;

import com.assessify.enums.AttemptStatus;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Everything the result and review pages need, all of it produced by the grading engine.
 */
public record ResultResponse(
        long attemptId,
        long quizId,
        String quizTitle,
        String teacherName,
        String studentName,
        AttemptStatus status,
        int attemptNumber,
        OffsetDateTime startedAt,
        OffsetDateTime submittedAt,
        BigDecimal score,
        BigDecimal maxScore,
        BigDecimal percentage,
        BigDecimal passPercentage,
        boolean passed,
        int correctCount,
        int incorrectCount,
        int unansweredCount,
        int totalQuestions,
        List<ResultQuestion> questions
) {
    /**
     * Human readable time spent between starting and submitting, for the result card.
     */
    public String timeTakenLabel() {
        if (startedAt == null || submittedAt == null) {
            return "—";
        }
        long seconds = Math.max(Duration.between(startedAt, submittedAt).getSeconds(), 0);
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long rest = seconds % 60;
        if (hours > 0) {
            return hours + " h " + minutes + " min";
        }
        if (minutes > 0) {
            return minutes + " min " + rest + " s";
        }
        return rest + " s";
    }

    public record ResultQuestion(
            long questionId,
            int position,
            String questionText,
            BigDecimal points,
            boolean answered,
            boolean correct,
            BigDecimal awardedPoints,
            String selectedOptionText,
            String correctOptionText
    ) {
    }
}
