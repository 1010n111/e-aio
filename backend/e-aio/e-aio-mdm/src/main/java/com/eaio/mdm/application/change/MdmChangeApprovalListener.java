package com.eaio.mdm.application.change;

import com.eaio.approval.api.events.ApprovalCompletedEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class MdmChangeApprovalListener {

    private final MdmChangeService changeService;

    public MdmChangeApprovalListener(MdmChangeService changeService) {
        this.changeService = changeService;
    }

    @EventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void onApprovalCompleted(ApprovalCompletedEvent event) {
        changeService.handleApprovalCompleted(event);
    }
}
