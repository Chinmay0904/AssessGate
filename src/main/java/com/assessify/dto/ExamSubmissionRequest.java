package com.assessify.dto;

/**
 * Manual submission payload. Scores are never accepted from the client.
 */
public record ExamSubmissionRequest(long attemptId) {
}
