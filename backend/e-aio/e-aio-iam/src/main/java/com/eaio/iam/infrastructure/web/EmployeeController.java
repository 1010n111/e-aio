package com.eaio.iam.infrastructure.web;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.EmployeeApi;
import com.eaio.iam.api.dto.EmployeeDTO;
import com.eaio.iam.api.dto.EmployeeSaveCmd;
import com.eaio.iam.api.dto.SimpleIdCmd;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


@RestController
@RequestMapping("/iam/employee")
@ConditionalOnProperty(name = "spring.datasource.url")
public class EmployeeController {

    private final EmployeeApi employeeApi;

    public EmployeeController(EmployeeApi employeeApi) {
        this.employeeApi = employeeApi;
    }

    @PostMapping("/GetByUserId")
    @PreAuthorize("hasAuthority('iam:employee:list')")
    public EmployeeDTO getByUserId(@Valid @RequestBody SimpleIdCmd cmd) {
        return employeeApi.getByUserId(cmd.id()).orElse(null);
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('iam:employee:list')")
    public PageResult<EmployeeDTO> getPage(@RequestBody(required = false) com.eaio.iam.api.dto.EmployeeQuery query) {
        return employeeApi.getPage(query);
    }

    @PostMapping("/Up")
    @PreAuthorize("hasAuthority('iam:employee:up')")
    public void up(@Valid @RequestBody EmployeeSaveCmd cmd) {
        employeeApi.up(cmd);
    }
}
