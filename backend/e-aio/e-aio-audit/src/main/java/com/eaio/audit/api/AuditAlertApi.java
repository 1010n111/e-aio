package com.eaio.audit.api;

import com.eaio.audit.api.dto.AuditAlertDTO;
import com.eaio.audit.api.dto.AuditAlertRuleDTO;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.common.api.PageResult;
import java.util.List;

public interface AuditAlertApi {
    List<AuditAlertRuleDTO> listRules();
    Long saveRule(AuditAlertRuleDTO rule);
    PageResult<AuditAlertDTO> listAlerts(AuditEventQuery query);
    void ack(long alertId, String remark);
}
