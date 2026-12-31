package com.eaio.audit.api;

import java.util.List;

public interface AuditNotifyPort {

    long send(String category, String channel, String title, String content, List<Long> userIds,
            String idempotencyKey);
}
