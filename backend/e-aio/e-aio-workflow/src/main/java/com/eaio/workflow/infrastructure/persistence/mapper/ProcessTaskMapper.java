package com.eaio.workflow.infrastructure.persistence.mapper;

import java.time.Instant;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.workflow.domain.instance.ProcessTask;

@Mapper
public interface ProcessTaskMapper extends BaseMapper<ProcessTask> {

    @Select("SELECT id FROM eaio_workflow.process_task WHERE id = #{id} AND deleted = 0 FOR UPDATE")
    Long lockById(@Param("id") long id);

    @Select("""
            SELECT t.*
            FROM eaio_workflow.process_task t
            JOIN eaio_workflow.process_instance i ON i.id = t.instance_id
            WHERE t.status = 'PENDING' AND t.deleted = FALSE
              AND t.due_at IS NOT NULL AND t.due_at <= #{now}
              AND i.status = 'RUNNING' AND i.deleted = FALSE
            ORDER BY t.due_at ASC, t.id ASC
            LIMIT #{limit}
            """)
    List<ProcessTask> selectDueForTimeout(@Param("now") Instant now, @Param("limit") int limit);
}
