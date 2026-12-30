package com.eaio.audit.application;

import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditEventExportRows {

    public static final int PAGE_SIZE = 1000;
    private static final int MAX_PAGES = 100;

    private static final List<String> HEADERS = List.of(
            "发生时间", "操作人", "操作人ID", "组织ID", "模块", "动作", "对象类型", "对象ID",
            "摘要", "结果", "IP", "追踪ID", "链序", "行哈希");

    private final AuditEventMapper eventMapper;

    public AuditEventExportRows(AuditEventMapper eventMapper) {
        this.eventMapper = eventMapper;
    }

    public Stream<AuditEventExportRow> stream(AuditEventQuery query) {
        return Stream.iterate(1, page -> page + 1)
                .takeWhile(page -> page <= MAX_PAGES)
                .map(page -> loadPage(query, page))
                .takeWhile(batch -> !batch.isEmpty())
                .flatMap(List::stream);
    }

    public List<AuditEventExportRow> loadPage(AuditEventQuery q, int page) {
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

    public static List<String> headers() {
        return HEADERS;
    }

    public static List<String> values(AuditEventExportRow row) {
        return List.of(row.getOccurredAt(), row.getOperatorName(), row.getOperatorId(), row.getOrgId(),
                row.getModule(), row.getAction(), row.getObjectType(), row.getObjectId(), row.getSummary(),
                row.getResult(), row.getIp(), row.getTraceId(), row.getChainSeq(), row.getRowHash());
    }
}
