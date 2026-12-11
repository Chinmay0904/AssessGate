package com.assessify.dto;

import java.util.List;

/**
 * Data aggregated from real database records for the teacher dashboard.
 */
public record TeacherDashboard(
        int totalQuizzes,
        int published,
        int draft,
        int archived,
        long totalAttempts,
        long finalizedAttempts,
        List<QuizSummary> recentQuizzes,
        List<AttemptSummary> recentAttempts
) {
}
