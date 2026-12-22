package com.eaio.approval.application.center;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.approval.application.ApprovalAccessChecker;
import com.eaio.approval.application.record.ApprovalRecordService;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.FormApi;
import com.eaio.workflow.api.ProcessApi;
import com.eaio.workflow.api.TaskApi;
import com.eaio.workflow.api.WorkflowErrorCode;
import com.eaio.workflow.api.dto.ProcessInstanceDTO;
import com.eaio.workflow.api.dto.TaskDTO;
import com.eaio.workflow.api.dto.TaskQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mapstruct.factory.Mappers;
import org.springframework.beans.factory.ObjectProvider;

class ApprovalCenterServiceTest {

    private final ApprovalAccessChecker accessChecker = mock(ApprovalAccessChecker.class);
    private final ApprovalRecordService recordService = mock(ApprovalRecordService.class);
    private final ApprovalDtoMapper dtoMapper = Mappers.getMapper(ApprovalDtoMapper.class);
    private final TaskApi taskApi = mock(TaskApi.class);
    private final ProcessApi processApi = mock(ProcessApi.class);
    private final FormApi formApi = mock(FormApi.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<UserApi> userApiProvider = mock(ObjectProvider.class);
    private final ApprovalCenterService service = new ApprovalCenterService(accessChecker, recordService,
            dtoMapper, taskApi, processApi, formApi, userApiProvider, tenantCtxProvider);

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(7L, "u", 2L, "/1/2/", false, "s", 1));
    }

    @Test
    @DisplayName("待办按当前用户过滤并固定审批来源与分页上限")
    void pendingUsesCurrentAssigneeAndSource() {
        when(accessChecker.hasTaskAllAuthority()).thenReturn(false);
        when(taskApi.getPending(any())).thenReturn(PageResult.from(1, 10, 1, List.of(task(55L, 100L))));
        ArgumentCaptor<TaskQuery> captor = ArgumentCaptor.forClass(TaskQuery.class);

        PageResult<com.eaio.approval.api.dto.ApprovalTaskDTO> page = service.getPending(
                new com.eaio.approval.api.dto.ApprovalTaskQuery(" expense ", " 报销 ", 5L, true,
                        null, null, 0, 500));

        org.mockito.Mockito.verify(taskApi).getPending(captor.capture());
        TaskQuery query = captor.getValue();
        assertThat(query.assigneeId()).isEqualTo(7L);
        assertThat(query.source()).isEqualTo("APPROVAL");
        assertThat(query.bizType()).isEqualTo("expense");
        assertThat(query.keyword()).isEqualTo("报销");
        assertThat(query.orgId()).isEqualTo(5L);
        assertThat(query.overdueOnly()).isTrue();
        assertThat(query.pageNum()).isEqualTo(1);
        assertThat(query.pageSize()).isEqualTo(200);
        assertThat(page.getTotal()).isEqualTo(1);
        assertThat(page.getRecords()).extracting("taskId").containsExactly(55L);
    }

    @Test
    @DisplayName("已办有全量权限时放开办理人过滤，空查询走默认分页")
    void doneWithTaskAllAuthorityRemovesAssignee() {
        when(accessChecker.hasTaskAllAuthority()).thenReturn(true);
        when(taskApi.getDone(any())).thenReturn(PageResult.empty(1, 10));
        ArgumentCaptor<TaskQuery> captor = ArgumentCaptor.forClass(TaskQuery.class);

        PageResult<com.eaio.approval.api.dto.ApprovalTaskDTO> page = service.getDone(null);

        org.mockito.Mockito.verify(taskApi).getDone(captor.capture());
        TaskQuery query = captor.getValue();
        assertThat(query.assigneeId()).isNull();
        assertThat(query.source()).isEqualTo("APPROVAL");
        assertThat(query.pageNum()).isEqualTo(1);
        assertThat(query.pageSize()).isEqualTo(10);
        assertThat(page.getRecords()).isEmpty();
    }

    @Test
    @DisplayName("我发起的按发起人过滤，全量权限放开，固定审批来源")
    void initiatedFiltersByInitiatorAndSource() {
        when(accessChecker.hasInstanceAllAuthority()).thenReturn(false);
        when(processApi.getPage(any())).thenReturn(PageResult.empty(1, 10));
        ArgumentCaptor<com.eaio.workflow.api.dto.ProcessInstanceQuery> captor = ArgumentCaptor.forClass(
                com.eaio.workflow.api.dto.ProcessInstanceQuery.class);

        service.getInitiated(new com.eaio.approval.api.dto.ApprovalInstanceQuery(" leave ", " 年假 ",
                " RUNNING ", null, null, 0, 0));

        org.mockito.Mockito.verify(processApi).getPage(captor.capture());
        com.eaio.workflow.api.dto.ProcessInstanceQuery query = captor.getValue();
        assertThat(query.initiatorId()).isEqualTo(7L);
        assertThat(query.source()).isEqualTo("APPROVAL");
        assertThat(query.bizType()).isEqualTo("leave");
        assertThat(query.keyword()).isEqualTo("年假");
        assertThat(query.status()).isEqualTo("RUNNING");
        assertThat(query.pageNum()).isEqualTo(1);
        assertThat(query.pageSize()).isEqualTo(10);

        when(accessChecker.hasInstanceAllAuthority()).thenReturn(true);
        service.getInitiated(null);
        ArgumentCaptor<com.eaio.workflow.api.dto.ProcessInstanceQuery> allCaptor = ArgumentCaptor.forClass(
                com.eaio.workflow.api.dto.ProcessInstanceQuery.class);
        org.mockito.Mockito.verify(processApi, org.mockito.Mockito.times(2)).getPage(allCaptor.capture());
        assertThat(allCaptor.getValue().initiatorId()).isNull();
    }

    @Test
    @DisplayName("非审批实例与底层不存在/无权错误映射为审批错误码")
    void detailMapsErrorsAndRejectsForeignSource() {
        when(processApi.get(11L)).thenReturn(instance(11L, "OTHER"));
        assertThatThrownBy(() -> service.getDetail(11L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND.getCode());

        when(processApi.get(12L)).thenThrow(new BusinessException(WorkflowErrorCode.WF_INSTANCE_NOT_FOUND, "缺失"));
        assertThatThrownBy(() -> service.getDetail(12L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_INSTANCE_NOT_FOUND.getCode());

        when(processApi.get(13L)).thenThrow(new BusinessException(ErrorCode.FORBIDDEN, "无权"));
        assertThatThrownBy(() -> service.getDetail(13L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_VIEW_DENIED.getCode());
    }

    @Test
    @DisplayName("详情仅任务全量权限不能越权查看，实例全量权限可查看")
    void detailRequiresParticipantOrInstanceAllAuthority() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(9L, "u9", 2L, "/1/2/", false, "s", 1));
        when(processApi.get(14L)).thenReturn(instance(14L, "APPROVAL"));
        when(taskApi.getByInstance(14L)).thenReturn(List.of(task(77L, 14L)));
        when(recordService.listByInstance(14L)).thenReturn(List.of());
        when(accessChecker.hasTaskAllAuthority()).thenReturn(true);
        when(accessChecker.hasInstanceAllAuthority()).thenReturn(false);
        when(accessChecker.orgInSubtree(org.mockito.ArgumentMatchers.eq(2L),
                org.mockito.ArgumentMatchers.any())).thenReturn(true);

        assertThatThrownBy(() -> service.getDetail(14L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_VIEW_DENIED.getCode());

        when(accessChecker.hasInstanceAllAuthority()).thenReturn(true);
        when(processApi.getTimeline(14L)).thenReturn(List.of());
        assertThat(service.getDetail(14L).instance().instanceId()).isEqualTo(14L);
    }

    private static TaskDTO task(long taskId, long instanceId) {
        return new TaskDTO(taskId, instanceId, "n1", "节点1", 7L, 2L, "PENDING", null, null, null, 0,
                "def", 1, "expense", "b1", "标题", null, null, "APPROVAL", 8L, 2L, null);
    }

    private static ProcessInstanceDTO instance(long instanceId, String source) {
        return new ProcessInstanceDTO(instanceId, "def", 1, "expense", "b1", "标题", null, null, source,
                8L, 2L, "RUNNING", null, null, null, null, null, 0);
    }
}
