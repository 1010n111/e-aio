package com.eaio.approval.application.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.eaio.approval.domain.outbox.ApprovalOutboxEvent;
import com.eaio.approval.infrastructure.persistence.mapper.ApprovalOutboxEventMapper;
import com.eaio.common.exception.BusinessException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ApprovalOutboxServiceTest {

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                ApprovalOutboxEvent.class);
    }

    private final ApprovalOutboxEventMapper mapper = mock(ApprovalOutboxEventMapper.class);
    private final ApprovalOutboxService service = new ApprovalOutboxService(mapper);

    @Test
    @DisplayName("DEAD 事件重投回到 PENDING")
    void retryDeadEventResetsToPending() {
        ApprovalOutboxEvent row = event("DEAD");
        when(mapper.selectById(1L)).thenReturn(row);
        when(mapper.update(any(), any())).thenReturn(1);

        service.retry(1L);

        verify(mapper).update(any(), any());
    }

    @Test
    @DisplayName("不存在或非 DEAD 事件拒绝重投")
    void retryRejectsMissingOrNonDead() {
        when(mapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> service.retry(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("发件箱事件不存在");

        when(mapper.selectById(2L)).thenReturn(event("PENDING"));
        assertThatThrownBy(() -> service.retry(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("仅 DEAD 状态事件可重投");
        verify(mapper, never()).update(any(), any());
    }

    @Test
    @DisplayName("并发状态变化时 CAS 更新失败")
    void retryFailsWhenStatusChangedConcurrently() {
        when(mapper.selectById(1L)).thenReturn(event("DEAD"));
        when(mapper.update(any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.retry(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("事件状态已变化");
    }

    private static ApprovalOutboxEvent event(String status) {
        ApprovalOutboxEvent row = new ApprovalOutboxEvent();
        row.setId(1L);
        row.setStatus(status);
        row.setRetryCount(5);
        assertThat(row.getId()).isEqualTo(1L);
        return row;
    }
}
