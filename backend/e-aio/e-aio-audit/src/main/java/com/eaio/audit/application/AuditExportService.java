package com.eaio.audit.application;

import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.ExportFormat;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.ExcelApi;
import com.eaio.platform.api.dto.ExcelExportCmd;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class AuditExportService {
    public static final String BIZ_TYPE = "audit_event_export";

    private final ExcelApi excelApi;

    public AuditExportService(ExcelApi excelApi) {
        this.excelApi = excelApi;
    }

    public String submit(AuditEventQuery query, String reason, ExportFormat format) {
        if (format == null || format != ExportFormat.XLSX) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "仅支持 XLSX 导出");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", query.from() == null ? null : query.from().toEpochMilli());
        payload.put("to", query.to() == null ? null : query.to().toEpochMilli());
        payload.put("operatorIds", query.operatorIds());
        payload.put("orgIds", query.orgIds());
        payload.put("modules", query.modules());
        payload.put("actions", query.actions());
        payload.put("objectType", query.objectType());
        payload.put("objectId", query.objectId());
        payload.put("result", query.result());
        payload.put("traceId", query.traceId());
        payload.put("keyword", query.keyword());
        payload.put("chainKey", query.chainKey());
        payload.put("reason", reason);
        return excelApi.export(new ExcelExportCmd(BIZ_TYPE, null, JsonUtils.toJson(payload)));
    }

    static Instant instant(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return Instant.ofEpochMilli(n.longValue());
        }
        return Instant.ofEpochMilli(Long.parseLong(value.toString()));
    }
}
