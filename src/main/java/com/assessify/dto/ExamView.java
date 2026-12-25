package com.assessify.dto;

import com.assessify.model.ExamAttempt;
import com.assessify.model.Quiz;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Everything the active examination page needs. Options deliberately carry no correctness flag:
 * the answer key never leaves the server while an attempt is running.
 */
public record ExamView(
        ExamAttempt attempt,
        Quiz quiz,
        List<ExamQuestion> questions,
        Map<Long, Long> savedAnswers,
        Map<Long, Long> revisions,
        long remainingSeconds,
        int answeredCount,
        BigDecimal totalMarks
) {
    public record ExamQuestion(
            long id,
            int position,
            String text,
            BigDecimal points,
            List<OptionView> options
    ) {
    }

    public record OptionView(long id, int position, String text) {
        public String letter() {
            return switch (position) {
                case 1 -> "A";
                case 2 -> "B";
                case 3 -> "C";
                case 4 -> "D";
                default -> String.valueOf(position);
            };
        }
    }
}
