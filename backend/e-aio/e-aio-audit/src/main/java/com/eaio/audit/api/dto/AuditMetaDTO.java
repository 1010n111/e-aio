package com.eaio.audit.api.dto;

import java.util.List;

public record AuditMetaDTO(String type, List<String> values) {
}
