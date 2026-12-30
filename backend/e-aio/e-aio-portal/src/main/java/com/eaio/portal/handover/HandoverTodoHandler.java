package com.eaio.portal.handover;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import com.eaio.oa.api.TodoApi;
import com.eaio.oa.api.dto.ExternalTodoCmd;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.infrastructure.persistence.entity.EventConsumeRecordEntity;
import com.eaio.portal.infrastructure.persistence.mapper.EventConsumeRecordMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class HandoverTodoHandler {

    public static final String CONSUMER = "portal-handover";
    public static final String SOURCE_TYPE = "PORTAL_HANDOVER";
    public static final String BIZ_TYPE = "ORG_HANDOVER";
    public static final String LINK = "/oa/todo?sourceType=PORTAL_HANDOVER";
    public static final String OBJECT_TYPE = "PORTAL_HANDOVER_TODO";

    private static final String STATE_DEREGISTERED = "DEREGISTERED";
    private static final String STATE_ARCHIVED = "ARCHIVED";
    private static final String PRIORITY_HIGH = "HIGH";

    private final EventConsumeRecordMapper consumeRecordMapper;
    private final TodoApi todoApi;
    private final AuditApi auditApi;
    private final IdGenerator idGenerator;
    private final HandoverProperties properties;

    public HandoverTodoHandler(EventConsumeRecordMapper consumeRecordMapper, TodoApi todoApi,
            AuditApi auditApi, IdGenerator idGenerator, HandoverProperties properties) {
        this.consumeRecordMapper = consumeRecordMapper;
        this.todoApi = todoApi;
        this.auditApi = auditApi;
        this.idGenerator = idGenerator;
        this.properties = properties;
    }

    public void handle(OrgLifecycleChangedEvent event) {
        if (event == null) {
            log.warn("组织交接事件为空，跳过消费");
            return;
        }
        String toState = event.toState();
        if (!STATE_DEREGISTERED.equals(toState) && !STATE_ARCHIVED.equals(toState)) {
            log.warn("组织交接事件目标状态非注销/归档，跳过 eventId={} nodeId={} toState={}",
                    event.eventId(), event.nodeId(), toState);
            return;
        }
        if (event.affectedUserCount() <= 0) {
            log.warn("组织交接事件受影响人数为 0，跳过 eventId={} nodeId={} toState={}",
                    event.eventId(), event.nodeId(), toState);
            return;
        }
        Long operatorId = event.operatorId();
        if (operatorId == null || operatorId <= 0L) {
            log.warn("组织交接事件操作人缺失或非法，按错误码 {} 跳过 eventId={} nodeId={} operatorId={}",
                    PortalErrorCode.HANDOVER_EVENT_INVALID.getCode(), event.eventId(), event.nodeId(), operatorId);
            return;
        }
        if (event.eventId() == null || event.eventId().isBlank() || event.nodeId() <= 0L) {
            log.warn("组织交接事件载荷缺少 eventId/nodeId，按错误码 {} 跳过 eventId={} nodeId={}",
                    PortalErrorCode.HANDOVER_EVENT_INVALID.getCode(), event.eventId(), event.nodeId());
            return;
        }

        String businessId = String.valueOf(event.nodeId());
        Instant now = Instant.now();
        EventConsumeRecordEntity record = new EventConsumeRecordEntity();
        record.setId(idGenerator.nextId());
        record.setEventId(event.eventId());
        record.setConsumer(CONSUMER);
        record.setBusinessId(businessId);
        record.setConsumedAt(now);
        if (consumeRecordMapper.insertIgnore(record) == 0) {
            log.info("组织交接事件已消费，幂等跳过 eventId={} businessId={}", event.eventId(), businessId);
            return;
        }

        String sourceId = "org:" + event.nodeId() + ":" + event.eventId();
        String title = "组织交接待办：节点 " + event.nodeId() + "（" + event.affectedUserCount() + " 人待交接）";
        String content = buildContent(event);
        Instant dueAt = now.plus(Duration.ofDays(properties.getDueDays()));
        ExternalTodoCmd cmd = new ExternalTodoCmd(operatorId, SOURCE_TYPE, sourceId, title, content, LINK,
                BIZ_TYPE, event.nodeId(), PRIORITY_HIGH, dueAt);
        long todoId = todoApi.createExternal(cmd);
        recordAudit(event, operatorId, sourceId, todoId, dueAt);
    }

    private String buildContent(OrgLifecycleChangedEvent event) {
        String reason = event.reason() == null || event.reason().isBlank() ? "无" : event.reason();
        String handoverToOrgId = event.handoverToOrgId() == null ? "无" : String.valueOf(event.handoverToOrgId());
        return "组织生命周期变更：" + event.fromState() + " -> " + event.toState()
                + "；原因：" + reason
                + "；交接目标组织：" + handoverToOrgId
                + "；受影响人数：" + event.affectedUserCount()
                + "；事件编号：" + event.eventId();
    }

    private void recordAudit(OrgLifecycleChangedEvent event, Long operatorId, String sourceId, long todoId,
            Instant dueAt) {
        AuditEventCmd cmd = new AuditEventCmd(UUID.randomUUID(), "portal_handover:org:" + event.nodeId(),
                Instant.now(), operatorId, null, null, "portal", AuditAction.CREATE, OBJECT_TYPE, event.eventId(),
                "创建组织交接待办：" + sourceId, null,
                Map.of("todoId", todoId, "nodeId", event.nodeId(), "eventId", event.eventId(),
                        "sourceId", sourceId, "affectedUserCount", event.affectedUserCount(),
                        "dueAt", dueAt.toString()),
                AuditResult.SUCCESS, null, null, null, null, null, null, null, AuditSource.SYNC);
        auditApi.record(cmd);
    }
}
