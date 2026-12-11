package com.assessify.util;

import java.util.Locale;
import java.util.Objects;

/**
 * Reusable normalization and parsing helpers. Everything is null safe.
 */
public final class ValidationUtils {

    private ValidationUtils() {
    }

    /**
     * Emails are stored lower case in one canonical form so the unique index can do its job.
     */
    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    public static String trimToEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    public static String trimToNull(String value) {
        String trimmed = trimToEmpty(value);
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static int pageOrDefault(String rawPage, int fallback) {
        if (rawPage == null || rawPage.isBlank()) {
            return fallback;
        }
        try {
            return Math.max(Integer.parseInt(rawPage.trim()), 1);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public static boolean sameText(String a, String b) {
        return Objects.equals(trimToEmpty(a), trimToEmpty(b));
    }
}
