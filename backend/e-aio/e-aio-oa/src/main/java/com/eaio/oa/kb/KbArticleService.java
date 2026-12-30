package com.eaio.oa.kb;

import java.time.Instant;
import java.util.HashMap;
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
import com.eaio.common.json.JsonUtils;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserBriefDTO;
import com.eaio.oa.api.KbApi;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.KbArticleDTO;
import com.eaio.oa.api.dto.KbArticleQuery;
import com.eaio.oa.api.dto.KbArticleSaveCmd;
import com.eaio.oa.api.dto.KbSearchQuery;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaProperties;
import com.eaio.oa.todo.TodoAggregator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class KbArticleService implements KbApi {

    private static final Set<String> FORMATS = Set.of("MARKDOWN", "TEXT");
    private static final int PAGE_SIZE_MAX = 100;
    private static final int SEARCH_PAGE_SIZE_HARD_MAX = 50;

    private final KbArticleMapper articleMapper;
    private final KbMapper kbMapper;
    private final KbCategoryMapper categoryMapper;
    private final KbService kbService;
    private final IdGenerator idGenerator;
    private final TenantCtxProvider tenantCtxProvider;
    private final UserApi userApi;
    private final OaProperties properties;
    private final OaAuditSupport auditSupport;

    public KbArticleService(KbArticleMapper articleMapper, KbMapper kbMapper, KbCategoryMapper categoryMapper,
            KbService kbService, IdGenerator idGenerator, TenantCtxProvider tenantCtxProvider, UserApi userApi,
            OaProperties properties, OaAuditSupport auditSupport) {
        this.articleMapper = articleMapper;
        this.kbMapper = kbMapper;
        this.categoryMapper = categoryMapper;
        this.kbService = kbService;
        this.idGenerator = idGenerator;
        this.tenantCtxProvider = tenantCtxProvider;
        this.userApi = userApi;
        this.properties = properties;
        this.auditSupport = auditSupport;
    }

    @Transactional(readOnly = true)
    public PageResult<KbArticleDTO> page(KbArticleQuery query) {
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        int pageNum = query == null || query.pageNum() <= 0 ? 1 : query.pageNum();
        int pageSize = query == null || query.pageSize() <= 0 ? 10 : Math.min(query.pageSize(), PAGE_SIZE_MAX);
        Long kbId = query == null ? null : query.kbId();
        LambdaQueryWrapper<KbArticle> wrapper = new LambdaQueryWrapper<>();
        if (kbId != null) {
            kbService.requireVisibleKb(kbId);
            wrapper.eq(KbArticle::getKbId, kbId);
        } else {
            List<Long> visibleIds = kbService.visibleKbIds(userId, orgId, false);
            if (visibleIds.isEmpty()) {
                return PageResult.empty(pageNum, pageSize);
            }
            wrapper.in(KbArticle::getKbId, visibleIds);
        }
        Long categoryId = query == null ? null : query.categoryId();
        List<Long> categoryIds = resolveCategoryIds(kbId, categoryId);
        if (categoryIds != null) {
            wrapper.in(KbArticle::getCategoryId, categoryIds);
        }
        String status = query == null ? null : trimToNull(query.status());
        if (status != null) {
            wrapper.eq(KbArticle::getStatus, status);
        }
        String keyword = query == null ? null : trimToNull(query.keyword());
        if (keyword != null) {
            applyKeyword(wrapper, keyword);
        }
        wrapper.and(w -> w.eq(KbArticle::getStatus, KbArticleStateMachine.PUBLISHED)
                .or().eq(KbArticle::getAuthorId, userId));
        wrapper.orderByDesc(KbArticle::getUpdatedAt).orderByDesc(KbArticle::getId);
        return selectPage(pageNum, pageSize, wrapper);
    }

    @Transactional
    public KbArticleDTO get(Long id) {
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        KbArticle article = articleMapper.selectById(id);
        if (article == null) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        Kb kb = kbMapper.selectById(article.getKbId());
        if (!KbVisibilityPolicy.canRead(kb, userId, orgId)) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        if (!KbArticleStateMachine.PUBLISHED.equals(article.getStatus())
                && !userIdEquals(article.getAuthorId(), userId)) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_PUBLISHED);
        }
        articleMapper.incrementViewCount(id);
        long viewCount = (article.getViewCount() == null ? 0L : article.getViewCount()) + 1;
        return toDto(article, authorName(article.getAuthorId()), viewCount);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<KbArticleDTO> searchArticles(KbSearchQuery query) {
        KbSearchQuery effective = query == null ? new KbSearchQuery(null, null, null, 1, 10) : query;
        String keyword = trimToNull(effective.keyword());
        Long kbId = effective.kbId();
        Long categoryId = effective.categoryId();
        if (keyword == null && kbId == null && categoryId == null) {
            throw new BusinessException(OaErrorCode.KB_SEARCH_QUERY_INVALID);
        }
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        int configuredMax = Math.max(properties.getKb().getSearchMaxResults(), 1);
        int cap = Math.min(configuredMax, SEARCH_PAGE_SIZE_HARD_MAX);
        int pageNum = effective.pageNum() <= 0 ? 1 : effective.pageNum();
        int pageSize = effective.pageSize() <= 0 ? 10 : Math.min(effective.pageSize(), cap);

        Long effectiveKbId = kbId;
        List<Long> categoryIds = null;
        if (categoryId != null) {
            KbCategory category = categoryMapper.selectById(categoryId);
            if (category == null) {
                throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
            }
            if (kbId != null && !kbId.equals(category.getKbId())) {
                throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
            }
            effectiveKbId = category.getKbId();
            categoryIds = subtreeCategoryIds(category);
        }

        List<Long> visibleKbIds;
        if (effectiveKbId != null) {
            Kb kb = kbMapper.selectById(effectiveKbId);
            if (!KbVisibilityPolicy.canRead(kb, userId, orgId) || !KbVisibilityPolicy.isActive(kb)) {
                throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
            }
            visibleKbIds = List.of(effectiveKbId);
        } else {
            visibleKbIds = kbService.visibleKbIds(userId, orgId, true);
            if (visibleKbIds.isEmpty()) {
                return PageResult.empty(pageNum, pageSize);
            }
        }

        LambdaQueryWrapper<KbArticle> wrapper = new LambdaQueryWrapper<KbArticle>()
                .eq(KbArticle::getStatus, KbArticleStateMachine.PUBLISHED)
                .in(KbArticle::getKbId, visibleKbIds);
        if (categoryIds != null) {
            wrapper.in(KbArticle::getCategoryId, categoryIds);
        }
        if (keyword != null) {
            applyKeyword(wrapper, keyword);
        }
        wrapper.orderByDesc(KbArticle::getPublishedAt).orderByDesc(KbArticle::getId);
        return selectPage(pageNum, pageSize, wrapper);
    }

    @Transactional
    public KbArticleDTO save(KbArticleSaveCmd cmd) {
        if (cmd == null || trimToNull(cmd.title()) == null || cmd.title().trim().length() > 256) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        String title = cmd.title().trim();
        String content = cmd.content() == null ? "" : cmd.content();
        String format = trimToNull(cmd.contentFormat());
        if (format == null) {
            format = "MARKDOWN";
        }
        if (!FORMATS.contains(format)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID);
        }
        String tagsJson = JsonUtils.toJson(cmd.tags() == null ? List.of() : cmd.tags());
        Instant now = Instant.now();

        if (cmd.id() == null) {
            if (cmd.kbId() == null) {
                throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
            }
            Kb kb = kbMapper.selectById(cmd.kbId());
            if (!KbVisibilityPolicy.canRead(kb, userId, orgId)) {
                throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
            }
            long categoryId = normalizeCategoryId(cmd.categoryId());
            validateCategory(cmd.kbId(), categoryId);
            KbArticle article = new KbArticle();
            article.setId(idGenerator.nextId());
            article.setKbId(cmd.kbId());
            article.setCategoryId(categoryId);
            article.setTitle(title);
            article.setContent(content);
            article.setContentFormat(format);
            article.setStatus(KbArticleStateMachine.DRAFT);
            article.setAuthorId(userId);
            article.setPublishedAt(null);
            article.setViewCount(0L);
            article.setTags(tagsJson);
            article.setSearchIndexed(false);
            article.setCreatedAt(now);
            article.setCreatedBy(userId);
            article.setUpdatedAt(now);
            article.setUpdatedBy(userId);
            article.setVersion(0);
            article.setDeleted(false);
            articleMapper.insert(article);
            auditSupport.record(userId, orgId, "KB_ARTICLE", article.getId(), AuditAction.CREATE,
                    "新建知识库文章：" + title, Map.of("kbId", cmd.kbId(), "status", article.getStatus()));
            return toDto(article, authorName(userId), null);
        }

        KbArticle article = articleMapper.selectById(cmd.id());
        if (article == null) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        Kb kb = kbMapper.selectById(article.getKbId());
        if (!userIdEquals(article.getAuthorId(), userId)
                && (kb == null || !userIdEquals(kb.getOwnerId(), userId))) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        if (cmd.kbId() != null && !cmd.kbId().equals(article.getKbId())) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        long categoryId = cmd.categoryId() == null ? article.getCategoryId() : normalizeCategoryId(cmd.categoryId());
        validateCategory(article.getKbId(), categoryId);
        article.setCategoryId(categoryId);
        article.setTitle(title);
        article.setContent(content);
        article.setContentFormat(format);
        if (cmd.tags() != null) {
            article.setTags(tagsJson);
        }
        article.setUpdatedAt(now);
        article.setUpdatedBy(userId);
        articleMapper.updateById(article);
        auditSupport.record(userId, orgId, "KB_ARTICLE", article.getId(), AuditAction.UPDATE,
                "修改知识库文章：" + title, Map.of("kbId", article.getKbId(), "status", article.getStatus()));
        return toDto(article, authorName(article.getAuthorId()), null);
    }

    @Transactional
    public KbArticleDTO publish(Long id) {
        KbArticle article = loadForTransition(id);
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        Kb kb = kbMapper.selectById(article.getKbId());
        if (kb == null) {
            throw new BusinessException(OaErrorCode.KB_NOT_FOUND);
        }
        if (!KbVisibilityPolicy.isActive(kb)) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "知识库已停用，不能发布文章");
        }
        validateCategory(article.getKbId(), article.getCategoryId());
        if (!KbArticleStateMachine.canPublish(article.getStatus())) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_STATUS_INVALID);
        }
        article.setStatus(KbArticleStateMachine.PUBLISHED);
        article.setPublishedAt(Instant.now());
        article.setUpdatedAt(Instant.now());
        article.setUpdatedBy(userId);
        articleMapper.updateById(article);
        auditSupport.record(userId, orgId, "KB_ARTICLE", article.getId(), AuditAction.APPROVE,
                "发布知识库文章：" + article.getTitle(), Map.of("kbId", article.getKbId()));
        return toDto(article, authorName(article.getAuthorId()), null);
    }

    @Transactional
    public KbArticleDTO archive(Long id) {
        KbArticle article = loadForTransition(id);
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        if (!KbArticleStateMachine.canArchive(article.getStatus())) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_STATUS_INVALID);
        }
        article.setStatus(KbArticleStateMachine.ARCHIVED);
        article.setUpdatedAt(Instant.now());
        article.setUpdatedBy(userId);
        articleMapper.updateById(article);
        auditSupport.record(userId, orgId, "KB_ARTICLE", article.getId(), AuditAction.ARCHIVE,
                "归档知识库文章：" + article.getTitle(), Map.of("kbId", article.getKbId()));
        return toDto(article, authorName(article.getAuthorId()), null);
    }

    @Transactional
    public void delete(Long id) {
        if (id == null) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        long userId = requireUserId();
        Long orgId = KbService.normalizedOrgId(currentOrgId());
        KbArticle article = articleMapper.selectById(id);
        if (article == null) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        Kb kb = kbMapper.selectById(article.getKbId());
        if (!userIdEquals(article.getAuthorId(), userId)
                && (kb == null || !userIdEquals(kb.getOwnerId(), userId))) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        articleMapper.deleteById(id);
        auditSupport.record(userId, orgId, "KB_ARTICLE", id, AuditAction.DELETE,
                "删除知识库文章：" + article.getTitle(), Map.of("kbId", article.getKbId()));
    }

    private KbArticle loadForTransition(Long id) {
        if (id == null) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        KbArticle article = articleMapper.selectById(id);
        if (article == null) {
            throw new BusinessException(OaErrorCode.KB_ARTICLE_NOT_FOUND);
        }
        return article;
    }

    private List<Long> resolveCategoryIds(Long kbId, Long categoryId) {
        if (categoryId == null) {
            return null;
        }
        KbCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
        if (kbId != null) {
            if (!kbId.equals(category.getKbId())) {
                throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
            }
        } else {
            Kb kb = kbMapper.selectById(category.getKbId());
            long userId = requireUserId();
            Long orgId = KbService.normalizedOrgId(currentOrgId());
            if (!KbVisibilityPolicy.canRead(kb, userId, orgId)) {
                throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
            }
        }
        return subtreeCategoryIds(category);
    }

    private List<Long> subtreeCategoryIds(KbCategory category) {
        String prefix = category.getPath() + "/";
        List<KbCategory> nodes = categoryMapper.selectList(new LambdaQueryWrapper<KbCategory>()
                .eq(KbCategory::getKbId, category.getKbId())
                .and(w -> w.eq(KbCategory::getPath, category.getPath())
                        .or().likeRight(KbCategory::getPath, prefix)));
        List<Long> ids = nodes.stream().map(KbCategory::getId).toList();
        return ids.isEmpty() ? List.of(-1L) : ids;
    }

    private void validateCategory(Long kbId, long categoryId) {
        if (categoryId == 0L) {
            return;
        }
        KbCategory category = categoryMapper.selectById(categoryId);
        if (category == null || !kbId.equals(category.getKbId())) {
            throw new BusinessException(OaErrorCode.KB_CATEGORY_NOT_FOUND);
        }
    }

    private long normalizeCategoryId(Long categoryId) {
        return categoryId == null ? 0L : categoryId;
    }

    private void applyKeyword(LambdaQueryWrapper<KbArticle> wrapper, String keyword) {
        String escaped = "%" + TodoAggregator.escapeLike(keyword) + "%";
        wrapper.and(w -> w.apply("title ILIKE {0} ESCAPE '\\'", escaped)
                .or().apply("content ILIKE {0} ESCAPE '\\'", escaped));
    }

    private PageResult<KbArticleDTO> selectPage(int pageNum, int pageSize, LambdaQueryWrapper<KbArticle> wrapper) {
        Page<KbArticle> page = articleMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        List<KbArticle> records = page.getRecords();
        Map<Long, String> names = loadAuthorNames(records);
        List<KbArticleDTO> dtos = records.stream()
                .map(article -> toDto(article, names.get(article.getAuthorId()), null))
                .toList();
        return PageResult.from(pageNum, pageSize, page.getTotal(), dtos);
    }

    private Map<Long, String> loadAuthorNames(List<KbArticle> records) {
        List<Long> authorIds = records.stream().map(KbArticle::getAuthorId).distinct().toList();
        if (authorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> names = new HashMap<>();
        try {
            List<UserBriefDTO> users = userApi.batchGet(authorIds);
            if (users != null) {
                for (UserBriefDTO user : users) {
                    if (user != null && user.id() != null) {
                        names.put(user.id(), displayName(user));
                    }
                }
            }
        } catch (RuntimeException ignored) {
            names.clear();
        }
        return names;
    }

    private String authorName(Long authorId) {
        if (authorId == null) {
            return null;
        }
        try {
            List<UserBriefDTO> users = userApi.batchGet(List.of(authorId));
            if (users != null && !users.isEmpty() && users.get(0) != null) {
                return displayName(users.get(0));
            }
        } catch (RuntimeException ignored) {
            return null;
        }
        return null;
    }

    private String displayName(UserBriefDTO user) {
        if (user.realName() != null && !user.realName().isBlank()) {
            return user.realName();
        }
        if (user.nickname() != null && !user.nickname().isBlank()) {
            return user.nickname();
        }
        return user.username();
    }

    private KbArticleDTO toDto(KbArticle article, String authorName, Long viewCountOverride) {
        long viewCount = viewCountOverride != null ? viewCountOverride
                : (article.getViewCount() == null ? 0L : article.getViewCount());
        return new KbArticleDTO(article.getId(), article.getKbId(), article.getCategoryId(), article.getTitle(),
                article.getContent(), article.getContentFormat(), article.getStatus(), article.getAuthorId(),
                authorName, article.getPublishedAt(), viewCount, parseTags(article.getTags()));
    }

    private List<String> parseTags(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return JsonUtils.toList(json, String.class);
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    private boolean userIdEquals(Long authorId, long userId) {
        return authorId != null && authorId == userId;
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
