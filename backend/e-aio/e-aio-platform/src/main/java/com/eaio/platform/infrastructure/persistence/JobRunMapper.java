package com.eaio.platform.infrastructure.persistence;

import java.time.Instant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.platform.domain.job.JobRun;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface JobRunMapper extends BaseMapper<JobRun> {

    @Update("UPDATE eaio_platform.job_run SET status = 'RUNNING', trigger_type = 'RETRY', start_time = now(), "
            + "end_time = NULL, duration_ms = NULL, next_retry_time = NULL, error_message = NULL, "
            + "node_id = #{nodeId} WHERE id = #{runId} AND status = 'RETRYING'")
    int claimRetry(@Param("runId") long runId, @Param("nodeId") String nodeId);

    @Update("UPDATE eaio_platform.job_run SET status = 'RETRYING', next_retry_time = now(), "
            + "attempt = attempt + 1 WHERE id = #{runId} AND status <> 'RUNNING'")
    int markRetrying(@Param("runId") long runId);

    @Update("UPDATE eaio_platform.job_run SET status = 'FAILED', end_time = now(), "
            + "duration_ms = (EXTRACT(EPOCH FROM (now() - start_time)) * 1000)::INT, error_message = #{message} "
            + "WHERE status = 'RUNNING' AND start_time < #{staleBefore}")
    int markStaleRunningAsFailed(@Param("staleBefore") Instant staleBefore, @Param("message") String message);

    @Select("SELECT count(*) FROM eaio_platform.job_run failed "
            + "WHERE failed.job_code = #{jobCode} AND failed.status IN ('FAILED', 'TIMEOUT') "
            + "AND failed.start_time > COALESCE((SELECT max(success.start_time) "
            + "FROM eaio_platform.job_run success WHERE success.job_code = #{jobCode} "
            + "AND success.status = 'SUCCESS'), TIMESTAMPTZ '-infinity')")
    long consecutiveFailures(@Param("jobCode") String jobCode);

    @Delete("DELETE FROM eaio_platform.job_run WHERE id IN "
            + "(SELECT id FROM eaio_platform.job_run WHERE start_time < #{before} LIMIT #{batchSize})")
    int deleteBatchBefore(@Param("before") Instant before, @Param("batchSize") int batchSize);
}
