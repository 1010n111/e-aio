package com.eaio.mdm.api.dto;

import java.util.List;
import java.util.Map;

public record MasterDataMergeResultDTO(Long survivorId, List<Long> mergedIds, Map<Long, Long> aliasMap, Long changeId,
                                       boolean applied) {
}
