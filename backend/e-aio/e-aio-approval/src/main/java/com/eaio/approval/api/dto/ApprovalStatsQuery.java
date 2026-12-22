package com.eaio.approval.api.dto;

import java.time.Instant;

public record ApprovalStatsQuery(String bizType, String defKey, Long orgId, Instant from, Instant to) {
}
