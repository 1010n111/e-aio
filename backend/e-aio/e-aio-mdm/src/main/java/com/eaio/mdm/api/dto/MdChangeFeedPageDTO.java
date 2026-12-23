package com.eaio.mdm.api.dto;

import java.util.List;

public record MdChangeFeedPageDTO(List<MdChangeFeedItemDTO> items, Long nextCursorId, boolean hasMore) {
}
