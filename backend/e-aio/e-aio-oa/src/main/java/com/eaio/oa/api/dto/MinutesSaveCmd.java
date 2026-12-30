package com.eaio.oa.api.dto;
import java.util.List;


public record MinutesSaveCmd(Long bookingId, String content, List<ActionItemDTO> actionItems) {
}
