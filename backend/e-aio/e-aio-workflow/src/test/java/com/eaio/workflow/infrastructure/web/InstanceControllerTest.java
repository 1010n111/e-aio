package com.eaio.workflow.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import com.eaio.workflow.api.dto.ProcessSource;
import com.eaio.workflow.api.dto.ProcessStartCmd;
import com.eaio.workflow.application.instance.InstanceAppService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class InstanceControllerTest {

    private final InstanceAppService service = mock(InstanceAppService.class);
    private final InstanceController controller = new InstanceController(service);

    @Test
    @DisplayName("直接发起接口忽略客户端伪造的 source 并固定为 DIRECT")
    void startForcesDirectSource() {
        when(service.start(any())).thenReturn(1L);
        ProcessStartCmd cmd = new ProcessStartCmd("expense", 2, "expense", "E-1", "报销", Map.of("amount", 10),
                "/biz/1", ProcessSource.APPROVAL, Map.of("amount", 10), Map.of("amount", 10));

        controller.start(cmd);

        ArgumentCaptor<ProcessStartCmd> captor = ArgumentCaptor.forClass(ProcessStartCmd.class);
        org.mockito.Mockito.verify(service).start(captor.capture());
        ProcessStartCmd started = captor.getValue();
        assertThat(started.source()).isEqualTo(ProcessSource.DIRECT);
        assertThat(started.defKey()).isEqualTo("expense");
        assertThat(started.bizId()).isEqualTo("E-1");
        assertThat(started.variables()).containsEntry("amount", 10);
        assertThat(started.formData()).containsEntry("amount", 10);
    }
}
