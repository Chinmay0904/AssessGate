package com.assessify.dto;

import java.math.BigDecimal;

/**
 * One row of the administration panel's performance table: how much a student has attempted and the
 * average percentage across finished attempts. A student with zero attempts has simply not attempted
 * any examination yet.
 */
public record StudentPerformance(
        long studentId,
        String fullName,
        String email,
        long attempts,
        long examsAttempted,
        BigDecimal averagePercentage
) {
    /**
     * Colour band for the average score: {@code good} from 70%, {@code warn} from 40%, {@code bad}
     * below 40%, and {@code none} when the student has not finished an attempt yet.
     */
    public String scoreTone() {
        if (attempts == 0 || averagePercentage == null) {
            return "none";
        }
        double percentage = averagePercentage.doubleValue();
        if (percentage >= 70) {
            return "good";
        }
        if (percentage >= 40) {
            return "warn";
        }
        return "bad";
    }
}
