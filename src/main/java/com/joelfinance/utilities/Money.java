package com.joelfinance.utilities;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class Money {
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private Money() {
    }

    public static BigDecimal nz(BigDecimal value) {
        return value == null ? ZERO : value;
    }

    public static BigDecimal scale(BigDecimal value) {
        return nz(value).setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal sum(BigDecimal... values) {
        BigDecimal total = ZERO;
        for (BigDecimal value : values) {
            total = total.add(nz(value));
        }
        return scale(total);
    }

    public static boolean isNegative(BigDecimal value) {
        return nz(value).compareTo(BigDecimal.ZERO) < 0;
    }
}
