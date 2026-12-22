package com.eaio.approval.application;

import java.util.List;

import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.dto.ApprovalActionCmd;
import com.eaio.approval.api.dto.ApprovalActionResultDTO;
import com.eaio.approval.api.dto.ApprovalAddSignCmd;
import com.eaio.approval.api.dto.ApprovalDetailDTO;
import com.eaio.approval.api.dto.ApprovalInstanceDTO;
import com.eaio.approval.api.dto.ApprovalInstanceQuery;
import com.eaio.approval.api.dto.ApprovalRecordDTO;
import com.eaio.approval.api.dto.ApprovalRecordQuery;
import com.eaio.approval.api.dto.ApprovalRuleDTO;
import com.eaio.approval.api.dto.ApprovalRuleQuery;
import com.eaio.approval.api.dto.ApprovalRuleSaveCmd;
import com.eaio.approval.api.dto.ApprovalStatsDTO;
import com.eaio.approval.api.dto.ApprovalStatsQuery;
import com.eaio.approval.api.dto.ApprovalSubmitCmd;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.approval.api.dto.ApprovalTaskQuery;
import com.eaio.approval.api.dto.ApprovalTimelineItem;
import com.eaio.approval.api.dto.ApprovalTransferCmd;
import com.eaio.approval.application.action.ApprovalActionService;
import com.eaio.approval.application.center.ApprovalCenterService;
import com.eaio.approval.application.record.ApprovalRecordService;
import com.eaio.approval.application.rule.ApprovalRuleService;
import com.eaio.approval.application.submit.ApprovalSubmissionService;
import com.eaio.common.api.PageResult;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalApiService implements ApprovalApi {

    private final ApprovalSubmissionService submissionService;
    private final ApprovalRecordService recordService;
    private final ApprovalRuleService ruleService;
    private final ApprovalCenterService centerService;
    private final ApprovalActionService actionService;
    private final ApprovalStatsService statsService;

    public ApprovalApiService(ApprovalSubmissionService submissionService, ApprovalRecordService recordService,
            ApprovalRuleService ruleService, ApprovalCenterService centerService, ApprovalActionService actionService,
            ApprovalStatsService statsService) {
        this.submissionService = submissionService;
        this.recordService = recordService;
        this.ruleService = ruleService;
        this.centerService = centerService;
        this.actionService = actionService;
        this.statsService = statsService;
    }

    @Override
    public long submit(ApprovalSubmitCmd cmd) {
        return submissionService.submit(cmd);
    }

    @Override
    public PageResult<ApprovalRecordDTO> getRecords(ApprovalRecordQuery query) {
        return recordService.getRecords(query);
    }

    @Override
    public ApprovalRuleDTO saveRule(ApprovalRuleSaveCmd cmd) {
        return ruleService.saveRule(cmd);
    }

    @Override
    public void deleteRule(long ruleId) {
        ruleService.deleteRule(ruleId);
    }

    @Override
    public PageResult<ApprovalRuleDTO> getRulePage(ApprovalRuleQuery query) {
        return ruleService.getRulePage(query);
    }

    @Override
    public PageResult<ApprovalTaskDTO> getPending(ApprovalTaskQuery query) {
        return centerService.getPending(query);
    }

    @Override
    public PageResult<ApprovalTaskDTO> getDone(ApprovalTaskQuery query) {
        return centerService.getDone(query);
    }

    @Override
    public PageResult<ApprovalInstanceDTO> getInitiated(ApprovalInstanceQuery query) {
        return centerService.getInitiated(query);
    }

    @Override
    public ApprovalDetailDTO getDetail(long instanceId) {
        return centerService.getDetail(instanceId);
    }

    @Override
    public List<ApprovalTimelineItem> getTimeline(long instanceId) {
        return centerService.getTimeline(instanceId);
    }

    @Override
    public ApprovalActionResultDTO approve(ApprovalActionCmd cmd) {
        return actionService.approve(cmd);
    }

    @Override
    public ApprovalActionResultDTO reject(ApprovalActionCmd cmd) {
        return actionService.reject(cmd);
    }

    @Override
    public void transfer(ApprovalTransferCmd cmd) {
        actionService.transfer(cmd);
    }

    @Override
    public void addSign(ApprovalAddSignCmd cmd) {
        actionService.addSign(cmd);
    }

    @Override
    public void urge(long taskId) {
        actionService.urge(taskId);
    }

    @Override
    public void withdraw(long instanceId, String reason) {
        actionService.withdraw(instanceId, reason);
    }

    @Override
    public ApprovalStatsDTO stats(ApprovalStatsQuery query) {
        return statsService.stats(query);
    }
}
