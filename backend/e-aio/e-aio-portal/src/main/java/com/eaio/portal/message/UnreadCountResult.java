package com.eaio.portal.message;

import java.util.List;

import com.eaio.portal.api.dto.UnreadCountDTO;

public record UnreadCountResult(long total, List<UnreadCountDTO> categories) {
}
