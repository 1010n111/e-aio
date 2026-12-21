package com.eaio.audit.api;

import com.eaio.audit.api.dto.PermissionChangeCmd;

public interface PermissionAuditApi {
    void record(PermissionChangeCmd cmd);
}
