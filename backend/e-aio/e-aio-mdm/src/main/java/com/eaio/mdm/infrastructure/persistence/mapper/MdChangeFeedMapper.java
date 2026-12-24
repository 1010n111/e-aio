package com.eaio.mdm.infrastructure.persistence.mapper;

import java.time.Instant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eaio.mdm.domain.event.MdChangeFeed;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MdChangeFeedMapper extends BaseMapper<MdChangeFeed> {

    @Select("SELECT COALESCE(MAX(id), 0) FROM eaio_mdm.md_change_feed")
    Long selectMaxId();

    @Delete("DELETE FROM eaio_mdm.md_change_feed WHERE id IN ("
            + "SELECT id FROM eaio_mdm.md_change_feed WHERE created_at < #{cutoff} ORDER BY id ASC LIMIT #{limit})")
    int deleteExpiredBatch(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
