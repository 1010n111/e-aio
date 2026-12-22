package com.eaio.approval.application.action;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.stream.LongStream;

import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.approval.api.dto.ApprovalActionCmd;
import com.eaio.approval.api.dto.ApprovalTransferCmd;
import com.eaio.approval.application.ApprovalAccessChecker;
import com.eaio.approval.application.record.ApprovalRecordService;
import com.eaio.approval.domain.record.ApprovalRecord;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.platform.api.FileApi;
import com.eaio.platform.api.dto.FileDTO;
import com.eaio.workflow.api.ProcessApi;
import com.eaio.workflow.api.TaskApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.TaskAction;
import com.eaio.workflow.api.dto.TaskCompleteCmd;
import com.eaio.workflow.api.dto.TaskCompleteResult;
import com.eaio.workflow.api.dto.TaskDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.ObjectProvider;

class ApprovalActionServiceTest {

    private final ApprovalAccessChecker accessChecker = mock(ApprovalAccessChecker.class);
    private final ApprovalRecordService recordService = mock(ApprovalRecordService.class);
    private final ApprovalActionMapper actionMapper = Mappers.getMapper(ApprovalActionMapper.class);
    private final TaskApi taskApi = mock(TaskApi.class);
    private final ProcessApi processApi = mock(ProcessApi.class);
    private final FileApi fileApi = mock(FileApi.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<FileApi> fileApiProvider = mock(ObjectProvider.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    private final ApprovalActionService service = new ApprovalActionService(accessChecker, recordService,
            actionMapper, taskApi, processApi, fileApiProvider, tenantCtxProvider);

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(7L, "u", 2L, "/1/2/", false, "s", 1));
        when(fileApiProvider.getIfAvailable()).thenReturn(fileApi);
    }

