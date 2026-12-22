package com.eaio.platform.infrastructure.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eaio.common.exception.SystemException;
import com.eaio.platform.api.dto.JobQuery;
import com.eaio.platform.domain.job.Job;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class JobStore {

    private static final Logger log = LoggerFactory.getLogger(JobStore.class);

    private static final Map<String, SFunction<Job, ?>> ORDER_COLUMNS = Map.of(
            "jobCode", Job::getJobCode,
            "jobName", Job::getJobName,
            "lastRunTime", Job::getLastRunTime,
            "nextRunTime", Job::getNextRunTime,
            "updatedAt", Job::getUpdatedAt,
            "id", Job::getId);

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 200;

    private final ObjectProvider<JobMapper> mappers;

    public JobStore(ObjectProvider<JobMapper> mappers) {
        this.mappers = mappers;
    }

    public boolean available() {
        return mappers.getIfAvailable() != null;
    }

    public Job rowByCode(String jobCode) {
        return mapper().selectOne(new LambdaQueryWrapper<Job>().eq(Job::getJobCode, jobCode));
    }

    public List<Job> all() {
        return mapper().selectList(new LambdaQueryWrapper<Job>().orderByAsc(Job::getJobCode));
    }

    public IPage<Job> page(JobQuery query) {
        JobQuery actual = query == null
                ? new JobQuery(null, null, null, null, null, null)
                : query;
        LambdaQueryWrapper<Job> wrapper = new LambdaQueryWrapper<>();
        if (actual.jobCode() != null && !actual.jobCode().isBlank()) {
            wrapper.like(Job::getJobCode, actual.jobCode().trim());
        }
        if (actual.enabled() != null) {
            wrapper.eq(Job::isEnabled, actual.enabled());
        }
        if (!applyOrder(wrapper, ORDER_COLUMNS, actual.orderBy(), actual.orderDir())) {
            wrapper.orderByAsc(Job::getJobCode);
        }
        return mapper().selectPage(new Page<>(pageNum(actual.pageNum()), pageSize(actual.pageSize())), wrapper);
    }

    public int insert(Job job) {
        return mapper().insert(job);
    }

    public int updateById(Job job) {
        return mapper().updateById(job);
    }

    public int deleteById(Job job) {
        return mapper().deleteById(job);
    }

    public int updateLastRun(String jobCode, Instant lastRunTime, String lastStatus) {
        return mapper().updateLastRun(jobCode, lastRunTime, lastStatus);
    }

    public int updateNextRunTime(String jobCode, Instant nextRunTime) {
        return mapper().updateNextRunTime(jobCode, nextRunTime);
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

    private JobMapper mapper() {
        JobMapper mapper = mappers.getIfAvailable();
        if (mapper == null) {
            throw new SystemException("定时任务不可用：未配置数据库（无 DataSource/JobMapper）。"
                    + "任务注册表必须连库，不能静默返回空列表");
        }
        return mapper;
    }
}
