package com.eaio.oa.api.dto;

public record DocQuery(String keyword, String visibility, String status, int pageNum, int pageSize) {
}
