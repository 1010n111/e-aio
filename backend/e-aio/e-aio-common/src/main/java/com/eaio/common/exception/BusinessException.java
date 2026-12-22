package com.eaio.common.exception;

import com.eaio.common.api.BusinessErrorCode;

public class BusinessException extends RuntimeException {

    private final int code;
    private final Object data;

    public BusinessException(BusinessErrorCode errorCode) {
        this(errorCode.getCode(), errorCode.getMessage(), null);
    }

    public BusinessException(BusinessErrorCode errorCode, Throwable cause) {
        this(errorCode.getCode(), errorCode.getMessage(), null, cause);
    }

    public BusinessException(BusinessErrorCode errorCode, String message) {
        this(errorCode.getCode(), message, null);
    }

    public BusinessException(BusinessErrorCode errorCode, String message, Object data) {
        this(errorCode.getCode(), message, data, null);
    }

    public BusinessException(int code, String message) {
        this(code, message, null, null);
    }

    public BusinessException(int code, String message, Throwable cause) {
        this(code, message, null, cause);
    }

    public BusinessException(int code, String message, Object data, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.data = data;
    }

    public int getCode() {
        return code;
    }

    public Object getData() {
        return data;
    }
}
