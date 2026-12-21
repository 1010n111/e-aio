package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.RoleApi;
import com.eaio.iam.api.dto.RoleAssignCmd;
import com.eaio.iam.api.dto.RoleDTO;
import com.eaio.iam.api.dto.RolePermissionsCmd;
import com.eaio.iam.api.dto.RoleQuery;
import com.eaio.iam.api.dto.RoleSaveCmd;
import com.eaio.iam.api.dto.SimpleIdCmd;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/iam/role")
@ConditionalOnProperty(name = "spring.datasource.url")
public class RoleController {

    private final RoleApi roleApi;

    public RoleController(RoleApi roleApi) {
        this.roleApi = roleApi;
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('iam:role:list')")
    public RoleDTO get(@Valid @RequestBody SimpleIdCmd cmd) {
        return roleApi.get(cmd.id()).orElse(null);
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:role:list')")
    public PageResult<RoleDTO> getPage(@RequestBody(required = false) RoleQuery query) {
        return roleApi.getPage(query);
    }

    @PostMapping("/Add")
    @PreAuthorize("hasAuthority('iam:role:add')")
    public long add(@Valid @RequestBody RoleSaveCmd cmd) {
        return roleApi.add(cmd);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('iam:role:up')")
    public void up(@Valid @RequestBody RoleSaveCmd cmd) {
        roleApi.up(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:role:del')")
    public void del(@Valid @RequestBody SimpleIdCmd cmd) {
        roleApi.del(cmd.id());
    }

    @PostMapping("/AssignPermissions")
    @PreAuthorize("hasAuthority('iam:role:assign')")
    public void assignPermissions(@Valid @RequestBody RolePermissionsCmd cmd) {
        roleApi.assignPermissions(cmd.roleId(), cmd.permissionIds());
    }

    @PostMapping("/AssignUsers")
    @PreAuthorize("hasAuthority('iam:user:role')")
    public void assignUsers(@Valid @RequestBody RoleAssignCmd cmd) {
        roleApi.assignUsers(cmd);
    }

    @PostMapping("/InheritedRoles")
    @PreAuthorize("hasAuthority('iam:role:list')")
    public List<RoleDTO> inheritedRoles(@Valid @RequestBody SimpleIdCmd cmd) {
        return roleApi.inheritedRoles(cmd.id());
    }
}
