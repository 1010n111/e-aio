package com.eaio.portal.application;

import java.util.ArrayList;
import java.util.List;

import com.eaio.common.api.PageResult;
import com.eaio.common.exception.BusinessException;
import com.eaio.iam.api.OrgApi;
import com.eaio.iam.api.PermissionApi;
import com.eaio.iam.api.TenantCtxProvider;
import com.eaio.iam.api.UserApi;
import com.eaio.iam.api.dto.MenuNodeDTO;
import com.eaio.iam.api.dto.OrgNodeDTO;
import com.eaio.iam.api.dto.UserDTO;
import com.eaio.iam.api.dto.UserOrgDTO;
import com.eaio.oa.api.TodoApi;
import com.eaio.oa.api.dto.TodoCountDTO;
import com.eaio.oa.api.dto.TodoDTO;
import com.eaio.oa.api.dto.TodoQuery;
import com.eaio.platform.api.NoticeApi;
import com.eaio.platform.api.dto.NoticeDTO;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.api.dto.DegradedSectionDTO;
import com.eaio.portal.api.dto.MessageBriefDTO;
import com.eaio.portal.api.dto.NoticeBriefDTO;
import com.eaio.portal.api.dto.ProfileBriefDTO;
import com.eaio.portal.api.dto.QuickEntryDTO;
import com.eaio.portal.api.dto.WorkbenchDTO;
import com.eaio.portal.infrastructure.persistence.mapper.MessageMapper;
import com.eaio.portal.support.PortalProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class WorkbenchAggregator {

    private final UserApi userApi;
    private final OrgApi orgApi;
    private final PermissionApi permissionApi;
    private final TodoApi todoApi;
    private final NoticeApi noticeApi;
    private final QuickEntryService quickEntryService;
    private final MessageMapper messageMapper;
    private final TenantCtxProvider tenantCtxProvider;
    private final PortalProperties properties;

    public WorkbenchAggregator(UserApi userApi, OrgApi orgApi, PermissionApi permissionApi, TodoApi todoApi,
            NoticeApi noticeApi, QuickEntryService quickEntryService, MessageMapper messageMapper,
            TenantCtxProvider tenantCtxProvider, PortalProperties properties) {
        this.userApi = userApi;
        this.orgApi = orgApi;
        this.permissionApi = permissionApi;
        this.todoApi = todoApi;
        this.noticeApi = noticeApi;
        this.quickEntryService = quickEntryService;
        this.messageMapper = messageMapper;
        this.tenantCtxProvider = tenantCtxProvider;
        this.properties = properties;
    }

    public WorkbenchDTO aggregate() {
        long userId = tenantCtxProvider.require().userId();
        List<DegradedSectionDTO> degraded = new ArrayList<>();

        ProfileBriefDTO profile = null;
        try {
            UserDTO user = userApi.get(userId)
                    .orElseThrow(() -> new BusinessException(PortalErrorCode.WORKBENCH_PROFILE_DEGRADED));
            Long orgId = null;
            if (user.orgs() != null) {
                for (UserOrgDTO userOrg : user.orgs()) {
                    if (Boolean.TRUE.equals(userOrg.primaryOrg())) {
                        orgId = userOrg.orgId();
                        break;
                    }
                }
            }
            String orgName = null;
            if (orgId != null) {
                OrgNodeDTO org = orgApi.get(orgId).orElse(null);
                orgName = org == null ? null : org.name();
            }
            profile = new ProfileBriefDTO(user.id(), user.username(), user.nickname(), user.email(), user.mobile(),
                    orgId, orgName, user.lastLoginAt());
        } catch (Exception ex) {
            degraded.add(degraded("profile", PortalErrorCode.WORKBENCH_PROFILE_DEGRADED));
        }

        List<MenuNodeDTO> menus = List.of();
        try {
            List<MenuNodeDTO> loaded = permissionApi.menuTree(userId);
            menus = loaded == null ? List.of() : loaded;
        } catch (Exception ex) {
            degraded.add(degraded("menus", PortalErrorCode.WORKBENCH_MENU_DEGRADED));
        }

        List<QuickEntryDTO> quickEntries = quickEntryService.getQuickEntries();

        List<TodoCountDTO> todoCounts = List.of();
        List<TodoDTO> todoPreview = List.of();
        try {
            List<TodoCountDTO> counts = todoApi.getCounts();
            todoCounts = counts == null ? List.of() : counts;
            TodoQuery query = new TodoQuery("PENDING", null, null, 1,
                    properties.getWorkbench().getTodoPreviewLimit());
            PageResult<TodoDTO> page = todoApi.getMyTodos(query);
            todoPreview = page == null || page.getRecords() == null ? List.of() : page.getRecords();
        } catch (Exception ex) {
            degraded.add(degraded("todos", PortalErrorCode.WORKBENCH_TODO_DEGRADED));
            todoCounts = List.of();
            todoPreview = List.of();
        }

        int unreadNoticeCount = 0;
        List<NoticeBriefDTO> recentNotices = List.of();
        try {
            List<NoticeDTO> unread = noticeApi.getUnread();
            if (unread != null) {
                unreadNoticeCount = unread.size();
                recentNotices = unread.stream()
                        .limit(Math.max(0, properties.getWorkbench().getNoticePreviewLimit()))
                        .map(notice -> new NoticeBriefDTO(notice.id(), notice.title(), notice.publishTime()))
                        .toList();
            }
        } catch (Exception ex) {
            degraded.add(degraded("notices", PortalErrorCode.WORKBENCH_NOTICE_DEGRADED));
        }

        int unreadMessageCount = messageMapper.countUnread(userId);
        int messageLimit = Math.max(0, properties.getWorkbench().getMessagePreviewLimit());
        List<MessageBriefDTO> recentMessages = messageMapper.findRecentUnread(userId, messageLimit).stream()
                .map(entity -> new MessageBriefDTO(entity.getId(), entity.getCategory(), entity.getTitle(),
                        entity.getPublishedAt(), false))
                .toList();

        return new WorkbenchDTO(profile, menus, quickEntries, todoCounts, todoPreview,
                unreadNoticeCount, recentNotices, unreadMessageCount, recentMessages, degraded);
    }

    private DegradedSectionDTO degraded(String section, PortalErrorCode code) {
        return new DegradedSectionDTO(section, code.getCode(), code.getMessage());
    }
}
