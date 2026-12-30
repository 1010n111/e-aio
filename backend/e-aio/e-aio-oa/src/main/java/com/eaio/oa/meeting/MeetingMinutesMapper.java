package com.eaio.oa.meeting;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MeetingMinutesMapper extends BaseMapper<MeetingMinutes> {

    @Select("SELECT * FROM eaio_oa.meeting_minutes WHERE deleted = FALSE AND booking_id = #{bookingId} LIMIT 1")
    MeetingMinutes selectByBooking(@Param("bookingId") Long bookingId);
}
