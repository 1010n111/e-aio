package com.eaio.audit.api.dto;

import java.time.Instant;

public record AuditEventGetCmd(long id, Instant occurredAt) {
}
