package com.eaio.oa.api.dto;

public record MeetingPageQuery(String scope, String status, String keyword, int pageNum, int pageSize) {
}
