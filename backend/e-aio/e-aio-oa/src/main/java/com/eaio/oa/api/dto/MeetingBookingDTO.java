package com.eaio.oa.api.dto;
import java.time.Instant;
import java.util.List;

public record MeetingBookingDTO(Long id, Long roomId, String roomName, String title, Long organizerId,
                                String organizerName, Instant startTime, Instant endTime,
                                List<Long> attendeeIds, List<AttendeeDTO> attendees,
                                String remark, String status, boolean hasMinutes) {
}
