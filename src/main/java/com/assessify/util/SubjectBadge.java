package com.assessify.util;

import org.springframework.stereotype.Component;

/**
 * Maps an examination title to the short branch badge shown in the interface.
 *
 * <p>The schema stays untouched: the branch is derived from the title, so no column and no migration
 * is needed. Unknown titles fall back to a neutral "GEN" badge.</p>
 */
@Component("subjectBadge")
public class SubjectBadge {

    public String code(String title) {
        String text = title == null ? "" : title.toLowerCase();
        if (text.contains("computer")) {
            return "COMP";
        }
        if (text.contains("information technology")) {
            return "IT";
        }
        if (text.contains("extc") || text.contains("electronics")) {
            return "EXTC";
        }
        if (text.contains("artificial") || text.contains("data science") || text.contains(" ai ")) {
            return "AI & DS";
        }
        return "GEN";
    }

    public String label(String title) {
        return switch (code(title)) {
            case "COMP" -> "Computer Engineering";
            case "IT" -> "Information Technology";
            case "EXTC" -> "EXTC Engineering";
            case "AI & DS" -> "AI & Data Science";
            default -> "General";
        };
    }

    /** CSS tone suffix: {@code comp}, {@code it}, {@code extc}, {@code aids} or {@code gen}. */
    public String tone(String title) {
        return switch (code(title)) {
            case "COMP" -> "comp";
            case "IT" -> "it";
            case "EXTC" -> "extc";
            case "AI & DS" -> "aids";
            default -> "gen";
        };
    }
}
