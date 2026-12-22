package com.eaio.common.exception;

import com.eaio.common.api.ErrorCode;

public class IdempotentReplayException extends BusinessException {

    public IdempotentReplayException() {
        super(ErrorCode.IDEMPOTENT_REPLAY);
    }
}
