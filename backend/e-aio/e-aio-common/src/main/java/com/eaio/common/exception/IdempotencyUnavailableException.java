package com.eaio.common.exception;

import com.eaio.common.api.ErrorCode;

public class IdempotencyUnavailableException extends SystemException {

    public IdempotencyUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public ErrorCode errorCode() {
        return ErrorCode.IDEMPOTENCY_UNAVAILABLE;
    }
}
