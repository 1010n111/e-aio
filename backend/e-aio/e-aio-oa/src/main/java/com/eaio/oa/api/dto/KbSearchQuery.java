package com.eaio.oa.api.dto;

public record KbSearchQuery(Long kbId, Long categoryId, String keyword, int pageNum, int pageSize) {
}
