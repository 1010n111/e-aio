package com.eaio.audit.api.dto;

public record ChainVerifyCmd(String chainKey, long fromSeq, long toSeq, boolean fullRecalc) {
}
