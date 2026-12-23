package com.eaio.mdm.api.dto;

public record MdCategoryDTO(Long id, String typeCode, Long parentId, String code, String name, String path,
                            int sortOrder, String status, int version) {
}
