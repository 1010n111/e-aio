package com.eaio.oa.api.dto;
import java.time.Instant;

public record MeetingTimelineSlotDTO(Instant startTime, Instant endTime, boolean booked,
                                     Long bookingId, String title, Long organizerId) {
}
