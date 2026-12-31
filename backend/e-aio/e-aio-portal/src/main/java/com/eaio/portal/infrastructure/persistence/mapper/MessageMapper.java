package com.eaio.portal.infrastructure.persistence.mapper;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.portal.infrastructure.persistence.entity.MessageEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.springframework.stereotype.Repository;

@Mapper
@Repository("portalWorkbenchMessageMapper")
public interface MessageMapper extends BaseMapper<MessageEntity> {

    @Select("SELECT count(*) FROM eaio_portal.message_recipient r "
            + "JOIN eaio_portal.message m ON m.id = r.message_id "
            + "WHERE r.user_id = #{userId} AND r.deleted = false AND r.read = false AND m.deleted = false "
            + "AND (m.expire_at IS NULL OR m.expire_at > now())")
    int countUnread(@Param("userId") long userId);

    @Select("SELECT m.id, m.category, m.title, m.published_at FROM eaio_portal.message_recipient r "
            + "JOIN eaio_portal.message m ON m.id = r.message_id "
            + "WHERE r.user_id = #{userId} AND r.deleted = false AND r.read = false AND m.deleted = false "
            + "AND (m.expire_at IS NULL OR m.expire_at > now()) "
            + "ORDER BY m.published_at DESC LIMIT #{limit}")
    List<MessageEntity> findRecentUnread(@Param("userId") long userId, @Param("limit") int limit);
}
