package com.eaio.common.api;

import java.util.Objects;

public class Result<T> {

    private int code;

    private String message;

    private T data;

    private String traceId;

    public Result() {
    }

    public Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public static <T> Result<T> ok(T data) {
        return ok(data, ErrorCode.SUCCESS.getMessage());
    }

    public static <T> Result<T> ok(T data, String message) {
        return new Result<>(ErrorCode.SUCCESS_CODE, message, data);
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(int code, String message) {
        return new Result<>(code, message, null);
    }

    public static <T> Result<T> fail(BusinessErrorCode errorCode) {
        Objects.requireNonNull(errorCode, "errorCode 不能为空");
        return fail(errorCode.getCode(), errorCode.getMessage());
    }

    public boolean successful() {
        return code == ErrorCode.SUCCESS_CODE;
    }

    public int getCode() {
        return code;
    }

    public void setCode(int code) {
        this.code = code;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public T getData() {
        return data;
    }

    public void setData(T data) {
        this.data = data;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }
}
