package com.eaio.portal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import com.eaio.audit.api.AuditApi;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.QuickEntrySaveCmd;
import com.eaio.portal.infrastructure.persistence.entity.QuickEntryEntity;
import com.eaio.portal.infrastructure.persistence.mapper.QuickEntryMapper;
import com.eaio.portal.support.PortalProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class QuickEntryServiceTest {

    private final QuickEntryMapper mapper = mock(QuickEntryMapper.class);
    private final PermissionApi permissionApi = mock(PermissionApi.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    private final AuditApi auditApi = mock(AuditApi.class);
    private final IdGenerator idGenerator = mock(IdGenerator.class);
    private final PortalProperties properties = new PortalProperties();
    private final QuickEntryService service = new QuickEntryService(mapper, permissionApi, tenantCtxProvider,
            auditApi, idGenerator, properties);

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(7L, "u", 2L, "/1/2/", false, "s", 1));
        when(tenantCtxProvider.current()).thenReturn(Optional.of(new TenantContext(7L, "u", 2L, "/1/2/", false, "s", 1)));
        when(mapper.selectList(any())).thenReturn(List.of());
        when(idGenerator.nextId()).thenReturn(1001L);
    }

    @Test
    void validatesRouteAgainstWhitelist() {
        assertThat(QuickEntryService.isValidRoute("/oa/todo")).isTrue();
        assertThat(QuickEntryService.isValidRoute("/portal/workbench")).isTrue();
        assertThat(QuickEntryService.isValidRoute("/iam")).isTrue();
        assertThat(QuickEntryService.isValidRoute("http://example.com/oa")).isFalse();
        assertThat(QuickEntryService.isValidRoute("//evil.com/oa")).isFalse();
        assertThat(QuickEntryService.isValidRoute("/oa//todo")).isFalse();
        assertThat(QuickEntryService.isValidRoute("/secret")).isFalse();
        assertThat(QuickEntryService.isValidRoute("/oa?x=1")).isFalse();
    }

    @Test
    void rejectsTooManyEntriesAndDuplicateRoutes() {
        List<QuickEntrySaveCmd> tooMany = java.util.stream.IntStream.range(0, 13)
                .mapToObj(i -> new QuickEntrySaveCmd(null, "n" + i, null, "/oa/" + i, null, i))
                .toList();
        assertThatThrownBy(() -> service.saveQuickEntries(tooMany))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(PortalErrorCode.QUICK_ENTRY_DUPLICATE.getCode());

        List<QuickEntrySaveCmd> duplicate = List.of(
                new QuickEntrySaveCmd(null, "a", null, "/oa/todo", null, 0),
                new QuickEntrySaveCmd(null, "b", null, "/oa/todo", null, 1));
        assertThatThrownBy(() -> service.saveQuickEntries(duplicate))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(PortalErrorCode.QUICK_ENTRY_DUPLICATE.getCode());
    }

    @Test
    void rejectsEntryWithoutPermission() {
        when(permissionApi.check(7L, "oa:todo:list")).thenReturn(false);
        List<QuickEntrySaveCmd> cmds = List.of(
                new QuickEntrySaveCmd(null, "待办", null, "/oa/todo", "oa:todo:list", 0));
        assertThatThrownBy(() -> service.saveQuickEntries(cmds))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(PortalErrorCode.QUICK_ENTRY_FORBIDDEN.getCode());
    }

    @Test
    void savesInOrderAndSoftDeletesRemovedEntries() {
        QuickEntryEntity removed = entry(11L, "/oa/todo", 0);
        QuickEntryEntity kept = entry(12L, "/iam/user", 1);
        when(mapper.selectList(any())).thenReturn(List.of(removed, kept));
        List<QuickEntrySaveCmd> cmds = List.of(
                new QuickEntrySaveCmd(12L, "用户", null, "/iam/user", null, 0),
                new QuickEntrySaveCmd(null, "公告", null, "/platform/notice", null, 1));
        service.saveQuickEntries(cmds);

        ArgumentCaptor<QuickEntryEntity> captor = ArgumentCaptor.forClass(QuickEntryEntity.class);
        verify(mapper, org.mockito.Mockito.atLeastOnce()).updateById(captor.capture());
        assertThat(removed.getDeleted()).isTrue();
        assertThat(kept.getDeleted()).isFalse();
        assertThat(kept.getSortOrder()).isZero();
        verify(mapper).insert(any(QuickEntryEntity.class));
        verify(auditApi).record(any());

        assertThatThrownBy(() -> service.saveQuickEntries(
                List.of(new QuickEntrySaveCmd(99L, "未知", null, "/oa/todo", null, 0))))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(PortalErrorCode.QUICK_ENTRY_NOT_FOUND.getCode());
    }

    @Test
    void rejectsDeleteOfMissingEntryAndSoftDeletesOwnEntry() {
        when(mapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.deleteQuickEntry(99L))
                .isInstanceOf(BusinessException.class)
                .extracting("code").isEqualTo(PortalErrorCode.QUICK_ENTRY_NOT_FOUND.getCode());

        QuickEntryEntity own = entry(12L, "/oa/todo", 0);
        when(mapper.selectOne(any())).thenReturn(own);
        service.deleteQuickEntry(12L);
        assertThat(own.getDeleted()).isTrue();
        verify(auditApi).record(any());
    }

    private QuickEntryEntity entry(long id, String route, int sortOrder) {
        QuickEntryEntity entity = new QuickEntryEntity();
        entity.setId(id);
        entity.setUserId(7L);
        entity.setName("name");
        entity.setRoute(route);
        entity.setSortOrder(sortOrder);
        entity.setDeleted(false);
        entity.setCreatedAt(java.time.Instant.now());
        return entity;
    }
}
