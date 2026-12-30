package com.eaio.oa.meeting;

import java.time.Instant;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface MeetingRoomMapper extends BaseMapper<MeetingRoom> {

    @Select("SELECT * FROM eaio_oa.meeting_room WHERE deleted = FALSE AND code = #{code} LIMIT 1")
    MeetingRoom selectByCode(@Param("code") String code);

    @Select("SELECT COUNT(1) FROM eaio_oa.meeting_booking WHERE deleted = FALSE"
            + " AND room_id = #{roomId} AND status = 'BOOKED' AND start_time > #{now}")
    long countFutureBookings(@Param("roomId") Long roomId, @Param("now") Instant now);

    @Select("SELECT * FROM eaio_oa.meeting_room WHERE id = #{id} AND deleted = FALSE FOR UPDATE")
    MeetingRoom selectForUpdate(@Param("id") Long id);
}
