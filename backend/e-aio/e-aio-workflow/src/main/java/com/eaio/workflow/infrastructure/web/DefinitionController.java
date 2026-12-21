package com.eaio.workflow.infrastructure.web;

import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.DefinitionDiffDTO;
import com.eaio.workflow.api.dto.DefinitionDiffQuery;
import com.eaio.workflow.api.dto.DefinitionIdCmd;
import com.eaio.workflow.api.dto.DefinitionKeyCmd;
import com.eaio.workflow.api.dto.DefinitionQuery;
import com.eaio.workflow.api.dto.DefinitionSaveCmd;
import com.eaio.workflow.api.dto.DefinitionStateCmd;
import com.eaio.workflow.api.dto.ProcessDefinitionDTO;
import com.eaio.workflow.application.definition.DefinitionAppService;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 流程定义 REST 入口（P1-6 册 5.1.1）。
 */
@RestController
@RequestMapping("/workflow/definition")
@ConditionalOnProperty(name = "spring.datasource.url")
public class DefinitionController {

    private final DefinitionAppService service;

    public DefinitionController(DefinitionAppService service) {
        this.service = service;
    }

    @PostMapping("/GetPage")
    @PreAuthorize("hasAuthority('workflow:definition:list')")
    public PageResult<ProcessDefinitionDTO> getPage(@RequestBody(required = false) DefinitionQuery query) {
        return service.page(query);
    }

    @PostMapping("/Get")
    @PreAuthorize("hasAuthority('workflow:definition:query')")
    public ProcessDefinitionDTO get(@Valid @RequestBody DefinitionIdCmd cmd) {
        return service.get(cmd);
    }

    @PostMapping("/Save")
    @PreAuthorize("hasAuthority('workflow:definition:save')")
    public ProcessDefinitionDTO save(@Valid @RequestBody DefinitionSaveCmd cmd) {
        return service.save(cmd);
    }

    @PostMapping("/Copy")
    @PreAuthorize("hasAuthority('workflow:definition:save')")
    public ProcessDefinitionDTO copy(@Valid @RequestBody DefinitionIdCmd cmd) {
        return service.copy(cmd);
    }

    @PostMapping("/Publish")
    @PreAuthorize("hasAuthority('workflow:definition:publish')")
    public ProcessDefinitionDTO publish(@Valid @RequestBody DefinitionIdCmd cmd) {
        return service.publish(cmd);
    }

    @PostMapping("/State")
    @PreAuthorize("hasAuthority('workflow:definition:state')")
    public ProcessDefinitionDTO state(@Valid @RequestBody DefinitionStateCmd cmd) {
        return switch (cmd.action()) {
            case "SUSPEND" -> service.suspend(cmd);
            case "RESUME" -> service.resume(cmd);
            case "ARCHIVE" -> service.archive(cmd);
            default -> throw new BusinessException(WorkflowErrorCode.WF_DEFINITION_STATUS_INVALID,
                    "不支持的状态动作: " + cmd.action());
        };
    }

    @PostMapping("/Del")
    @PreAuthorize("hasAuthority('workflow:definition:del')")
    public void del(@Valid @RequestBody DefinitionIdCmd cmd) {
        service.delete(cmd);
    }

    @PostMapping("/GetVersions")
    @PreAuthorize("hasAuthority('workflow:definition:list')")
    public List<ProcessDefinitionDTO> getVersions(@Valid @RequestBody DefinitionKeyCmd cmd) {
        return service.getVersions(cmd);
    }

    @PostMapping("/Diff")
    @PreAuthorize("hasAuthority('workflow:definition:query')")
    public DefinitionDiffDTO diff(@Valid @RequestBody DefinitionDiffQuery query) {
        return service.diff(query);
    }
}
