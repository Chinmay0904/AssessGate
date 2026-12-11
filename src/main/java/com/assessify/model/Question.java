package com.assessify.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * A single multiple-choice question with its four options, ordered by position.
 */
public record Question(
        long id,
        long quizId,
        String questionText,
        int position,
        BigDecimal points,
        OffsetDateTime createdAt,
        List<AnswerOption> options
) {
    public Question withOptions(List<AnswerOption> newOptions) {
        return new Question(id, quizId, questionText, position, points, createdAt, newOptions);
    }

    public AnswerOption correctOption() {
        return options.stream().filter(AnswerOption::correct).findFirst().orElse(null);
    }
}
