package com.eaio.iam.events;

import java.time.Instant;
import java.time.LocalDate;

public record EmployeeChangedEvent(String eventId, Instant occurredAt, long employeeId, long userId,
                                   String changeType, Long orgId, Long positionId, LocalDate effectiveDate,
                                   Long operatorId) {
}
