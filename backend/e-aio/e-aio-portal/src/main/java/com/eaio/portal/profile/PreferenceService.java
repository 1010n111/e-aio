package com.eaio.portal.profile;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.eaio.common.exception.BusinessException;
import com.eaio.common.id.IdGenerator;
import com.eaio.common.json.JsonUtils;
import com.eaio.portal.api.PortalErrorCode;
import com.eaio.portal.infrastructure.persistence.entity.PreferenceEntity;
import com.eaio.portal.infrastructure.persistence.mapper.PreferenceMapper;
import com.eaio.portal.support.PortalProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "spring.datasource.url")
public class PreferenceService {

    public static final String THEME = "theme";
    public static final String LANGUAGE = "language";
    public static final String SIDEBAR_COLLAPSED = "sidebarCollapsed";
    public static final String MESSAGE_PAGE_SIZE = "messagePageSize";
    public static final String MESSAGE_POLL_SECONDS = "messagePollSeconds";
    public static final String NOTIFY_CHANNELS = "notifyChannels";

    private static final Map<String, Object> DEFAULTS = defaults();

    private final PreferenceMapper mapper;
    private final IdGenerator ids;
    private final PortalProperties properties;

    public PreferenceService(PreferenceMapper mapper, IdGenerator ids, PortalProperties properties) {
        this.mapper = mapper;
        this.ids = ids;
        this.properties = properties;
    }

    public Map<String, Object> get(long userId) {
        Map<String, Object> result = new LinkedHashMap<>(DEFAULTS);
        List<String> allowed = allowedKeys();
        List<PreferenceEntity> rows = mapper.selectList(Wrappers.<PreferenceEntity>lambdaQuery()
                .eq(PreferenceEntity::getUserId, userId));
        for (PreferenceEntity row : rows) {
            if (allowed.contains(row.getPrefKey()) && row.getPrefValue() != null) {
                result.put(row.getPrefKey(), JsonUtils.fromJson(row.getPrefValue(), Object.class));
            }
        }
        return result;
    }

    @Transactional
    public void save(long userId, Map<String, Object> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        List<String> allowed = allowedKeys();
        Set<String> channels = enabledChannels();
        Map<String, String> normalized = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            String key = entry.getKey();
            if (key == null || !allowed.contains(key)) {
                throw new BusinessException(PortalErrorCode.PREFERENCE_KEY_INVALID);
            }
            normalized.put(key, JsonUtils.toJson(validate(key, entry.getValue(), channels)));
        }
        Instant now = Instant.now();
        for (Map.Entry<String, String> entry : normalized.entrySet()) {
            PreferenceEntity entity = new PreferenceEntity();
            entity.setId(ids.nextId());
            entity.setUserId(userId);
            entity.setPrefKey(entry.getKey());
            entity.setPrefValue(entry.getValue());
            entity.setCreatedAt(now);
            entity.setCreatedBy(userId);
            entity.setUpdatedAt(now);
            entity.setUpdatedBy(userId);
            entity.setVersion(0);
            entity.setDeleted(false);
            mapper.upsert(entity);
        }
    }

    private List<String> allowedKeys() {
        List<String> keys = properties.getPreference().getAllowedKeys();
        return keys == null ? List.copyOf(DEFAULTS.keySet()) : keys;
    }

    private Set<String> enabledChannels() {
        List<String> channels = properties.getNotify().getChannels();
        if (channels == null || channels.isEmpty()) {
            channels = List.of("SITE");
        }
        Set<String> normalized = new LinkedHashSet<>();
        for (String channel : channels) {
            if (channel != null) {
                normalized.add(channel.trim().toUpperCase(Locale.ROOT));
            }
        }
        return normalized;
    }

    private static Object validate(String key, Object value, Set<String> channels) {
        return switch (key) {
            case THEME -> {
                if (!(value instanceof String text) || !Set.of("light", "dark").contains(text)) {
                    throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
                }
                yield text;
            }
            case LANGUAGE -> {
                if (!(value instanceof String text) || text.isBlank() || text.length() > 32) {
                    throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
                }
                yield text;
            }
            case SIDEBAR_COLLAPSED -> {
                if (!(value instanceof Boolean)) {
                    throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
                }
                yield value;
            }
            case MESSAGE_PAGE_SIZE -> intInRange(value, 10, 100);
            case MESSAGE_POLL_SECONDS -> intInRange(value, 10, 300);
            case NOTIFY_CHANNELS -> channels(value, channels);
            default -> throw new BusinessException(PortalErrorCode.PREFERENCE_KEY_INVALID);
        };
    }

    private static int intInRange(Object value, int min, int max) {
        if (!(value instanceof Number number) || number.doubleValue() != number.longValue()) {
            throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
        }
        long numberValue = number.longValue();
        if (numberValue < min || numberValue > max) {
            throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
        }
        return (int) numberValue;
    }

    private static List<String> channels(Object value, Set<String> enabled) {
        if (!(value instanceof Collection<?> items)) {
            throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
        }
        Set<String> result = new LinkedHashSet<>();
        for (Object item : items) {
            if (!(item instanceof String text)) {
                throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
            }
            String channel = text.trim().toUpperCase(Locale.ROOT);
            if (!enabled.contains(channel)) {
                throw new BusinessException(PortalErrorCode.PREFERENCE_VALUE_INVALID);
            }
            result.add(channel);
        }
        return new ArrayList<>(result);
    }

    private static Map<String, Object> defaults() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(THEME, "light");
        result.put(LANGUAGE, "zh-CN");
        result.put(SIDEBAR_COLLAPSED, false);
        result.put(MESSAGE_PAGE_SIZE, 20);
        result.put(MESSAGE_POLL_SECONDS, 30);
        result.put(NOTIFY_CHANNELS, List.of("SITE"));
        return Collections.unmodifiableMap(result);
    }
}
