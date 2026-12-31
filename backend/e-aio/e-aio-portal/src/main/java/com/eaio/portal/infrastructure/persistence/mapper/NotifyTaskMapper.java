package com.eaio.portal.infrastructure.persistence.mapper;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.portal.infrastructure.persistence.entity.NotifyTaskEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.springframework.stereotype.Repository;

@Mapper
@Repository("portalNotifyTaskMapper")
public interface NotifyTaskMapper extends BaseMapper<NotifyTaskEntity> {

    String COLUMNS = """
            id, channel, template_code, title, content, receiver_user_id, receiver_address,
            params_json, biz_type, biz_id, status, attempts, max_attempts, next_retry_at,
            sent_at, last_error, idempotency_key, source_event_id, created_at, updated_at
            """;

    @Select("""
            <script>
            SELECT
            """ + COLUMNS + """
            FROM eaio_portal.notify_task
            WHERE 1 = 1
            <if test='channel != null and channel != ""'> AND channel = #{channel} </if>
            <if test='status != null and status != ""'> AND status = #{status} </if>
            ORDER BY id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<NotifyTaskEntity> selectPageRows(@Param("channel") String channel,
                                          @Param("status") String status,
                                          @Param("limit") int limit,
                                          @Param("offset") long offset);

    @Select("""
            <script>
            SELECT count(1) FROM eaio_portal.notify_task
            WHERE 1 = 1
            <if test='channel != null and channel != ""'> AND channel = #{channel} </if>
            <if test='status != null and status != ""'> AND status = #{status} </if>
            </script>
            """)
    long countPage(@Param("channel") String channel, @Param("status") String status);

    @Select("""
            SELECT
            """ + COLUMNS + """
            FROM eaio_portal.notify_task
            WHERE (status = 'PENDING' AND (next_retry_at IS NULL OR next_retry_at <= #{now}))
               OR (status = 'SENDING' AND updated_at <= #{staleBefore})
            ORDER BY id ASC
            LIMIT #{limit}
            """)
    List<NotifyTaskEntity> selectDueTasks(@Param("now") Instant now,
                                          @Param("staleBefore") Instant staleBefore,
                                          @Param("limit") int limit);

    @Update("""
            UPDATE eaio_portal.notify_task
            SET status = 'SENDING', updated_at = #{now}
            WHERE id = #{id} AND status = #{fromStatus}
            """)
    int claim(@Param("id") long id, @Param("fromStatus") String fromStatus, @Param("now") Instant now);

    @Update("""
            UPDATE eaio_portal.notify_task
            SET status = 'SENT', sent_at = #{now}, updated_at = #{now}, last_error = NULL
            WHERE id = #{id} AND status = 'SENDING'
            """)
    int markSent(@Param("id") long id, @Param("now") Instant now);

    @Update("""
            UPDATE eaio_portal.notify_task
            SET status = 'PENDING', attempts = #{attempts}, next_retry_at = #{nextRetryAt},
                last_error = #{lastError}, updated_at = #{now}
            WHERE id = #{id} AND status = 'SENDING'
            """)
    int markRetry(@Param("id") long id,
                  @Param("attempts") int attempts,
                  @Param("nextRetryAt") Instant nextRetryAt,
                  @Param("lastError") String lastError,
                  @Param("now") Instant now);

    @Update("""
            UPDATE eaio_portal.notify_task
            SET status = 'FAILED', attempts = #{attempts}, next_retry_at = NULL,
                last_error = #{lastError}, updated_at = #{now}
            WHERE id = #{id} AND status = 'SENDING'
            """)
    int markFailed(@Param("id") long id,
                   @Param("attempts") int attempts,
                   @Param("lastError") String lastError,
                   @Param("now") Instant now);

    @Update("""
            UPDATE eaio_portal.notify_task
            SET status = 'SKIPPED', last_error = #{lastError}, updated_at = #{now}
            WHERE id = #{id} AND status IN ('PENDING', 'SENDING')
            """)
    int markSkipped(@Param("id") long id, @Param("lastError") String lastError, @Param("now") Instant now);

    @Update("""
            UPDATE eaio_portal.notify_task
            SET status = 'PENDING', attempts = 0, next_retry_at = NULL,
                last_error = NULL, updated_at = #{now}
            WHERE id = #{id} AND status = 'FAILED'
            """)
    int retryFailed(@Param("id") long id, @Param("now") Instant now);
}
