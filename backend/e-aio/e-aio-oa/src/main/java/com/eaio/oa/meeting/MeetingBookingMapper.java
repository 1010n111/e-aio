package com.eaio.oa.meeting;

import java.time.Instant;
import java.util.List;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface MeetingBookingMapper extends BaseMapper<MeetingBooking> {

    @Select("SELECT * FROM eaio_oa.meeting_booking WHERE deleted = FALSE AND status = 'BOOKED'"
            + " AND room_id = #{roomId} AND start_time < #{end} AND end_time > #{start} LIMIT 1")
    MeetingBooking selectRoomConflict(@Param("roomId") Long roomId, @Param("start") Instant start,
            @Param("end") Instant end);

    @Select("SELECT * FROM eaio_oa.meeting_booking WHERE deleted = FALSE AND status = 'BOOKED'"
            + " AND organizer_id = #{organizerId} AND start_time < #{end} AND end_time > #{start} LIMIT 1")
    MeetingBooking selectOrganizerConflict(@Param("organizerId") Long organizerId,
            @Param("start") Instant start, @Param("end") Instant end);

    @Select("SELECT * FROM eaio_oa.meeting_booking WHERE deleted = FALSE AND room_id = #{roomId}"
            + " AND status IN ('BOOKED','FINISHED') AND start_time < #{end} AND end_time > #{start}"
            + " ORDER BY start_time")
    List<MeetingBooking> selectTimeline(@Param("roomId") Long roomId, @Param("start") Instant start,
            @Param("end") Instant end);

    @Update("UPDATE eaio_oa.meeting_booking SET status = 'FINISHED', updated_at = #{now},"
            + " version = version + 1 WHERE deleted = FALSE AND status = 'BOOKED' AND end_time < #{now}")
    int finishExpired(@Param("now") Instant now);
}
