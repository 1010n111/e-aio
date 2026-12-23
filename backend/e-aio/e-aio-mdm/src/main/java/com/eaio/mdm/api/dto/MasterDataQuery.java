package com.eaio.mdm.api.dto;

import java.util.Map;

import com.eaio.mdm.api.MdInstanceStatus;

public record MasterDataQuery(String typeCode, String code, String keyword, Long categoryId,
                              MdInstanceStatus status, Map<String, String> attrFilters,
                              String sortBy, String sortOrder, int pageNum, int pageSize) {
}
