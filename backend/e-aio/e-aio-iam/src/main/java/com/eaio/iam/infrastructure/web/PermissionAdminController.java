package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.dto.MenuNodeDTO;
import com.eaio.iam.api.dto.PermissionDTO;
import com.eaio.iam.api.dto.PermissionQuery;
import com.eaio.iam.api.dto.PermissionSaveCmd;
import com.eaio.iam.api.dto.SimpleIdCmd;
import com.eaio.iam.application.rbac.PermissionAdminServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/iam/permission")
@ConditionalOnProperty(name = "spring.datasource.url")
public class PermissionAdminController {

    private final PermissionAdminServiceImpl permissionAdminService;

    public PermissionAdminController(PermissionAdminServiceImpl permissionAdminService) {
        this.permissionAdminService = permissionAdminService;
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('iam:permission:list')")
    public PermissionDTO get(@Valid @RequestBody SimpleIdCmd cmd) {
        return permissionAdminService.get(cmd.id());
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:permission:list')")
    public PageResult<PermissionDTO> getPage(@RequestBody(required = false) PermissionQuery query) {
        return permissionAdminService.getPage(query);
    }

    @PostMapping("/Tree")
    @PreAuthorize("hasAuthority('iam:permission:list')")
    public List<MenuNodeDTO> tree() {
        return permissionAdminService.tree();
    }

    @PostMapping("/Add")
    @PreAuthorize("hasAuthority('iam:permission:add')")
    public long add(@RequestBody PermissionSaveCmd cmd) {
        return permissionAdminService.add(cmd);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('iam:permission:up')")
    public void up(@RequestBody PermissionSaveCmd cmd) {
        permissionAdminService.up(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('iam:permission:del')")
    public void del(@Valid @RequestBody SimpleIdCmd cmd) {
        permissionAdminService.del(cmd.id());
    }
}
