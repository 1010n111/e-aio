package com.eaio.platform.application.job;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.eaio.common.id.IdGenerator;
import com.eaio.platform.domain.job.Job;
import com.eaio.platform.domain.job.JobLockHandle;
import com.eaio.platform.domain.job.JobLockWindow;
import com.eaio.platform.domain.job.JobRun;
import com.eaio.platform.domain.job.JobRunStatus;
import com.eaio.platform.infrastructure.persistence.JobRunStore;
import com.eaio.platform.infrastructure.persistence.JobStore;
import com.eaio.platform.infrastructure.scheduler.JobLocker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JobRetryScanner {

    private static final Logger log = LoggerFactory.getLogger(JobRetryScanner.class);

    private final JobRunStore runs;
    private final JobStore jobs;
    private final JobHandlerRegistry handlers;
    private final JobExecutor executor;
    private final JobLocker locker;
    private final JobParams params;
    private final IdGenerator idGenerator;

    public JobRetryScanner(JobRunStore runs, JobStore jobs, JobHandlerRegistry handlers, JobExecutor executor,
            JobLocker locker, JobParams params, IdGenerator idGenerator) {
        this.runs = runs;
        this.jobs = jobs;
        this.handlers = handlers;
        this.executor = executor;
        this.locker = locker;
        this.params = params;
        this.idGenerator = idGenerator;
    }

    public int scanOnce() {
        List<JobRun> due = runs.dueRetries(params.retryBatchSize());
        int claimed = 0;
        for (JobRun row : due) {
            Job job = jobs.rowByCode(row.getJobCode());
            if (job == null) {
                markAbandoned(row.getId(), "任务定义已删除，不再重投");
                continue;
            }
            if (!job.isEnabled()) {
                log.debug("任务已停用，本轮不重投（行保持 RETRYING）：jobCode={} runId={}", job.getJobCode(),
                        row.getId());
                continue;
            }
            if (!handlers.contains(job.getHandlerCode())) {
                log.warn("任务处理点未注册，本轮不重投（行保持 RETRYING）：jobCode={} handler={}", job.getJobCode(),
                        job.getHandlerCode());
                continue;
            }
            Optional<JobLockHandle> lock = locker.tryLock(JobLockWindow.lockName(job.getJobCode()),
                    JobLockWindow.lockAtMostFor(job));
            if (lock.isEmpty()) {
                log.debug("同类任务正在执行，本轮不重投：jobCode={} runId={}", job.getJobCode(), row.getId());
                continue;
            }
            if (!runs.claimRetry(row.getId(), executor.nodeId())) {
                lock.get().release();
                continue;
            }
            claimed++;
            executor.submitClaimed(job, row, idGenerator.nextStr(), lock.get());
        }
        return claimed;
    }

    private void markAbandoned(long runId, String reason) {
        Instant now = Instant.now();
        JobRun row = new JobRun();
        row.setId(runId);
        row.setStatus(JobRunStatus.FAILED.name());
        row.setEndTime(now);
        row.setErrorMessage(reason);
        runs.updateById(row);
        log.warn("运行日志行不再重投（{}）：runId={}", reason, runId);
    }
}
