package com.assessify.enums;

/**
 * Life cycle of a single student attempt. A finalized attempt is immutable.
 */
public enum AttemptStatus {
    IN_PROGRESS,
    SUBMITTED,
    EXPIRED;

    public boolean isFinalized() {
        return this != IN_PROGRESS;
    }

    public String label() {
        return switch (this) {
            case IN_PROGRESS -> "In progress";
            case SUBMITTED -> "Submitted";
            case EXPIRED -> "Time expired";
        };
    }
}
