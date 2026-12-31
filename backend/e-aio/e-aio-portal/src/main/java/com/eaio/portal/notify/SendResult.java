package com.eaio.portal.notify;

public record SendResult(boolean ok, int errorCode, String errorMessage) {

    public static SendResult success() {
        return new SendResult(true, 0, null);
    }

    public static SendResult failure(int errorCode, String errorMessage) {
        return new SendResult(false, errorCode, errorMessage == null ? "SEND_FAILED" : errorMessage);
    }
}