    @Test
    @DisplayName("驳回缺少意见时拒绝，且不写记录不调流程")
    void rejectRequiresComment() {
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));

        assertThatThrownBy(() -> service.reject(new ApprovalActionCmd(10L, "   ", null, null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_COMMENT_REQUIRED.getCode());
        verify(recordService, never()).append(any());
        verify(taskApi, never()).complete(any());
    }

    @Test
    @DisplayName("非当前办理人不能执行审批动作")
    void nonAssigneeCannotApprove() {
        stubTaskAndInstance(task(10L, 9L, "PENDING"), instance(100L, "RUNNING", 8L));

        assertThatThrownBy(() -> service.approve(new ApprovalActionCmd(10L, "同意", null, null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED.getCode());
        verify(recordService, never()).append(any());
    }

    @Test
    @DisplayName("审批附件超过 20 个时拒绝")
    void rejectsTooManyAttachments() {
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));
        List<Long> ids = LongStream.rangeClosed(1, 21).boxed().toList();

        assertThatThrownBy(() -> service.approve(new ApprovalActionCmd(10L, "同意", ids, null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ATTACHMENT_INVALID.getCode());
        verify(recordService, never()).append(any());
    }

    @Test
    @DisplayName("工作流状态冲突映射为审批动作不允许，记录写入与流程调用在同一事务边界内抛出")
    void mapsWorkflowConflict() {
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));
        when(taskApi.complete(any())).thenThrow(
                new BusinessException(WorkflowErrorCode.WF_TASK_STATE_CONFLICT, "已处理"));

        assertThatThrownBy(() -> service.approve(new ApprovalActionCmd(10L, " 同意 ", null, null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED.getCode());
    }

    @Test
    @DisplayName("同意成功时记录动作、去空格意见并返回流程结果")
    void approveRecordsAndCompletes() {
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));
        when(taskApi.complete(any())).thenReturn(new TaskCompleteResult(100L, 10L, true, "COMPLETED", "APPROVED"));

        var result = service.approve(new ApprovalActionCmd(10L, " 同意 ", null, null, null, 0));

        ArgumentCaptor<ApprovalRecord> recordCaptor = ArgumentCaptor.forClass(ApprovalRecord.class);
        verify(recordService).append(recordCaptor.capture());
        assertThat(recordCaptor.getValue().getAction()).isEqualTo("APPROVE");
        assertThat(recordCaptor.getValue().getComment()).isEqualTo("同意");
        assertThat(recordCaptor.getValue().getInstanceId()).isEqualTo(100L);

        ArgumentCaptor<TaskCompleteCmd> cmdCaptor = ArgumentCaptor.forClass(TaskCompleteCmd.class);
        verify(taskApi).complete(cmdCaptor.capture());
        assertThat(cmdCaptor.getValue().action()).isEqualTo(TaskAction.APPROVE);
        assertThat(cmdCaptor.getValue().comment()).isEqualTo("同意");

        assertThat(result.taskId()).isEqualTo(10L);
        assertThat(result.instanceEnded()).isTrue();
        assertThat(result.result()).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("转办目标不能是自己，撤回只允许发起人和运行中未完成实例")
    void guardsTransferAndWithdraw() {
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));

        assertThatThrownBy(() -> service.transfer(new ApprovalTransferCmd(10L, 7L, null, 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED.getCode());

        when(processApi.get(100L)).thenReturn(instance(100L, "RUNNING", 8L));
        assertThatThrownBy(() -> service.withdraw(100L, null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED.getCode());

        when(processApi.get(101L)).thenReturn(instance(101L, "RUNNING", 7L));
        when(taskApi.getByInstance(101L)).thenReturn(List.of(
                new TaskDTO(20L, 101L, "n1", "节点1", 7L, 2L, "COMPLETED", "APPROVE", null, null, 1,
                        "def", 1, "expense", "b1", "标题", null, null, "APPROVAL", 7L, 2L, null)));
        assertThatThrownBy(() -> service.withdraw(101L, null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ACTION_NOT_ALLOWED.getCode());
    }

    @Test
    @DisplayName("非本人上传或不存在附件拒绝")
    void rejectsUnownedOrMissingAttachment() {
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));
        when(fileApi.getMeta(501L)).thenReturn(file(501L, 99L));
        when(fileApi.getMeta(502L)).thenReturn(null);

        assertThatThrownBy(() -> service.approve(new ApprovalActionCmd(10L, "同意",
                List.of(501L), null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("附件非本人上传")
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ATTACHMENT_INVALID.getCode());
        assertThatThrownBy(() -> service.approve(new ApprovalActionCmd(10L, "同意",
                List.of(502L), null, null, 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("附件不存在")
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_ATTACHMENT_INVALID.getCode());
        verify(recordService, never()).append(any());
        verify(taskApi, never()).complete(any());
    }

    @Test
    @DisplayName("管理员可引用他人上传附件，本人附件通过校验")
    void allowsOwnAttachmentAndAdminOverride() {
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));
        when(fileApi.getMeta(501L)).thenReturn(file(501L, 7L));
        when(taskApi.complete(any())).thenReturn(new TaskCompleteResult(100L, 10L, true, "COMPLETED", "APPROVED"));

        service.approve(new ApprovalActionCmd(10L, "同意", List.of(501L), null, null, 0));
        ArgumentCaptor<TaskCompleteCmd> ownCaptor = ArgumentCaptor.forClass(TaskCompleteCmd.class);
        verify(taskApi).complete(ownCaptor.capture());
        assertThat(ownCaptor.getValue().attachmentIds()).containsExactly(501L);

        reset(taskApi, recordService);
        stubTaskAndInstance(task(10L, 7L, "PENDING"), instance(100L, "RUNNING", 8L));
        when(fileApi.getMeta(502L)).thenReturn(file(502L, 99L));
        when(accessChecker.hasTaskAllAuthority()).thenReturn(true);
        when(taskApi.complete(any())).thenReturn(new TaskCompleteResult(100L, 10L, true, "COMPLETED", "APPROVED"));
        service.approve(new ApprovalActionCmd(10L, "同意", List.of(502L), null, null, 0));
        ArgumentCaptor<TaskCompleteCmd> adminCaptor = ArgumentCaptor.forClass(TaskCompleteCmd.class);
        verify(taskApi).complete(adminCaptor.capture());
        assertThat(adminCaptor.getValue().attachmentIds()).containsExactly(502L);
    }

    private static FileDTO file(long id, Long uploaderId) {
        return new FileDTO(id, "a.pdf", "pdf", "application/pdf", 10L, "sha", "LOCAL", uploaderId, 2L,
                "UPLOAD", java.time.Instant.parse("2026-12-22T04:00:00Z"), 1, null);
    }

    private void stubTaskAndInstance(TaskDTO task, ProcessInstanceDTO instance) {
        when(taskApi.get(task.id())).thenReturn(task);
        when(processApi.get(instance.id())).thenReturn(instance);
    }

    private static TaskDTO task(long taskId, long assigneeId, String status) {
        return new TaskDTO(taskId, 100L, "n1", "节点1", assigneeId, 2L, status, null, null, null, 0,
                "def", 1, "expense", "b1", "标题", null, null, "APPROVAL", 8L, 2L, null);
    }

    private static ProcessInstanceDTO instance(long instanceId, String status, long initiatorId) {
        return new ProcessInstanceDTO(instanceId, "def", 1, "expense", "b1", "标题", null, null, "APPROVAL",
                initiatorId, 2L, status, null, null, null, null, null, 0);
    }
}
