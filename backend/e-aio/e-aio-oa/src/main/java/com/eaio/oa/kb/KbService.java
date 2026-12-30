package com.eaio.oa.kb;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.audit.api.AuditAction;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.KbChangeStatusCmd;
import com.eaio.oa.api.dto.KbDTO;
import com.eaio.oa.api.dto.KbDTOPageQuery;
import com.eaio.oa.api.dto.KbSaveCmd;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.todo.TodoAggregator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class KbService {

    private static final Set<String> VISIBILITIES = Set.of(
            KbVisibilityPolicy.VISIBILITY_PRIVATE, KbVisibilityPolicy.VISIBILITY_ORG,
            KbVisibilityPolicy.VISIBILITY_PUBLIC);
    private static final Set<String> STATUSES = Set.of(
            KbVisibilityPolicy.STATUS_ACTIVE, KbVisibilityPolicy.STATUS_DISABLED);

    private final KbMapper kbMapper;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final OaAuditSupport auditSupport;

    public KbService(KbMapper kbMapper, IdGenerator idGenerator, TenantCtxProvider tenantCtxProvider,
            OaAuditSupport auditSupport) {
        this.kbMapper = kbMapper;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.auditSupport = auditSupport;
    }

    @Transactional(readOnly = true)
    public PageResult<KbDTO> page(KbDTOPageQuery query) {
        long userId = requireUserId();
        Long orgId = normalizedOrgId(currentOrgId());
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), 100);
        List<Long> visibleIds = visibleKbIds(userId, orgId, false);
        if (visibleIds.isEmpty()) {
            return PageResult.empty(pageNum, pageSize);
        }
        LambdaQueryWrapper<Kb> wrapper = new LambdaQueryWrapper<Kb>()
                .in(Kb::getId, visibleIds);
        String keyword = query == null ? null : trimToNull(query.keyword());
        if (keyword != null) {
            String escaped = "%" + TodoAggregator.escapeLike(keyword) + "%";
            wrapper.and(w -> w.apply("name ILIKE {0} ESCAPE '\\'", escaped)
                    .or().apply("description ILIKE {0} ESCAPE '\\'", escaped));
        }
        wrapper.orderByDesc(Kb::getUpdatedAt).orderByDesc(Kb::getId);
        Page<Kb> page = kbMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<KbDTO> records = page.getRecords().stream().map(this::toDto).toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), records);
    }

    @Transactional
    public KbDTO save(KbSaveCmd cmd) {
        if (cmd == null || trimToNull(cmd.name()) == null || cmd.name().trim().length() > 128) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        String name = cmd.name().trim();
        String description = trimToNull(cmd.description());
        if (description != null && description.length() > 1024) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        String visibility = trimToNull(cmd.visibility());
        if (visibility == null) {
            visibility = KbVisibilityPolicy.VISIBILITY_ORG;
        }
        if (!VISIBILITIES.contains(visibility)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Long orgId = normalizedOrgId(currentOrgId());
        Instant now = Instant.now();
        if (cmd.id() == null) {
            Kb kb = new Kb();
            kb.setId(idGenerator.nextId());
            kb.setName(name);
            kb.setDescription(description);
            kb.setOrgId(orgId);
            kb.setOwnerId(userId);
            kb.setVisibility(visibility);
            kb.setStatus(KbVisibilityPolicy.STATUS_ACTIVE);
            kb.setCreatedAt(now);
            kb.setCreatedBy(userId);
            kb.setUpdatedAt(now);
            kb.setUpdatedBy(userId);
            kb.setVersion(0);
            kb.setDeleted(false);
            kbMapper.insert(kb);
            auditSupport.record(userId, orgId, "KB", kb.getId(), AuditAction.CREATE, "新建知识库：" + name,
                    Map.of("name", name, "visibility", visibility));
            return toDto(kb);
        }
        Kb kb = kbMapper.selectById(cmd.id());
        if (kb == null) {
            throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
        }
        kb.setName(name);
        kb.setDescription(description);
        kb.setVisibility(visibility);
        kb.setUpdatedAt(now);
        kb.setUpdatedBy(userId);
        kbMapper.updateById(kb);
        auditSupport.record(userId, orgId, "KB", kb.getId(), AuditAction.UPDATE, "修改知识库：" + name,
                Map.of("name", name, "visibility", visibility));
        return toDto(kb);
    }

    @Transactional
    public KbDTO changeStatus(KbChangeStatusCmd cmd) {
        if (cmd == null || cmd.id() == null || trimToNull(cmd.status()) == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        String status = cmd.status().trim();
        if (!STATUSES.contains(status)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Long orgId = normalizedOrgId(currentOrgId());
        Kb kb = kbMapper.selectById(cmd.id());
        if (kb == null) {
            throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
        }
        if (!status.equals(kb.getStatus())) {
            kb.setStatus(status);
            kb.setUpdatedAt(Instant.now());
            kb.setUpdatedBy(userId);
            kbMapper.updateById(kb);
            auditSupport.record(userId, orgId, "KB", kb.getId(), AuditAction.UPDATE,
                    "知识库状态变更为 " + status, Map.of("status", status));
        }
        return toDto(kb);
    }

    @Transactional(readOnly = true)
    public Kb requireVisibleKb(Long kbId) {
        if (kbId == null) {
            throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
        }
        Kb kb = kbMapper.selectById(kbId);
        if (!KbVisibilityPolicy.canRead(kb, requireUserId(), normalizedOrgId(currentOrgId()))) {
            throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
        }
        return kb;
    }

    @Transactional(readOnly = true)
    public List<Long> visibleKbIds(long userId, Long rawOrgId, boolean requireActive) {
        Long orgId = normalizedOrgId(rawOrgId);
        LambdaQueryWrapper<Kb> wrapper = new LambdaQueryWrapper<Kb>().select(Kb::getId);
        if (requireActive) {
            wrapper.eq(Kb::getStatus, KbVisibilityPolicy.STATUS_ACTIVE);
            wrapper.and(q -> q.eq(Kb::getOwnerId, userId)
                    .or(o -> o.eq(Kb::getVisibility, KbVisibilityPolicy.VISIBILITY_PUBLIC))
                    .or(o -> o.eq(Kb::getVisibility, KbVisibilityPolicy.VISIBILITY_ORG)
                            .eq(Kb::getOrgId, orgId)));
        } else {
            wrapper.and(q -> q.eq(Kb::getOwnerId, userId)
                    .or(o -> o.eq(Kb::getStatus, KbVisibilityPolicy.STATUS_ACTIVE)
                            .and(a -> a.eq(Kb::getVisibility, KbVisibilityPolicy.VISIBILITY_PUBLIC)))
                    .or(o -> o.eq(Kb::getStatus, KbVisibilityPolicy.STATUS_ACTIVE)
                            .and(a -> a.eq(Kb::getVisibility, KbVisibilityPolicy.VISIBILITY_ORG)
                                    .eq(Kb::getOrgId, orgId))));
        }
        return kbMapper.selectList(wrapper).stream().map(Kb::getId).toList();
    }

    public KbDTO toDto(Kb kb) {
        return new KbDTO(kb.getId(), kb.getName(), kb.getDescription(), kb.getOwnerId(), kb.getVisibility(),
                kb.getStatus());
    }

    public long requireUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    public Long currentOrgId() {
        return tenantCtxProvider.current().map(TenantContext::orgId).orElse(null);
    }

    static Long normalizedOrgId(Long orgId) {
        return orgId == null ? 0L : orgId;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
