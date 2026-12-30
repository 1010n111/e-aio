package com.eaio.oa.todo;

import java.time.Instant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface TodoMapper extends BaseMapper<Todo> {

    @Delete("DELETE FROM eaio_oa.todo WHERE id IN (SELECT id FROM eaio_oa.todo"
            + " WHERE deleted = FALSE AND status IN ('DONE','CANCELLED')"
            + " AND COALESCE(completed_at, updated_at) < #{cutoff} LIMIT 1000)")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}
