package com.eaio.oa.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.oa.api.OaErrorCode;
import com.eaio.oa.api.dto.KbCategorySaveCmd;
import com.eaio.oa.support.OaAuditSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class KbCategoryServiceTest {

    @BeforeAll
    static void initLambdaCache() {
        KbLambdaCache.init();
    }

    private KbCategoryMapper categoryMapper;
    private KbArticleMapper articleMapper;
    private KbMapper kbMapper;
    private IdGenerator idGenerator;
    private TenantCtxProvider tenantCtxProvider;
    private OaAuditSupport auditSupport;
    private KbCategoryService service;

    @BeforeEach
    void setUp() {
        categoryMapper = mock(KbCategoryMapper.class);
        articleMapper = mock(KbArticleMapper.class);
        kbMapper = mock(KbMapper.class);
        idGenerator = mock(IdGenerator.class);
        tenantCtxProvider = mock(TenantCtxProvider.class);
        auditSupport = mock(OaAuditSupport.class);
        service = new KbCategoryService(categoryMapper, articleMapper, kbMapper, idGenerator,
                tenantCtxProvider, auditSupport);
        when(tenantCtxProvider.current()).thenReturn(
                Optional.of(new TenantContext(100L, "u", 1L, "/", false, "s", 0)));
    }

    @Test
    void createRootCategoryBuildsPath() {
        Kb kb = new Kb();
        kb.setId(1L);
        when(kbMapper.selectById(1L)).thenReturn(kb);
        when(idGenerator.nextId()).thenReturn(55L);
        when(categoryMapper.selectCount(any())).thenReturn(0L);

        var dto = service.save(new KbCategorySaveCmd(null, 1L, 0L, "根分类", 3));

        assertThat(dto.id()).isEqualTo(55L);
        assertThat(dto.path()).isEqualTo("/55");
        assertThat(dto.sortOrder()).isEqualTo(3);
        verify(categoryMapper).insert(any(KbCategory.class));
    }

    @Test
    void duplicateNameUnderSameParentRejected() {
        Kb kb = new Kb();
        kb.setId(1L);
        when(kbMapper.selectById(1L)).thenReturn(kb);
        when(categoryMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.save(new KbCategorySaveCmd(null, 1L, 0L, "重复", 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_CATEGORY_NAME_DUPLICATE.getCode());
        verify(categoryMapper, never()).insert(any(KbCategory.class));
    }

    @Test
    void moveToRootRefreshesDescendantPaths() {
        KbCategory existing = category(2L, 1L, 1L, "/1/2", "子分类");
        when(categoryMapper.selectById(2L)).thenReturn(existing);
        when(categoryMapper.selectCount(any())).thenReturn(0L);
        KbCategory child = category(3L, 1L, 2L, "/1/2/3", "孙分类");
        when(categoryMapper.selectList(any())).thenReturn(List.of(child));

        service.save(new KbCategorySaveCmd(2L, 1L, 0L, "子分类", 0));

        assertThat(existing.getPath()).isEqualTo("/2");
        assertThat(child.getPath()).isEqualTo("/2/3");
        verify(categoryMapper).updateById(existing);
        verify(categoryMapper).updateById(child);
    }

    @Test
    void moveUnderMissingParentRejected() {
        KbCategory existing = category(2L, 1L, 1L, "/1/2", "子分类");
        when(categoryMapper.selectById(2L)).thenReturn(existing);
        when(categoryMapper.selectById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.save(new KbCategorySaveCmd(2L, 1L, 9L, "子分类", 0)))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_CATEGORY_NOT_FOUND.getCode());
    }

    @Test
    void deleteRejectedWhenHasChildren() {
        when(categoryMapper.selectById(2L)).thenReturn(category(2L, 1L, 0L, "/2", "根"));
        when(categoryMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_CATEGORY_HAS_CHILDREN.getCode());
        verify(articleMapper, never()).selectCount(any());
        verify(categoryMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteRejectedWhenReferencedByArticle() {
        when(categoryMapper.selectById(2L)).thenReturn(category(2L, 1L, 0L, "/2", "根"));
        when(categoryMapper.selectCount(any())).thenReturn(0L);
        when(articleMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_CATEGORY_HAS_ARTICLE.getCode());
        verify(categoryMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void deleteLeafWithoutReferencesSucceeds() {
        when(categoryMapper.selectById(2L)).thenReturn(category(2L, 1L, 0L, "/2", "根"));
        when(categoryMapper.selectCount(any())).thenReturn(0L);
        when(articleMapper.selectCount(any())).thenReturn(0L);

        service.delete(2L);

        verify(categoryMapper).deleteById(2L);
    }

    @Test
    void deleteMissingCategoryRejected() {
        when(categoryMapper.selectById(404L)).thenReturn(null);
        assertThatThrownBy(() -> service.delete(404L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(OaErrorCode.KB_CATEGORY_NOT_FOUND.getCode());
    }

    private static KbCategory category(Long id, Long kbId, Long parentId, String path, String name) {
        KbCategory category = new KbCategory();
        category.setId(id);
        category.setKbId(kbId);
        category.setParentId(parentId);
        category.setPath(path);
        category.setName(name);
        category.setSortOrder(0);
        return category;
    }
}
