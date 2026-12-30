package com.eaio.audit.application;

import com.eaio.audit.api.AuditAction;
import com.eaio.audit.api.AuditApi;
import com.eaio.audit.api.AuditErrorCode;
import com.eaio.audit.api.AuditQueryApi;
import com.eaio.audit.api.AuditResult;
import com.eaio.audit.api.AuditSource;
import com.eaio.audit.api.dto.AuditEventCmd;
import com.eaio.audit.api.dto.AuditEventDTO;
import com.eaio.audit.api.dto.AuditEventQuery;
import com.eaio.audit.api.dto.AuditExportCmd;
import com.eaio.audit.api.dto.AuditStatsDTO;
import com.eaio.audit.api.dto.AuditStatsQuery;
import com.eaio.audit.api.dto.FinTrailDTO;
import com.eaio.audit.api.dto.LoginLogDTO;
import com.eaio.audit.api.dto.PermChangeDTO;
import com.eaio.audit.domain.AuditHashFields;
import com.eaio.audit.infrastructure.persistence.entity.AuditEventEntity;
import com.eaio.audit.infrastructure.persistence.entity.FinTrailEntity;
import com.eaio.audit.infrastructure.persistence.entity.LoginLogEntity;
import com.eaio.audit.infrastructure.persistence.entity.PermChangeEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditEventMapper;
import com.eaio.audit.infrastructure.persistence.mapper.FinTrailMapper;
import com.eaio.audit.infrastructure.persistence.mapper.LoginLogMapper;
import com.eaio.audit.infrastructure.persistence.mapper.PermChangeMapper;
import com.eaio.common.api.PageResult;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.DataScopeDTO;
import com.eaio.iam.api.dto.TenantContext;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class AuditQueryService implements AuditQueryApi {
    private static final Logger log = LoggerFactory.getLogger(AuditQueryService.class);
    private static final List<Long> EMPTY_ORG_SCOPE = List.of(-1L);
    private static final Duration MAX_RANGE = Duration.ofDays(92);
    private static final int MAX_PAGE = 200;
    private static final Set<String> SORT_FIELDS = Set.of("occurred_at", "operator_id", "chain_seq");

    private final AuditEventMapper eventMapper;
    private final LoginLogMapper loginMapper;
    private final FinTrailMapper finMapper;
    private final PermChangeMapper permMapper;
    private final PermissionApi permissionApi;
    private final AuditExportService exportService;
    private final TenantCtxProvider tenantCtxProvider;
    private final AuditApi auditApi;
    private final AuditStatsCache statsCache;

    public AuditQueryService(AuditEventMapper eventMapper, LoginLogMapper loginMapper,
            FinTrailMapper finMapper, PermChangeMapper permMapper, PermissionApi permissionApi,
            AuditExportService exportService, TenantCtxProvider tenantCtxProvider, AuditApi auditApi,
            AuditStatsCache statsCache) {
        this.eventMapper = eventMapper;
        this.loginMapper = loginMapper;
        this.finMapper = finMapper;
        this.permMapper = permMapper;
        this.permissionApi = permissionApi;
        this.exportService = exportService;
        this.tenantCtxProvider = tenantCtxProvider;
        this.auditApi = auditApi;
        this.statsCache = statsCache;
    }

    @Override
    public AuditEventDTO get(long id, Instant occurredAt) {
        AuditEventEntity entity = eventMapper.findById(id, occurredAt);
        if (entity == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_EVENT_NOT_FOUND);
        }
        Scope scope = currentScope("id=" + id + ",occurredAt=" + occurredAt);
        if (!scope.permits(entity.getOrgId(), entity.getOperatorId())) {
            throw new BusinessException(AuditErrorCode.AUDIT_DATA_SCOPE_DENIED);
        }
        return toDTO(entity);
    }

    @Override
    public PageResult<AuditEventDTO> getPage(AuditEventQuery query) {
        Prepared prepared = prepare(query);
        AuditEventQuery q = prepared.query();
        int limit = q.pageSize();
        int offset = (q.pageNum() - 1) * limit;
        List<AuditEventEntity> rows = eventMapper.selectPage(q.from(), q.to(), q.operatorIds(), q.orgIds(),
                q.modules(), q.actions() == null || q.actions().isEmpty() ? null
                        : q.actions().stream().map(Enum::name).toList(),
                q.objectType(), q.objectId(), q.result() == null ? null : q.result().name(),
                q.traceId(), q.idempotencyKey(), q.keyword(), q.chainKey(), q.chainFromSeq(), q.chainToSeq(),
                prepared.sortBy(), prepared.sortOrder(), limit, offset);
        long total = eventMapper.countPage(q.from(), q.to(), q.operatorIds(), q.orgIds(),
                q.modules(), q.actions() == null || q.actions().isEmpty() ? null
                        : q.actions().stream().map(Enum::name).toList(),
                q.objectType(), q.objectId(), q.result() == null ? null : q.result().name(),
                q.traceId(), q.idempotencyKey(), q.keyword(), q.chainKey(), q.chainFromSeq(), q.chainToSeq());
        return PageResult.from(q.pageNum(), limit, total, rows.stream().map(AuditQueryService::toDTO).toList());
    }

    @Override
    public PageResult<AuditEventDTO> getPageByOperator(long operatorId, AuditEventQuery query) {
        AuditEventQuery base = query == null ? new AuditEventQuery(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, 20, null, null) : query;
        AuditEventQuery forced = new AuditEventQuery(base.from(), base.to(), List.of(operatorId), base.orgIds(),
                base.modules(), base.actions(), base.objectType(), base.objectId(), base.result(), base.traceId(),
                base.idempotencyKey(), base.keyword(), base.chainKey(), base.chainFromSeq(), base.chainToSeq(),
                base.pageNum(), base.pageSize(), base.sortBy(), base.sortOrder());
        return getPage(forced);
    }

    @Override
    public String export(AuditExportCmd cmd) {
        if (cmd == null || cmd.query() == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "导出条件不能为空");
        }
        Prepared prepared = prepare(cmd.query());
        String taskId = exportService.submit(prepared.query(), cmd.reason(), cmd.format());
        TenantContext ctx = tenantCtxProvider.require();
        Instant now = Instant.now();
        auditApi.record(new AuditEventCmd(java.util.UUID.randomUUID(), "GLOBAL", now, ctx.userId(),
                String.valueOf(ctx.userId()), ctx.orgId(), "audit", AuditAction.EXPORT, "audit_event", null,
                "导出审计事件 reason=" + cmd.reason() + " " + describe(prepared.query()) + " taskId=" + taskId,
                null, null, AuditResult.SUCCESS, null, null, null, null, null, 0, null, AuditSource.SYNC));
        return taskId;
    }

    @Override
    public List<AuditStatsDTO> stats(AuditStatsQuery query) {
        if (query == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE);
        }
        Instant[] range = validateRange(query.from(), query.to());
        Scope scope = currentScope("stats from=" + query.from() + ",to=" + query.to()
                + ",modules=" + query.modules() + ",actions=" + query.actions());
        List<Long> orgIds = intersectOrgIds(query.orgIds(), scope);
        TenantContext tenantContext = tenantCtxProvider.current().orElse(null);
        Long userId = tenantContext == null ? null : tenantContext.userId();
        List<AuditStatsDTO> cached = statsCache.get(query, orgIds, userId).orElse(null);
        if (cached != null) {
            return cached;
        }
        List<String> modules = query.modules() == null || query.modules().isEmpty() ? null : query.modules();
        String groupBy = query.groupBy() == null ? "DAY" : query.groupBy().name();
        List<Map<String, Object>> rows = eventMapper.stats(range[0], range[1], groupBy, orgIds, modules, null);
        List<AuditStatsDTO> result = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String key = String.valueOf(row.get("stat_key"));
            long count = ((Number) row.get("total")).longValue();
            long failures = row.get("failures") == null ? 0L : ((Number) row.get("failures")).longValue();
            result.add(new AuditStatsDTO(key, count, failures));
        }
        statsCache.put(query, orgIds, userId, result);
        return result;
    }

    @Override
    public PageResult<LoginLogDTO> getLoginPage(AuditEventQuery query) {
        AuditEventQuery q = query == null ? new AuditEventQuery(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, 20, null, null) : query;
        Instant[] range = validateRange(q.from(), q.to());
        int limit = normalizePageSize(q.pageSize());
        int pageNum = normalizePageNum(q.pageNum());
        validateDepth(pageNum, limit);
        validateKeyword(q.keyword());
        Scope scope = currentScope(describe(q));
        Long userId = null;
        if (scope.restricted()) {
            if (scope.ownerId() == null) {
                throw new BusinessException(AuditErrorCode.AUDIT_DATA_SCOPE_DENIED);
            }
            userId = scope.ownerId();
        } else if (q.operatorIds() != null && q.operatorIds().size() == 1) {
            userId = q.operatorIds().get(0);
        }
        List<LoginLogEntity> rows = loginMapper.selectPage(range[0], range[1],
                userId, q.result() == null ? null : q.result().name(), q.keyword(), limit, (pageNum - 1) * limit);
        long total = loginMapper.countPage(range[0], range[1], userId,
                q.result() == null ? null : q.result().name(), q.keyword());
        return PageResult.from(pageNum, limit, total, rows.stream().map(AuditQueryService::toDTO).toList());
    }

    @Override
    public PageResult<PermChangeDTO> getPermChangePage(AuditEventQuery query) {
        AuditEventQuery q = query == null ? new AuditEventQuery(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, 20, null, null) : query;
        Instant[] range = validateRange(q.from(), q.to());
        int limit = normalizePageSize(q.pageSize());
        int pageNum = normalizePageNum(q.pageNum());
        validateDepth(pageNum, limit);
        validateKeyword(q.keyword());
        Scope scope = currentScope(describe(q));
        List<Long> orgIds = intersectOrgIds(q.orgIds(), scope);
        List<Long> operatorIds = q.operatorIds();
        if (scope.restricted() && scope.ownerId() != null) {
            operatorIds = List.of(scope.ownerId());
        }
        List<PermChangeEntity> rows = permMapper.selectPage(range[0], range[1], orgIds, operatorIds,
                q.result() == null ? null : q.result().name(), q.keyword(), limit, (pageNum - 1) * limit);
        long total = permMapper.countPage(range[0], range[1], orgIds, operatorIds,
                q.result() == null ? null : q.result().name(), q.keyword());
        return PageResult.from(pageNum, limit, total, rows.stream().map(AuditQueryService::toDTO).toList());
    }

    @Override
    public PageResult<FinTrailDTO> getFinTrailPage(AuditEventQuery query) {
        AuditEventQuery q = query == null ? new AuditEventQuery(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, 20, null, null) : query;
        Instant[] range = validateRange(q.from(), q.to());
        int limit = normalizePageSize(q.pageSize());
        int pageNum = normalizePageNum(q.pageNum());
        validateDepth(pageNum, limit);
        validateKeyword(q.keyword());
        Scope scope = currentScope(describe(q));
        List<Long> orgIds = intersectOrgIds(q.orgIds(), scope);
        List<Long> operatorIds = q.operatorIds();
        if (scope.restricted() && scope.ownerId() != null) {
            operatorIds = List.of(scope.ownerId());
        }
        List<FinTrailEntity> rows = finMapper.selectPage(range[0], range[1], orgIds, operatorIds,
                q.result() == null ? null : q.result().name(), q.keyword(), limit, (pageNum - 1) * limit);
        long total = finMapper.countPage(range[0], range[1], orgIds, operatorIds,
                q.result() == null ? null : q.result().name(), q.keyword());
        return PageResult.from(pageNum, limit, total, rows.stream().map(AuditQueryService::toDTO).toList());
    }

    Prepared prepare(AuditEventQuery raw) {
        AuditEventQuery q = raw == null ? new AuditEventQuery(null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, null, 1, 20, null, null) : raw;
        Instant[] range = validateRange(q.from(), q.to());
        int pageNum = normalizePageNum(q.pageNum());
        int pageSize = normalizePageSize(q.pageSize());
        validateDepth(pageNum, pageSize);
        validateKeyword(q.keyword());
        String sortBy = normalizeSortBy(q.sortBy());
        String sortOrder = "ASC".equalsIgnoreCase(q.sortOrder()) ? "ASC" : "DESC";
        Scope scope = currentScope(describe(q));
        List<Long> orgIds = intersectOrgIds(q.orgIds(), scope);
        List<Long> operatorIds = q.operatorIds();
        if (scope.ownerId() != null) {
            if (operatorIds != null && !operatorIds.isEmpty() && !operatorIds.equals(List.of(scope.ownerId()))) {
                if (!operatorIds.contains(scope.ownerId())) {
                    throw new BusinessException(AuditErrorCode.AUDIT_DATA_SCOPE_DENIED);
                }
                if (operatorIds.size() > 1) {
                    throw new BusinessException(AuditErrorCode.AUDIT_DATA_SCOPE_DENIED);
                }
            }
            operatorIds = List.of(scope.ownerId());
        }
        AuditEventQuery scoped = new AuditEventQuery(range[0], range[1], operatorIds, orgIds, q.modules(),
                q.actions(), q.objectType(), q.objectId(), q.result(), q.traceId(), q.idempotencyKey(),
                q.keyword(), q.chainKey(), q.chainFromSeq(), q.chainToSeq(), pageNum, pageSize, sortBy, sortOrder);
        return new Prepared(scoped, sortBy, sortOrder);
    }

    private Scope currentScope(String detail) {
        TenantContext ctx = tenantCtxProvider.current().orElse(null);
        if (ctx == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_DATA_SCOPE_DENIED);
        }
        if (permissionApi.check(ctx.userId(), "audit:query:all")) {
            recordSuperQuery(ctx, detail);
            return new Scope(false, null, null);
        }
        DataScopeDTO dataScope = permissionApi.resolveDataScope(ctx.userId(), "audit_event", ctx.orgId());
        if (dataScope == null || dataScope.deny()) {
            throw new BusinessException(AuditErrorCode.AUDIT_DATA_SCOPE_DENIED);
        }
        if ("ALL".equalsIgnoreCase(dataScope.scopeType())) {
            return new Scope(false, null, null);
        }
        if ("SELF".equalsIgnoreCase(dataScope.scopeType())) {
            Long owner = dataScope.ownerId() != null ? dataScope.ownerId() : ctx.userId();
            return new Scope(true, null, owner);
        }
        List<Long> orgIds = dataScope.orgIds();
        if ((orgIds == null || orgIds.isEmpty()) && ctx.orgId() == null) {
            throw new BusinessException(AuditErrorCode.AUDIT_DATA_SCOPE_DENIED);
        }
        if (orgIds == null || orgIds.isEmpty()) {
            orgIds = List.of(ctx.orgId());
        }
        return new Scope(true, orgIds, dataScope.ownerId());
    }

    private void recordSuperQuery(TenantContext ctx, String detail) {
        if (auditApi == null) {
            return;
        }
        Instant now = Instant.now();
        auditApi.record(new AuditEventCmd(java.util.UUID.randomUUID(), "GLOBAL", now, ctx.userId(),
                String.valueOf(ctx.userId()), ctx.orgId(), "audit", AuditAction.READ, "audit_event", null,
                "超范围审计查询", null, Map.of("detail", detail), AuditResult.SUCCESS, null, null, null, null,
                null, 0, null, AuditSource.SYNC));
    }

    private static String describe(AuditEventQuery q) {
        return "from=" + q.from() + ",to=" + q.to() + ",modules=" + q.modules() + ",actions=" + q.actions()
                + ",objectType=" + q.objectType() + ",objectId=" + q.objectId() + ",result=" + q.result()
                + ",keyword=" + q.keyword() + ",chainKey=" + q.chainKey();
    }

    private static List<Long> intersectOrgIds(List<Long> requested, Scope scope) {
        if (!scope.restricted() || scope.orgIds() == null) {
            return requested;
        }
        if (requested == null || requested.isEmpty()) {
            return scope.orgIds();
        }
        Set<Long> allowed = new HashSet<>(scope.orgIds());
        List<Long> intersection = requested.stream().filter(allowed::contains).distinct().toList();
        if (intersection.isEmpty()) {
            log.warn("审计查询请求的组织范围与数据权限无交集，返回空结果 requested={} allowed={}",
                    requested, scope.orgIds());
            return EMPTY_ORG_SCOPE;
        }
        return intersection;
    }

    private static Instant[] validateRange(Instant from, Instant to) {
        if (from == null || to == null) {
            throw new BusinessException(ErrorCode.PARAM_MISSING, "from/to 为必填");
        }
        Instant start = from;
        Instant end = to;
        if (!start.isBefore(end)) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "开始时间必须早于结束时间");
        }
        if (Duration.between(start, end).compareTo(MAX_RANGE) > 0) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE);
        }
        return new Instant[] {start, end};
    }

    private static int normalizePageNum(int pageNum) {
        if (pageNum < 1) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "pageNum 必须大于等于 1");
        }
        return pageNum;
    }

    private static int normalizePageSize(int pageSize) {
        if (pageSize < 1 || pageSize > MAX_PAGE) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "pageSize 必须为 1-" + MAX_PAGE);
        }
        return pageSize;
    }

    private static void validateDepth(int pageNum, int pageSize) {
        if ((long) pageNum * pageSize > 100000) {
            throw new BusinessException(AuditErrorCode.AUDIT_QUERY_RANGE_TOO_LARGE, "分页过深");
        }
    }

    private static String normalizeSortBy(String sortBy) {
        if (sortBy == null || sortBy.isBlank()) {
            return "occurred_at";
        }
        String normalized = sortBy.trim().toLowerCase();
        if (!SORT_FIELDS.contains(normalized)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "排序字段不在白名单内");
        }
        return normalized;
    }

    private static void validateKeyword(String keyword) {
        if (keyword == null) {
            return;
        }
        String trimmed = keyword.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        if (trimmed.length() < 2 || trimmed.replace("%", "").replace("_", "").isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "keyword 至少 2 个字符且不能只含通配符");
        }
    }

    private static AuditEventDTO toDTO(AuditEventEntity e) {
        return new AuditEventDTO(e.getId(), e.getEventUid(), e.getChainKey(), e.getChainSeq() == null ? 0 : e.getChainSeq(),
                e.getOccurredAt(), e.getOperatorId(), e.getOperatorName(), e.getOrgId(), e.getModule(),
                e.getAction() == null ? null : AuditAction.valueOf(e.getAction()), e.getObjectType(),
                e.getObjectId(), e.getSummary(), AuditHashFields.parseJson(e.getBeforeValue()),
                AuditHashFields.parseJson(e.getAfterValue()),
                e.getResult() == null ? null : AuditResult.valueOf(e.getResult()), e.getErrorCode(), e.getIp(),
                e.getUserAgent(), e.getTraceId(), e.getRequestPath(), e.getDurationMs(), e.getSource(),
                e.getPrevHash(), e.getRowHash(), e.getHashAlgo(), e.getCreatedAt());
    }

    private static LoginLogDTO toDTO(LoginLogEntity e) {
        return new LoginLogDTO(e.getId(), e.getEventUid(), e.getOccurredAt(), e.getUsername(), e.getUserId(),
                e.getLoginType() == null ? null : com.eaio.audit.api.LoginType.valueOf(e.getLoginType()),
                e.getResult() == null ? null : AuditResult.valueOf(e.getResult()), e.getFailReason(), e.getIp(),
                e.getDevice(), e.getSessionId(), e.getTraceId());
    }

    private static PermChangeDTO toDTO(PermChangeEntity e) {
        return new PermChangeDTO(e.getId(), e.getEventUid(), e.getChainKey(),
                e.getChainSeq() == null ? 0 : e.getChainSeq(), e.getOccurredAt(), e.getOperatorId(),
                e.getOperatorName(), e.getOrgId(), e.getTargetUserId(), e.getTargetRoleId(), e.getTargetOrgId(),
                e.getChangeType(), e.getObjectType(), e.getObjectId(),
                AuditHashFields.parseJson(e.getBeforeSnapshot()), AuditHashFields.parseJson(e.getAfterSnapshot()),
                e.getResult() == null ? null : AuditResult.valueOf(e.getResult()), e.getErrorCode(),
                e.getSummary(), e.getRowHash());
    }

    private static FinTrailDTO toDTO(FinTrailEntity e) {
        return new FinTrailDTO(e.getId(), e.getEventUid(), e.getChainKey(), e.getChainSeq() == null ? 0 : e.getChainSeq(),
                e.getOccurredAt(), e.getBizType() == null ? null : com.eaio.audit.api.FinBizType.valueOf(e.getBizType()),
                e.getBizId(), e.getPeriod(), e.getAction(), e.getAmount(), e.getCurrency(), e.getOrgId(),
                e.getOperatorId(), e.getOperatorName(), e.getSummary(), AuditHashFields.parseJson(e.getDetail()),
                e.getResult() == null ? null : AuditResult.valueOf(e.getResult()), e.getRowHash());
    }

    public record Prepared(AuditEventQuery query, String sortBy, String sortOrder) {
    }

    private record Scope(boolean restricted, List<Long> orgIds, Long ownerId) {
        boolean permits(Long entityOrgId, Long entityOperatorId) {
            if (!restricted) {
                return true;
            }
            if (orgIds != null && (entityOrgId == null || !orgIds.contains(entityOrgId))) {
                return false;
            }
            return ownerId == null || ownerId.equals(entityOperatorId);
        }

        boolean permitsNullable(Long ownerIdValue, Long ignored) {
            return !restricted || ownerId == null || ownerId.equals(ownerIdValue);
        }
    }
}
