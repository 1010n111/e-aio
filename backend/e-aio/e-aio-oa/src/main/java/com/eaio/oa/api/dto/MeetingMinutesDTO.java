package com.eaio.oa.api.dto;
import java.time.Instant;
import java.util.List;

public record MeetingMinutesDTO(Long id, Long bookingId, String content, List<ActionItemDTO> actionItems,
                                Long authorId, String authorName, String status, Instant publishedAt) {
}
