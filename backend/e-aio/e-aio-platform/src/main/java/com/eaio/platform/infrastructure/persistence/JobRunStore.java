package com.eaio.platform.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.exception.SystemException;
import com.eaio.platform.api.dto.JobRunQuery;
import com.eaio.platform.domain.job.JobRun;
import com.eaio.platform.domain.job.JobRunStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class JobRunStore {

    private static final Logger log = LoggerFactory.getLogger(JobRunStore.class);

    private static final Map<String, SFunction<JobRun, ?>> ORDER_COLUMNS = Map.of(
            "jobCode", JobRun::getJobCode,
            "status", JobRun::getStatus,
            "startTime", JobRun::getStartTime,
            "endTime", JobRun::getEndTime,
            "durationMs", JobRun::getDurationMs,
            "id", JobRun::getId);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private final ObjectProvider<JobRunMapper> mappers;

    public JobRunStore(ObjectProvider<JobRunMapper> mappers) {
        this.mappers = mappers;
    }

    public boolean available() {
        return mappers.getIfAvailable() != null;
    }

    public int insert(JobRun run) {
        return mapper().insert(run);
    }

    public JobRun rowById(long runId) {
        return mapper().selectById(runId);
    }

    public int updateById(JobRun run) {
        return mapper().updateById(run);
    }

    public IPage<JobRun> page(JobRunQuery query) {
        JobRunQuery actual = query == null
                ? new JobRunQuery(null, null, null, null, null, null, null, null)
                : query;
        LambdaQueryWrapper<JobRun> wrapper = new LambdaQueryWrapper<>();
        if (actual.jobCode() != null && !actual.jobCode().isBlank()) {
            wrapper.eq(JobRun::getJobCode, actual.jobCode().trim());
        }
        if (actual.status() != null && !actual.status().isBlank()) {
            wrapper.eq(JobRun::getStatus, actual.status().trim().toUpperCase(Locale.ROOT));
        }
        if (actual.startFrom() != null) {
            wrapper.ge(JobRun::getStartTime, actual.startFrom());
        }
        if (actual.startTo() != null) {
            wrapper.le(JobRun::getStartTime, actual.startTo());
        }
        if (!applyOrder(wrapper, ORDER_COLUMNS, actual.orderBy(), actual.orderDir())) {
            wrapper.orderByDesc(JobRun::getStartTime);
        }
        return mapper().selectPage(new Page<>(pageNum(actual.pageNum()), pageSize(actual.pageSize())), wrapper);
    }

    public List<JobRun> dueRetries(int batchSize) {
        int size = batchSize < 1 ? 1 : batchSize;
        return mapper().selectPage(new Page<>(1, size, false), new LambdaQueryWrapper<JobRun>()
                .eq(JobRun::getStatus, JobRunStatus.RETRYING.name())
                .isNotNull(JobRun::getNextRetryTime)
                .le(JobRun::getNextRetryTime, Instant.now())
                .orderByAsc(JobRun::getNextRetryTime)
                .orderByAsc(JobRun::getId)).getRecords();
    }

    public boolean claimRetry(long runId, String nodeId) {
        return mapper().claimRetry(runId, nodeId) == 1;
    }

    public boolean markRetrying(long runId) {
        return mapper().markRetrying(runId) == 1;
    }

    public List<JobRun> runningRows(Instant since) {
        return mapper().selectList(new LambdaQueryWrapper<JobRun>()
                .select(JobRun::getJobCode, JobRun::getStartTime)
                .eq(JobRun::getStatus, JobRunStatus.RUNNING.name())
                .ge(JobRun::getStartTime, since));
    }

    public boolean hasRunning(String jobCode, Instant staleBefore) {
        return mapper().selectCount(new LambdaQueryWrapper<JobRun>()
                .eq(JobRun::getJobCode, jobCode)
                .eq(JobRun::getStatus, JobRunStatus.RUNNING.name())
                .ge(JobRun::getStartTime, staleBefore)) > 0;
    }

    public int markStaleRunningAsFailed(Instant staleBefore, String message) {
        return mapper().markStaleRunningAsFailed(staleBefore, message);
    }

    public long consecutiveFailures(String jobCode) {
        return mapper().consecutiveFailures(jobCode);
    }

    public int deleteBatchBefore(Instant before, int batchSize) {
        return mapper().deleteBatchBefore(before, batchSize);
    }


    private static <T> boolean applyOrder(LambdaQueryWrapper<T> wrapper, Map<String, SFunction<T, ?>> columns,
            String orderBy, String orderDir) {
        SFunction<T, ?> column = columns.get(orderBy == null ? "" : orderBy.trim());
        if (column == null) {
            if (orderBy != null && !orderBy.isBlank()) {
                log.warn("忽略非白名单排序列 orderBy={}（登记白名单：{}）", orderBy, columns.keySet());
            }
            return false;
        }
        boolean asc = !"desc".equalsIgnoreCase(orderDir == null ? "" : orderDir.trim());
        wrapper.orderBy(true, asc, column);
        return true;
    }

    private static long pageNum(Integer requested) {
        return requested == null || requested < 1 ? 1L : requested;
    }

    private static long pageSize(Integer requested) {
        if (requested == null) {
            return DEFAULT_PAGE_SIZE;
        }
        return requested < 1 || requested > MAX_PAGE_SIZE ? DEFAULT_PAGE_SIZE : requested;
    }

    private JobRunMapper mapper() {
        JobRunMapper mapper = mappers.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("任务运行日志不可用：未配置数据库（无 DataSource/JobRunMapper）");
        }
        return mapper;
    }
}
