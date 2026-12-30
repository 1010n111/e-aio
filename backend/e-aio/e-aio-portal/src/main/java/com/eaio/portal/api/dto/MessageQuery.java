package com.eaio.portal.api.dto;

public record MessageQuery(String category, String read, String keyword, int pageNum, int pageSize) {
}
