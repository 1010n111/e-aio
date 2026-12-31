package com.eaio.portal.api.dto;

public record NotifyTaskQuery(String channel, String status, int pageNum, int pageSize) {
}
