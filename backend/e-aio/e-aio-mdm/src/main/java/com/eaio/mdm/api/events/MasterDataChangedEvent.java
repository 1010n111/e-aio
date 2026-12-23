package com.eaio.mdm.api.events;

import java.time.Instant;

import com.eaio.mdm.api.MdOperation;

public record MasterDataChangedEvent(
        String eventId,
        Instant occurredAt,
        String typeCode,
        Long instanceId,
        String code,
        MdOperation operation,
        Long orgId,
        Long mergedIntoId,
        Long operatorId,
        String traceId,
        int version) {
}
