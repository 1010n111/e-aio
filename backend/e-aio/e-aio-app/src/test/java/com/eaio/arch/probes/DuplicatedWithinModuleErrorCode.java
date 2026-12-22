package com.eaio.arch.probes;

import com.eaio.common.api.BusinessErrorCode;

public enum DuplicatedWithinModuleErrorCode implements BusinessErrorCode {

    FIRST(20001, "第一个"),
    SECOND(20001, "第二个（重号）");

    private final int code;
    private final String message;

    DuplicatedWithinModuleErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public int getCode() {
        return code;
    }

    @Override
    public String getMessage() {
        return message;
    }
}
