package com.eaio.platform.api;

import com.eaio.common.api.PageResult;
import com.eaio.platform.api.dto.ExcelExportCmd;
import com.eaio.platform.api.dto.ExcelImportCmd;
import com.eaio.platform.api.dto.ExcelRowError;
import com.eaio.platform.api.dto.ExcelTaskDTO;
import com.eaio.platform.api.dto.ExcelTaskErrorDTO;
import com.eaio.platform.api.dto.ExcelTaskErrorQuery;
import com.eaio.platform.api.dto.TaskProgress;
import java.util.List;
import org.springframework.core.io.Resource;

public interface ExcelApi {

    String export(ExcelExportCmd cmd);

    String importData(ExcelImportCmd cmd);

    ExcelTaskDTO getTask(String taskId);

    Resource downloadResult(String taskId);

    List<ExcelRowError> getErrors(String taskId, int limit);

    void cancel(String taskId);

    default String submitImport(ExcelImportCmd cmd) {
        return importData(cmd);
    }

    default String submitExport(ExcelExportCmd cmd) {
        return export(cmd);
    }

    default TaskProgress progress(String taskId) {
        throw new UnsupportedOperationException("请使用 getTask(taskId) 查询 Excel 任务");
    }

    default PageResult<ExcelTaskErrorDTO> errors(ExcelTaskErrorQuery query) {
        throw new UnsupportedOperationException("请使用 getErrors(taskId, limit) 查询 Excel 错误");
    }
}
