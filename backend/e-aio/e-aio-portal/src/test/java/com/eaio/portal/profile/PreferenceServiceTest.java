package com.eaio.portal.profile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.infrastructure.persistence.entity.PreferenceEntity;
import com.eaio.portal.infrastructure.persistence.mapper.PreferenceMapper;
import com.eaio.portal.support.PortalProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PreferenceServiceTest {

    private PreferenceMapper mapper;
    private PortalProperties properties;
    private PreferenceService service;

    @BeforeEach
    void setUp() {
        mapper = mock(PreferenceMapper.class);
        IdGenerator ids = mock(IdGenerator.class);
        when(ids.nextId()).thenReturn(1001L, 1002L, 1003L, 1004L, 1005L, 1006L);
        properties = new PortalProperties();
        properties.getNotify().setChannels(List.of("site", "email"));
        service = new PreferenceService(mapper, ids, properties);
    }

    @Test
    @DisplayName("未保存偏好时返回全部默认值")
    void returnsDefaults() {
        when(mapper.selectList(any())).thenReturn(List.of());

        Map<String, Object> values = service.get(7L);

        assertThat(values).containsEntry(PreferenceService.THEME, "light")
                .containsEntry(PreferenceService.LANGUAGE, "zh-CN")
                .containsEntry(PreferenceService.SIDEBAR_COLLAPSED, false)
                .containsEntry(PreferenceService.MESSAGE_PAGE_SIZE, 20)
                .containsEntry(PreferenceService.MESSAGE_POLL_SECONDS, 30)
                .containsEntry(PreferenceService.NOTIFY_CHANNELS, List.of("SITE"));
    }

    @Test
    @DisplayName("已保存偏好覆盖对应默认值并合并返回")
    void mergesSavedValues() {
        when(mapper.selectList(any())).thenReturn(List.of(
                entity(PreferenceService.THEME, "\"dark\""),
                entity(PreferenceService.MESSAGE_PAGE_SIZE, "35")));

        Map<String, Object> values = service.get(7L);

        assertThat(values).containsEntry(PreferenceService.THEME, "dark")
                .containsEntry(PreferenceService.MESSAGE_PAGE_SIZE, 35)
                .containsEntry(PreferenceService.LANGUAGE, "zh-CN")
                .containsEntry(PreferenceService.MESSAGE_POLL_SECONDS, 30);
    }

    @Test
    @DisplayName("保存合法偏好写入 jsonb 文本并归一化渠道")
    void savesValidValues() {
        service.save(7L, Map.of(
                PreferenceService.THEME, "dark",
                PreferenceService.SIDEBAR_COLLAPSED, true,
                PreferenceService.MESSAGE_PAGE_SIZE, 50,
                PreferenceService.MESSAGE_POLL_SECONDS, 120,
                PreferenceService.NOTIFY_CHANNELS, List.of("site", "EMAIL")));

        ArgumentCaptor<PreferenceEntity> captor = ArgumentCaptor.forClass(PreferenceEntity.class);
        verify(mapper, times(5)).upsert(captor.capture());
        Map<String, String> saved = new java.util.LinkedHashMap<>();
        for (PreferenceEntity entity : captor.getAllValues()) {
            assertThat(entity.getUserId()).isEqualTo(7L);
            saved.put(entity.getPrefKey(), entity.getPrefValue());
        }
        assertThat(saved).containsEntry("theme", "\"dark\"")
                .containsEntry("sidebarCollapsed", "true")
                .containsEntry("messagePageSize", "50")
                .containsEntry("messagePollSeconds", "120")
                .containsEntry("notifyChannels", "[\"SITE\",\"EMAIL\"]");
        assertThat(JsonUtils.fromJson(saved.get("notifyChannels"), List.class)).containsExactly("SITE", "EMAIL");
    }

    @Test
    @DisplayName("非法偏好键返回 27016 且不落库")
    void rejectsUnknownKey() {
        assertThatThrownBy(() -> service.save(7L, Map.of("unknown", "x")))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(PortalErrorCode.PREFERENCE_KEY_INVALID.getCode());
        verifyNoInteractions(mapper);
    }

    @Test
    @DisplayName("pageSize/pollSeconds 越界与非整数返回 27017")
    void rejectsOutOfRangeNumbers() {
        for (Map<String, Object> invalid : List.<Map<String, Object>>of(
                Map.of(PreferenceService.MESSAGE_PAGE_SIZE, (Object) 9),
                Map.of(PreferenceService.MESSAGE_PAGE_SIZE, (Object) 101),
                Map.of(PreferenceService.MESSAGE_PAGE_SIZE, (Object) "20"),
                Map.of(PreferenceService.MESSAGE_POLL_SECONDS, (Object) 9),
                Map.of(PreferenceService.MESSAGE_POLL_SECONDS, (Object) 301),
                Map.of(PreferenceService.MESSAGE_POLL_SECONDS, (Object) 30.5))) {
            assertThatThrownBy(() -> service.save(7L, invalid))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getCode())
                    .isEqualTo(PortalErrorCode.PREFERENCE_VALUE_INVALID.getCode());
        }
        verify(mapper, never()).upsert(any());
    }

    @Test
    @DisplayName("未启用渠道与非法类型/主题返回 27017")
    void rejectsInvalidTypesAndChannels() {
        List<Map<String, Object>> invalid = new ArrayList<>();
        invalid.add(Map.<String, Object>of(PreferenceService.NOTIFY_CHANNELS, List.of("SMS")));
        invalid.add(Map.<String, Object>of(PreferenceService.NOTIFY_CHANNELS, "SITE"));
        invalid.add(Map.<String, Object>of(PreferenceService.THEME, "blue"));
        invalid.add(Map.<String, Object>of(PreferenceService.SIDEBAR_COLLAPSED, "true"));
        invalid.add(Map.<String, Object>of(PreferenceService.LANGUAGE, " "));
        for (Map<String, Object> values : invalid) {
            assertThatThrownBy(() -> service.save(7L, values))
                    .isInstanceOf(BusinessException.class)
                    .extracting(e -> ((BusinessException) e).getCode())
                    .isEqualTo(PortalErrorCode.PREFERENCE_VALUE_INVALID.getCode());
        }
        verify(mapper, never()).upsert(any());
    }

    @Test
    @DisplayName("空保存为无操作")
    void emptySaveNoOp() {
        service.save(7L, Map.of());

        verifyNoInteractions(mapper);
    }

    private static PreferenceEntity entity(String key, String value) {
        PreferenceEntity entity = new PreferenceEntity();
        entity.setPrefKey(key);
        entity.setPrefValue(value);
        return entity;
    }
}
