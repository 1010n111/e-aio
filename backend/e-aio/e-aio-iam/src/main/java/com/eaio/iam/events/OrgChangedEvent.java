package com.eaio.iam.events;

import java.time.Instant;

public record OrgChangedEvent(String eventId, Instant occurredAt, long nodeId, String changeType, Long parentId,
                              String oldPath, String newPath, Long orgId, Long operatorId) {
}
