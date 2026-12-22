package com.eaio.platform.domain.job;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.scheduling.support.CronExpression;

public final class JobCron {

    private static final Pattern NAMES = Pattern.compile(
            "(?i)JAN|FEB|MAR|APR|MAY|JUN|JUL|AUG|SEP|OCT|NOV|DEC|MON|TUE|WED|THU|FRI|SAT|SUN");

    private static final char[] QUARTZ_DIALECT = {'?', 'L', 'W', '#'};

    private JobCron() {
    }

    public static boolean isValid(String cron) {
        if (cron == null || cron.isBlank()) {
            return false;
        }
        String expression = cron.trim();
        if (containsQuartzDialect(expression)) {
            return false;
        }
        return CronExpression.isValidExpression(expression);
    }

    public static boolean containsQuartzDialect(String cron) {
        if (cron == null) {
            return false;
        }
        String remaining = NAMES.matcher(cron).replaceAll("").toUpperCase(Locale.ROOT);
        for (char dialect : QUARTZ_DIALECT) {
            if (remaining.indexOf(dialect) >= 0) {
                return true;
            }
        }
        return false;
    }

    public static Optional<Instant> nextRun(String cron, Instant after) {
        if (!isValid(cron)) {
            return Optional.empty();
        }
        ZonedDateTime next = CronExpression.parse(cron.trim()).next(after.atZone(ZoneId.systemDefault()));
        return Optional.ofNullable(next).map(ZonedDateTime::toInstant);
    }
}
