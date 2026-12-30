package com.eaio.oa.schedule;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ScheduleMapper extends BaseMapper<Schedule> {

    @Select("SELECT * FROM eaio_oa.schedule WHERE deleted = FALSE AND status = 'ACTIVE'"
            + " AND start_time < #{end} AND end_time > #{start}"
            + " AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    List<Schedule> selectOverlapping(@Param("start") Instant start, @Param("end") Instant end,
            @Param("excludeId") Long excludeId);

    @Select("SELECT * FROM eaio_oa.schedule WHERE deleted = FALSE AND status = 'ACTIVE'"
            + " AND start_time > #{now} AND start_time <= #{upperBound} ORDER BY start_time")
    List<Schedule> selectReminderCandidates(@Param("now") Instant now, @Param("upperBound") Instant upperBound);

    @Update("UPDATE eaio_oa.schedule SET status = 'CANCELLED', deleted = TRUE, updated_at = #{now},"
            + " updated_by = #{userId}, version = version + 1"
            + " WHERE id = #{id} AND deleted = FALSE")
    int cancelAndDelete(@Param("id") Long id, @Param("userId") long userId, @Param("now") Instant now);

    @Update("UPDATE eaio_oa.schedule SET status = 'CANCELLED', updated_at = #{now},"
            + " updated_by = #{userId}, version = version + 1"
            + " WHERE id = #{id} AND deleted = FALSE")
    int cancelStatus(@Param("id") Long id, @Param("userId") long userId, @Param("now") Instant now);
}
