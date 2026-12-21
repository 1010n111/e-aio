package com.eaio.audit.api;

import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.FinTrailCmd;
import com.eaio.audit.api.dto.LoginAuditCmd;
import com.eaio.audit.api.dto.PermissionChangeCmd;
import java.util.List;

public interface AuditApi {
    void record(AuditEventCmd cmd);
    void recordBatch(List<AuditEventCmd> cmds);
    void recordLogin(LoginAuditCmd cmd);
    void recordPermissionChange(PermissionChangeCmd cmd);
    void recordFinTrail(FinTrailCmd cmd);
}
