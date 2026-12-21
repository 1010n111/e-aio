package com.eaio.iam.api;

import com.eaio.iam.api.dto.DataScopeDTO;
import com.eaio.iam.api.dto.FieldPermissionDTO;
import com.eaio.iam.api.dto.MenuNodeDTO;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public interface PermissionApi {
    boolean check(long userId, String permissionCode);
    boolean checkAll(long userId, Collection<String> codes);
    List<String> listPermissions(long userId);
    List<MenuNodeDTO> menuTree(long userId);
    DataScopeDTO resolveDataScope(long userId, String resourceCode, Long orgId);
    Map<String, FieldPermissionDTO> filterFields(long userId, String resourceCode, Collection<String> fields);
}
