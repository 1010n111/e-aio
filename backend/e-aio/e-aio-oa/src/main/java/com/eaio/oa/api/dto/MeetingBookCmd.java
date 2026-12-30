package com.eaio.oa.api.dto;
import java.time.Instant;
import java.util.List;


public record MeetingBookCmd(Long roomId, String title,
                             Instant startTime, Instant endTime,
                             List<Long> attendeeIds, String remark) {
}
