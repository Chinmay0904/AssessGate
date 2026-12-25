package com.assessify.util;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Preserve hundredths on fractional marks while showing at least one decimal place. */
@Component("marks")
public class Marks {
    public String display(BigDecimal value) {
        if (value == null) {
            return "—";
        }
        BigDecimal compact = value.stripTrailingZeros();
        return compact.setScale(Math.max(1, compact.scale()), RoundingMode.UNNECESSARY).toPlainString();
    }
}
