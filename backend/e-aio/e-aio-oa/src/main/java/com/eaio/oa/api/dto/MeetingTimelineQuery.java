package com.eaio.oa.api.dto;
import java.time.LocalDate;


public record MeetingTimelineQuery(Long roomId, LocalDate date) {
}
