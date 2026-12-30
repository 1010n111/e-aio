package com.eaio.oa.message;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessage> {

    @Select("<script>SELECT * FROM eaio_oa.chat_message WHERE conversation_id = #{conversationId} "
            + "AND deleted = FALSE <if test='beforeId != null'>AND id &lt; #{beforeId}</if> "
            + "ORDER BY created_at DESC, id DESC LIMIT #{limit}</script>")
    List<ChatMessage> selectPageBefore(@Param("conversationId") long conversationId,
            @Param("beforeId") Long beforeId, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM eaio_oa.chat_message msg "
            + "JOIN eaio_oa.chat_member cm ON cm.conversation_id = msg.conversation_id "
            + "AND cm.user_id = #{userId} AND cm.deleted = FALSE "
            + "WHERE msg.conversation_id = #{conversationId} AND msg.deleted = FALSE "
            + "AND msg.sender_id <> #{userId} "
            + "AND msg.created_at > COALESCE(cm.last_read_at, '-infinity')")
    long countUnread(@Param("conversationId") long conversationId, @Param("userId") long userId);
}
