package com.eaio.approval.application.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.approval.domain.rule.ApprovalRule;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalRuleMapper;
import com.eaio.iam.api.OrgApi;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApprovalRuleMatcherTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), ApprovalRule.class);
    }

    private final ApprovalRuleMapper mapper = mock(ApprovalRuleMapper.class);
    private final OrgApi orgApi = mock(OrgApi.class);
    private final ApprovalRuleMatcher matcher = new ApprovalRuleMatcher(mapper, orgApi);

    @BeforeEach
    void setUpOrg() {
        when(orgApi.pathOf(10L)).thenReturn("/1/10/");
        when(orgApi.pathOf(20L)).thenReturn("/1/10/20/");
    }

    @Test
    @DisplayName("匹配按具体度优先于优先级，再按条件与生效时间过滤")
    void matchBySpecificityThenPriorityAndCondition() {
        ApprovalRule global = rule(1L, 0L, 1, "{}", null, null);
        ApprovalRule ancestor = rule(2L, 10L, 2, "{}", null, null);
        ApprovalRule sameOrgLowPriority = rule(3L, 20L, 5, "{}", null, null);
        ApprovalRule sameOrgHighPriority = rule(4L, 20L, 1, "{}", null, null);
        ApprovalRule amountCondition = rule(5L, 20L, 0,
                "{\"all\":[{\"field\":\"amount\",\"op\":\"GE\",\"value\":1000}]}", null, null);
        ApprovalRule future = rule(6L, 20L, 6, "{}", Instant.now().plusSeconds(3600), null);
        ApprovalRule expired = rule(7L, 20L, 7, "{}", null, Instant.now().minusSeconds(3600));
        when(mapper.selectList(any())).thenReturn(List.of(global, ancestor, sameOrgLowPriority,
                sameOrgHighPriority, amountCondition, future, expired));

        ApprovalRule small = matcher.match("expense", 20L, Map.of("amount", 500));
        ApprovalRule large = matcher.match("expense", 20L, Map.of("amount", 1500));
        ApprovalRule orphan = matcher.match("expense", 99L, Map.of("amount", 500));

        assertThat(small.getId()).isEqualTo(4L);
        assertThat(large.getId()).isEqualTo(5L);
        assertThat(orphan.getId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("全部规则停用或不在生效期时无匹配")
    void noRuleWhenNoneEffective() {
        ApprovalRule future = rule(8L, 20L, 8, "{}", Instant.now().plusSeconds(3600), null);
        ApprovalRule expired = rule(9L, 20L, 9, "{}", null, Instant.now().minusSeconds(3600));
        when(mapper.selectList(any())).thenReturn(List.of(future, expired));

        assertThat(matcher.match("expense", 20L, Map.of())).isNull();
        assertThat(matcher.match(" ", 20L, Map.of())).isNull();
    }

    private static ApprovalRule rule(long id, long orgId, int priority, String condition,
                                     Instant from, Instant to) {
        ApprovalRule rule = new ApprovalRule();
        rule.setId(id);
        rule.setRuleCode("r" + id);
        rule.setName("规则" + id);
        rule.setBizType("expense");
        rule.setOrgId(orgId);
        rule.setPriority(priority);
        rule.setConditionJson(condition);
        rule.setTargetDefKey("expense_approval");
        rule.setEnabled(true);
        rule.setEffectiveFrom(from);
        rule.setEffectiveTo(to);
        return rule;
    }
}
