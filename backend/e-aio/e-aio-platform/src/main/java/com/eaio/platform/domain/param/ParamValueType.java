package com.eaio.platform.domain.param;

import java.util.Locale;

import com.eaio.common.exception.BusinessException;
import com.eaio.platform.api.PlatformErrorCode;

public enum ParamValueType {

    STRING,
    INT,
    BOOL,
    DECIMAL,
    JSON,
    SECRET;

    public boolean secret() {
        return this == SECRET;
    }

    public static ParamValueType fromName(String name) {
        if (name == null || name.isBlank()) {
            throw new BusinessException(PlatformErrorCode.PARAM_TYPE_MISMATCH, "参数值类型不得为空");
        }
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BusinessException(PlatformErrorCode.PARAM_TYPE_MISMATCH,
                    "未登记的参数值类型：" + name + "（只认 STRING/INT/BOOL/DECIMAL/JSON/SECRET）");
        }
    }
}
