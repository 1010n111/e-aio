package com.eaio.iam.infrastructure.web;

import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.dto.MenuNodeDTO;
import com.eaio.iam.api.dto.PermissionCheckAllCmd;
import com.eaio.iam.api.dto.PermissionCheckCmd;
import com.eaio.iam.application.context.TenantContextHolder;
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
public class PermissionController {

    private final PermissionApi permissionApi;

    public PermissionController(PermissionApi permissionApi) {
        this.permissionApi = permissionApi;
    }

    @PostMapping("/Check")
    @PreAuthorize("isAuthenticated()")
    public boolean check(@Valid @RequestBody PermissionCheckCmd cmd) {
        return permissionApi.check(currentUserId(), cmd.permissionCode());
    }

    @PostMapping("/CheckAll")
    @PreAuthorize("isAuthenticated()")
    public boolean checkAll(@Valid @RequestBody PermissionCheckAllCmd cmd) {
        return permissionApi.checkAll(currentUserId(), cmd.codes());
    }

    @PostMapping("/ListPermissions")
    @PreAuthorize("isAuthenticated()")
    public List<String> listPermissions() {
        return permissionApi.listPermissions(currentUserId());
    }

    @PostMapping("/MenuTree")
    @PreAuthorize("isAuthenticated()")
    public List<MenuNodeDTO> menuTree() {
        return permissionApi.menuTree(currentUserId());
    }

    private static long currentUserId() {
        return TenantContextHolder.get().userId();
    }
}
