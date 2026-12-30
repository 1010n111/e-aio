package com.eaio.oa.event;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface OutboxMapper extends BaseMapper<OutboxEvent> {

    @Select("SELECT * FROM eaio_oa.event_outbox WHERE status = 'PENDING' "
            + "AND (next_retry_at IS NULL OR next_retry_at <= now()) "
            + "ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED")
    List<OutboxEvent> selectPendingForUpdate();

    @Update("UPDATE eaio_oa.event_outbox SET status = 'PUBLISHED', delivered_at = now(), last_error = NULL "
            + "WHERE id = #{id} AND status = 'PENDING'")
    int markPublished(@Param("id") Long id);

    @Update("UPDATE eaio_oa.event_outbox SET attempts = #{attempts}, next_retry_at = #{nextRetryAt}, "
            + "last_error = #{lastError}, status = #{status} "
            + "WHERE id = #{id} AND status = 'PENDING'")
    int markFailed(@Param("id") Long id, @Param("attempts") int attempts,
            @Param("nextRetryAt") Instant nextRetryAt, @Param("lastError") String lastError,
            @Param("status") String status);
}
