package com.eaio.oa.api.dto;

public record SchedulePageQuery(String status, String scope, String keyword, int pageNum, int pageSize) {
}
