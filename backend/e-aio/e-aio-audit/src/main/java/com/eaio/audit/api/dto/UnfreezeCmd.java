package com.eaio.audit.api.dto;

public record UnfreezeCmd(String chainKey, String reason, String confirmToken) {
}
