package com.eaio.oa.todo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.eaio.approval.api.ApprovalApi;
import com.eaio.approval.api.dto.ApprovalTaskDTO;
import com.eaio.approval.api.dto.ApprovalTaskQuery;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.TodoDTO;
import com.eaio.oa.api.dto.TodoQuery;
import com.eaio.oa.support.OaProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TodoAggregatorTest {

    private TodoMapper todoMapper;
    private TodoService todoService;
    private ApprovalApi approvalApi;
    private TenantCtxProvider tenantCtxProvider;
    private TodoAggregator aggregator;

    @BeforeEach
    void setUp() {
        todoMapper = mock(TodoMapper.class);
        todoService = mock(TodoService.class);
        approvalApi = mock(ApprovalApi.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        when(tenantCtxProvider.current()).thenReturn(Optional.of(
                new TenantContext(100L, "u", 1L, "/1", false, "s", 1)));
        aggregator = new TodoAggregator(todoMapper, todoService, approvalApi, tenantCtxProvider, new OaProperties());
    }

    @Test
    void rejectsWhenNoCurrentUser() {
        when(tenantCtxProvider.current()).thenReturn(Optional.empty());
        assertThatThrownBy(() -> aggregator.getMyTodos(null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_ACCESS_DENIED.getCode());
        assertThatThrownBy(aggregator::getCounts)
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.TODO_ACCESS_DENIED.getCode());
    }

    @Test
    void mergesOwnTodosWithApprovalPreviewAndFlagsTruncated() {
        Instant now = Instant.now();
        Todo own = new Todo();
        own.setId(1L);
        own.setUserId(100L);
        own.setSourceType("SCHEDULE");
        own.setSourceId("s:1");
        own.setTitle("日程提醒");
        own.setPriority("NORMAL");
        own.setStatus("PENDING");
        own.setDueAt(now.plusSeconds(3600));
        own.setCreatedAt(now);
        when(todoMapper.selectList(any())).thenReturn(List.of(own));

        ApprovalTaskDTO task = new ApprovalTaskDTO(9L, 8L, "approve", "审批", "PENDING", "APPROVE",
                now.plusSeconds(1800), null, "EXPENSE", "77", "报销审批", Map.of(), null, 5L, 1L, "APPROVAL");
        when(approvalApi.getPending(any(ApprovalTaskQuery.class)))
                .thenReturn(PageResult.from(1, 20, 25, List.of(task)));

        PageResult<TodoDTO> result = aggregator.getMyTodos(new TodoQuery(null, null, null, 1, 10));

        assertThat(result.getTotal()).isEqualTo(26);
        assertThat(result.getRecords()).hasSize(2);
        assertThat(result.getRecords().get(0).sourceType()).isEqualTo("APPROVAL");
        assertThat(result.getRecords().get(0).sourceId()).isEqualTo("9");
        assertThat(result.getRecords().get(0).link()).isEqualTo("/approval/todo?id=9");
        assertThat(result.getRecords().get(0).approvalTruncated()).isTrue();
        assertThat(result.getRecords().get(1).sourceType()).isEqualTo("SCHEDULE");
        assertThat(result.getRecords().get(1).approvalTruncated()).isFalse();
    }

    @Test
    void doneStatusSkipsApprovalAggregation() {
        when(todoMapper.selectList(any())).thenReturn(List.of());
        PageResult<TodoDTO> result = aggregator.getMyTodos(new TodoQuery("DONE", null, null, 1, 10));

        assertThat(result.getTotal()).isZero();
        assertThat(result.getRecords()).isEmpty();
    }

    @Test
    void countsIncludeOwnGroupsAndApprovalTotal() {
        when(todoService.ownPendingCounts(100L)).thenReturn(List.of(
                new com.eaio.oa.api.dto.TodoCountDTO("SCHEDULE", 2L),
                new com.eaio.oa.api.dto.TodoCountDTO("MEETING", 1L)));
        when(approvalApi.getPending(any(ApprovalTaskQuery.class))).thenReturn(PageResult.from(1, 1, 3, List.of()));

        var counts = aggregator.getCounts();

        assertThat(counts).extracting("sourceType", "count").containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("MEETING", 1L),
                org.assertj.core.groups.Tuple.tuple("SCHEDULE", 2L),
                org.assertj.core.groups.Tuple.tuple("APPROVAL", 3L));
    }

    @Test
    void escapeLikeHandlesWildcards() {
        assertThat(TodoAggregator.escapeLike("50%_a\\b")).isEqualTo("50\\%\\_a\\\\b");
    }
}
