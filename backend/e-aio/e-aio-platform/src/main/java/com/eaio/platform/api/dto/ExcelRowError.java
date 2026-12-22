package com.eaio.platform.api.dto;

public record ExcelRowError(int rowNum, String columnName, String cellValue, String message) {
}
