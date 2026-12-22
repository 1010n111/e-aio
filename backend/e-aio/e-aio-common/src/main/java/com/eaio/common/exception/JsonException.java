package com.eaio.common.exception;

import com.eaio.common.api.ErrorCode;

public class JsonException extends SystemException {

    public JsonException(String message) {
        super(message);
    }

    public JsonException(String message, Throwable cause) {
        super(message, cause);
    }

    public static JsonException of(String action, Throwable cause) {
        return new JsonException("JSON " + action + "失败：" + cause.getMessage(), cause);
    }

    public ErrorCode errorCode() {
        return ErrorCode.SYSTEM_ERROR;
    }
}
