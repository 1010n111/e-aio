package com.eaio.platform.infrastructure.scheduler;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

import com.eaio.common.id.IdGenerator;
import com.eaio.platform.application.job.JobExecutor;
import com.eaio.platform.application.job.JobHandlerRegistry;
import com.eaio.platform.application.job.JobParams;
import com.eaio.platform.application.job.JobRetryScanner;
import com.eaio.platform.domain.job.Job;
import com.eaio.platform.domain.job.JobCron;
import com.eaio.platform.domain.job.JobLockHandle;
import com.eaio.platform.domain.job.JobLockWindow;
import com.eaio.platform.domain.job.JobTriggerType;
import com.eaio.platform.infrastructure.persistence.JobRunStore;
import com.eaio.platform.infrastructure.persistence.JobStore;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Component;

@Component
public class JobSchedulerRegistrar {

    private static final Logger log = LoggerFactory.getLogger(JobSchedulerRegistrar.class);

    private static final Duration RETRY_SCAN_INTERVAL = Duration.ofSeconds(30);

    private static final Duration RETRY_SCAN_LOCK_AT_MOST = Duration.ofMinutes(5);

    private final JobStore store;
    private final JobRunStore runs;
    private final JobExecutor executor;
    private final JobRetryScanner retryScanner;
    private final JobHandlerRegistry handlers;
    private final JobLocker locker;
    private final JobParams params;
    private final IdGenerator idGenerator;

    private final Map<String, ScheduledFuture<?>> scheduled = new ConcurrentHashMap<>();

    private ThreadPoolTaskScheduler scheduler;
    private volatile boolean started;

    public JobSchedulerRegistrar(JobStore store, JobRunStore runs, JobExecutor executor, JobRetryScanner retryScanner,
            JobHandlerRegistry handlers, JobLocker locker, JobParams params, IdGenerator idGenerator) {
        this.store = store;
        this.runs = runs;
        this.executor = executor;
        this.retryScanner = retryScanner;
        this.handlers = handlers;
        this.locker = locker;
        this.params = params;
        this.idGenerator = idGenerator;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        if (!store.available() || !runs.available() || !locker.available()) {
            log.warn("定时任务调度未启动：需要数据库（读 job 表）与分布式锁；"
                    + "本实例不会执行任何任务（无库也能启动的既定口径）");
            return;
        }
        ThreadPoolTaskScheduler pool = new ThreadPoolTaskScheduler();
        pool.setPoolSize(params.schedulerPoolSize());
        pool.setThreadNamePrefix("eaio-job-scheduler-");
        pool.setDaemon(true);
        pool.setWaitForTasksToCompleteOnShutdown(true);
        pool.setAwaitTerminationSeconds(30);
        pool.initialize();
        this.scheduler = pool;
        this.started = true;
        scheduleAll();
        scheduleRetryScan();
    }

    public int scheduleAll() {
        if (!started) {
            return 0;
        }
        int count = 0;
        List<Job> jobs = store.all();
        for (Job job : jobs) {
            if (schedule(job)) {
                count++;
            }
        }
        log.info("任务调度注册完成：库里 {} 条，成功挂上 {} 条（未启用的任务不排期）", jobs.size(), count);
        return count;
    }

    public boolean schedule(Job job) {
        if (!started) {
            return false;
        }
        String jobCode = job.getJobCode();
        if (!job.isEnabled()) {
            cancel(jobCode);
            return false;
        }
        if (!JobCron.isValid(job.getCron())) {
            cancel(jobCode);
            log.error("任务 cron 非法，已跳过调度（不阻断启动）：jobCode={} cron={}（Spring 6 段，"
                    + "不支持 Quartz 的 ?/L/W/#，3.4.6）", jobCode, job.getCron());
            return false;
        }
        if (!handlers.contains(job.getHandlerCode())) {
            cancel(jobCode);
            log.error("任务处理点未注册，已跳过调度（不阻断启动）：jobCode={} handlerCode={}"
                    + "（可执行点只能来自代码注册的 JobHandler Bean，3.4.1）", jobCode, job.getHandlerCode());
            return false;
        }
        cancel(jobCode);
        CronTrigger trigger = new CronTrigger(job.getCron().trim());
        ScheduledFuture<?> future = scheduler.schedule(() -> run(jobCode), trigger);
        scheduled.put(jobCode, future);
        Instant next = JobCron.nextRun(job.getCron(), Instant.now()).orElse(null);
        store.updateNextRunTime(jobCode, next);
        log.info("任务已排期：jobCode={} cron={} 下次={}", jobCode, job.getCron(), next);
        return true;
    }

    public void cancel(String jobCode) {
        ScheduledFuture<?> future = scheduled.remove(jobCode);
        if (future != null) {
            future.cancel(false);
            log.info("任务已取消调度：jobCode={}", jobCode);
        }
        if (started) {
            store.updateNextRunTime(jobCode, null);
        }
    }

    public boolean isScheduled(String jobCode) {
        ScheduledFuture<?> future = scheduled.get(jobCode);
        return future != null && !future.isCancelled() && !future.isDone();
    }

    public boolean isStarted() {
        return started;
    }

    public void run(String jobCode) {
        Job job = store.rowByCode(jobCode);
        if (job == null) {
            log.warn("任务已不存在，取消调度：jobCode={}", jobCode);
            cancel(jobCode);
            return;
        }
        Optional<JobLockHandle> lock = locker.tryLock(JobLockWindow.lockName(jobCode),
                JobLockWindow.lockAtMostFor(job));
        if (lock.isEmpty()) {
            log.debug("未取到任务锁，跳过本次：jobCode={}", jobCode);
            return;
        }
        try {
            if (!job.isEnabled()) {
                log.info("任务已停用，取消调度并跳过本次：jobCode={}", jobCode);
                cancel(jobCode);
                return;
            }
            if (!handlers.contains(job.getHandlerCode())) {
                log.error("任务处理点未注册，跳过本次：jobCode={} handlerCode={}", jobCode, job.getHandlerCode());
                return;
            }
            Instant now = Instant.now();
            if (!job.isAllowConcurrent() && runs.hasRunning(jobCode, JobLockWindow.staleBefore(job, now))) {
                executor.recordSkipped(job, JobTriggerType.CRON,
                        "上一次执行仍在运行且未允许并发（allow_concurrent = false，3.4.6）");
                return;
            }
            executor.runUnderLock(job, JobTriggerType.CRON, null, idGenerator.nextStr());
        } finally {
            lock.get().release();
        }
    }

    private void scheduleRetryScan() {
        scheduler.scheduleWithFixedDelay(() -> {
            Optional<JobLockHandle> lock = locker.tryLock(JobLockWindow.retryScanLockName(), RETRY_SCAN_LOCK_AT_MOST);
            if (lock.isEmpty()) {
                return;
            }
            try {
                retryScanner.scanOnce();
            } catch (Exception e) {
                log.error("重投扫描失败（本轮不做任何事，30 秒后重试）：{}", e.toString(), e);
            } finally {
                lock.get().release();
            }
        }, RETRY_SCAN_INTERVAL);
        log.info("重投扫描已挂载：每 {} 秒一批（platform.job.retry-batch-size={}），锁名={}",
                RETRY_SCAN_INTERVAL.toSeconds(), params.retryBatchSize(), JobLockWindow.retryScanLockName());
    }

    @PreDestroy
    public void shutdown() {
        if (scheduler != null) {
            scheduler.shutdown();
            log.info("任务调度器已停止");
        }
    }
}
