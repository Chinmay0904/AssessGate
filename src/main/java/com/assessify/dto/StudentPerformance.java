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
}
