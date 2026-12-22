package com.eaio.approval.application.center;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.eaio.approval.api.dto.ApprovalInstanceDTO;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.approval.api.dto.ApprovalTimelineItem;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.TaskDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ApprovalDtoMapperTest {

    private final ApprovalDtoMapper mapper = Mappers.getMapper(ApprovalDtoMapper.class);

    @Test
    @DisplayName("任务与实例的跨模块 DTO 按契约字段完整转换")
    void mapsTaskAndInstance() {
        Instant due = Instant.parse("2026-12-22T08:00:00Z");
        Instant completed = Instant.parse("2026-12-22T09:00:00Z");
        Map<String, Object> summary = Map.of("amount", 100);
        TaskDTO task = new TaskDTO(55L, 100L, "n1", "节点1", 7L, 2L, "COMPLETED", "APPROVE", due, completed,
                3, "leave", 2, "expense", "b1", "标题", summary, "/biz/1", "APPROVAL", 8L, 9L,
                Instant.parse("2026-12-22T07:00:00Z"));

        ApprovalTaskDTO taskDto = mapper.toTaskDto(task);

        assertThat(taskDto.taskId()).isEqualTo(55L);
        assertThat(taskDto.instanceId()).isEqualTo(100L);
        assertThat(taskDto.nodeKey()).isEqualTo("n1");
        assertThat(taskDto.nodeName()).isEqualTo("节点1");
        assertThat(taskDto.status()).isEqualTo("COMPLETED");
        assertThat(taskDto.action()).isEqualTo("APPROVE");
        assertThat(taskDto.dueAt()).isEqualTo(due);
        assertThat(taskDto.completedAt()).isEqualTo(completed);
        assertThat(taskDto.bizType()).isEqualTo("expense");
        assertThat(taskDto.bizId()).isEqualTo("b1");
        assertThat(taskDto.title()).isEqualTo("标题");
        assertThat(taskDto.summary()).isEqualTo(summary);
        assertThat(taskDto.bizUrl()).isEqualTo("/biz/1");
        assertThat(taskDto.initiatorId()).isEqualTo(8L);
        assertThat(taskDto.orgId()).isEqualTo(9L);
        assertThat(taskDto.source()).isEqualTo("APPROVAL");

        ProcessInstanceDTO instance = new ProcessInstanceDTO(100L, "leave", 2, "expense", "b1", "标题",
                summary, "/biz/1", "APPROVAL", 8L, 9L, "COMPLETED", "APPROVED", "n1", "节点1",
                Instant.parse("2026-12-22T07:00:00Z"), Instant.parse("2026-12-22T09:00:00Z"), 4);

        ApprovalInstanceDTO instanceDto = mapper.toInstanceDto(instance);

        assertThat(instanceDto.instanceId()).isEqualTo(100L);
        assertThat(instanceDto.bizType()).isEqualTo("expense");
        assertThat(instanceDto.bizId()).isEqualTo("b1");
        assertThat(instanceDto.title()).isEqualTo("标题");
        assertThat(instanceDto.orgId()).isEqualTo(9L);
        assertThat(instanceDto.initiatorId()).isEqualTo(8L);
        assertThat(instanceDto.status()).isEqualTo("COMPLETED");
        assertThat(instanceDto.result()).isEqualTo("APPROVED");
        assertThat(instanceDto.currentNodeName()).isEqualTo("节点1");
        assertThat(instanceDto.startedAt()).isEqualTo(instance.startedAt());
        assertThat(instanceDto.endedAt()).isEqualTo(instance.endedAt());
    }

    @Test
    @DisplayName("时间线条目合并序号、办理人姓名并转换字段")
    void mapsTimelineItem() {
        Instant occurredAt = Instant.parse("2026-12-22T09:00:00Z");
        List<Long> attachments = List.of(11L, 12L);
        Map<String, Object> formSnapshot = Map.of("amount", 100);
        ApprovalCenterService.RawItem raw = new ApprovalCenterService.RawItem(9L, "n1", "节点1", "APPROVE",
                7L, "同意", attachments, formSnapshot, occurredAt, "APPROVAL_RECORD");

        ApprovalTimelineItem item = mapper.toTimelineItem(2, raw, "张三");

        assertThat(item.seq()).isEqualTo(2);
        assertThat(item.nodeKey()).isEqualTo("n1");
        assertThat(item.nodeName()).isEqualTo("节点1");
        assertThat(item.action()).isEqualTo("APPROVE");
        assertThat(item.operatorId()).isEqualTo(7L);
        assertThat(item.operatorName()).isEqualTo("张三");
        assertThat(item.comment()).isEqualTo("同意");
        assertThat(item.attachmentIds()).containsExactly(11L, 12L);
        assertThat(item.formSnapshot()).isEqualTo(formSnapshot);
        assertThat(item.occurredAt()).isEqualTo(occurredAt);
        assertThat(item.origin()).isEqualTo("APPROVAL_RECORD");
    }
}
