package com.eaio.oa.api.dto;


public record MeetingRoomSaveCmd(Long id, String code,
                                 String name, Long orgId, Integer capacity,
                                 String location, String equipment,
                                 String status) {
}
