package com.eaio.portal.api.dto;

import java.time.Instant;

public record NoticeBriefDTO(Long id, String title, Instant publishTime) {
}
