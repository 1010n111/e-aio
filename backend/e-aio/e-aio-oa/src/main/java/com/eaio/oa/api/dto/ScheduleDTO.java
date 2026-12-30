package com.eaio.oa.api.dto;
import java.time.Instant;
import java.util.List;

public record ScheduleDTO(Long id, Long ownerId, String ownerName, String title, String description,
                          Instant startTime, Instant endTime, boolean allDay, String location,
                          String visibility, String sourceType, Long sourceId,
                          Integer reminderMinutes, String status,
                          List<ScheduleParticipantDTO> participants,
                          List<ScheduleConflictDTO> conflicts) {
}
