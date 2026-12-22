package com.eaio.approval.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.eaio.approval.api.ApprovalErrorCode;
import com.eaio.approval.api.dto.ApprovalStatsDTO;
import com.eaio.approval.api.dto.ApprovalStatsQuery;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.workflow.api.TaskApi;
import com.eaio.workflow.api.dto.DefStatDTO;
import com.eaio.workflow.api.dto.TaskStatsDTO;
import com.eaio.workflow.api.dto.TaskStatsQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ApprovalStatsServiceTest {

    private final TaskApi taskApi = mock(TaskApi.class);
    private final ApprovalAccessChecker accessChecker = mock(ApprovalAccessChecker.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    private final ApprovalStatsService service = new ApprovalStatsService(taskApi, accessChecker, tenantCtxProvider);

    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-01-31T00:00:00Z");

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(7L, "u", 2L, "/1/2/", false, "s", 1));
    }

    @Test
    @DisplayName("时间窗必填、开始不晚于结束、跨度不超过366天")
    void validatesTimeWindow() {
        assertThatThrownBy(() -> service.stats(null))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCode.PARAM_INVALID.getCode());
        assertThatThrownBy(() -> service.stats(new ApprovalStatsQuery(null, null, null, FROM, null)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ErrorCode.PARAM_INVALID.getCode());
        assertThatThrownBy(() -> service.stats(new ApprovalStatsQuery(null, null, null, TO, FROM)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_RULE_INVALID.getCode());
        assertThatThrownBy(() -> service.stats(new ApprovalStatsQuery(null, null, null, FROM,
                FROM.plus(Duration.ofDays(366)).plusSeconds(1))))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_STATS_RANGE_TOO_LARGE.getCode());
        verify(taskApi, never()).stats(any());
    }

    @Test
    @DisplayName("非管理员查询无权组织直接拒绝")
    void deniesOutOfSubtreeOrg() {
        when(accessChecker.orgInSubtree(org.mockito.ArgumentMatchers.eq(9L), any())).thenReturn(false);
        assertThatThrownBy(() -> service.stats(new ApprovalStatsQuery(null, null, 9L, FROM, TO)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(ApprovalErrorCode.APR_VIEW_DENIED.getCode());
        verify(taskApi, never()).stats(any());
    }

    @Test
    @DisplayName("固定审批来源并映射返回值")
    void passesApprovalSourceAndMapsResult() {
        when(accessChecker.orgInSubtree(org.mockito.ArgumentMatchers.eq(2L), any())).thenReturn(true);
        when(taskApi.stats(any())).thenReturn(new TaskStatsDTO(5, 3, 1, 1, 0, 2, 1, 12.5, 30.0,
                List.of(new DefStatDTO("expense", "报销", 3, 2, 1, 0, 10.0))));

        ApprovalStatsDTO result = service.stats(
                new ApprovalStatsQuery(" expense ", "def", 2L, FROM, TO));

        ArgumentCaptor<TaskStatsQuery> captor = ArgumentCaptor.forClass(TaskStatsQuery.class);
        verify(taskApi).stats(captor.capture());
        TaskStatsQuery sent = captor.getValue();
        assertThat(sent.source()).isEqualTo("APPROVAL");
        assertThat(sent.bizType()).isEqualTo(" expense ");
        assertThat(sent.defKey()).isEqualTo("def");
        assertThat(sent.orgId()).isEqualTo(2L);
        assertThat(sent.from()).isEqualTo(FROM);
        assertThat(sent.to()).isEqualTo(TO);
        assertThat(result.totalStarted()).isEqualTo(5);
        assertThat(result.approved()).isEqualTo(3);
        assertThat(result.pending()).isEqualTo(2);
        assertThat(result.overdue()).isEqualTo(1);
        assertThat(result.avgDurationSeconds()).isEqualTo(12.5);
        assertThat(result.p95DurationSeconds()).isEqualTo(30.0);
        assertThat(result.byDefinition()).extracting("defKey").containsExactly("expense");
    }

    @Test
    @DisplayName("按定义统计按启动数倒序截断 Top20")
    void sortsAndTruncatesDefinitions() {
        when(accessChecker.orgInSubtree(org.mockito.ArgumentMatchers.eq(2L), any())).thenReturn(true);
        List<DefStatDTO> defs = new ArrayList<>();
        defs.add(new DefStatDTO("small", "小", 1, 0, 0, 0, null));
        for (int i = 0; i < 25; i++) {
            defs.add(new DefStatDTO("d" + i, "定义" + i, 100 - i, 0, 0, 0, null));
        }
        when(taskApi.stats(any())).thenReturn(new TaskStatsDTO(100, 0, 0, 0, 0, 0, 0, null, null, defs));

        ApprovalStatsDTO result = service.stats(new ApprovalStatsQuery(null, null, 2L, FROM, TO));

        assertThat(result.byDefinition()).hasSize(20);
        assertThat(result.byDefinition()).extracting("defKey")
                .containsExactly("d0", "d1", "d2", "d3", "d4", "d5", "d6", "d7", "d8", "d9", "d10", "d11",
                        "d12", "d13", "d14", "d15", "d16", "d17", "d18", "d19");
    }
}
