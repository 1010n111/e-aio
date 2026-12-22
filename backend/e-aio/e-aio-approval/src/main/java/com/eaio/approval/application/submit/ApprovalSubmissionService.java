package com.eaio.approval.application.submit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.approval.api.dto.ApprovalSubmitCmd;
import com.eaio.approval.api.events.ApprovalCompletedEvent;
import com.eaio.approval.application.outbox.ApprovalOutboxWriter;
import com.eaio.approval.application.record.ApprovalRecordService;
import com.eaio.approval.application.rule.ApprovalRuleMatcher;
import com.eaio.approval.domain.record.ApprovalRecord;
import com.eaio.approval.domain.rule.ApprovalRule;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.DirectoryApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.ProcessApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.ProcessDefinitionDTO;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.ProcessSource;
import com.eaio.workflow.api.dto.ProcessStartCmd;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalSubmissionService {

    private static final String CATEGORY_APPROVAL = "APPROVAL";
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final ApprovalRuleMatcher ruleMatcher;
    private final ProcessApi processApi;
    private final DirectoryApi directoryApi;
    private final ApprovalRecordService recordService;
    private final ApprovalOutboxWriter outboxWriter;
    private final TenantCtxProvider tenantCtxProvider;

    public ApprovalSubmissionService(ApprovalRuleMatcher ruleMatcher, ProcessApi processApi,
            DirectoryApi directoryApi, ApprovalRecordService recordService, ApprovalOutboxWriter outboxWriter,
            TenantCtxProvider tenantCtxProvider) {
        this.ruleMatcher = ruleMatcher;
        this.processApi = processApi;
        this.directoryApi = directoryApi;
        this.recordService = recordService;
        this.outboxWriter = outboxWriter;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.SUBMIT, objectType = "approval_record",
            objectId = "#cmd.bizType() + ':' + #cmd.bizId()", summary = "'提交审批 ' + #cmd.title()")
    public long submit(ApprovalSubmitCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "审批提交参数不能为空");
        }
        String bizType = requireText(cmd.bizType(), "bizType");
        String bizId = requireText(cmd.bizId(), "bizId");
        String title = requireText(cmd.title(), "title");
        TenantContext ctx = tenantCtxProvider.require();
        Map<String, Object> variables = new LinkedHashMap<>();
        if (cmd.variables() != null) {
            variables.putAll(cmd.variables());
        }
        Integer applicantLevel = cmd.applicantLevel();
        if (applicantLevel == null) {
            short level = directoryApi.getUserPositionLevel(ctx.userId());
            applicantLevel = level > 0 ? Integer.valueOf(level) : null;
        }
        if (applicantLevel != null) {
            variables.put("applicantLevel", applicantLevel);
        }
        if (cmd.amount() != null) {
            variables.put("amount", cmd.amount());
        }
        if (ctx.orgId() != null) {
            variables.put("orgId", ctx.orgId());
        }
        ApprovalRule rule = ruleMatcher.match(bizType, ctx.orgId(), variables);
        if (rule == null) {
            throw new BusinessException(ApprovalErrorCode.APR_NO_RULE_MATCHED,
                    "未匹配到审批规则: " + bizType);
        }
        ProcessDefinitionDTO definition = resolveTargetDefinition(rule.getTargetDefKey());
        long instanceId;
        try {
            instanceId = processApi.start(new ProcessStartCmd(definition.defKey(), definition.defVersion(),
                    bizType, bizId, title, cmd.summary(), cmd.bizUrl(), ProcessSource.APPROVAL, variables,
                    cmd.formData()));
        } catch (BusinessException ex) {
            if (ex.getCode() == WorkflowErrorCode.WF_INSTANCE_ACTIVE_DUPLICATED.getCode()) {
                throw new BusinessException(ApprovalErrorCode.APR_SUBMIT_DUPLICATED,
                        "同一单据已有进行中的审批", ex);
            }
            throw ex;
        }
        Instant now = Instant.now();
        ApprovalRecord record = new ApprovalRecord();
        record.setInstanceId(instanceId);
        record.setNodeKey("START");
        record.setNodeName("提交");
        record.setAction("SUBMIT");
        record.setOperatorId(ctx.userId());
        record.setOperatorOrgId(ctx.orgId());
        if (cmd.formData() != null && !cmd.formData().isEmpty()) {
            record.setFormSnapshot(JsonUtils.toJson(cmd.formData()));
        }
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("ruleCode", rule.getRuleCode());
        detail.put("defKey", definition.defKey());
        detail.put("defVersion", definition.defVersion());
        record.setDetail(JsonUtils.toJson(detail));
        record.setCreatedAt(now);
        recordService.append(record);
        ProcessInstanceDTO instance = processApi.get(instanceId);
        if (instance != null && isTerminal(instance.status())) {
            Instant completedAt = instance.endedAt() == null ? now : instance.endedAt();
            outboxWriter.write(new ApprovalCompletedEvent("approval-completed:" + instanceId, now, instanceId,
                    bizType, bizId, ApprovalOutboxWriter.resultOf(instance.status(), instance.result()),
                    instance.initiatorId() == null ? ctx.userId() : instance.initiatorId(),
                    instance.orgId() == null ? ctx.orgId() : instance.orgId(), ctx.userId(), completedAt));
        }
        return instanceId;
    }

    private ProcessDefinitionDTO resolveTargetDefinition(String defKey) {
        ProcessDefinitionDTO definition;
        try {
            definition = processApi.getLatestPublishedDefinition(defKey);
        } catch (BusinessException ex) {
            throw new BusinessException(ApprovalErrorCode.APR_TARGET_DEFINITION_INVALID,
                    "规则目标定义不存在或未发布: " + defKey, ex);
        }
        if (definition == null || !CATEGORY_APPROVAL.equals(definition.category())
                || !STATUS_PUBLISHED.equals(definition.status())) {
            throw new BusinessException(ApprovalErrorCode.APR_TARGET_DEFINITION_INVALID,
                    "规则目标定义必须为已发布的 APPROVAL 类流程: " + defKey);
        }
        return definition;
    }

    private static boolean isTerminal(String status) {
        return "COMPLETED".equals(status) || "TERMINATED".equals(status) || "WITHDRAWN".equals(status);
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "审批提交字段不能为空: " + field);
        }
        return value.trim();
    }
}
