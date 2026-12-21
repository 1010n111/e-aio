package com.eaio.audit.api.dto;

public record ProofExportCmd(String chainKey, long fromSeq, long toSeq, String reason) {
}
