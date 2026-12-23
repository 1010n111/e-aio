package com.eaio.mdm.api.events;

import java.time.Instant;

import com.eaio.mdm.api.MdTypeChangeType;

public record MasterDataTypeChangedEvent(
        String eventId,
        String typeCode,
        MdTypeChangeType changeType,
        Long orgId,
        Long operatorId,
        Instant occurredAt) {
}
