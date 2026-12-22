package com.eaio.workflow.application.timeout;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.eaio.workflow.domain.instance.ProcessTask;
import com.eaio.workflow.infrastructure.persistence.mapper.ProcessTaskMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.datasource.url")
public class TimeoutScanService {

    public static final int BATCH_LIMIT = 200;

    private static final Logger log = LoggerFactory.getLogger(TimeoutScanService.class);

    private final ProcessTaskMapper taskMapper;
    private final TimeoutTaskProcessor processor;
    private final TimeoutScanLocker locker;

    public TimeoutScanService(ProcessTaskMapper taskMapper, TimeoutTaskProcessor processor,
            TimeoutScanLocker locker) {
        this.taskMapper = taskMapper;
        this.processor = processor;
        this.locker = locker;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void scheduledScan() {
        Optional<TimeoutScanLocker.LockHandle> handle = locker.tryLock();
        if (handle.isEmpty()) {
            return;
        }
        try {
            scanOnce(Instant.now());
        } catch (RuntimeException ex) {
            log.error("流程超时扫描失败", ex);
        } finally {
            handle.get().release();
        }
    }

    public void scanOnce(Instant now) {
        List<ProcessTask> tasks = taskMapper.selectDueForTimeout(now, BATCH_LIMIT);
        if (tasks == null || tasks.isEmpty()) {
            return;
        }
        for (ProcessTask task : tasks) {
            try {
                processor.process(task.getId(), now);
            } catch (RuntimeException ex) {
                log.error("流程任务超时处理失败 taskId={}", task.getId(), ex);
            }
        }
    }
}
