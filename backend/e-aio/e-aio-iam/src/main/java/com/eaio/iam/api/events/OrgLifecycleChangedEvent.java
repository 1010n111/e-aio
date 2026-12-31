package com.eaio.iam.api.events;

import java.time.Instant;

public record OrgLifecycleChangedEvent(String eventId, Instant occurredAt, long nodeId, String fromState,
                                       String toState, String reason, int affectedUserCount, Long handoverToOrgId,
                                       Long operatorId) {
}
