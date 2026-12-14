package com.joelfinance.utilities;

import com.joelfinance.exceptions.ApiException;

import java.time.LocalDate;
import java.time.YearMonth;

public record DateRanges(LocalDate from, LocalDate to) {
    public static DateRanges resolve(String preset, LocalDate from, LocalDate to) {
        LocalDate today = LocalDate.now();
        String key = preset == null || preset.isBlank() ? "THIS_MONTH" : preset.trim().toUpperCase();
        return switch (key) {
            case "LAST_MONTH" -> {
                YearMonth month = YearMonth.from(today).minusMonths(1);
                yield new DateRanges(month.atDay(1), month.atEndOfMonth());
            }
            case "LAST_3_MONTHS" -> new DateRanges(today.minusMonths(3).withDayOfMonth(1), today);
            case "LAST_6_MONTHS" -> new DateRanges(today.minusMonths(6).withDayOfMonth(1), today);
            case "THIS_YEAR" -> new DateRanges(today.withDayOfYear(1), today.withMonth(12).withDayOfMonth(31));
            case "CUSTOM" -> {
                if (from == null || to == null) {
                    throw ApiException.badRequest("A custom range needs both from and to dates");
                }
                if (to.isBefore(from)) {
                    throw ApiException.badRequest("The end date must be on or after the start date");
                }
                yield new DateRanges(from, to);
            }
            default -> {
                YearMonth month = YearMonth.from(today);
                yield new DateRanges(month.atDay(1), month.atEndOfMonth());
            }
        };
    }
}
