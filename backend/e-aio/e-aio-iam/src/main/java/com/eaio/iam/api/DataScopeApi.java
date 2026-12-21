package com.eaio.iam.api;

import com.eaio.iam.api.dto.DataScopeRuleDTO;
import com.eaio.iam.api.dto.DataScopeRuleSaveCmd;

import java.util.List;

public interface DataScopeApi {
    List<DataScopeRuleDTO> rules(Long roleId, Long userId);
    long save(DataScopeRuleSaveCmd cmd);
    void del(long ruleId);
}
