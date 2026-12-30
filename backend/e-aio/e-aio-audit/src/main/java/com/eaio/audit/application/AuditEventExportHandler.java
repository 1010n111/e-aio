package com.eaio.audit.application;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.ExcelExportHandler;
import com.eaio.platform.api.ExportContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditEventExportHandler implements ExcelExportHandler {

    private final AuditEventExportRows exportRows;

    public AuditEventExportHandler(AuditEventExportRows exportRows) {
        this.exportRows = exportRows;
    }

    @Override
    public String bizType() {
        return AuditExportService.BIZ_TYPE;
    }

    @Override
    public Class<?> rowType() {
        return AuditEventExportRow.class;
    }

    @Override
    public String fileName() {
        return "审计事件.xlsx";
    }

    @Override
    public Stream<?> rows(ExportContext context) {
        Map<String, Object> payload = JsonUtils.toMap(context.requestJson() == null ? "{}" : context.requestJson());
        return exportRows.stream(toQuery(payload));
    }

    @SuppressWarnings("unchecked")
    private static AuditEventQuery toQuery(Map<String, Object> p) {
        return new AuditEventQuery(AuditExportService.instant(p.get("from")),
                AuditExportService.instant(p.get("to")),
                longs(p.get("operatorIds")), longs(p.get("orgIds")), strings(p.get("modules")),
                actions(p.get("actions")), str(p.get("objectType")), str(p.get("objectId")),
                result(p.get("result")), str(p.get("traceId")), str(p.get("idempotencyKey")),
                str(p.get("keyword")), str(p.get("chainKey")), null, null, 1, AuditEventExportRows.PAGE_SIZE,
                "occurred_at", "ASC");
    }

    private static String str(Object value) {
        return value == null ? null : value.toString();
    }

    private static List<Long> longs(Object value) {
        if (!(value instanceof List<?> list)) {
            return null;
        }
        List<Long> result = new ArrayList<>();
        for (Object item : list) {
            result.add(item instanceof Number n ? n.longValue() : Long.parseLong(item.toString()));
        }
        return result.isEmpty() ? null : result;
    }

    private static List<String> strings(Object value) {
        if (!(value instanceof List<?> list)) {
            return null;
        }
        List<String> result = new ArrayList<>();
        for (Object item : list) {
            result.add(item.toString());
        }
        return result.isEmpty() ? null : result;
    }

    private static List<AuditAction> actions(Object value) {
        List<String> names = strings(value);
        if (names == null) {
            return null;
        }
        List<AuditAction> result = new ArrayList<>();
        for (String name : names) {
            result.add(AuditAction.valueOf(name));
        }
        return result;
    }

    private static AuditResult result(Object value) {
        String name = str(value);
        return name == null ? null : AuditResult.valueOf(name);
    }
}
