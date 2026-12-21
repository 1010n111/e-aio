package com.eaio.iam.events;

import java.time.Instant;
import java.util.List;

public record PermissionChangedEvent(String eventId, Instant occurredAt, String subjectType, long subjectId,
                                     String changeType, List<Long> affectedUserIds, Long orgId, Long operatorId) {
    public PermissionChangedEvent {
        affectedUserIds = affectedUserIds == null ? null : List.copyOf(affectedUserIds);
    }
}
