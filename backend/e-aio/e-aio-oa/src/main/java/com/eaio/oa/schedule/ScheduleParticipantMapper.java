package com.eaio.oa.schedule;

import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface ScheduleParticipantMapper extends BaseMapper<ScheduleParticipant> {

    @Select("SELECT * FROM eaio_oa.schedule_participant WHERE deleted = FALSE AND schedule_id = #{scheduleId}")
    List<ScheduleParticipant> selectBySchedule(@Param("scheduleId") Long scheduleId);

    @Select("SELECT * FROM eaio_oa.schedule_participant WHERE deleted = FALSE"
            + " AND schedule_id = #{scheduleId} AND user_id = #{userId} LIMIT 1")
    ScheduleParticipant selectOne(@Param("scheduleId") Long scheduleId, @Param("userId") long userId);
}
