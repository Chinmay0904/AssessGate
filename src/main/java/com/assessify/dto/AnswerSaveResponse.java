package com.assessify.dto;

/**
 * Live counters returned after an answer is stored, so the UI can update indicators without a reload.
 */
public record AnswerSaveResponse(long answeredCount, long totalQuestions, long remainingSeconds, String status) {
}
