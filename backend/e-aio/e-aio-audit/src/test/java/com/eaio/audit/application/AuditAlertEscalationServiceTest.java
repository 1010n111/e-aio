package com.eaio.audit.application;

import com.eaio.audit.infrastructure.persistence.entity.AlertEntity;
import com.eaio.audit.infrastructure.persistence.mapper.AuditAlertMapper;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditAlertEscalationServiceTest {

    private AuditAlertMapper alertMapper;
    private AuditAlertEscalationService service;

    private final Instant now = Instant.parse("2026-12-30T10:00:00Z");

    @BeforeEach
    void setUp() {
        alertMapper = mock(AuditAlertMapper.class);
        service = new AuditAlertEscalationService(alertMapper, AuditAlertNotificationService.disabled());
    }

    @Test
    void openAlertOlderThanThresholdIsCandidate() {
        AlertEntity alert = alert(1L, "OPEN", now.minus(25, ChronoUnit.HOURS));
        assertThat(AuditAlertEscalationService.shouldEscalate(alert, now, 1440)).isTrue();
    }

    @Test
    void recentOpenAlertIsNotCandidate() {
        AlertEntity alert = alert(2L, "OPEN", now.minus(1, ChronoUnit.HOURS));
        assertThat(AuditAlertEscalationService.shouldEscalate(alert, now, 1440)).isFalse();
    }

    @Test
    void nonOpenStatusIsNeverCandidate() {
        for (String status : List.of("ACKED", "ESCALATED", "CLOSED")) {
            AlertEntity alert = alert(3L, status, now.minus(30, ChronoUnit.DAYS));
            assertThat(AuditAlertEscalationService.shouldEscalate(alert, now, 1440))
                    .as("status=%s", status).isFalse();
        }
    }

    @Test
    void missingCreatedAtIsNotCandidate() {
        assertThat(AuditAlertEscalationService.shouldEscalate(alert(4L, "OPEN", null), now, 1440)).isFalse();
        assertThat(AuditAlertEscalationService.shouldEscalate(null, now, 1440)).isFalse();
    }

    @Test
    void escalateUpdatesOnlyEligibleRowsAndReturnsCount() {
        AlertEntity stale = alert(10L, "OPEN", now.minus(25, ChronoUnit.HOURS));
        AlertEntity fresh = alert(11L, "OPEN", now.minus(1, ChronoUnit.HOURS));
        AlertEntity acked = alert(12L, "ACKED", now.minus(25, ChronoUnit.HOURS));
        when(alertMapper.selectOpenForEscalation(any(Instant.class), anyInt()))
                .thenReturn(List.of(stale, fresh, acked));
        when(alertMapper.escalate(eq(10L), any(Instant.class))).thenReturn(1);

        int escalated = service.escalate(now, 1440);

        assertThat(escalated).isEqualTo(1);
        verify(alertMapper).escalate(eq(10L), eq(now));
        verify(alertMapper, never()).escalate(eq(11L), any(Instant.class));
        verify(alertMapper, never()).escalate(eq(12L), any(Instant.class));
        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(alertMapper).selectOpenForEscalation(cutoff.capture(), eq(AuditAlertEscalationService.BATCH_SIZE));
        assertThat(cutoff.getValue()).isEqualTo(now.minus(1440, ChronoUnit.MINUTES));
    }

    @Test
    void escalateWithoutRowsIsNoop() {
        when(alertMapper.selectOpenForEscalation(any(Instant.class), anyInt())).thenReturn(List.of());
        assertThat(service.escalate(now, 60)).isZero();
        verify(alertMapper, never()).escalate(anyLong(), any(Instant.class));
    }

    private static AlertEntity alert(long id, String status, Instant createdAt) {
        AlertEntity entity = new AlertEntity();
        entity.setId(id);
        entity.setAckStatus(status);
        entity.setCreatedAt(createdAt);
        return entity;
    }
}
