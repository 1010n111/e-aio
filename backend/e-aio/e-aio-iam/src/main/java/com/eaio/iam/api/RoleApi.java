package com.eaio.iam.api;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.RoleAssignCmd;
import com.eaio.iam.api.dto.RoleDTO;
import com.eaio.iam.api.dto.RoleQuery;
import com.eaio.iam.api.dto.RoleSaveCmd;

import java.util.List;
import java.util.Optional;

public interface RoleApi {
    Optional<RoleDTO> get(long roleId);
    PageResult<RoleDTO> getPage(RoleQuery query);
    long add(RoleSaveCmd cmd);
    void up(RoleSaveCmd cmd);
    void del(long roleId);
    void assignPermissions(long roleId, List<Long> permissionIds);
    void assignUsers(RoleAssignCmd cmd);
    List<RoleDTO> inheritedRoles(long roleId);
}
