package com.eaio.portal.handover;

import com.eaio.iam.api.events.OrgLifecycleChangedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class OrgLifecycleEventConsumer {

    private final HandoverTodoHandler handoverTodoHandler;

    public OrgLifecycleEventConsumer(HandoverTodoHandler handoverTodoHandler) {
        this.handoverTodoHandler = handoverTodoHandler;
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void onOrgLifecycleChanged(OrgLifecycleChangedEvent event) {
        try {
            handoverTodoHandler.handle(event);
        } catch (RuntimeException ex) {
            log.error("组织交接事件消费失败，消费记录与待办同事务回滚，等待事件重投 eventId={} nodeId={}",
                    event == null ? null : event.eventId(),
                    event == null ? null : event.nodeId(), ex);
            throw ex;
        }
    }
}
