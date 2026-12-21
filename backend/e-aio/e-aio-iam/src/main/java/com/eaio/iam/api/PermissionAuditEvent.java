package com.eaio.iam.api;

import com.eaio.iam.api.dto.PermissionChangeCmd;

public record PermissionAuditEvent(String eventId, PermissionChangeCmd cmd) {
}
