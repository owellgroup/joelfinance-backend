package com.joelfinance.utilities;

import com.joelfinance.enums.Frequency;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

public final class RecurrenceUtil {
    private RecurrenceUtil() {
    }

    public static LocalDate clampDay(YearMonth month, int day) {
        int safe = Math.max(1, day);
        return month.atDay(Math.min(safe, month.lengthOfMonth()));
    }

    public static List<LocalDate> occurrences(
            Frequency frequency,
            LocalDate start,
            LocalDate end,
            Integer dayOfMonth,
            Integer dayOfWeek,
            Integer secondDayOfMonth,
            Integer intervalDays
    ) {
        List<LocalDate> dates = new ArrayList<>();
        if (start == null || end == null || end.isBefore(start)) {
            return dates;
        }
        switch (frequency) {
            case MONTHLY -> monthly(dates, start, end, dayOfMonth == null ? start.getDayOfMonth() : dayOfMonth);
            case WEEKLY -> stepped(dates, alignWeekly(start, dayOfWeek), end, 7);
            case BIWEEKLY -> stepped(dates, start, end, 14);
            case TWICE_MONTHLY -> twiceMonthly(dates, start, end,
                    dayOfMonth == null ? start.getDayOfMonth() : dayOfMonth,
                    secondDayOfMonth);
            case CUSTOM -> stepped(dates, start, end, intervalDays == null || intervalDays < 1 ? 30 : intervalDays);
        }
        return dates;
    }

    private static void monthly(List<LocalDate> dates, LocalDate start, LocalDate end, int day) {
        YearMonth cursor = YearMonth.from(start);
        YearMonth last = YearMonth.from(end);
        while (!cursor.isAfter(last)) {
            LocalDate date = clampDay(cursor, day);
            if (!date.isBefore(start) && !date.isAfter(end)) {
                dates.add(date);
            }
            cursor = cursor.plusMonths(1);
        }
    }

    private static void twiceMonthly(List<LocalDate> dates, LocalDate start, LocalDate end, int firstDay, Integer secondDay) {
        int second = secondDay == null ? Math.min(firstDay + 15, 28) : secondDay;
        if (second == firstDay) {
            second = firstDay <= 15 ? firstDay + 15 : Math.max(1, firstDay - 15);
        }
        YearMonth cursor = YearMonth.from(start);
        YearMonth last = YearMonth.from(end);
        while (!cursor.isAfter(last)) {
            addIfInRange(dates, clampDay(cursor, firstDay), start, end);
            addIfInRange(dates, clampDay(cursor, second), start, end);
            cursor = cursor.plusMonths(1);
        }
    }

    private static void addIfInRange(List<LocalDate> dates, LocalDate date, LocalDate start, LocalDate end) {
        if (!date.isBefore(start) && !date.isAfter(end) && !dates.contains(date)) {
            dates.add(date);
        }
    }

    private static void stepped(List<LocalDate> dates, LocalDate start, LocalDate end, int step) {
        LocalDate cursor = start;
        int guard = 0;
        while (!cursor.isAfter(end) && guard < 5000) {
            dates.add(cursor);
            cursor = cursor.plusDays(step);
            guard++;
        }
    }

    private static LocalDate alignWeekly(LocalDate start, Integer dayOfWeek) {
        if (dayOfWeek == null || dayOfWeek < 1 || dayOfWeek > 7) {
            return start;
        }
        DayOfWeek target = DayOfWeek.of(dayOfWeek);
        int diff = target.getValue() - start.getDayOfWeek().getValue();
        if (diff < 0) {
            diff += 7;
        }
        return start.plusDays(diff);
    }

    public static boolean isTradingDay(LocalDate date, int tradingDaysPerWeek) {
        int days = Math.max(1, Math.min(7, tradingDaysPerWeek));
        return date.getDayOfWeek().getValue() <= days;
    }
}
