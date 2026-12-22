package com.eaio.platform.application.job;

import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

import com.eaio.common.id.IdGenerator;
import com.eaio.platform.api.JobHandler;
import com.eaio.platform.api.dto.JobContext;
import com.eaio.platform.application.event.PlatformEventPublisher;
import com.eaio.platform.domain.job.Job;
import com.eaio.platform.domain.job.JobLockHandle;
import com.eaio.platform.domain.job.JobRetryPolicy;
import com.eaio.platform.domain.job.JobRun;
import com.eaio.platform.domain.job.JobRunStatus;
import com.eaio.platform.domain.job.JobTriggerType;
import com.eaio.platform.events.JobFailedEvent;
import com.eaio.platform.infrastructure.persistence.JobRunStore;
import com.eaio.platform.infrastructure.persistence.JobStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(JobExecutor.class);

    private static final int ERROR_MESSAGE_MAX = 2000;

    private static final AtomicLong THREAD_SEQ = new AtomicLong();

    private final JobRunStore runs;
    private final JobStore jobs;
    private final JobHandlerRegistry handlers;
    private final JobDtoMapper dtoMapper;
    private final PlatformEventPublisher publisher;
    private final IdGenerator idGenerator;
    private final ExecutorService workers;
    private final String nodeId;

    public JobExecutor(JobRunStore runs, JobStore jobs, JobHandlerRegistry handlers, JobDtoMapper dtoMapper,
            PlatformEventPublisher publisher, IdGenerator idGenerator) {
        this.runs = runs;
        this.jobs = jobs;
        this.handlers = handlers;
        this.dtoMapper = dtoMapper;
        this.publisher = publisher;
        this.idGenerator = idGenerator;
        this.workers = Executors.newCachedThreadPool(task -> {
            Thread thread = new Thread(task, "eaio-job-worker-" + THREAD_SEQ.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        this.nodeId = resolveNodeId();
    }

    public long runUnderLock(Job job, JobTriggerType triggerType, Map<String, String> params, String traceId) {
        Map<String, String> actual = paramsOf(job, params);
        long runId = createRun(job, triggerType, 1, traceId);
        invoke(job, runId, actual, 1, traceId);
        return runId;
    }

    public long submitNew(Job job, Map<String, String> params, String traceId, JobLockHandle lock) {
        Map<String, String> actual = paramsOf(job, params);
        long runId = createRun(job, JobTriggerType.MANUAL, 1, traceId);
        workers.execute(() -> {
            try {
                invoke(job, runId, actual, 1, traceId);
            } finally {
                releaseQuietly(lock);
            }
        });
        return runId;
    }

    public void submitClaimed(Job job, JobRun claimed, String traceId, JobLockHandle lock) {
        Integer claimedAttempt = claimed.getAttempt();
        int attempt = claimedAttempt == null ? 1 : Math.max(1, claimedAttempt);
        Map<String, String> params = paramsOf(job, null);
        workers.execute(() -> {
            try {
                invoke(job, claimed.getId(), params, attempt, traceId);
            } finally {
                releaseQuietly(lock);
            }
        });
    }

    public long recordSkipped(Job job, JobTriggerType triggerType, String reason) {
        Instant now = Instant.now();
        long runId = idGenerator.nextId();
        JobRun row = new JobRun();
        row.setId(runId);
        row.setJobCode(job.getJobCode());
        row.setTriggerType(triggerType.name());
        row.setStatus(JobRunStatus.SKIPPED.name());
        row.setAttempt(1);
        row.setStartTime(now);
        row.setEndTime(now);
        row.setDurationMs(0);
        row.setNodeId(nodeId);
        row.setErrorMessage(reason);
        row.setCreatedAt(now);
        runs.insert(row);
        jobs.updateLastRun(job.getJobCode(), now, JobRunStatus.SKIPPED.name());
        log.warn("任务本次未执行（记 SKIPPED）：jobCode={} triggerType={} 原因={}", job.getJobCode(), triggerType,
                reason);
        return runId;
    }

    public String nodeId() {
        return nodeId;
    }


    private long createRun(Job job, JobTriggerType triggerType, int attempt, String traceId) {
        Instant now = Instant.now();
        long runId = idGenerator.nextId();
        JobRun row = new JobRun();
        row.setId(runId);
        row.setJobCode(job.getJobCode());
        row.setTriggerType(triggerType.name());
        row.setStatus(JobRunStatus.RUNNING.name());
        row.setAttempt(attempt);
        row.setStartTime(now);
        row.setNodeId(nodeId);
        row.setTraceId(traceId);
        row.setCreatedAt(now);
        runs.insert(row);
        return runId;
    }

    private void invoke(Job job, long runId, Map<String, String> params, int attempt, String traceId) {
        Instant start = Instant.now();
        int timeoutSeconds = Math.max(1, job.getTimeoutSeconds());
        Instant deadline = start.plusSeconds(timeoutSeconds);
        JobHandler handler = handlers.find(job.getHandlerCode()).orElse(null);
        if (handler == null) {
            finish(job, runId, attempt, start, JobRunStatus.FAILED,
                    "任务处理点未注册：" + job.getHandlerCode() + "（可执行点只能来自代码注册的 JobHandler Bean）",
                    traceId);
            return;
        }
        JobContext context = new JobContext(job.getJobCode(), params, runId, attempt, traceId, deadline);
        Future<?> future = workers.submit(() -> handler.execute(context));
        try {
            future.get(timeoutSeconds, TimeUnit.SECONDS);
            finish(job, runId, attempt, start, JobRunStatus.SUCCESS, null, traceId);
        } catch (TimeoutException e) {
            future.cancel(true);
            finish(job, runId, attempt, start, JobRunStatus.TIMEOUT,
                    "执行超过 timeout_seconds=" + timeoutSeconds + "，线程已中断", traceId);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            finish(job, runId, attempt, start, JobRunStatus.FAILED, describe(cause), traceId);
        } catch (InterruptedException e) {
            future.cancel(true);
            Thread.currentThread().interrupt();
            finish(job, runId, attempt, start, JobRunStatus.TIMEOUT, "执行被中断（实例停机或线程被抢占）", traceId);
        }
    }

    private void finish(Job job, long runId, int attempt, Instant start, JobRunStatus status, String error,
            String traceId) {
        Instant now = Instant.now();
        int durationMs = (int) Math.min(Integer.MAX_VALUE, Duration.between(start, now).toMillis());
        String message = truncate(error);
        boolean retry = status != JobRunStatus.SUCCESS && JobRetryPolicy.canRetry(attempt, job.getRetryMax());
        JobRun row = new JobRun();
        row.setId(runId);
        row.setEndTime(now);
        row.setDurationMs(durationMs);
        row.setErrorMessage(message);
        if (retry) {
            row.setStatus(JobRunStatus.RETRYING.name());
            row.setAttempt(attempt + 1);
            row.setNextRetryTime(JobRetryPolicy.nextRetryAt(now, job.getBackoffSeconds(), attempt));
        } else {
            row.setStatus(status.name());
            row.setAttempt(attempt);
        }
        runs.updateById(row);
        if (!retry) {
            jobs.updateLastRun(job.getJobCode(), start, status.name());
        }
        if (status == JobRunStatus.SUCCESS) {
            log.info("任务执行成功：jobCode={} runId={} attempt={} 耗时={}ms", job.getJobCode(), runId, attempt,
                    durationMs);
            return;
        }
        if (retry) {
            log.warn("任务执行失败，已排入重投：jobCode={} runId={} attempt={} 下次={} 错误={}", job.getJobCode(),
                    runId, attempt, row.getNextRetryTime(), message);
            return;
        }
        log.error("任务执行失败（终态 {}）：jobCode={} runId={} attempt={} 错误={}", status, job.getJobCode(), runId,
                attempt, message);
        int failCount = consecutiveFailures(job.getJobCode());
        publisher.publish(new JobFailedEvent(idGenerator.nextStr(), now, job.getJobCode(), runId, attempt, failCount,
                message, traceId));
    }

    private int consecutiveFailures(String jobCode) {
        try {
            return Math.max(1, Math.toIntExact(runs.consecutiveFailures(jobCode)));
        } catch (RuntimeException e) {
            log.warn("任务连续失败次数读取失败，按当前失败计数：jobCode={}，原因={}", jobCode, e.toString());
            return 1;
        }
    }

    private Map<String, String> paramsOf(Job job, Map<String, String> overrides) {
        if (overrides != null && !overrides.isEmpty()) {
            return Map.copyOf(overrides);
        }
        return dtoMapper.decodeParams(job.getParamsJson());
    }

    private static String describe(Throwable cause) {
        String type = cause.getClass().getSimpleName();
        String message = cause.getMessage();
        return message == null ? type : type + ": " + message;
    }

    private static String truncate(String text) {
        if (text == null || text.length() <= ERROR_MESSAGE_MAX) {
            return text;
        }
        return text.substring(0, ERROR_MESSAGE_MAX);
    }

    private static void releaseQuietly(JobLockHandle lock) {
        if (lock == null) {
            return;
        }
        try {
            lock.release();
        } catch (RuntimeException e) {
            log.warn("释放任务锁失败（锁到期会自然失效）：{}", e.getMessage());
        }
    }

    private static String resolveNodeId() {
        String host;
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            host = "unknown-host";
        }
        String value = host + ":" + ProcessHandle.current().pid();
        return value.length() <= 64 ? value : value.substring(0, 64);
    }
}
