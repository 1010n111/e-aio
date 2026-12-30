package com.eaio.oa.message;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ChatConversationMapper extends BaseMapper<ChatConversation> {

    @Select("SELECT c.* FROM eaio_oa.chat_conversation c WHERE c.deleted = FALSE AND EXISTS ("
            + "SELECT 1 FROM eaio_oa.chat_member m WHERE m.conversation_id = c.id "
            + "AND m.user_id = #{userId} AND m.deleted = FALSE) "
            + "ORDER BY c.last_message_at DESC NULLS LAST, c.id DESC")
    List<ChatConversation> selectConversationsByUser(@Param("userId") long userId);
}
