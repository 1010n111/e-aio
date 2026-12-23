package com.eaio.mdm.api.dto;

import com.eaio.mdm.api.MdChangeStatus;

public record MasterDataChangeQuery(String typeCode, Long instanceId, MdChangeStatus status, int pageNum,
                                   int pageSize) {
}
