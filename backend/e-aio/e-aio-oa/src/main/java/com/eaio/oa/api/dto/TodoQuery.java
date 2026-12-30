package com.eaio.oa.api.dto;

public record TodoQuery(String status, String sourceType, String keyword, int pageNum, int pageSize) {
}
