package com.eaio.approval.application.rule;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.approval.api.dto.ApprovalRuleDTO;
import com.eaio.approval.api.dto.ApprovalRuleQuery;
import com.eaio.approval.api.dto.ApprovalRuleSaveCmd;
import com.eaio.approval.domain.rule.ApprovalRule;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalRuleMapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditLog;
import com.eaio.audit.api.AuditMode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.ProcessApi;
import com.eaio.workflow.api.dto.ProcessDefinitionDTO;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalRuleService {

    private static final String CATEGORY_APPROVAL = "APPROVAL";
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final int DEFAULT_PRIORITY = 100;

    private final ApprovalRuleMapper ruleMapper;
    private final OrgApi orgApi;
    private final ProcessApi processApi;
    private final TenantCtxProvider tenantCtxProvider;
    private final IdGenerator idGenerator;

    public ApprovalRuleService(ApprovalRuleMapper ruleMapper, OrgApi orgApi, ProcessApi processApi,
            TenantCtxProvider tenantCtxProvider, IdGenerator idGenerator) {
        this.ruleMapper = ruleMapper;
        this.orgApi = orgApi;
        this.processApi = processApi;
        this.tenantCtxProvider = tenantCtxProvider;
        this.idGenerator = idGenerator;
    }

    @Transactional(readOnly = true)
    public PageResult<ApprovalRuleDTO> getRulePage(ApprovalRuleQuery query) {
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 200);
        LambdaQueryWrapper<ApprovalRule> wrapper = new LambdaQueryWrapper<>();
        if (query != null) {
            if (query.bizType() != null && !query.bizType().isBlank()) {
                wrapper.eq(ApprovalRule::getBizType, query.bizType().trim());
            }
            if (query.keyword() != null && !query.keyword().isBlank()) {
                String keyword = query.keyword().trim();
                wrapper.and(w -> w.like(ApprovalRule::getRuleCode, keyword)
                        .or().like(ApprovalRule::getName, keyword));
            }
            if (query.enabled() != null) {
                wrapper.eq(ApprovalRule::getEnabled, query.enabled());
            }
            if (query.orgId() != null) {
                wrapper.eq(ApprovalRule::getOrgId, query.orgId());
            }
        }
        wrapper.orderByAsc(ApprovalRule::getPriority).orderByAsc(ApprovalRule::getId);
        Page<ApprovalRule> page = ruleMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<ApprovalRuleDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.CONFIG, mode = AuditMode.STRONG,
            objectType = "approval_rule",
            objectId = "#cmd.id() != null ? #cmd.id() : #cmd.ruleCode()",
            summary = "'保存审批规则 ' + #cmd.ruleCode()")
    public ApprovalRuleDTO saveRule(ApprovalRuleSaveCmd cmd) {
        if (cmd == null) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_INVALID, "规则参数不能为空");
        }
        String ruleCode = requireText(cmd.ruleCode(), "ruleCode");
        String name = requireText(cmd.name(), "name");
        String bizType = requireText(cmd.bizType(), "bizType");
        String targetDefKey = requireText(cmd.targetDefKey(), "targetDefKey");
        if (cmd.orgId() == null || cmd.orgId() < 0) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_ORG_INVALID, "规则组织非法: " + cmd.orgId());
        }
        validateEffectiveWindow(cmd.effectiveFrom(), cmd.effectiveTo());
        ConditionEvaluator.validate(cmd.conditionJson());
        validateOrg(cmd.orgId());
        validateTargetDefinition(targetDefKey);
        Long duplicate = ruleMapper.selectCount(new LambdaQueryWrapper<ApprovalRule>()
                .eq(ApprovalRule::getRuleCode, ruleCode)
                .ne(cmd.id() != null, ApprovalRule::getId, cmd.id()));
        if (duplicate != null && duplicate > 0) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_CODE_DUPLICATED, "规则编码已存在: " + ruleCode);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        ApprovalRule rule;
        if (cmd.id() == null) {
            rule = new ApprovalRule();
            rule.setId(idGenerator.nextId());
            rule.setCreatedAt(now);
            rule.setCreatedBy(ctx.userId());
            rule.setVersion(1);
            rule.setDeleted(false);
        } else {
            rule = ruleMapper.selectById(cmd.id());
            if (rule == null) {
                throw new BusinessException(ApprovalErrorCode.APR_RULE_NOT_FOUND, "审批规则不存在: " + cmd.id());
            }
        }
        rule.setRuleCode(ruleCode);
        rule.setName(name);
        rule.setBizType(bizType);
        rule.setOrgId(cmd.orgId());
        rule.setPriority(cmd.priority() == null ? DEFAULT_PRIORITY : cmd.priority());
        rule.setConditionJson(cmd.conditionJson() == null || cmd.conditionJson().isEmpty()
                ? "{}" : JsonUtils.toJson(cmd.conditionJson()));
        rule.setTargetDefKey(targetDefKey);
        rule.setEnabled(cmd.enabled() == null ? true : cmd.enabled());
        rule.setDescription(cmd.description());
        rule.setEffectiveFrom(cmd.effectiveFrom());
        rule.setEffectiveTo(cmd.effectiveTo());
        rule.setUpdatedAt(now);
        rule.setUpdatedBy(ctx.userId());
        if (cmd.id() == null) {
            ruleMapper.insert(rule);
        } else if (ruleMapper.updateById(rule) != 1) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_NOT_FOUND, "规则已被并发修改: " + cmd.id());
        }
        return toDto(rule);
    }

    @Transactional(rollbackFor = Exception.class)
    @AuditLog(module = "approval", action = AuditAction.DELETE, mode = AuditMode.STRONG,
            objectType = "approval_rule", objectId = "#ruleId", summary = "'删除审批规则 ' + #ruleId")
    public void deleteRule(long ruleId) {
        ApprovalRule rule = ruleMapper.selectById(ruleId);
        if (rule == null) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_NOT_FOUND, "审批规则不存在: " + ruleId);
        }
        TenantContext ctx = tenantCtxProvider.require();
        rule.setUpdatedAt(Instant.now());
        rule.setUpdatedBy(ctx.userId());
        if (ruleMapper.updateById(rule) != 1) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_NOT_FOUND, "规则已被并发修改: " + ruleId);
        }
        ruleMapper.deleteById(ruleId);
    }

    private void validateEffectiveWindow(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_INVALID, "生效时间范围非法: from 晚于 to");
        }
    }

    private void validateOrg(Long orgId) {
        if (orgId == 0L) {
            return;
        }
        Optional<OrgNodeDTO> node = orgApi.get(orgId);
        if (node.isEmpty()) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_ORG_INVALID, "规则组织不存在: " + orgId);
        }
        TenantContext ctx = tenantCtxProvider.require();
        if (ctx.superAdmin()) {
            return;
        }
        boolean visible = ctx.orgId() != null && (ctx.orgId().equals(orgId)
                || orgApi.subtreeIds(ctx.orgId()).contains(orgId));
        if (!visible) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_ORG_INVALID, "规则组织不可见: " + orgId);
        }
    }

    private void validateTargetDefinition(String defKey) {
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
    }

    private ApprovalRuleDTO toDto(ApprovalRule rule) {
        Map<String, Object> condition;
        try {
            condition = rule.getConditionJson() == null || rule.getConditionJson().isBlank()
                    ? Map.of() : JsonUtils.toMap(rule.getConditionJson());
        } catch (RuntimeException ex) {
            condition = Map.of();
        }
        return new ApprovalRuleDTO(rule.getId(), rule.getRuleCode(), rule.getName(), rule.getBizType(),
                rule.getOrgId(), rule.getPriority(), condition, rule.getTargetDefKey(), rule.getEnabled(),
                rule.getDescription(), rule.getEffectiveFrom(), rule.getEffectiveTo(), rule.getVersion());
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_INVALID, "规则字段不能为空: " + field);
        }
        return value.trim();
    }
}
