package com.eaio.audit.application;

import com.eaio.platform.api.SchedulerApi;
import com.eaio.platform.api.dto.JobDefinition;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuditJobSchedulerRegistrationTest {

    private SchedulerApi schedulerApi;
    private AuditJobSettings settings;
    private AuditJobSchedulerRegistration registration;

    @BeforeEach
    void setUp() {
        schedulerApi = mock(SchedulerApi.class);
        settings = mock(AuditJobSettings.class);
        when(settings.chainVerifyCron()).thenReturn("0 30 2 * * *");
        when(settings.alertEscalateCron()).thenReturn("0 0 * * * *");
        when(settings.archiveVerifyCron()).thenReturn("0 0 4 * * MON");
        registration = new AuditJobSchedulerRegistration(schedulerApi, settings);
    }

    @Test
    void registersThreeAuditJobsWithMatchingHandlersAndCrons() {
        registration.register();

        ArgumentCaptor<JobDefinition> captor = ArgumentCaptor.forClass(JobDefinition.class);
        verify(schedulerApi, times(3)).register(captor.capture());
        List<JobDefinition> definitions = captor.getAllValues();

        JobDefinition chain = find(definitions, AuditChainVerifyJob.CODE);
        assertThat(chain.handlerCode()).isEqualTo(AuditChainVerifyJob.CODE);
        assertThat(chain.cron()).isEqualTo("0 30 2 * * *");
        assertThat(chain.defaultEnabled()).isTrue();
        assertThat(chain.allowConcurrent()).isFalse();

        JobDefinition escalate = find(definitions, AuditAlertEscalationJob.CODE);
        assertThat(escalate.handlerCode()).isEqualTo(AuditAlertEscalationJob.CODE);
        assertThat(escalate.cron()).isEqualTo("0 0 * * * *");

        JobDefinition archiveVerify = find(definitions, AuditArchiveVerifyJob.CODE);
        assertThat(archiveVerify.handlerCode()).isEqualTo(AuditArchiveVerifyJob.CODE);
        assertThat(archiveVerify.cron()).isEqualTo("0 0 4 * * MON");
    }

    @Test
    void registrationFailureForOneJobDoesNotBlockOthersOrStartup() {
        doThrow(new RuntimeException("job table unavailable"))
                .when(schedulerApi).register(argThatCode(AuditChainVerifyJob.CODE));

        assertThatCode(() -> registration.register()).doesNotThrowAnyException();

        verify(schedulerApi, times(3)).register(any(JobDefinition.class));
    }

    private static JobDefinition find(List<JobDefinition> definitions, String code) {
        return definitions.stream()
                .filter(definition -> code.equals(definition.jobCode()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("missing job " + code));
    }

    private static JobDefinition argThatCode(String code) {
        return org.mockito.ArgumentMatchers.argThat(definition -> code.equals(definition.jobCode()));
    }
}
