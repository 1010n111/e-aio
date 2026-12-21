package com.eaio.audit.api.dto;

import com.eaio.audit.api.ExportFormat;

public record AuditExportCmd(AuditEventQuery query, String reason, ExportFormat format) {
}
