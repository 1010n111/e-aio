package com.eaio.oa.kb;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eaio.audit.api.AuditAction;
import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.KbCategoryDTO;
import com.eaio.oa.api.dto.KbCategorySaveCmd;
import com.eaio.oa.api.dto.KbCategoryTreeQuery;
import com.eaio.oa.support.OaAuditSupport;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class KbCategoryService {

    private final KbCategoryMapper categoryMapper;
    private final KbArticleMapper articleMapper;
    private final KbMapper kbMapper;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final OaAuditSupport auditSupport;

    public KbCategoryService(KbCategoryMapper categoryMapper, KbArticleMapper articleMapper, KbMapper kbMapper,
            IdGenerator idGenerator, TenantCtxProvider tenantCtxProvider, OaAuditSupport auditSupport) {
        this.categoryMapper = categoryMapper;
        this.articleMapper = articleMapper;
        this.kbMapper = kbMapper;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.auditSupport = auditSupport;
    }

    @Transactional(readOnly = true)
    public List<KbCategoryDTO> tree(KbCategoryTreeQuery query) {
        if (query == null || query.kbId() == null) {
            throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
        }
        Long kbId = query.kbId();
        Kb kb = kbMapper.selectById(kbId);
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        if (!KbVisibilityPolicy.canRead(kb, userId, orgId)) {
            throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
        }
        List<KbCategory> categories = categoryMapper.selectList(new LambdaQueryWrapper<KbCategory>()
                .eq(KbCategory::getKbId, kbId)
                .orderByAsc(KbCategory::getSortOrder)
                .orderByAsc(KbCategory::getId));
        return buildTree(categories);
    }

    @Transactional
    public KbCategoryDTO save(KbCategorySaveCmd cmd) {
        if (cmd == null || cmd.kbId() == null || trimToNull(cmd.name()) == null
                || cmd.name().trim().length() > 128) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        String name = cmd.name().trim();
        int sortOrder = cmd.sortOrder() == null ? 0 : cmd.sortOrder();
        Instant now = Instant.now();
        if (cmd.id() == null) {
            Kb kb = kbMapper.selectById(cmd.kbId());
            if (kb == null) {
                throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
            }
            long parentId = cmd.parentId() == null ? 0L : cmd.parentId();
            KbCategory parent = resolveParent(cmd.kbId(), parentId, null);
            ensureNameUnique(cmd.kbId(), parentId, name, null);
            KbCategory category = new KbCategory();
            category.setId(idGenerator.nextId());
            category.setKbId(cmd.kbId());
            category.setParentId(parentId);
            category.setName(name);
            category.setSortOrder(sortOrder);
            category.setPath(KbCategoryPaths.buildPath(parentId, parent == null ? null : parent.getPath(),
                    category.getId()));
            category.setCreatedAt(now);
            category.setCreatedBy(userId);
            category.setUpdatedAt(now);
            category.setUpdatedBy(userId);
            category.setVersion(0);
            category.setDeleted(false);
            categoryMapper.insert(category);
            auditSupport.record(userId, orgId, "KB_CATEGORY", category.getId(), AuditAction.CREATE,
                    "新建知识库分类：" + name, Map.of("kbId", cmd.kbId(), "parentId", parentId));
            return toDto(category, List.of());
        }
        KbCategory existing = categoryMapper.selectById(cmd.id());
        if (existing == null) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        Long kbId = existing.getKbId();
        if (cmd.kbId() != null && !kbId.equals(cmd.kbId())) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        long parentId = cmd.parentId() == null ? existing.getParentId() : cmd.parentId();
        KbCategory parent = resolveParent(kbId, parentId, existing);
        ensureNameUnique(kbId, parentId, name, existing.getId());
        String oldPath = existing.getPath();
        String newPath = KbCategoryPaths.buildPath(parentId, parent == null ? null : parent.getPath(),
                existing.getId());
        existing.setParentId(parentId);
        existing.setName(name);
        existing.setSortOrder(sortOrder);
        existing.setPath(newPath);
        existing.setUpdatedAt(now);
        existing.setUpdatedBy(userId);
        categoryMapper.updateById(existing);
        if (!newPath.equals(oldPath)) {
            refreshDescendantPaths(kbId, oldPath, newPath, now, userId);
        }
        auditSupport.record(userId, orgId, "KB_CATEGORY", existing.getId(), AuditAction.UPDATE,
                "修改知识库分类：" + name, Map.of("kbId", kbId, "parentId", parentId));
        return toDto(existing, List.of());
    }

    @Transactional
    public void delete(Long id) {
        if (id == null) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        KbCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        Long children = categoryMapper.selectCount(new LambdaQueryWrapper<KbCategory>()
                .eq(KbCategory::getParentId, id));
        if (children != null && children > 0) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_HAS_CHILDREN);
        }
        Long articles = articleMapper.selectCount(new LambdaQueryWrapper<KbArticle>()
                .eq(KbArticle::getCategoryId, id));
        if (articles != null && articles > 0) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_HAS_ARTICLE);
        }
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        categoryMapper.deleteById(id);
        auditSupport.record(userId, orgId, "KB_CATEGORY", id, AuditAction.DELETE,
                "删除知识库分类：" + category.getName(), Map.of("kbId", category.getKbId()));
    }

    private KbCategory resolveParent(Long kbId, long parentId, KbCategory self) {
        if (parentId == 0L) {
            return null;
        }
        KbCategory parent = categoryMapper.selectById(parentId);
        if (parent == null || !kbId.equals(parent.getKbId())) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        if (self != null && (parentId == self.getId()
                || parent.getPath().startsWith(self.getPath() + "/"))) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        return parent;
    }

    private void ensureNameUnique(Long kbId, long parentId, String name, Long excludeId) {
        LambdaQueryWrapper<KbCategory> wrapper = new LambdaQueryWrapper<KbCategory>()
                .eq(KbCategory::getKbId, kbId)
                .eq(KbCategory::getParentId, parentId)
                .eq(KbCategory::getName, name);
        if (excludeId != null) {
            wrapper.ne(KbCategory::getId, excludeId);
        }
        Long count = categoryMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NAME_DUPLICATE);
        }
    }

    private void refreshDescendantPaths(Long kbId, String oldPath, String newPath, Instant now, long userId) {
        List<KbCategory> descendants = categoryMapper.selectList(new LambdaQueryWrapper<KbCategory>()
                .eq(KbCategory::getKbId, kbId)
                .likeRight(KbCategory::getPath, oldPath + "/"));
        for (KbCategory child : descendants) {
            child.setPath(KbCategoryPaths.replacePrefix(oldPath, newPath, child.getPath()));
            child.setUpdatedAt(now);
            child.setUpdatedBy(userId);
            categoryMapper.updateById(child);
        }
    }

    private List<KbCategoryDTO> buildTree(List<KbCategory> categories) {
        Map<Long, KbCategoryDTO> nodeMap = new HashMap<>();
        for (KbCategory category : categories) {
            nodeMap.put(category.getId(), toDto(category, new ArrayList<>()));
        }
        List<KbCategoryDTO> roots = new ArrayList<>();
        for (KbCategory category : categories) {
            KbCategoryDTO node = nodeMap.get(category.getId());
            Long parentId = category.getParentId();
            if (parentId == null || parentId == 0L || !nodeMap.containsKey(parentId)) {
                roots.add(node);
            } else {
                nodeMap.get(parentId).children().add(node);
            }
        }
        return roots;
    }

    private KbCategoryDTO toDto(KbCategory category, List<KbCategoryDTO> children) {
        return new KbCategoryDTO(category.getId(), category.getKbId(), category.getParentId(), category.getName(),
                category.getSortOrder() == null ? 0 : category.getSortOrder(), category.getPath(), children);
    }

    private long requireUserId() {
        return tenantCtxProvider.current().map(TenantContext::userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
    }

    private Long currentOrgId() {
        return tenantCtxProvider.current().map(TenantContext::orgId).orElse(null);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
