package com.eaio.oa.api.dto;
import java.time.Instant;

public record ScheduleCalendarQuery(Instant start, Instant end, String scope, Long userId) {
}
