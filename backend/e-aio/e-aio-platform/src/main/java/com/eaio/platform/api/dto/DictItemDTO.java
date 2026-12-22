package com.eaio.platform.api.dto;

public record DictItemDTO(
        long id,
        String typeCode,
        String itemValue,
        String itemLabel,
        int sortNo,
        String status,
        boolean isDefault,
        String extJson,
        int version) {
}
