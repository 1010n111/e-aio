package com.eaio.oa.api.dto;
import java.time.Instant;

public record ScheduleConflictDTO(Long scheduleId, String title, Instant startTime, Instant endTime) {
}
