package com.eaio.common.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

public final class DateUtils {

    public static final String PATTERN_DATE = "yyyy-MM-dd";
    public static final String PATTERN_DATETIME = "yyyy-MM-dd HH:mm:ss";

    private DateUtils() {
    }

    public static Instant now() {
        return Instant.now();
    }

    public static String format(Instant instant, String pattern, ZoneId zone) {
        if (instant == null) {
            return null;
        }
        return DateTimeFormatter.ofPattern(pattern).withZone(zone).format(instant);
    }

    public static String formatDateTime(Instant instant, ZoneId zone) {
        return format(instant, PATTERN_DATETIME, zone);
    }

    public static Instant parse(String text, String pattern, ZoneId zone) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ofPattern(pattern))
                    .atZone(zone)
                    .toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static Instant parseDate(String text, ZoneId zone) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        try {
            return LocalDate.parse(text, DateTimeFormatter.ofPattern(PATTERN_DATE))
                    .atStartOfDay(zone)
                    .toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    public static Instant addDays(Instant instant, long days) {
        return instant == null ? null : instant.plus(days, ChronoUnit.DAYS);
    }

    public static long betweenDays(Instant from, Instant to) {
        return ChronoUnit.DAYS.between(from, to);
    }
}
