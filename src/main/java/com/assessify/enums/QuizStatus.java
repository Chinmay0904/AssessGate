package com.assessify.enums;

/**
 * Life cycle of an examination.
 * DRAFT is editable and invisible to students, PUBLISHED accepts attempts, ARCHIVED is read-only history.
 */
public enum QuizStatus {
    DRAFT,
    PUBLISHED,
    ARCHIVED;

    public boolean isEditable() {
        return this == DRAFT;
    }

    public boolean isAttemptable() {
        return this == PUBLISHED;
    }

    public String label() {
        return switch (this) {
            case DRAFT -> "Draft";
            case PUBLISHED -> "Published";
            case ARCHIVED -> "Archived";
        };
    }
}
