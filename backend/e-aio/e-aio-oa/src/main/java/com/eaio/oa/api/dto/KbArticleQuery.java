package com.eaio.oa.api.dto;

public record KbArticleQuery(Long kbId, Long categoryId, String status, String keyword,
                             int pageNum, int pageSize) {
}
