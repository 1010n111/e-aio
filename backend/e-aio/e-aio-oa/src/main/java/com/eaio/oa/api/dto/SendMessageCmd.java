package com.eaio.oa.api.dto;


public record SendMessageCmd(Long conversationId, String content, String clientMsgId) {
}
