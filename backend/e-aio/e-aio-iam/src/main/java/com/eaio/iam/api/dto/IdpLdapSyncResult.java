package com.eaio.iam.api.dto;

import java.time.Instant;

public record IdpLdapSyncResult(
        Long id,
        int total,
        int created,
        int updated,
        int failed,
        int skipped,
        String message,
        Instant finishedAt) {
}
