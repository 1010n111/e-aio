package com.eaio.iam.application.rbac;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.IamErrorCode;
import com.eaio.iam.api.dto.DataScopeRuleDTO;
import com.eaio.iam.api.dto.DataScopeRuleSaveCmd;
import com.eaio.iam.infrastructure.persistence.entity.DataScopeRule;
import com.eaio.iam.infrastructure.persistence.mapper.DataScopeRuleMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DataScopeServiceImplTest {

    @Test
    void rulesMapsCustomOrgIdsAndEffect() {
        DataScopeRuleMapper mapper = mock(DataScopeRuleMapper.class);
        DataScopeRule rule = new DataScopeRule();
        rule.setId(9L);
        rule.setSubjectType("ROLE");
        rule.setSubjectId(3L);
        rule.setResourceCode("crm.customer");
        rule.setScopeType("CUSTOM");
        rule.setCustomOrgIds("10,20");
        rule.setEffect("ALLOW");
        rule.setPriority(5);
        when(mapper.selectList(any())).thenReturn(List.of(rule));

        List<DataScopeRuleDTO> result = new DataScopeServiceImpl(mapper, new IdGenerator(1)).rules(3L, null);

        assertEquals(1, result.size());
        assertEquals(List.of(10L, 20L), result.get(0).customOrgIds());
        assertEquals("CUSTOM", result.get(0).scopeType());
        assertEquals(5, result.get(0).priority());
    }

    @Test
    void saveRejectsUnknownScopeType() {
        DataScopeRuleMapper mapper = mock(DataScopeRuleMapper.class);
        DataScopeServiceImpl service = new DataScopeServiceImpl(mapper, new IdGenerator(1));
        BusinessException ex = assertThrows(BusinessException.class, () -> service.save(
                new DataScopeRuleSaveCmd(null, "ROLE", 1L, "crm.customer", "UNKNOWN",
                        List.of(), "ALLOW", 0, null, null)));
        assertEquals(IamErrorCode.AUTHZ_CONFIG_INVALID.getCode(), ex.getCode());
    }

    @Test
    void saveCreatesRuleWithJoinedCustomOrgs() {
        DataScopeRuleMapper mapper = mock(DataScopeRuleMapper.class);
        DataScopeServiceImpl service = new DataScopeServiceImpl(mapper, new IdGenerator(1));

        long id = service.save(new DataScopeRuleSaveCmd(null, null, 7L, "crm.customer", "CUSTOM",
                List.of(1L, 2L), null, 3, null, null));

        assertTrue(id > 0);
        ArgumentCaptor<DataScopeRule> captor = ArgumentCaptor.forClass(DataScopeRule.class);
        verify(mapper).insert(captor.capture());
        assertEquals("ROLE", captor.getValue().getSubjectType());
        assertEquals("1,2", captor.getValue().getCustomOrgIds());
        assertEquals("ALLOW", captor.getValue().getEffect());
        assertEquals(false, captor.getValue().getDeleted());
    }

    @Test
    void delRejectsMissingRule() {
        DataScopeRuleMapper mapper = mock(DataScopeRuleMapper.class);
        when(mapper.selectById(404L)).thenReturn(null);
        DataScopeServiceImpl service = new DataScopeServiceImpl(mapper, new IdGenerator(1));
        BusinessException ex = assertThrows(BusinessException.class, () -> service.del(404L));
        assertEquals(IamErrorCode.DATA_SCOPE_RULE_NOT_FOUND.getCode(), ex.getCode());
    }
}
