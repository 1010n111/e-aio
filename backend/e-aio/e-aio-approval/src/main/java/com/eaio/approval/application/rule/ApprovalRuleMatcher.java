package com.eaio.approval.application.rule;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.approval.domain.rule.ApprovalRule;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalRuleMapper;
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.OrgApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalRuleMatcher {

    private static final Logger log = LoggerFactory.getLogger(ApprovalRuleMatcher.class);
    private static final Long GLOBAL_ORG_ID = 0L;

    private final ApprovalRuleMapper ruleMapper;
    private final OrgApi orgApi;

    public ApprovalRuleMatcher(ApprovalRuleMapper ruleMapper, OrgApi orgApi) {
        this.ruleMapper = ruleMapper;
        this.orgApi = orgApi;
    }

    public ApprovalRule match(String bizType, Long instanceOrgId, Map<String, Object> variables) {
        if (bizType == null || bizType.isBlank()) {
            return null;
        }
        List<ApprovalRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<ApprovalRule>()
                .eq(ApprovalRule::getBizType, bizType.trim())
                .eq(ApprovalRule::getEnabled, true));
        if (rules.isEmpty()) {
            return null;
        }
        Instant now = Instant.now();
        String instancePath = safePath(instanceOrgId);
        Candidate best = null;
        for (ApprovalRule rule : rules) {
            if (!effective(rule, now)) {
                continue;
            }
            int specificity = specificity(rule, instanceOrgId, instancePath);
            if (specificity == 0) {
                continue;
            }
            Map<String, Object> condition;
            try {
                condition = rule.getConditionJson() == null || rule.getConditionJson().isBlank()
                        ? Map.of() : JsonUtils.toMap(rule.getConditionJson());
            } catch (RuntimeException ex) {
                log.warn("审批规则条件 JSON 无法解析，已跳过 ruleId={}", rule.getId(), ex);
                continue;
            }
            boolean matched;
            try {
                matched = ConditionEvaluator.evaluate(condition, variables);
            } catch (RuntimeException ex) {
                log.warn("审批规则条件求值失败，已跳过 ruleId={}", rule.getId(), ex);
                continue;
            }
            if (!matched) {
                continue;
            }
            Candidate candidate = new Candidate(rule, specificity);
            if (best == null || candidate.betterThan(best)) {
                best = candidate;
            }
        }
        return best == null ? null : best.rule();
    }

    private boolean effective(ApprovalRule rule, Instant now) {
        if (rule.getEffectiveFrom() != null && now.isBefore(rule.getEffectiveFrom())) {
            return false;
        }
        return rule.getEffectiveTo() == null || !now.isAfter(rule.getEffectiveTo());
    }

    private int specificity(ApprovalRule rule, Long instanceOrgId, String instancePath) {
        Long ruleOrgId = Optional.ofNullable(rule.getOrgId()).orElse(GLOBAL_ORG_ID);
        if (GLOBAL_ORG_ID.equals(ruleOrgId)) {
            return 1;
        }
        if (instanceOrgId == null || instancePath == null) {
            return 0;
        }
        String rulePath = safePath(ruleOrgId);
        if (rulePath == null) {
            return 0;
        }
        if (instancePath.equals(rulePath)) {
            return 3;
        }
        if (instancePath.startsWith(rulePath)) {
            return 2;
        }
        return 0;
    }

    private String safePath(Long orgId) {
        if (orgId == null) {
            return null;
        }
        try {
            return orgApi.pathOf(orgId);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private record Candidate(ApprovalRule rule, int specificity) {

        boolean betterThan(Candidate other) {
            if (specificity != other.specificity) {
                return specificity > other.specificity;
            }
            int priority = rule.getPriority() == null ? 100 : rule.getPriority();
            int otherPriority = other.rule.getPriority() == null ? 100 : other.rule.getPriority();
            if (priority != otherPriority) {
                return priority < otherPriority;
            }
            long id = rule.getId() == null ? Long.MAX_VALUE : rule.getId();
            long otherId = other.rule.getId() == null ? Long.MAX_VALUE : other.rule.getId();
            return id < otherId;
        }
    }
}
