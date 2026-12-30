package com.eaio.oa.api.dto;
import java.time.Instant;
import java.util.List;

public record KbArticleDTO(Long id, Long kbId, Long categoryId, String title, String content,
                           String contentFormat, String status, Long authorId, String authorName,
                           Instant publishedAt, long viewCount, List<String> tags) {
}
