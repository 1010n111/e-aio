package com.eaio.approval.application;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class ApprovalStatsService {

    private static final String SOURCE_APPROVAL = "APPROVAL";
    private static final Duration MAX_RANGE = Duration.ofDays(366);
    private static final int TOP_DEFINITIONS = 20;

    private final TaskApi taskApi;
    private final ApprovalAccessChecker accessChecker;
    private final TenantCtxProvider tenantCtxProvider;

    public ApprovalStatsService(TaskApi taskApi, ApprovalAccessChecker accessChecker,
            TenantCtxProvider tenantCtxProvider) {
        this.taskApi = taskApi;
        this.accessChecker = accessChecker;
        this.tenantCtxProvider = tenantCtxProvider;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public ApprovalStatsDTO stats(ApprovalStatsQuery query) {
        Instant from = query == null ? null : query.from();
        Instant to = query == null ? null : query.to();
        if (from == null || to == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "统计时间窗不能为空");
        }
        if (from.isAfter(to)) {
            throw new BusinessException(ApprovalErrorCode.APR_RULE_INVALID, "统计起始时间不能晚于结束时间");
        }
        if (Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new BusinessException(ApprovalErrorCode.APR_STATS_RANGE_TOO_LARGE);
        }
        TenantContext ctx = tenantCtxProvider.require();
        Long orgId = query.orgId();
        if (orgId != null && !ctx.superAdmin() && !accessChecker.orgInSubtree(orgId, ctx)) {
            throw new BusinessException(ApprovalErrorCode.APR_VIEW_DENIED);
        }
        TaskStatsDTO dto = taskApi.stats(new TaskStatsQuery(query.bizType(), query.defKey(), orgId,
                SOURCE_APPROVAL, from, to));
        if (dto == null) {
            return new ApprovalStatsDTO(0, 0, 0, 0, 0, 0, 0, null, null, List.of());
        }
        List<DefStatDTO> byDefinition = dto.byDefinition() == null ? List.of() : dto.byDefinition().stream()
                .sorted(Comparator.comparingLong(DefStatDTO::started).reversed()
                        .thenComparing(DefStatDTO::defKey, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(TOP_DEFINITIONS)
                .toList();
        return new ApprovalStatsDTO(dto.totalStarted(), dto.approved(), dto.rejected(), dto.withdrawn(),
                dto.terminated(), dto.pending(), dto.overdue(), dto.avgDurationSeconds(),
                dto.p95DurationSeconds(), byDefinition);
    }
}
