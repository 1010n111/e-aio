package com.eaio.mdm.application.instance;

import java.util.Map;

import com.eaio.common.api.ErrorCode;
import com.eaio.common.exception.BusinessException;
import com.eaio.mdm.api.MdmErrorCode;
import com.eaio.mdm.domain.config.MdAttribute;

public final class MdmQueryRules {

    public static final int MAX_PAGE_SIZE = 200;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_ATTR_FILTERS = 5;

    private MdmQueryRules() {
    }

    public static int pageSize(Integer value) {
        if (value == null || value <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        if (value > MAX_PAGE_SIZE) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "pageSize 不能超过 200");
        }
        return value;
    }

    public static String sortBy(String value) {
        if (value == null || value.isBlank()) {
            return "updated_at";
        }
        String normalized = value.trim();
        return switch (normalized) {
            case "created_at", "updated_at", "code", "name" -> normalized;
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID, "sortBy 不在白名单内");
        };
    }

    public static boolean ascending(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        String normalized = value.trim();
        if ("ASC".equalsIgnoreCase(normalized)) {
            return true;
        }
        if ("DESC".equalsIgnoreCase(normalized)) {
            return false;
        }
        throw new BusinessException(ErrorCode.PARAM_INVALID, "sortOrder 仅支持 ASC/DESC");
    }

    public static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    public static void validateAttrFilters(Map<String, String> attrFilters, Map<String, MdAttribute> enabled) {
        if (attrFilters == null || attrFilters.isEmpty()) {
            return;
        }
        if (attrFilters.size() > MAX_ATTR_FILTERS) {
            throw new BusinessException(MdmErrorCode.MDM_INSTANCE_VALIDATION_FAILED, "属性过滤最多 5 个");
        }
        if (enabled == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "属性过滤必须指定 typeCode");
        }
        for (String key : attrFilters.keySet()) {
            if (key == null || !enabled.containsKey(key)) {
                throw new BusinessException(MdmErrorCode.MDM_ATTRIBUTE_UNKNOWN);
            }
        }
    }
}
