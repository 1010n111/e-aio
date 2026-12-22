package com.eaio.workflow.application.timeout;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TimeoutScanServiceTest {

    private static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");

    private final ProcessTaskMapper taskMapper = mock(ProcessTaskMapper.class);
    private final TimeoutTaskProcessor processor = mock(TimeoutTaskProcessor.class);
    private final TimeoutScanLocker locker = mock(TimeoutScanLocker.class);
    private final TimeoutScanLocker.LockHandle handle = mock(TimeoutScanLocker.LockHandle.class);
    private final TimeoutScanService service = new TimeoutScanService(taskMapper, processor, locker);

    @BeforeEach
    void setUp() {
        when(locker.tryLock()).thenReturn(Optional.of(handle));
    }

    @Test
    @DisplayName("到点查询以当前时间与 200 条上限执行，并逐条处理")
    void scansDueTasksUpToBatchLimitWithGivenClock() {
        ProcessTask first = task(1L);
        ProcessTask second = task(2L);
        when(taskMapper.selectDueForTimeout(NOW, TimeoutScanService.BATCH_LIMIT)).thenReturn(List.of(first, second));

        service.scanOnce(NOW);

        verify(taskMapper).selectDueForTimeout(NOW, 200);
        verify(processor).process(1L, NOW);
        verify(processor).process(2L, NOW);
    }

    @Test
    @DisplayName("单条任务处理异常不影响后续任务")
    void isolatesFailureBetweenTasks() {
        when(taskMapper.selectDueForTimeout(NOW, TimeoutScanService.BATCH_LIMIT))
                .thenReturn(List.of(task(1L), task(2L)));
        doThrow(new IllegalStateException("boom")).when(processor).process(1L, NOW);

        service.scanOnce(NOW);

        verify(processor).process(1L, NOW);
        verify(processor).process(2L, NOW);
    }

    @Test
    @DisplayName("调度扫描持有锁时执行并在结束后释放")
    void scheduledScanRunsUnderLockAndReleases() {
        when(taskMapper.selectDueForTimeout(any(), anyInt())).thenReturn(List.of(task(1L)));

        service.scheduledScan();

        verify(locker).tryLock();
        verify(processor).process(eq(1L), any(Instant.class));
        verify(handle).release();
    }

    @Test
    @DisplayName("其他实例持有锁时跳过本轮扫描且不查询任务")
    void scheduledScanSkipsWhenLockUnavailable() {
        when(locker.tryLock()).thenReturn(Optional.empty());

        service.scheduledScan();

        verify(taskMapper, never()).selectDueForTimeout(any(), anyInt());
        verify(processor, never()).process(anyLong(), any());
        verify(handle, never()).release();
    }

    @Test
    @DisplayName("处理中途异常仍释放锁")
    void scheduledScanReleasesLockOnFailure() {
        when(taskMapper.selectDueForTimeout(any(), anyInt())).thenThrow(new IllegalStateException("db down"));

        service.scheduledScan();

        verify(handle).release();
    }

    private static ProcessTask task(long id) {
        ProcessTask task = new ProcessTask();
        task.setId(id);
        task.setInstanceId(10L);
        task.setStatus("PENDING");
        task.setDueAt(NOW.minusSeconds(60));
        return task;
    }
}
