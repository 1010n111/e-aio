package com.eaio.oa.api.dto;


public record GetMessagesCmd(Long conversationId, Long beforeId, Integer limit) {
}
