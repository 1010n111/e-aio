package com.eaio.oa.api.dto;
import java.time.Instant;
import java.util.List;


public record ScheduleSaveCmd(Long id, String title,
                              String description,
                              Instant startTime, Instant endTime,
                              boolean allDay, String location,
                              String visibility, Integer reminderMinutes, List<Long> participantIds) {
}
