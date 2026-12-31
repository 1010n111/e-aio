package com.eaio.portal.infrastructure.persistence.mapper;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.portal.api.dto.UnreadCountDTO;
import com.eaio.portal.infrastructure.persistence.entity.MessageRecipientEntity;
import com.eaio.portal.message.MessagePageRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import org.springframework.stereotype.Repository;

@Mapper
@Repository("portalMessageRecipientMapper")
public interface MessageRecipientMapper extends BaseMapper<MessageRecipientEntity> {

    @Select("""
            <script>
            SELECT m.id, m.category, m.title, m.content, m.link, m.priority,
                   m.sender_id, m.sender_name, m.biz_type, m.biz_id, m.published_at,
                   r.read, r.read_at, r.mentioned
            FROM eaio_portal.message_recipient r
            JOIN eaio_portal.message m ON m.id = r.message_id
            WHERE r.user_id = #{userId} AND r.deleted = FALSE AND m.deleted = FALSE
              AND (m.expire_at IS NULL OR m.expire_at &gt; #{now})
            <if test='category != null'> AND m.category = #{category} </if>
            <if test='read != null'> AND r.read = #{read} </if>
            <if test='keyword != null'> AND m.title LIKE #{keyword} ESCAPE '\\' </if>
            ORDER BY m.published_at DESC, m.id DESC
            LIMIT #{limit} OFFSET #{offset}
            </script>
            """)
    List<MessagePageRow> selectVisiblePage(@Param("userId") long userId,
                                           @Param("category") String category,
                                           @Param("read") Boolean read,
                                           @Param("keyword") String keyword,
                                           @Param("now") Instant now,
                                           @Param("limit") int limit,
                                           @Param("offset") long offset);

    @Select("""
            <script>
            SELECT COUNT(1)
            FROM eaio_portal.message_recipient r
            JOIN eaio_portal.message m ON m.id = r.message_id
            WHERE r.user_id = #{userId} AND r.deleted = FALSE AND m.deleted = FALSE
              AND (m.expire_at IS NULL OR m.expire_at &gt; #{now})
            <if test='category != null'> AND m.category = #{category} </if>
            <if test='read != null'> AND r.read = #{read} </if>
            <if test='keyword != null'> AND m.title LIKE #{keyword} ESCAPE '\\' </if>
            </script>
            """)
    long countVisiblePage(@Param("userId") long userId,
                          @Param("category") String category,
                          @Param("read") Boolean read,
                          @Param("keyword") String keyword,
                          @Param("now") Instant now);

    @Select("""
            SELECT m.id, m.category, m.title, m.content, m.link, m.priority,
                   m.sender_id, m.sender_name, m.biz_type, m.biz_id, m.published_at,
                   r.read, r.read_at, r.mentioned
            FROM eaio_portal.message_recipient r
            JOIN eaio_portal.message m ON m.id = r.message_id
            WHERE r.user_id = #{userId} AND r.message_id = #{messageId}
              AND r.deleted = FALSE AND m.deleted = FALSE
            """)
    MessagePageRow selectVisibleOne(@Param("userId") long userId, @Param("messageId") long messageId);

    @Select("""
            SELECT m.category AS category, COUNT(1) AS count
            FROM eaio_portal.message_recipient r
            JOIN eaio_portal.message m ON m.id = r.message_id
            WHERE r.user_id = #{userId} AND r.deleted = FALSE AND r.read = FALSE
              AND m.deleted = FALSE AND (m.expire_at IS NULL OR m.expire_at &gt; #{now})
            GROUP BY m.category
            """)
    List<UnreadCountDTO> selectUnreadCounts(@Param("userId") long userId, @Param("now") Instant now);

    @Update("""
            UPDATE eaio_portal.message_recipient
            SET read = TRUE, read_at = #{now}
            WHERE message_id = #{messageId} AND user_id = #{userId}
              AND deleted = FALSE AND read = FALSE
            """)
    int markRead(@Param("userId") long userId, @Param("messageId") long messageId, @Param("now") Instant now);

    @Update("""
            <script>
            UPDATE eaio_portal.message_recipient r
            SET read = TRUE, read_at = #{now}
            WHERE r.user_id = #{userId} AND r.deleted = FALSE AND r.read = FALSE
              AND EXISTS (
                  SELECT 1 FROM eaio_portal.message m
                  WHERE m.id = r.message_id AND m.deleted = FALSE
                    AND (m.expire_at IS NULL OR m.expire_at &gt; #{now})
                  <if test='category != null'> AND m.category = #{category} </if>
              )
            </script>
            """)
    int markAllRead(@Param("userId") long userId, @Param("category") String category, @Param("now") Instant now);

    @Update("""
            UPDATE eaio_portal.message_recipient
            SET deleted = TRUE
            WHERE message_id = #{messageId} AND user_id = #{userId} AND deleted = FALSE
            """)
    int softDelete(@Param("userId") long userId, @Param("messageId") long messageId);

    @Select("""
            SELECT id, message_id, user_id, read, read_at, mentioned, deleted, created_at
            FROM eaio_portal.message_recipient
            WHERE message_id = #{messageId} AND deleted = FALSE
            ORDER BY id ASC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<MessageRecipientEntity> selectReceiptPage(@Param("messageId") long messageId,
                                                   @Param("limit") int limit,
                                                   @Param("offset") long offset);

    @Select("""
            SELECT COUNT(1) FROM eaio_portal.message_recipient
            WHERE message_id = #{messageId} AND deleted = FALSE
            """)
    long countReceipts(@Param("messageId") long messageId);

    @Update("""
            UPDATE eaio_portal.message_recipient r
            SET deleted = TRUE
            WHERE r.deleted = FALSE
              AND EXISTS (
                  SELECT 1 FROM eaio_portal.message m
                  WHERE m.id = r.message_id AND m.expire_at IS NOT NULL AND m.expire_at &lt;= #{now}
              )
            """)
    int softDeleteExpired(@Param("now") Instant now);
}
