package com.eaio.iam.infrastructure.web;

import com.eaio.iam.api.dto.FieldPermissionDTO;
import com.eaio.iam.api.dto.FieldPermissionListQuery;
import com.eaio.iam.api.dto.FieldPermissionSaveCmd;
import com.eaio.iam.api.dto.SimpleIdCmd;
import com.eaio.iam.application.rbac.FieldPermissionServiceImpl;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/iam/field")
@ConditionalOnProperty(name = "spring.datasource.url")
public class FieldPermissionController {

    private final FieldPermissionServiceImpl fieldPermissionService;

    public FieldPermissionController(FieldPermissionServiceImpl fieldPermissionService) {
        this.fieldPermissionService = fieldPermissionService;
    }

    @PostMapping("/List")
    @PreAuthorize("hasAuthority('iam:field:list')")
    public List<FieldPermissionDTO> list(@RequestBody(required = false) FieldPermissionListQuery query) {
        return fieldPermissionService.list(query);
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAuthority('iam:field:save')")
    public void save(@RequestBody FieldPermissionSaveCmd cmd) {
        fieldPermissionService.save(cmd);
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAnyAuthority('iam:field:del', 'iam:field:save')")
    public void del(@Valid @RequestBody SimpleIdCmd cmd) {
        fieldPermissionService.del(cmd.id());
    }
}
