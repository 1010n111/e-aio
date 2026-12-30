package com.eaio.oa.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.KbArticleDTO;
import com.eaio.oa.api.dto.KbArticleSaveCmd;
import com.eaio.oa.api.dto.KbSearchQuery;
import com.eaio.oa.support.OaAuditSupport;
import com.eaio.oa.support.OaProperties;
import com.eaio.oa.todo.TodoAggregator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class KbArticleServiceTest {

    @BeforeAll
    static void initLambdaCache() {
        KbLambdaCache.init();
    }

    private KbArticleMapper articleMapper;
    private KbMapper kbMapper;
    private KbCategoryMapper categoryMapper;
    private KbService kbService;
    private IdGenerator idGenerator;
    private TenantCtxProvider tenantCtxProvider;
    private UserApi userApi;
    private OaProperties properties;
    private OaAuditSupport auditSupport;
    private KbArticleService service;

    @BeforeEach
    void setUp() {
        articleMapper = mock(KbArticleMapper.class);
        kbMapper = mock(KbMapper.class);
        categoryMapper = mock(KbCategoryMapper.class);
        kbService = mock(KbService.class);
        idGenerator = mock(IdGenerator.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        userApi = mock(UserApi.class);
        properties = new OaProperties();
        auditSupport = mock(OaAuditSupport.class);
        service = new KbArticleService(articleMapper, kbMapper, categoryMapper, kbService, idGenerator,
                tenantCtxProvider, userApi, properties, auditSupport);
        login(100L);
    }

    @Test
    void getIncrementsViewCountAndReturnsPlusOne() {
        when(articleMapper.selectById(7L)).thenReturn(article(7L, 1L, 100L, "DRAFT", 0L));
        when(kbMapper.selectById(1L)).thenReturn(kb(1L, "ORG", "ACTIVE", 1L, 100L));

        KbArticleDTO dto = service.get(7L);

        assertThat(dto.viewCount()).isEqualTo(1L);
        verify(articleMapper).incrementViewCount(7L);
    }

    @Test
    void nonAuthorCannotReadUnpublishedArticle() {
        login(200L);
        when(articleMapper.selectById(7L)).thenReturn(article(7L, 1L, 100L, "DRAFT", 0L));
        when(kbMapper.selectById(1L)).thenReturn(kb(1L, "PUBLIC", "ACTIVE", 1L, 999L));

        assertThatThrownBy(() -> service.get(7L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_ARTICLE_NOT_PUBLISHED.getCode());
        verify(articleMapper, never()).incrementViewCount(any(Long.class));
    }

    @Test
    void searchRejectsEmptyKeywordAndScope() {
        assertThatThrownBy(() -> service.searchArticles(new KbSearchQuery(null, null, "   ", 1, 10)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_SEARCH_QUERY_INVALID.getCode());
        verify(articleMapper, never()).selectPage(any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchCapsPageSizeAndEscapesLikeKeyword() {
        when(kbMapper.selectById(1L)).thenReturn(kb(1L, "ORG", "ACTIVE", 1L, 100L));
        when(articleMapper.selectPage(any(), any())).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.searchArticles(new KbSearchQuery(1L, null, "a%_b\\c", 1, 999));

        assertThat(result.getPageSize()).isEqualTo(50L);
        ArgumentCaptor<LambdaQueryWrapper<KbArticle>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        ArgumentCaptor<Page<KbArticle>> pageCaptor = ArgumentCaptor.forClass(Page.class);
        verify(articleMapper).selectPage(pageCaptor.capture(), wrapperCaptor.capture());
        assertThat(pageCaptor.getValue().getSize()).isEqualTo(50L);
        LambdaQueryWrapper<KbArticle> wrapper = wrapperCaptor.getValue();
        wrapper.getSqlSegment();
        String expected = "%" + TodoAggregator.escapeLike("a%_b\\c") + "%";
        assertThat(wrapper.getParamNameValuePairs().values()).contains(expected);
        assertThat(wrapper.getSqlSegment()).containsIgnoringCase("ILIKE").contains("ESCAPE '\\'");
    }

    @Test
    void publishDraftSetsPublishedAt() {
        when(articleMapper.selectById(7L)).thenReturn(article(7L, 1L, 100L, "DRAFT", 0L));
        when(kbMapper.selectById(1L)).thenReturn(kb(1L, "ORG", "ACTIVE", 1L, 100L));

        KbArticleDTO dto = service.publish(7L);

        assertThat(dto.status()).isEqualTo("PUBLISHED");
        assertThat(dto.publishedAt()).isNotNull();
        verify(articleMapper).updateById(any(KbArticle.class));
    }

    @Test
    void publishPublishedArticleRejected() {
        when(articleMapper.selectById(7L)).thenReturn(article(7L, 1L, 100L, "PUBLISHED", 3L));
        when(kbMapper.selectById(1L)).thenReturn(kb(1L, "ORG", "ACTIVE", 1L, 100L));

        assertThatThrownBy(() -> service.publish(7L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_ARTICLE_STATUS_INVALID.getCode());
    }

    @Test
    void publishRejectedWhenKbDisabled() {
        when(articleMapper.selectById(7L)).thenReturn(article(7L, 1L, 100L, "DRAFT", 0L));
        when(kbMapper.selectById(1L)).thenReturn(kb(1L, "ORG", "DISABLED", 1L, 100L));

        assertThatThrownBy(() -> service.publish(7L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(10000);
    }

    @Test
    void archiveStateMachine() {
        when(articleMapper.selectById(7L)).thenReturn(article(7L, 1L, 100L, "PUBLISHED", 3L));
        assertThat(service.archive(7L).status()).isEqualTo("ARCHIVED");

        when(articleMapper.selectById(8L)).thenReturn(article(8L, 1L, 100L, "ARCHIVED", 3L));
        assertThatThrownBy(() -> service.archive(8L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_ARTICLE_STATUS_INVALID.getCode());
    }

    @Test
    void saveRejectsBlankTitle() {
        assertThatThrownBy(() -> service.save(new KbArticleSaveCmd(null, 1L, 0L, "  ", "c", "MARKDOWN", null)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(10000);
        verify(articleMapper, never()).insert(any(KbArticle.class));
    }

    private void login(long userId) {
        when(tenantCtxProvider.current()).thenReturn(
                Optional.of(new TenantContext(userId, "u", 1L, "/", false, "s", 0)));
    }

    private static KbArticle article(Long id, Long kbId, Long authorId, String status, long viewCount) {
        KbArticle article = new KbArticle();
        article.setId(id);
        article.setKbId(kbId);
        article.setCategoryId(0L);
        article.setTitle("标题");
        article.setContent("正文");
        article.setContentFormat("MARKDOWN");
        article.setStatus(status);
        article.setAuthorId(authorId);
        article.setViewCount(viewCount);
        article.setTags("[]");
        return article;
    }

    private static Kb kb(Long id, String visibility, String status, Long orgId, Long ownerId) {
        Kb kb = new Kb();
        kb.setId(id);
        kb.setVisibility(visibility);
        kb.setStatus(status);
        kb.setOrgId(orgId);
        kb.setOwnerId(ownerId);
        return kb;
    }
}
