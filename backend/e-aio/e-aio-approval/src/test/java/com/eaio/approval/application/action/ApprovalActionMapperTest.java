package com.eaio.approval.application.action;

import static org.assertj.core.api.Assertions.assertThat;

import com.eaio.approval.api.dto.ApprovalActionResultDTO;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ApprovalActionMapperTest {

    private final ApprovalActionMapper mapper = Mappers.getMapper(ApprovalActionMapper.class);

    @Test
    @DisplayName("工作流完成结果按契约字段完整转换为审批动作结果")
    void mapsTaskCompleteResult() {
        TaskCompleteResult result = new TaskCompleteResult(100L, 10L, true, "COMPLETED", "APPROVED");

        ApprovalActionResultDTO dto = mapper.toActionResult(result);

        assertThat(dto.instanceId()).isEqualTo(100L);
        assertThat(dto.taskId()).isEqualTo(10L);
        assertThat(dto.instanceEnded()).isTrue();
        assertThat(dto.instanceStatus()).isEqualTo("COMPLETED");
        assertThat(dto.result()).isEqualTo("APPROVED");
    }
}
