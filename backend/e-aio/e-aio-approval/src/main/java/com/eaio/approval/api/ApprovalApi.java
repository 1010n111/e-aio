package com.eaio.approval.api;

import java.util.List;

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
import com.eaio.common.api.PageResult;

public interface ApprovalApi {

    long submit(ApprovalSubmitCmd cmd);

    PageResult<ApprovalTaskDTO> getPending(ApprovalTaskQuery query);

    PageResult<ApprovalTaskDTO> getDone(ApprovalTaskQuery query);

    PageResult<ApprovalInstanceDTO> getInitiated(ApprovalInstanceQuery query);

    ApprovalDetailDTO getDetail(long instanceId);

    List<ApprovalTimelineItem> getTimeline(long instanceId);

    ApprovalActionResultDTO approve(ApprovalActionCmd cmd);

    ApprovalActionResultDTO reject(ApprovalActionCmd cmd);

    void transfer(ApprovalTransferCmd cmd);

    void addSign(ApprovalAddSignCmd cmd);

    void urge(long taskId);

    void withdraw(long instanceId, String reason);

    PageResult<ApprovalRecordDTO> getRecords(ApprovalRecordQuery query);

    ApprovalRuleDTO saveRule(ApprovalRuleSaveCmd cmd);

    void deleteRule(long ruleId);

    PageResult<ApprovalRuleDTO> getRulePage(ApprovalRuleQuery query);

    ApprovalStatsDTO stats(ApprovalStatsQuery query);
}
