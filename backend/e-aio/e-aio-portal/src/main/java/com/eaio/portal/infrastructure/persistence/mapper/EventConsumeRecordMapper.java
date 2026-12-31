package com.eaio.portal.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.portal.infrastructure.persistence.entity.EventConsumeRecordEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.springframework.stereotype.Repository;

@Mapper
@Repository("portalEventConsumeRecordMapper")
public interface EventConsumeRecordMapper extends BaseMapper<EventConsumeRecordEntity> {

    @Insert("INSERT INTO eaio_portal.event_consume_record (id, event_id, consumer, business_id, consumed_at) "
            + "VALUES (#{id}, #{eventId}, #{consumer}, #{businessId}, #{consumedAt}) "
            + "ON CONFLICT (event_id, consumer, coalesce(business_id, '')) DO NOTHING")
    int insertIgnore(EventConsumeRecordEntity record);
}
