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

    public ApprovalApiService(ApprovalSubmissionService submissionService, ApprovalRecordService recordService,
            ApprovalRuleService ruleService) {
        this.submissionService = submissionService;
        this.recordService = recordService;
        this.ruleService = ruleService;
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
        throw new UnsupportedOperationException("统一审批中心待办查询尚未实现");
    }

    @Override
    public PageResult<ApprovalTaskDTO> getDone(ApprovalTaskQuery query) {
        throw new UnsupportedOperationException("统一审批中心已办查询尚未实现");
    }

    @Override
    public PageResult<ApprovalInstanceDTO> getInitiated(ApprovalInstanceQuery query) {
        throw new UnsupportedOperationException("统一审批中心我发起查询尚未实现");
    }

    @Override
    public ApprovalDetailDTO getDetail(long instanceId) {
        throw new UnsupportedOperationException("统一审批中心详情尚未实现");
    }

    @Override
    public List<ApprovalTimelineItem> getTimeline(long instanceId) {
        throw new UnsupportedOperationException("统一审批中心时间线尚未实现");
    }

    @Override
    public ApprovalActionResultDTO approve(ApprovalActionCmd cmd) {
        throw new UnsupportedOperationException("统一审批中心同意动作尚未实现");
    }

    @Override
    public ApprovalActionResultDTO reject(ApprovalActionCmd cmd) {
        throw new UnsupportedOperationException("统一审批中心驳回动作尚未实现");
    }

    @Override
    public void transfer(ApprovalTransferCmd cmd) {
        throw new UnsupportedOperationException("统一审批中心转办动作尚未实现");
    }

    @Override
    public void addSign(ApprovalAddSignCmd cmd) {
        throw new UnsupportedOperationException("统一审批中心加签动作尚未实现");
    }

    @Override
    public void urge(long taskId) {
        throw new UnsupportedOperationException("统一审批中心催办动作尚未实现");
    }

    @Override
    public void withdraw(long instanceId, String reason) {
        throw new UnsupportedOperationException("统一审批中心撤回答复尚未实现");
    }

    @Override
    public ApprovalStatsDTO stats(ApprovalStatsQuery query) {
        throw new UnsupportedOperationException("统一审批中心统计尚未实现");
    }
}
