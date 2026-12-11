package com.assessify.model;

import com.assessify.enums.QuizStatus;

import java.time.OffsetDateTime;

/**
 * An examination authored by a teacher. Question counts and totals are never stored here:
 * they are derived from the questions table so the schema stays normalized.
 */
public record Quiz(
        long id,
        long teacherId,
        String teacherName,
        String title,
        String description,
        int durationMinutes,
        int maxAttempts,
        QuizStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime publishedAt
) {
}
