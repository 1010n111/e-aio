package com.eaio.approval.application.event;

import java.time.Instant;

import com.eaio.approval.api.events.ApprovalCompletedEvent;
import com.eaio.approval.application.outbox.ApprovalOutboxWriter;
import com.eaio.approval.application.record.ApprovalRecordService;
import com.eaio.approval.domain.outbox.ApprovalConsumeRecord;
import com.eaio.approval.domain.record.ApprovalRecord;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalConsumeRecordMapper;
import com.eaio.common.id.IdGenerator;
import com.eaio.workflow.api.events.ProcessCompletedEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalProcessCompletedListener {

    private static final String SOURCE_APPROVAL = "APPROVAL";
    private static final String CONSUMER = "approval-completion";

    private final ApprovalConsumeRecordMapper consumeMapper;
    private final ApprovalRecordService recordService;
    private final ApprovalOutboxWriter outboxWriter;
    private final IdGenerator idGenerator;

    public ApprovalProcessCompletedListener(ApprovalConsumeRecordMapper consumeMapper,
            ApprovalRecordService recordService, ApprovalOutboxWriter outboxWriter, IdGenerator idGenerator) {
        this.consumeMapper = consumeMapper;
        this.recordService = recordService;
        this.outboxWriter = outboxWriter;
        this.idGenerator = idGenerator;
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void onProcessCompleted(ProcessCompletedEvent event) {
        if (event == null || !SOURCE_APPROVAL.equals(event.source()) || event.instanceId() == null
                || event.eventId() == null || event.eventId().isBlank()) {
            return;
        }
        String status = event.status();
        if (!"COMPLETED".equals(status) && !"TERMINATED".equals(status) && !"WITHDRAWN".equals(status)) {
            return;
        }
        Instant now = Instant.now();
        long instanceId = event.instanceId();
        ApprovalConsumeRecord consumed = new ApprovalConsumeRecord();
        consumed.setId(idGenerator.nextId());
        consumed.setEventId(event.eventId());
        consumed.setConsumer(CONSUMER);
        consumed.setBusinessId(String.valueOf(instanceId));
        consumed.setCreatedAt(now);
        if (consumeMapper.insertIgnore(consumed) == 0) {
            return;
        }
        long operatorId = event.operatorId() == null ? 0L : event.operatorId();
        if ("TERMINATED".equals(status) && (event.result() == null || event.result().isBlank())
                && !recordService.existsAction(instanceId, "TERMINATE")) {
            appendRecord(instanceId, "END", "终止", "TERMINATE", operatorId, event.reason(), now);
        }
        if ("WITHDRAWN".equals(status) && !recordService.existsAction(instanceId, "WITHDRAW")) {
            appendRecord(instanceId, "START", "撤回", "WITHDRAW", operatorId, event.reason(), now);
        }
        Instant completedAt = event.endedAt() == null ? now : event.endedAt();
        outboxWriter.write(new ApprovalCompletedEvent("approval-completed:" + instanceId, now, instanceId,
                event.bizType(), event.bizId(), ApprovalOutboxWriter.resultOf(status, event.result()),
                event.initiatorId(), event.orgId(), event.operatorId(), completedAt));
    }

    private void appendRecord(long instanceId, String nodeKey, String nodeName, String action, long operatorId,
            String comment, Instant now) {
        ApprovalRecord record = new ApprovalRecord();
        record.setInstanceId(instanceId);
        record.setNodeKey(nodeKey);
        record.setNodeName(nodeName);
        record.setAction(action);
        record.setOperatorId(operatorId);
        record.setComment(comment);
        record.setCreatedAt(now);
        recordService.append(record);
    }
}
