package com.eaio.iam.events;

import java.time.Instant;
import java.util.List;

public record UserRoleChangedEvent(String eventId, Instant occurredAt, long userId, String changeType,
                                   List<Long> roleIds, Long orgId, Long operatorId) {
    public UserRoleChangedEvent {
        roleIds = roleIds == null ? List.of() : List.copyOf(roleIds);
    }
}
