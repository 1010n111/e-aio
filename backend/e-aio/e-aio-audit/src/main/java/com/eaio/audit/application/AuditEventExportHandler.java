package com.eaio.audit.application;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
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
    private static final int PAGE_SIZE = 1000;

    private final AuditEventMapper eventMapper;

    public AuditEventExportHandler(AuditEventMapper eventMapper) {
        this.eventMapper = eventMapper;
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
        AuditEventQuery query = toQuery(payload);
        return Stream.iterate(1, page -> page + 1)
                .takeWhile(page -> page <= 100)
                .map(page -> load(query, page))
                .takeWhile(batch -> !batch.isEmpty())
                .flatMap(List::stream);
    }

    private List<AuditEventExportRow> load(AuditEventQuery q, int page) {
        List<AuditEventEntity> rows = eventMapper.selectPage(q.from(), q.to(), q.operatorIds(), q.orgIds(),
                q.modules(), q.actions() == null || q.actions().isEmpty() ? null
                        : q.actions().stream().map(Enum::name).toList(),
                q.objectType(), q.objectId(), q.result() == null ? null : q.result().name(), q.traceId(),
                q.idempotencyKey(), q.keyword(), q.chainKey(), q.chainFromSeq(), q.chainToSeq(),
                "occurred_at", "ASC", PAGE_SIZE, (page - 1) * PAGE_SIZE);
        List<AuditEventExportRow> result = new ArrayList<>(rows.size());
        for (AuditEventEntity e : rows) {
            result.add(new AuditEventExportRow(e.getOccurredAt() == null ? "" : e.getOccurredAt().toString(),
                    e.getOperatorName(), e.getOperatorId() == null ? "" : e.getOperatorId().toString(),
                    e.getOrgId() == null ? "" : e.getOrgId().toString(), e.getModule(), e.getAction(),
                    e.getObjectType(), e.getObjectId(), e.getSummary(),
                    e.getResult() == null ? "" : e.getResult(), e.getIp(), e.getTraceId(),
                    e.getChainSeq() == null ? "" : e.getChainSeq().toString(), e.getRowHash()));
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private static AuditEventQuery toQuery(Map<String, Object> p) {
        return new AuditEventQuery(AuditExportService.instant(p.get("from")),
                AuditExportService.instant(p.get("to")),
                longs(p.get("operatorIds")), longs(p.get("orgIds")), strings(p.get("modules")),
                actions(p.get("actions")), str(p.get("objectType")), str(p.get("objectId")),
                result(p.get("result")), str(p.get("traceId")), str(p.get("idempotencyKey")),
                str(p.get("keyword")), str(p.get("chainKey")), null, null, 1, PAGE_SIZE, "occurred_at", "ASC");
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
