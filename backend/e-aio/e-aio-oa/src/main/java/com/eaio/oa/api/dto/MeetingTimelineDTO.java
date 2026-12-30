package com.eaio.oa.api.dto;
import java.time.LocalDate;
import java.util.List;

public record MeetingTimelineDTO(Long roomId, LocalDate date, List<MeetingTimelineSlotDTO> slots) {
}
