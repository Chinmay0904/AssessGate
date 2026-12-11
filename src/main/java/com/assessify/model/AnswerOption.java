package com.assessify.model;

/**
 * One of the four choices of a question. {@code correct} must never be rendered before submission.
 */
public record AnswerOption(
        long id,
        long questionId,
        String optionText,
        int position,
        boolean correct
) {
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
