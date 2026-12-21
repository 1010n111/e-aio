package com.eaio.iam.api;

import com.eaio.iam.api.dto.RoleAssignCmd;
import com.eaio.iam.api.dto.SoDCheckResultDTO;
import com.eaio.iam.api.dto.SoDRuleDTO;

import java.util.Collection;
import java.util.List;

public interface SoDCheckApi {
    SoDCheckResultDTO check(long userId, Collection<String> permissionCodes);
    SoDCheckResultDTO checkAssign(RoleAssignCmd cmd);
    List<SoDRuleDTO> listRules();
}
