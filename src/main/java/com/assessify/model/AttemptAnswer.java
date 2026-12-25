package com.assessify.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * A persisted answer of one attempt. Grading columns are written only by the grading engine.
 */
public record AttemptAnswer(
        long id,
        long attemptId,
        long questionId,
        Long selectedOptionId,
        Boolean correct,
        BigDecimal awardedPoints,
        OffsetDateTime answeredAt,
        long revision
) {
    public boolean answered() {
        return selectedOptionId != null;
    }
}
