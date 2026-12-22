package com.eaio.platform.infrastructure.persistence;

import java.time.Instant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.platform.domain.event.EventDelivery;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface EventDeliveryMapper extends BaseMapper<EventDelivery> {

    @Update("UPDATE eaio_platform.event_delivery SET status = 'DONE', finish_time = now(), "
            + "next_retry_time = NULL, updated_at = now(), version = version + 1 "
            + "WHERE event_id = #{eventId} AND status = 'RETRYING'")
    int markDone(@Param("eventId") String eventId);

    @Update("UPDATE eaio_platform.event_delivery SET status = 'RETRYING', attempt_count = #{attempt}, "
            + "next_retry_time = #{nextRetryTime}, last_error = #{error}, updated_at = now(), "
            + "version = version + 1 WHERE event_id = #{eventId} AND status = 'RETRYING'")
    int markRetry(@Param("eventId") String eventId, @Param("attempt") int attempt,
            @Param("nextRetryTime") Instant nextRetryTime, @Param("error") String error);

    @Update("UPDATE eaio_platform.event_delivery SET status = 'DEAD', attempt_count = #{attempt}, "
            + "next_retry_time = NULL, last_error = #{error}, updated_at = now(), version = version + 1 "
            + "WHERE event_id = #{eventId} AND status = 'RETRYING'")
    int markDead(@Param("eventId") String eventId, @Param("attempt") int attempt, @Param("error") String error);

    @Update("UPDATE eaio_platform.event_delivery SET status = 'RETRYING', attempt_count = 1, "
            + "next_retry_time = now(), finish_time = NULL, "
            + "last_error = CASE WHEN last_error IS NULL OR last_error = '' THEN #{note} "
            + "ELSE last_error || E'\\n' || #{note} END, "
            + "updated_at = now(), updated_by = #{operator}, version = version + 1 "
            + "WHERE event_id = #{eventId} AND status = 'DEAD'")
    int markReplay(@Param("eventId") String eventId, @Param("note") String note,
            @Param("operator") Long operator);

    @Delete("DELETE FROM eaio_platform.event_delivery WHERE id IN "
            + "(SELECT id FROM eaio_platform.event_delivery WHERE status = 'DONE' "
            + "AND coalesce(finish_time, created_at) < #{before} LIMIT #{batchSize})")
    int deleteDoneBatchBefore(@Param("before") Instant before, @Param("batchSize") int batchSize);
}
