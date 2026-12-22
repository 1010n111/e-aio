package com.eaio.platform.application.job;

import java.time.Duration;
import java.time.Instant;

import com.eaio.platform.api.JobHandler;
import com.eaio.platform.api.dto.JobContext;
import com.eaio.platform.domain.job.Job;
import com.eaio.platform.domain.job.JobLockWindow;
import com.eaio.platform.infrastructure.persistence.JobRunStore;
import com.eaio.platform.infrastructure.persistence.JobStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class JobLogCleanHandler implements JobHandler {

    public static final String CODE = "platform.job.log.clean";

    private static final int DELETE_BATCH_SIZE = 1000;

    private static final int MAX_BATCHES = 100;

    private static final Logger log = LoggerFactory.getLogger(JobLogCleanHandler.class);

    private final JobStore jobs;
    private final JobRunStore runs;
    private final JobParams params;

    public JobLogCleanHandler(JobStore jobs, JobRunStore runs, JobParams params) {
        this.jobs = jobs;
        this.runs = runs;
        this.params = params;
    }

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public void execute(JobContext ctx) {
        Instant now = Instant.now();
        int stale = 0;
        for (Job job : jobs.all()) {
            if (ctx.expired()) {
                log.warn("任务日志清理超时退出（僵尸行收尾阶段）：jobCode={} runId={}", ctx.jobCode(), ctx.runId());
                return;
            }
            stale += runs.markStaleRunningAsFailed(JobLockWindow.staleBefore(job, now),
                    "疑似实例宕机：超过 lockAtMostFor × 2 仍为 RUNNING（3.4.7）");
        }
        int retainDays = params.logRetainDays();
        Instant before = now.minus(Duration.ofDays(retainDays));
        long deleted = 0;
        int batches = 0;
        int current;
        do {
            current = runs.deleteBatchBefore(before, DELETE_BATCH_SIZE);
            deleted += current;
            batches++;
        } while (current == DELETE_BATCH_SIZE && batches < MAX_BATCHES && !ctx.expired());
        log.info("任务运行日志清理完成：jobCode={} runId={} 僵尸行收尾={} 按保留 {} 天删除={} 批数={}",
                ctx.jobCode(), ctx.runId(), stale, retainDays, deleted, batches);
    }
}
