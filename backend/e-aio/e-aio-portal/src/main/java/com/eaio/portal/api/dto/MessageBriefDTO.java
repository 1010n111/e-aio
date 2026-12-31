package com.eaio.portal.api.dto;

import java.time.Instant;

public record MessageBriefDTO(Long id, String category, String title, Instant publishedAt, boolean read) {
}
