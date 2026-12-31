package com.eaio.portal.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.eaio.common.api.PageResult;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.TenantContext;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserOrgDTO;
import com.eaio.oa.api.TodoApi;
import com.eaio.oa.api.dto.TodoCountDTO;
import com.eaio.oa.api.dto.TodoDTO;
import com.eaio.oa.api.dto.TodoQuery;
import com.eaio.platform.api.NoticeApi;
import com.eaio.platform.api.dto.NoticeDTO;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.QuickEntryDTO;
import com.eaio.portal.api.dto.WorkbenchDTO;
import com.eaio.portal.infrastructure.persistence.entity.MessageEntity;
import com.eaio.portal.infrastructure.persistence.mapper.MessageMapper;
import com.eaio.portal.support.PortalProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkbenchAggregatorTest {

    private final UserApi userApi = mock(UserApi.class);
    private final OrgApi orgApi = mock(OrgApi.class);
    private final PermissionApi permissionApi = mock(PermissionApi.class);
    private final TodoApi todoApi = mock(TodoApi.class);
    private final NoticeApi noticeApi = mock(NoticeApi.class);
    private final QuickEntryService quickEntryService = mock(QuickEntryService.class);
    private final MessageMapper messageMapper = mock(MessageMapper.class);
    private final TenantCtxProvider tenantCtxProvider = mock(TenantCtxProvider.class);
    private final PortalProperties properties = new PortalProperties();
    private final WorkbenchAggregator aggregator = new WorkbenchAggregator(userApi, orgApi, permissionApi,
            todoApi, noticeApi, quickEntryService, messageMapper, tenantCtxProvider, properties);

    @BeforeEach
    void setUp() {
        when(tenantCtxProvider.require()).thenReturn(new TenantContext(7L, "u", 2L, "/1/2/", false, "s", 1));
    }

    @Test
    void aggregatesAllSectionsWithPrimaryOrg() {
        when(userApi.get(7L)).thenReturn(Optional.of(new UserDTO(7L, "u", "nick", "real", "138", "a@b.c",
                "EMPLOYEE", "ACTIVE", false, false, "LOCAL", Instant.now(), null,
                List.of(new UserOrgDTO(2L, "其他", false, "ACTIVE"),
                        new UserOrgDTO(3L, "主组织", true, "ACTIVE")),
                List.of())));
        when(orgApi.get(3L)).thenReturn(Optional.of(new OrgNodeDTO(3L, "org", "主组织", "主", "DEPT",
                2L, "/1/3/", 2, "ACTIVE", null, 0)));
        when(permissionApi.menuTree(7L)).thenReturn(List.of());
        when(quickEntryService.getQuickEntries()).thenReturn(
                List.of(new QuickEntryDTO(1L, "待办", null, "/oa/todo", null, 0)));
        when(todoApi.getCounts()).thenReturn(List.of(new TodoCountDTO("OA", 3L)));
        when(todoApi.getMyTodos(any(TodoQuery.class))).thenReturn(PageResult.from(1, 10, 1, List.of(
                new TodoDTO(1L, "OA", "s1", "title", null, "/oa/todo", null, null, "HIGH", null,
                        "PENDING", null, false))));
        when(noticeApi.getUnread()).thenReturn(List.of(
                new NoticeDTO(1L, "n1", "c", "ALL", "PUBLISHED", Instant.now(), null, false, false, null, 0)));
        when(messageMapper.countUnread(7L)).thenReturn(2);
        when(messageMapper.findRecentUnread(7L, 5)).thenReturn(List.of(message(9L)));

        WorkbenchDTO result = aggregator.aggregate();

        assertThat(result.degradedSections()).isEmpty();
        assertThat(result.profile().orgId()).isEqualTo(3L);
        assertThat(result.profile().orgName()).isEqualTo("主组织");
        assertThat(result.quickEntries()).hasSize(1);
        assertThat(result.todoCounts()).hasSize(1);
        assertThat(result.todoPreview()).hasSize(1);
        assertThat(result.unreadNoticeCount()).isEqualTo(1);
        assertThat(result.recentNotices()).hasSize(1);
        assertThat(result.unreadMessageCount()).isEqualTo(2);
        assertThat(result.recentMessages()).hasSize(1);
        assertThat(result.recentMessages().get(0).read()).isFalse();
    }

    @Test
    void degradesFailedUpstreamSectionWithoutFailingWorkbench() {
        when(userApi.get(7L)).thenThrow(new IllegalStateException("iam down"));
        when(permissionApi.menuTree(7L)).thenThrow(new IllegalStateException("iam down"));
        when(todoApi.getCounts()).thenThrow(new IllegalStateException("oa down"));
        when(noticeApi.getUnread()).thenThrow(new IllegalStateException("platform down"));
        when(messageMapper.countUnread(7L)).thenReturn(1);
        when(messageMapper.findRecentUnread(7L, 5)).thenReturn(List.of(message(9L)));

        WorkbenchDTO result = aggregator.aggregate();

        assertThat(result.profile()).isNull();
        assertThat(result.menus()).isEmpty();
        assertThat(result.todoCounts()).isEmpty();
        assertThat(result.todoPreview()).isEmpty();
        assertThat(result.unreadNoticeCount()).isZero();
        assertThat(result.recentMessages()).hasSize(1);
        assertThat(result.degradedSections()).extracting("section")
                .containsExactly("profile", "menus", "todos", "notices");
        assertThat(result.degradedSections()).extracting("errorCode")
                .containsExactly(PortalErrorCode.WORKBENCH_PROFILE_DEGRADED.getCode(),
                        PortalErrorCode.WORKBENCH_MENU_DEGRADED.getCode(),
                        PortalErrorCode.WORKBENCH_TODO_DEGRADED.getCode(),
                        PortalErrorCode.WORKBENCH_NOTICE_DEGRADED.getCode());
    }

    private MessageEntity message(long id) {
        MessageEntity entity = new MessageEntity();
        entity.setId(id);
        entity.setCategory("SYSTEM");
        entity.setTitle("消息");
        entity.setPublishedAt(Instant.now());
        return entity;
    }
}
