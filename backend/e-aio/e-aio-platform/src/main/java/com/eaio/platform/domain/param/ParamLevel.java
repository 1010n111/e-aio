package com.eaio.platform.domain.param;

import java.util.Locale;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.PlatformErrorCode;

public enum ParamLevel {

    SYSTEM,
    ORG,
    USER;

    public int priority() {
        return switch (this) {
            case USER -> 3;
            case ORG -> 2;
            case SYSTEM -> 1;
        };
    }

    public static ParamLevel fromName(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessException(PlatformErrorCode.PARAM_SCOPE_INVALID, "参数级别不得为空（SYSTEM/ORG/USER）");
        }
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(PlatformErrorCode.PARAM_SCOPE_INVALID,
                    "未登记的参数级别：" + name + "（只认 SYSTEM/ORG/USER）");
        }
    }

    public boolean accepts(long ownerId) {
        return this == SYSTEM ? ownerId == 0 : ownerId > 0;
    }
}
