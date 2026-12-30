package com.eaio.portal.api.dto;

import java.util.List;

import com.eaio.iam.api.dto.MenuNodeDTO;
import com.eaio.oa.api.dto.TodoCountDTO;
import com.eaio.oa.api.dto.TodoDTO;

public record WorkbenchDTO(ProfileBriefDTO profile, List<MenuNodeDTO> menus,
                          List<QuickEntryDTO> quickEntries, List<TodoCountDTO> todoCounts,
                          List<TodoDTO> todoPreview, int unreadNoticeCount,
                          List<NoticeBriefDTO> recentNotices, int unreadMessageCount,
                          List<MessageBriefDTO> recentMessages,
                          List<DegradedSectionDTO> degradedSections) {
}
