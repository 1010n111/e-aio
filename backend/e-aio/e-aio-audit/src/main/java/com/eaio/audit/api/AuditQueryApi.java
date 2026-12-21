package com.eaio.audit.api;

import com.eaio.audit.api.dto.AuditEventDTO;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.api.dto.AuditExportCmd;
import com.eaio.audit.api.dto.AuditStatsDTO;
import com.eaio.audit.api.dto.AuditStatsQuery;
import com.eaio.audit.api.dto.FinTrailDTO;
import com.eaio.audit.api.dto.LoginLogDTO;
import com.eaio.audit.api.dto.PermChangeDTO;
import com.eaio.common.api.PageResult;
import java.time.Instant;
import java.util.List;

public interface AuditQueryApi {
    AuditEventDTO get(long id, Instant occurredAt);
    PageResult<AuditEventDTO> getPage(AuditEventQuery query);
    PageResult<AuditEventDTO> getPageByOperator(long operatorId, AuditEventQuery query);
    String export(AuditExportCmd cmd);
    List<AuditStatsDTO> stats(AuditStatsQuery query);
    PageResult<LoginLogDTO> getLoginPage(AuditEventQuery query);
    PageResult<FinTrailDTO> getFinTrailPage(AuditEventQuery query);

    default PageResult<PermChangeDTO> getPermChangePage(AuditEventQuery query) {
        throw new UnsupportedOperationException("not implemented");
    }
}
