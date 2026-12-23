package com.eaio.approval.infrastructure.web;

import java.util.List;

import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.dto.ApprovalActionCmd;
import com.eaio.approval.api.dto.ApprovalActionResultDTO;
import com.eaio.approval.api.dto.ApprovalAddSignCmd;
import com.eaio.approval.api.dto.ApprovalDetailDTO;
import com.eaio.approval.api.dto.ApprovalInstanceDTO;
import com.eaio.approval.api.dto.ApprovalInstanceIdCmd;
import com.eaio.approval.api.dto.ApprovalInstanceQuery;
import com.eaio.approval.api.dto.ApprovalOutboxIdCmd;
import com.eaio.approval.api.dto.ApprovalRecordDTO;
import com.eaio.approval.api.dto.ApprovalRecordQuery;
import com.eaio.approval.api.dto.ApprovalRuleDTO;
import com.eaio.approval.api.dto.ApprovalRuleIdCmd;
import com.eaio.approval.api.dto.ApprovalRuleQuery;
import com.eaio.approval.api.dto.ApprovalRuleSaveCmd;
import com.eaio.approval.api.dto.ApprovalStatsDTO;
import com.eaio.approval.api.dto.ApprovalStatsQuery;
import com.eaio.approval.api.dto.ApprovalSubmitCmd;
import com.eaio.approval.api.dto.ApprovalSubmitResultDTO;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.approval.api.dto.ApprovalTaskIdCmd;
import com.eaio.approval.api.dto.ApprovalTaskQuery;
import com.eaio.approval.api.dto.ApprovalTimelineItem;
import com.eaio.approval.api.dto.ApprovalTransferCmd;
import com.eaio.approval.api.dto.ApprovalWithdrawCmd;
import com.eaio.approval.api.dto.OutboxEventDTO;
import com.eaio.approval.api.dto.OutboxEventQuery;
import com.eaio.approval.application.outbox.ApprovalOutboxService;
import com.eaio.common.api.PageResult;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/approval")
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalController {

    private final ApprovalApi approvalApi;
    private final ApprovalOutboxService outboxService;

    public ApprovalController(ApprovalApi approvalApi, ApprovalOutboxService outboxService) {
        this.approvalApi = approvalApi;
        this.outboxService = outboxService;
    }

    @PostMapping("/submit")
    @PreAuthorize("hasAuthority('approval:submit')")
    public ApprovalSubmitResultDTO submit(@Valid @RequestBody ApprovalSubmitCmd cmd) {
        return new ApprovalSubmitResultDTO(approvalApi.submit(cmd));
    }

    @PostMapping("/task/GetPending")
    @PreAuthorize("hasAuthority('approval:task:list')")
    public PageResult<ApprovalTaskDTO> getPending(@RequestBody(required = false) ApprovalTaskQuery query) {
        return approvalApi.getPending(query);
    }

    @PostMapping("/task/GetDone")
    @PreAuthorize("hasAuthority('approval:task:done')")
    public PageResult<ApprovalTaskDTO> getDone(@RequestBody(required = false) ApprovalTaskQuery query) {
        return approvalApi.getDone(query);
    }

    @PostMapping("/task/Approve")
    @PreAuthorize("hasAuthority('approval:task:approve')")
    public ApprovalActionResultDTO approve(@Valid @RequestBody ApprovalActionCmd cmd) {
        return approvalApi.approve(cmd);
    }

    @PostMapping("/task/Reject")
    @PreAuthorize("hasAuthority('approval:task:reject')")
    public ApprovalActionResultDTO reject(@Valid @RequestBody ApprovalActionCmd cmd) {
        return approvalApi.reject(cmd);
    }

    @PostMapping("/task/Transfer")
    @PreAuthorize("hasAuthority('approval:task:transfer')")
    public void transfer(@Valid @RequestBody ApprovalTransferCmd cmd) {
        approvalApi.transfer(cmd);
    }

    @PostMapping("/task/AddSign")
    @PreAuthorize("hasAuthority('approval:task:addsign')")
    public void addSign(@Valid @RequestBody ApprovalAddSignCmd cmd) {
        approvalApi.addSign(cmd);
    }

    @PostMapping("/task/Urge")
    @PreAuthorize("hasAuthority('approval:task:urge')")
    public void urge(@Valid @RequestBody ApprovalTaskIdCmd cmd) {
        approvalApi.urge(cmd.taskId());
    }

    @PostMapping("/instance/GetInitiated")
    @PreAuthorize("hasAuthority('approval:instance:list')")
    public PageResult<ApprovalInstanceDTO> getInitiated(@RequestBody(required = false) ApprovalInstanceQuery query) {
        return approvalApi.getInitiated(query);
    }

    @PostMapping("/instance/GetDetail")
    @PreAuthorize("hasAuthority('approval:instance:detail')")
    public ApprovalDetailDTO getDetail(@Valid @RequestBody ApprovalInstanceIdCmd cmd) {
        return approvalApi.getDetail(cmd.instanceId());
    }

    @PostMapping("/instance/GetTimeline")
    @PreAuthorize("hasAuthority('approval:instance:detail')")
    public List<ApprovalTimelineItem> getTimeline(@Valid @RequestBody ApprovalInstanceIdCmd cmd) {
        return approvalApi.getTimeline(cmd.instanceId());
    }

    @PostMapping("/instance/Withdraw")
    @PreAuthorize("hasAuthority('approval:instance:withdraw')")
    public void withdraw(@Valid @RequestBody ApprovalWithdrawCmd cmd) {
        approvalApi.withdraw(cmd.instanceId(), cmd.reason());
    }

    @PostMapping("/record/GetPage")
    @PreAuthorize("hasAuthority('approval:record:list')")
    public PageResult<ApprovalRecordDTO> getRecords(@RequestBody(required = false) ApprovalRecordQuery query) {
        return approvalApi.getRecords(query);
    }

    @PostMapping("/rule/GetPage")
    @PreAuthorize("hasAuthority('approval:rule:list')")
    public PageResult<ApprovalRuleDTO> getRulePage(@RequestBody(required = false) ApprovalRuleQuery query) {
        return approvalApi.getRulePage(query);
    }

    @PostMapping("/rule/Save")
    @PreAuthorize("hasAuthority('approval:rule:save')")
    public ApprovalRuleDTO saveRule(@Valid @RequestBody ApprovalRuleSaveCmd cmd) {
        return approvalApi.saveRule(cmd);
    }

    @PostMapping("/rule/Del")
    @PreAuthorize("hasAuthority('approval:rule:del')")
    public void deleteRule(@Valid @RequestBody ApprovalRuleIdCmd cmd) {
        approvalApi.deleteRule(cmd.ruleId());
    }

    @PostMapping("/stats/Get")
    @PreAuthorize("hasAuthority('approval:stats:view')")
    public ApprovalStatsDTO stats(@RequestBody(required = false) ApprovalStatsQuery query) {
        return approvalApi.stats(query);
    }

    @PostMapping("/event/GetPage")
    @PreAuthorize("hasAuthority('approval:event:list')")
    public PageResult<OutboxEventDTO> getEventPage(@RequestBody(required = false) OutboxEventQuery query) {
        return outboxService.getPage(query);
    }

    @PostMapping("/event/Retry")
    @PreAuthorize("hasAuthority('approval:event:retry')")
    public void retryEvent(@Valid @RequestBody ApprovalOutboxIdCmd cmd) {
        outboxService.retry(cmd.id());
    }
}
