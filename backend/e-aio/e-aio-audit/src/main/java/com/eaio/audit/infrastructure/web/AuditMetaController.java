package com.eaio.audit.infrastructure.web;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSnapshotProvider;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditMetaDTO;
import com.eaio.audit.api.dto.TaskProgressQueryCmd;
import com.eaio.platform.api.ExcelApi;
import com.eaio.platform.api.dto.ExcelTaskDTO;
import com.eaio.platform.api.dto.TaskProgress;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/audit/meta")
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditMetaController {
    private final List<AuditSnapshotProvider> providers;
    private final ExcelApi excelApi;

    public AuditMetaController(List<AuditSnapshotProvider> providers, ExcelApi excelApi) {
        this.providers = providers == null ? List.of() : providers;
        this.excelApi = excelApi;
    }

    @PostMapping("/Actions")
    public List<AuditMetaDTO> actions() {
        return List.of(new AuditMetaDTO("ACTION", Arrays.stream(AuditAction.values()).map(Enum::name).toList()));
    }

    @PostMapping("/ObjectTypes")
    public List<AuditMetaDTO> objectTypes() {
        List<String> values = providers.stream().map(AuditSnapshotProvider::objectType)
                .filter(Objects::nonNull).distinct().sorted().toList();
        return List.of(new AuditMetaDTO("OBJECT_TYPE", values));
    }

    @PostMapping("/Results")
    public List<AuditMetaDTO> results() {
        return List.of(new AuditMetaDTO("RESULT", Arrays.stream(AuditResult.values()).map(Enum::name).toList()),
                new AuditMetaDTO("SOURCE", Arrays.stream(AuditSource.values()).map(Enum::name).toList()));
    }

    @PostMapping("/TaskProgress")
    public TaskProgress taskProgress(@RequestBody TaskProgressQueryCmd cmd) {
        ExcelTaskDTO task = excelApi.getTask(cmd.taskId());
        if (task == null) {
            return new TaskProgress(cmd.taskId(), "NONE", 0, 0, 0, 0, false, null, null, null, "任务不存在");
        }
        return new TaskProgress(task.taskId(), task.status(), task.progressPercent(), task.totalRows(),
                task.successRows(), task.failRows(), task.deduplicated(), task.resultFileId(),
                task.errorFileId(), task.finishTime(), task.errorMessage());
    }
}
