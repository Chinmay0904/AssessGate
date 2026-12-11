package com.assessify.dto;

import java.util.List;

/**
 * Data aggregated from real database records for the student dashboard.
 */
public record StudentDashboard(
        List<QuizSummary> available,
        List<AttemptSummary> inProgress,
        List<AttemptSummary> recentResults
) {
}
