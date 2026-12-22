package com.eaio.common.excel;

public record ExcelError(long rowNum, String column, String value, String message) {
}
