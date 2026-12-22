package com.eaio.platform.domain.param;

import java.math.BigDecimal;

import com.eaio.common.exception.BusinessException;
import com.eaio.common.exception.JsonException;
import com.eaio.common.json.JsonUtils;
import com.eaio.platform.api.PlatformErrorCode;

public final class ParamValueCodec {

    private ParamValueCodec() {
    }

    public static boolean isValid(String raw, ParamValueType type) {
        if (raw == null) {
            return true;
        }
        try {
            switch (type) {
                case INT -> Long.parseLong(raw.trim());
                case BOOL -> parseBool(raw);
                case DECIMAL -> new BigDecimal(raw.trim());
                case JSON -> JsonUtils.fromJson(raw, Object.class);
                default -> {
                    return true;
                }
            }
            return true;
        } catch (NumberFormatException | JsonException | BusinessException e) {
            return false;
        }
    }

    public static String normalize(String raw, ParamValueType type) {
        if (raw == null) {
            return null;
        }
        if (!isValid(raw, type)) {
            throw new BusinessException(PlatformErrorCode.PARAM_TYPE_MISMATCH,
                    "参数值与类型 " + type + " 不匹配：" + abbreviate(raw));
        }
        return switch (type) {
            case INT -> String.valueOf(Long.parseLong(raw.trim()));
            case BOOL -> String.valueOf(parseBool(raw));
            case DECIMAL -> new BigDecimal(raw.trim()).stripTrailingZeros().toPlainString();
            default -> raw;
        };
    }

    public static int toInt(String raw, String key) {
        try {
            return Integer.parseInt(require(raw, key).trim());
        } catch (NumberFormatException e) {
            throw mismatch(key, raw, ParamValueType.INT);
        }
    }

    public static boolean toBool(String raw, String key) {
        try {
            return parseBool(require(raw, key));
        } catch (BusinessException e) {
            throw mismatch(key, raw, ParamValueType.BOOL);
        }
    }

    private static boolean parseBool(String raw) {
        String text = raw.trim();
        if ("true".equalsIgnoreCase(text)) {
            return true;
        }
        if ("false".equalsIgnoreCase(text)) {
            return false;
        }
        throw new BusinessException(PlatformErrorCode.PARAM_TYPE_MISMATCH, "不是布尔值：" + abbreviate(text));
    }

    private static String require(String raw, String key) {
        if (raw == null) {
            throw mismatch(key, null, ParamValueType.STRING);
        }
        return raw;
    }

    private static BusinessException mismatch(String key, String raw, ParamValueType expected) {
        return new BusinessException(PlatformErrorCode.PARAM_TYPE_MISMATCH,
                "参数 " + key + " 的值无法读成 " + expected + "：" + abbreviate(raw));
    }

    private static String abbreviate(String raw) {
        if (raw == null) {
            return "(null)";
        }
        return raw.length() <= 16 ? "***" : "***(" + raw.length() + " 字符)";
    }
}
