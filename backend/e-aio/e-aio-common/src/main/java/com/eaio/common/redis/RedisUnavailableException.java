package com.eaio.common.redis;

import com.eaio.common.exception.SystemException;

public class RedisUnavailableException extends SystemException {

    public RedisUnavailableException(String message) {
        super(message);
    }

    public RedisUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
