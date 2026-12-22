package com.eaio.platform.api.dto;

public record ExcelTaskQuery(
        String taskType,
        String bizType,
        String status,
        Long submitterId,
        Integer pageNum,
        Integer pageSize,
        String orderBy,
        String orderDir) {
}
