package com.eaio.audit.api.dto;

public record AuditAckCmd(long alertId, String remark) {
}
