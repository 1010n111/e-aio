package com.eaio.platform.infrastructure.persistence;

import java.time.Instant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.platform.domain.job.Job;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface JobMapper extends BaseMapper<Job> {

    @Update("UPDATE eaio_platform.job SET last_run_time = #{lastRunTime}, last_status = #{lastStatus}, "
            + "updated_at = now() WHERE job_code = #{jobCode} AND deleted = false")
    int updateLastRun(@Param("jobCode") String jobCode, @Param("lastRunTime") Instant lastRunTime,
            @Param("lastStatus") String lastStatus);

    @Update("UPDATE eaio_platform.job SET next_run_time = #{nextRunTime}, updated_at = now() "
            + "WHERE job_code = #{jobCode} AND deleted = false")
    int updateNextRunTime(@Param("jobCode") String jobCode, @Param("nextRunTime") Instant nextRunTime);
}
