package com.eaio.oa.meeting;

import java.util.List;

import com.eaio.oa.api.dto.ActionItemDTO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class MeetingJsonSupport {

    private static final TypeReference<List<Long>> LONG_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<ActionItemDTO>> ACTION_ITEM_LIST = new TypeReference<>() {
    };

    private final ObjectMapper objectMapper;

    @Autowired
    public MeetingJsonSupport(ObjectProvider<ObjectMapper> objectMapperProvider) {
        ObjectMapper candidate = objectMapperProvider.getIfAvailable();
        this.objectMapper = candidate == null ? new ObjectMapper() : candidate;
    }

    public MeetingJsonSupport(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String writeIds(List<Long> ids) {
        try {
            return objectMapper.writeValueAsString(ids == null ? List.of() : ids);
        } catch (Exception ex) {
            throw new IllegalStateException("参与者序列化失败", ex);
        }
    }

    public List<Long> readIds(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<Long> ids = objectMapper.readValue(json, LONG_LIST);
            return ids == null ? List.of() : ids;
        } catch (Exception ex) {
            throw new IllegalStateException("参与者反序列化失败", ex);
        }
    }

    public String writeActionItems(List<ActionItemDTO> items) {
        try {
            return objectMapper.writeValueAsString(items == null ? List.of() : items);
        } catch (Exception ex) {
            throw new IllegalStateException("行动项序列化失败", ex);
        }
    }

    public List<ActionItemDTO> readActionItems(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<ActionItemDTO> items = objectMapper.readValue(json, ACTION_ITEM_LIST);
            return items == null ? List.of() : items;
        } catch (Exception ex) {
            throw new IllegalStateException("行动项反序列化失败", ex);
        }
    }
}
