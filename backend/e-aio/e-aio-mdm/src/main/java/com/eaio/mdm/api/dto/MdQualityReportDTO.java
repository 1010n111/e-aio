package com.eaio.mdm.api.dto;

import java.time.Instant;

public record MdQualityReportDTO(String typeCode, long total, long active, long disabled, long draft,
                                 long pending, long archived, long merged, long missingRequired,
                                 long duplicateCandidates, Instant generatedAt) {
}
