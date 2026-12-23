package com.eaio.mdm.infrastructure.persistence.mapper;

import java.time.Instant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.mdm.domain.event.MdDistributionCursor;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MdDistributionCursorMapper extends BaseMapper<MdDistributionCursor> {

    @Insert("INSERT INTO eaio_mdm.md_distribution_cursor (id, target_code, last_feed_id, updated_at) "
            + "VALUES (#{id}, #{targetCode}, #{cursorId}, #{now}) "
            + "ON CONFLICT (target_code) DO UPDATE SET last_feed_id = EXCLUDED.last_feed_id, "
            + "updated_at = EXCLUDED.updated_at "
            + "WHERE eaio_mdm.md_distribution_cursor.last_feed_id < EXCLUDED.last_feed_id")
    int advanceCursor(@Param("id") long id, @Param("targetCode") String targetCode,
            @Param("cursorId") long cursorId, @Param("now") Instant now);
}
